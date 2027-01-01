# Pi 0.73.1 Runtime API Inventory

**Pinned package:** `@mariozechner/pi-coding-agent@0.73.1`  
**Source of truth in this repository:** `runtime-src/node_modules/@mariozechner/pi-coding-agent/dist/index.js` and the bundled `dist/core/agent-session.js`, `dist/core/session-manager.js`, `dist/core/extensions/runner.js`.

> The package metadata points `types` to `dist/index.d.ts`, but that declaration file is not present in the checked-in runtime tree. This inventory is therefore derived from the exact shipped runtime export barrel and implementation. The declaration-file portion of checklist 13.1 remains NOT DONE until the exact matching declaration artifact is available and compared.

## 1. Public package exports

| Area | Exports |
|---|---|
| Version/config | `getAgentDir`, `VERSION` |
| Session | `AgentSession`, `SessionManager`, `buildSessionContext`, `CURRENT_SESSION_VERSION`, `getLatestCompactionEntry`, `migrateSessionEntries`, `parseSessionEntries` |
| Auth/models | `AuthStorage`, `FileAuthStorageBackend`, `InMemoryAuthStorageBackend`, `ModelRegistry` |
| Agent factory/SDK | `AgentSessionRuntime`, `createAgentSession`, `createAgentSessionFromServices`, `createAgentSessionRuntime`, `createAgentSessionServices` |
| Compaction | `calculateContextTokens`, `collectEntriesForBranchSummary`, `compact`, `DEFAULT_COMPACTION_SETTINGS`, `estimateTokens`, `findCutPoint`, `findTurnStartIndex`, `generateBranchSummary`, `generateSummary`, `getLastAssistantUsage`, `prepareBranchEntries`, `serializeConversation`, `shouldCompact` |
| Events/extensions | `createEventBus`, `createExtensionRuntime`, `defineTool`, `discoverAndLoadExtensions`, `ExtensionRunner`, `isBashToolResult`, `isEditToolResult`, `isFindToolResult`, `isGrepToolResult`, `isLsToolResult`, `isReadToolResult`, `isToolCallEventType`, `isWriteToolResult`, `wrapRegisteredTool`, `wrapRegisteredTools` |
| Resources/settings | `DefaultPackageManager`, `DefaultResourceLoader`, `loadProjectContextFiles`, `SettingsManager` |
| Skills | `formatSkillsForPrompt`, `loadSkills`, `loadSkillsFromDir`, `parseSkillBlock` |
| Tool factories | `createBashTool`, `createCodingTools`, `createEditTool`, `createFindTool`, `createGrepTool`, `createLsTool`, `createReadOnlyTools`, `createReadTool`, `createWriteTool` |
| Tool utilities | `createBashToolDefinition`, `createEditToolDefinition`, `createFindToolDefinition`, `createGrepToolDefinition`, `createLocalBashOperations`, `createLsToolDefinition`, `createReadToolDefinition`, `createWriteToolDefinition`, `DEFAULT_MAX_BYTES`, `DEFAULT_MAX_LINES`, `formatSize`, `truncateHead`, `truncateLine`, `truncateTail`, `withFileMutationQueue` |
| Other SDK | `convertToLlm`, `createSyntheticSourceInfo`, `main`, `InteractiveMode`, `RpcClient`, `runPrintMode`, `runRpcMode` |
| Interactive UI | Exported TUI components including `CustomEditor`, `ExtensionEditorComponent`, `ExtensionInputComponent`, `ExtensionSelectorComponent`, `ModelSelectorComponent`, `SessionSelectorComponent`, `ThemeSelectorComponent`, `TreeSelectorComponent`, renderers and other interactive components |
| Theme/format/shell | `getLanguageFromPath`, `getMarkdownTheme`, `getSelectListTheme`, `getSettingsListTheme`, `highlightCode`, `initTheme`, `Theme`, `copyToClipboard`, `parseFrontmatter`, `stripFrontmatter`, `getShellConfig` |

## 2. AgentSession public surface

The shipped implementation exposes these relevant methods/properties:

| Capability | Pi API | Air Code host mapping |
|---|---|---|
| Execution | `prompt`, `subscribe`, `abort`, `waitForRetry` | prompt command and event subscription; abort command |
| Queue | `steer`, `followUp`, `clearQueue`, `pendingMessageCount`, `getSteeringMessages`, `getFollowUpMessages` | steer/follow_up/clear_queue and get_state |
| Model | `setModel`, `cycleModel`, `model`, `modelRegistry` | set_model/cycle_model and model discovery |
| Thinking | `setThinkingLevel`, `cycleThinkingLevel`, `getAvailableThinkingLevels`, `supportsThinking`, `thinkingLevel` | set/cycle/get thinking-level commands |
| Context | `compact`, `setAutoCompactionEnabled`, `autoCompactionEnabled`, `getContextUsage`, `getSessionStats` | compact, auto-compaction command and get_state |
| Retry | `setAutoRetryEnabled`, `autoRetryEnabled`, `abortRetry`, `isRetrying` | auto-retry command and get_state |
| Tools | `getAllTools`, `getActiveToolNames`, `getToolDefinition`, `setActiveToolsByName` | get_tools; Pi extensions manage active tools |
| Session | `sessionId`, `sessionFile`, `sessionName`, `setSessionName`, `navigateTree`, `getUserMessagesForForking` | open/fork/navigate/name/export/import commands |
| Resources | `reload`, `resourceLoader`, `bindExtensions` | reload_resources and host resource loader |
| Diagnostics | `getLastAssistantText`, `getSessionStats`, `getContextUsage`, `isStreaming`, `isCompacting`, `isBashRunning` | state and event bridge; some diagnostics still need dedicated mapping |
| Bash | `executeBash`, `recordBashResult`, `abortBash`, `hasPendingBashMessages` | Android shell adapter; complete contract tests still required |
| Export | `exportToHtml`, `exportToJsonl` | JSONL session export/import bridge; HTML export not exposed |

Internal underscore-prefixed methods are not treated as public APIs. The list above is a focused runtime surface, not a claim that every exported method is already supported.

## 3. Android compatibility classification

### Integrated through the actual host bridge

- Pi session creation and opening.
- Prompt, steering, follow-up and abort.
- Raw Pi event forwarding and core text/thinking/tool event mapping.
- Model discovery, switching and cycling.
- Thinking-level selection/cycling and capability lookup.
- Manual compaction and automatic compaction setting.
- Automatic retry setting and cancellation hooks.
- Session state/messages/tree, navigation, fork, JSONL export/import and naming.
- Queue state and queue clearing.
- Session statistics, context usage and active tool inventory.
- Extension session context actions: new session, fork, navigate tree, switch session and reload.
- Select/confirm/input request transport and generic extension UI request/response transport.

### Still requires implementation or proof

- Full event-by-event contract tests, including queue, compaction, retry, model and session events.
- Real Android end-to-end tests for dependent multi-tool turns, streaming equality, abort, steering, follow-up, images and recovery.
- Provider authentication and custom OpenAI-compatible endpoint tests.
- Full built-in tool contract tests, including shell exit/cancellation and filesystem edge cases.
- Full extension lifecycle, commands, providers, context injection and dependency compatibility.
- Compose renderer for extension UI requests; custom TUI/editor/autocomplete APIs remain unsupported and must fail explicitly rather than fake success.
- Skills scope/reload/reference tests.
- MCP transport, lifecycle, schema fidelity, reconnection and secret-at-rest tests.
- IPC timeout/disconnect and Android process recovery tests.
- Exact upstream declaration comparison, because `dist/index.d.ts` is absent from the checked-in runtime tree.

## 4. Verification commands

From the repository root:

```bash
node --check runtime-src/aircode-host.mjs
node --test runtime-src/test/*.test.mjs
gradle :app:testDebugUnitTest --no-daemon
gradle :app:connectedDebugAndroidTest --no-daemon
gradle :app:assembleDebug --no-daemon
```

A passing compile or test of a helper does not mark a bridge item DONE. The acceptance criteria in `PI_COMPATIBILITY_CHECKLIST.md` still require end-to-end evidence where specified.
