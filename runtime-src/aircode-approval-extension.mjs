/**
 * Air Code Pi Extension
 * 1) Hooks Pi's `tool_call` lifecycle event to gate sensitive tool executions
 *    (bash, write, edit) behind user Allow/Deny confirmation via ctx.ui.confirm().
 * 2) Provides Android-safe pure-JS `find` and `grep` tools when native fd/rg
 *    binaries are unavailable under Android W^X / SELinux restrictions.
 */
import { existsSync, readdirSync, readFileSync, realpathSync, statSync } from "node:fs";
import path from "node:path";
import { Type } from "typebox";

const IGNORED_DIRS = new Set([".git", "node_modules", ".gradle", "build", ".idea"]);
const PLAN_TOOLS = ["read", "grep", "find", "ls"];

function isWithinWorkspace(root, candidate) {
  const relative = path.relative(root, candidate);
  return relative === "" || (relative !== ".." && !relative.startsWith(".." + path.sep) && !path.isAbsolute(relative));
}

function resolveWorkspacePath(cwd, requestedPath = ".", options = {}) {
  const root = realpathSync(cwd);
  const lexicalPath = path.resolve(root, requestedPath || ".");
  if (!isWithinWorkspace(root, lexicalPath)) throw new Error("Path is outside the active project workspace.");

  if (options.allowMissing) {
    let existingAncestor = lexicalPath;
    while (!existsSync(existingAncestor)) {
      const parent = path.dirname(existingAncestor);
      if (parent === existingAncestor) throw new Error("No existing workspace parent for target path.");
      existingAncestor = parent;
    }
    const canonicalAncestor = realpathSync(existingAncestor);
    if (!isWithinWorkspace(root, canonicalAncestor)) {
      throw new Error("Path resolves outside the active project workspace (symlink blocked).");
    }
    return { root, target: lexicalPath };
  }

  const canonicalPath = realpathSync(lexicalPath);
  if (!isWithinWorkspace(root, canonicalPath)) throw new Error("Path resolves outside the active project workspace (symlink blocked).");
  return { root, target: canonicalPath };
}

function walkFiles(rootDir, currentDir, results, limit) {
  if (results.length >= limit) return;
  let entries;
  try {
    entries = readdirSync(currentDir, { withFileTypes: true });
  } catch {
    return;
  }
  for (const entry of entries) {
    if (results.length >= limit) break;
    if (IGNORED_DIRS.has(entry.name)) continue;
    const fullPath = path.join(currentDir, entry.name);
    if (entry.isDirectory()) {
      walkFiles(rootDir, fullPath, results, limit);
    } else if (entry.isFile()) {
      results.push(path.relative(rootDir, fullPath).split(path.sep).join("/"));
    }
  }
}

function globToRegex(glob) {
  let source = "^";
  for (let index = 0; index < glob.length; index++) {
    const char = glob[index];
    if (char === "*") {
      if (glob[index + 1] === "*") {
        index++;
        if (glob[index + 1] === "/") {
          index++;
          source += "(?:.*/)?";
        } else {
          source += ".*";
        }
      } else {
        source += "[^/]*";
      }
    } else if (char === "?") {
      source += "[^/]";
    } else {
      source += char.replace(/[|\\{}()[\]^$+?.]/g, "\\$&");
    }
  }
  return new RegExp(source + "$");
}

export function createAirCodeExtension(getPolicy) {
  return function airCodeExtension(pi) {
    // External MCP tools the user has already allowed once while in Auto mode.
    const approvedInAuto = new Set();

    pi.on("tool_call", async (event, ctx) => {
      const policy = getPolicy();
      const fileTools = new Set(["read", "write", "edit", "grep", "find", "ls"]);
      if (fileTools.has(event.toolName)) {
        try {
          resolveWorkspacePath(ctx.cwd, event.input?.path ?? ".", {
            allowMissing: event.toolName === "write",
          });
        } catch (error) {
          return { block: true, reason: error.message };
        }
      }
      if (policy === "plan") {
        if (!PLAN_TOOLS.includes(event.toolName)) {
          return { block: true, reason: "Plan mode only allows read, grep, find, and ls." };
        }
        try {
          resolveWorkspacePath(ctx.cwd, event.input?.path ?? ".");
        } catch (error) {
          return { block: true, reason: error.message };
        }
        return undefined;
      }

      const isBash = event.toolName === "bash";
      const isMutation = event.toolName === "write" || event.toolName === "edit";
      const isMcpTool = typeof event.toolName === "string" && event.toolName.startsWith("mcp_");

      if (policy === "auto_all" && (!isMcpTool || approvedInAuto.has(event.toolName))) {
        return undefined;
      }
      if (policy === "ask_bash" && !isBash && !isMcpTool) {
        return undefined;
      }
      if (policy === "ask_all" && !isBash && !isMutation && !isMcpTool) {
        return undefined;
      }

      let title = "Allow tool execution?";
      let message = `${event.toolName}`;
      if (isBash) {
        title = "Run shell command?";
        message = String(event.input?.command ?? "");
      } else if (event.toolName === "write") {
        title = "Write file?";
        message = `Write ${event.input?.path ?? "file"}`;
      } else if (event.toolName === "edit") {
        title = "Edit file?";
        message = `Edit ${event.input?.path ?? "file"}`;
      } else if (isMcpTool) {
        title = "Run external MCP tool?";
        const preview = event.input && typeof event.input === "object"
          ? JSON.stringify(event.input).slice(0, 180)
          : "";
        message = preview && preview !== "{}"
          ? `${event.toolName}\n${preview}`
          : `${event.toolName}`;
      }

      const allowed = await ctx.ui.confirm(title, message);
      if (!allowed) {
        return {
          block: true,
          reason: `User denied ${event.toolName} execution in Air Code.`,
        };
      }
      if (policy === "auto_all") approvedInAuto.add(event.toolName);
      return undefined;
    });

    pi.on("before_agent_start", () => {
      if (getPolicy() === "plan") {
        pi.setActiveTools(PLAN_TOOLS);
      } else {
        pi.setActiveTools(pi.getAllTools().map((tool) => tool.name));
      }
    });

    pi.registerTool({
      name: "find",
      label: "Find Files",
      description: "Find files in the workspace matching a glob pattern (Android pure-JS implementation).",
      parameters: Type.Object({
        pattern: Type.String({ description: "Glob pattern such as *.kt, **/*.ts, or *" }),
        path: Type.Optional(Type.String({ description: "Subdirectory to search (default .)" })),
        limit: Type.Optional(Type.Number({ description: "Max results (default 200)" })),
      }),
      async execute(_toolCallId, params, _signal, _onUpdate, ctx) {
        let targetDir;
        let workspaceRoot;
        try {
          ({ root: workspaceRoot, target: targetDir } = resolveWorkspacePath(ctx.cwd, params.path ?? "."));
          if (!statSync(targetDir).isDirectory()) throw new Error("Find path is not a directory.");
        } catch (error) {
          return { content: [{ type: "text", text: "Find path error: " + error.message }], details: { error: true } };
        }
        const limit = Math.min(Math.max(params.limit ?? 200, 1), 1000);
        const allFiles = [];
        walkFiles(workspaceRoot, targetDir, allFiles, 5000);
        const regex = globToRegex(params.pattern || "**/*");
        const matched = allFiles.filter((rel) => regex.test(rel) || regex.test(path.basename(rel))).slice(0, limit);
        const text = matched.length > 0 ? matched.join("\n") : "No files matched.";
        return { content: [{ type: "text", text }], details: { count: matched.length } };
      },
    });

    pi.registerTool({
      name: "grep",
      label: "Search Code",
      description: "Search file contents in the workspace (Android pure-JS implementation).",
      parameters: Type.Object({
        pattern: Type.String({ description: "Regex or literal search pattern" }),
        path: Type.Optional(Type.String({ description: "File or directory to search" })),
        ignoreCase: Type.Optional(Type.Boolean({ description: "Case-insensitive search" })),
        literal: Type.Optional(Type.Boolean({ description: "Treat pattern as literal" })),
        limit: Type.Optional(Type.Number({ description: "Max matches (default 100)" })),
      }),
      async execute(_toolCallId, params, _signal, _onUpdate, ctx) {
        let target;
        let workspaceRoot;
        try {
          ({ root: workspaceRoot, target } = resolveWorkspacePath(ctx.cwd, params.path ?? "."));
        } catch (error) {
          return { content: [{ type: "text", text: "Search path error: " + error.message }], details: { error: true } };
        }
        const limit = Math.min(Math.max(params.limit ?? 100, 1), 500);
        const flags = params.ignoreCase ? "i" : "";
        const source = params.literal
          ? params.pattern.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")
          : params.pattern;
        const regex = new RegExp(source, flags);

        const files = [];
        try {
          if (statSync(target).isFile()) {
            files.push(path.relative(ctx.cwd, target) || path.basename(target));
          } else {
            walkFiles(target, target, files, 2000);
          }
        } catch (err) {
          return {
            content: [{ type: "text", text: `Search path error: ${err.message}` }],
            details: { error: true },
          };
        }

        const hits = [];
        const baseDir = statSync(target).isFile() ? path.dirname(target) : target;
        for (const rel of files) {
          if (hits.length >= limit) break;
          const full = statSync(target).isFile() ? target : path.join(baseDir, rel);
          try {
            const canonicalFile = realpathSync(full);
            if (!isWithinWorkspace(workspaceRoot, canonicalFile)) continue;
            const stat = statSync(canonicalFile);
            if (!stat.isFile() || stat.size > 512 * 1024) continue;
            const lines = readFileSync(canonicalFile, "utf8").split(/\r?\n/);
            for (let i = 0; i < lines.length && hits.length < limit; i++) {
              if (regex.test(lines[i])) {
                hits.push(`${rel}:${i + 1}: ${lines[i].slice(0, 300)}`);
              }
            }
          } catch {
            // Skip unreadable/binary files
          }
        }
        const text = hits.length > 0 ? hits.join("\n") : "No matches found.";
        return { content: [{ type: "text", text }], details: { count: hits.length } };
      },
    });
  };
}
