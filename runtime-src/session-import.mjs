import { randomUUID } from "node:crypto";
import { parseSessionEntries } from "./node_modules/@earendil-works/pi-coding-agent/dist/core/session-manager.js";

const MAX_SESSION_BYTES = 10 * 1024 * 1024;

/**
 * Validate and normalize an imported Pi JSONL session.
 * Returns a fresh session identity while preserving the conversation tree.
 */
export function normalizeImportedSession(content, targetCwd) {
  if (typeof content !== "string" || content.length === 0) {
    throw new Error("Session content cannot be blank");
  }
  if (Buffer.byteLength(content, "utf8") > MAX_SESSION_BYTES) {
    throw new Error("Session import cannot exceed 10 MB");
  }

  const nonEmptyLines = content.trim().split(/\r?\n/).filter((line) => line.trim().length > 0);
  const entries = parseSessionEntries(content);
  const headers = entries.filter((entry) => entry.type === "session");
  const header = entries[0];
  if (entries.length !== nonEmptyLines.length ||
      header?.type !== "session" ||
      typeof header.id !== "string" ||
      headers.length !== 1) {
    throw new Error("Invalid Pi session file: malformed or missing session header");
  }

  const entryIds = entries.map((entry) => entry.id);
  if (entryIds.some((entryId) => typeof entryId !== "string" || !entryId) ||
      new Set(entryIds).size !== entryIds.length) {
    throw new Error("Invalid Pi session file: missing or duplicate entry ids");
  }

  const sessionId = randomUUID();
  const normalized = entries.map((entry) => entry.type === "session"
    ? { ...entry, id: sessionId, timestamp: new Date().toISOString(), cwd: targetCwd || entry.cwd, parentSession: undefined }
    : entry
  );
  return {
    sessionId,
    content: normalized.map((entry) => JSON.stringify(entry)).join("\n") + "\n",
    entryCount: normalized.length - 1,
  };
}
