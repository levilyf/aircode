# Air Code Android UX Redesign

## Product intent
Air Code is an Android-first coding agent. The interface must make it easy to start work, understand what an agent is doing, intervene safely, inspect changes, and return to projects. Antigravity is a reference for interaction clarity and task lifecycle, not a source of copied branding or desktop layouts.

## Experience principles
1. Task-first: the home screen is a single source of truth for agent work.
2. Execution-visible: tool activity, progress, errors, and approvals are first-class timeline events.
3. Reviewable: plans, diffs, files, and terminal output are accessible from the active task.
4. Android-native: one-handed controls, keyboard-aware composition, back navigation, bottom sheets, accessible touch targets, and adaptive phone/tablet layouts.
5. Quiet visual language: warm neutral surfaces, restrained blue accent, clear type hierarchy, minimal borders, no fake glass, no decorative gradients, no redundant cards.
6. Honest capability labels: distinguish local runtime/workspace operations from remote model inference. Never imply cloud execution or on-device model inference unless actually supported.

## Information architecture
Primary destinations:
- Home: all tasks, grouped by pinned, needs attention, running, and recent. Search and workspace scope live here. New task is the primary action.
- Projects: workspace list and creation/import/clone actions.
- Agents: operational view of running, waiting, failed, and completed work; no duplicate home dashboard metrics.
- Settings: model/provider credentials, runtime state, approval policy, notifications, editor preferences, appearance.

Task detail:
- Agent Workspace: task header, execution timeline, contextual approval surface, persistent follow-up composer, task actions.
- Review Changes: aggregate change summary, file-by-file diff, file open action, commit action.
- Project Explorer: file tree, search, create/import actions, status indicators.
- Code Editor: tabs, file path, find, save, terminal/agent shortcuts, code surface.
- Terminal: output stream, command history, keyboard-aware command composer.

## Screen contracts
### Home
- Header: Air Code identity, workspace scope, search, filter, new-task action.
- Main content: compact status sections; rows show title, workspace, status, last activity/unread state.
- Empty state: one clear next action based on whether a workspace/provider is configured.
- No duplicate operational metric cards.

### Agents
- Operational queue only: approvals first, running next, failures/recent completions after.
- Each row shows current activity and a clear action. Avoid repeating Home's section counts.
- Empty state explains where new tasks appear and links to start work.

### New Task
- Prompt is the dominant element.
- Workspace and model selectors are compact contextual controls.
- Attachments are explicit and removable.
- Start button is enabled only when prompt, workspace, and model requirements are satisfied.
- No decorative welcome/logo area.

### Agent Workspace
- Header identifies task, workspace, current state, and meaningful actions.
- Timeline distinguishes user prompts, assistant messages, tool calls, progress, errors, and approvals.
- Tool calls are compact and expandable; do not turn every event into a large card.
- Approval shows the requested action and exact command/scope, with Deny and Allow controls.
- Composer remains reachable above the keyboard and supports multiline input, send, and stop.

### Projects
- Workspace list emphasizes name, repository/path, branch, and modified-file count.
- Creation, clone, and import actions are obvious without competing with the list.
- Destructive deletion requires clear confirmation.

### Project Explorer
- Header and contextual project actions remain compact.
- File tree is the main content; search is a dedicated, usable state.
- File/folder actions use Android bottom sheets or menus; avoid nested card stacks.
- Diff status is a small secondary indicator.

### Code Editor
- Editor owns the screen. Toolbars and tabs should not consume excessive height.
- File name/path, dirty state, save, find, and task/terminal shortcuts are always understandable.
- Use monospace code, restrained syntax colors, and horizontal scrolling only where required.
- Preserve current editor/runtime constraints; do not pretend this is a full IDE.

### Review Changes
- Summary is compact and pinned near the top.
- Files are separated by thin dividers, not nested cards.
- Diff lines remain aligned and readable; added/deleted colours are semantic and low-saturation.
- File opening and commit actions are explicit.

### Terminal
- Terminal output has the largest available area and a readable monospace style.
- Command composer is pinned above the keyboard.
- Running process, exit status, clear, and stop controls are distinct.
- Avoid decorative containers around every output row.

### Settings
- Settings is a flat preference list grouped by clear section headings.
- Runtime health and active model are visible near the top.
- Provider setup is a compact list with clear configured/active state.
- Sensitive credential editing remains in a focused dialog/sheet.
- Remove redundant card wrappers and nested dividers.

## Shared visual system
- Light: near-white canvas, white primary surfaces, neutral grey subtle surfaces, near-black text, muted blue accent.
- Dark: charcoal canvas and surfaces with readable neutral contrast; avoid pure black.
- Typography: expressive but restrained display face for page titles; Inter for UI; JetBrains Mono for code and terminal only.
- Shape scale: 8dp compact controls, 12dp standard controls, 16dp major surfaces. Avoid arbitrary 20-28dp pills except circular controls.
- Spacing: 4/8/12/16/24/32dp scale.
- Borders: subtle hairlines only when separating surfaces; no unnecessary elevation.
- Status colours: blue running, amber approval, green success, red failure. Always pair colour with text/icon.

## Interaction and state requirements
Every screen must define loading, empty, error, and populated states. Long-running work must expose current status and a way to stop when supported. Approval must remain explicit. Search and filter controls must have visible active state. Navigation must preserve task/project context and system back behaviour.

## Implementation constraints
- Native Kotlin + Jetpack Compose; no new UI framework or dependency required.
- Android only; adapt for phones, tablets, and foldables, not desktop.
- Preserve the embedded runtime and existing data flows.
- Preserve ARMv7 support and avoid memory-heavy effects/animations.
- Keep existing test tags or update tests with equivalent semantics.
- Do not claim device verification without actual device testing.
