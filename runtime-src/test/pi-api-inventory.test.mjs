import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const root = new URL("../node_modules/@mariozechner/pi-coding-agent/dist/", import.meta.url);
const exportsSource = readFileSync(new URL("index.js", root), "utf8");
const sessionSource = readFileSync(new URL("core/agent-session.js", root), "utf8");
const sessionManagerSource = readFileSync(new URL("core/session-manager.js", root), "utf8");

test("bundled Pi 0.73.1 exposes the runtime APIs used by Air Code", () => {
  for (const symbol of [
    "AgentSession",
    "AuthStorage",
    "ModelRegistry",
    "DefaultResourceLoader",
    "createAgentSession",
    "SessionManager",
    "SettingsManager",
    "parseSessionEntries",
  ]) {
    assert.match(exportsSource, new RegExp(`\\b${symbol}\\b`), `Missing Pi export: ${symbol}`);
  }

  for (const method of [
    "prompt", "steer", "followUp", "abort", "setModel", "cycleModel",
    "setThinkingLevel", "cycleThinkingLevel", "getAvailableThinkingLevels",
    "supportsThinking", "compact", "setAutoCompactionEnabled",
    "setAutoRetryEnabled", "clearQueue", "getSessionStats", "getContextUsage",
    "setSessionName", "navigateTree", "getAllTools", "getActiveToolNames",
  ]) {
    assert.match(sessionSource, new RegExp(`(?:async )?${method}\\s*\\(`), `Missing AgentSession API: ${method}`);
  }

  for (const method of ["getTree", "branch", "createBranchedSession", "getBranch"]) {
    assert.match(sessionManagerSource, new RegExp(`${method}\\s*\\(`), `Missing SessionManager API: ${method}`);
  }
});

test("package metadata pins Pi 0.73.1 and declares Node 20.6.0 minimum", () => {
  const packageJson = JSON.parse(readFileSync(new URL("../node_modules/@mariozechner/pi-coding-agent/package.json", import.meta.url), "utf8"));
  assert.equal(packageJson.version, "0.73.1");
  assert.equal(packageJson.engines.node, ">=20.6.0");
});
