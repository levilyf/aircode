import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { mkdtempSync, mkdirSync, writeFileSync, rmSync, readFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import {
  DefaultResourceLoader,
  ModelRegistry,
  ModelRuntime,
  SessionManager,
  SettingsManager,
  createAgentSession,
} from "@earendil-works/pi-coding-agent";
import { AuthStorage } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/auth-storage.js";
import { InMemoryCodingAgentModelsStore } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/models-store.js";
import { createAirCodeExtension } from "../aircode-approval-extension.mjs";
import { createMcpBridge } from "../aircode-mcp-bridge.mjs";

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

test("Real Pi 1.12.0 AgentSession loads skills, disables built-in mcp extension, exposes secret-free bridge MCP tools directly, and gates calls under approval policy", async () => {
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
    if (req.method === "GET") {
      res.writeHead(200, { "Content-Type": "text/event-stream" });
      res.end();
      return;
    }
    const rpc = await readJsonBody(req);
    if (rpc.method === "initialize") {
      res.writeHead(200, { "Content-Type": "application/json", "Mcp-Session-Id": "sess-e2e" });
      res.end(JSON.stringify({
        jsonrpc: "2.0",
        id: rpc.id,
        result: {
          protocolVersion: "2025-03-26",
          capabilities: { tools: {} },
          serverInfo: { name: "Docs MCP", version: "1.0.0" },
        },
      }));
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

  const secretsMap = new Map();
  const bridge = createMcpBridge({
    agentDir,
    getSecrets: (id) => secretsMap.get(id),
  });
  try {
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

    secretsMap.set("srv-docs", { headers: { "x-api-key": AUTH_SECRET }, env: {} });
    await bridge.syncSecrets();

    let policy = "ask_all";
    const confirmCalls = [];
    let allowConfirm = true;

    const settingsManager = SettingsManager.inMemory();
    const authStorage = AuthStorage.inMemory();
    const modelRuntime = await ModelRuntime.create({
      authStorage,
      modelsStore: new InMemoryCodingAgentModelsStore(),
    });
    await modelRuntime.setRuntimeApiKey("openai", "test-key");
    const modelRegistry = new ModelRegistry(modelRuntime);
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
      disabledBuiltinExtensions: ["mcp"],
      extensionFactories: [
        createAirCodeExtension(() => policy),
        bridge.extensionFactory,
      ],
    });
    await resourceLoader.reload();

    const { session } = await createAgentSession({
      cwd,
      agentDir,
      authStorage,
      modelRuntime,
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

    const { createAssistantMessageEventStream } = await import(
      "../node_modules/@earendil-works/pi-ai/dist/utils/event-stream.js"
    );
    const makeStream = (msg, reason) => {
      const stream = createAssistantMessageEventStream();
      stream.push({ type: "done", reason, message: msg });
      return stream;
    };

    session.agent.streamFunction = (_model, llmContext, options) => {
      llmTurn++;
      seenSystemPrompt = llmContext.systemPrompt || options?.systemPrompt || session.systemPrompt || "";
      seenToolNames = (llmContext.tools || options?.tools || []).map((t) => t.name);
      if (seenToolNames.length === 0) {
        seenToolNames = session.getActiveToolNames();
      }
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
        return makeStream(finalMsg, "stop");
      }
      const mcpToolName = seenToolNames.find((n) => n.includes("lookup_doc")) || "mcp__docs__lookup_doc";
      const callMsg = {
        role: "assistant",
        content: [
          {
            type: "toolCall",
            id: `tc-${llmTurn}`,
            name: mcpToolName,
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
      return makeStream(callMsg, "toolUse");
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

    await session.prompt("Use custom-helper skill and look up Jetpack Compose docs.");
    assert.match(seenSystemPrompt, /<available_skills>/);
    assert.match(seenSystemPrompt, /custom-helper/);
    assert.match(seenSystemPrompt, /Helps verify skill loading inside Pi\./);
    const exposedToolName = seenToolNames.find((n) => n.includes("lookup_doc"));
    assert.ok(exposedToolName, `Expected direct MCP tool lookup_doc in ${JSON.stringify(seenToolNames)}`);
    assert.equal(confirmCalls.length, 1);
    assert.match(confirmCalls[0].title, /Run external MCP tool/);
    assert.equal(toolResultsSeen.length, 1);
    assert.equal(toolResultsSeen[0].isError, false);
    assert.equal(toolResultsSeen[0].content[0].text, "Docs for: Jetpack Compose");

    allowConfirm = false;
    await session.prompt("Try calling tool when denied.");
    assert.equal(toolResultsSeen.length, 2);
    assert.equal(toolResultsSeen[1].isError, true);
    assert.match(toolResultsSeen[1].content[0].text, /User denied .* execution/);

    policy = "plan";
    const blockDecision = await session._extensionRunner.emitToolCall({
      type: "tool_call",
      toolName: exposedToolName,
      toolCallId: "tc-plan",
      input: { query: "Blocked in plan" },
    });
    assert.equal(blockDecision?.block, true);
    await session._extensionRunner.emit({ type: "before_agent_start", prompt: "inspect", systemPrompt: session.systemPrompt });
    assert.deepEqual([...session.getActiveToolNames()].sort(), ["find", "grep", "ls", "read"]);

    rmSync(path.join(agentDir, "skills", "custom-helper"), { recursive: true, force: true });
    await session.reload();
    assert.doesNotMatch(session.systemPrompt, /custom-helper/);

    session.dispose();
  } finally {
    await bridge.shutdown();
    mock.server.closeAllConnections?.();
    await mock.close();
    rmSync(tmpRoot, { recursive: true, force: true });
  }
});
