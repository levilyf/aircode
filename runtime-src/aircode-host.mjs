/**
 * Air Code Embedded Pi Host
 * Runs official upstream @earendil-works/pi-coding-agent inside embedded Node.js (libnode.so)
 * and bridges commands, streaming events, MCP/OAuth workflows, and tool approval requests over an
 * authenticated local loopback JSONL socket to the Android Kotlin layer.
 */
import "./android-node-shims.mjs";
import * as crypto from "node:crypto";
import * as fs from "node:fs";
import * as net from "node:net";
import * as path from "node:path";
import { createInterface } from "node:readline";
import {
  DefaultResourceLoader,
  ModelRegistry,
  ModelRuntime,
  SessionManager,
  SettingsManager,
  createAgentSession,
} from "@earendil-works/pi-coding-agent";
import {
  AuthStorage,
  InMemoryCodingAgentModelsStore,
  piDefaultTheme,
} from "./pi-internal-adapter.mjs";
import { createAirCodeExtension } from "./aircode-approval-extension.mjs";
import { createMcpBridge } from "./aircode-mcp-bridge.mjs";
import { cancelPendingDialogs, createSessionEventForwarder } from "./agent-event-routing.mjs";
import { normalizeImportedSession } from "./session-import.mjs";
import { assertImageInputSupported } from "./image-input-validation.mjs";
import { createSessionTransitionQueue } from "./session-transition.mjs";
import { getBuiltinSlashCommandsReport } from "./command-parsing.mjs";

const PROTOCOL_VERSION = 1;
const PI_VERSION = "1.12.0";
const MAX_IPC_LINE_BYTES = 2 * 1024 * 1024;
const MAX_DIAGNOSTIC_ITEMS = 50;
const ANDROID_BUILTIN_KEYBINDINGS = {
  "app.interrupt": "escape",
  "app.thinking.cycle": "shift+tab",
  "app.model.cycleForward": "alt+m",
  "app.model.cycleBackward": "shift+alt+m",
  "app.tools.expand": "ctrl+o",
  "tui.input.submit": "enter",
};

const TERMINAL_ONLY_APIS = [
  { token: "ctx.ui.custom(", api: "ctx.ui.custom" },
  { token: "pi.onTerminalInput(", api: "onTerminalInput" },
  { token: "ctx.ui.onTerminalInput(", api: "ctx.ui.onTerminalInput" },
  { token: "ctx.ui.setEditorComponent(", api: "ctx.ui.setEditorComponent" },
  { token: "ctx.ui.getEditorComponent(", api: "ctx.ui.getEditorComponent" },
  { token: "ctx.ui.addAutocompleteProvider(", api: "ctx.ui.addAutocompleteProvider" },
];

const AIR_THEME_NAMES = ["air-system", "air-light", "air-dark"];

const args = process.argv.slice(2);
const ipcInfoPath = args[0] || process.env.AIRCODE_IPC_INFO;
const agentDir = args[1] || process.env.AIRCODE_AGENT_DIR || path.join(process.cwd(), ".pi-agent");
const defaultWorkspaceDir = args[2] || process.env.AIRCODE_DEFAULT_WORKSPACE || process.cwd();
const ipcToken = args[3] || process.env.AIRCODE_IPC_TOKEN || crypto.randomBytes(24).toString("hex");

fs.mkdirSync(agentDir, { recursive: true });
fs.mkdirSync(defaultWorkspaceDir, { recursive: true });

// Global state across workspace/session switches
let approvalPolicy = "ask_bash"; // "ask_bash" | "ask_all" | "auto_all" | "plan"
const authStorage = AuthStorage.inMemory();
const modelRuntime = await ModelRuntime.create({
  authPath: undefined,
  modelsPath: null,
  credentials: authStorage,
  modelsStore: new InMemoryCodingAgentModelsStore(),
  allowModelNetwork: false,
});
const modelRegistry = new ModelRegistry(modelRuntime);
const mcpSecrets = new Map(); // serverId -> { headers: Record<string, string>, env: Record<string, string>, oauthClientSecret?: string }
const extensionStateFile = path.join(agentDir, "extension-states.json");

let currentCwd = defaultWorkspaceDir;
let currentSession = null;
let currentSessionManager = null;
let currentResourceLoader = null;
let currentSettingsManager = null;
let currentTaskId = null;
let currentUnsubscribe = null;
let activeSocket = null;
let shuttingDown = false;
let latestExtensionErrors = [];
let latestExtensionConflicts = [];
let latestExtensionCompatibility = [];
let latestMcpDiagnostics = { diagnostics: [], servers: [] };
const editorState = { text: "", selectionStart: 0, selectionEnd: 0 };
const pendingDialogs = new Map();
const sessionTransitions = createSessionTransitionQueue();

const SESSION_BOUND_COMMANDS = new Set([
  "reload_resources", "set_model", "cycle_model", "set_thinking_level",
  "cycle_thinking_level", "get_thinking_levels", "prompt", "steer",
  "follow_up", "abort", "get_state", "get_messages", "export_session",
  "import_session", "get_session_tree", "navigate_tree", "fork_session",
  "set_session_name", "set_queue_modes", "set_auto_compaction",
  "set_auto_retry", "abort_compaction", "abort_branch_summary",
  "set_active_tools", "get_extension_commands", "get_tools", "clear_queue",
  "compact", "trigger_shortcut", "get_settings", "update_settings",
  "set_extension_enabled", "sync_mcp_oauth_states", "mcp_reconnect_server",
]);

function writeFileAtomicSync(targetPath, content, mode = 0o600) {
  const dir = path.dirname(targetPath);
  fs.mkdirSync(dir, { recursive: true });
  const tempPath = path.join(dir, `.tmp.${path.basename(targetPath)}.${crypto.randomUUID()}`);
  fs.writeFileSync(tempPath, content, { encoding: "utf8", mode });
  fs.renameSync(tempPath, targetPath);
}

function readDisabledExtensionPaths() {
  if (!fs.existsSync(extensionStateFile)) return [];
  try {
    const parsed = JSON.parse(fs.readFileSync(extensionStateFile, "utf8"));
    return Array.isArray(parsed?.disabledExtensionPaths)
      ? parsed.disabledExtensionPaths.filter((p) => typeof p === "string" && p.trim().length > 0)
      : [];
  } catch {
    return [];
  }
}

function writeDisabledExtensionPaths(paths) {
  const unique = Array.from(new Set(paths.map((p) => String(p).trim()).filter(Boolean)));
  writeFileAtomicSync(extensionStateFile, JSON.stringify({ disabledExtensionPaths: unique }, null, 2));
  return unique;
}

function isInlineInternalExtension(ext) {
  const resolved = String(ext?.resolvedPath || ext?.path || "");
  return resolved.startsWith("<inline:") || resolved.includes("aircode-approval") || resolved.includes("aircode-mcp");
}

function analyzeExtensionCompatibility(extensions) {
  const warnings = [];
  for (const ext of extensions || []) {
    if (warnings.length >= MAX_DIAGNOSTIC_ITEMS) break;
    const extPath = String(ext?.resolvedPath || ext?.path || "");
    if (!extPath || extPath.startsWith("<") || !fs.existsSync(extPath)) continue;
    try {
      const source = fs.readFileSync(extPath, "utf8");
      const matched = TERMINAL_ONLY_APIS.filter((item) => source.includes(item.token)).map((item) => item.api);
      if (matched.length > 0) {
        warnings.push({
          path: extPath,
          apis: matched,
          message: `Extension uses terminal-only API (${matched.join(", ")}); these calls fail explicitly on Android.`,
        });
      }
    } catch {
      // Ignore unreadable extension sources in diagnostics pass
    }
  }
  return warnings;
}

function sanitizeJsonlLine(payload) {
  const serialized = JSON.stringify(payload);
  if (Buffer.byteLength(serialized, "utf8") <= MAX_IPC_LINE_BYTES) {
    return serialized;
  }
  if (typeof payload.error === "string") {
    return JSON.stringify({
      ...payload,
      error: payload.error.slice(0, 8192) + " [truncated]",
    });
  }
  return JSON.stringify({
    ...(payload.id ? { id: payload.id } : {}),
    type: payload.type || "aircode_error",
    ...(payload.command ? { command: payload.command } : {}),
    ...(payload.taskId ? { taskId: payload.taskId } : {}),
    success: false,
    error: "Serialized IPC payload exceeded maximum line size.",
  });
}

function emit(obj) {
  if (!activeSocket || activeSocket.destroyed) return;
  try {
    const payload = obj.type === "response" || obj.taskId != null
      ? obj
      : { ...obj, taskId: currentTaskId };
    activeSocket.write(sanitizeJsonlLine(payload) + "\n");
  } catch (err) {
    console.error("Failed to write JSONL:", err);
  }
}

function persistBranchedSessionIfNeeded(sessionManager, sessionFile) {
  if (fs.existsSync(sessionFile)) return;
  const header = sessionManager.getHeader();
  if (!header) throw new Error("Pi fork did not produce a session header");
  const entries = [header, ...sessionManager.getEntries()];
  writeFileAtomicSync(sessionFile, entries.map((entry) => JSON.stringify(entry)).join("\n") + "\n", 0o600);
  sessionManager.flushed = true;
}

function sendResponse(id, command, success, dataOrError) {
  if (success) {
    emit(dataOrError === undefined ? { id, type: "response", command, success: true } : { id, type: "response", command, success: true, data: dataOrError });
  } else {
    emit({ id, type: "response", command, success: false, error: String(dataOrError || "Unknown error") });
  }
}

const mcpBridge = createMcpBridge({
  agentDir,
  getSecrets: (serverId) => mcpSecrets.get(serverId),
  getDefaultCwd: () => currentCwd,
  onNotify: (message, notifyType) => {
    emit({ type: "extension_ui_request", taskId: currentTaskId, id: crypto.randomUUID(), method: "notify", message, notifyType });
  },
  onDiagnostics: (report) => {
    latestMcpDiagnostics = {
      diagnostics: (report?.diagnostics || []).slice(0, MAX_DIAGNOSTIC_ITEMS),
      servers: (report?.servers || []).slice(0, MAX_DIAGNOSTIC_ITEMS),
    };
  },
  onOAuthStatesChanged: (states) => {
    emit({ type: "mcp_oauth_state_changed", states });
  },
  onServerStatusChanged: (servers) => {
    emit({ type: "mcp_servers_status", servers: (servers || []).slice(0, MAX_DIAGNOSTIC_ITEMS) });
  },
});

function createDialogPromise(opts, defaultValue, request, parseResponse) {
  if (opts?.signal?.aborted) return Promise.resolve(defaultValue);
  const id = crypto.randomUUID();
  return new Promise((resolve) => {
    let timeoutId;
    const cleanup = () => {
      if (timeoutId) clearTimeout(timeoutId);
      opts?.signal?.removeEventListener("abort", onAbort);
      pendingDialogs.delete(id);
    };
    const onAbort = () => {
      cleanup();
      resolve(defaultValue);
    };
    opts?.signal?.addEventListener("abort", onAbort, { once: true });
    const timeoutMs = Number.isFinite(opts?.timeout) && opts.timeout > 0
      ? opts.timeout
      : 120_000;
    timeoutId = setTimeout(() => {
      cleanup();
      resolve(defaultValue);
    }, timeoutMs);
    pendingDialogs.set(id, (resp) => {
      cleanup();
      resolve(parseResponse(resp));
    });
    emit({ type: "extension_ui_request", id, ...request });
  });
}

function normalizeThemeChoice(themeArg) {
  const raw = typeof themeArg === "string"
    ? themeArg.trim()
    : (themeArg && typeof themeArg.name === "string" ? themeArg.name.trim() : "");
  if (!raw) return { error: "Theme name is required." };
  const lower = raw.toLowerCase();
  if (lower === "system" || lower === "air-system") return { name: "air-system" };
  if (lower === "light" || lower === "air-light") return { name: "air-light" };
  if (lower === "dark" || lower === "air-dark") return { name: "air-dark" };
  const loadedThemes = currentResourceLoader?.getThemes?.()?.themes ?? [];
  const custom = loadedThemes.find((t) => String(t?.name || "").toLowerCase() === lower);
  if (custom) return { name: custom.name };
  return { error: `Unknown theme '${raw}'. Available themes: ${AIR_THEME_NAMES.join(", ")}` };
}

function buildThemesList() {
  const builtIn = AIR_THEME_NAMES.map((name) => ({ name, path: undefined }));
  const loaded = (currentResourceLoader?.getThemes?.()?.themes ?? []).map((t) => ({
    name: t.name,
    path: t.sourceInfo?.path || undefined,
  }));
  const seen = new Set();
  return [...builtIn, ...loaded].filter((entry) => {
    const key = String(entry.name || "").toLowerCase();
    if (!key || seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

function clampSelection(text, pos) {
  const n = Number.isFinite(Number(pos)) ? Number(pos) : 0;
  return Math.max(0, Math.min(text.length, n));
}

function createExtensionUIContext(taskId) {
  let toolsExpanded = false;
  return {
    get theme() {
      return piDefaultTheme;
    },
    select: (title, options, opts) =>
      createDialogPromise(opts, undefined, { taskId, method: "select", title, options, timeout: opts?.timeout }, (r) =>
        r?.cancelled ? undefined : r?.value
      ),
    confirm: (title, message, opts) =>
      createDialogPromise(opts, false, { taskId, method: "confirm", title, message, timeout: opts?.timeout }, (r) =>
        r?.cancelled ? false : Boolean(r?.confirmed)
      ),
    input: (title, placeholder, opts) =>
      createDialogPromise(opts, undefined, { taskId, method: "input", title, placeholder, timeout: opts?.timeout }, (r) =>
        r?.cancelled ? undefined : r?.value
      ),
    editor: (title, prefill, opts) =>
      createDialogPromise(
        opts,
        undefined,
        { taskId, method: "editor", title: String(title || "Editor"), prefill: String(prefill ?? ""), timeout: opts?.timeout },
        (r) => (r?.cancelled ? undefined : r?.value)
      ),
    notify(message, notifyType) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "notify", message, notifyType });
    },
    onTerminalInput() {
      throw new Error("Terminal input subscriptions are not supported by the Android host");
    },
    setStatus(statusKey, statusText) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setStatus", statusKey, statusText });
    },
    setWorkingMessage(message) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setWorkingMessage", message });
    },
    setWorkingVisible(visible) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setWorkingVisible", visible: Boolean(visible) });
    },
    setWorkingIndicator(indicator) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setWorkingIndicator", indicator });
    },
    setHiddenThinkingLabel(label) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setHiddenThinkingLabel", label });
    },
    setWidget(widgetKey, content, options) {
      if (content === undefined || Array.isArray(content)) {
        emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setWidget", widgetKey, widgetLines: content, widgetPlacement: options?.placement });
      }
    },
    setFooter(content) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setFooter", content });
    },
    setHeader(content) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setHeader", content });
    },
    setTitle(title) {
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setTitle", title });
    },
    async custom() {
      throw new Error("Custom terminal TUI components are not supported by the Android host");
    },
    pasteToEditor(text) {
      const insertText = String(text ?? "");
      const start = Math.min(clampSelection(editorState.text, editorState.selectionStart), clampSelection(editorState.text, editorState.selectionEnd));
      const end = Math.max(clampSelection(editorState.text, editorState.selectionStart), clampSelection(editorState.text, editorState.selectionEnd));
      editorState.text = editorState.text.slice(0, start) + insertText + editorState.text.slice(end);
      const nextCursor = start + insertText.length;
      editorState.selectionStart = nextCursor;
      editorState.selectionEnd = nextCursor;
      emit({
        type: "extension_ui_request",
        taskId,
        id: crypto.randomUUID(),
        method: "pasteToEditor",
        text: insertText,
        resultText: editorState.text,
        selectionStart: nextCursor,
        selectionEnd: nextCursor,
      });
    },
    setEditorText(text) {
      const next = String(text ?? "");
      editorState.text = next;
      editorState.selectionStart = next.length;
      editorState.selectionEnd = next.length;
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setEditorText", text: next });
    },
    getEditorText() {
      return editorState.text;
    },
    addAutocompleteProvider() {
      throw new Error("Extension autocomplete providers are not supported by the Android host");
    },
    setEditorComponent() {
      throw new Error("Custom editor components are not supported by the Android host");
    },
    getEditorComponent() {
      throw new Error("Custom editor components are not supported by the Android host");
    },
    getAllThemes() {
      return buildThemesList();
    },
    getTheme(name) {
      const resolved = name ? normalizeThemeChoice(name) : { name: currentSettingsManager?.getTheme?.() || "air-system" };
      if (resolved.error) return undefined;
      return { name: resolved.name, dark: resolved.name !== "air-light" };
    },
    setTheme(theme) {
      const resolved = normalizeThemeChoice(theme);
      if (resolved.error) {
        return { success: false, error: resolved.error };
      }
      currentSettingsManager?.setTheme?.(resolved.name);
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setTheme", theme: resolved.name });
      return { success: true, theme: resolved.name };
    },
    getToolsExpanded() {
      return toolsExpanded;
    },
    setToolsExpanded(expanded) {
      toolsExpanded = Boolean(expanded);
      emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "setToolsExpanded", expanded: toolsExpanded });
    },
  };
}

function serializeSettingsSnapshot(settingsManager) {
  if (!settingsManager) return null;
  const global = settingsManager.getGlobalSettings();
  const project = settingsManager.getProjectSettings();
  const compaction = settingsManager.getCompactionSettings();
  return {
    theme: settingsManager.getTheme() || "air-system",
    defaultThinkingLevel: settingsManager.getDefaultThinkingLevel() || "off",
    compaction,
    retry: settingsManager.getRetrySettings(),
    steeringMode: settingsManager.getSteeringMode(),
    followUpMode: settingsManager.getFollowUpMode(),
    disabledExtensionPaths: readDisabledExtensionPaths(),
    global,
    project,
    settingsErrors: settingsManager.drainErrors().map((e) => ({ scope: e.scope, message: e.error?.message || String(e.error) })),
  };
}

async function openOrCreateSession(options) {
  return sessionTransitions.run(() => openOrCreateSessionNow(options));
}

async function openOrCreateSessionNow({ cwd, sessionFile, newSession = false, provider, modelId, taskId }) {
  cancelPendingDialogs(pendingDialogs);
  currentTaskId = taskId || null;
  if (currentUnsubscribe) {
    currentUnsubscribe();
    currentUnsubscribe = null;
  }
  if (currentSession) {
    try {
      await currentSession.abort();
      currentSession.dispose();
    } catch {
      // ignore teardown errors
    }
    currentSession = null;
  }

  currentCwd = cwd || defaultWorkspaceDir;
  fs.mkdirSync(currentCwd, { recursive: true });

  const settingsManager = SettingsManager.create(currentCwd, agentDir);
  if (fs.existsSync("/system/bin/sh")) {
    settingsManager.setShellPath("/system/bin/sh");
  }
  currentSettingsManager = settingsManager;

  const sessionDir = path.join(agentDir, "sessions");
  fs.mkdirSync(sessionDir, { recursive: true });

  if (sessionFile && fs.existsSync(sessionFile) && !newSession) {
    currentSessionManager = SessionManager.open(sessionFile, sessionDir, currentCwd);
  } else {
    currentSessionManager = SessionManager.create(currentCwd, sessionDir);
  }

  const resourceLoader = new DefaultResourceLoader({
    cwd: currentCwd,
    agentDir,
    settingsManager,
    disabledBuiltinExtensions: ["mcp"],
    extensionsOverride: (baseResult) => {
      const disabled = new Set(readDisabledExtensionPaths().map((p) => path.resolve(p)));
      const allErrors = (baseResult.errors || []).slice(0, MAX_DIAGNOSTIC_ITEMS);
      latestExtensionConflicts = [];
      const activeExtensions = (baseResult.extensions || []).filter((ext) => {
        if (isInlineInternalExtension(ext)) return true;
        const resolved = path.resolve(String(ext.resolvedPath || ext.path || ""));
        return !disabled.has(resolved) && !disabled.has(String(ext.path || ""));
      });
      latestExtensionErrors = allErrors.map((e) => ({ path: e.path, error: String(e.error || "").slice(0, 512) }));
      latestExtensionCompatibility = analyzeExtensionCompatibility(activeExtensions);
      return {
        ...baseResult,
        extensions: activeExtensions,
      };
    },
    extensionFactories: [
      createAirCodeExtension(() => approvalPolicy),
      mcpBridge.extensionFactory,
    ],
  });
  currentResourceLoader = resourceLoader;
  await resourceLoader.reload();

  let selectedModel;
  if (provider && modelId) {
    selectedModel = modelRegistry.find(provider, modelId);
  }

  const result = await createAgentSession({
    cwd: currentCwd,
    agentDir,
    modelRuntime,
    model: selectedModel,
    resourceLoader,
    sessionManager: currentSessionManager,
    settingsManager,
  });

  currentSession = result.session;
  await currentSession.bindExtensions({
    uiContext: createExtensionUIContext(taskId),
    commandContextActions: {
      waitForIdle: () => currentSession.agent.waitForIdle(),
      newSession: async (options = {}) => {
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot create a session while the agent is busy");
        }
        const data = await openOrCreateSession({
          cwd: options.cwd || currentCwd,
          newSession: true,
          taskId,
        });
        return { cancelled: false, ...data };
      },
      fork: async (entryId, options = {}) => {
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot fork a session while the agent is busy");
        }
        const forkedFile = currentSession.sessionManager.createBranchedSession(entryId);
        if (!forkedFile) throw new Error("Pi could not persist the forked session");
        persistBranchedSessionIfNeeded(currentSession.sessionManager, forkedFile);
        const data = await openOrCreateSession({
          cwd: options.cwd || currentCwd,
          sessionFile: forkedFile,
          taskId,
        });
        return { cancelled: false, ...data };
      },
      navigateTree: async (targetId, options = {}) => {
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot navigate the session tree while the agent is busy");
        }
        return currentSession.navigateTree(targetId, options);
      },
      switchSession: async (sessionPath, options = {}) => {
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot switch sessions while the agent is busy");
        }
        if (typeof sessionPath !== "string" || !sessionPath.trim()) {
          throw new Error("A session file path is required");
        }
        const data = await openOrCreateSession({
          cwd: options.cwd || currentCwd,
          sessionFile: sessionPath,
          taskId,
        });
        return { cancelled: false, ...data };
      },
      reload: async () => currentSession.reload(),
    },
    shutdownHandler: () => {},
    onError: (err) => {
      if (latestExtensionErrors.length >= MAX_DIAGNOSTIC_ITEMS) {
        latestExtensionErrors.shift();
      }
      latestExtensionErrors.push({ path: err.extensionPath, error: String(err.error || "").slice(0, 512) });
      emit({ type: "extension_error", taskId, extensionPath: err.extensionPath, event: err.event, error: err.error });
    },
  });

  const forwardSessionEvent = createSessionEventForwarder(emit, taskId || null);
  currentUnsubscribe = currentSession.subscribe(forwardSessionEvent);

  return {
    sessionId: currentSession.sessionId,
    sessionFile: currentSession.sessionFile,
    cwd: currentCwd,
    model: currentSession.model,
    modelFallbackMessage: result.modelFallbackMessage,
  };
}

async function handleCommand(cmd) {
  const { id, type } = cmd;
  try {
    if (type === "extension_ui_response") {
      const resolver = pendingDialogs.get(cmd.id);
      if (resolver) resolver(cmd);
      return;
    }

    if (SESSION_BOUND_COMMANDS.has(type)) {
      await sessionTransitions.wait();
    }

    switch (type) {
      case "ping": {
        sendResponse(id, type, true, {
          status: "ready",
          protocolVersion: PROTOCOL_VERSION,
          piVersion: PI_VERSION,
          nodeVersion: process.version,
          cwd: currentCwd,
        });
        return;
      }
      case "shutdown": {
        shuttingDown = true;
        cancelPendingDialogs(pendingDialogs);
        if (currentUnsubscribe) {
          currentUnsubscribe();
          currentUnsubscribe = null;
        }
        if (currentSession) {
          try {
            await currentSession.abort();
            currentSession.dispose();
          } catch {}
          currentSession = null;
        }
        try {
          await mcpBridge.shutdown();
          await modelRuntime.dispose();
        } catch {}
        sendResponse(id, type, true, { stopped: true });
        setTimeout(() => {
          try { activeSocket?.end(); } catch {}
          try { server.close(); } catch {}
          process.exit(0);
        }, 40);
        return;
      }
      case "update_editor_state": {
        editorState.text = String(cmd.text ?? "");
        editorState.selectionStart = clampSelection(editorState.text, cmd.selectionStart ?? editorState.text.length);
        editorState.selectionEnd = clampSelection(editorState.text, cmd.selectionEnd ?? editorState.selectionStart);
        sendResponse(id, type, true, {
          length: editorState.text.length,
          selectionStart: editorState.selectionStart,
          selectionEnd: editorState.selectionEnd,
        });
        return;
      }
      case "set_approval_policy": {
        const requestedPolicy = cmd.policy || "ask_bash";
        if (!["ask_bash", "ask_all", "auto_all", "plan"].includes(requestedPolicy)) {
          throw new Error("Unsupported approval policy: " + requestedPolicy);
        }
        approvalPolicy = requestedPolicy;
        sendResponse(id, type, true, { policy: approvalPolicy });
        return;
      }
      case "set_provider_auth": {
        const {
          provider,
          apiKey,
          baseUrl,
          customModelId,
          customSupportsReasoning,
          customSupportsImages,
          customContextWindow,
          customMaxTokens,
          customHeaders,
          customCompat,
        } = cmd;
        if (apiKey) {
          await modelRuntime.setRuntimeApiKey(provider, apiKey);
        } else {
          await modelRuntime.removeRuntimeApiKey(provider);
        }
        const safeHeaders = customHeaders && typeof customHeaders === "object" && !Array.isArray(customHeaders)
          ? Object.fromEntries(
              Object.entries(customHeaders)
                .filter(([k, v]) => typeof k === "string" && k.trim() && typeof v === "string")
                .map(([k, v]) => [k.trim(), v])
            )
          : undefined;
        const safeCompat = customCompat && typeof customCompat === "object" && !Array.isArray(customCompat)
          ? customCompat
          : undefined;

        if (baseUrl && customModelId) {
          const contextWindow = Number.isFinite(Number(customContextWindow)) && Number(customContextWindow) > 0
            ? Number(customContextWindow)
            : 128000;
          const maxTokens = Number.isFinite(Number(customMaxTokens)) && Number(customMaxTokens) > 0
            ? Number(customMaxTokens)
            : 8192;
          modelRegistry.registerProvider(provider, {
            baseUrl,
            apiKey,
            api: "openai-completions",
            ...(safeHeaders && Object.keys(safeHeaders).length > 0 ? { headers: safeHeaders } : {}),
            ...(safeCompat ? { compat: safeCompat } : {}),
            models: [
              {
                id: customModelId,
                name: customModelId,
                reasoning: Boolean(customSupportsReasoning),
                input: customSupportsImages ? ["text", "image"] : ["text"],
                cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0 },
                contextWindow,
                maxTokens,
              },
            ],
          });
        } else if ((safeHeaders && Object.keys(safeHeaders).length > 0) || safeCompat) {
          const existingProviderModels = modelRegistry.getAll().filter((m) => m.provider === provider);
          if (existingProviderModels.length > 0) {
            modelRegistry.registerProvider(provider, {
              ...(baseUrl ? { baseUrl } : {}),
              ...(apiKey ? { apiKey } : {}),
              ...(safeHeaders && Object.keys(safeHeaders).length > 0 ? { headers: safeHeaders } : {}),
              ...(safeCompat ? { compat: safeCompat } : {}),
              modelOverrides: Object.fromEntries(
                existingProviderModels.map((m) => [
                  m.id,
                  {
                    ...(safeHeaders && Object.keys(safeHeaders).length > 0 ? { headers: safeHeaders } : {}),
                    ...(safeCompat ? { compat: safeCompat } : {}),
                  },
                ])
              ),
            });
          }
        }
        sendResponse(id, type, true, { provider, configured: Boolean(apiKey) });
        return;
      }
      case "sync_mcp_secrets": {
        mcpSecrets.clear();
        const servers = cmd.servers && typeof cmd.servers === "object" ? cmd.servers : {};
        for (const [serverId, bundle] of Object.entries(servers)) {
          if (!serverId || !bundle || typeof bundle !== "object") continue;
          const headers = bundle.headers && typeof bundle.headers === "object" ? bundle.headers : {};
          const env = bundle.env && typeof bundle.env === "object" ? bundle.env : {};
          const oauthClientSecret = typeof bundle.oauthClientSecret === "string" && bundle.oauthClientSecret
            ? bundle.oauthClientSecret
            : undefined;
          mcpSecrets.set(serverId, { headers, env, ...(oauthClientSecret ? { oauthClientSecret } : {}) });
        }
        const statuses = await mcpBridge.syncSecrets();
        sendResponse(id, type, true, { count: mcpSecrets.size, servers: statuses });
        return;
      }
      case "sync_mcp_oauth_states": {
        const states = cmd.states && typeof cmd.states === "object" && !Array.isArray(cmd.states)
          ? cmd.states
          : {};
        const statuses = await mcpBridge.syncOAuthStates(states);
        sendResponse(id, type, true, {
          count: Object.keys(states).length,
          servers: statuses,
        });
        return;
      }
      case "get_mcp_status": {
        sendResponse(id, type, true, mcpBridge.getDiagnosticsReport());
        return;
      }
      case "mcp_discover_server": {
        const discoveryResult = await mcpBridge.discoverServer({
          server: cmd.server,
          secrets: cmd.secrets,
        });
        sendResponse(id, type, true, discoveryResult);
        return;
      }
      case "mcp_reconnect_server": {
        const reconnectResult = await mcpBridge.reconnectServer({
          serverId: cmd.serverId,
          server: cmd.server,
          secrets: cmd.secrets,
        });
        sendResponse(id, type, true, reconnectResult);
        return;
      }
      case "mcp_configure_oauth": {
        const result = mcpBridge.configureOAuthRuntime({
          cimdBaseUrl: cmd.cimdBaseUrl,
          tokenBrokerUrl: cmd.tokenBrokerUrl,
        });
        sendResponse(id, type, true, result);
        return;
      }
      case "mcp_oauth_preflight": {
        const preflight = await mcpBridge.preflightOAuth({
          serverId: cmd.serverId,
          serverName: cmd.serverName,
          serverUrl: cmd.serverUrl,
          clientId: cmd.clientId,
          scope: cmd.scope,
          authServerMetadataUrl: cmd.authServerMetadataUrl,
          cimdBaseUrl: cmd.cimdBaseUrl,
          tokenBrokerUrl: cmd.tokenBrokerUrl,
        });
        sendResponse(id, type, true, preflight);
        return;
      }
      case "mcp_oauth_start": {
        const startResult = await mcpBridge.startOAuth({
          serverId: cmd.serverId,
          serverName: cmd.serverName,
          serverUrl: cmd.serverUrl,
          clientId: cmd.clientId,
          clientSecret: cmd.clientSecret,
          scope: cmd.scope,
          authServerMetadataUrl: cmd.authServerMetadataUrl,
          clientRegistration: cmd.clientRegistration,
          cimdBaseUrl: cmd.cimdBaseUrl,
          tokenBrokerUrl: cmd.tokenBrokerUrl,
        });
        sendResponse(id, type, true, startResult);
        return;
      }
      case "mcp_oauth_complete": {
        const completeResult = await mcpBridge.completeOAuth({
          serverId: cmd.serverId,
          serverName: cmd.serverName,
          serverUrl: cmd.serverUrl,
          clientId: cmd.clientId,
          clientSecret: cmd.clientSecret,
          scope: cmd.scope,
          authServerMetadataUrl: cmd.authServerMetadataUrl,
          clientRegistration: cmd.clientRegistration,
          cimdBaseUrl: cmd.cimdBaseUrl,
          tokenBrokerUrl: cmd.tokenBrokerUrl,
          callbackUrl: cmd.callbackUrl,
          code: cmd.code,
          state: cmd.state,
          iss: cmd.iss,
          expectedState: cmd.expectedState,
          expectedScope: cmd.expectedScope,
          expectedRedirectUrl: cmd.expectedRedirectUrl,
        });
        sendResponse(id, type, true, completeResult);
        return;
      }
      case "mcp_oauth_logout": {
        const logoutResult = await mcpBridge.logoutOAuth({
          serverId: cmd.serverId,
          serverName: cmd.serverName,
          serverUrl: cmd.serverUrl,
          clientId: cmd.clientId,
          clientSecret: cmd.clientSecret,
        });
        sendResponse(id, type, true, logoutResult);
        return;
      }
      case "get_settings": {
        const manager = currentSettingsManager || SettingsManager.create(currentCwd, agentDir);
        sendResponse(id, type, true, serializeSettingsSnapshot(manager));
        return;
      }
      case "update_settings": {
        const manager = currentSettingsManager || SettingsManager.create(currentCwd, agentDir);
        if (cmd.compaction && typeof cmd.compaction === "object") {
          if (typeof cmd.compaction.enabled === "boolean") {
            manager.setCompactionEnabled(cmd.compaction.enabled);
          }
          if (Number.isFinite(Number(cmd.compaction.reserveTokens)) && Number(cmd.compaction.reserveTokens) > 0) {
            manager.globalSettings.compaction = manager.globalSettings.compaction || {};
            manager.globalSettings.compaction.reserveTokens = Number(cmd.compaction.reserveTokens);
            manager.markModified("compaction", "reserveTokens");
            manager.save();
          }
          if (Number.isFinite(Number(cmd.compaction.keepRecentTokens)) && Number(cmd.compaction.keepRecentTokens) > 0) {
            manager.globalSettings.compaction = manager.globalSettings.compaction || {};
            manager.globalSettings.compaction.keepRecentTokens = Number(cmd.compaction.keepRecentTokens);
            manager.markModified("compaction", "keepRecentTokens");
            manager.save();
          }
        }
        if (typeof cmd.defaultThinkingLevel === "string" && cmd.defaultThinkingLevel.trim()) {
          manager.setDefaultThinkingLevel(cmd.defaultThinkingLevel.trim());
        }
        if (typeof cmd.theme === "string" && cmd.theme.trim()) {
          const resolved = normalizeThemeChoice(cmd.theme.trim());
          if (resolved.error) throw new Error(resolved.error);
          manager.setTheme(resolved.name);
        }
        if (typeof cmd.autoRetryEnabled === "boolean") {
          manager.setRetryEnabled(cmd.autoRetryEnabled);
        }
        if (cmd.projectExtensionPaths && Array.isArray(cmd.projectExtensionPaths)) {
          manager.setProjectExtensionPaths(cmd.projectExtensionPaths.filter((p) => typeof p === "string"));
        }
        await manager.flush();
        if (currentSession) {
          if (cmd.compaction && typeof cmd.compaction.enabled === "boolean") {
            currentSession.setAutoCompactionEnabled(cmd.compaction.enabled);
          }
          if (typeof cmd.autoRetryEnabled === "boolean") {
            currentSession.setAutoRetryEnabled(cmd.autoRetryEnabled);
          }
        }
        sendResponse(id, type, true, serializeSettingsSnapshot(manager));
        return;
      }
      case "set_extension_enabled": {
        const extPath = String(cmd.path || "").trim();
        if (!extPath) throw new Error("Extension path is required.");
        const enabled = Boolean(cmd.enabled);
        const resolvedTarget = path.resolve(extPath);
        const current = readDisabledExtensionPaths();
        const next = enabled
          ? current.filter((p) => path.resolve(p) !== resolvedTarget && p !== extPath)
          : [...current, resolvedTarget];
        const saved = writeDisabledExtensionPaths(next);
        if (currentSession) {
          await currentSession.reload();
        }
        const tools = currentSession ? currentSession.getAllTools().map((t) => t.name) : [];
        sendResponse(id, type, true, {
          disabledExtensionPaths: saved,
          reloaded: Boolean(currentSession),
          toolCount: tools.length,
          tools,
        });
        return;
      }
      case "get_diagnostics": {
        const runner = currentSession?.extensionRunner;
        const skillDiagnostics = currentResourceLoader?.getSkills?.()?.diagnostics ?? [];
        const promptDiagnostics = currentResourceLoader?.getPrompts?.()?.diagnostics ?? [];
        const shortcutDiagnostics = runner ? runner.getShortcutDiagnostics() : [];
        const settingsErrors = currentSettingsManager
          ? currentSettingsManager.drainErrors().map((e) => ({ scope: e.scope, message: e.error?.message || String(e.error) }))
          : [];
        const loadedExtensions = (currentResourceLoader?.getExtensions?.()?.extensions ?? []).map((ext) => ({
          path: ext.path,
          resolvedPath: ext.resolvedPath,
          toolCount: ext.tools?.size ?? 0,
          commandCount: ext.commands?.size ?? 0,
          shortcutCount: ext.shortcuts?.size ?? 0,
          internal: isInlineInternalExtension(ext),
        }));
        sendResponse(id, type, true, {
          protocolVersion: PROTOCOL_VERSION,
          piVersion: PI_VERSION,
          nodeVersion: process.version,
          pid: process.pid,
          cwd: currentCwd,
          hasActiveSession: Boolean(currentSession),
          isStreaming: Boolean(currentSession?.isStreaming),
          loadedExtensions: loadedExtensions.slice(0, MAX_DIAGNOSTIC_ITEMS),
          disabledExtensions: readDisabledExtensionPaths(),
          extensionErrors: latestExtensionErrors.slice(0, MAX_DIAGNOSTIC_ITEMS),
          extensionConflicts: latestExtensionConflicts.slice(0, MAX_DIAGNOSTIC_ITEMS),
          extensionCompatibility: latestExtensionCompatibility.slice(0, MAX_DIAGNOSTIC_ITEMS),
          skillDiagnostics: skillDiagnostics.slice(0, MAX_DIAGNOSTIC_ITEMS),
          promptDiagnostics: promptDiagnostics.slice(0, MAX_DIAGNOSTIC_ITEMS),
          shortcutDiagnostics: shortcutDiagnostics.slice(0, MAX_DIAGNOSTIC_ITEMS),
          settingsErrors: settingsErrors.slice(0, MAX_DIAGNOSTIC_ITEMS),
          mcpServers: latestMcpDiagnostics.servers.slice(0, MAX_DIAGNOSTIC_ITEMS),
          mcpConfigDiagnostics: latestMcpDiagnostics.diagnostics.slice(0, MAX_DIAGNOSTIC_ITEMS),
        });
        return;
      }
      case "reload_resources": {
        if (currentSession) {
          await currentSession.reload();
        }
        await mcpBridge.reloadFromConfig();
        const tools = currentSession ? currentSession.getAllTools().map((t) => t.name) : [];
        sendResponse(id, type, true, { reloaded: Boolean(currentSession), toolCount: tools.length, tools });
        return;
      }
      case "get_available_models": {
        const models = modelRegistry.getAll().map((m) => ({
          id: m.id,
          name: m.name,
          provider: m.provider,
          reasoning: m.reasoning,
          contextWindow: m.contextWindow,
          hasAuth: modelRegistry.hasConfiguredAuth(m),
          input: m.input,
          maxTokens: m.maxTokens,
          cost: m.cost,
        }));
        sendResponse(id, type, true, { models });
        return;
      }
      case "open_session": {
        const data = await openOrCreateSession({
          cwd: cmd.cwd,
          sessionFile: cmd.sessionFile,
          newSession: Boolean(cmd.newSession),
          provider: cmd.provider,
          modelId: cmd.modelId,
          taskId: cmd.taskId,
        });
        sendResponse(id, type, true, data);
        return;
      }
      case "set_model": {
        if (!currentSession) throw new Error("No active session");
        const model = modelRegistry.find(cmd.provider, cmd.modelId);
        if (!model) throw new Error(`Model not found: ${cmd.provider}/${cmd.modelId}`);
        await currentSession.setModel(model);
        sendResponse(id, type, true, model);
        return;
      }
      case "cycle_model": {
        if (!currentSession) throw new Error("No active session");
        const direction = cmd.direction === "backward" ? "backward" : "forward";
        const result = await currentSession.cycleModel(direction);
        sendResponse(id, type, true, result
          ? { changed: true, ...result }
          : { changed: false, model: currentSession.model, thinkingLevel: currentSession.thinkingLevel });
        return;
      }
      case "set_thinking_level": {
        if (!currentSession) throw new Error("No active session");
        const level = String(cmd.level || "off");
        const available = currentSession.getAvailableThinkingLevels();
        if (!available.includes(level)) {
          throw new Error(`Unsupported thinking level '${level}'. Available: ${available.join(", ")}`);
        }
        currentSession.setThinkingLevel(level);
        sendResponse(id, type, true, {
          thinkingLevel: currentSession.thinkingLevel,
          availableThinkingLevels: currentSession.getAvailableThinkingLevels(),
          supportsThinking: currentSession.supportsThinking(),
        });
        return;
      }
      case "cycle_thinking_level": {
        if (!currentSession) throw new Error("No active session");
        currentSession.cycleThinkingLevel();
        sendResponse(id, type, true, {
          thinkingLevel: currentSession.thinkingLevel,
          availableThinkingLevels: currentSession.getAvailableThinkingLevels(),
          supportsThinking: currentSession.supportsThinking(),
        });
        return;
      }
      case "get_thinking_levels": {
        if (!currentSession) throw new Error("No active session");
        sendResponse(id, type, true, {
          thinkingLevel: currentSession.thinkingLevel,
          availableThinkingLevels: currentSession.getAvailableThinkingLevels(),
          supportsThinking: currentSession.supportsThinking(),
        });
        return;
      }
      case "prompt": {
        if (!currentSession) throw new Error("No active session");
        assertImageInputSupported(currentSession.model, cmd.images, cmd.attachments);
        if (cmd.taskId) currentTaskId = cmd.taskId;
        sendResponse(id, type, true);
        const promptMessage = approvalPolicy === "plan"
          ? "You are in PLAN MODE. Inspect the project, understand the requested change, and return a concrete implementation plan. Do not modify files, run commands, or perform implementation. Ask clarifying questions only when essential.\n\nUser request:\n" + cmd.message
          : cmd.message;
        currentSession
          .prompt(promptMessage, {
            images: cmd.images,
            streamingBehavior: cmd.streamingBehavior,
            expandPromptTemplates: cmd.expandPromptTemplates,
          })
          .then(() => {
            emit({
              type: "prompt_completed",
              taskId: cmd.taskId || currentTaskId,
              isStreaming: Boolean(currentSession?.isStreaming),
            });
          })
          .catch((err) => {
            emit({ type: "aircode_error", taskId: cmd.taskId || currentTaskId, error: err?.message || String(err) });
          });
        return;
      }
      case "steer": {
        if (!currentSession) throw new Error("No active session");
        assertImageInputSupported(currentSession.model, cmd.images, cmd.attachments);
        if (cmd.taskId) currentTaskId = cmd.taskId;
        await currentSession.steer(cmd.message, cmd.images);
        sendResponse(id, type, true);
        return;
      }
      case "follow_up": {
        if (!currentSession) throw new Error("No active session");
        assertImageInputSupported(currentSession.model, cmd.images, cmd.attachments);
        if (cmd.taskId) currentTaskId = cmd.taskId;
        await currentSession.followUp(cmd.message, cmd.images);
        sendResponse(id, type, true);
        return;
      }
      case "abort": {
        if (currentSession) {
          await currentSession.abort();
        }
        sendResponse(id, type, true);
        return;
      }
      case "get_state": {
        if (!currentSession) {
          sendResponse(id, type, true, { isStreaming: false, messageCount: 0 });
          return;
        }
        sendResponse(id, type, true, {
          model: currentSession.model,
          thinkingLevel: currentSession.thinkingLevel,
          isStreaming: currentSession.isStreaming,
          isCompacting: currentSession.isCompacting,
          sessionFile: currentSession.sessionFile,
          sessionId: currentSession.sessionId,
          messageCount: currentSession.messages?.length ?? 0,
          sessionName: currentSession.sessionName,
          sessionStats: currentSession.getSessionStats(),
          contextUsage: currentSession.getContextUsage(),
          activeToolNames: currentSession.getActiveToolNames(),
          autoCompactionEnabled: currentSession.autoCompactionEnabled,
          autoRetryEnabled: currentSession.autoRetryEnabled,
          pendingMessageCount: currentSession.pendingMessageCount,
          steeringMessages: currentSession.getSteeringMessages(),
          followUpMessages: currentSession.getFollowUpMessages(),
          steeringMode: currentSession.steeringMode,
          followUpMode: currentSession.followUpMode,
          availableThinkingLevels: currentSession.getAvailableThinkingLevels(),
          supportsThinking: currentSession.supportsThinking(),
        });
        return;
      }
      case "get_messages": {
        sendResponse(id, type, true, { messages: currentSession?.messages ?? [] });
        return;
      }
      case "export_session": {
        if (!currentSession?.sessionFile) {
          throw new Error("The active session has no session file path");
        }
        const manager = currentSession.sessionManager;
        const content = fs.existsSync(currentSession.sessionFile)
          ? fs.readFileSync(currentSession.sessionFile, "utf8")
          : [manager.getHeader(), ...manager.getEntries()]
              .filter(Boolean)
              .map((entry) => JSON.stringify(entry))
              .join("\n") + "\n";
        sendResponse(id, type, true, {
          fileName: path.basename(currentSession.sessionFile),
          content,
        });
        return;
      }
      case "import_session": {
        if (currentSession?.isStreaming || currentSession?.isCompacting) {
          throw new Error("Cannot import a session while the agent is busy");
        }
        const normalized = normalizeImportedSession(cmd.content, currentCwd);
        const sessionDir = path.join(agentDir, "sessions");
        fs.mkdirSync(sessionDir, { recursive: true });
        const importFile = path.join(sessionDir, `import_${crypto.randomUUID()}.jsonl`);
        fs.writeFileSync(importFile, normalized.content, { encoding: "utf8", flag: "wx", mode: 0o600 });
        try {
          const imported = SessionManager.open(importFile, sessionDir, currentCwd);
          if (imported.getEntries().length !== normalized.entryCount) {
            throw new Error("Imported session entries did not validate");
          }
        } catch (error) {
          fs.rmSync(importFile, { force: true });
          throw error;
        }
        const data = await openOrCreateSession({
          cwd: currentCwd,
          sessionFile: importFile,
          newSession: false,
          taskId: cmd.taskId || currentTaskId,
        });
        sendResponse(id, type, true, data);
        return;
      }
      case "get_session_tree": {
        if (!currentSession) throw new Error("No active session");
        sendResponse(id, type, true, {
          sessionId: currentSession.sessionId,
          leafId: currentSession.sessionManager.getLeafId(),
          tree: currentSession.sessionManager.getTree(),
        });
        return;
      }
      case "navigate_tree": {
        if (!currentSession) throw new Error("No active session");
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot navigate the session tree while the agent is busy");
        }
        const targetId = String(cmd.targetId || "");
        if (!targetId) throw new Error("A session tree entry id is required");
        const result = await currentSession.navigateTree(targetId, {
          summarize: Boolean(cmd.summarize),
          customInstructions: cmd.customInstructions,
          replaceInstructions: Boolean(cmd.replaceInstructions),
          label: cmd.label,
        });
        sendResponse(id, type, true, {
          ...result,
          sessionId: currentSession.sessionId,
          sessionFile: currentSession.sessionFile,
          leafId: currentSession.sessionManager.getLeafId(),
          messageCount: currentSession.messages.length,
        });
        return;
      }
      case "fork_session": {
        if (!currentSession) throw new Error("No active session");
        if (currentSession.isStreaming || currentSession.isCompacting) {
          throw new Error("Cannot fork a session while the agent is busy");
        }
        const leafId = String(cmd.leafId || "");
        if (!leafId) throw new Error("A session tree entry id is required");
        const forkedFile = currentSession.sessionManager.createBranchedSession(leafId);
        if (!forkedFile) throw new Error("Pi could not persist the forked session");
        persistBranchedSessionIfNeeded(currentSession.sessionManager, forkedFile);
        const data = await openOrCreateSession({
          cwd: currentCwd,
          sessionFile: forkedFile,
          newSession: false,
          taskId: cmd.taskId || currentTaskId,
        });
        sendResponse(id, type, true, data);
        return;
      }
      case "set_session_name": {
        if (!currentSession) throw new Error("No active session");
        currentSession.setSessionName(String(cmd.name ?? ""));
        sendResponse(id, type, true, { sessionName: currentSession.sessionName });
        return;
      }
      case "set_queue_modes": {
        if (!currentSession) throw new Error("No active session");
        const steeringMode = cmd.steeringMode || currentSession.steeringMode;
        const followUpMode = cmd.followUpMode || currentSession.followUpMode;
        if (!["one-at-a-time", "all"].includes(steeringMode) ||
            !["one-at-a-time", "all"].includes(followUpMode)) {
          throw new Error("Queue mode must be 'one-at-a-time' or 'all'");
        }
        currentSession.setSteeringMode(steeringMode);
        currentSession.setFollowUpMode(followUpMode);
        sendResponse(id, type, true, { steeringMode: currentSession.steeringMode, followUpMode: currentSession.followUpMode });
        return;
      }
      case "set_auto_compaction": {
        if (!currentSession) throw new Error("No active session");
        currentSession.setAutoCompactionEnabled(Boolean(cmd.enabled));
        sendResponse(id, type, true, { enabled: currentSession.autoCompactionEnabled });
        return;
      }
      case "set_auto_retry": {
        if (!currentSession) throw new Error("No active session");
        currentSession.setAutoRetryEnabled(Boolean(cmd.enabled));
        sendResponse(id, type, true, { enabled: currentSession.autoRetryEnabled });
        return;
      }
      case "abort_compaction": {
        if (!currentSession) throw new Error("No active session");
        currentSession.abortCompaction();
        sendResponse(id, type, true);
        return;
      }
      case "abort_branch_summary": {
        if (!currentSession) throw new Error("No active session");
        currentSession.abortBranchSummary();
        sendResponse(id, type, true);
        return;
      }
      case "set_active_tools": {
        if (!currentSession) throw new Error("No active session");
        if (!Array.isArray(cmd.toolNames) || cmd.toolNames.some((name) => typeof name !== "string")) {
          throw new Error("toolNames must be an array of tool names");
        }
        currentSession.setActiveToolsByName(cmd.toolNames);
        sendResponse(id, type, true, { active: currentSession.getActiveToolNames() });
        return;
      }
      case "get_extension_commands": {
        if (!currentSession) throw new Error("No active session");
        const runner = currentSession.extensionRunner;
        const promptTemplates = (currentSession.promptTemplates ?? []).map((template) => ({
          name: template.name,
          description: template.description || "Prompt template",
        }));
        const skills = (currentSession.resourceLoader?.getSkills?.()?.skills ?? []).map((skill) => ({
          name: `skill:${skill.name}`,
          description: skill.description || "Installed skill",
        }));
        const shortcutsMap = runner?.getShortcuts?.(ANDROID_BUILTIN_KEYBINDINGS) ?? new Map();
        const shortcuts = Array.from(shortcutsMap.entries()).map(([key, sc]) => ({
          key,
          description: sc.description || "Extension shortcut",
          extensionPath: sc.extensionPath,
        }));
        sendResponse(id, type, true, {
          commands: runner?.getRegisteredCommands?.() ?? [],
          diagnostics: runner?.getCommandDiagnostics?.() ?? [],
          promptTemplates,
          skills,
          builtinCommands: getBuiltinSlashCommandsReport(),
          shortcuts,
          shortcutDiagnostics: runner?.getShortcutDiagnostics?.() ?? [],
        });
        return;
      }
      case "trigger_shortcut": {
        if (!currentSession) throw new Error("No active session");
        const key = String(cmd.key || "").trim().toLowerCase();
        if (!key) throw new Error("Shortcut key is required.");
        const runner = currentSession.extensionRunner;
        const shortcutsMap = runner?.getShortcuts?.(ANDROID_BUILTIN_KEYBINDINGS) ?? new Map();
        const shortcut = shortcutsMap.get(key);
        if (!shortcut) {
          throw new Error(`No extension shortcut registered for '${key}'.`);
        }
        const ctx = runner.createCommandContext();
        await Promise.resolve(shortcut.handler(ctx));
        sendResponse(id, type, true, { key, handled: true, extensionPath: shortcut.extensionPath });
        return;
      }
      case "get_tools": {
        if (!currentSession) throw new Error("No active session");
        sendResponse(id, type, true, {
          active: currentSession.getActiveToolNames(),
          all: currentSession.getAllTools(),
        });
        return;
      }
      case "clear_queue": {
        if (!currentSession) throw new Error("No active session");
        const cleared = currentSession.clearQueue();
        sendResponse(id, type, true, cleared);
        return;
      }
      case "compact": {
        if (!currentSession) throw new Error("No active session");
        const result = await currentSession.compact(cmd.customInstructions);
        sendResponse(id, type, true, result);
        return;
      }
      default:
        sendResponse(id, type || "unknown", false, `Unsupported command: ${type}`);
    }
  } catch (err) {
    sendResponse(id, type || "unknown", false, err?.message || String(err));
  }
}

const server = net.createServer((socket) => {
  let authed = false;
  const rl = createInterface({ input: socket, terminal: false });

  rl.on("line", (line) => {
    if (shuttingDown) return;
    const trimmed = line.trim();
    if (!trimmed) return;
    if (Buffer.byteLength(trimmed, "utf8") > MAX_IPC_LINE_BYTES) {
      if (authed) {
        emit({ type: "aircode_error", taskId: currentTaskId, error: "Incoming JSONL command exceeded maximum line size." });
      } else {
        socket.destroy();
      }
      return;
    }
    let parsed;
    try {
      parsed = JSON.parse(trimmed);
    } catch {
      if (authed) {
        emit({ type: "aircode_error", taskId: currentTaskId, error: "Malformed JSONL command received from client." });
      } else {
        socket.destroy();
      }
      return;
    }

    if (!authed) {
      if (parsed.type === "auth" && parsed.token === ipcToken) {
        authed = true;
        if (activeSocket && activeSocket !== socket && !activeSocket.destroyed) {
          activeSocket.destroy();
        }
        activeSocket = socket;
        emit({
          type: "response",
          command: "auth",
          success: true,
          data: {
            protocolVersion: PROTOCOL_VERSION,
            piVersion: PI_VERSION,
            nodeVersion: process.version,
          },
        });
      } else {
        socket.destroy();
      }
      return;
    }

    void handleCommand(parsed);
  });

  socket.on("close", () => {
    if (activeSocket === socket) {
      activeSocket = null;
      cancelPendingDialogs(pendingDialogs);
    }
  });
});

server.listen(0, "127.0.0.1", () => {
  const addr = server.address();
  const info = {
    port: addr.port,
    token: ipcToken,
    pid: process.pid,
    protocolVersion: PROTOCOL_VERSION,
    piVersion: PI_VERSION,
    nodeVersion: process.version,
  };
  if (ipcInfoPath) {
    writeFileAtomicSync(ipcInfoPath, JSON.stringify(info), 0o644);
  }
  console.log(`Air Code Pi host listening on 127.0.0.1:${addr.port}`);
});
