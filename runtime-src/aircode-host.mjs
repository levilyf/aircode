/**
 * Air Code Embedded Pi Host
 * Runs upstream @mariozechner/pi-coding-agent inside embedded Node.js (libnode.so)
 * and bridges commands, streaming events, and tool approval requests over an
 * authenticated local loopback JSONL socket to the Android Kotlin layer.
 */
import "./android-node-shims.mjs";
import * as crypto from "node:crypto";
import * as fs from "node:fs";
import * as net from "node:net";
import * as path from "node:path";
import { createInterface } from "node:readline";
import {
  AuthStorage,
  DefaultResourceLoader,
  ModelRegistry,
  SessionManager,
  SettingsManager,
  createAgentSession,
} from "@mariozechner/pi-coding-agent";
import { createAirCodeExtension } from "./aircode-approval-extension.mjs";
import { createMcpExtension } from "./aircode-mcp-extension.mjs";
import { cancelPendingDialogs, createSessionEventForwarder } from "./agent-event-routing.mjs";
import { normalizeImportedSession } from "./session-import.mjs";
import { assertImageInputSupported } from "./image-input-validation.mjs";
import { createSessionTransitionQueue } from "./session-transition.mjs";

const args = process.argv.slice(2);
const ipcInfoPath = args[0] || process.env.AIRCODE_IPC_INFO;
const agentDir = args[1] || process.env.AIRCODE_AGENT_DIR || path.join(process.cwd(), ".pi-agent");
const defaultWorkspaceDir = args[2] || process.env.AIRCODE_DEFAULT_WORKSPACE || process.cwd();
const ipcToken = args[3] || process.env.AIRCODE_IPC_TOKEN || crypto.randomBytes(24).toString("hex");

fs.mkdirSync(agentDir, { recursive: true });
fs.mkdirSync(defaultWorkspaceDir, { recursive: true });

// Global state across workspace/session switches
let approvalPolicy = "ask_bash"; // "ask_bash" | "ask_all" | "auto_all"
const authStorage = AuthStorage.inMemory();
const modelRegistry = ModelRegistry.inMemory(authStorage);
const mcpSecrets = new Map(); // serverId -> { headers: Record<string, string>, env: Record<string, string> }

let currentCwd = defaultWorkspaceDir;
let currentSession = null;
let currentSessionManager = null;
let currentTaskId = null;
let currentUnsubscribe = null;
let activeSocket = null;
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
  "compact",
]);

function emit(obj) {
  if (!activeSocket || activeSocket.destroyed) return;
  try {
    const payload = obj.type === "response" || obj.taskId != null
      ? obj
      : { ...obj, taskId: currentTaskId };
    activeSocket.write(JSON.stringify(payload) + "\n");
  } catch (err) {
    console.error("Failed to write JSONL:", err);
  }
}

function persistBranchedSessionIfNeeded(sessionManager, sessionFile) {
  if (fs.existsSync(sessionFile)) return;
  const header = sessionManager.getHeader();
  if (!header) throw new Error("Pi fork did not produce a session header");
  const entries = [header, ...sessionManager.getEntries()];
  fs.writeFileSync(
    sessionFile,
    entries.map((entry) => JSON.stringify(entry)).join("\n") + "\n",
    { encoding: "utf8", flag: "wx", mode: 0o600 },
  );
  sessionManager.flushed = true;
}

function sendResponse(id, command, success, dataOrError) {
  if (success) {
    emit(dataOrError === undefined ? { id, type: "response", command, success: true } : { id, type: "response", command, success: true, data: dataOrError });
  } else {
    emit({ id, type: "response", command, success: false, error: String(dataOrError || "Unknown error") });
  }
}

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

function createExtensionUIContext(taskId) {
  let toolsExpanded = false;
  return {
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
      throw new Error("Custom extension UI is not supported by the Android host");
    },
    pasteToEditor() {
      throw new Error("Editor paste is not supported by the Android host");
    },
    setEditorText() {
      throw new Error("Editor text control is not supported by the Android host");
    },
    getEditorText() {
      throw new Error("Editor text access is not supported by the Android host");
    },
    async editor() {
      throw new Error("Custom editor sessions are not supported by the Android host");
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
      return [];
    },
    getTheme() {
      return undefined;
    },
    setTheme() {
      return { success: false, error: "Not supported" };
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
    extensionFactories: [
      createAirCodeExtension(() => approvalPolicy),
      createMcpExtension({
        agentDir,
        getSecrets: (serverId) => mcpSecrets.get(serverId),
        onNotify: (message, notifyType) => {
          emit({ type: "extension_ui_request", taskId, id: crypto.randomUUID(), method: "notify", message, notifyType });
        },
      }),
    ],
  });
  await resourceLoader.reload();

  let selectedModel;
  if (provider && modelId) {
    selectedModel = modelRegistry.find(provider, modelId);
  }

  const result = await createAgentSession({
    cwd: currentCwd,
    agentDir,
    authStorage,
    modelRegistry,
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
        sendResponse(id, type, true, { status: "ready", nodeVersion: process.version, cwd: currentCwd });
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
        } = cmd;
        if (apiKey) {
          authStorage.setRuntimeApiKey(provider, apiKey);
        } else {
          authStorage.removeRuntimeApiKey(provider);
        }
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
          mcpSecrets.set(serverId, { headers, env });
        }
        sendResponse(id, type, true, { count: mcpSecrets.size });
        return;
      }
      case "reload_resources": {
        if (currentSession) {
          await currentSession.reload();
        }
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
        const level = currentSession.cycleThinkingLevel();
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
        assertImageInputSupported(currentSession.model, cmd.images);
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
        assertImageInputSupported(currentSession.model, cmd.images);
        if (cmd.taskId) currentTaskId = cmd.taskId;
        await currentSession.steer(cmd.message, cmd.images);
        sendResponse(id, type, true);
        return;
      }
      case "follow_up": {
        if (!currentSession) throw new Error("No active session");
        assertImageInputSupported(currentSession.model, cmd.images);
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
        sendResponse(id, type, true, {
          commands: runner?.resolveRegisteredCommands?.() ?? [],
          diagnostics: runner?.getCommandDiagnostics?.() ?? [],
          promptTemplates,
          skills,
        });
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
    const trimmed = line.trim();
    if (!trimmed) return;
    let parsed;
    try {
      parsed = JSON.parse(trimmed);
    } catch {
      return;
    }

    if (!authed) {
      if (parsed.type === "auth" && parsed.token === ipcToken) {
        authed = true;
        if (activeSocket && activeSocket !== socket && !activeSocket.destroyed) {
          activeSocket.destroy();
        }
        activeSocket = socket;
        emit({ type: "response", command: "auth", success: true, data: { nodeVersion: process.version } });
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
  const info = { port: addr.port, token: ipcToken, pid: process.pid, nodeVersion: process.version };
  if (ipcInfoPath) {
    fs.mkdirSync(path.dirname(ipcInfoPath), { recursive: true });
    fs.writeFileSync(ipcInfoPath, JSON.stringify(info), "utf8");
  }
  console.log(`Air Code Pi host listening on 127.0.0.1:${addr.port}`);
});
