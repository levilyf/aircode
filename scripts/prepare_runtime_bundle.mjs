#!/usr/bin/env node
/**
 * Builds `app/src/main/assets/aircode-runtime.zip` and `app/src/main/assets/aircode-runtime.version`
 * from `runtime-src/` with Pi 1.12.0 desktop artifacts stripped and Air Code prompt identity patched.
 */
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const repoRoot = path.resolve(path.dirname(new URL(import.meta.url).pathname), "..");
const runtimeSrcDir = path.join(repoRoot, "runtime-src");
const assetsDir = path.join(repoRoot, "app", "src", "main", "assets");
const zipOutPath = path.join(assetsDir, "aircode-runtime.zip");
const versionOutPath = path.join(assetsDir, "aircode-runtime.version");
const SYSTEM_PROMPT_REL = "node_modules/@earendil-works/pi-coding-agent/dist/core/system-prompt.js";
const RUNTIME_VERSION_TAG = "1.12.0-1";

function shouldExclude(relPosixPath) {
  if (!relPosixPath) return false;
  if (relPosixPath === "test" || relPosixPath.startsWith("test/")) return true;
  if (relPosixPath.startsWith("node_modules/@earendil-works/pi-tui/native/") ||
      relPosixPath === "node_modules/@earendil-works/pi-tui/native") {
    return true;
  }
  if (relPosixPath.startsWith("node_modules/@earendil-works/pi-coding-agent/examples/") ||
      relPosixPath === "node_modules/@earendil-works/pi-coding-agent/examples") {
    return true;
  }
  if (relPosixPath.endsWith(".node")) return true;
  const base = path.posix.basename(relPosixPath);
  if (base.startsWith(".tmp.") || base === ".DS_Store") return true;
  return false;
}

function copyFilteredTree(srcRoot, dstRoot) {
  let fileCount = 0;
  const walk = (relDir) => {
    const absDir = relDir ? path.join(srcRoot, relDir) : srcRoot;
    for (const entry of fs.readdirSync(absDir, { withFileTypes: true })) {
      const relPosix = relDir ? `${relDir}/${entry.name}` : entry.name;
      if (shouldExclude(relPosix)) continue;
      const srcPath = path.join(srcRoot, relPosix);
      const dstPath = path.join(dstRoot, relPosix);
      if (entry.isDirectory()) {
        fs.mkdirSync(dstPath, { recursive: true });
        walk(relPosix);
      } else if (entry.isFile() || entry.isSymbolicLink()) {
        fs.mkdirSync(path.dirname(dstPath), { recursive: true });
        const realSrc = fs.realpathSync(srcPath);
        const stat = fs.statSync(realSrc);
        if (stat.isDirectory()) {
          copyFilteredDirectory(realSrc, dstPath);
        } else {
          fs.copyFileSync(realSrc, dstPath);
          fileCount++;
        }
      }
    }
  };
  walk("");
  return fileCount;
}

function copyFilteredDirectory(srcDir, dstDir) {
  fs.mkdirSync(dstDir, { recursive: true });
  for (const entry of fs.readdirSync(srcDir, { withFileTypes: true })) {
    const srcPath = path.join(srcDir, entry.name);
    const dstPath = path.join(dstDir, entry.name);
    if (entry.name.endsWith(".node")) continue;
    if (entry.isDirectory()) {
      copyFilteredDirectory(srcPath, dstPath);
    } else if (entry.isFile()) {
      fs.copyFileSync(srcPath, dstPath);
    }
  }
}

export function patchSystemPromptSource(source) {
  let patched = source;
  const oldPreamble =
    '"You are a coding assistant running inside pi, a coding agent harness. Help users inspect files, run commands, and modify code."';
  const newPreamble =
    '"You are Air Code, an autonomous coding assistant running on Android. Help users inspect files, run commands, and modify code."';
  if (!patched.includes(oldPreamble)) {
    throw new Error("Expected Pi 1.12.0 preamble not found in system-prompt.js");
  }
  patched = patched.replace(oldPreamble, newPreamble);

  const docsPattern = /promptSections\.docs = `Pi documentation[\s\S]*?cross-references\.`;/;
  if (!docsPattern.test(patched)) {
    throw new Error("Expected Pi 1.12.0 docs section not found in system-prompt.js");
  }
  patched = patched.replace(
    docsPattern,
    "// Desktop harness docs paths are omitted in the embedded Air Code Android runtime."
  );
  return patched;
}

function main() {
  if (!fs.existsSync(path.join(runtimeSrcDir, SYSTEM_PROMPT_REL))) {
    throw new Error(`Missing Pi 1.12.0 system prompt at ${SYSTEM_PROMPT_REL}. Run npm --prefix runtime-src install first.`);
  }
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "aircode-bundle-"));
  const stageDir = path.join(tmpDir, "runtime");
  fs.mkdirSync(stageDir, { recursive: true });

  try {
    const copied = copyFilteredTree(runtimeSrcDir, stageDir);
    const stagedPromptPath = path.join(stageDir, SYSTEM_PROMPT_REL);
    const patchedPrompt = patchSystemPromptSource(fs.readFileSync(stagedPromptPath, "utf8"));
    fs.writeFileSync(stagedPromptPath, patchedPrompt, "utf8");
    execFileSync(process.execPath, ["--check", stagedPromptPath], { stdio: "inherit" });

    fs.mkdirSync(assetsDir, { recursive: true });
    const tmpZip = path.join(tmpDir, "aircode-runtime.zip");
    execFileSync("zip", ["-qr", tmpZip, "."], { cwd: stageDir, stdio: "inherit" });
    fs.copyFileSync(tmpZip, zipOutPath);
    fs.writeFileSync(versionOutPath, `${RUNTIME_VERSION_TAG}\n`, "utf8");

    console.log(`Prepared ${zipOutPath} (${copied} files, version=${RUNTIME_VERSION_TAG})`);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
}

if (import.meta.url === `file://${process.argv[1]}`) {
  main();
}
