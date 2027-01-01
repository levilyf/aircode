import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { createReadToolDefinition } from "../node_modules/@mariozechner/pi-coding-agent/dist/core/tools/read.js";
import { createWriteToolDefinition } from "../node_modules/@mariozechner/pi-coding-agent/dist/core/tools/write.js";
import { createEditToolDefinition } from "../node_modules/@mariozechner/pi-coding-agent/dist/core/tools/edit.js";
import { createLsToolDefinition } from "../node_modules/@mariozechner/pi-coding-agent/dist/core/tools/ls.js";

const signal = new AbortController().signal;
const execute = (tool, args) => tool.execute("test-call", args, signal, () => {}, {});

test("Pi write creates parent directories and writes exact UTF-8 contents", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-write-"));
  try {
    const tool = createWriteToolDefinition(cwd);
    await execute(tool, { path: "nested/example.txt", content: "hello π\n" });
    assert.equal(readFileSync(path.join(cwd, "nested/example.txt"), "utf8"), "hello π\n");
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi read returns exact text and reports missing files", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-read-"));
  try {
    writeFileSync(path.join(cwd, "example.txt"), "first\nsecond\n");
    const tool = createReadToolDefinition(cwd);
    const result = await execute(tool, { path: "example.txt" });
    assert.equal(result.content.map((part) => part.text ?? "").join(""), "first\nsecond\n");
    await assert.rejects(() => execute(tool, { path: "missing.txt" }), /ENOENT|not found|cannot access/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi edit applies exact replacements and rejects ambiguous matches", async () => {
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

    writeFileSync(file, "same same");
    await assert.rejects(() => execute(tool, {
      path: "example.txt",
      edits: [{ oldText: "same", newText: "different" }],
    }), /unique|ambiguous|match/i);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});

test("Pi ls lists directories, files and dotfiles", async () => {
  const cwd = mkdtempSync(path.join(os.tmpdir(), "aircode-ls-"));
  try {
    mkdirSync(path.join(cwd, "folder"));
    writeFileSync(path.join(cwd, "visible.txt"), "visible");
    writeFileSync(path.join(cwd, ".hidden"), "hidden");
    const tool = createLsToolDefinition(cwd);
    const result = await execute(tool, { path: "." });
    const output = result.content.map((part) => part.text ?? "").join("");
    assert.match(output, /folder\//);
    assert.match(output, /visible[.]txt/);
    assert.match(output, /[.]hidden/);
  } finally {
    rmSync(cwd, { recursive: true, force: true });
  }
});
