/**
 * Air Code Slash Command Parsing, Completion, and Upstream Classification
 * Keeps command argument parsing (quoted strings + escapes), completion, and
 * Pi 1.12.0 built-in command classification shared between host & tests.
 */
import { BUILTIN_SLASH_COMMANDS } from "./node_modules/@earendil-works/pi-coding-agent/dist/core/slash-commands.js";

/**
 * Parse command input string (after `/commandName`) respecting single quotes,
 * double quotes, and backslash escaping inside double quotes or unquoted args.
 */
export function parseCommandArgs(rawArgs = "") {
  const input = String(rawArgs ?? "");
  const args = [];
  let current = "";
  let inToken = false;
  let quote = null;
  let escaped = false;

  for (let i = 0; i < input.length; i++) {
    const ch = input[i];
    if (escaped) {
      current += ch;
      inToken = true;
      escaped = false;
      continue;
    }
    if (ch === "\\" && quote !== "'") {
      escaped = true;
      inToken = true;
      continue;
    }
    if (quote) {
      if (ch === quote) {
        quote = null;
      } else {
        current += ch;
      }
      continue;
    }
    if (ch === "'" || ch === "\"") {
      quote = ch;
      inToken = true;
      continue;
    }
    if (/\s/.test(ch)) {
      if (inToken) {
        args.push(current);
        current = "";
        inToken = false;
      }
      continue;
    }
    current += ch;
    inToken = true;
  }

  if (escaped) {
    current += "\\";
    inToken = true;
  }
  if (quote) {
    throw new Error(`Unclosed ${quote === "'" ? "single" : "double"} quote in command arguments.`);
  }
  if (inToken) {
    args.push(current);
  }
  return args;
}

export function splitSlashCommand(text) {
  const trimmed = String(text ?? "").trimStart();
  if (!trimmed.startsWith("/")) return null;
  const firstSpace = trimmed.search(/\s/);
  const name = (firstSpace === -1 ? trimmed.slice(1) : trimmed.slice(1, firstSpace)).trim();
  if (!name) return null;
  const rawArgs = firstSpace === -1 ? "" : trimmed.slice(firstSpace + 1).trim();
  return {
    name,
    rawArgs,
    args: parseCommandArgs(rawArgs),
  };
}

/**
 * Classification of all 24 upstream Pi 1.12.0 built-in slash commands.
 */
export const BUILTIN_COMMAND_MATRIX = Object.freeze({
  settings: { support: "supported", handler: "android-ui", note: "Opens Settings screen" },
  model: { support: "supported", handler: "android-ui", note: "Opens model & provider switcher" },
  thinking: { support: "supported", handler: "host-ipc", note: "Sets or cycles reasoning thinking level" },
  "scoped-models": { support: "na-terminal", handler: "explicit-error", note: "Terminal Ctrl+P scoped list is replaced by Model picker in Settings" },
  export: { support: "supported", handler: "host-ipc", note: "Exports session JSONL via export_session" },
  import: { support: "supported", handler: "android-ui", note: "Opens Android file picker to import JSONL session" },
  share: { support: "na-terminal", handler: "explicit-error", note: "Sharing CLI is unavailable on Android; use /export instead" },
  bug: { support: "na-terminal", handler: "explicit-error", note: "Terminal bug report submission is unavailable on Android" },
  copy: { support: "supported", handler: "android-ui", note: "Copies last assistant response to Android clipboard" },
  name: { support: "supported", handler: "host-ipc", note: "Sets session display name via set_session_name" },
  session: { support: "supported", handler: "host-ipc", note: "Displays live session ID, token usage, and file info" },
  changelog: { support: "na-terminal", handler: "explicit-error", note: "CLI package changelog viewer is unavailable on Android" },
  hotkeys: { support: "supported", handler: "host-ui", note: "Lists active hardware keyboard and extension shortcuts" },
  fork: { support: "supported", handler: "host-ipc", note: "Opens session branch/fork flow" },
  clone: { support: "supported", handler: "host-ipc", note: "Clones current session at current leaf via fork_session" },
  tree: { support: "supported", handler: "host-ipc", note: "Opens interactive session tree navigator" },
  trust: { support: "na-terminal", handler: "explicit-error", note: "Project trust is managed via Android workspace permissions" },
  login: { support: "supported", handler: "android-ui", note: "Opens Provider Credentials in Settings" },
  logout: { support: "na-terminal", handler: "explicit-error", note: "Remove or update keys under Settings > AI Providers" },
  new: { support: "supported", handler: "host-ipc", note: "Creates a new session in the current workspace" },
  compact: { support: "supported", handler: "host-ipc", note: "Compacts session context via Pi compact" },
  resume: { support: "supported", handler: "android-ui", note: "Opens saved task/session history switcher" },
  reload: { support: "supported", handler: "host-ipc", note: "Reloads extensions, skills, prompts, and themes" },
  quit: { support: "na-terminal", handler: "explicit-error", note: "Terminal quit command is replaced by Android navigation" },
});

export function getBuiltinSlashCommandsReport() {
  return BUILTIN_SLASH_COMMANDS.map((entry) => {
    const meta = BUILTIN_COMMAND_MATRIX[entry.name] || {
      support: "na-terminal",
      handler: "explicit-error",
      note: "Unclassified upstream command",
    };
    return {
      name: entry.name,
      description: entry.description,
      support: meta.support,
      handler: meta.handler,
      note: meta.note,
    };
  });
}

export function completeSlashCommands(prefix, { extensionCommands = [], promptTemplates = [], skills = [] } = {}) {
  const normalized = String(prefix ?? "").replace(/^\//, "").toLowerCase();
  const seen = new Set();
  const candidates = [];

  const pushCandidate = (item) => {
    if (!item?.name) return;
    const key = item.name.toLowerCase();
    if (seen.has(key)) return;
    if (normalized && !key.startsWith(normalized)) return;
    seen.add(key);
    candidates.push(item);
  };

  for (const cmd of extensionCommands) {
    pushCandidate({
      name: cmd.invocationName || cmd.name,
      description: cmd.description || "Extension command",
      kind: "extension",
      support: "supported",
    });
  }
  for (const tpl of promptTemplates) {
    pushCandidate({
      name: tpl.name,
      description: tpl.description || "Prompt template",
      kind: "prompt",
      support: "supported",
    });
  }
  for (const skill of skills) {
    pushCandidate({
      name: skill.name,
      description: skill.description || "Skill",
      kind: "skill",
      support: "supported",
    });
  }
  for (const builtin of getBuiltinSlashCommandsReport()) {
    pushCandidate({
      name: builtin.name,
      description: builtin.description,
      kind: "builtin",
      support: builtin.support,
    });
  }

  return candidates.sort((a, b) => a.name.localeCompare(b.name));
}
