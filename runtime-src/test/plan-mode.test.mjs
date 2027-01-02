import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, writeFileSync, symlinkSync, readFileSync, rmSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { createAirCodeExtension } from "../aircode-approval-extension.mjs";

function harness(getPolicy, cwd, confirm = async () => true) {
  const handlers = new Map();
  const tools = new Map();
  let activeTools = [];
  const pi = {
    on: (name, handler) => handlers.set(name, handler),
    registerTool: (tool) => tools.set(tool.name, tool),
    getAllTools: () => ["read", "bash", "edit", "write", "grep", "find", "ls", "custom"].map((name) => ({ name })),
    getActiveTools: () => [...activeTools],
    setActiveTools: (names) => { activeTools = [...names]; },
  };
  createAirCodeExtension(getPolicy)(pi);
  return { handlers, tools, getActiveTools: () => activeTools, ctx: { cwd, ui: { confirm } } };
}

test("Plan mode activates only the four read-only project tools and restores the normal toolset", async () => {
  let policy = "plan";
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-plan-"));
  try {
    const h = harness(() => policy, root);
    h.handlers.get("before_agent_start")({}, h.ctx);
    assert.deepEqual(h.getActiveTools(), ["read", "grep", "find", "ls"]);
    policy = "ask_all";
    await h.handlers.get("before_agent_start")({}, h.ctx);
    assert.deepEqual(h.getActiveTools(), []);
    // When starting with active tools before entering Plan mode, snapshot restores exact set
    const h2 = harness(() => policy, root);
    h2.handlers.get("before_agent_start"); // registered
    const savedActive = ["read", "bash", "edit", "write", "grep", "find", "ls", "custom"];
    const active = { current: [...savedActive] };
    const handlers2 = new Map();
    createAirCodeExtension(() => policy)({
      on: (name, handler) => handlers2.set(name, handler),
      registerTool: () => {},
      getAllTools: () => savedActive.map((name) => ({ name })),
      getActiveTools: () => [...active.current],
      setActiveTools: (names) => { active.current = [...names]; },
    });
    policy = "plan";
    await handlers2.get("before_agent_start")({}, h2.ctx);
    assert.deepEqual(active.current, ["read", "grep", "find", "ls"]);
    policy = "ask_all";
    await handlers2.get("before_agent_start")({}, h2.ctx);
    assert.deepEqual(active.current, savedActive);
  } finally { rmSync(root, { recursive: true, force: true }); }
});

test("Plan mode blocks every tool outside the exact allowlist", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-plan-"));
  try {
    const h = harness(() => "plan", root);
    const guard = h.handlers.get("tool_call");
    for (const name of ["bash", "write", "edit", "subagent", "custom"]) {
      const result = await guard({ toolName: name, input: {} }, h.ctx);
      assert.equal(result?.block, true, name + " must be blocked");
    }
    for (const name of ["read", "grep", "find", "ls"]) {
      const result = await guard({ toolName: name, input: { path: "." } }, h.ctx);
      assert.equal(result, undefined, name + " must be allowed");
    }
  } finally { rmSync(root, { recursive: true, force: true }); }
});

test("Plan mode rejects parent traversal, absolute paths outside the project, and external symlinks", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-plan-"));
  const outside = mkdtempSync(path.join(os.tmpdir(), "aircode-outside-"));
  try {
    writeFileSync(path.join(outside, "secret.txt"), "private");
    symlinkSync(outside, path.join(root, "escape"), "dir");
    const h = harness(() => "plan", root);
    const guard = h.handlers.get("tool_call");
    for (const candidate of ["../" + path.basename(outside) + "/secret.txt", path.join(outside, "secret.txt"), "escape/secret.txt"]) {
      const result = await guard({ toolName: "read", input: { path: candidate } }, h.ctx);
      assert.equal(result?.block, true, candidate + " must be blocked");
    }
    const findResult = await h.tools.get("find").execute("1", { pattern: "*", path: "../" + path.basename(outside) }, null, null, h.ctx);
    assert.equal(findResult.details?.error, true);
    const grepResult = await h.tools.get("grep").execute("2", { pattern: "private", path: "escape/secret.txt" }, null, null, h.ctx);
    assert.equal(grepResult.details?.error, true);
  } finally { rmSync(root, { recursive: true, force: true }); rmSync(outside, { recursive: true, force: true }); }
});

test("Android inspection adapter contains no shell or filesystem mutation APIs", () => {
  const source = readFileSync(new URL("../aircode-approval-extension.mjs", import.meta.url), "utf8");
  assert.doesNotMatch(source, /node:child_process|spawnSync|execSync|writeFileSync|appendFileSync|mkdirSync|renameSync|unlinkSync|rmSync/);
  const loader = readFileSync(new URL("../node_modules/@earendil-works/pi-coding-agent/dist/core/extensions/loader.js", import.meta.url), "utf8");
  assert.match(loader, /export async function loadExtensionFromFactory/);
  const resourceLoader = readFileSync(new URL("../node_modules/@earendil-works/pi-coding-agent/dist/core/resource-loader.js", import.meta.url), "utf8");
  assert.match(resourceLoader, /<inline:\$\{isNamed \? input\.name : index \+ 1\}>/);
  // Workspace escape & symlink protection is enforced in aircode-approval-extension via realpathSync
  assert.match(source, /realpathSync/);
});

test("Filesystem tools stay inside the workspace in normal approval modes", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-workspace-"));
  const outside = mkdtempSync(path.join(os.tmpdir(), "aircode-outside-"));
  try {
    writeFileSync(path.join(outside, "secret.txt"), "private");
    symlinkSync(outside, path.join(root, "escape"), "dir");
    const h = harness(() => "ask_bash", root);
    const guard = h.handlers.get("tool_call");

    const allowedNewWrite = await guard({
      toolName: "write",
      input: { path: "new-folder/new-file.txt" },
    }, h.ctx);
    assert.equal(allowedNewWrite, undefined);

    for (const [toolName, candidate] of [
      ["read", path.join(outside, "secret.txt")],
      ["edit", "escape/secret.txt"],
      ["write", "escape/new-file.txt"],
      ["grep", "../" + path.basename(outside)],
      ["find", path.join(outside)],
      ["ls", "escape"],
    ]) {
      const result = await guard({ toolName, input: { path: candidate } }, h.ctx);
      assert.equal(result?.block, true, `${toolName} must reject ${candidate}`);
    }
  } finally {
    rmSync(root, { recursive: true, force: true });
    rmSync(outside, { recursive: true, force: true });
  }
});

test("Approval policies gate the intended Pi tools and preserve denial", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-approval-"));
  try {
    let confirmations = 0;
    const h = harness(() => "ask_bash", root, async () => { confirmations++; return true; });
    const guard = h.handlers.get("tool_call");

    assert.equal(await guard({ toolName: "read", input: { path: "." } }, h.ctx), undefined);
    assert.equal(await guard({ toolName: "write", input: { path: "new.txt" } }, h.ctx), undefined);
    assert.equal(await guard({ toolName: "bash", input: { command: "echo safe" } }, h.ctx), undefined);
    assert.equal(confirmations, 1);

    const deny = harness(() => "ask_all", root, async () => false);
    const denied = await deny.handlers.get("tool_call")({
      toolName: "write",
      input: { path: "new.txt" },
    }, deny.ctx);
    assert.equal(denied?.block, true);
    assert.match(denied.reason, /User denied write execution/);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("Auto mode asks once per MCP tool and then reuses that approval", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-auto-"));
  try {
    let confirmations = 0;
    const h = harness(() => "auto_all", root, async () => { confirmations++; return true; });
    const guard = h.handlers.get("tool_call");
    const call = { toolName: "mcp_demo_search", input: { query: "test" } };
    assert.equal(await guard(call, h.ctx), undefined);
    assert.equal(await guard(call, h.ctx), undefined);
    assert.equal(confirmations, 1);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("Android find and grep adapters return bounded, workspace-relative results", async () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-search-"));
  try {
    mkdirSync(path.join(root, "src", "nested"), { recursive: true });
    writeFileSync(path.join(root, "src", "nested", "example.kt"), "first line\nneedle value\nlast line\n");
    writeFileSync(path.join(root, "src", "other.txt"), "no hit here\n");
    const h = harness(() => "ask_bash", root);

    const find = await h.tools.get("find").execute(
      "find-test",
      { pattern: "**/*.kt", path: "." },
      new AbortController().signal,
      () => {},
      h.ctx
    );
    const findText = find.content.map((part) => part.text ?? "").join("");
    assert.match(findText, /src\/nested\/example[.]kt/);

    const grep = await h.tools.get("grep").execute(
      "grep-test",
      { pattern: "needle", path: ".", literal: true },
      new AbortController().signal,
      () => {},
      h.ctx
    );
    const grepText = grep.content.map((part) => part.text ?? "").join("");
    assert.match(grepText, /src\/nested\/example[.]kt:2: needle value/);
    assert.equal(grep.details?.count, 1);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
