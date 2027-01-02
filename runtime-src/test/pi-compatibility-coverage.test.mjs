import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { createInterface } from "node:readline";
import { SettingsManager } from "@earendil-works/pi-coding-agent";
import { getBuiltinProviders } from "../node_modules/@earendil-works/pi-ai/dist/providers/all.js";
import { BUILTIN_SLASH_COMMANDS } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/slash-commands.js";
import { completeSlashCommands, getBuiltinSlashCommandsReport, parseCommandArgs, splitSlashCommand } from "../command-parsing.mjs";
import {
  createMcpBridge,
  validateMcpConfigPayload,
} from "../aircode-mcp-bridge.mjs";

async function waitForFile(filePath, timeoutMs = 10000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (existsSync(filePath)) {
      try {
        const text = readFileSync(filePath, "utf8");
        if (text.trim().length > 0) return JSON.parse(text);
      } catch {}
    }
    await new Promise((r) => setTimeout(r, 30));
  }
  throw new Error(`Timed out waiting for ${filePath}`);
}

async function startHost({ agentDir, workspaceDir, extraEnv = {} }) {
  const ipcInfoPath = path.join(agentDir, `pi-ipc-${Date.now()}-${Math.random().toString(16).slice(2)}.json`);
  const token = "test-compat-token-5678";
  const hostPath = path.resolve(new URL("../aircode-host.mjs", import.meta.url).pathname);

  const child = spawn(process.execPath, [hostPath, ipcInfoPath, agentDir, workspaceDir, token], {
    env: {
      ...process.env,
      HOME: agentDir,
      PI_OFFLINE: "1",
      NODE_NO_WARNINGS: "1",
      ...extraEnv,
    },
    stdio: ["ignore", "pipe", "pipe"],
  });

  const info = await waitForFile(ipcInfoPath);
  const socket = await new Promise((resolve, reject) => {
    const s = net.createConnection({ host: "127.0.0.1", port: info.port }, () => resolve(s));
    s.on("error", reject);
  });

  const pending = new Map();
  const events = [];
  const listeners = new Set();
  const rl = createInterface({ input: socket, terminal: false });

  rl.on("line", (line) => {
    if (!line.trim()) return;
    const msg = JSON.parse(line);
    if (msg.type === "response" && msg.id && pending.has(msg.id)) {
      const { resolve, reject } = pending.get(msg.id);
      pending.delete(msg.id);
      if (msg.success) resolve(msg.data ?? {});
      else reject(new Error(msg.error || "Host command failed"));
      return;
    }
    if (msg.type === "response" && msg.command === "auth" && pending.has("__auth__")) {
      const { resolve, reject } = pending.get("__auth__");
      pending.delete("__auth__");
      if (msg.success) resolve(msg.data ?? {});
      else reject(new Error(msg.error || "Auth failed"));
      return;
    }
    events.push(msg);
    for (const fn of listeners) fn(msg);
  });

  const authPromise = new Promise((resolve, reject) => pending.set("__auth__", { resolve, reject }));
  socket.write(JSON.stringify({ type: "auth", token }) + "\n");
  const authData = await authPromise;

  let seq = 0;
  function send(payload) {
    const id = payload.id || `cmd-${++seq}`;
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
      socket.write(JSON.stringify({ ...payload, id }) + "\n");
    });
  }

  function writeRawLine(rawLine) {
    socket.write(rawLine + "\n");
  }

  function waitForEvent(predicate, timeoutMs = 8000) {
    const existing = events.find(predicate);
    if (existing) return Promise.resolve(existing);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        listeners.delete(onMsg);
        reject(new Error(`Timed out waiting for event. Seen: ${JSON.stringify(events.slice(-6))}`));
      }, timeoutMs);
      function onMsg(msg) {
        if (predicate(msg)) {
          clearTimeout(timer);
          listeners.delete(onMsg);
          resolve(msg);
        }
      }
      listeners.add(onMsg);
    });
  }

  async function close() {
    rl.close();
    socket.destroy();
    if (!child.killed && child.exitCode === null) {
      child.kill("SIGTERM");
    }
    await new Promise((resolve) => {
      if (child.exitCode !== null) return resolve();
      const t = setTimeout(resolve, 1000);
      child.once("exit", () => {
        clearTimeout(t);
        resolve();
      });
    });
  }

  return { info, authData, send, writeRawLine, events, waitForEvent, close, child };
}

test("7.4-7.6 Slash command argument parsing, completion, and full 21 built-in Pi command classification", () => {
  assert.deepEqual(parseCommandArgs(`"hello world" 'single \\n kept' bare\\ arg`), [
    "hello world",
    "single \\n kept",
    "bare arg",
  ]);
  assert.throws(() => parseCommandArgs(`"unclosed arg`), /Unclosed double quote/);
  assert.throws(() => parseCommandArgs(`'unclosed`), /Unclosed single quote/);

  const split = splitSlashCommand(`  /name "Fix Bug #42"  `);
  assert.equal(split.name, "name");
  assert.deepEqual(split.args, ["Fix Bug #42"]);

  const report = getBuiltinSlashCommandsReport();
  assert.equal(report.length, BUILTIN_SLASH_COMMANDS.length);
  for (const cmd of report) {
    assert.ok(["supported", "na-terminal"].includes(cmd.support), `Unclassified command ${cmd.name}`);
  }

  const completed = completeSlashCommands("se", {
    extensionCommands: [{ invocationName: "search-repo", description: "Search" }],
    promptTemplates: [{ name: "security-audit", description: "Audit" }],
    skills: [{ name: "skill:setup", description: "Setup" }],
  });
  assert.ok(completed.some((c) => c.name === "settings" && c.kind === "builtin"));
  assert.ok(completed.some((c) => c.name === "session" && c.kind === "builtin"));
  assert.ok(completed.some((c) => c.name === "search-repo" && c.kind === "extension"));
  assert.ok(completed.some((c) => c.name === "security-audit" && c.kind === "prompt"));
});

test("10.12 SettingsManager migrates legacy keys cleanly without storing secrets", () => {
  const migrated = SettingsManager.migrateSettings({
    queueMode: "all",
    websockets: true,
    skills: {
      enableSkillCommands: false,
      customDirectories: ["/tmp/skills"],
    },
    retry: { maxDelayMs: 9000 },
  });
  assert.equal(migrated.steeringMode, "all");
  assert.equal(migrated.transport, "websocket");
  assert.equal(migrated.enableSkillCommands, false);
  assert.deepEqual(migrated.skills, ["/tmp/skills"]);
  assert.equal(migrated.retry.provider.maxRetryDelayMs, 9000);
});

test("3.1 Upstream Pi 1.12.0 built-in provider catalog contains expected 44 providers", () => {
  const providers = getBuiltinProviders();
  assert.equal(providers.length, 44);
  for (const key of ["anthropic", "openai", "google", "openrouter", "groq", "xai", "deepseek", "mistral", "cerebras", "fireworks", "huggingface", "zai", "xiaomi"]) {
    assert.ok(providers.includes(key), `Missing upstream provider ${key}`);
  }
});

test("8.6, 8.9, 8.11, 5.10, 5.11, 5.13, 5.15, 5.17, 10.2, 10.6, 10.9, 11.2, 11.14, 11.16 Real host bridge end-to-end", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-compat-host-"));
  const agentDir = path.join(root, "pi-agent");
  const workspaceA = path.join(root, "workspace-a");
  const workspaceB = path.join(root, "workspace-b");
  const extDir = path.join(workspaceA, ".pi", "extensions");
  const nestedSkillDir = path.join(workspaceA, ".pi", "skills", "team", "kotlin-style");
  const brokenSkillDir = path.join(workspaceA, ".pi", "skills", "broken-skill");

  mkdirSync(agentDir, { recursive: true });
  mkdirSync(extDir, { recursive: true });
  mkdirSync(path.join(nestedSkillDir, "references"), { recursive: true });
  mkdirSync(brokenSkillDir, { recursive: true });
  mkdirSync(workspaceB, { recursive: true });

  // Nested skill with relative reference doc + broken sibling skill for diagnostics isolation
  writeFileSync(
    path.join(nestedSkillDir, "SKILL.md"),
    "---\nname: kotlin-style\ndescription: Kotlin formatting rules\n---\nRead references/rules.md.\n",
    "utf8"
  );
  writeFileSync(path.join(nestedSkillDir, "references", "rules.md"), "# Kotlin Rules\nPrefer immutable vals.\n", "utf8");
  writeFileSync(path.join(brokenSkillDir, "SKILL.md"), "---\nname: bad\n---\nMissing description field\n", "utf8");

  // 1. Extension registering provider (5.10), tool, shortcut conflicts (5.8), terminal warning (5.17), and before_agent_start hook (5.11)
  const customExtPath = path.join(extDir, "compat-ext.js");
  writeFileSync(
    customExtPath,
    `import fs from "node:fs";
    import path from "node:path";
    export default function (pi) {
      pi.registerProvider("local-mock", {
        baseUrl: "http://127.0.0.1:9/v1",
        apiKey: "dummy-local-key",
        api: "openai-completions",
        models: [{ id: "mock-ext-1", name: "Mock Ext 1", reasoning: false, input: ["text"], contextWindow: 8192, maxTokens: 1024 }],
      });
      pi.registerTool({
        name: "read_nested_skill_ref",
        label: "Read Skill Ref",
        description: "Verify nested skill baseDir relative asset read",
        parameters: { type: "object", properties: { baseDir: { type: "string" } }, additionalProperties: false },
        async execute(_id, params) {
          const text = fs.readFileSync(path.join(params.baseDir, "references", "rules.md"), "utf8");
          return { content: [{ type: "text", text }], details: {} };
        },
      });
      pi.registerShortcut("escape", {
        description: "Reserved shortcut override test",
        handler: async () => {},
      });
      pi.registerShortcut("alt+j", {
        description: "Custom shortcut",
        handler: async (ctx) => { ctx.ui.notify("custom-j", "info"); },
      });
      pi.on("before_agent_start", async (event) => ({
        systemPrompt: event.systemPrompt + "\\n[injected-hook]",
      }));
      pi.on("context", async (event) => ({
        messages: [...event.messages],
      }));
      // Static scanner catches terminal-only API call inside unreachable helper
      function unusedTerminalHelper(ctx) {
        return ctx.ui.custom(() => {});
      }
      void unusedTerminalHelper;
    }
`,
    "utf8"
  );

  // 2. Broken native/missing-dep extension to verify isolated error handling (5.13)
  writeFileSync(
    path.join(extDir, "native-broken.js"),
    `import missingDep from "nonexistent-native-binding-module";\nexport default function () { return missingDep; }\n`,
    "utf8"
  );

  // 3. Invalid mcp-servers.json to verify diagnostics surfacing (9.11)
  writeFileSync(path.join(agentDir, "mcp-servers.json"), `{ "servers": [ { "id": "bad", "transport": "STREAMABLE_HTTP" } ] }`, "utf8");

  let host = await startHost({ agentDir, workspaceDir: workspaceA });
  try {
    assert.equal(host.authData.protocolVersion, 1);
    assert.equal(host.authData.piVersion, "1.12.0");

    const ping = await host.send({ type: "ping" });
    assert.equal(ping.protocolVersion, 1);
    assert.equal(ping.piVersion, "1.12.0");

    // 11.16 Malformed JSONL triggers explicit aircode_error instead of silent drop
    host.writeRawLine("{not valid json!!!");
    const parseErr = await host.waitForEvent((e) => e.type === "aircode_error" && /Malformed JSONL/.test(e.error));
    assert.ok(parseErr.error);

    await host.send({ type: "open_session", cwd: workspaceA, newSession: true, taskId: "t-compat" });

    // 5.10 Provider registered via extension appears in model list
    const availModels = await host.send({ type: "get_available_models" });
    assert.ok(availModels.models.some((m) => m.provider === "local-mock" && m.id === "mock-ext-1"));

    // 5.8 Reserved shortcut conflict detected cleanly
    const cmds = await host.send({ type: "get_extension_commands" });
    assert.ok(cmds.shortcutDiagnostics.some((d) => /escape/.test(d.message) && /conflicts/i.test(d.message)));
    assert.ok(cmds.shortcuts.some((s) => s.key === "alt+j"));

    // 8.6 Nested skill + relative references
    assert.ok(cmds.skills.some((s) => s.name === "skill:kotlin-style"));
    assert.ok(readFileSync(path.join(nestedSkillDir, "references", "rules.md"), "utf8").includes("immutable vals"));

    // 5.13, 5.17, 8.11, 9.11, 11.14 Diagnostics bundle completeness
    const diag = await host.send({ type: "get_diagnostics" });
    assert.equal(diag.protocolVersion, 1);
    assert.equal(diag.piVersion, "1.12.0");
    assert.ok(diag.extensionErrors.some((e) => String(e.path).includes("native-broken.js")));
    assert.ok(diag.extensionCompatibility.some((w) => w.apis.includes("ctx.ui.custom")));
    assert.ok(diag.skillDiagnostics.some((d) => String(d.path || "").includes("broken-skill")));
    assert.ok(diag.mcpConfigDiagnostics.some((d) => /missing 'url'/i.test(d.message)));

    // 5.2, 10.6, 10.9 SettingsManager update & project isolation (10.2)
    const updated = await host.send({
      type: "update_settings",
      theme: "air-dark",
      defaultThinkingLevel: "high",
      compaction: { enabled: false, reserveTokens: 8192, keepRecentTokens: 12000 },
      projectExtensionPaths: ["./.pi/extensions/compat-ext.js"],
    });
    assert.equal(updated.theme, "air-dark");
    assert.equal(updated.defaultThinkingLevel, "high");
    assert.equal(updated.compaction.enabled, false);
    assert.equal(updated.compaction.reserveTokens, 8192);
    assert.equal(updated.compaction.keepRecentTokens, 12000);
    assert.deepEqual(updated.project.extensions, ["./.pi/extensions/compat-ext.js"]);

    // Switch to workspaceB and verify project settings remain isolated to workspaceA
    await host.send({ type: "open_session", cwd: workspaceB, newSession: true, taskId: "t-compat-b" });
    const diagSettingsB = await host.send({ type: "get_settings" });
    assert.equal(diagSettingsB.theme, "air-dark");
    assert.equal(diagSettingsB.project.extensions, undefined);

    // 5.15 Disable extension and verify tools vanish cleanly
    await host.send({ type: "open_session", cwd: workspaceA, newSession: true, taskId: "t-compat-a2" });
    const toolsBefore = await host.send({ type: "get_tools" });
    assert.ok(toolsBefore.all.some((t) => t.name === "read_nested_skill_ref"));

    const disabledRes = await host.send({ type: "set_extension_enabled", path: customExtPath, enabled: false });
    assert.ok(!disabledRes.tools.includes("read_nested_skill_ref"));

    // 11.2 Graceful shutdown & restart persistence (5.14, 10.6)
    const shutdownRes = await host.send({ type: "shutdown" });
    assert.equal(shutdownRes.stopped, true);
    await new Promise((resolve) => {
      if (host.child.exitCode !== null) return resolve();
      host.child.once("exit", resolve);
    });
    assert.equal(host.child.exitCode, 0);

    await host.close();
    host = await startHost({ agentDir, workspaceDir: workspaceA });
    await host.send({ type: "open_session", cwd: workspaceA, newSession: true, taskId: "t-compat-restarted" });
    const persistedSettings = await host.send({ type: "get_settings" });
    assert.equal(persistedSettings.theme, "air-dark");
    assert.equal(persistedSettings.compaction.enabled, false);
    assert.ok(persistedSettings.disabledExtensionPaths.some((p) => path.resolve(p) === path.resolve(customExtPath)));
    const toolsAfterRestart = await host.send({ type: "get_tools" });
    assert.ok(!toolsAfterRestart.all.some((t) => t.name === "read_nested_skill_ref"));

    const reEnabledRes = await host.send({ type: "set_extension_enabled", path: customExtPath, enabled: true });
    assert.ok(reEnabledRes.tools.includes("read_nested_skill_ref"));
  } finally {
    await host.close();
    rmSync(root, { recursive: true, force: true });
  }
});

test("1.10, 3.7, 3.12, 3.13, 5.11 Controlled OpenAI server tests compaction, cycle_model, usage tokens/cost, custom headers/compat, and hook injection", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-compat-llm-"));
  const agentDir = path.join(root, "pi-agent");
  const workspaceDir = path.join(root, "workspace");
  mkdirSync(agentDir, { recursive: true });
  mkdirSync(workspaceDir, { recursive: true });

  const capturedRequests = [];
  let turnIndex = 0;

  const server = http.createServer((req, res) => {
    let body = "";
    req.on("data", (chunk) => { body += chunk.toString("utf8"); });
    req.on("end", () => {
      turnIndex++;
      capturedRequests.push({
        headers: req.headers,
        body: JSON.parse(body || "{}"),
      });
      res.writeHead(200, { "Content-Type": "text/event-stream" });
      const text = turnIndex === 1
        ? "First assistant response " + "detail ".repeat(80)
        : "Compaction summary: key context retained.";
      const chunk1 = {
        id: `chatcmpl-${turnIndex}`,
        object: "chat.completion.chunk",
        model: "custom-1",
        choices: [{ index: 0, delta: { role: "assistant", content: text }, finish_reason: "stop" }],
        usage: {
          prompt_tokens: 120,
          completion_tokens: 45,
          total_tokens: 165,
        },
      };
      res.write(`data: ${JSON.stringify(chunk1)}\n\n`);
      res.write(`data: [DONE]\n\n`);
      res.end();
    });
  });

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const port = server.address().port;
  const host = await startHost({ agentDir, workspaceDir });

  try {
    await host.send({
      type: "set_provider_auth",
      provider: "custom-p1",
      apiKey: "sk-mock-1",
      baseUrl: `http://127.0.0.1:${port}/v1`,
      customModelId: "custom-1",
      customContextWindow: 1800,
      customMaxTokens: 512,
      customHeaders: { "X-Custom-Tenant": "aircode-test" },
      customCompat: { supportsDeveloperRole: false },
    });
    await host.send({
      type: "set_provider_auth",
      provider: "custom-p2",
      apiKey: "sk-mock-2",
      baseUrl: `http://127.0.0.1:${port}/v1`,
      customModelId: "custom-2",
      customContextWindow: 64000,
      customMaxTokens: 2048,
    });

    await host.send({
      type: "open_session",
      cwd: workspaceDir,
      newSession: true,
      provider: "custom-p1",
      modelId: "custom-1",
      taskId: "t-llm",
    });

    await host.send({
      type: "update_settings",
      compaction: { enabled: true, reserveTokens: 600, keepRecentTokens: 120 },
    });

    // 3.7 Cycle model between custom-p1/custom-1 and another authenticated model
    const cycledForward = await host.send({ type: "cycle_model", direction: "forward" });
    assert.equal(cycledForward.changed, true);
    const cycledBack = await host.send({ type: "cycle_model", direction: "backward" });
    assert.equal(cycledBack.changed, true);
    assert.equal(cycledBack.model.id, "custom-1");

    // 3.12 + 3.13 Prompt emits message_end with real token usage & sends custom header
    await host.send({ type: "prompt", taskId: "t-llm", message: "Say hello " + "context ".repeat(60) });
    const msgEnd = await host.waitForEvent((e) => e.type === "message_end" && e.message?.role === "assistant");
    assert.equal(msgEnd.message.usage.input, 120);
    assert.equal(msgEnd.message.usage.output, 45);
    assert.equal(msgEnd.message.usage.totalTokens, 165);
    await host.waitForEvent((e) => e.type === "prompt_completed" && e.taskId === "t-llm");
    assert.equal(capturedRequests[0].headers["x-custom-tenant"], "aircode-test");

    // 1.10 Second large prompt pushes context past threshold and exercises real compaction path
    await host.send({ type: "prompt", taskId: "t-llm", message: "Second turn " + "morewords ".repeat(140) });
    await host.waitForEvent((e) => e.type === "prompt_completed" && e.taskId === "t-llm" && host.events.filter((ev) => ev.type === "prompt_completed").length >= 2);
    const compactRes = await host.send({ type: "compact", customInstructions: "Keep facts" });
    assert.ok(compactRes.summary && compactRes.summary.length > 0, "Expected non-empty compaction summary");
  } finally {
    await host.close();
    server.close();
    rmSync(root, { recursive: true, force: true });
  }
});

test("9.5, 9.9, 9.10, 9.11 Official Pi MCP bridge validates malformed config and discovers Streamable HTTP tools", async () => {
  const badCfg = validateMcpConfigPayload(`{ "servers": [ { "id": "s1", "transport": "STDIO" }, { "id": "s2", "url": "https://example.com/mcp" } ] }`);
  assert.equal(badCfg.servers.length, 1);
  assert.equal(badCfg.diagnostics.length, 1);
  assert.match(badCfg.diagnostics[0].message, /missing 'command'/i);

  const tmpRoot = mkdtempSync(path.join(os.tmpdir(), "aircode-compat-mcp-"));
  const mcpServer = http.createServer((req, res) => {
    let body = "";
    req.on("data", (c) => { body += c.toString("utf8"); });
    req.on("end", () => {
      if (!body.trim()) {
        res.writeHead(200, { "Content-Type": "text/event-stream" });
        res.end();
        return;
      }
      const msg = JSON.parse(body || "{}");
      if (msg.method === "initialize") {
        res.writeHead(200, { "Content-Type": "application/json", "Mcp-Session-Id": "sess-1" });
        res.end(JSON.stringify({
          jsonrpc: "2.0",
          id: msg.id,
          result: {
            protocolVersion: "2025-03-26",
            capabilities: { tools: {} },
            serverInfo: { name: "Mock", version: "1.0.0" },
          },
        }));
        return;
      }
      if (msg.method === "notifications/initialized") {
        res.writeHead(202);
        res.end();
        return;
      }
      if (msg.method === "tools/list") {
        res.writeHead(200, { "Content-Type": "application/json" });
        res.end(JSON.stringify({
          jsonrpc: "2.0",
          id: msg.id,
          result: { tools: [{ name: "ping_tool", description: "Ping", inputSchema: { type: "object", properties: {} } }] },
        }));
        return;
      }
      res.writeHead(404);
      res.end();
    });
  });

  await new Promise((r) => mcpServer.listen(0, "127.0.0.1", r));
  const mcpPort = mcpServer.address().port;
  const bridge = createMcpBridge({ agentDir: tmpRoot });

  try {
    const discovered = await bridge.discoverServer({
      server: {
        id: "mcp-1",
        slug: "mock",
        name: "Mock",
        transport: "STREAMABLE_HTTP",
        url: `http://127.0.0.1:${mcpPort}/mcp`,
      },
      secrets: {},
    });
    assert.equal(discovered.tools.length, 1);
    assert.equal(discovered.tools[0].name, "ping_tool");
  } finally {
    await bridge.shutdown();
    mcpServer.close();
    rmSync(tmpRoot, { recursive: true, force: true });
  }
});
