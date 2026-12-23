# Air Thinking Indicator
## Air Design v5 source extraction and native Android implementation specification

**Status:** Implementation specification  
**Target:** Air Code for Android  
**UI stack:** Kotlin + Jetpack Compose  
**Reference:** User-provided Air Design v5 HTML prototype (2026-12-23)

This document records the animated-thinking system found in the Air Design v5 source and defines how to reproduce it as a reusable native Android component. It is not a request to embed the HTML prototype or a WebView in Air Code.

> Source fidelity note: the conversation record preserves the key constants, shape-profile arguments, word list, SVG structure, timing, and behaviour, but not the complete original text of the `shape()` and `morph()` function bodies. Those two mathematical function bodies must be copied from the original Air Design v5 source before claiming pixel-identical geometry. The native implementation requirements below preserve the documented structure and behaviour without pretending an approximate formula is the original.

---

## 1. System overview

The reference implementation combines two coordinated but independently timed animations:

1. **Morphing symbol:** a blue, filled, abstract SVG shape that continuously morphs through five generated profiles and rotates.
2. **Thinking word:** one of four words, rendered as individual letters whose opacity changes over time.

The symbol and word are displayed together as a compact status indicator. The symbol morph loop and the word cycle are independent: changing the word does not restart the shape animation.

The same animation system appears twice in the supplied HTML:
- In the outer Air Design v5 design-library page.
- In the embedded Air Code prototype inside an iframe.

These are separate documents and therefore have separate DOMs, SVG paths, animation loops, and reduced-motion checks. They contain duplicated implementations rather than one shared runtime component.

## 2. Exact source constants and data

### 2.1 Point count

```javascript
const N = 120;
```

Every generated profile uses 120 points. Keeping the same point count and point ordering across profiles allows point-by-point interpolation between paths.

### 2.2 Shape generator interface

```javascript
shape(n, a, tw, R)
```

The generator accepts four parameters:
- `n`: shape profile / lobe count parameter.
- `a`: amplitude parameter.
- `tw`: twist parameter.
- `R`: radius/size parameter.

The exact mathematical body must be copied from the original Air Design v5 source. Do not replace it with an unrelated polygon, blob, or generic sine-wave implementation and label that result exact.

### 2.3 Five source shape profiles

```javascript
const S = [
  shape(0, 0, 0, 8),
  shape(3, .72, 1.7, 22),
  shape(2, .8, 2.4, 22),
  shape(3, .72, -1.7, 22),
  shape(6, .45, .9, 19)
];
```

Preserve the order and numeric arguments. They define the five profile sequence used by the morphing system.

### 2.4 Thinking words

```javascript
const words = [
  'Drifting',
  'Gathering',
  'Swirling',
  'Settling'
];
```

The word cycle is in this exact order. The cycle interval is 3.2 seconds.

### 2.5 Reduced-motion detection

```javascript
const still = matchMedia(
  '(prefers-reduced-motion: reduce)'
).matches;
```

The source checks the browser's reduced-motion preference. Its current implementation still calls `requestAnimationFrame(morph)` after the reduced-motion branch, so it continues scheduling frames even when motion is reduced. Air Code must correct this: reduced motion must render a stable visual state and must not run a continuous frame loop.

---

## 3. SVG symbol structure

The reference symbol is an SVG with a single path. The SVG viewBox is `-24 -24 48 48`.

The icon registry special-cases the `run` icon:

```javascript
n === 'run'
  ? `<svg class="run" viewBox="-24 -24 48 48" aria-hidden="true"><path/></svg>`
  : ...
```

Important details:
- The SVG initially contains an empty `path`.
- The animation fills and updates that path dynamically.
- The path is decorative and hidden from assistive technology.
- The symbol is a filled shape, not a stroked outline.

### 3.1 CSS

```css
.run path {
  fill: currentColor;
  stroke: none;
}

.run {
  color: var(--blue);
}
```

The symbol inherits its fill from `currentColor`; the SVG receives the blue design token through `--blue`.

### 3.2 Thinking text markup

In the outer Conversation sample, the status is represented by:

```html
<small>
  ${i('run')}
  <span class="think"></span>
</small>
```

The embedded prototype uses a conditional status:

```javascript
running(c)
  ? '<span class="think"></span>'
  : ...
```

The running conversation state determines whether the thinking text is shown. The symbol and text are not a generic permanent decoration: they represent an active running/thinking state.

---

## 4. Morphing algorithm

The source function is:

```javascript
function morph(ms) {
  // Original body must be copied from Air Design v5 source.
}
```

The documented behaviour of this function is:

1. Determine the active profile and the next profile from the ordered profile list `S`.
2. Calculate transition progress for the current morph interval.
3. Interpolate corresponding points between the two profiles.
4. Apply cubic ease-in/ease-out timing to the interpolation.
5. Rotate the interpolated geometry over time.
6. Serialize/update the resulting geometry as an SVG path.
7. Update every `.run path` in the current document.
8. Update the per-letter opacity animation for the `.think` elements.
9. Schedule the next animation frame with `requestAnimationFrame(morph)`.

The profile point arrays have equal length (120), which makes point-wise interpolation possible.

### 4.1 Timing

- Morph transition interval: approximately 900 ms.
- Thinking-word cycle: 3,200 ms.
- Rotation uses the time multiplier `t * 1.8` in the source implementation.
- Shape morphing and word changes run on independent timing.

Do not synchronize the word change to the end of a shape morph. The source intentionally lets both systems progress independently.

### 4.2 Path updates

The source updates all matching paths in its own document using the `.run path` selector. The outer page and iframe each update their own document because their DOMs are isolated.

A native implementation should not use global DOM selectors. Each Compose instance should own its own drawing state, and multiple visible indicators must not interfere with one another.

---

## 5. Thinking-word animation

The source does not simply replace a complete word with a single opacity animation. It treats letters individually.

Required behaviour:
- Render the current word as individual letter elements.
- Animate each letter's opacity.
- Give letters staggered/different animation phases to create a flowing transition.
- Change the current word every 3,200 ms.
- Preserve the exact word order.
- Keep the text animation independent of the symbol morph cycle.

The complete original per-letter opacity equation should be copied from the original `morph(ms)` body. The equation is not present in the available source excerpt and must not be guessed.

Accessibility:
- Expose the complete word as one semantic status label, not as a sequence of unrelated letters.
- Avoid announcing every animated opacity frame to screen readers.
- When reduced motion is active, show a stable complete word.

---

## 6. Source initialisation and lifecycle

The outer page and iframe each initialise their own animation by calling:

```javascript
morph(0);
```

The animation recursively schedules frames through `requestAnimationFrame`.

The native equivalent must have explicit lifecycle ownership:
- Start only while the owning indicator is visible and the agent is in a thinking state.
- Stop when the agent leaves the thinking state.
- Stop when the composable leaves composition.
- Avoid multiple animation loops for one indicator.
- Avoid keeping an animation loop alive in a background screen.
- Respect system reduced-motion preferences.
- Do not run a frame loop for a static/reduced-motion state.

---

## 7. Every source component involved

| Source component | Responsibility | Native Air Code counterpart |
|---|---|---|
| `N` | Shared point count | Geometry constant |
| `shape(n,a,tw,R)` | Generate profile points | Shape-profile generator |
| `S` | Ordered five-profile collection | Immutable profile list |
| `words` | Thinking word sequence | Immutable word list |
| `still` | Reduced-motion preference | Android animator/reduced-motion setting |
| `i('run')` | Create animated SVG symbol | Compose Canvas symbol |
| `.run` | Symbol styling | Compose colour parameter |
| `.run path` | Dynamic SVG geometry | Compose Path |
| `.think` | Animated thinking letters | Per-letter Compose text |
| `morph(ms)` | Main animation/update loop | Lifecycle-bound animation controller |
| `requestAnimationFrame` | Browser frame scheduling | Compose frame clock |
| `morph(0)` | Start animation | Enter active thinking state |
| `running(c)` | Determine active conversation status | Agent runtime state |

The original outer page and embedded iframe contain separate copies of these pieces. Air Code should implement one reusable native component instead of preserving this duplication.

---

## 8. Native Jetpack Compose architecture

Do not ship the HTML/JS implementation in a WebView. Reproduce the visual system natively.

Suggested package:

```text
ui/
  components/
    thinking/
      AirThinkingIndicator.kt
      ThinkingShape.kt
      ThinkingShapeGenerator.kt
      ThinkingWord.kt
      ThinkingAnimationState.kt
```

### 8.1 AirThinkingIndicator

Public reusable composable. Responsibilities:
- Arrange symbol and word horizontally.
- Accept active/inactive and reduced-motion state.
- Accept symbol and text colours from the design system.
- Own or observe the animation state.
- Expose a single semantic status description.

Suggested API:

```kotlin
@Composable
fun AirThinkingIndicator(
    isThinking: Boolean,
    modifier: Modifier = Modifier,
    contentColor: Color,
    reducedMotion: Boolean
)
```

The actual implementation should use the app's existing theme and accessibility infrastructure rather than hardcoding colours or duplicating preference detection.

### 8.2 ThinkingShapeGenerator

Responsibilities:
- Preserve the 120-point geometry.
- Generate the five profiles in the exact source order.
- Keep point ordering consistent between profiles.
- Return immutable point collections suitable for interpolation.
- Use the original source's exact `shape()` formula once recovered.

### 8.3 ThinkingShape

Responsibilities:
- Draw the current interpolated path using Compose Canvas/Path.
- Use a filled path with no outline.
- Preserve the reference viewBox proportions and visual size.
- Apply the time-based rotation.
- Keep the path centred in its drawing bounds.

### 8.4 ThinkingWord

Responsibilities:
- Select one of the four source words.
- Render letters individually.
- Apply staggered opacity transitions.
- Cycle every 3,200 ms.
- Expose the complete current word to accessibility services.

### 8.5 ThinkingAnimationState

Responsibilities:
- Track elapsed animation time.
- Derive current profile, next profile, interpolation progress, rotation, and word index.
- Use one frame clock per active indicator.
- Stop scheduling frames when inactive or reduced motion is enabled.

---

## 9. Native rendering and animation rules

### Shape
- Use Compose Canvas and Path.
- Use the exact 120-point profiles.
- Interpolate point coordinates between corresponding profile points.
- Apply cubic ease-in/ease-out.
- Rotate continuously using the source timing multiplier.
- Fill with the Air blue token.
- Do not add a stroke, glow, gradient, shadow, or extra decorative elements unless separately approved.

### Word
- Use the exact four words and order.
- Keep the 3.2-second word cycle.
- Animate letters individually with staggered opacity.
- Do not replace the effect with a generic spinner or whole-word crossfade.

### Reduced motion
- Render one stable shape and stable word.
- Do not schedule recurring animation frames.
- Do not simulate motion with rapid state updates.

### Runtime state
- Only show the thinking indicator while the agent is genuinely thinking.
- Hide it when idle or completed.
- Use a separate state presentation for tool execution, approval waiting, cloud waiting, and errors.
- Do not label a tool execution as model thinking unless the runtime reports that state.

---

## 10. Air Code runtime state mapping

| Runtime state | Presentation |
|---|---|
| Thinking | Morphing blue symbol + rotating thinking word |
| Tool executing | Tool-specific activity label/presentation |
| Waiting for approval | Approval status; stop thinking animation |
| Waiting for cloud | Cloud waiting status; stop thinking animation |
| Completed | Stop and hide thinking indicator |
| Failed | Error status; stop thinking animation |
| Idle | No thinking indicator |

The indicator must be driven by actual agent runtime events, not by the fact that the conversation screen is open.

---

## 11. Integration locations

Use the same reusable component anywhere the UI needs to show active model thinking:
- Agent Workspace conversation status.
- Conversation list active-task status, if the row design includes live activity.
- Agent activity presentation where a model-thinking state is explicitly represented.

Do not create separate animation implementations for each screen.

---

## 12. Fidelity checklist

Before calling the native implementation complete, verify:

- [ ] Exact `shape()` formula copied from Air Design v5.
- [ ] Exact `morph()` interpolation and per-letter opacity logic copied from Air Design v5.
- [ ] Point count remains 120.
- [ ] All five profiles and arguments match the source.
- [ ] Thinking words and order match the source.
- [ ] Shape transition timing matches the source.
- [ ] Word cycle remains 3,200 ms.
- [ ] Cubic easing matches the source.
- [ ] Rotation behaviour matches the source.
- [ ] Symbol is filled blue with no stroke.
- [ ] Letters animate individually.
- [ ] Multiple indicators do not share mutable animation state.
- [ ] Animation starts/stops with the actual runtime state.
- [ ] Animation stops when the composable is disposed.
- [ ] Reduced motion produces a stable state without a frame loop.
- [ ] Screen reader announces the complete status word, not individual animation frames.
- [ ] Behaviour is checked on supported ARMv7 Android devices.

---

## 13. Source recovery required for pixel-identical reproduction

The following original source sections must be copied verbatim from the supplied Air Design v5 HTML before implementation can be considered exact:

1. Full `shape(n,a,tw,R)` function body.
2. Full `morph(ms)` function body.
3. Any helper functions called by either function.
4. The complete CSS rules affecting `.run`, `.run path`, and `.think`.
5. The exact markup/container dimensions around the Conversation status sample.

The source includes two copies, one in the outer document and one inside the embedded iframe. Extract one canonical implementation and compare both copies for differences before porting.

Until these exact bodies are recovered, preserve the known constants and behaviours above, and mark any geometry or opacity formula as an approximation. Do not silently substitute a newly invented formula.

---

## 14. Implementation boundary

This document specifies the animated-thinking component only. It does not authorise:
- A WebView-based implementation.
- Changes to the agent runtime architecture.
- Changes to conversation state semantics.
- New loading animations elsewhere in the app.
- A redesign of the Air Design v5 symbol.
- Extra animation effects not present in the source.

The goal is a faithful, reusable native implementation of the Air Design v5 animated-thinking system, integrated with Air Code's real agent state.
