import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const root = new URL("../node_modules/@earendil-works/pi-coding-agent/dist/", import.meta.url);
const exportsSource = readFileSync(new URL("index.js", root), "utf8");
const sessionSource = readFileSync(new URL("core/agent-session.js", root), "utf8");
const sessionManagerSource = readFileSync(new URL("core/session-manager.js", root), "utf8");

test("bundled Pi 1.12.0 exposes the runtime APIs used by Air Code", async () => {
  for (const symbol of [
    "AgentSession",
    "ModelRuntime",
    "ModelRegistry",
    "DefaultResourceLoader",
    "createAgentSession",
    "SessionManager",
    "SettingsManager",
    "parseSessionEntries",
  ]) {
    assert.match(exportsSource, new RegExp(`\\b${symbol}\\b`), `Missing Pi export: ${symbol}`);
  }

  const { AuthStorage } = await import("../node_modules/@earendil-works/pi-coding-agent/dist/core/auth-storage.js");
  assert.equal(typeof AuthStorage.inMemory, "function");

  const { InMemoryCodingAgentModelsStore } = await import("../node_modules/@earendil-works/pi-coding-agent/dist/core/models-store.js");
  assert.equal(typeof InMemoryCodingAgentModelsStore, "function");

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

test("package metadata pins Pi 1.12.0 and declares Node 22.19.0 minimum", async () => {
  const packageJson = JSON.parse(readFileSync(new URL("../node_modules/@earendil-works/pi-coding-agent/package.json", import.meta.url), "utf8"));
  assert.equal(packageJson.version, "1.12.0");
  assert.equal(packageJson.engines.node, ">=22.19.0");

  const mcpPkg = JSON.parse(readFileSync(new URL("../node_modules/@earendil-works/pi-mcp/package.json", import.meta.url), "utf8"));
  assert.equal(mcpPkg.version, "1.12.0");

  const { getBuiltinProviders } = await import("../node_modules/@earendil-works/pi-ai/dist/providers/all.js");
  const { BUILTIN_SLASH_COMMANDS } = await import("../node_modules/@earendil-works/pi-coding-agent/dist/core/slash-commands.js");
  assert.equal(getBuiltinProviders().length, 44);
  assert.equal(BUILTIN_SLASH_COMMANDS.length, 24);
});
