import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { createReadToolDefinition } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/tools/read.js";
import { createWriteToolDefinition } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/tools/write.js";
import { createEditToolDefinition } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/tools/edit.js";
import { createLsToolDefinition } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/tools/ls.js";
import { createBashToolDefinition } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/tools/bash.js";
import { createAirCodeExtension } from "../aircode-approval-extension.mjs";

const signal = new AbortController().signal;
const execute = (tool, args, customSignal = signal, onUpdate = () => {}) =>
  tool.execute("test-call", args, customSignal, onUpdate, {
    sessionManager: {
      getSessionId: () => "test-session",
      getSessionFile: () => undefined,
    },
  });

test("Pi write creates parent directories and writes exact UTF-8 contents", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-write-"));
  try {
    const tool = createWriteToolDefinition(cwd);
    await execute(tool, { path: "nested/example.txt", content: "hello π\n" });
    assert.equal(readFileSync(path.join(cwd, "nested/example.txt"), "utf8"), "hello π\n");
    await execute(tool, { path: "nested/example.txt", content: "replaced\n" });
    assert.equal(readFileSync(path.join(cwd, "nested/example.txt"), "utf8"), "replaced\n");
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi read handles normal, empty, large truncated, missing and directory errors", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-read-"));
  try {
    writeFileSync(path.join(cwd, "example.txt"), "first\nsecond\n");
    writeFileSync(path.join(cwd, "empty.txt"), "");
    const largeLines = Array.from({ length: 2600 }, (_, i) => `line-${i + 1}`).join("\n");
    writeFileSync(path.join(cwd, "large.txt"), largeLines);
    mkdirSync(path.join(cwd, "subdir"));

    const tool = createReadToolDefinition(cwd);
    const result = await execute(tool, { path: "example.txt" });
    assert.equal(result.content.map((part) => part.text ?? "").join(""), "first\nsecond\n");

    const empty = await execute(tool, { path: "empty.txt" });
    assert.equal(empty.content.map((part) => part.text ?? "").join(""), "");

    const large = await execute(tool, { path: "large.txt" });
    const largeText = large.content.map((part) => part.text ?? "").join("");
    assert.match(largeText, /line-1/);
    assert.match(largeText, /Showing lines 1-2000|Use offset=2001/i);

    await assert.rejects(() => execute(tool, { path: "missing.txt" }), /ENOENT|not found|cannot access/i);
    await assert.rejects(() => execute(tool, { path: "subdir" }), /EISDIR|directory/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi edit applies exact replacements and rejects missing or ambiguous matches", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-edit-"));
  try {
    const file = path.join(cwd, "example.txt");
    writeFileSync(file, "before target after\n");
    const tool = createEditToolDefinition(cwd);
    await execute(tool, {
      path: "example.txt",
      edits: [{ oldText: "target", newText: "updated" }],
    });
    assert.equal(readFileSync(file, "utf8"), "before updated after\n");

    await assert.rejects(() => execute(tool, {
      path: "example.txt",
      edits: [{ oldText: "does-not-exist", newText: "x" }],
    }), /could not find|not found/i);

    writeFileSync(file, "same same");
    await assert.rejects(() => execute(tool, {
      path: "example.txt",
      edits: [{ oldText: "same", newText: "different" }],
    }), /unique|ambiguous|match/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi ls lists directories, dotfiles, empty directories, and rejects missing paths", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-ls-"));
  try {
    mkdirSync(path.join(cwd, "folder"));
    mkdirSync(path.join(cwd, "empty-folder"));
    writeFileSync(path.join(cwd, "visible.txt"), "visible");
    writeFileSync(path.join(cwd, ".hidden"), "hidden");
    const tool = createLsToolDefinition(cwd);
    const result = await execute(tool, { path: "." });
    const output = result.content.map((part) => part.text ?? "").join("");
    assert.match(output, /folder\//);
    assert.match(output, /visible[.]txt/);
    assert.match(output, /[.]hidden/);

    const emptyRes = await execute(tool, { path: "empty-folder" });
    assert.match(emptyRes.content.map((p) => p.text ?? "").join(""), /\(empty directory\)|^$/i);

    await assert.rejects(() => execute(tool, { path: "nonexistent" }), /ENOENT|not found|does not exist/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi bash executes in cwd, streams stdout/stderr, preserves non-zero exit errors, and supports abort", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-bash-"));
  try {
    const tool = createBashToolDefinition(cwd);
    const updates = [];
    const ok = await execute(
      tool,
      { command: "pwd && echo out-line && echo err-line >&2" },
      signal,
      (u) => updates.push(u.content.map((p) => p.text ?? "").join(""))
    );
    const okText = ok.content.map((p) => p.text ?? "").join("");
    assert.ok(okText.includes(cwd) || okText.includes(path.basename(cwd)), "Expected cwd in bash output");
    assert.match(okText, /out-line/);
    assert.match(okText, /err-line/);
    assert.ok(updates.length >= 1, "Expected streaming bash partial updates");

    const failed = await execute(tool, { command: "echo fail-msg >&2 && exit 7" });
    assert.equal(failed.isError, true);
    assert.equal(failed.structuredContent?.exit_code, 7);
    assert.match(failed.content.map((p) => p.text ?? "").join(""), /Command exited with code 7/);

    const abortController = new AbortController();
    const pending = execute(tool, { command: "sleep 15" }, abortController.signal);
    setTimeout(() => abortController.abort(), 80);
    await assert.rejects(pending, /aborted/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Air Code grep and find adapters respect exclusions and no-match cases", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-grepfind-"));
  try {
    mkdirSync(path.join(cwd, "src"), { recursive: true });
    mkdirSync(path.join(cwd, "node_modules", "pkg"), { recursive: true });
    writeFileSync(path.join(cwd, "src", "app.kt"), "fun main() {\n  println(\"pi\")\n}\n");
    writeFileSync(path.join(cwd, "node_modules", "pkg", "ignored.js"), "println(\"pi\")\n");

    const tools = new Map();
    createAirCodeExtension(() => "ask_bash")({
      on() {},
      registerTool: (t) => tools.set(t.name, t),
      getAllTools: () => [],
      setActiveTools() {},
    });
    const ctx = { cwd, ui: { confirm: async () => true } };

    const findMatched = await tools.get("find").execute("1", { pattern: "**/*.kt", path: "." }, signal, () => {}, ctx);
    assert.match(findMatched.content[0].text, /src\/app[.]kt/);
    const findIgnored = await tools.get("find").execute("2", { pattern: "*.js", path: "." }, signal, () => {}, ctx);
    assert.doesNotMatch(findIgnored.content[0].text, /ignored[.]js/);

    const grepMiss = await tools.get("grep").execute("3", { pattern: "never_matches_xyz", path: "." }, signal, () => {}, ctx);
    assert.match(grepMiss.content[0].text, /No matches found/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});
