# Air Code implementation audit

**Audit date:** 2026-12-25  
**Repository:** `levilyf/aircode`, branch `main`  
**Behavioral authority:** `docs/AIR_CODE_HOME_AGENT_INTERFACE_SPEC.md`  
**Visual reference:** `docs/design.html` (component and interaction reference; simulated behavior is not implementation authority)

## Executive status

The app has source files for all major destinations and the latest pre-audit CI run passed. That does **not** mean every destination is complete. Several screens are partial, and some existing behavior conflicts with locked product decisions.

The audit separates what exists in source from what is actually supported. No runtime capability is considered complete merely because a button or screen exists.

## Screen-by-screen findings

| Destination | Current implementation | Audit result |
|---|---|---|
| Home | Conversation dashboard, workspace filtering, search/sort, profile and new-task navigation | Present; visual and interaction review still required |
| Agent Entry / New Task | Project/model selection, prompt, permission policy, no-project workspace path | Present; context attachment and provider setup need deeper verification |
| Agent Workspace | Timeline, streamed text/tool events, approvals, follow-up composer and overflow navigation | Present; Plan Mode and several Claude Code parity details are not implemented/verified |
| Projects | Create, clone, delete and open project actions | Present; needs full error/empty-state and device review |
| Files / Explorer | Tree, search, create and file actions | Present; operation safety, previews, undo and state restoration need verification |
| Code Editor | Tabs, editing and save flows | Present; syntax highlighting, preview coverage, external conflict safety and full editor behavior need verification |
| Review Changes | Git working-tree diff display and View File | **Incomplete and conflicts with spec:** exposes a Commit action, expands every file by default, and has no per-file Accept/Reject or Accept All controls |
| Terminal | Command entry and output display | **Incomplete:** each command starts a separate `/system/bin/sh -c` process. This is not a persistent interactive shell, PTY, multi-tab terminal, or ANSI/VT terminal |
| Agents / Subagents | Lists tasks, statuses and pending approvals | **Not a subagent screen yet:** no verified parent/child subagent instances, delegation, or subagent result lifecycle |
| Settings | General, Appearance, Models, Permissions and Advanced | **Partial:** source explicitly says Tools and Agents are not built; Skills/Instructions and integrations are absent |
| Profile | App identity, Settings entry and version | **Partial:** no account, archive, connected-account, support/legal or sign-out flows; do not invent these without a backend |

## Confirmed architectural gaps

### 1. Review Changes cannot safely reject changes yet

- `GitDiffEngine.inspectWorkspaceChanges()` compares the current working tree against Git HEAD.
- It does not capture a per-task pre-agent snapshot.
- Therefore, reverting a file to HEAD could erase user edits that existed before the agent started.
- Do not implement Reject by blindly checking out HEAD or restoring the whole file.
- Required prerequisite: capture a task-scoped baseline/snapshot and detect stale or conflicting changes before enabling Reject.

### 2. Terminal is a command runner, not a terminal emulator

- `TerminalSessionManager` creates a new `ProcessBuilder(shell, "-c", command)` for each command.
- Commands do not share shell state, environment changes, or working-directory changes.
- There is no PTY, VT/ANSI emulator, independent session/tab model, or interactive full-screen CLI support.
- Required work: persistent shell process/session model first; PTY and terminal emulation must be added only with a compatible Android/ARMv7 implementation. Never label the current implementation a full terminal.

### 3. Plan Mode is not implemented

- No persisted editable plan model or explicit implementation-start approval was found in the current app/runtime interfaces.
- It must remain distinct from command-risk approvals.
- Required work: inspect the bundled Pi runtime's actual plan/task capabilities before adding UI or inventing a parallel agent loop.

### 4. Subagent runtime is not verified

- The current Agents screen displays top-level task activity and approvals.
- No verified subagent spawn/list/result API or parent-child relationship is exposed by the Kotlin runtime interface.
- Required work: inspect the bundled Pi runtime and expose only capabilities it actually supports.

### 5. Settings and Profile are intentionally incomplete

- Settings currently exposes only categories with working controls. Integrations, Skills/Instructions, and custom-agent configuration are not wired.
- Profile currently shows app identity, Settings, and version only.
- Do not add fake connected states, placeholder integrations, account or billing controls without real backing services.

## Visual foundation changes made in this audit

The first shared-system pass has been committed:

- Light and dark palette aligned to the proposed Section 31.4.1 values.
- Dark semantic status colours now use dark-surface-appropriate contrast.
- Typography now uses Android platform sans-serif and monospace families rather than bundling custom font families for the interface.
- Type roles now align with the documented 12–30sp scale.

Commits:
- `ed63ef1c05ce5792cb2950857961c995a6d75fee` — palette
- `01efdc0d66290644debdd70f9af25b8de145fc06` — theme status colours
- `2d72fd86a0fe2b3722361e2f8c5dc0b0d7007175` — typography

These changes are a foundation, not proof that every screen is visually complete. The latest CI run for the typography commit must pass before this batch is accepted.

## Work order

1. **Validate the visual foundation:** CI, light/dark screenshots, font scaling and older-device performance.
2. **Correct Review Changes:** remove the conflicting Commit action; add task-scoped snapshots, safe per-file review state, Accept/Reject/Undo and Accept All. Do not enable destructive actions before snapshot/conflict safety exists.
3. **Rebuild Terminal around real sessions:** persistent shell, per-tab process/cwd/history, safe lifecycle, then compatible PTY/VT support. Keep unsupported terminal capabilities explicit.
4. **Verify agent runtime parity:** inspect Pi capabilities for Plan Mode, subagents, tools, permission enforcement and session recovery; implement only supported behavior.
5. **Complete remaining product surfaces:** Files/Editor edge cases, provider configuration, Settings categories, Profile/archive behavior, and full visual/device QA.

## Completion rule

A destination is complete only when:
- Its specified primary and secondary flows are implemented.
- Empty, loading, error, permission, stale/conflict and destructive states are handled where relevant.
- Actions are connected to real data/runtime behavior, not simulated.
- Light/dark and narrow/wide layouts are reviewed.
- CI passes and the screen has been exercised on Android.

A compiling screen file alone is not a completion signal.
