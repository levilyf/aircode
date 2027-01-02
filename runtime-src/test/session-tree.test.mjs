import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { SessionManager } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/session-manager.js";

test("Pi session tree preserves branches and navigation leaf", () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-session-tree-"));
  try {
    const sessionsDir = path.join(root, "sessions");
    const manager = SessionManager.create(root, sessionsDir);
    manager.appendMessage({
      role: "user",
      content: [{ type: "text", text: "first" }],
      timestamp: Date.now(),
    });
    const firstId = manager.getLeafId();
    manager.appendMessage({
      role: "assistant",
      content: [{ type: "text", text: "answer one" }],
      timestamp: Date.now(),
    });
    const assistantId = manager.getLeafId();

    manager.branch(firstId);
    manager.appendMessage({
      role: "assistant",
      content: [{ type: "text", text: "answer two" }],
      timestamp: Date.now(),
    });

    const tree = manager.getTree();
    assert.equal(tree.length, 1);
    assert.equal(tree[0].entry.id, firstId);
    assert.equal(tree[0].children.length, 2);
    assert.notEqual(manager.getLeafId(), assistantId);
    assert.equal(manager.buildSessionContext().messages.length, 2);

    const forkFile = manager.createBranchedSession(assistantId);
    assert.ok(forkFile);
    const fork = SessionManager.open(forkFile, sessionsDir);
    assert.equal(fork.buildSessionContext().messages.length, 2);
    assert.equal(fork.getSessionId(), manager.getSessionId());
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
