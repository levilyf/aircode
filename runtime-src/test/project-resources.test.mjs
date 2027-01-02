import test from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { loadProjectContextFiles } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/resource-loader.js";
import { loadSkills } from "../node_modules/@earendil-works/pi-coding-agent/dist/core/skills.js";

test("Pi project context loads global and ancestor instructions in project order", () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-context-"));
  try {
    const agentDir = path.join(root, "agent");
    const project = path.join(root, "project");
    const nested = path.join(project, "module");
    mkdirSync(agentDir, { recursive: true });
    mkdirSync(nested, { recursive: true });
    writeFileSync(path.join(agentDir, "AGENTS.md"), "global rules");
    writeFileSync(path.join(project, "AGENTS.md"), "project rules");
    writeFileSync(path.join(nested, "AGENTS.md"), "module rules");

    const files = loadProjectContextFiles({ cwd: nested, agentDir });
    assert.deepEqual(files.map((file) => file.content), [
      "global rules",
      "project rules",
      "module rules",
    ]);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("Pi global and project skills remain scoped to their intended workspace", () => {
  const root = mkdtempSync(path.join(os.tmpdir(), "aircode-skills-"));
  try {
    const agentDir = path.join(root, "agent");
    const projectA = path.join(root, "project-a");
    const projectB = path.join(root, "project-b");
    const globalSkill = path.join(agentDir, "skills", "global-guide");
    const projectSkill = path.join(projectA, ".pi", "skills", "project-guide");
    mkdirSync(globalSkill, { recursive: true });
    mkdirSync(projectSkill, { recursive: true });
    mkdirSync(projectB, { recursive: true });
    writeFileSync(
      path.join(globalSkill, "SKILL.md"),
      "---\nname: global-guide\ndescription: Global guide\n---\nGlobal instructions."
    );
    writeFileSync(
      path.join(projectSkill, "SKILL.md"),
      "---\nname: project-guide\ndescription: Project guide\n---\nProject instructions."
    );

    const a = loadSkills({ cwd: projectA, agentDir, skillPaths: [], includeDefaults: true });
    const b = loadSkills({ cwd: projectB, agentDir, skillPaths: [], includeDefaults: true });
    assert.deepEqual(a.skills.map((skill) => skill.name).sort(), ["global-guide", "project-guide"]);
    assert.deepEqual(b.skills.map((skill) => skill.name), ["global-guide"]);
    assert.equal(a.skills.find((skill) => skill.name === "global-guide").sourceInfo.scope, "user");
    assert.equal(a.skills.find((skill) => skill.name === "project-guide").sourceInfo.scope, "project");
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});
