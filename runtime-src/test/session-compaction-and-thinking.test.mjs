import test from "node:test";
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import http from "node:http";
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
        // retry
      }
    }
    await new Promise((r) => setTimeout(r, 30));
  }
  throw new Error(`Timed out waiting for ${filePath}`);
}

async function startHostClient({ agentDir, workspaceDir }) {
  const ipcInfoPath = path.join(agentDir, "pi-ipc.json");
  const token = "test-ipc-token-5678";
  const hostPath = path.resolve(new URL("../aircode-host.mjs", import.meta.url).pathname);

  const child = spawn(process.execPath, [hostPath, ipcInfoPath, agentDir, workspaceDir, token], {
    env: { ...process.env, HOME: agentDir, PI_OFFLINE: "1", NODE_NO_WARNINGS: "1" },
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
  await authPromise;

  let seq = 0;
  function send(payload) {
    const id = payload.id || `cmd-${++seq}`;
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
      socket.write(JSON.stringify({ ...payload, id }) + "\n");
    });
  }

  function waitForEvent(predicate, timeoutMs = 8000) {
    const existing = events.find(predicate);
    if (existing) return Promise.resolve(existing);
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        listeners.delete(onMsg);
        reject(new Error(`Timed out waiting for event. Last events: ${JSON.stringify(events.slice(-8))}`));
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

  return { send, events, waitForEvent, close };
}

function sendSse(res, chunks) {
  res.writeHead(200, { "Content-Type": "text/event-stream", "Cache-Control": "no-cache" });
  for (const chunk of chunks) {
    res.write(`data: ${JSON.stringify(chunk)}\n\n`);
  }
  res.write("data: [DONE]\n\n");
  res.end();
}

test("Real aircode-host custom OpenAI-compatible capabilities, multi-step tool loop, thinking, image validation, steer/follow-up, abort, and session lifecycle", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-host-loop-"));
  const agentDir = path.join(root, "pi-agent");
  const workspaceDir = path.join(root, "workspace");
  mkdirSync(agentDir, { recursive: true });
  mkdirSync(workspaceDir, { recursive: true });
  writeFileSync(path.join(workspaceDir, "note.txt"), "hello-from-workspace\n", "utf8");

  const requests = [];
  let holdStream = false;
  let releaseHold = null;

  const llmServer = http.createServer(async (req, res) => {
    const rawBody = await new Promise((resolve) => {
      const parts = [];
      req.on("data", (c) => parts.push(c));
      req.on("end", () => resolve(Buffer.concat(parts).toString("utf8")));
    });
    const body = JSON.parse(rawBody || "{}");
    requests.push(body);

    if (holdStream) {
      res.writeHead(200, { "Content-Type": "text/event-stream", "Cache-Control": "no-cache" });
      res.write(`data: ${JSON.stringify({ id: "c-hold", choices: [{ index: 0, delta: { role: "assistant", content: "Working " } }] })}\n\n`);
      await new Promise((resolve) => { releaseHold = resolve; });
      res.write(`data: ${JSON.stringify({ id: "c-hold", choices: [{ index: 0, delta: { content: "done." }, finish_reason: "stop" }], usage: { prompt_tokens: 10, completion_tokens: 4, total_tokens: 14 } })}\n\n`);
      res.write("data: [DONE]\n\n");
      res.end();
      return;
    }

    const lastMsg = body.messages?.[body.messages.length - 1];
    if (lastMsg?.role === "tool") {
      return sendSse(res, [
        { id: "c-2", choices: [{ index: 0, delta: { role: "assistant", reasoning_content: "Read completed." } }] },
        { id: "c-2", choices: [{ index: 0, delta: { content: `Observed: ${lastMsg.content}` }, finish_reason: "stop" }], usage: { prompt_tokens: 20, completion_tokens: 8, total_tokens: 28 } },
      ]);
    }

    const userText = typeof lastMsg?.content === "string"
      ? lastMsg.content
      : JSON.stringify(lastMsg?.content || "");

    if (userText.includes("inspect-file") && !userText.includes("<conversation>") && !userText.includes("summariz")) {
      return sendSse(res, [
        { id: "c-1", choices: [{ index: 0, delta: { role: "assistant", reasoning_content: "Need to read note.txt first." } }] },
        {
          id: "c-1",
          choices: [{
            index: 0,
            delta: {
              tool_calls: [{ index: 0, id: "tc-read-1", type: "function", function: { name: "read", arguments: JSON.stringify({ path: "note.txt" }) } }],
            },
            finish_reason: "tool_calls",
          }],
          usage: { prompt_tokens: 12, completion_tokens: 6, total_tokens: 18 },
        },
      ]);
    }

    return sendSse(res, [
      { id: "c-3", choices: [{ index: 0, delta: { role: "assistant", content: `Echo:${userText.slice(0, 60)}` }, finish_reason: "stop" }], usage: { prompt_tokens: 5, completion_tokens: 5, total_tokens: 10 } },
    ]);
  });

  await new Promise((resolve) => llmServer.listen(0, "127.0.0.1", resolve));
  const llmUrl = `http://127.0.0.1:${llmServer.address().port}/v1`;
  const client = await startHostClient({ agentDir, workspaceDir });

  try {
    // 1. Register custom vision + reasoning model
    await client.send({
      type: "set_provider_auth",
      provider: "openai-compatible",
      apiKey: "test-custom-key",
      baseUrl: llmUrl,
      customModelId: "custom-vision-reasoner",
      customSupportsReasoning: true,
      customSupportsImages: true,
      customContextWindow: 64000,
      customMaxTokens: 4096,
    });
    await client.send({ type: "set_approval_policy", policy: "auto_all" });

    const modelsResp = await client.send({ type: "get_available_models" });
    const customModel = modelsResp.models.find((m) => m.provider === "openai-compatible" && m.id === "custom-vision-reasoner");
    assert.ok(customModel);
    assert.equal(customModel.reasoning, true);
    assert.deepEqual(customModel.input, ["text", "image"]);
    assert.equal(customModel.contextWindow, 64000);
    assert.equal(customModel.maxTokens, 4096);

    // 2. Open session with reasoning model, test thinking levels & unsupported level error
    const opened = await client.send({
      type: "open_session",
      cwd: workspaceDir,
      newSession: true,
      provider: "openai-compatible",
      modelId: "custom-vision-reasoner",
      taskId: "task-loop-1",
    });
    assert.ok(opened.sessionId);

    const thinking = await client.send({ type: "get_thinking_levels" });
    assert.equal(thinking.supportsThinking, true);
    assert.ok(thinking.availableThinkingLevels.includes("medium"));

    const updatedThinking = await client.send({ type: "set_thinking_level", level: "medium" });
    assert.equal(updatedThinking.thinkingLevel, "medium");

    await assert.rejects(
      () => client.send({ type: "set_thinking_level", level: "invalid_tier" }),
      /Unsupported thinking level/
    );

    // 3. Multi-step tool turn + thinking delta + tool execution + prompt_completed
    await client.send({ type: "prompt", taskId: "task-loop-1", message: "Please inspect-file" });
    const agentEnd = await client.waitForEvent((e) => e.type === "agent_end" && e.taskId === "task-loop-1");
    assert.ok(agentEnd);
    await client.waitForEvent((e) => e.type === "prompt_completed" && e.taskId === "task-loop-1" && e.isStreaming === false);

    assert.ok(
      client.events.some((e) =>
        e.type === "message_update" &&
        e.assistantMessageEvent?.type === "thinking_delta" &&
        String(e.assistantMessageEvent?.delta).includes("Need to read")
      ),
      "Expected thinking_delta inside Pi message_update"
    );
    assert.ok(client.events.some((e) => e.type === "tool_execution_start" && e.toolName === "read"));
    assert.ok(client.events.some((e) => e.type === "tool_execution_end" && e.toolName === "read" && e.isError === false));
    assert.ok(
      client.events.some((e) =>
        e.type === "message_update" &&
        e.assistantMessageEvent?.type === "text_delta" &&
        String(e.assistantMessageEvent?.delta).includes("hello-from-workspace")
      ),
      "Expected text_delta inside Pi message_update"
    );

    // 4. Steer + follow-up during an active stream
    client.events.length = 0;
    holdStream = true;
    await client.send({ type: "prompt", taskId: "task-loop-1", message: "long task" });
    await client.waitForEvent((e) =>
      e.type === "message_update" &&
      e.assistantMessageEvent?.type === "text_delta" &&
      e.assistantMessageEvent?.delta === "Working "
    );
    await client.send({ type: "steer", taskId: "task-loop-1", message: "steer-msg" });
    await client.send({ type: "follow_up", taskId: "task-loop-1", message: "followup-msg" });
    const midState = await client.send({ type: "get_state" });
    assert.equal(midState.pendingMessageCount, 2);
    holdStream = false;
    releaseHold();
    await client.waitForEvent((e) => e.type === "agent_end" && e.taskId === "task-loop-1");

    const seenTexts = requests.map((r) => JSON.stringify(r.messages[r.messages.length - 1] || ""));
    assert.ok(seenTexts.some((t) => t.includes("steer-msg")), "Steering message should be sent in turn");
    assert.ok(seenTexts.some((t) => t.includes("followup-msg")), "Follow-up message should be delivered");

    // 5. Image input succeeds on vision model, fails cleanly on text-only model
    const promptCompletedBeforeImage = client.events.filter((x) => x.type === "prompt_completed").length;
    await client.send({
      type: "prompt",
      taskId: "task-loop-1",
      message: "Check image",
      images: [{ type: "image", data: "AAAA", mimeType: "image/png" }],
    });
    await client.waitForEvent(
      (e) => e.type === "prompt_completed" && e.isStreaming === false &&
        client.events.filter((x) => x.type === "prompt_completed").length > promptCompletedBeforeImage
    );

    await client.send({
      type: "set_provider_auth",
      provider: "openai-compatible",
      apiKey: "test-custom-key",
      baseUrl: llmUrl,
      customModelId: "text-only-custom",
      customSupportsReasoning: false,
      customSupportsImages: false,
    });
    await client.send({ type: "set_model", provider: "openai-compatible", modelId: "text-only-custom" });
    const textOnlyThinking = await client.send({ type: "get_thinking_levels" });
    assert.equal(textOnlyThinking.supportsThinking, false);

    await assert.rejects(
      () => client.send({
        type: "prompt",
        taskId: "task-loop-1",
        message: "Should reject image",
        images: [{ type: "image", data: "AAAA", mimeType: "image/png" }],
      }),
      /does not support image input/
    );

    // 6. Abort mid-stream resolves active turn and keeps session usable
    client.events.length = 0;
    holdStream = true;
    await client.send({ type: "prompt", taskId: "task-loop-1", message: "will be aborted" });
    await client.waitForEvent((e) =>
      e.type === "message_update" &&
      e.assistantMessageEvent?.type === "text_delta" &&
      e.assistantMessageEvent?.delta === "Working "
    );
    await client.send({ type: "abort" });
    holdStream = false;
    if (releaseHold) releaseHold();
    await client.waitForEvent((e) => e.type === "agent_end" && e.taskId === "task-loop-1");
    const postAbortState = await client.send({ type: "get_state" });
    assert.equal(postAbortState.isStreaming, false);

    // 7. Auto-compaction, auto-retry, manual compact, rename, export, tree, fork, import & reopen persistence
    const autoComp = await client.send({ type: "set_auto_compaction", enabled: true });
    assert.equal(autoComp.enabled, true);
    const autoRetry = await client.send({ type: "set_auto_retry", enabled: true });
    assert.equal(autoRetry.enabled, true);
    await client.send({
      type: "update_settings",
      compaction: { enabled: true, reserveTokens: 200, keepRecentTokens: 10 },
    });
    const compactRes = await client.send({ type: "compact", customInstructions: "Keep brief" });
    assert.ok(compactRes.summary);

    await client.send({ type: "set_session_name", name: "Verified Pi Session" });
    const exported = await client.send({ type: "export_session" });
    assert.match(exported.content, /Verified Pi Session/);

    const tree = await client.send({ type: "get_session_tree" });
    assert.ok(tree.leafId);
    assert.ok(Array.isArray(tree.tree) && tree.tree.length > 0);

    const forked = await client.send({ type: "fork_session", leafId: tree.leafId, taskId: "task-fork" });
    assert.ok(forked.sessionId);

    const imported = await client.send({ type: "import_session", content: exported.content, taskId: "task-import" });
    assert.ok(imported.sessionFile);
    const reopenedState = await client.send({ type: "get_state" });
    assert.equal(reopenedState.sessionName, "Verified Pi Session");
    assert.ok(reopenedState.messageCount >= 4);
  } finally {
    await client.close();
    await new Promise((r) => llmServer.close(r));
    rmSync(root, { recursive: true, force: true });
  }
});
