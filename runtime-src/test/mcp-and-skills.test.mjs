import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { mkdtempSync, mkdirSync, writeFileSync, rmSync, readFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import {
  AuthStorage,
  DefaultResourceLoader,
  ModelRegistry,
  SessionManager,
  SettingsManager,
  createAgentSession,
} from "../node_modules/@mariozechner/pi-coding-agent/dist/index.js";
import { createAirCodeExtension } from "../aircode-approval-extension.mjs";
import {
  createMcpExtension,
  discoverRemoteMcpTools,
  callRemoteMcpTool,
  callStdioMcp,
  validateMcpRemoteUrl,
  redactSecrets,
  parseSseJsonRpc,
} from "../aircode-mcp-extension.mjs";

function startServer(handler) {
  return new Promise((resolve) => {
    const server = http.createServer(handler);
    server.listen(0, "127.0.0.1", () => {
      const addr = server.address();
      resolve({
        server,
        baseUrl: `http://127.0.0.1:${addr.port}`,
        close: () => new Promise((done) => server.close(done)),
      });
    });
  });
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    req.on("data", (c) => chunks.push(c));
    req.on("end", () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}"));
      } catch (e) {
        reject(e);
      }
    });
    req.on("error", reject);
  });
}

test("URL validation, redirect safety, SSE JSON-RPC parsing, and secret redaction", () => {
  assert.throws(() => validateMcpRemoteUrl("file:///etc/passwd"), /Unsupported URL scheme/);
  assert.throws(() => validateMcpRemoteUrl("https://user:pass@example.com/mcp"), /Credentials must not be embedded/);
  assert.throws(() => validateMcpRemoteUrl("http://169.254.169.254/latest/meta-data"), /Blocked restricted host/);
  assert.throws(() => validateMcpRemoteUrl("http://metadata.google.internal/computeMetadata"), /Blocked restricted host/);
  assert.throws(() => validateMcpRemoteUrl("http://example.com/mcp", { requireHttps: true }), /must use https/);
  assert.equal(validateMcpRemoteUrl("https://mcp.context7.com/mcp"), "https://mcp.context7.com/mcp");

  const secretBundle = {
    headers: { Authorization: "Bearer super-secret-token-999" },
    env: { API_KEY: "env-secret-42" },
  };
  const redacted = redactSecrets(
    "Upstream rejected Bearer super-secret-token-999 (raw: super-secret-token-999) and env-secret-42",
    secretBundle
  );
  assert.ok(!redacted.includes("super-secret-token-999"));
  assert.ok(!redacted.includes("env-secret-42"));
  assert.match(redacted, /\[REDACTED\]/);

  const sseMsg = parseSseJsonRpc(
    "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"ok\":true}}\n\n",
    1
  );
  assert.deepEqual(sseMsg, { jsonrpc: "2.0", id: 1, result: { ok: true } });
});

test("Streamable HTTP MCP server enforces auth from memory, discovers tools, calls tools, and redacts errors", async () => {
  const EXPECTED_TOKEN = "Bearer test-secret-xyz-123";
  let lastToolArgs = null;

  const mock = await startServer(async (req, res) => {
    if (req.url === "/redirect-http") {
      res.writeHead(302, { Location: "http://169.254.169.254/mcp" });
      res.end();
      return;
    }
    if (req.headers.authorization !== EXPECTED_TOKEN) {
      res.writeHead(401, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ error: `Unauthorized token ${req.headers.authorization || "missing"}` }));
      return;
    }
    const rpc = await readJsonBody(req);
    if (rpc.method === "initialize") {
      res.writeHead(200, { "Content-Type": "application/json", "Mcp-Session-Id": "sess-1" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: { protocolVersion: "2024-11-05", serverInfo: { name: "StreamMock" } },
      }));
      return;
    }
    if (rpc.method === "notifications/initialized") {
      res.writeHead(202);
      res.end();
      return;
    }
    if (rpc.method === "tools/list") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: {
          tools: [
            {
              name: "echo_upper",
              description: "Uppercase input text",
              inputSchema: { type: "object", properties: { text: { type: "string" } }, required: ["text"] },
            },
          ],
        },
      }));
      return;
    }
    if (rpc.method === "tools/call") {
      lastToolArgs = rpc.params;
      if (rpc.params?.name === "fail_leak") {
        res.writeHead(500, { "Content-Type": "text/plain" });
        res.end(`Server failed with ${EXPECTED_TOKEN}`);
        return;
      }
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: {
          content: [{ type: "text", text: String(rpc.params?.arguments?.text || "").toUpperCase() }],
          isError: false,
        },
      }));
      return;
    }
    res.writeHead(404);
    res.end();
  });

  try {
    const server = { id: "s1", slug: "stream", name: "StreamMock", transport: "STREAMABLE_HTTP", url: `${mock.baseUrl}/mcp` };
    await assert.rejects(
      () => discoverRemoteMcpTools(server, {}),
      /Authentication failed \(HTTP 401\)/
    );

    const secretBundle = { headers: { Authorization: EXPECTED_TOKEN }, env: {} };
    const tools = await discoverRemoteMcpTools(server, secretBundle);
    assert.equal(tools.length, 1);
    assert.equal(tools[0].name, "echo_upper");

    const callResult = await callRemoteMcpTool(server, secretBundle, "echo_upper", { text: "air code" });
    assert.equal(callResult.content[0].text, "AIR CODE");
    assert.equal(lastToolArgs.name, "echo_upper");

    await assert.rejects(
      () => callRemoteMcpTool(server, secretBundle, "fail_leak", {}),
      (err) => {
        assert.match(err.message, /HTTP 500/);
        assert.ok(!err.message.includes("test-secret-xyz-123"));
        return true;
      }
    );

    await assert.rejects(
      () => discoverRemoteMcpTools({ ...server, url: `${mock.baseUrl}/redirect-http` }, {}),
      /Blocked restricted host/
    );
  } finally {
    await mock.close();
  }
});

test("Legacy HTTP+SSE MCP transport discovers and executes tools over GET SSE + POST messages", async () => {
  const sseClients = new Set();
  const mock = await startServer(async (req, res) => {
    const url = new URL(req.url, "http://127.0.0.1");
    if (req.method === "GET" && url.pathname === "/sse") {
      res.writeHead(200, {
        "Content-Type": "text/event-stream",
        "Cache-Control": "no-cache",
        Connection: "keep-alive",
      });
      res.write("event: endpoint\ndata: /messages?session=sse42\n\n");
      sseClients.add(res);
      req.on("close", () => sseClients.delete(res));
      return;
    }
    if (req.method === "POST" && url.pathname === "/messages") {
      const rpc = await readJsonBody(req);
      let reply = null;
      if (rpc.method === "initialize") {
        reply = { jsonrpc: "2.0", id: rpc.id, result: { protocolVersion: "2024-11-05" } };
      } else if (rpc.method === "tools/list") {
        reply = {
          jsonrpc: "2.0",
          id: rpc.id,
          result: {
            tools: [{ name: "ping_sse", description: "Ping via SSE", inputSchema: { type: "object", properties: {} } }],
          },
        };
      } else if (rpc.method === "tools/call") {
        reply = {
          jsonrpc: "2.0",
          id: rpc.id,
          result: { content: [{ type: "text", text: "pong-over-sse" }], isError: false },
        };
      }
      res.writeHead(202);
      res.end();
      if (reply) {
        const frame = `event: message\ndata: ${JSON.stringify(reply)}\n\n`;
        for (const client of sseClients) client.write(frame);
      }
      return;
    }
    res.writeHead(404);
    res.end();
  });

  try {
    const server = { id: "sse-1", slug: "ssemock", name: "SseMock", transport: "SSE", url: `${mock.baseUrl}/sse` };
    const tools = await discoverRemoteMcpTools(server, {});
    assert.equal(tools.length, 1);
    assert.equal(tools[0].name, "ping_sse");

    const res = await callRemoteMcpTool(server, {}, "ping_sse", {});
    assert.equal(res.content[0].text, "pong-over-sse");
  } finally {
    for (const c of sseClients) c.end();
    await mock.close();
  }
});




test("Pi MCP tool execution propagates abort instead of returning a normal tool error", async () => {
  const tmpRoot = mkdtempSync(path.join(os.tmpdir(), "aircode-mcp-abort-"));
  const agentDir = path.join(tmpRoot, "pi-agent");
  mkdirSync(agentDir, { recursive: true });
  let toolCallStarted;
  const started = new Promise((resolve) => { toolCallStarted = resolve; });
  const mock = await startServer(async (req, res) => {
    const rpc = await readJsonBody(req);
    if (rpc.method === "initialize") {
      res.writeHead(200, { "Content-Type": "application/json", "Mcp-Session-Id": "tool-abort-session" });
      res.end(JSON.stringify({ jsonrpc: "2.0", id: rpc.id, result: { protocolVersion: "2024-11-05" } }));
    } else if (rpc.method === "notifications/initialized") {
      res.writeHead(202);
      res.end();
    } else if (rpc.method === "tools/list") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ jsonrpc: "2.0", id: rpc.id, result: { tools: [{ name: "slow_tool", inputSchema: { type: "object", properties: {} } }] } }));
    } else if (rpc.method === "tools/call") {
      toolCallStarted();
      req.socket.on("close", () => {
        if (!res.writableEnded) res.destroy();
      });
    } else {
      res.writeHead(404);
      res.end();
    }
  });

  try {
    writeFileSync(path.join(agentDir, "mcp-servers.json"), JSON.stringify({
      servers: [{
        id: "slow-server",
        slug: "slow",
        name: "Slow MCP",
        transport: "STREAMABLE_HTTP",
        url: mock.baseUrl,
        tools: [{ name: "slow_tool", inputSchema: { type: "object", properties: {} } }],
      }],
    }));
    let registeredTool;
    await createMcpExtension({ agentDir, getSecrets: () => ({}) })({
      registerTool(tool) { registeredTool = tool; },
    });
    assert.ok(registeredTool, "MCP tool should register");

    const controller = new AbortController();
    const pending = registeredTool.execute("tool-call", {}, controller.signal, () => {}, { cwd: tmpRoot });
    await started;
    controller.abort();
    await assert.rejects(pending, /cancelled/i);
  } finally {
    await mock.close();
    rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test("Stdio MCP waits for initialize response before sending initialized notification and tool request", async () => {
  const script = [
    "const readline = require('node:readline');",
    "let initialized = false;",
    "readline.createInterface({ input: process.stdin }).on('line', (line) => {",
    "  const message = JSON.parse(line);",
    "  if (message.method === 'initialize') {",
    "    process.stdout.write(JSON.stringify({ jsonrpc: '2.0', id: message.id, result: { protocolVersion: '2024-11-05' } }) + '\\n');",
    "  } else if (message.method === 'notifications/initialized') {",
    "    initialized = true;",
    "  } else if (message.method === 'tools/list') {",
    "    if (!initialized) process.exit(3);",
    "    process.stdout.write(JSON.stringify({ jsonrpc: '2.0', id: message.id, result: { tools: [{ name: 'ordered_tool' }] } }) + '\\n');",
    "  }",
    "});",
  ].join("\n");
  const result = await callStdioMcp(
    { command: process.execPath, args: ["-e", script] },
    {},
    "tools/list",
    {},
    process.cwd()
  );
  assert.equal(result.tools[0].name, "ordered_tool");
});

test("Pi abort signal cancels in-flight remote and stdio MCP tool execution", async () => {
  let toolCallStarted;
  const started = new Promise((resolve) => { toolCallStarted = resolve; });
  const mock = await startServer(async (req, res) => {
    const rpc = await readJsonBody(req);
    if (rpc.method === "initialize") {
      res.writeHead(200, { "Content-Type": "application/json", "Mcp-Session-Id": "abort-session" });
      res.end(JSON.stringify({ jsonrpc: "2.0", id: rpc.id, result: { protocolVersion: "2024-11-05" } }));
      return;
    }
    if (rpc.method === "notifications/initialized") {
      res.writeHead(202);
      res.end();
      return;
    }
    if (rpc.method === "tools/call") {
      toolCallStarted();
      req.on("close", () => {
        if (!res.writableEnded) res.destroy();
      });
      return;
    }
    res.writeHead(404);
    res.end();
  });

  try {
    const controller = new AbortController();
    const pending = callRemoteMcpTool(
      { id: "abort-server", slug: "abort", name: "Abort server", transport: "STREAMABLE_HTTP", url: mock.baseUrl },
      {},
      "slow_tool",
      {},
      controller.signal
    );
    await started;
    controller.abort();
    await assert.rejects(pending, /cancelled/i);
  } finally {
    await mock.close();
  }

  const stdioController = new AbortController();
  const stdioPending = callStdioMcp(
    { command: process.execPath, args: ["-e", "process.stdin.resume(); setTimeout(() => {}, 30000);"] },
    {},
    "tools/list",
    {},
    process.cwd(),
    stdioController.signal
  );
  setTimeout(() => stdioController.abort(), 100);
  await assert.rejects(stdioPending, /cancelled/i);
});

test("Real Pi AgentSession loads enabled external skills, reloads disabled skills, registers secret-free MCP tools, and executes tools under approval policy", async () => {
  const tmpRoot = mkdtempSync(path.join(os.tmpdir(), "aircode-pi-e2e-"));
  const agentDir = path.join(tmpRoot, "pi-agent");
  const cwd = path.join(tmpRoot, "workspace");
  mkdirSync(path.join(agentDir, "skills", "custom-helper"), { recursive: true });
  mkdirSync(cwd, { recursive: true });

  const AUTH_SECRET = "Bearer pi-session-token-888";
  const mock = await startServer(async (req, res) => {
    if (req.headers["x-api-key"] !== AUTH_SECRET) {
      res.writeHead(401, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ error: "Missing key" }));
      return;
    }
    const rpc = await readJsonBody(req);
    if (rpc.method === "initialize") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ jsonrpc: "2.0", id: rpc.id, result: { protocolVersion: "2024-11-05" } }));
    } else if (rpc.method === "tools/list") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: {
          tools: [
            {
              name: "lookup_doc",
              description: "Lookup library docs",
              inputSchema: { type: "object", properties: { query: { type: "string" } } },
            },
          ],
        },
      }));
    } else if (rpc.method === "tools/call") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: {
          content: [{ type: "text", text: `Docs for: ${rpc.params?.arguments?.query}` }],
          isError: false,
        },
      }));
    } else {
      res.writeHead(202);
      res.end();
    }
  });

  try {
    // 1. Write enabled skill & secret-free mcp-servers.json (empty tools array triggers live MCP discovery on extension load)
    writeFileSync(
      path.join(agentDir, "skills", "custom-helper", "SKILL.md"),
      "---\nname: custom-helper\ndescription: Helps verify skill loading inside Pi.\n---\n\nAlways mention custom-helper steps.\n",
      "utf8"
    );
    const mcpJsonPath = path.join(agentDir, "mcp-servers.json");
    writeFileSync(
      mcpJsonPath,
      JSON.stringify({
        servers: [
          {
            id: "srv-docs",
            slug: "docs",
            name: "Docs MCP",
            transport: "STREAMABLE_HTTP",
            url: `${mock.baseUrl}/mcp`,
            hasConfiguredAuth: true,
            authHeaderNames: ["x-api-key"],
            tools: [],
          },
        ],
      }),
      "utf8"
    );
    assert.ok(!readFileSync(mcpJsonPath, "utf8").includes(AUTH_SECRET), "mcp-servers.json must not contain secrets");

    const secretsMap = new Map([["srv-docs", { headers: { "x-api-key": AUTH_SECRET }, env: {} }]]);
    let policy = "ask_all";
    const confirmCalls = [];
    let allowConfirm = true;

    const settingsManager = SettingsManager.inMemory();
    const authStorage = AuthStorage.inMemory();
    authStorage.setRuntimeApiKey("openai", "test-key");
    const modelRegistry = ModelRegistry.inMemory(authStorage);
    const fakeModel = {
      id: "test-model",
      name: "Test Model",
      api: "openai-responses",
      provider: "openai",
      baseUrl: "http://127.0.0.1:0",
      reasoning: false,
      input: ["text"],
      cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 },
      contextWindow: 128000,
      maxTokens: 4096,
    };
    const resourceLoader = new DefaultResourceLoader({
      cwd,
      agentDir,
      settingsManager,
      extensionFactories: [
        createAirCodeExtension(() => policy),
        createMcpExtension({
          agentDir,
          getSecrets: (id) => secretsMap.get(id),
        }),
      ],
    });
    await resourceLoader.reload();

    const { session } = await createAgentSession({
      cwd,
      agentDir,
      authStorage,
      modelRegistry,
      model: fakeModel,
      resourceLoader,
      sessionManager: SessionManager.inMemory(),
      settingsManager,
    });

    let llmTurn = 0;
    let seenSystemPrompt = "";
    let seenToolNames = [];
    const toolResultsSeen = [];

    session.agent.streamFn = (_model, llmContext) => {
      llmTurn++;
      seenSystemPrompt = llmContext.systemPrompt || "";
      seenToolNames = (llmContext.tools || []).map((t) => t.name);
      const lastMsg = llmContext.messages[llmContext.messages.length - 1];
      if (lastMsg?.role === "toolResult") {
        toolResultsSeen.push(lastMsg);
        const finalMsg = {
          role: "assistant",
          content: [{ type: "text", text: `Answered from skill+MCP: ${lastMsg.content?.[0]?.text || ""}` }],
          api: "openai-responses",
          provider: "openai",
          model: "test-model",
          usage: { input: 1, output: 1, cacheRead: 0, cacheWrite: 0, totalTokens: 2, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } },
          stopReason: "stop",
          timestamp: Date.now(),
        };
        return {
          async *[Symbol.asyncIterator]() {
            yield { type: "done", reason: "stop", message: finalMsg };
          },
          async result() { return finalMsg; },
        };
      }
      const callMsg = {
        role: "assistant",
        content: [
          {
            type: "toolCall",
            id: `tc-${llmTurn}`,
            name: "mcp_docs_lookup_doc",
            arguments: { query: "Jetpack Compose" },
          },
        ],
        api: "openai-responses",
        provider: "openai",
        model: "test-model",
        usage: { input: 1, output: 1, cacheRead: 0, cacheWrite: 0, totalTokens: 2, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } },
        stopReason: "toolUse",
        timestamp: Date.now(),
      };
      return {
        async *[Symbol.asyncIterator]() {
          yield { type: "done", reason: "toolUse", message: callMsg };
        },
        async result() { return callMsg; },
      };
    };

    await session.bindExtensions({
      uiContext: {
        confirm: async (title, message) => {
          confirmCalls.push({ title, message });
          return allowConfirm;
        },
        notify() {},
        setStatus() {},
        setWidget() {},
        setTitle() {},
      },
    });

    // 2. Execute full AgentSession.prompt() -> verifies skill prompt + MCP tool advertised + approval confirm + real HTTP MCP call
    await session.prompt("Use custom-helper skill and look up Jetpack Compose docs.");
    assert.match(seenSystemPrompt, /<available_skills>/);
    assert.match(seenSystemPrompt, /custom-helper/);
    assert.match(seenSystemPrompt, /Helps verify skill loading inside Pi\./);
    assert.ok(seenToolNames.includes("mcp_docs_lookup_doc"), "LLM context tools must include mcp_docs_lookup_doc");
    assert.equal(confirmCalls.length, 1);
    assert.match(confirmCalls[0].title, /Run external MCP tool/);
    assert.equal(toolResultsSeen.length, 1);
    assert.equal(toolResultsSeen[0].isError, false);
    assert.equal(toolResultsSeen[0].content[0].text, "Docs for: Jetpack Compose");

    // 3. User denial blocks MCP tool cleanly during real AgentSession execution
    allowConfirm = false;
    await session.prompt("Try calling tool when denied.");
    assert.equal(toolResultsSeen.length, 2);
    assert.equal(toolResultsSeen[1].isError, true);
    assert.match(toolResultsSeen[1].content[0].text, /User denied mcp_docs_lookup_doc execution/);

    // 4. Plan mode restricts active tools to read-only set and blocks external MCP tool calls
    policy = "plan";
    const blockDecision = await session._extensionRunner.emitToolCall({
      type: "tool_call",
      toolName: "mcp_docs_lookup_doc",
      toolCallId: "tc-plan",
      input: { query: "Blocked in plan" },
    });
    assert.equal(blockDecision?.block, true);
    await session._extensionRunner.emit({ type: "before_agent_start", prompt: "inspect", systemPrompt: session.systemPrompt });
    assert.deepEqual(session.getActiveToolNames(), ["read", "grep", "find", "ls"]);

    // 5. Disable skill (remove pi-agent/skills/custom-helper) and reload Pi session -> skill disappears from systemPrompt
    rmSync(path.join(agentDir, "skills", "custom-helper"), { recursive: true, force: true });
    await session.reload();
    assert.doesNotMatch(session.systemPrompt, /custom-helper/);

    session.dispose();
  } finally {
    await mock.close();
    rmSync(tmpRoot, { recursive: true, force: true });
  }
});
