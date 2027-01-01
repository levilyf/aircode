import test from "node:test";
import assert from "node:assert/strict";
import { normalizeImportedSession } from "../session-import.mjs";

function validSession() {
  return [
    { type: "session", version: 3, id: "old-session", timestamp: "2026-01-01T00:00:00.000Z", cwd: "/old" },
    { type: "message", id: "entry-1", parentId: null, timestamp: "2026-01-01T00:00:01.000Z", message: { role: "user", content: [{ type: "text", text: "hello" }] } },
  ].map((entry) => JSON.stringify(entry)).join("\n") + "\n";
}

test("import assigns a fresh session id and preserves message entries", () => {
  const result = normalizeImportedSession(validSession(), "/target/workspace");
  const entries = result.content.trim().split(/\r?\n/).map((line) => JSON.parse(line));
  assert.notEqual(result.sessionId, "old-session");
  assert.equal(entries[0].id, result.sessionId);
  assert.equal(entries[0].cwd, "/target/workspace");
  assert.equal(entries[1].id, "entry-1");
  assert.equal(result.entryCount, 1);
});

test("import rejects malformed JSONL lines", () => {
  assert.throws(() => normalizeImportedSession(validSession() + "{bad json}\n"), /malformed or missing session header/);
});

test("import rejects duplicate entry ids", () => {
  const content = validSession() + JSON.stringify({
    type: "message", id: "entry-1", parentId: "entry-1",
    timestamp: "2026-01-01T00:00:02.000Z",
    message: { role: "assistant", content: [{ type: "text", text: "duplicate" }] },
  }) + "\n";
  assert.throws(() => normalizeImportedSession(content), /duplicate entry ids/);
});

test("import rejects files without exactly one first-line session header", () => {
  const content = JSON.stringify({ type: "message", id: "entry-1" }) + "\n";
  assert.throws(() => normalizeImportedSession(content), /missing session header/);
});
