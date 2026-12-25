# Air Code UI audit: Apple HIG principles + Android conventions

**Date:** 2026-12-25  
**Scope:** Static source audit of the current `main` branch. This is a design/accessibility review, not a device certification.

## Method

Use Apple's Human Interface Guidelines as a reference for visual hierarchy, typography, color, materials, motion, layout, and accessibility. Translate those principles into native Android conventions rather than copying iOS controls.

Android's Compose accessibility guidance is authoritative for Android touch targets: interactive elements should provide at least **48 × 48 dp** touch targets. See:
- [Apple HIG: Layout](https://developer.apple.com/design/human-interface-guidelines/layout)
- [Apple HIG: Typography](https://developer.apple.com/design/human-interface-guidelines/typography)
- [Apple HIG: Materials](https://developer.apple.com/design/human-interface-guidelines/materials)
- [Apple HIG: Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)
- [Android: Accessibility API defaults in Compose](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
- [Android: Touch target size](https://support.google.com/accessibility/android/answer/7101858)

## Overall assessment

The current UI has a coherent foundation: semantic light/dark color tokens, a shared typography scale, restrained surface layering, edge-to-edge layouts with explicit system/IME insets, and mostly native Material 3 controls. It also avoids a persistent bottom navigation bar, matching the product spec.

The main remaining quality gap is not a lack of decoration. It is consistency in small interactive targets, accessible labeling, and motion/performance behavior.

## Changes made in this audit

- **Agent Entry:** raised the permission-policy selector and the Configure model action to a 48 dp minimum.
- **Agent Workspace:** raised the diff summary badge and grouped/individual tool activity rows to a 48 dp minimum.
- **Projects:** raised compact project action pills to a 48 dp minimum.
- **Terminal:** raised quick-command chips to a 48 dp minimum.
- **Code Editor:** replaced the 24 dp tab-close hit area with a 48 dp Material `IconButton`.
- **Color:** darkened the light-theme warning token from `#B86A08` to `#9A5700`. The previous value measured about 3.8:1 against the app canvas and 4.12:1 against white, below the 4.5:1 WCAG AA target for normal-sized text. The new value measures about 5.19:1 against the app canvas and 5.62:1 against white.

## Screen-by-screen review

| Area | What is working | Findings / next checks |
|---|---|---|
| Home | Clear task-first hierarchy, generous spacing, 64 dp conversation rows, accessible-size header controls, responsive width cap, keyboard inset handling. | Verify TalkBack order and ensure the search sheet's results and sort options remain easy to distinguish. |
| Agent Entry | Focused greeting/composer hierarchy, project/model selectors, clear send action, keyboard-aware layout. | Prompt placeholder is currently drawn as a separate Text beside a BasicTextField; verify TalkBack announces a useful hint. Keep the permission selector visibly readable after increasing its hit area. |
| Agent Workspace | Clear conversation hierarchy, differentiated user/assistant/tool/error states, approval actions, persistent composer, tool details. | Tool argument JSON is currently used as the visible row summary; replace with a safe, concise target summary after validating the runtime argument schema. Verify long streamed Markdown and approval announcements with TalkBack. |
| Projects | Clear create/clone actions, readable project rows, destructive delete confirmation. | Compact action pills had undersized hit areas; now corrected. Verify horizontal scrolling does not hide actions without an obvious affordance. |
| Project Explorer | Familiar Files/Search tabs, indented tree hierarchy, labelled toolbar actions, responsive file list. | Verify expanded/collapsed state is announced to screen readers and that long paths/names remain discoverable. |
| Code Editor | Editor-focused layout, explicit save/search/terminal/agent actions, configurable editor text size. | Tab close controls were 24 dp and are now 48 dp. Test editor text scaling and horizontal/vertical navigation at large system font sizes. |
| Review Changes | Clear changed-file summary, additions/deletions differentiation, read-only warning, expandable diffs. | Diff code uses compact 11–12 sp text by design. Verify readability at large font scale and do not rely on color alone for added/deleted state. |
| Terminal | Purpose-built dark terminal surface, command history, stop/clear actions, command input. | Quick-command chips had undersized hit areas; now corrected. Test long output, font scaling, and scroll-follow behavior on low-memory devices. |
| Agents | Tasks grouped by running/approval/idle/finished states; approval actions are explicit. | Light warning label contrast was too low and is now corrected. Verify status meaning is not conveyed by color alone. |
| Settings | Only implemented controls are exposed; theme, editor settings, models, permissions and runtime status are grouped. Rows have 56 dp minimum height. | Verify dialog focus/keyboard behavior and TalkBack labels for provider credentials and switches. |
| Profile | Minimal and honest; no fabricated account or billing surfaces. | No urgent visual issue found. |

## Cross-cutting findings

### Color and contrast
- The light canvas `#F4F6FA`, primary text `#17191D`, secondary text `#68717C`, and Air blue `#1F63C4` form a restrained and readable base.
- The light secondary text is close to the 4.5:1 threshold; avoid reducing its contrast or opacity.
- Warning text now uses a darker amber. Continue checking foreground/background pairs, not colors in isolation.
- Added/deleted diff lines have both color and explicit `+` / `-` markers, which is preferable to color-only communication.

### Typography
- Platform Sans Serif and `sp`-based styles preserve Android font scaling.
- Keep 11–12 sp limited to dense code metadata and terminal/diff content. Ordinary navigation, labels, and actions should use the shared Material typography scale.
- Test at 1.0×, 1.3×, and 2.0× font scale for clipping and layout collapse.

### Materials and elevation
- The app mostly uses opaque semantic surfaces and subtle borders rather than blur-heavy glass. Keep that restraint.
- Use elevation only when it communicates a real layer. The single subtle composer elevation in Agent Entry is acceptable; do not add shadows to every row.
- Apple’s current materials guidance reserves Liquid Glass for functional layers and warns against using it throughout content. For Android, preserve the principle of separating controls from content without copying Liquid Glass itself.

### Motion and performance
- `AirThinking` builds and morphs a 120-point path every frame and animates its text. It checks Android's animator duration scale once when the composable enters composition.
- Profile this on the supported low-end ARMv7 device. Consider a simpler animation and ensure reduced-motion changes made while the app is running are respected.
- Keep motion short, meaningful, interruptible, and non-essential to understanding state.

### Semantics and interaction
- Material 3 controls already provide useful semantics; custom `clickable` rows and `BasicTextField` placeholders need explicit TalkBack review.
- Ensure expand/collapse controls announce their state, destructive actions announce consequences, and status is communicated with text/icons as well as color.
- Run Android Accessibility Scanner and Compose/Espresso accessibility checks on a real build. Static code review cannot prove actual TalkBack focus order or touch-region overlap.

## Recommended order

1. Finish semantics and TalkBack review for custom text fields, expandable tool rows, tree nodes, and editor tabs.
2. Simplify/profile the thinking animation and validate reduced-motion behavior.
3. Run font-scale and contrast checks across both themes.
4. Do a real-device visual pass for spacing, clipping, keyboard behavior, and touch-target overlap.

**Do not** add glassmorphism, decorative gradients, or extra cards as a substitute for these fixes.
