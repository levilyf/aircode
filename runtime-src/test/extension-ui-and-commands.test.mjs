import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { createInterface } from "node:readline";

async function waitForFile(filePath, timeoutMs = 10000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (existsSync(filePath)) {
      try {
        const text = readFileSync(filePath, "utf8");
        if (text.trim().length > 0) return JSON.parse(text);
      } catch {
        // retry while host finishes writing
      }
    }
    await new Promise((r) => setTimeout(r, 30));
  }
  throw new Error(`Timed out waiting for ${filePath}`);
}

async function startHostClient({ agentDir, workspaceDir }) {
  const ipcInfoPath = path.join(agentDir, "pi-ipc.json");
  const token = "test-ipc-token-1234";
  const hostPath = path.resolve(new URL("../aircode-host.mjs", import.meta.url).pathname);

  const child = spawn(process.execPath, [hostPath, ipcInfoPath, agentDir, workspaceDir, token], {
    env: {
      ...process.env,
      HOME: agentDir,
      PI_OFFLINE: "1",
      NODE_NO_WARNINGS: "1",
    },
    stdio: ["ignore", "pipe", "pipe"],
  });

  let stderr = "";
  child.stderr.on("data", (chunk) => { stderr += chunk.toString("utf8"); });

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
  await authPromise;

  let seq = 0;
  function send(payload) {
    const id = payload.id || `cmd-${++seq}`;
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
      socket.write(JSON.stringify({ ...payload, id }) + "\n");
    });
  }

  function sendRaw(payload) {
    socket.write(JSON.stringify(payload) + "\n");
  }

  function waitForEvent(predicate, timeoutMs = 5000) {
    const existing = events.find(predicate);
    if (existing) return Promise.resolve(existing);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        listeners.delete(onMsg);
        reject(new Error(`Timed out waiting for event. Seen: ${JSON.stringify(events.slice(-8))}`));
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
    child.kill("SIGTERM");
    await new Promise((resolve) => {
      const t = setTimeout(resolve, 1000);
      child.once("exit", () => {
        clearTimeout(t);
        resolve();
      });
    });
  }

  return { send, sendRaw, events, waitForEvent, close, getStderr: () => stderr };
}

test("Real aircode-host Extension UI bridge, slash commands, conflicts, failure isolation, reload, and prompt_completed", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-host-ext-"));
  const agentDir = path.join(root, "pi-agent");
  const workspaceDir = path.join(root, "workspace");
  const extDir = path.join(workspaceDir, ".pi", "extensions");
  const skillsDir = path.join(agentDir, "skills", "guide-skill");
  const promptsDir = path.join(agentDir, "prompts");

  mkdirSync(extDir, { recursive: true });
  mkdirSync(skillsDir, { recursive: true });
  mkdirSync(promptsDir, { recursive: true });

  writeFileSync(
    path.join(skillsDir, "SKILL.md"),
    "---\nname: guide-skill\ndescription: Skill command test\n---\nFollow guide-skill rules.\n",
    "utf8"
  );
  writeFileSync(
    path.join(promptsDir, "quickcheck.md"),
    "---\ndescription: Quick check template\n---\nCheck project carefully.\n",
    "utf8"
  );

  // Valid extension exercising UI methods, custom tool, slash command & explicit unsupported UI errors
  writeFileSync(
    path.join(extDir, "ui-and-cmds.js"),
    `export default function (pi) {
      pi.registerTool({
        name: "ext_ping",
        label: "Extension Ping",
        description: "Test custom extension tool",
        parameters: { type: "object", properties: { msg: { type: "string" } }, additionalProperties: false },
        async execute(_id, params) {
          return { content: [{ type: "text", text: "pong:" + (params?.msg || "") }], details: {} };
        },
      });

      pi.registerCommand("ui-walkthrough", {
        description: "Exercise supported Extension UI requests",
        handler: async (args, ctx) => {
          ctx.ui.setTitle("Custom Workspace Title");
          ctx.ui.setHeader("Custom Header Banner");
          ctx.ui.setFooter("Custom Footer Banner");
          ctx.ui.setStatus("build", "Building " + args);
          ctx.ui.setWidget("summary", ["Line 1", "Line 2"]);
          ctx.ui.setWorkingMessage("Analyzing extension...");
          ctx.ui.setWorkingVisible(false);
          ctx.ui.setWorkingIndicator("spinner");
          ctx.ui.setHiddenThinkingLabel("Reasoning hidden");
          ctx.ui.setToolsExpanded(true);
          const picked = await ctx.ui.select("Pick target", ["Android", "JVM"]);
          const entered = await ctx.ui.input("Enter tag", "v1.0");
          const ok = await ctx.ui.confirm("Confirm?", "Proceed?");
          ctx.ui.notify("Picked=" + picked + ",Entered=" + entered + ",Confirmed=" + ok + ",Expanded=" + ctx.ui.getToolsExpanded(), "info");
        },
      });

      pi.registerCommand("ui-timeout-cancel", {
        description: "Test confirm timeout and cancel never auto-approve",
        handler: async (_args, ctx) => {
          const timedOut = await ctx.ui.confirm("Timeout check", "Will expire", { timeout: 60 });
          const canceled = await ctx.ui.confirm("Cancel check", "Will cancel");
          ctx.ui.notify("timedOut=" + timedOut + ",canceled=" + canceled, "warning");
        },
      });

      pi.registerCommand("ui-bridged-editor-theme", {
        description: "Exercise bridged editor text, paste, editor dialog, and theme APIs",
        handler: async (_args, ctx) => {
          const initialText = ctx.ui.getEditorText();
          ctx.ui.pasteToEditor("WORLD");
          const afterPaste = ctx.ui.getEditorText();
          const edited = await ctx.ui.editor("Edit Snippet", afterPaste);
          ctx.ui.setEditorText("final:" + (edited ?? ""));
          const afterSet = ctx.ui.getEditorText();
          const themes = ctx.ui.getAllThemes().map((t) => t.name);
          const setOk = ctx.ui.setTheme("dark");
          const activeTheme = ctx.ui.getTheme();
          ctx.ui.notify(
            JSON.stringify({
              initialText,
              afterPaste,
              edited,
              afterSet,
              themesCount: themes.length,
              setOk,
              activeTheme,
            }),
            "info"
          );
        },
      });

      pi.registerShortcut("alt+k", {
        description: "Extension shortcut smoke test",
        handler: async (ctx) => {
          ctx.ui.notify("shortcut:alt+k", "info");
        },
      });

      pi.registerCommand("ui-unsupported", {
        description: "Verify terminal-only UI methods fail explicitly",
        handler: async (_args, ctx) => {
          const errors = [];
          const checks = [
            () => ctx.ui.custom(() => {}),
            () => ctx.ui.addAutocompleteProvider({}),
            () => ctx.ui.setEditorComponent(() => {}),
            () => ctx.ui.getEditorComponent(),
            () => ctx.ui.onTerminalInput(() => {}),
          ];
          for (const fn of checks) {
            try {
              await fn();
              errors.push("UNEXPECTED_SUCCESS");
            } catch (e) {
              errors.push(String(e.message || e));
            }
          }
          const themeRes = ctx.ui.setTheme("nonexistent-terminal-theme");
          ctx.ui.notify("unsupported=" + errors.length + ",theme=" + JSON.stringify(themeRes) + ",allErrors=" + errors.every((x) => /not supported/i.test(x)), "info");
        },
      });
    }
`,
    "utf8"
  );

  // Conflicting command extension + broken extension to test diagnostics & isolation
  writeFileSync(
    path.join(extDir, "conflict.js"),
    `export default function (pi) {
      pi.registerCommand("ui-walkthrough", { description: "Duplicate command", handler: async () => {} });
    }
`,
    "utf8"
  );
  writeFileSync(
    path.join(extDir, "broken.js"),
    `throw new Error("Broken test extension failed on import");\n`,
    "utf8"
  );

  const client = await startHostClient({ agentDir, workspaceDir });
  try {
    const ping = await client.send({ type: "ping" });
    assert.equal(ping.status, "ready");
    assert.ok(ping.nodeVersion);

    const opened = await client.send({
      type: "open_session",
      cwd: workspaceDir,
      newSession: true,
      taskId: "task-ext-1",
    });
    assert.ok(opened.sessionId);

    const cmds = await client.send({ type: "get_extension_commands" });
    const walkthroughCmds = cmds.commands.filter((c) => c.name === "ui-walkthrough");
    assert.equal(walkthroughCmds.length, 2, "Expected duplicate command registrations to both be surfaced");
    assert.deepEqual(walkthroughCmds.map((c) => c.invocationName).sort(), ["ui-walkthrough:1", "ui-walkthrough:2"]);
    assert.ok(cmds.promptTemplates.some((p) => p.name === "quickcheck"));
    assert.ok(cmds.skills.some((s) => s.name === "skill:guide-skill"));

    const tools = await client.send({ type: "get_tools" });
    assert.ok(tools.all.some((t) => t.name === "ext_ping"), "Custom extension tool must register despite broken sibling extension");

    // 1. Run slash command exercising supported Extension UI methods & bidirectional responses
    const walkthroughTarget = walkthroughCmds.find((c) => c.description === "Exercise supported Extension UI requests");
    assert.ok(walkthroughTarget);
    await client.send({ type: "prompt", taskId: "task-ext-1", message: `/${walkthroughTarget.invocationName} alpha` });

    const selectReq = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "select");
    assert.deepEqual(selectReq.options, ["Android", "JVM"]);
    client.sendRaw({ type: "extension_ui_response", id: selectReq.id, value: "Android", cancelled: false });

    const inputReq = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "input");
    client.sendRaw({ type: "extension_ui_response", id: inputReq.id, value: "v2.5", cancelled: false });

    const confirmReq = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "confirm" && e.title === "Confirm?");
    client.sendRaw({ type: "extension_ui_response", id: confirmReq.id, confirmed: true, cancelled: false });

    const notifyDone = await client.waitForEvent((e) =>
      e.type === "extension_ui_request" && e.method === "notify" && String(e.message).includes("Picked=Android")
    );
    assert.equal(notifyDone.message, "Picked=Android,Entered=v2.5,Confirmed=true,Expanded=true");

    const promptCompleted = await client.waitForEvent((e) => e.type === "prompt_completed" && e.taskId === "task-ext-1");
    assert.equal(promptCompleted.isStreaming, false);

    assert.ok(client.events.some((e) => e.method === "setTitle" && e.title === "Custom Workspace Title"));
    assert.ok(client.events.some((e) => e.method === "setHeader" && e.content === "Custom Header Banner"));
    assert.ok(client.events.some((e) => e.method === "setFooter" && e.content === "Custom Footer Banner"));
    assert.ok(client.events.some((e) => e.method === "setStatus" && e.statusKey === "build" && e.statusText === "Building alpha"));
    assert.ok(client.events.some((e) => e.method === "setWidget" && e.widgetKey === "summary"));
    assert.ok(client.events.some((e) => e.method === "setWorkingMessage" && e.message === "Analyzing extension..."));
    assert.ok(client.events.some((e) => e.method === "setWorkingVisible" && e.visible === false));
    assert.ok(client.events.some((e) => e.method === "setWorkingIndicator" && e.indicator === "spinner"));
    assert.ok(client.events.some((e) => e.method === "setHiddenThinkingLabel" && e.label === "Reasoning hidden"));
    assert.ok(client.events.some((e) => e.method === "setToolsExpanded" && e.expanded === true));

    // 2. Verify confirm timeout and cancel both return false
    client.events.length = 0;
    await client.send({ type: "prompt", taskId: "task-ext-1", message: "/ui-timeout-cancel" });
    const cancelReq = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "confirm" && e.title === "Cancel check");
    client.sendRaw({ type: "extension_ui_response", id: cancelReq.id, cancelled: true, confirmed: true });
    const timeoutNotify = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "notify");
    assert.equal(timeoutNotify.message, "timedOut=false,canceled=false");

    // 2.5 Verify bridged editor & theme UI methods + shortcuts
    client.events.length = 0;
    await client.send({ type: "update_editor_state", text: "Hello  End", selectionStart: 6, selectionEnd: 6 });
    await client.send({ type: "prompt", taskId: "task-ext-1", message: "/ui-bridged-editor-theme" });
    const pasteEvent = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "pasteToEditor");
    assert.equal(pasteEvent.resultText, "Hello WORLD End");
    const editorDialog = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "editor");
    assert.equal(editorDialog.prefill, "Hello WORLD End");
    client.sendRaw({ type: "extension_ui_response", id: editorDialog.id, value: "Edited Text", cancelled: false });
    const themeEvent = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "setTheme");
    assert.equal(themeEvent.theme, "air-dark");
    const editorNotify = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "notify");
    const bridgedSummary = JSON.parse(editorNotify.message);
    assert.equal(bridgedSummary.initialText, "Hello  End");
    assert.equal(bridgedSummary.afterPaste, "Hello WORLD End");
    assert.equal(bridgedSummary.afterSet, "final:Edited Text");
    assert.equal(bridgedSummary.setOk.success, true);
    assert.equal(bridgedSummary.activeTheme.name, "air-dark");
    await client.waitForEvent((e) => e.type === "prompt_completed" && e.taskId === "task-ext-1");

    // Trigger extension shortcut via IPC
    client.events.length = 0;
    const cmdsWithShortcuts = await client.send({ type: "get_extension_commands" });
    assert.ok(cmdsWithShortcuts.shortcuts.some((s) => s.key === "alt+k"));
    assert.ok(Array.isArray(cmdsWithShortcuts.builtinCommands) && cmdsWithShortcuts.builtinCommands.length === 24);
    const shortcutRes = await client.send({ type: "trigger_shortcut", key: "alt+k" });
    assert.equal(shortcutRes.handled, true);
    const shortcutNotify = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "notify");
    assert.equal(shortcutNotify.message, "shortcut:alt+k");

    // 3. Verify terminal-only UI methods fail explicitly rather than faking success
    client.events.length = 0;
    await client.send({ type: "prompt", taskId: "task-ext-1", message: "/ui-unsupported" });
    const unsupportedNotify = await client.waitForEvent((e) => e.type === "extension_ui_request" && e.method === "notify");
    assert.match(unsupportedNotify.message, /unsupported=5/);
    assert.match(unsupportedNotify.message, /"success":false/);
    assert.match(unsupportedNotify.message, /allErrors=true/);

    // 4. Reload after deleting conflict/broken files restores single un-suffixed invocationName
    rmSync(path.join(extDir, "conflict.js"), { force: true });
    rmSync(path.join(extDir, "broken.js"), { force: true });
    await client.send({ type: "reload_resources" });
    const cmdsAfterReload = await client.send({ type: "get_extension_commands" });
    assert.equal(
      cmdsAfterReload.commands.filter((c) => c.name === "ui-walkthrough").map((c) => c.invocationName).join(","),
      "ui-walkthrough"
    );
  } finally {
    await client.close();
    rmSync(root, { recursive: true, force: true });
  }
});
