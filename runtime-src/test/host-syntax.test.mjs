import test from "node:test";
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const files = [
  "../aircode-host.mjs",
  "../aircode-approval-extension.mjs",
  "../aircode-mcp-bridge.mjs",
  "../command-parsing.mjs",
  "../session-import.mjs",
  "../session-transition.mjs",
  "../image-input-validation.mjs",
  "../agent-event-routing.mjs",
];

for (const relativePath of files) {
  test(`Node syntax: ${relativePath}`, () => {
    const file = fileURLToPath(new URL(relativePath, import.meta.url));
    const result = spawnSync(process.execPath, ["--check", file], { encoding: "utf8" });
    assert.equal(result.status, 0, result.stderr || result.stdout || `Syntax check failed: ${relativePath}`);
  });
}
