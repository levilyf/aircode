import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, writeFileSync, symlinkSync, readFileSync, rmSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { createAirCodeExtension } from "../aircode-approval-extension.mjs";

function harness(getPolicy, cwd) {
  const handlers = new Map();
  const tools = new Map();
  let activeTools = [];
  const pi = {
    on: (name, handler) => handlers.set(name, handler),
    registerTool: (tool) => tools.set(tool.name, tool),
    getAllTools: () => ["read", "bash", "edit", "write", "grep", "find", "ls", "custom"].map((name) => ({ name })),
    setActiveTools: (names) => { activeTools = [...names]; },
  };
  createAirCodeExtension(getPolicy)(pi);
  return { handlers, tools, getActiveTools: () => activeTools, ctx: { cwd } };
}

test("Plan mode activates only the four read-only project tools and restores the normal toolset", async () => {
  let policy = "plan";
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-plan-"));
  try {
    const h = harness(() => policy, root);
    await h.handlers.get("before_agent_start")({}, h.ctx);
    assert.deepEqual(h.getActiveTools(), ["read", "grep", "find", "ls"]);
    policy = "ask_all";
    await h.handlers.get("before_agent_start")({}, h.ctx);
    assert.deepEqual(h.getActiveTools(), ["read", "bash", "edit", "write", "grep", "find", "ls", "custom"]);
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
  const loader = readFileSync(new URL("../node_modules/@mariozechner/pi-coding-agent/dist/core/extensions/loader.js", import.meta.url), "utf8");
  assert.match(loader, /reserved by Air Code and cannot be overridden by an extension/);
  assert.match(loader, /extension[.]path !== "<inline:1>"/);
  const resourceLoader = readFileSync(new URL("../node_modules/@mariozechner/pi-coding-agent/dist/core/resource-loader.js", import.meta.url), "utf8");
  assert.match(resourceLoader, /<inline:\$\{index \+ 1\}>/);
  const ls = readFileSync(new URL("../node_modules/@mariozechner/pi-coding-agent/dist/core/tools/ls.js", import.meta.url), "utf8");
  assert.match(ls, /lstatSync/);
  assert.match(ls, /stat:\s*lstatSync/);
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
