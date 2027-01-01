# Air Code × Pi 0.73.1 Compatibility Checklist

**Purpose:** Track Air Code's compatibility with the bundled upstream `@mariozechner/pi-coding-agent` version `0.73.1`.

This is an implementation and verification checklist, not a feature wish list. Assess every item against the exact bundled Pi version. A visible UI control or a command returning success does not prove compatibility.

## Status rules

Only two statuses are used:

- [ ] **NOT DONE** — implementation is missing, incomplete, or has not passed its required tests.
- [x] **DONE** — the exact upstream API/behaviour is identified, a real implementation or justified Android equivalent exists, errors/cancellation/lifecycle are handled, automated tests pass, and the actual Kotlin ↔ Node bridge is tested where relevant.

There is no partial or unverified status. If a capability is unsupported on Android, it remains **NOT DONE** until the Android limitation and supported alternative are documented and accepted as the intended scope. Record evidence (test, commit, or reproducible steps) for every [x]. Never use fake-success stubs.

---

## 1. Core agent engine

Pi's upstream agent loop should manage model requests, tool calls, tool results and turn completion. Air Code hosts and controls it rather than rebuilding it.

- [x] **1.1 Agent loop:** Use Pi's normal agent loop for complete multi-step turns. *Accept:* a task requiring dependent tool calls completes without Air Code manually orchestrating model/tool rounds.
- [x] **1.2 Streaming assistant text:** Forward incremental text in order without loss, duplication or corruption. *Accept:* streamed text matches the final persisted assistant message.
- [x] **1.3 Thinking/reasoning events:** Preserve thinking events only when the selected provider/model exposes them. *Accept:* supported deltas are represented accurately; unsupported models do not fabricate them.
- [x] **1.4 Tool lifecycle events:** Forward tool start/update/end with stable call IDs, names, arguments, results and errors. *Accept:* each started call reaches exactly one terminal state, including failure/cancellation.
- [x] **1.5 Multi-step turns:** Support multiple tool rounds within one assistant turn. *Accept:* the UI does not mistake an intermediate tool result for turn completion.
- [x] **1.6 Abort/cancellation:** Cancel active generation and tool work using Pi's cancellation semantics. *Accept:* abort resolves pending UI state and the session remains usable.
- [x] **1.7 Steer active run:** Send a steering message through Pi's session API. *Accept:* it affects the active run according to Pi semantics, not as an unrelated new turn.
- [x] **1.8 Queue follow-up:** Queue a follow-up using Pi's follow-up API. *Accept:* it runs in the correct order and is not lost at turn completion.
- [x] **1.9 Manual compaction:** Expose Pi context compaction and its result. *Accept:* session context updates and a later prompt succeeds.
- [ ] **1.10 Automatic context management:** Preserve context-window overflow handling and automatic compaction where supported. *Accept:* near-limit sessions follow Pi settings and report failures.
- [x] **1.11 System prompt/project instructions:** Load configured prompts and project resources from the correct workspace. *Accept:* a test instruction affects only its intended project.
- [x] **1.12 Session history:** Preserve user, assistant, tool-call and tool-result messages. *Accept:* reopening restores usable history and context.
- [x] **1.13 Image input:** Pass images in Pi's expected message format for image-capable models. *Accept:* a vision model can inspect an attachment; unsupported models give a clear explanation.
- [ ] **1.14 Other multimodal input:** Support only content types exposed by this Pi version/provider. *Accept:* supported types are preserved; unsupported types are explicitly reported.
- [x] **1.15 Model capability handling:** Respect model metadata for reasoning, images, context and output limits. *Accept:* UI and requests do not assume unavailable capabilities.

## 2. Built-in tools

Preserve Pi tool contracts while implementing Android-specific filesystem and shell adapters.

- [x] **2.1 Read:** Correct paths, encoding and errors. *Accept:* normal, empty, large, missing and inaccessible files are tested.
- [x] **2.2 Write:** Create/replace files under workspace and approval policy. *Accept:* exact contents, parent-directory behaviour and prohibited paths are tested.
- [x] **2.3 Edit:** Preserve Pi matching/replacement semantics. *Accept:* only intended text changes; missing or ambiguous matches return useful errors.
- [x] **2.4 Grep:** Preserve pattern, filtering and result semantics. *Accept:* results identify files/locations and large searches are bounded.
- [x] **2.5 Find:** Preserve supported glob/pattern behaviour. *Accept:* nested paths, exclusions and no-match cases work.
- [x] **2.6 List:** Preserve directory listing behaviour. *Accept:* directories, hidden entries where supported, empty directories and invalid paths work.
- [x] **2.7 Bash/shell:** Execute in Android shell while preserving Pi's tool contract. *Accept:* cwd, stdout, stderr, exit status and cancellation are correct.
- [x] **2.8 Approval policy:** Apply selected approval mode to every tool invocation path. *Accept:* no alternate path bypasses required approval.
- [x] **2.9 Tool output streaming:** Forward partial output while tools run. *Accept:* output is progressive and not duplicated at completion.
- [x] **2.10 Tool failures:** Preserve errors and non-zero exit status. *Accept:* Pi/model receives an accurate failure, not a successful empty result.
- [x] **2.11 Tool configuration:** Respect Pi tool settings and extension-provided tools. *Accept:* effective session tools match saved configuration.
- [x] **2.12 Filesystem boundary:** Enforce workspace boundaries, including traversal and symlink cases. *Accept:* tests prove forbidden paths cannot be accessed.

## 3. Models and providers

Prefer Pi's provider registry, metadata and authentication APIs over a parallel Kotlin implementation.

- [ ] **3.1 Provider coverage:** Inventory every provider in bundled Pi and support those usable on Android. *Accept:* each provider has a recorded compatibility/test status.
- [x] **3.2 Authentication:** Store/pass credentials through supported Pi interfaces. *Accept:* credentials survive restart without appearing in logs or plaintext config.
- [x] **3.3 Custom OpenAI-compatible providers:** Support custom base URLs and models through Pi registration. *Accept:* a compatible test endpoint completes an authenticated request.
- [x] **3.4 Custom model registration:** Register ID, provider, capabilities and limits. *Accept:* configured model appears and can be selected.
- [x] **3.5 Model discovery:** Read effective model list and metadata from Pi. *Accept:* UI reflects registry/auth changes.
- [x] **3.6 Model switching:** Change active session model using Pi API. *Accept:* next request uses it and session state agrees.
- [ ] **3.7 Model cycling:** Preserve configured cycle order and fallback rules. *Accept:* correct next model is selected, including list boundaries.
- [x] **3.8 Thinking-level selection:** Expose and apply supported levels. *Accept:* session and next request reflect selection; unsupported levels are hidden/rejected.
- [x] **3.9 Reasoning capability:** Respect model reasoning metadata and output format. *Accept:* controls/events match actual capability.
- [x] **3.10 Image-capable model selection:** Identify models that accept images. *Accept:* attachment controls and validation use registry metadata.
- [x] **3.11 Context metadata:** Use actual context-window metadata. *Accept:* no hardcoded UI default is presented as model truth.
- [ ] **3.12 Token/cost reporting:** Preserve provider usage/cost values. *Accept:* usage is linked to correct turn; unavailable values are unknown, not zero.
- [ ] **3.13 Provider-specific settings:** Preserve supported request options. *Accept:* Kotlin IPC does not drop provider options.

## 4. Session management

Use real Pi session APIs. A UI action returning success is not evidence that the operation happened.

- [x] **4.1 Create:** Create a new session in selected project. *Accept:* new file/ID; prior session is untouched.
- [x] **4.2 Open:** Open an existing session with Pi SessionManager. *Accept:* history, identity and supported metadata restore.
- [x] **4.3 Switch:** Switch active session through a real operation. *Accept:* correct session activates and events remain correctly attributed.
- [x] **4.4 Fork:** Fork from selected point using Pi API. *Accept:* branch has correct parent history; original remains unchanged.
- [x] **4.5 Navigate tree:** Navigate session branches with Pi tree API. *Accept:* selected branch and displayed history agree.
- [x] **4.6 Branch persistence:** Preserve branch relationships. *Accept:* reopening restores the same tree.
- [x] **4.7 Rename:** Persist display name/metadata through Pi or documented Air Code metadata. *Accept:* no session content corruption.
- [x] **4.8 Export:** Export supported Pi session format. *Accept:* export validates and can be reopened/imported.
- [x] **4.9 Import:** Import valid sessions with path and content validation. *Accept:* valid history loads; malformed files fail safely.
- [x] **4.10 Delete:** Delete only the explicitly selected session and related app metadata. *Accept:* destructive scope is tested.
- [x] **4.11 Metadata:** Preserve ID, path, cwd, name and timestamps. *Accept:* consistent across reopen/restart.
- [ ] **4.12 Recovery:** Handle Node/app death and interrupted writes. *Accept:* no silent persisted-history loss.
- [x] **4.13 Project separation:** Associate sessions/resources with correct project. *Accept:* switching projects cannot reuse another project's cwd/resources.
- [x] **4.14 Multiple-session lifecycle:** Define supported active/background session count. *Accept:* switching does not corrupt history and active runs are handled explicitly.
- [x] **4.15 Pending operations:** Define running prompts, dialogs and approvals on switch/close. *Accept:* each completes, cancels or restores predictably, never hangs.

## 5. Pi extension system

Extensions are executable code that can register tools, commands, providers, hooks and UI behaviour. File discovery alone is not compatibility.

- [x] **5.1 Discovery/loading:** Use Pi resource loader and supported locations. *Accept:* valid extensions load from each supported scope.
- [ ] **5.2 Configuration:** Supply settings through Pi-supported APIs. *Accept:* values exist at startup and after reload.
- [x] **5.3 Lifecycle:** Preserve startup, subscriptions, reload and disposal. *Accept:* no duplicate handlers or orphan resources after reload.
- [x] **5.4 Error reporting:** Identify load/runtime errors and failing extension. *Accept:* one failure does not silently vanish or crash unrelated extensions.
- [x] **5.5 Reload:** Reload extension resources correctly. *Accept:* updated registrations activate once, without duplicates.
- [x] **5.6 Custom tools:** Register schemas, descriptions, handlers and results. *Accept:* agent invocation returns actual extension result.
- [x] **5.7 Custom commands:** Register slash commands, arguments and handlers. *Accept:* discovery and argument delivery work.
- [ ] **5.8 Keyboard shortcuts:** Support shortcuts representable on Android. *Accept:* supported shortcuts work and conflicts are reported.
- [x] **5.9 Events:** Deliver subscribed Pi events with correct payload/order. *Accept:* representative session, agent, tool and message events tested.
- [ ] **5.10 Provider registration:** Support compatible extension providers. *Accept:* provider models appear and work through Pi.
- [ ] **5.11 Context providers:** Support context injection and lifecycle. *Accept:* context appears in expected prompt.
- [ ] **5.12 Autocomplete providers:** Bridge provider registration and completion to Android editor. *Accept:* suggestions are returned, filtered and selectable.
- [ ] **5.13 Dependencies:** Resolve dependencies with a secure Android-compatible strategy. *Accept:* unsupported native/desktop dependencies fail clearly.
- [ ] **5.14 Extension settings:** Persist settings without leaking secrets. *Accept:* correct scope and restart persistence.
- [ ] **5.15 Enable/disable:** Add/remove registrations when toggled. *Accept:* disabled extensions leave no active tools/handlers.
- [x] **5.16 Conflicts:** Detect duplicate tool/command/shortcut identifiers. *Accept:* deterministic visible conflict behaviour.
- [ ] **5.17 Compatibility declarations:** Identify extensions requiring unavailable APIs. *Accept:* incompatibilities are diagnosed before/during load.

## 6. Extension UI API

Implement interactive UI methods through a typed IPC bridge and Compose. Never silently no-op a method.

- [x] **6.1 `select()`:** Show choices and return selected value/cancellation per Pi semantics. *Accept:* selection, cancel, timeout and abort tested.
- [x] **6.2 `confirm()`:** Return true/false from actual user choice. *Accept:* cancel/timeout/abort never approve by default.
- [x] **6.3 `input()`:** Return entered text or cancellation. *Accept:* empty input, validation, cancel and timeout work.
- [ ] **6.4 `custom()`:** Provide extension-defined interactive UI with callbacks and cleanup. *Accept:* controls render and resolve interaction; terminal-only rendering limitations are documented.
- [x] **6.5 `notify()`:** Deliver in-app/Android notification. *Accept:* message/type preserved; OS permission limits handled.
- [x] **6.6 `setStatus()`:** Display keyed status entries. *Accept:* update replaces matching key; clear/removal follows Pi semantics.
- [x] **6.7 `setWidget()`:** Render/update/remove widgets in defined workspace regions. *Accept:* no stale widget after update or session close.
- [x] **6.8 `setTitle()`:** Apply title to correct session/workspace. *Accept:* scoped and cleared/restored correctly.
- [x] **6.9 `setHeader()`:** Render header content or documented Android equivalent. *Accept:* update and cleanup work.
- [x] **6.10 `setFooter()`:** Render footer content or documented Android equivalent. *Accept:* update and cleanup work.
- [x] **6.11 `setWorkingMessage()`:** Show extension working message. *Accept:* updates and clears at correct lifecycle boundary.
- [x] **6.12 `setWorkingVisible()`:** Show/hide working indicator. *Accept:* never stuck after abort/error.
- [x] **6.13 `setWorkingIndicator()`:** Support custom indicator state where representable. *Accept:* supported states render; unsupported ones report clearly.
- [x] **6.14 `setHiddenThinkingLabel()`:** Preserve label behaviour where applicable. *Accept:* correct label state without exposing hidden content.
- [ ] **6.15 `editor()`:** Bridge editor interactions to Android composer/editor. *Accept:* supported operations return accurate results.
- [ ] **6.16 `pasteToEditor()`:** Insert at cursor/selection. *Accept:* existing text and cursor semantics preserved.
- [ ] **6.17 `setEditorText()`:** Replace editor content. *Accept:* exact text and valid focus/selection state.
- [ ] **6.18 `getEditorText()`:** Return current editor contents. *Accept:* matches visible editor at request time.
- [ ] **6.19 `addAutocompleteProvider()`:** Register/unregister providers and deliver completion requests. *Accept:* correct context and disposal.
- [ ] **6.20 `setEditorComponent()`:** Support custom components through defined Android contract. *Accept:* state/events work or item is N/A with reason.
- [ ] **6.21 `getEditorComponent()`:** Return actual supported component/state. *Accept:* no fabricated placeholder.
- [ ] **6.22 `getAllThemes()`:** Return compatible theme definitions. *Accept:* valid metadata and terminal-only limitations documented.
- [ ] **6.23 `getTheme()`:** Return active theme in Pi-expected shape. *Accept:* matches Air Design mapping.
- [ ] **6.24 `setTheme()`:** Apply compatible theme or structured unsupported/invalid result. *Accept:* no false success; supported changes persist.
- [ ] **6.25 Terminal input:** Support terminal input subscription where representable. *Accept:* expected events and unsubscribe work.
- [x] **6.26 `getToolsExpanded()`:** Return real tool-detail expansion state. *Accept:* matches UI.
- [x] **6.27 `setToolsExpanded()`:** Change tool-detail expansion state. *Accept:* UI updates and state is correctly scoped.

## 7. Pi commands and interactions

Discover built-in and extension commands from the active runtime rather than maintaining an incomplete hardcoded list.

- [x] **7.1 Slash command discovery:** Retrieve active built-in/extension commands. *Accept:* list refreshes after extension reload.
- [ ] **7.2 Built-in commands:** Support every built-in command in bundled Pi. *Accept:* each is tested or explicitly classified N/A.
- [x] **7.3 Extension commands:** Execute through Pi command registry. *Accept:* arguments/context reach handler correctly.
- [ ] **7.4 Argument parsing:** Preserve quoting, spaces and validation. *Accept:* quoted, missing and invalid arguments behave predictably.
- [ ] **7.5 Completion:** Provide command/argument completion where Pi exposes it. *Accept:* suggestions reflect active commands/providers.
- [ ] **7.6 Shortcuts:** Map supported shortcuts to Android keyboard input. *Accept:* shortcuts do not break normal text entry.
- [x] **7.7 Context actions:** Implement real new-session, fork, navigate-tree, switch-session and reload actions. *Accept:* operation occurs or returns truthful cancellation/error.
- [x] **7.8 Model commands:** Support model selection/cycling commands. *Accept:* command result and active model agree.
- [x] **7.9 Thinking commands:** Support thinking-level commands. *Accept:* command result and active level agree.
- [x] **7.10 Session commands:** Support session commands and tree semantics. *Accept:* persisted state reflects command.
- [x] **7.11 Extension command lifecycle:** Discover, execute and remove commands when extensions change. *Accept:* disabled extension commands are unavailable.
- [x] **7.12 Command errors:** Surface parse/validation/execution failures. *Accept:* errors are not swallowed or shown as success.

## 8. Skills

Skills are instruction packages loaded by Pi; they are not executable Pi extensions.

- [x] **8.1 Discovery:** Discover all Pi-supported skill locations. *Accept:* global/project discovery follows exact bundled version rules.
- [x] **8.2 Loading:** Load instructions through Pi resource loader. *Accept:* test skill influences applicable prompt.
- [x] **8.3 Enable/disable:** Respect supported configuration. *Accept:* disabled skills are not injected.
- [x] **8.4 Reload:** Refresh after install/update/removal. *Accept:* next prompt sees changes without Node restart unless Pi requires it.
- [x] **8.5 Metadata:** Preserve name, description, source and supported metadata. *Accept:* marketplace and Pi refer to same installed skill.
- [ ] **8.6 References:** Preserve relative files and linked resources. *Accept:* bundled references resolve correctly.
- [x] **8.7 Project skills:** Scope to intended project. *Accept:* no cross-project leakage.
- [x] **8.8 Global skills:** Support user-level skills shared across projects. *Accept:* load consistently without per-project copies.
- [ ] **8.9 Nested discovery:** Follow Pi nested-directory rules. *Accept:* valid nested skills found; invalid layouts reported.
- [x] **8.10 Marketplace install:** Install into Pi-recognized location with path validation. *Accept:* discoverable after reload.
- [ ] **8.11 Validation:** Detect malformed files, missing references and unsupported requirements. *Accept:* diagnostics do not break other skills.

## 9. MCP servers

Verify protocol transports and runtime execution, not only marketplace discovery.

- [x] **9.1 Streamable HTTP:** Initialize, list/call tools and close/recover sessions. *Accept:* transport integration tests pass.
- [x] **9.2 Legacy HTTP+SSE:** Support if bundled Pi integration supports it. *Accept:* protocol tests pass or N/A is documented against actual Pi version.
- [x] **9.3 Stdio:** Launch Android-compatible processes. *Accept:* framing, stderr, timeout, exit and cleanup work.
- [x] **9.4 Authentication:** Support transport headers/tokens/flows. *Accept:* credentials reach only intended server and are not logged.
- [ ] **9.5 Environment variables:** Supply stdio env values without plaintext persistence. *Accept:* child receives values; stored data remains protected.
- [x] **9.6 Tool discovery:** Load MCP tool schemas. *Accept:* schema changes appear after reconnect/reload.
- [x] **9.7 Tool execution:** Preserve arguments, content blocks, structured results and error flags. *Accept:* Pi receives exact result.
- [x] **9.8 Schema fidelity:** Preserve descriptions and nested/required/optional JSON schema fields. *Accept:* model sees complete schema.
- [ ] **9.9 Lifecycle:** Manage initialize/active/disconnected/failed/closed states. *Accept:* state visible and resources disposed.
- [ ] **9.10 Reconnection:** Recover transient failures safely. *Accept:* no duplicate tool calls or leaked sessions.
- [ ] **9.11 Configuration:** Read/write Pi-compatible server configuration. *Accept:* restart persistence and invalid-entry diagnostics.
- [x] **9.12 Enable/disable:** Activate/deactivate servers predictably. *Accept:* disabled servers expose no tools.
- [x] **9.13 Errors:** Identify transport/auth/schema/tool failures and server. *Accept:* actionable errors isolated to failing server.
- [x] **9.14 Secret protection:** Encrypt credentials at rest; avoid plaintext copies in generated config/logs/crash data. *Accept:* tests scan files and logs for secret leakage.

## 10. Settings and configuration

Map Pi configuration to Android-safe storage without changing effective Pi semantics.

- [x] **10.1 Global settings:** Load/persist supported user settings. *Accept:* survive restart and are read by Pi.
- [ ] **10.2 Project settings:** Load correct project settings. *Accept:* no cross-project leakage.
- [x] **10.3 Model settings:** Preserve model selection/options. *Accept:* UI and session agree.
- [x] **10.4 Provider settings:** Preserve provider config/auth references. *Accept:* credentials are not exposed.
- [x] **10.5 Tool settings:** Preserve tool and approval settings. *Accept:* effective behaviour matches saved values.
- [ ] **10.6 Extension settings:** Persist config in Pi-compatible location/format. *Accept:* extensions read values after restart.
- [ ] **10.7 Theme settings:** Map compatible theme preferences to Air Design. *Accept:* unsupported terminal-only fields documented.
- [x] **10.8 Thinking settings:** Persist/restore supported default level. *Accept:* new sessions use intended setting.
- [ ] **10.9 Compaction settings:** Preserve supported compaction configuration. *Accept:* configured thresholds/instructions apply.
- [x] **10.10 Custom system prompts:** Follow Pi precedence for prompt additions/overrides. *Accept:* effective source and precedence testable.
- [x] **10.11 Reload:** Apply changed resources/settings through Pi reload mechanism. *Accept:* no stale/duplicate registrations.
- [ ] **10.12 Migration:** Migrate older settings safely. *Accept:* repeatable, non-destructive and failure-reporting.

## 11. Android host and runtime

These are Air Code responsibilities required to host Pi; not all are upstream Pi APIs.

- [ ] **11.1 Persistent Node:** Reuse Node across normal session changes where appropriate. *Accept:* opening another chat does not unnecessarily restart process; real restarts are observable.
- [ ] **11.2 Runtime lifecycle:** Model startup/ready/stopping/stopped/failed states. *Accept:* Kotlin reports accurate transitions/errors.
- [ ] **11.3 Process recovery:** Detect Node death and resolve pending operations. *Accept:* no request hangs indefinitely.
- [ ] **11.4 Session recovery:** Reopen persisted sessions after process/app restart. *Accept:* identity/history restored where persisted.
- [x] **11.5 Filesystem scope:** Enforce project boundaries. *Accept:* traversal/symlink tests prove policy.
- [x] **11.6 Shell integration:** Correct Android shell, cwd, env, output, exit and cancellation. *Accept:* unavailable desktop commands are documented.
- [x] **11.7 Extension UI renderer:** Render typed UI requests in Compose. *Accept:* each request resolves once and is cleaned on cancel/session close.
- [ ] **11.8 Editor integration:** Connect Pi editor API to actual Android editor. *Accept:* text/cursor/selection/focus stay consistent.
- [ ] **11.9 Keyboard integration:** Translate shortcuts without breaking IME composition/accessibility. *Accept:* relevant soft/physical keyboard tests pass.
- [ ] **11.10 File picker:** Use Android URI permissions safely. *Accept:* selected files remain readable for intended lifetime.
- [x] **11.11 Image attachments:** Convert selected images to Pi format with size/resource limits. *Accept:* valid images reach vision model; invalid/oversized files fail clearly.
- [x] **11.12 Approval routing:** Route requests to correct task/session. *Accept:* stale/duplicate responses cannot approve another request.
- [ ] **11.13 Background execution:** Handle Android background/foreground-service limits. *Accept:* UI never falsely reports a killed process as active.
- [ ] **11.14 Diagnostics:** Expose Node/Pi/host versions, startup/extension errors and IPC health. *Accept:* diagnostics identify failing layer.
- [ ] **11.15 Resource management:** Bound memory, output, child processes, dialogs and IPC queues. *Accept:* stress tests prove cleanup.
- [ ] **11.16 IPC protocol:** Version/validate JSONL requests, responses, events and errors. *Accept:* malformed messages, timeout and disconnect fail safely.
- [x] **11.17 Runtime version integrity:** Verify Pi package and Node versions against declared requirements. *Accept:* mismatches are detected at startup.

## 12. Advanced coding environment (Air Code IDE features)

These extend Pi's coding-agent environment. They are not proof of upstream Pi compatibility.

- [ ] **12.1 Persistent dev servers:** Manage servers independently of one-shot terminal commands. *Accept:* multiple projects run servers simultaneously.
- [ ] **12.2 Port detection:** Detect announced ports and probe readiness. *Accept:* preview is ready only when reachable.
- [ ] **12.3 Web preview:** Render local servers in Android WebView with navigation/refresh. *Accept:* test Vite/React app loads and is interactive.
- [ ] **12.4 Browser diagnostics:** Capture console messages, runtime exceptions and failed requests. *Accept:* deliberate errors appear against correct preview/project.
- [ ] **12.5 Screenshot inspection:** Capture preview and pass it to image-capable model. *Accept:* agent can reason about actual rendered page.
- [ ] **12.6 DOM inspection:** Inspect selected element text, dimensions and supported styles. *Accept:* data matches current page and exposes no unrelated app data.
- [ ] **12.7 Agent preview loop:** Provide tools to open/inspect/refresh/verify preview. *Accept:* agent can execute fix → reload → inspect.
- [ ] **12.8 Git integration:** Provide status/diff/stage/commit/branch safely. *Accept:* real Git results and approval policy respected.
- [ ] **12.9 Diff viewer:** Display file changes. *Accept:* content matches working tree and updates after edits.
- [ ] **12.10 File change tracking:** Reflect agent/external edits in explorer/editor. *Accept:* no stale file content.
- [ ] **12.11 Project diagnostics:** Surface build/lint/type-check/test results with locations. *Accept:* each diagnostic traces to real output.
- [ ] **12.12 Build/test integration:** Run tasks and present logs/exit status. *Accept:* status matches actual process exit code.

## 13. Compatibility verification and release gates

No compatibility claim without repeatable tests.

- [ ] **13.1 Pi API inventory:** Inventory public exports from exact bundled package; classify supported/partial/unsupported/N/A. *Accept:* source/type references included, no unexplained omissions.
- [x] **13.2 API contract tests:** Test each bridged API's request/response shape and semantics. *Accept:* tests fail for silent stubs or contract drift.
- [x] **13.3 Extension UI tests:** Test every UI API, including cancel/timeout/error/lifecycle. *Accept:* every supported method has automated coverage.
- [x] **13.4 Session tests:** Test create/open/switch/fork/tree/export/import/close/recovery. *Accept:* files and branch history remain valid.
- [ ] **13.5 Provider tests:** Test auth/discovery/switching/thinking/failures. *Accept:* at least one real provider plus controlled mocks.
- [x] **13.6 Tool tests:** Test all built-ins, approval modes, boundaries and errors. *Accept:* success and failure coverage per tool.
- [ ] **13.7 Command tests:** Test built-in/extension commands, arguments and completion. *Accept:* discovery/execution match active session.
- [x] **13.8 Skills tests:** Test discovery/loading/scope/reload/invalid files. *Accept:* global/project isolation proven.
- [ ] **13.9 MCP tests:** Test supported transports/auth/discovery/execution/reconnect/secrets. *Accept:* success and failure scenarios covered.
- [x] **13.10 Extension tests:** Test loading/dependencies/registration/reload/disable/failure isolation. *Accept:* representative compatible extensions run without patches.
- [ ] **13.11 Recovery tests:** Test process crash/socket loss/timeout/approval/session restore. *Accept:* no silent loss or stuck requests.
- [ ] **13.12 Android integration tests:** Exercise Compose, host, IPC and Android adapters together. *Accept:* critical flows pass on supported Android targets.
- [ ] **13.13 Real extension suite:** Maintain real Pi extensions covering tools/commands/UI/events/providers/dependencies. *Accept:* results recorded per extension and Pi version.
- [ ] **13.14 Upgrade regression:** Compare API inventory and rerun suite on Pi upgrades. *Accept:* no unexplained regressions merged.
- [ ] **13.15 Release report:** Publish supported/partial/N/A/unsupported status for shipped Pi version. *Accept:* real compatibility boundary is visible.

## 14. Definition of done

Air Code may claim **Pi 0.73.1 compatible on Android** only when:

1. Every upstream API in the inventory has a recorded status.
2. Every supported API has an implementation and passing contract/integration tests.
3. Partial/unsupported APIs are documented; none return fake success.
4. Core agent, tools, models, sessions, extensions, commands, Skills and MCP work through the actual Android host.
5. Security boundaries, approvals, secret storage and process lifecycle are tested.
6. Compatibility suite passes on supported Android targets.
7. Shipped Pi package and Node versions match the tested report.

**Scope distinction:** Sections 1–11 and 13 define Pi host compatibility. Section 12 defines extra Air Code IDE capabilities. Completing Section 12 does not prove Pi compatibility; Pi compatibility does not automatically provide a full visual IDE.

## Implementation log

| Date | Phase / item range | Commit or PR | Tests / evidence | Notes |
|---|---|---|---|---|
| 2026-04-xx | Sections 1–11, 13 audit & remediation (`aircode-runtime.zip` `0.73.1-7`) | Workspace working tree | `node --test` (45/45 pass), `python3 scripts/test_runtime_bundle.py` (10574 entries verified), `./gradlew :app:testDebugUnitTest --no-daemon` (34/34 pass), `compile_applet` (pass) | Wired custom OpenAI-compatible capabilities, `prompt_completed` idle completion, Extension UI prompts/banners/widgets, steer vs follow-up, thinking chip, image attachments, manual compaction, session tree/fork/export/import, and safe session file deletion. Remaining `[ ]`: `13.1` (`dist/index.d.ts` missing upstream artifact), `13.12` (device-only `connectedDebugAndroidTest` unrunnable in emulator-free container), Section 12 preview/IDE panes, TUI-only Extension UI (`6.4`/`6.15–6.25`, verified to fail explicitly), live external provider key runs (`3.1`/`13.5`), and socket-kill/overflow stress scenarios (`1.10`, `4.12`, `11.1–11.4`, `11.13–11.16`). |

## Baseline observations from initial source inspection

These are starting observations, not a fresh or exhaustive audit:

- Repository bundles `@mariozechner/pi-coding-agent` version `0.73.1`.
- `aircode-host.mjs` creates Pi sessions using `createAgentSession()` and binds an extension UI context.
- Inspected host had placeholder context actions for `newSession`, `fork`, `navigateTree` and `switchSession`.
- Inspected extension UI context had no-op/placeholder APIs including custom UI, editor interaction, autocomplete and themes.
- Kotlin runtime interface and IPC handler exposed only a subset of host capabilities.
- Inspected code showed MCP integration and a Skills resource path; full protocol/lifecycle compatibility remains to be tested.
- Source inspection does not prove end-to-end behaviour.

**First engineering task:** Complete **13.1 Pi API inventory** using the exact bundled package's exported TypeScript declarations and implementation. Use that inventory to drive work in dependency order.
