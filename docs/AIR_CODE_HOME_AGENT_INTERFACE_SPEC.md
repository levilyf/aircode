# Air Code --- App Home, Agent Entry and Agent Workspace Interface Specification

**Document type:** Product UI/UX specification\
**Status:** Draft for design approval\
**Platform:** Android, mobile-first\
**Primary reference:** User-provided Google Antigravity Mobile
promotional screenshot (`1000616017.jpg`)\
**Scope:** App Home (conversation dashboard), Agent Entry, Agent Workspace, task composer, context attachment, project/model selection, provider configuration, permissions, activity, and Plan Mode.

------------------------------------------------------------------------

## 1. Product intent

The Agent Entry screen is the focused starting point for creating and
directing a new AI coding task. It is distinct from the app Home screen, which is the conversation dashboard specified in Section 26. It should feel calm, spacious, personal,
and immediately usable.

The reference image establishes the visual direction:

-   A very light, cool-toned background with a subtle blue atmospheric
    gradient.
-   A small, centered product mark above a time-aware greeting.
-   A short, rotating prompt beneath the greeting.
-   A compact row of selection pills above the composer.
-   A large, softly rounded composer anchored near the bottom of the
    usable screen.
-   Minimal controls inside the composer: context attachment on the left
    and send on the right.
-   No persistent bottom navigation bar.

Air Code should preserve this hierarchy and interaction model while
replacing Antigravity-specific choices with Air Code's own project and
model concepts.

### Primary user outcome

A user should be able to enter Agent Entry, select a project and model if needed, attach context, write a task, and start the agent without navigating through several setup screens.

### Design principle

**The home screen is a task launch surface, not a dashboard crowded with
cards.**

Do not add task statistics, promotional cards, large navigation tiles,
or decorative panels to this screen unless later product evidence
demonstrates a real need.

------------------------------------------------------------------------

## 2. Reference screenshot analysis

The supplied reference is a tall Android phone mockup on a pale, cool
background. Inside the phone:

1.  A small circular close control appears near the top-left.
2.  The product mark is centered in the upper-middle area.
3.  A greeting reads "Morning, Alex".
4.  A secondary line reads "What should we work on?"
5.  A large amount of clear space separates the greeting from the task
    controls.
6.  A compact selection row sits immediately above the composer.
7.  The composer is a wide, softly rounded rectangle with a prompt near
    its upper-left.
8.  A plus control sits at the lower-left of the composer.
9.  A small model pill sits beside the plus control.
10. A circular send arrow sits at the lower-right.

The screenshot is a visual reference, not a source of exact pixel
measurements. Air Code dimensions must be responsive to Android screen
width, density, font scale, system insets, and keyboard visibility.

### What must be carried into Air Code

-   The pale blue-white atmosphere and subtle gradient treatment.
-   Centered logo and greeting hierarchy.
-   Variable greeting and variable prompt copy.
-   Bottom-anchored composer.
-   Project and model selectors above the composer.
-   Plus-based context attachment entry point.
-   Clear, singular send action.
-   Minimal chrome and generous negative space.

### What must not be copied literally

-   The Antigravity logo or brand colours.
-   The "Cloud" selector.
-   The example GitHub repository name.
-   The "Pro" model label as a fixed model.
-   Desktop-only navigation or controls.

------------------------------------------------------------------------

## 3. Home screen layout

### 3.1 Screen regions

The screen has four conceptual vertical regions:

  -----------------------------------------------------------------------
  Region                  Contents                Behaviour
  ----------------------- ----------------------- -----------------------
  System top inset        Android status bar area Respect system insets;
                                                  theme-aware icons

  Hero                    Air Code mark,          Centered; stable
                          greeting, rotating      vertical placement
                          subtitle                

  Flexible breathing      Empty atmospheric       Expands or contracts
  space                   background              with available height

  Task launch area        Project selector, model Anchored above
                          selector, composer      navigation/IME insets
  -----------------------------------------------------------------------

The home screen must remain usable on short displays and when the
keyboard is open. The hero may move upward or reduce its spacing when
vertical space is constrained. The composer must never be hidden behind
the keyboard.

### 3.2 Suggested proportions

These are starting design constraints, not hard-coded device-independent
coordinates:

-   Horizontal page padding: 20--24 dp.
-   Hero logo: approximately 42--52 dp visual height.
-   Gap from logo to greeting: 18--24 dp.
-   Greeting: 26--30 sp, medium or semibold.
-   Subtitle: 15--16 sp, regular.
-   Selector row to composer gap: 10--12 dp.
-   Composer minimum height: approximately 104--120 dp when empty.
-   Composer corner radius: approximately 24--28 dp.
-   Composer internal horizontal padding: 16 dp.
-   Composer internal vertical padding: 12--14 dp.
-   Touch targets: at least 48 × 48 dp, even if the visible icon is
    smaller.

Do not force these values if accessibility font scaling or available
height requires a responsive adjustment.

------------------------------------------------------------------------

## 4. Background and colour direction

### 4.1 Light theme

The reference uses a near-white surface with a very soft cool-blue
atmospheric gradient. It is not a saturated blue background and should
not look like a large coloured card.

Recommended starting tokens:

  Token                      Suggested value Usage
  ------------------------ ----------------- -------------------------
  `home.background.base`           `#F8FAFC` Main canvas
  `home.background.cool`           `#EAF4FC` Subtle blue tint
  `home.background.blue`           `#DDF0FF` Faint lower/edge glow
  `surface.primary`                `#FFFFFF` Composer and popups
  `text.primary`                   `#17191D` Main text
  `text.secondary`                 `#747B84` Supporting text
  `border.subtle`                  `#E7EBF0` Fine boundaries
  `icon.primary`                   `#343A40` Primary icons
  `accent.primary`                 `#3978D5` Interactive accent only

**Gradient treatment:**

-   Use a low-contrast, multi-stop cool gradient behind the entire home
    canvas.
-   Keep the center behind the greeting almost white so text remains
    crisp.
-   A faint blue glow can sit toward the lower portion or lower corners,
    echoing the reference.
-   Avoid a visible hard gradient boundary, saturated cyan, neon blue,
    or a radial "spotlight" that competes with the content.
-   The composer should remain white or near-white and distinct through
    surface contrast, not a heavy shadow.

### 4.2 Dark theme

Do not invert the light gradient mechanically. Create a quiet dark
atmosphere with a deep neutral base and restrained blue illumination.

Suggested starting tokens:

  Token                      Suggested value Usage
  ------------------------ ----------------- -----------------------
  `home.background.base`           `#111419` Main canvas
  `home.background.cool`           `#151D29` Subtle cool region
  `home.background.blue`           `#17283A` Very faint lower glow
  `surface.primary`                `#1B2028` Composer and popups
  `text.primary`                   `#F2F4F7` Main text
  `text.secondary`                 `#A0A8B3` Supporting text
  `border.subtle`                  `#303741` Fine boundaries
  `accent.primary`                 `#83B5F5` Interactive accent

The dark background should remain predominantly neutral. Do not use a
large bright blue gradient, glassmorphism, glowing borders, or multiple
competing accent colours.

### 4.3 Logo

-   Use the Air Code brand mark, centered above the greeting.
-   Keep the mark visually small and crisp.
-   Do not reproduce Antigravity's multicolour mark.
-   The logo must have correct light/dark variants or a version that
    remains legible on both.
-   Logo is decorative on this screen unless a deliberate navigation
    action is later specified.

------------------------------------------------------------------------

## 5. Dynamic greeting and subtitle

The greeting is intentionally variable. It must not be a static "Welcome
back" label.

### 5.1 Greeting format

Use the user's local time and their configured display name.

Suggested time bands:

  Local time     Greeting
  -------------- --------------------------
  05:00--11:59   `Morning, {name}`
  12:00--16:59   `Good afternoon, {name}`
  17:00--20:59   `Good evening, {name}`
  21:00--04:59   `Working late, {name}`

The exact wording can be adjusted, but it must sound natural and
concise.

### 5.2 Name handling

-   Use the display name from the user's profile.
-   If no display name is configured, use a neutral greeting such as
    `Good morning` or `Welcome back`.
-   Never show `null`, an email address, an account ID, or an
    unformatted username as the greeting name.
-   If the user changes their display name, use the new value on the
    next render.

### 5.3 Subtitle rotation

The subtitle below the greeting changes when the user opens the Home
screen. It should invite the user to start work without feeling like an
advertisement.

Example copy pool:

-   `What should we work on?`
-   `What should we build today?`
-   `What are we working on?`
-   `What are you thinking of building?`
-   `What needs fixing today?`
-   `What are we picking up next?`
-   `Got something in mind?`
-   `Let's make progress on something.`

Rules:

1.  Choose one line when a new Home screen visit/session begins.
2.  Keep the chosen line stable while the user remains on that Home
    screen.
3.  Do not rotate the line every few seconds.
4.  Do not change it on every recomposition, state update, or keyboard
    event.
5.  Avoid selecting the exact same line on two consecutive Home visits
    when multiple options exist.
6.  Keep the copy short enough to fit comfortably on a narrow phone.
7.  Do not use overly familiar, childish, or forced motivational
    language.
8.  The line must not imply that an agent is already running.

### 5.4 Motion

-   Greeting and subtitle may fade in subtly on first entry.
-   Do not animate the greeting continuously.
-   If the subtitle changes on a new visit, use a short crossfade rather
    than a typewriter effect.
-   Respect Android reduced-motion/accessibility preferences.

------------------------------------------------------------------------

## 6. Project selector

### 6.1 Placement and appearance

Place the project selector in the horizontal selector row immediately
above the composer.

It is a compact pill with:

-   A small project/repository icon.
-   Current project name, truncated when necessary.
-   Down-chevron.
-   A clear selected/unselected state.

Default label when no project is selected: `No project`.

Do not call this selector "Cloud". Air Code uses a project context, and
project selection must be explicit.

### 6.2 Open behaviour

Tapping the pill opens a lightweight popup or bottom sheet suitable for
a phone. Prefer a bottom sheet if the list needs meaningful vertical
scrolling or if the keyboard is already visible. Avoid a full-screen
navigation transition for this simple choice.

The selector surface contains:

1.  Title: `Select project`.
2.  Optional search field when the user has enough projects for search
    to be useful; show it consistently once the list is moderately
    large.
3.  Scrollable project list.
4.  A selected indicator beside the current project.
5.  Footer actions:
    -   `Create project`
    -   `No project`

### 6.3 Project list

Each project row can show:

-   Project/repository icon.
-   Project name.
-   Optional short path or repository owner.
-   Selected checkmark.

Do not overload rows with branch, remote, last-opened date, and status
simultaneously. Put secondary information on a second muted line only
when it helps distinguish similarly named projects.

### 6.4 Empty state

When no projects exist:

-   Show `No project found`.
-   Show a concise explanation such as
    `Create a project to give your agent a workspace.`
-   Keep `Create project` as the primary action.
-   Keep `No project` as the secondary action so the user can still
    start a general task.

When a search has no matches, use `No matching projects` instead of
`No project found`.

### 6.5 Footer actions

**Create project**

-   Opens the existing Air Code create-project flow.
-   After successful creation, select the new project and close the
    selector.
-   If creation is cancelled or fails, preserve the previous selection.
-   Do not silently create a project from a selector tap.

**No project**

-   Clears the project context.
-   Updates the pill to `No project`.
-   Closes the selector.
-   Starting a task without a project must remain supported if the agent
    runtime supports a projectless task.

### 6.6 Selection persistence

-   Preserve the last selected project between Home visits.
-   Do not silently switch projects because the user opened another
    project elsewhere.
-   If the selected project is deleted or becomes unavailable, clear it
    safely and show a non-blocking explanation.
-   The selected project must be included in the task-start payload.

------------------------------------------------------------------------

## 7. Model selector

### 7.1 Placement and appearance

Place the model selector in the same row as the project selector,
immediately above the composer.

It is a compact pill showing:

-   A small model/provider indicator, if available.
-   Selected model's short display name.
-   Down-chevron.

Do not show a fabricated default model. Models are not assumed to exist
on first launch.

### 7.2 Open behaviour

Tapping the model pill opens a compact model selection surface.

The surface contains:

-   Title: `Select model`.
-   Scrollable list of configured/available models.
-   Selected model indicator.
-   `No model found` empty state when there are no configured models.
-   `Add model` action below the list.

If there are no configured models, the composer may remain visible, but
the send action must not start a task until a usable model is selected.
Tapping send should guide the user to add/configure a model rather than
silently failing.

### 7.3 Model rows

A model row should display only useful information:

-   Model display name.
-   Provider name as muted secondary text.
-   Optional capability indicators where the capability is known and
    relevant, such as vision or tool use.
-   Selected checkmark.

Avoid showing long model IDs as the primary label. Provide the exact
model ID in model details or provider configuration.

### 7.4 Model selector menu actions

The model selection surface must include:

-   Configured models.
-   `Add model`.
-   `Usage` or `Model info` entry for the currently selected model.

**UX recommendation:** Keep `Usage` as a clearly labelled item in the
model selector's overflow/details area, or a small secondary action in
the selector surface. Do not mix usage information into every model row;
it makes model selection harder to scan.

------------------------------------------------------------------------

## 8. Add model flow

The Add Model flow is a configuration workflow, not a single text field.

### 8.1 Entry point

Tapping `Add model` opens the model management popup/sheet.

It contains:

-   Header: `Add a model`.
-   Close/cancel icon at the top.
-   Search field.
-   List of models already configured in Air Code.
-   Circular plus button for adding another model/provider
    configuration.

The search field filters configured model entries by model name,
provider name, or model ID.

If no configured models exist, show an empty state explaining that the
user can add a provider and then choose a model from it.

### 8.2 Recommended information architecture

Use three clear stages:

1.  **Choose provider** --- select a provider already configured, or add
    a provider.
2.  **Choose model** --- select a model fetched from that provider.
3.  **Confirm** --- save the model configuration and return to the
    selector.

Do not combine provider credentials and model selection into one crowded
popup.

### 8.3 Add button

The circular plus button opens the provider/model configuration
sub-sheet.

The plus button must have an accessible content description such as
`Add provider or model`. It must not be the only indication of what it
does.

------------------------------------------------------------------------

## 9. Provider and model configuration sub-sheet

### 9.1 Header

At the very top:

-   A Cancel/close icon.
-   Title: `Configure model`.
-   No unnecessary multi-step progress decoration.

Cancel closes the sub-sheet without saving incomplete configuration. If
the user has unsaved edits, ask for confirmation only when losing those
edits would be meaningful.

### 9.2 Provider selection

The first section is labelled `Provider`.

Show a selectable list of providers already configured in Air Code.

At the end of that list, show:

-   Plus icon.
-   `Add a provider`.

When the user selects an existing provider:

-   Mark it selected.
-   Load/fetch its available model catalogue.
-   Show the model selector beneath the provider list.
-   Preserve the selected provider if the model fetch is temporarily
    loading.
-   Display a clear error and retry action if fetching fails.

### 9.3 Adding a provider

When the user selects `Add a provider`, replace the provider list with
the provider credential form.

The form must contain:

1.  **API key**
    -   Label: `API key`
    -   Secure/password input.
    -   Reveal/hide control.
    -   Never display the full saved key after configuration.
2.  **Base URL**
    -   Label: `Base URL`
    -   URL input.
    -   Prefill when the selected provider preset supplies a known base
        URL.
    -   Allow editing for compatible custom endpoints.

Below these fields, show a small text action:

`Select an existing provider`

This returns to the configured provider list without losing the overall
configuration screen. If the user has typed credentials, ask before
discarding them.

### 9.4 Important UX improvement: provider type/preset

The user's proposed two-field form is the minimal custom endpoint form,
but API key and Base URL alone may not identify the provider reliably.

Add a provider type/preset selector above the two fields when needed:

-   Known provider presets should prefill the Base URL and provider
    metadata.
-   A `Custom / OpenAI-compatible` option should support user-supplied
    endpoints.
-   Do not force users to enter a Base URL for a known provider if the
    app can supply it safely.
-   If a provider requires extra fields, show only the fields required
    by that provider.

This keeps the common path simple without making custom endpoints
impossible.

### 9.5 Validation and security

-   Validate API key presence before attempting a connection.
-   Validate URL syntax and require HTTPS unless the user explicitly
    configures a trusted local endpoint.
-   Never log API keys.
-   Store secrets using Android-secure storage appropriate to the app
    architecture.
-   Mask secrets in all UI after save.
-   Do not put secrets in crash reports, analytics, clipboard, or debug
    output.
-   Provide a `Test connection` action before fetching models when
    appropriate.
-   Show useful errors such as `Authentication failed`,
    `Could not reach provider`, or `No models returned`.
-   Do not claim a provider is connected until validation succeeds.

### 9.6 Model selection after provider selection

After an existing or newly added provider is selected:

-   Show a section labelled `Model`.
-   Fetch the available model list from the provider.
-   Show loading state while fetching.
-   Provide a retry action if fetching fails.
-   Provide a search field when the returned catalogue is long.
-   Show `No models found` if the provider returns an empty list.
-   Allow manual model ID entry only if the provider integration
    supports it, and label it clearly as a custom model ID.

The user selects a model from the fetched list. The selected model is
then saved as an Air Code model configuration.

### 9.7 Save behaviour

-   The primary action should read `Add model` or `Save model`,
    depending on whether this is a new or existing configuration.
-   Disable the primary action until required fields and model selection
    are valid.
-   On success, close the sub-sheet and return to the model manager.
-   The newly configured model should appear in the configured model
    list and become selectable in the Home model pill.
-   Do not automatically replace the currently selected model unless the
    user explicitly chooses the new model or no model was previously
    selected.

------------------------------------------------------------------------

## 10. Model usage and information

The model selector should offer a `Usage` / `Model info` view for the
selected model.

This should be a compact details sheet, not a separate full-screen
settings page.

### 10.1 Information to display

Show the following only when the provider/model metadata is available:

  -----------------------------------------------------------------------
  Information                         Meaning
  ----------------------------------- -----------------------------------
  Context window                      Maximum context size supported by
                                      the model

  Input pricing                       Cost per input token, if known

  Output pricing                      Cost per output token, if known

  Cached input pricing                Cached-input cost, if known

  Current context use                 Tokens or percentage used in the
                                      active conversation, if runtime
                                      exposes it

  Rate limits                         Requests/tokens limits, if provider
                                      exposes them

  Model capabilities                  Tool use, vision, image input,
                                      structured output, etc., only when
                                      verified

  Provider                            Configured provider name

  Model ID                            Exact provider model identifier
  -----------------------------------------------------------------------

### 10.2 Distinguish model limits from current usage

Do not confuse:

-   **Context window:** The model's maximum supported context.
-   **Current context use:** The amount currently consumed by the active
    conversation.
-   **Provider quota/rate limit:** The provider's account-level usage or
    throttling.

These are different values and must have different labels.

### 10.3 Unknown information

Never invent context sizes, token prices, quotas, or capabilities.

If a value is not available, show `Not provided by provider` or omit the
row. Do not display zero, because zero implies a real measured value.

### 10.4 Context visualisation

If current context usage is available, show a restrained progress bar
with a percentage and a readable label, for example:

`Context used · 32%`

Use a warning state only when the context is genuinely approaching a
configured threshold. Do not use a dramatic red bar for ordinary usage.

------------------------------------------------------------------------

## 11. Composer design

### 11.1 Overall shape

The composer is the main interactive element on the Home screen.

It should be:

-   Wide, aligned to the page's horizontal padding.
-   Softly rounded, approximately 24--28 dp.
-   White/near-white in light theme and a raised neutral surface in dark
    theme.
-   Visually quiet, without a thick outline.
-   Separated from the background by a very subtle border or soft
    elevation.
-   Large enough to feel like a writing surface, not a one-line search
    field.

Avoid turning the composer into a tall card full of chips and controls.

### 11.2 Internal layout

The composer has two internal rows:

**Top input area** - Multiline prompt input. - Placeholder text changes
between sessions. - Text starts at the upper-left. - Input expands
vertically as the user types, within a sensible maximum height. - Long
content scrolls internally after reaching the maximum height.

**Bottom action row** - Left: plus/context button. - Next to it:
optional selected-context count or compact attachment indicator when
needed. - Right: circular send button. - Send button changes to a
stop/cancel action only in an active task composer context where that
action is appropriate.

Do not put the model pill inside the composer. Keep project and model
selectors above it, matching the reference hierarchy.

### 11.3 Placeholder rotation

Example placeholders:

-   `Describe a task or ask a question`
-   `What should I build?`
-   `Tell the agent what needs to change`
-   `Describe the bug you're chasing`
-   `What would you like to improve?`

Rules:

-   Choose once per Home visit/session.
-   Keep stable while the user is typing.
-   Never replace user-entered text.
-   Avoid rotating the placeholder while the keyboard is open.
-   Use neutral, useful language rather than jokes or marketing copy.

### 11.4 Composer sizing

Suggested starting constraints:

-   Empty composer: approximately 104--120 dp high.
-   Minimum width: fill available content width.
-   Corner radius: 24--28 dp.
-   Prompt text: 15--16 sp.
-   Input line height: comfortable and readable.
-   Action icon visible size: approximately 20--22 dp.
-   Touch target: at least 48 dp.

The composer should grow for multiline text, but should not consume the
whole screen. After its maximum height, the input area scrolls
internally.

### 11.5 Send button states

  -----------------------------------------------------------------------
  State                   Appearance              Behaviour
  ----------------------- ----------------------- -----------------------
  Empty prompt            Disabled or subdued     Cannot start task
                          arrow                   

  Prompt entered, valid   Enabled arrow           Starts task
  setup                                           

  No model configured     Setup guidance          Opens model setup

  Submitting              Progress indicator      Prevent duplicate
                                                  submit

  Active task, if         Stop control in task    Stops only after clear
  composer is reused      screen                  user action

  Submission error        Restored send action    Allows retry
                          plus error              
  -----------------------------------------------------------------------

Do not silently discard a prompt if model configuration is missing.
Preserve the text while guiding the user to configure a model.

### 11.6 Keyboard behaviour

-   Composer moves above the Android IME.
-   Project/model selector row may remain visible if space permits;
    otherwise it can scroll with the home content.
-   Keep the prompt field focused when the user returns from a selector
    if that was the previous focus state.
-   Tapping outside should dismiss the keyboard only when it does not
    accidentally activate another control.
-   Do not let the send button overlap the keyboard or gesture
    navigation area.
-   Respect display cutouts and system insets.

------------------------------------------------------------------------

## 12. Context attachment menu

### 12.1 Entry point

Tapping the plus icon inside the composer opens a minimal context menu.

The menu should be a compact bottom sheet or anchored popup with a clear
title such as `Add context`.

It should not open the Android file picker immediately. First ask which
type of context the user wants to attach.

### 12.2 Context types

Provide these entries:

  -----------------------------------------------------------------------
  Type                                Action
  ----------------------------------- -----------------------------------
  Images                              Select one or more images

  Videos                              Select video files

  Files                               Browse and attach documents or
                                      other supported files

  Actions                             Attach or invoke a supported
                                      action/tool context

  Folder                              Choose a project folder or
                                      directory

  Mentions                            Reference a supported project
                                      resource, agent, file, or context
                                      item

  Browser                             Add a URL or browser page context
  -----------------------------------------------------------------------

The exact supported types must reflect Air Code runtime capabilities. Do
not display an option that has no working implementation.

### 12.3 Menu design

-   Use a clean list or compact two-column grid depending on available
    width.
-   Each item has a recognisable icon and short label.
-   Keep icon style consistent.
-   Avoid colourful icon tiles for every item.
-   Use a subtle selected/pressed state.
-   Make the menu scrollable if the available height is constrained.

### 12.4 Attachment behaviour

-   After choosing a type, launch the appropriate picker or secondary
    input.
-   Return to the composer without clearing prompt text.
-   Display attached items as compact chips or a small preview strip
    inside the composer.
-   Images should have thumbnails.
-   Videos should show a thumbnail or video icon and filename.
-   Other files should show file type icon and truncated filename.
-   Allow removing an attachment before sending.
-   Show clear progress and failure states for large uploads.
-   Enforce supported file types and size limits with an understandable
    message.

### 12.5 Actions and mentions

**Actions** should expose only actions registered and permitted by Air
Code. The UI must not imply that arbitrary system commands are safe or
automatically executable.

**Mentions** should support contextual references such as files,
folders, project resources, or agents only where the runtime supports
them. Selecting a mention should insert a structured reference or a
visible token in the prompt, not merely copy a filename string with no
resolution.

### 12.6 Browser context

-   Offer a URL field or a way to choose an available browser page.
-   Validate URL format.
-   Show the page title/domain when metadata is available.
-   Make clear whether Air Code is attaching a URL, a page snapshot, or
    a live browser session. These are not interchangeable.
-   Never imply browser access exists if no browser integration is
    configured.

------------------------------------------------------------------------

## 13. Interaction flows

### 13.1 Start a task with an existing project and model

1.  User opens Home.
2.  Greeting and subtitle are selected for this visit.
3.  User confirms or changes project.
4.  User confirms or changes model.
5.  User enters a task prompt.
6.  User optionally attaches context.
7.  User taps Send.
8.  Air Code validates the prompt, project context, model configuration,
    and attachments.
9.  A task is created.
10. Navigate to the Agent Workspace and show the new task immediately.

### 13.2 Start a task without a project

1.  User opens project selector.
2.  User chooses `No project`.
3.  Pill changes to `No project`.
4.  User enters a prompt and selects a model.
5.  Task starts without project context, if supported by the runtime.

If projectless execution is not supported by the selected agent mode,
explain why and request a project. Do not fail silently.

### 13.3 First launch with no projects and no models

1.  Home opens with a neutral greeting and subtitle.
2.  Project pill reads `No project`.
3.  Model pill indicates `No model`.
4.  User may choose `Create project` or continue with no project if
    supported.
5.  User taps the model pill.
6.  Empty state reads `No model found`.
7.  User taps `Add model`.
8.  User adds or selects a provider.
9.  Air Code fetches provider models.
10. User selects a model and saves.
11. Model appears in the selector.
12. User can now start a task.

The app must not seed fake providers or fake models merely to make the
interface look populated.

### 13.4 Add an existing provider model

1.  User opens model selector.
2.  User taps `Add model`.
3.  Model manager opens.
4.  User taps the circular plus button.
5.  User selects an already configured provider.
6.  Air Code fetches available models.
7.  User selects a model.
8.  User saves.
9.  New model appears in the model manager and selector.

### 13.5 Add a new provider

1.  User opens model manager.
2.  User taps plus.
3.  User selects `Add a provider`.
4.  Provider list is replaced by the credential form.
5.  User chooses a provider preset or custom-compatible provider.
6.  User enters API key and Base URL when required.
7.  User tests/saves the provider.
8.  Air Code validates credentials and fetches model catalogue.
9.  User selects a model.
10. User saves the model configuration.

If provider validation fails, preserve entered non-secret form values
where safe, keep the user in context, and show a specific error. Never
echo the API key in an error message.

### 13.6 Inspect model usage

1.  User opens model selector.
2.  User opens `Usage` / `Model info`.
3.  Air Code displays known context, pricing, limits, and capabilities.
4.  Current conversation context is shown only if runtime data is
    available.
5.  User closes the details sheet and returns to the same selection
    state.

------------------------------------------------------------------------

## 14. States and edge cases

The design must include and document these states:

### Home

-   First launch.
-   Returning user.
-   No project selected.
-   Selected project unavailable.
-   No model configured.
-   Model provider offline.
-   Greeting with missing display name.
-   Small-height device.
-   Large font scale.
-   Keyboard open.
-   Prompt empty.
-   Prompt with long multiline text.
### Project selector

-   Loading projects.
-   Projects available.
-   No projects exist.
-   Search with no results.
-   Project selected.
-   Project deleted/unavailable.
-   Project creation in progress.
-   Project creation failure.

### Model selector and manager

-   No models configured.
-   Models loading.
-   Models available.
-   Model selected.
-   Provider unavailable.
-   Model catalogue fetch failure.
-   No models returned by provider.
-   Search with no results.
-   Model configuration incomplete.
-   Duplicate model configuration.
-   Provider removed while a model references it.

### Context menu and attachments

-   Menu open.
-   Picker open.
-   Attachment loading.
-   Attachment ready.
-   Unsupported file.
-   Upload failure.
-   Attachment removed.
-   Permission denied.
-   Browser URL invalid.
-   Unsupported context type.

### Composer

-   Empty.
-   Focused.
-   Typing.
-   Multiline.
-   Attachment present.
-   Submitting.
-   Submission failed.
-   Submission successful.

------------------------------------------------------------------------

## 15. Accessibility and touch requirements

-   Minimum touch target: 48 × 48 dp.
-   Text contrast must meet Android accessibility expectations.
-   Do not communicate selection only through colour; include a
    checkmark or semantic state.
-   All icon-only controls require content descriptions.
-   Support Android font scaling without clipping.
-   Support TalkBack labels and logical focus order.
-   Do not rely on hover states.
-   Keep the send action distinguishable from the context action.
-   Provide clear focus indication for keyboard navigation where
    applicable.
-   Respect reduced-motion settings.

------------------------------------------------------------------------

## 16. Component inventory

Implementation should use reusable components rather than
screen-specific copies.

  Component                      Responsibility
  ------------------------------ -------------------------------------------
  `HomeBackground`               Theme-aware atmospheric background
  `AirCodeMark`                  Brand mark
  `HomeGreeting`                 Time-aware greeting and user name
  `RotatingHomePrompt`           Session-stable subtitle
  `ProjectSelectorPill`          Current project and selector trigger
  `ProjectPickerSheet`           Search/list/empty/footer actions
  `ModelSelectorPill`            Current model and selector trigger
  `ModelPickerSheet`             Configured model list and Add Model
  `ModelManagerSheet`            Search and configured model management
  `ProviderConfigurationSheet`   Provider selection and credentials
  `ProviderCredentialForm`       API key, Base URL, validation
  `ProviderModelPicker`          Fetched model catalogue and selection
  `ModelUsageSheet`              Context, pricing, limits and capabilities
  `TaskComposer`                 Prompt input and action row
  `ContextAttachmentMenu`        Context type selection
  `AttachmentPreview`            Attached context previews/removal
  `SendTaskButton`               Validation and task submission

All sheets and popups should share a consistent surface, corner radius,
drag/close behaviour, typography, and accessibility treatment.

------------------------------------------------------------------------

## 17. State and data requirements

The UI should be driven by real application state.

Minimum conceptual data:

### Project selection

-   `projectId` (nullable)
-   `displayName`
-   `repository/path` when applicable
-   `availability/status`

### Provider

-   `providerId`
-   `displayName`
-   `providerType`
-   `baseUrl`
-   secure credential reference
-   connection/validation status

### Model

-   `modelConfigId`
-   `providerId`
-   `modelId`
-   `displayName`
-   known context window
-   known pricing
-   known capabilities
-   availability/status

### Composer

-   prompt text
-   selected project ID
-   selected model configuration ID
-   attachment references
-   submission state
-   validation/error state

### Dynamic copy

-   local time band
-   user display name
-   selected subtitle for current Home visit
-   selected placeholder for current Home visit

Persist project/model preferences where appropriate. Keep temporary
prompt and attachment state when a user opens and closes a selector. Do
not persist sensitive credentials in ordinary preferences or logs.

------------------------------------------------------------------------

## 18. Behavioural rules and implementation safeguards

1.  **No fake data.** Empty states are real product states, not failures
    to be hidden.
2.  **No silent context changes.** Project and model selection must be
    visible and explicit.
3.  **No lost prompt.** Opening selectors or attachment pickers must not
    clear the typed prompt.
4.  **No invented model metadata.** Only display context, pricing,
    limits, and capabilities from reliable metadata.
5.  **No false provider success.** A provider is connected only after a
    successful validation step.
6.  **No insecure secret handling.** API keys must be stored and
    transmitted securely.
7.  **No dead context actions.** Every displayed attachment type must
    have a working flow or be clearly marked unavailable.
8.  **No recomposition-driven copy changes.** Greeting and subtitle
    selection must be stable for the current visit.
9.  **No overbuilt home screen.** Keep the visual focus on greeting and
    task composition.
10. **No forced project requirement.** Allow projectless tasks when the
    runtime supports them.

------------------------------------------------------------------------

## 19. Acceptance criteria

The Home / Agent Entry interface is ready for implementation review
when:

-   [ ] Light and dark backgrounds reproduce the quiet, cool atmospheric
    direction without excessive saturation.
-   [ ] Air Code logo is centered above the greeting.
-   [ ] Greeting changes correctly by local time and uses the profile
    display name safely.
-   [ ] Subtitle changes on a new Home visit and remains stable during
    that visit.
-   [ ] Project and model pills sit directly above the composer.
-   [ ] Project selector has a scrollable list, `Create project`, and
    `No project`.
-   [ ] Project empty state says `No project found`.
-   [ ] Model selector supports an empty state and `Add model`.
-   [ ] Model manager has search and a circular plus action.
-   [ ] Provider configuration supports existing providers and adding a
    provider.
-   [ ] New-provider form includes API key and Base URL where required.
-   [ ] `Select an existing provider` returns to the provider list.
-   [ ] Model catalogue is fetched from the selected provider and
    selectable.
-   [ ] Model usage/details show only verified metadata.
-   [ ] Composer matches the reference's large, soft, rounded writing
    surface.
-   [ ] Plus opens the minimal context-type menu.
-   [ ] Context types include images, videos, files, actions, folder,
    mentions, and browser where supported.
-   [ ] Send action validates setup and starts a task without losing
    prompt/context.
-   [ ] Keyboard, small screens, large font scale, loading, failure, and
    empty states are designed.
-   [ ] No persistent bottom navigation is added to this home interface.

------------------------------------------------------------------------

## 20. Open product decisions

These details should be confirmed before implementation if they are not
already defined elsewhere in Air Code:

1.  Whether a projectless task can run in every execution mode.
2.  Which provider presets are supported initially.
3.  Whether custom providers use an OpenAI-compatible API contract or
    multiple provider protocols.
4.  Whether provider connection validation and model catalogue fetching
    happen in one step or separate steps.
5.  Which context types are supported by the current runtime: actions,
    folders, mentions, browser pages, images, videos, and files.
6.  Which model metadata can be fetched reliably from each provider.
7.  Whether the Home composer starts a new task only, or can also resume
    an existing conversation.

Do not block the visual design on unknown backend details. Design honest
loading, unavailable, and unsupported states until the runtime contract
is finalised.

------------------------------------------------------------------------

## 21. Final design summary

Air Code Home should feel like a quiet workspace waiting for the user's
next instruction.

The hierarchy is:

1.  **Air Code mark**
2.  **Time-aware personal greeting**
3.  **Rotating, concise invitation to work**
4.  **Project selector + model selector**
5.  **Large prompt composer**
6.  **Context attachment action + send action**

The home screen should not feel like a settings page. Provider and model
configuration should appear only when the user intentionally opens model
management. Context selection should be one tap away from the composer.
Project and model choices should remain visible, understandable, and
easy to change.

The reference's strongest idea is not a particular colour or radius. It
is the reduction of the entire starting experience to one clear
question: **What should we work on?**


---

# 22. Agent Workspace — conversation and live execution interface

**Status:** Added to the Home / Agent Entry specification  
**Scope:** The screen opened after a task is submitted, including conversation header, generated task title, overflow actions, live execution status, activity inspection, streaming output, tool calls, and rich Markdown rendering.

This section defines the next screen in the Air Code workflow. It is not a separate chat product bolted onto the home screen. It is the live workspace for a task created from the Home composer.

## 22.1 Navigation transition from Home

When the user submits a valid prompt:

1. Validate the selected model, project context, prompt, and attachments.
2. Create the task/conversation using the existing agent runtime.
3. Navigate to the Agent Workspace immediately after the task has been accepted by the runtime.
4. Preserve the original user prompt and all attached context.
5. Begin rendering the conversation while the agent is working.
6. Do not wait for the agent to finish before opening the workspace.

The transition must feel immediate. If task creation is still pending, show a clear creating/starting state rather than a blank conversation.

### Back navigation

- The top-left control in the Agent Workspace is a **back arrow (`‹` / left chevron)**, not a close or cancel `X`.
- Tapping it returns to the previous screen, normally Home or the originating project context.
- It does not cancel, stop, archive, or delete the running agent.
- If the agent is still running, it continues according to the runtime's lifecycle.
- Returning to the conversation must restore its scroll position and visible state where practical.
- A running task must remain discoverable from the Home dashboard or task list.

The back arrow is navigation only. Stop/cancel execution belongs in the task controls and must be visually distinct.

## 22.2 Conversation header

The header is compact and remains visible while the conversation is open.

### Required elements

| Element | Behaviour |
|---|---|
| Back arrow | Returns to the previous screen without stopping the agent |
| Conversation title | Automatically generated from the user's initial task |
| Three-dot menu | Opens conversation actions |
| Live status | Shows the current execution state when useful and space permits |

### Automatically generated conversation title

When a task is created, Air Code should generate a short title based on the initial user prompt.

Examples:

- `Fix checkout validation`
- `Build authentication flow`
- `Review database schema`
- `Investigate build failure`

Rules:

1. Generate the title from the initial task prompt, not from a random template.
2. Keep it concise and descriptive.
3. Avoid generic titles such as `New Chat`, `AI Conversation`, or `Untitled` once a usable title is available.
4. The title may initially display a temporary state such as `New task` while title generation is pending.
5. Replace the temporary title when the generated title becomes available.
6. Do not continuously regenerate the title as the conversation evolves.
7. Preserve a user-edited title. Automatic title generation must never overwrite a manual rename.
8. Truncate long titles in the header, but retain the full title in the conversation list and rename interface.
9. If title generation fails, use a safe shortened version of the initial prompt as a fallback.

The title is conversation metadata, not a message in the transcript.

## 22.3 Conversation overflow menu

Tapping the three-dot button opens a compact menu or bottom sheet containing conversation-level actions.

### Required menu actions

| Action | Behaviour |
|---|---|
| Files | Opens files and artifacts associated with this conversation |
| Subagents | Opens the subagent activity/list for this task |
| Rename | Allows the user to edit the generated conversation title |
| Pin / Unpin | Pins or unpins the conversation in the dashboard |
| Archive | Moves the conversation out of the active list without deleting it |
| Delete | Deletes the conversation after explicit confirmation |

### Menu rules

- Show `Pin` or `Unpin` based on current state, not both.
- Show `Archive` only when the conversation is not already archived, or provide `Unarchive` in the archived state.
- Keep `Delete` visually separated from ordinary actions and style it as destructive.
- Do not delete a conversation immediately after the menu item is tapped. Show a confirmation dialog describing what will be deleted.
- Archiving must not be represented as deleting.
- Pinning must not change execution state.
- Opening Files or Subagents must preserve the conversation's current state and return context.

### Files action

The Files destination should show task-related outputs and relevant workspace files where available. It must distinguish:

- Files created by the agent.
- Files modified by the agent.
- Files attached by the user.
- Other referenced project files.

Do not label every file in the repository as an output of this conversation. Show provenance where the runtime can provide it.

### Subagents action

Show only subagents belonging to the selected conversation/task. Each entry should expose available information such as:

- Subagent name or role.
- Task description.
- Current status.
- Recent activity.
- Result or error when complete.

Do not fabricate subagents when the runtime did not spawn any. Show a clear empty state such as `No subagents for this task`.

## 22.4 Live agent status

The Agent Workspace must expose the agent's current state continuously while work is in progress.

This is a first-class part of the interface, not decorative text.

### Status presentation

Use a compact status row or status surface near the conversation header. It should contain:

- A small state-appropriate icon or animation.
- A short human-readable status label.
- Optional elapsed time or concise current activity when available.
- A tap target that opens the detailed live activity view.

The status must update from actual runtime events. Do not simulate progress or rotate through status messages on a timer.

### Required status states

| Runtime state | User-facing label | Visual treatment |
|---|---|---|
| Starting | `Starting agent…` | Subtle loading indicator |
| Thinking | `Thinking…` | Small animated thinking indicator |
| Waiting for tool | `Running a tool…` | Tool/activity icon with progress state |
| Waiting for approval | `Waiting for approval` | Clear attention state |
| Waiting for cloud | `Waiting for cloud…` | Cloud/queue indicator |
| Running | `Working…` or a specific activity | Active indicator |
| Responding | `Writing response…` | Subtle streaming indicator |
| Completed | `Completed` | Quiet success state |
| Failed | `Something went wrong` | Error state with details/retry where supported |
| Stopped | `Stopped` | Neutral stopped state |
| Paused | `Paused` | Neutral paused state |
| Needs input | `Needs your input` | Attention state |

Use exact runtime state names internally and map them to concise user-facing labels. Do not show a misleading status if the underlying runtime reports a different state.

### Status transition rules

- Update status when a real agent/runtime event occurs.
- Keep the latest status visible without requiring the user to scroll to the bottom of the transcript.
- Avoid flickering between states during rapid event sequences.
- If a state is very brief, it may be represented in the activity timeline without forcing a visible header transition.
- If the agent is waiting for user approval or input, the state must remain visible until resolved.
- If cloud execution is queued or unavailable, explain that state rather than showing generic `Thinking…`.
- On completion, replace the animated indicator with a stable completed state.
- On failure, expose an actionable error detail. Do not hide the failure behind a generic red dot.

## 22.5 Live activity inspection

Tapping the live status opens a detailed activity surface.

This surface should show the agent's current and recent work as a chronological, continuously updating event list.

### Activity event types

The activity view should support runtime events such as:

- Agent started.
- Thinking or planning.
- Tool requested.
- Tool execution started.
- Tool execution completed.
- Tool execution failed.
- File read.
- File written or edited.
- Command started.
- Command output received.
- Browser navigation or interaction.
- Approval requested.
- Approval granted or denied.
- Subagent spawned.
- Subagent progress or completion.
- Waiting for cloud/runtime.
- User input requested.
- Agent response completed.

Only render event types actually emitted by the runtime. The list above is the supported UI vocabulary, not a requirement to invent events.

### Activity row structure

Each event should show:

1. Small event icon.
2. Concise event label.
3. Optional target or tool name.
4. Timestamp or elapsed duration where useful.
5. State indicator.
6. Expand/collapse affordance when detailed information exists.

Examples:

- `Read src/auth/session.kt`
- `Ran ./gradlew test`
- `Edited LoginViewModel.kt`
- `Waiting for command approval`
- `Subagent · Explore database layer`

### Activity interaction

- New events appear at the end of the chronological list.
- The view should auto-follow new events while the user is already at the bottom.
- If the user scrolls upward to inspect older events, do not forcibly pull them back to the bottom.
- Show a `New activity` affordance when new events arrive while the user is reading older entries.
- Tapping an event expands its details where available.
- Long outputs should be collapsible and should not dominate the entire activity list.
- The activity surface must distinguish pending, running, successful, failed, and approval-required events.
- Provide a clear way to return to the conversation without losing the conversation's scroll position.

## 22.6 Conversation timeline

The conversation is a chronological timeline of user and agent messages, tool activity, and interaction events.

Do not render every event as a large rounded card. Use visual hierarchy and compact inline treatments.

### Supported timeline item types

| Item | Rendering |
|---|---|
| User message | Clearly distinguishable user message surface |
| Assistant text | Normal readable message content |
| Assistant streaming text | Incrementally updated assistant content |
| Thinking/planning | Compact expandable status or activity block, subject to runtime exposure |
| Tool call | Compact tool row with name, state and expandable details |
| Tool result | Collapsible output block or concise summary |
| Approval request | Distinct approval surface with clear actions |
| User clarification request | Clear question block with response controls |
| Error | Readable error block with relevant recovery action |
| Subagent event | Compact nested/linked activity row |
| Final response | Complete assistant message with rich rendering |

### Message styling

- User messages should be easy to distinguish without taking over the screen.
- Assistant responses should use the available content width and readable typography.
- Tool execution rows should be compact and visually secondary to the assistant's actual explanation.
- Approval requests must be visually prominent because they require user attention.
- Errors must be unambiguous and must not look like ordinary tool output.
- Avoid placing every paragraph inside a separate card.
- Keep vertical spacing consistent across message types.

## 22.7 Tool call and tool result rendering

Air Code already uses Pi-derived agent/runtime code. Reuse its existing event model, tool execution lifecycle, streaming support, and message structures wherever available.

Do not build a second parallel tool system solely for UI rendering.

### Tool call row

A tool call should render as a compact, expandable row containing:

- Tool icon or generic tool icon.
- Human-readable tool name.
- Short summary of the action or target.
- Execution state.
- Duration when available.
- Expand/collapse control.

Example labels:

- `Read file`
- `Edit file`
- `Run command`
- `Search project`
- `Open browser`
- `Create file`

Use the actual tool name and structured arguments/results from the runtime. Friendly labels are presentation mappings only; preserve the original tool identity in the underlying data.

### Expanded tool details

Where the runtime exposes the relevant data, show:

- Tool name.
- Sanitised arguments or input.
- Target path, command, URL, or resource.
- Execution output.
- Exit code or error.
- Start/end time or duration.

### Output handling

- Keep short output inline.
- Collapse long output by default.
- Provide an explicit expand/collapse control.
- Preserve whitespace and code formatting for terminal output.
- Apply output limits and truncation safely for very large results.
- Never silently discard an error or non-zero exit status.
- Avoid rendering untrusted tool output as executable HTML or active UI.

### Tool states

Support at least:

- Queued.
- Running.
- Waiting for approval.
- Succeeded.
- Failed.
- Cancelled.

The row should update in place as the runtime emits lifecycle events, rather than rendering duplicate rows for each state transition.

## 22.8 Approval requests

When a tool or action requires approval, show a distinct approval block in the conversation and update the live status to `Waiting for approval`.

The approval block should identify:

- What action is being requested.
- The tool or operation involved.
- The target resource, command, path, or URL where available.
- The permission scope.
- The consequences of allowing the action, in plain language.

Actions:

- `Allow` / the specific approval action supported by the runtime.
- `Deny`.

Rules:

- Never preselect or automatically trigger an approval.
- Do not make the entire card a one-tap approval surface.
- Keep allow and deny actions visually distinct.
- Show the resolved state after the user acts.
- Preserve the request in the timeline after it is resolved.
- Do not claim that a command ran until the runtime confirms execution.
- If approval expires or becomes invalid, show that explicitly.

## 22.9 Proper Markdown rendering

Markdown is a core capability of the Agent Workspace. Use the Markdown parsing and rendering capabilities already available through the Pi-derived codebase where possible.

Do not treat assistant responses as plain strings with basic bold and newline formatting. The interface must render structured Markdown properly, including streamed/incomplete content.

### Required Markdown support

- Headings (`#`, `##`, `###`, and lower levels).
- Paragraphs and line breaks.
- Bold and italic text.
- Strikethrough.
- Ordered and unordered lists.
- Nested lists.
- Task/check lists.
- Inline code.
- Fenced code blocks with language labels.
- Syntax highlighting for supported languages.
- Blockquotes.
- Tables.
- Horizontal rules.
- Links.
- Images when the source and runtime support them.
- Escaped Markdown characters.
- Mathematical notation when supported by the existing renderer.
- Markdown content inside tool results and generated artifacts where appropriate.

### Code block rendering

Code blocks need a dedicated presentation:

- Language label when detected or supplied.
- Monospaced code typography.
- Syntax highlighting where supported.
- Horizontal scrolling for long lines rather than destroying indentation.
- Copy-code action.
- Optional line numbers where they improve readability.
- Clear separation from surrounding prose.
- Correct rendering in both light and dark themes.

Do not wrap every code block in a giant decorative card. Use a restrained surface and border.

### Streaming Markdown

Streaming content is often temporarily incomplete. The renderer must:

- Render valid content incrementally.
- Avoid crashing or visibly breaking when a fence, table, link, or emphasis delimiter is incomplete.
- Reconcile the final parsed document when the message completes.
- Avoid duplicating content as new stream chunks arrive.
- Preserve scroll-follow behaviour unless the user has scrolled away from the bottom.
- Avoid expensive full-screen recomposition for every token where the implementation can update message content efficiently.

### Security and links

- Treat Markdown from the model and tool output as untrusted content.
- Do not execute embedded scripts or arbitrary HTML.
- Sanitize or disable unsafe raw HTML.
- Open links through a safe external/custom-tab flow with clear destination visibility.
- Do not automatically fetch arbitrary linked resources merely because a Markdown link was rendered.
- Apply safe handling to image URLs and local file references.

### Reuse existing Pi capabilities

Before implementing a custom Markdown renderer, inspect the Pi-derived runtime and current Android integration for:

- Existing message content structures.
- Markdown parsing utilities.
- Code fence and language metadata.
- Tool call/result event structures.
- Streaming event boundaries.
- Existing renderer or formatter utilities.
- Existing artifact and attachment metadata.

Use the existing implementation when it is suitable. Build only the missing Android presentation layer or compatibility adapters. Avoid reimplementing parser semantics already handled by the upstream code.

## 22.10 Pi runtime integration requirements

The Agent Workspace must be an event-driven presentation layer over the existing Pi-derived agent runtime.

### Reuse existing runtime behaviour

Where already present in the codebase, reuse:

- Agent/session lifecycle.
- Message and assistant response structures.
- Incremental streaming.
- Tool call and result events.
- Tool execution state.
- Approval/permission events.
- Session identifiers and conversation history.
- Subagent lifecycle and events.
- File and artifact references.
- Model/provider metadata.
- Cancellation/stop handling.

Do not duplicate agent orchestration in the Compose UI.

### UI state mapping

The Android layer should map runtime events into stable UI state:

| Runtime information | UI responsibility |
|---|---|
| Session created | Create/open conversation |
| User message accepted | Render user message |
| Assistant stream chunk | Update assistant message |
| Tool call event | Create/update tool row |
| Tool result event | Resolve tool row and show result |
| Approval event | Show approval request and waiting state |
| Subagent event | Update subagent activity |
| Agent status event | Update live status |
| Session completed | Show completed state |
| Session failed | Show error state |
| Stop/cancel result | Show stopped state only after confirmation |

The exact event names and data structures must be verified against the current repository. This document specifies presentation behaviour, not invented Pi API names.

### Performance

- Keep the conversation responsive during long streams.
- Avoid rerendering the entire message history for every token.
- Use stable message/event identifiers.
- Preserve scroll position when older messages or activity details update.
- Keep tool output lazy/collapsible where practical.
- Handle process restarts and reconnection according to the runtime's actual persistence model.
- Never show stale `Running` status indefinitely when the runtime has disconnected or the session state is unknown.

## 22.11 Composer inside the Agent Workspace

The Home composer and Agent Workspace composer share a visual language, but they serve different purposes.

### Agent Workspace composer

- Anchored above the Android keyboard.
- Supports multiline follow-up messages.
- Supports the same context attachment entry point where supported.
- Retains the selected conversation/model context.
- Send submits a follow-up to the current conversation, not a new unrelated task.
- During active execution, the user may be allowed to send a steering message if the runtime supports it.
- If the runtime does not support concurrent steering, disable or queue the action with a clear explanation.
- Do not silently create a new session when the user intended to continue the current conversation.

### Stop behaviour

- Stop is a separate explicit control when the agent is actively executing.
- Back navigation never stops the agent.
- Stopping requires a runtime cancellation request.
- Show `Stopping…` while cancellation is pending.
- Show `Stopped` only after the runtime confirms the stop or the session reports that state.
- If cancellation fails, show the failure and retain the correct execution status.

## 22.12 Scroll and activity behaviour

- New user messages should bring the conversation to the latest message.
- During assistant streaming, follow the bottom while the user has not manually scrolled away.
- If the user scrolls upward, preserve their reading position.
- Show a compact `Jump to latest` control when new content arrives off-screen.
- Do not force-scroll when the user is reading earlier tool output or code.
- Keep the composer accessible without covering the final lines of the conversation.
- When opening Files, Subagents, or Activity, preserve the originating conversation scroll position.

## 22.13 Agent Workspace acceptance criteria

- [ ] Back arrow appears in the top-left and does not cancel execution.
- [ ] Conversation title is automatically generated from the initial task.
- [ ] Manual rename is supported and protected from later auto-overwrite.
- [ ] Three-dot menu exposes Files, Subagents, Rename, Pin/Unpin, Archive, and Delete.
- [ ] Delete requires explicit confirmation.
- [ ] Live status reflects actual runtime events.
- [ ] Thinking, approval waiting, cloud waiting, tool execution, completion, failure, and stopped states are represented.
- [ ] Tapping live status opens a continuously updating activity view.
- [ ] Activity rows can expand when details are available.
- [ ] Conversation timeline supports user, assistant, tool, approval, error, and subagent items.
- [ ] Tool calls update in place as their execution state changes.
- [ ] Tool outputs are readable, expandable, and safely rendered.
- [ ] Approval requests are explicit and require deliberate user action.
- [ ] Assistant Markdown renders headings, lists, tables, code, links, quotes, and other supported syntax correctly.
- [ ] Code blocks support syntax highlighting and copy.
- [ ] Markdown rendering handles incomplete streaming content safely.
- [ ] Existing Pi-derived runtime structures and capabilities are reused instead of duplicated.
- [ ] Back navigation, scrolling, and opening supporting surfaces preserve conversation state.
- [ ] Stop is distinct from Back and only reports success when the runtime confirms it.

---

## 23. Updated scope and document status

This document now covers two connected interface areas:

1. **Home / Agent Entry:** The greeting, dynamic copy, project/model selection, provider setup, context attachment, and task submission.
2. **Agent Workspace:** The conversation header, generated title, overflow menu, live status, activity inspection, tool rendering, approvals, Markdown, and Pi runtime integration.

The remaining product areas should be specified in separate sections or companion documents after their actual Antigravity reference behaviour and Air Code runtime capabilities are investigated. Do not treat the current document as the complete Air Code app specification.

---

# 24. Composer execution-permission selector

**Decision:** The composer includes a compact permission selector beside the Send button. The user chooses one of two execution policies before submitting a task.

## 24.1 Placement and appearance

- Place the permission selector in the composer action row, immediately to the left of the Send button.
- Use a small icon-led pill or compact icon button with a clear selected-state indicator.
- The selected policy must be visible before the task is sent. Do not hide the active policy only inside a menu.
- Tapping the control opens a minimal two-option menu or bottom sheet.
- The menu should explain the practical difference in plain language.
- Keep the Send button visually distinct and at the far right.
- On narrow screens, the selector may collapse to an icon plus short label, but its meaning must remain discoverable through an accessible label and the opened menu.

## 24.2 Available policies

### Option A: Run without approval prompts

Suggested label: **Run without restrictions**

Description: The agent does not pause to ask for user approval before executing actions.

Behaviour:
- Do not show approval prompts for tool operations merely because they are potentially risky.
- Let the agent proceed using the permissions already granted to the app/runtime and the configured workspace/provider capabilities.
- Continue to show live activity, tool calls, file changes, command output and errors.
- Keep Stop available while execution is active.
- Do not imply that this mode grants permissions the operating system, runtime, provider or workspace has not granted.

### Option B: Ask before risky commands

Suggested label: **Ask before risky commands**

Description: The agent can perform ordinary work, but pauses for confirmation before operations classified as risky.

Behaviour:
- Ordinary read operations, normal edits, and routine build/test commands may proceed without a prompt, according to the configured tool policy.
- Ask before destructive file operations, destructive shell commands, sensitive system changes, publishing/deployment, or external actions that can have significant consequences.
- Display the exact operation, target and relevant scope in the approval surface.
- Require an explicit Allow or Deny action.
- Resume only after the runtime confirms the approval decision.
- Keep the conversation status at **Waiting for approval** until resolved.

This is the recommended default for new users.

## 24.3 Policy persistence and scope

- The selected policy is attached to the task/session at creation time.
- The chosen policy is visible in the conversation's task metadata.
- The composer remembers the user's most recently selected policy for the next task, unless the user changes it.
- Changing the policy in an existing conversation applies to future operations only. It must not retroactively approve an operation already waiting for approval.
- If the runtime cannot safely change policy during an active operation, disable the selector or explain that the change applies to the next task.
- The UI must not silently fall back from Ask before risky commands to Run without approval prompts.

## 24.4 Runtime enforcement and safety boundary

The selector is a user-facing policy choice, not a substitute for actual runtime enforcement.

- Pass the selected policy into the agent/runtime session configuration using the existing supported permission mechanism where available.
- Inspect the Pi-derived runtime's real approval and tool permission APIs before implementing the mapping.
- Do not implement permission enforcement only in Compose UI.
- Do not claim that Run without restrictions bypasses Android sandboxing, filesystem access controls, provider restrictions, network permissions, or other operating-system/runtime boundaries.
- If a tool is unavailable or blocked by a hard system boundary, show the actual restriction and do not present it as an approval prompt that can be bypassed.
- Record which policy was active when an operation was initiated, where the runtime supports audit metadata.

## 24.5 Accessibility and clarity

- Give the selector an accessible name that includes the selected policy.
- Do not rely on icon colour alone to communicate the mode.
- Use a warning/help description for Run without restrictions, since it removes confirmation pauses.
- Keep the selected option visibly checked in the menu.
- Avoid ambiguous labels such as just **Safe** or **Auto**.

## 24.6 Acceptance criteria

- [ ] Permission selector appears immediately left of Send in the composer action row.
- [ ] It offers exactly two choices: Run without restrictions and Ask before risky commands.
- [ ] The active choice is visible before sending.
- [ ] Ask before risky commands is the default for first-time users.
- [ ] The chosen policy is attached to the new task/session.
- [ ] The selected policy persists as the next-task preference.
- [ ] Risky operations pause for explicit approval in the ask-first mode.
- [ ] Run without restrictions removes approval prompts but does not claim to bypass hard OS/runtime/provider boundaries.
- [ ] The permission decision is enforced by the runtime, not merely represented in the UI.
- [ ] Changing policy never silently approves an already pending request.

## 24.7 Related decisions now locked

The following decisions are confirmed for this specification:

- Conversation title: generate from the initial prompt using the selected model, with a safe local fallback.
- Live activity: open a bottom sheet from the current status; allow expansion to a full-screen history when needed.
- Model usage: display all usage and capability information actually available from the provider/runtime; label unavailable metrics rather than inventing estimates.
- Actions attachment: provide agent customization/task actions such as skills, goals and plans, with further supported actions discovered from the actual runtime and product capabilities.
- Delete conversation: delete conversation history only; preserve project files.
- No-project tasks: support a dedicated temporary workspace, with a later path to save or convert it into a project.
- Permissions: provide the two composer policies defined in this section.

## 25. Editable Plan Mode and execution tracking

Plan Mode is a first-class task workflow. It separates deciding what to do from changing project files, so the user can review and shape the work before implementation begins.

### 25.1 Entry points and presentation

- Expose **Create a plan** from the Agent Workspace Actions menu.
- The agent analyses the request and produces an ordered, structured plan before implementation.
- Present the plan in the Agent Workspace as a dedicated plan view or panel alongside the conversation. It must remain easy to return to while execution is underway.
- Keep runtime activity and event history available from the existing activity bottom sheet, which can expand to a full-screen history.
- Do not create a separate orchestration engine for Plan Mode. Reuse the existing Pi-derived agent/runtime capabilities and add only the product-level plan state and UI required.

### 25.2 Plan creation and editing

- A plan consists of ordered, individually addressable steps.
- Each step should have a concise title and, when useful, a short description or completion condition.
- Before execution, the user can add, remove, reorder, and rewrite individual steps.
- The user must be able to review the complete plan before starting implementation.
- The agent may explain or propose changes to the plan, but must not silently rewrite the approved scope.
- Preserve the latest user-edited plan as the source of truth for the execution request.

### 25.3 Explicit execution approval

- Provide a clear **Start implementation** action after the plan is ready.
- Project-file modifications and implementation work must not begin before the user explicitly selects **Start implementation**.
- Creating, discussing, or editing a plan must remain a planning-only phase.
- If the user asks to change the plan before execution, update the plan and keep the task in planning state.
- Apply the selected composer permission policy when implementation starts; Plan Mode approval is separate from risky-command approval.

### 25.4 Live execution progress

- Show per-step execution states: **Pending**, **In progress**, **Completed**, and **Blocked**.
- Update step states as execution proceeds, using actual runtime events and results rather than fabricated progress.
- Make the current step clear and preserve completed steps as visible history.
- For blocked steps, show the reason and the relevant next action or approval requirement when known.
- Keep the plan accessible during execution so the user can inspect overall progress without losing the conversation.

### 25.5 Scope changes during execution

- If the agent discovers additional work or a material change in scope, it must surface the proposed plan change to the user.
- Do not silently add, remove, or materially rewrite approved steps.
- Clearly distinguish the original approved plan from proposed changes.
- Continue with already approved work only where it remains safe and coherent; pause work that depends on the unapproved scope change.
- Record accepted plan changes in the plan and activity history.

### 25.6 State and lifecycle

- Keep planning state distinct from execution state.
- Persist the plan and its step states with the task so they can be restored when the conversation is reopened.
- A plan may be revised before execution. Once execution starts, preserve the approved version and record subsequent accepted changes rather than overwriting history.
- Plan Mode must work for both project-backed tasks and project-independent tasks in the dedicated temporary workspace.

### 25.7 Acceptance criteria

- [ ] **Create a plan** is available from the Agent Workspace Actions menu.
- [ ] The agent produces an ordered plan before implementation begins.
- [ ] Users can add, remove, reorder, and rewrite plan steps.
- [ ] The full plan is reviewable before execution.
- [ ] No project files are modified before explicit **Start implementation** approval.
- [ ] Starting implementation executes the user-approved plan and applies the selected composer permission policy.
- [ ] Each step visibly updates through Pending, In progress, Completed, or Blocked based on real execution state.
- [ ] Blocked steps show a useful reason when available.
- [ ] Material scope changes are proposed for user approval and are not silently added.
- [ ] Plans and progress survive conversation reopening.
- [ ] Plan Mode works with both project-backed and temporary-workspace tasks.

### 25.8 Locked product decisions

- Plan Mode is editable, not a read-only generated checklist.
- Users can add, remove, reorder, and rewrite individual steps.
- **Start implementation** is the explicit boundary between planning and implementation.
- No project-file changes before that approval.
- Execution progress is visible per step with Pending, In progress, Completed, and Blocked states.
- Newly discovered scope changes must be shown for approval rather than silently added.
- Entry point: Agent Workspace Actions menu.
- Presentation: accessible from the Agent Workspace during execution; activity history remains in the activity sheet.


------------------------------------------------------------------------

## 26. App Home — conversation dashboard

### 26.1 Purpose and screen identity

The app Home screen is the first screen shown when Air Code opens, after any required first-run onboarding or authentication gate. It is the user's conversation dashboard, not Agent Entry and not Agent Workspace.

Its primary job is to help users return to existing coding conversations, understand which project those conversations belong to, and start a new conversation quickly.

Keep the interface focused on conversations. Do not turn Home into a generic analytics dashboard or fill it with unrelated project-statistic cards.

### 26.2 Top app bar

The top app bar contains:

1. **Air Code logo and workspace selector** on the left.
2. **Conversation sorting/search** control.
3. **Profile** icon.

The workspace selector displays the current scope. The default selection is **All workspaces**. The sorting/search control opens the combined sorting and title-search bottom sheet; do not add a separate search icon or a separate search bar to the app bar.

The app bar must remain compact and consistent in both light and dark themes.

### 26.3 Workspace and project selector

Tapping the workspace selector opens a bottom sheet containing the available workspace scopes and project actions.

The selector supports:

- **All workspaces** — the default scope. Shows conversations across all projects and project-independent conversations.
- **Individual projects** — selecting a project filters the Home conversation list to conversations associated with that project only.
- **Add project** — offers both creating a new empty project and importing an existing folder from device storage.
- **Clone from GitHub** — starts a repository clone flow. Support public repositories and private repositories; private repository access requires GitHub authentication.

Use the term **project** consistently in the UI unless the underlying product model explicitly introduces a separate workspace concept. In this specification, “All workspaces” is the user's global conversation scope, while individual selectable entries are projects. Do not introduce a confusing second hierarchy of workspace containers without a product requirement.

The bottom sheet should:

- Clearly identify the current selection.
- Show All workspaces at the top.
- List available projects with readable names and optional repository/branch metadata where useful.
- Provide clearly separated Add project and Clone from GitHub actions.
- Make the two Add project paths explicit: create an empty project or import an existing folder.
- Support long project lists with scrolling and a clear selected state.
- Close after a scope is selected, returning to the filtered Home list.
- Preserve the current selection while navigating into a conversation and back.

The GitHub clone flow should allow a repository URL or equivalent repository selection, support public cloning without requiring authentication, and request GitHub authentication when private repository access is needed. Do not imply that private repositories can be cloned without authorization.

### 26.4 Conversation list

The main content area displays conversations as one vertically scrolling, flat list. Do not group conversations under project headings.

When **All workspaces** is selected:

- Show conversations from every project.
- Also include project-independent conversations that use the temporary/no-project workspace.
- Each conversation item should identify its title and provide concise secondary context, such as project name and last-activity time.

When an individual project is selected:

- Show only conversations associated with that project.
- Do not show conversations from other projects or project-independent tasks.
- Keep the selected project visible in the app bar so the current scope is always clear.

The default ordering is chronological by most recent activity, with the newest activity first, except that pinned conversations are displayed above unpinned conversations.

Conversation rows should have a clear title, concise project context when needed, and a human-readable last-activity timestamp. The entire row should be a comfortable touch target and open the existing conversation in Agent Workspace.

Each conversation row has a three-dot overflow button. It opens a conversation-level menu with:

- **Rename** — rename the conversation.
- **Pin / Unpin** — pin or unpin the conversation.
- **Archive** — remove the conversation from the active Home list without deleting it.
- **Delete** — delete the conversation/history according to the existing delete policy.

Pinned conversations appear at the top of the normal conversation list, above unpinned conversations. Within the pinned and unpinned groups, apply the currently selected sort order. Do not create a separate Pinned section or duplicate pinned conversations in the list.

Archiving must not delete conversation history or project files. Archived conversations are excluded from the normal Home list and are accessible through the Profile entry point. The archive view must provide a way to restore/unarchive a conversation back into the active list. Deleting a conversation is distinct from archiving it.

### 26.5 Empty states

**All workspaces empty state**

When the user has no active conversations anywhere, show a calm, useful empty state explaining that conversations will appear here after they start working with Air Code. Include a primary action to start a conversation, which opens Agent Entry with **No project** selected.

If the user has archived conversations but no active conversations, the empty state may also point them to Archived conversations through Profile. Do not treat archived conversations as active list items.

**Individual project empty state**

When the selected project has no related active conversations, show:

- A project-aware empty-state title, for example: **No conversations in this project yet**.
- A short supporting line explaining that conversations created for this project will appear here.
- A clear primary button: **Create a conversation**.

Tapping **Create a conversation** opens Agent Entry with the selected project already active. Do not make the user select the same project again.

The empty state must not imply that the project has no files or no code. It only means that no active conversations are associated with that project.

### 26.6 Conversation sorting and title search

Tapping the sorting/search control opens one compact bottom sheet. The search field is placed at the top of this sheet, above the sorting options. Search and sorting belong in this same sheet; do not add a separate search control elsewhere on Home.

The search field filters conversation titles only. It does not search message contents, project names, or file names. Results update as the user types and respect the currently selected project scope and pinned/archived rules. Archived conversations are not included in Home search; they are searched within the Archived conversations view if search is supported there.

Supported sort options:

- **Name** — alphabetical by conversation title (A–Z).
- **Newest first** — most recently created conversations first.
- **Oldest first** — earliest-created conversations first.
- **Recently updated** — most recently active conversations first.
- **Least recently updated** — least recently active conversations first.

Clearly distinguish creation date from last-activity date. Do not label both simply as “date”.

The selected sort option should be visibly indicated and persist when the user changes project scope or leaves and returns to Home. Sorting must not change the underlying conversation data. Search text should be cleared when the user leaves the Home search interaction unless a later product decision specifies otherwise.

Pinned conversations remain above unpinned conversations for every sort option; the selected sort applies within each group.

### 26.7 Profile entry point and archived conversations

Tapping the profile icon opens the Profile entry point. The profile area must include an **Archived conversations** destination.

Archived conversations are not displayed in the active Home list. The Archived conversations destination lists archived conversations and provides an **Unarchive** action to return a conversation to the active Home list. Unarchiving must preserve the conversation and its project association.

The Profile screen's broader contents are intentionally outside the scope of this Home specification and will be planned separately. Do not invent profile fields, account settings, billing screens, or authentication flows here. The Archived conversations entry and its restore behaviour are the only profile-related requirements locked in this section.

### 26.8 Persistent new-conversation composer

A compact prompt composer is anchored near the bottom of Home, above the system navigation/gesture area and respecting keyboard insets.

It should use the same visual language and core composer treatment as the Agent Workspace composer, but its purpose on Home is to start a **new** conversation. It is not the existing-conversation reply composer.

The composer should look like an inviting, lightweight prompt field rather than a large dashboard card. Keep the conversation list scrollable behind/above it, with enough bottom content padding that the last conversation row is never obscured.

When the user taps the prompt field or begins entering text:

1. Open Agent Entry as a new conversation.
2. Carry the currently selected project scope into Agent Entry.
3. If **All workspaces** is selected, open Agent Entry with **No project** selected. Do not guess a project from the most recent conversation.
4. If an individual project is selected, open Agent Entry with that project preselected.
5. Preserve any text the user entered in the Home composer and transfer it into the Agent Entry composer.
6. Load the user's previously saved configuration and preferences, including the configured model, rather than asking them to configure these again for every conversation.

Model configuration is a prerequisite for prompting. If the user has not configured any usable model, Agent Entry must show a clear model-configuration-required state and prevent prompt submission until a model is configured. Do not silently select an unavailable or unconfigured model.

The onboarding flow that establishes initial user configuration is intentionally deferred to a separate design discussion. This section must not define or prematurely invent the onboarding screens or steps.

Tapping the Home composer must not create a conversation or start the agent by itself. The user still reviews the Agent Entry context and explicitly sends the task.

### 26.9 Navigation and back behaviour

- Home is the primary landing destination after app launch, subject to any required first-run onboarding or authentication gate defined elsewhere.
- The app does not use a traditional bottom navigation bar. Do not add bottom navigation destinations for Home, Projects, Agents, or Settings.
- The Profile entry point is opened from the Home app bar.
- Focused workflows such as Agent Entry, Agent Workspace, Files, Editor, Terminal, and Review Changes use their own focused layouts without a bottom navigation bar.
- Opening a conversation from Home enters Agent Workspace for that conversation.
- Back from a conversation returns to Home with the previous project scope and sort selection preserved.
- Back from Agent Entry returns to the originating screen without losing the selected project scope.

### 26.10 State, filtering and data rules

- The selected project scope and sort preference should survive normal navigation and process recreation.
- All-workspaces results include project-linked and project-independent conversations.
- Project-specific results must be filtered by the selected project ID, not by matching project names.
- A conversation belongs to at most one project unless the data model explicitly supports multi-project conversations in a future product decision.
- Pinned state is persisted per conversation. Pinning changes list priority but does not change creation or activity timestamps.
- Archived state is persisted per conversation. Archived conversations are excluded from the active Home query and are available from the Archived conversations destination.
- Renaming changes the conversation title without changing its creation or last-activity timestamps solely because of the rename.
- Deleting a conversation removes its conversation/history data according to the existing delete policy; it must not delete project files.
- Empty states must be based on the actual filtered active-conversation query, not a stale cached count.
- Loading, refresh, and error states must be designed without flashing an incorrect empty state while data is still loading.
- Search matches conversation titles only and must respect the selected project scope.
- Model configuration state must be checked before prompt submission; the UI's disabled state must be backed by the actual configuration requirement.

### 26.11 Visual and interaction guidance

- Maintain the established Antigravity-inspired direction, with light and dark themes.
- Use a compact app bar, clear project scope label, readable conversation rows, and a restrained persistent composer.
- Do not reuse the Agent Entry hero, centered logo greeting, or large task-launch layout on the app Home screen.
- Do not add redundant project selector pills above the Home composer; project scope is controlled by the app-bar selector.
- Use bottom sheets for the workspace/project selector and the combined sorting/search control, as requested.
- Keep icon-only controls accessible with content descriptions and touch targets of at least 48 dp.
- Use clear selected, pressed, loading, empty, and error states. Avoid excessive chips, pills, nested cards, and decorative gradients.
- Keep each conversation's three-dot action button visually secondary to the conversation title and tap target.

### 26.12 Acceptance criteria

- [ ] App launch opens the conversation dashboard Home screen after any separately defined first-run gate.
- [ ] The app bar shows the Air Code logo/workspace selector, combined sorting/search control, and profile control.
- [ ] All workspaces is the default scope.
- [ ] The selector bottom sheet lists All workspaces and available projects.
- [ ] Add project offers both creating an empty project and importing an existing device folder.
- [ ] Clone from GitHub supports public repositories and private repositories through GitHub authentication.
- [ ] All workspaces shows conversations from all projects plus project-independent conversations.
- [ ] Conversations appear in one flat chronological list, not grouped under project headings.
- [ ] Selecting a project shows only conversations associated with that project.
- [ ] Pinned conversations appear at the top of the normal list, with the selected sort applied within pinned and unpinned groups.
- [ ] Each conversation row has a three-dot menu with Rename, Pin/Unpin, Archive, and Delete.
- [ ] Archived conversations are removed from the active Home list without deleting history or project files.
- [ ] Archived conversations are accessible through Profile and can be unarchived.
- [ ] A project with no active conversations shows a project-specific empty state and a Create a conversation button.
- [ ] Create a conversation opens Agent Entry with that project selected.
- [ ] The sorting/search bottom sheet places title search above the sorting options.
- [ ] Search matches conversation titles only.
- [ ] Sorting supports Name, Newest first, Oldest first, Recently updated, and Least recently updated.
- [ ] The profile icon opens the Profile entry point, which includes Archived conversations.
- [ ] The bottom Home composer opens Agent Entry as a new conversation.
- [ ] Agent Entry loads previously saved configuration and preferences, including the configured model.
- [ ] If no usable model is configured, prompt submission is blocked and a clear model-configuration-required state is shown.
- [ ] Onboarding remains a separate, deferred design discussion.
- [ ] From All workspaces, the new conversation starts with No project selected.
- [ ] From a selected project, the new conversation starts with that project selected.
- [ ] Text entered into the Home composer is carried into Agent Entry.
- [ ] Opening and returning from conversations preserves the selected scope and sort preference.
- [ ] Home and focused workflows use contextual navigation without a persistent bottom navigation bar or navigation rail.

### 26.13 Locked Home decisions

- Home is the app-opening conversation dashboard, not Agent Entry.
- The top app bar contains the Air Code logo/workspace selector, combined sorting/search control, and profile icon.
- All workspaces is the default scope.
- The workspace selector opens a bottom sheet with All workspaces, projects, Add project, and Clone from GitHub.
- Add project supports creating an empty project or importing an existing folder.
- Clone from GitHub supports public and private repositories; private access requires GitHub authentication.
- The conversation list is one flat chronological list, not grouped by project.
- All workspaces includes all project conversations and project-independent conversations.
- A selected project shows only its own conversations.
- A project with no active conversations shows a project-specific empty state and a Create a conversation action.
- Each conversation row has a three-dot menu for Rename, Pin/Unpin, Archive, and Delete.
- Pinned conversations appear at the top of the normal list, not in a separate section.
- Archived conversations are accessed through Profile and can be unarchived.
- The sorting/search control opens one bottom sheet with title search at the top and sorting options below.
- Search is limited to conversation titles.
- Sorting options are Name, Newest first, Oldest first, Recently updated, and Least recently updated.
- The bottom prompt composer starts a new conversation through Agent Entry and inherits the selected project scope; All workspaces maps to No project.
- Agent Entry loads previously saved configuration and preferences. A usable configured model is required before prompt submission.
- Onboarding is deferred to a separate design discussion.
- The Profile screen will be specified separately except for its Archived conversations entry and restore behaviour.


---

## 27. Unified Files Workspace: Project Explorer and Code Editor

**Status:** Initial architecture approved; detailed interaction decisions in this section are recorded as confirmed or explicitly unresolved. Do not treat unresolved questions as implementation requirements.

### 27.1 Product decision and purpose

Air Code uses one unified **Files workspace** for browsing project files and editing source files. Project Explorer and Code Editor are not separate top-level destinations or separate activities. They are two views inside the same Files workspace:

- **Explorer view:** browse the project or task workspace, navigate folders, inspect file metadata, and perform file-management actions.
- **Editor view:** open and edit a selected text/source file.
- Both views share the same workspace identity, file-system access, navigation stack, and session state.
- The user enters Files from an existing conversation. Files must not create a new conversation, restart an agent, or discard the current conversation state.
- The experience is mobile-first. Do not force a desktop IDE layout onto a phone.

The purpose is to let a user move naturally from an AI conversation to the project's files, inspect or edit code, and return to the same conversation without losing context.

### 27.2 Entry points

#### App Home conversation-row overflow menu

Add a **Files** action to the existing three-dot menu on each conversation row. Do not add a new global Files button to the Home app bar.

When selected:

1. Resolve the workspace associated with that conversation.
2. Open the unified Files workspace in Explorer view.
3. Preserve the Home list state, selected workspace/project scope, search/sort state where applicable, and scroll position.
4. Back returns to the same Home list state.

The Home row action is conversation-scoped, not a general project browser.

#### Agent Workspace overflow menu

The Agent Workspace three-dot menu already includes **Files**. Keep this entry; do not add a duplicate Files button elsewhere in the conversation header.

When selected:

1. Open the same unified Files workspace in Explorer view.
2. Resolve the current task's project workspace or temporary task workspace.
3. Preserve the conversation's execution state, scroll position, pending approval state, and composer contents.
4. Opening Files must not pause, cancel, restart, or otherwise alter agent execution.
5. Back returns to the same Agent Workspace state.

Both entry points must lead to the same Files workspace implementation. They differ only in how the originating workspace context is resolved.

### 27.3 Workspace resolution and scope

- For a project-linked conversation, Files opens the root of that exact project, identified by stable project ID rather than project name.
- For a project-independent task with a dedicated temporary workspace, Files should be capable of opening that task workspace if it exists and is accessible. The exact Home-row availability rule for this case remains unresolved in §27.14.
- Never silently substitute another project, the most recently used project, or an unrelated workspace.
- Display the current project/workspace name in the Files header so the user can identify the scope.
- If the workspace cannot be resolved, show a specific error state with a safe return action. Do not show an empty file tree that could be mistaken for an empty project.
- If permission to access a workspace has expired or been revoked, explain the access problem and provide the supported re-authorisation path. Do not silently switch to a different directory.
- The Files workspace must respect Android storage sandboxing and granted Storage Access Framework (SAF) permissions. It must not imply unrestricted access to arbitrary device paths.

### 27.4 Files workspace shell

The Files workspace is a focused full-screen experience. It replaces the visible conversation surface while retaining the originating conversation underneath in the navigation stack.

The shell contains:

1. **Back control:** returns to the exact originating screen and state.
2. **Workspace identity:** project/workspace name and, when available, relevant repository/branch context. Do not invent a branch name when Git metadata is unavailable.
3. **View content:** Explorer or Editor, depending on the current selection.
4. **Contextual actions:** controls appropriate to the active view. Avoid showing editor-only actions in Explorer or file-tree actions in the editor header.
5. **No permanent bottom navigation:** do not add a bottom navigation bar to Files. Preserve available vertical space for file content and code.

Do not add a second project selector inside Files for the initial version. The originating conversation determines the workspace. Any future workspace switching inside Files requires a separate decision.

### 27.5 Explorer view: default state and layout

Opening Files from either entry point opens **Explorer view by default**.

On a phone, use a single-column file-browser layout:

- Header with Back, Files/workspace identity, and a compact overflow action.
- A compact project-root/context row or breadcrumb.
- A file/folder list representing the actual directory hierarchy.
- Folder rows with expand/collapse affordances.
- File rows with file-type-appropriate icons and readable names.
- Contextual file/folder actions through a row overflow menu or long-press. Do not rely on long-press as the only way to discover important actions.
- A clear loading state while the directory is being read.
- A clear empty state only after a successful read confirms that the directory is empty.

The Explorer must not render the entire repository as a flat list. Preserve hierarchy and parent-child relationships.

#### Explorer actions

The following actions are expected capabilities, subject to actual filesystem permissions and implementation support:

- Expand and collapse folders.
- Open a file in the integrated Editor.
- Create a file.
- Create a folder.
- Rename a file or folder.
- Move a file or folder.
- Delete a file or folder, with confirmation for destructive operations.
- Search project files.
- Refresh/reload the visible file tree.
- Open a contextual menu for a file or folder.

Do not display an action as available if the current workspace provider or permission state cannot perform it. Explain disabled or unavailable actions rather than allowing a silent failure.

#### File-tree state

Preserve, when returning from Editor or the originating conversation:

- Expanded/collapsed folder state.
- Current directory/breadcrumb.
- Scroll position.
- Active search query while remaining in the same Files session, if search is implemented as an in-session state.
- Selected file/folder where relevant.

Refreshing the tree must not unexpectedly reset the user to the project root.

### 27.6 Search and file discovery

Explorer needs a file-search interaction, separate from Home's conversation-title search.

Search should:
- Search file and folder names within the currently opened workspace.
- Clearly identify whether results are workspace-wide or limited to the currently browsed directory. The search scope is unresolved in §27.14.
- Show enough path context to distinguish duplicate filenames.
- Support clearing the query and returning to the prior tree state.
- Show loading, no-results, and search-error states distinctly.
- Never imply that file contents are searched unless content search is implemented and explicitly labelled.

### 27.7 Editor view: opening and returning

Tapping a supported text/source file in Explorer opens Editor view inside the same Files workspace.

- On phones, Editor occupies the available content area. Explorer is replaced, not squeezed into a permanently visible narrow sidebar.
- The Editor has a clear Back-to-Explorer control.
- Returning to Explorer restores its prior directory, expanded folders, scroll position, and search state.
- Opening another file must not silently discard unsaved changes in the currently open file.
- If a file cannot be previewed or edited, show a clear unsupported/binary/too-large/permission-denied state as applicable. Do not display binary data as garbled text.
- Opening a file must not launch an unrelated external app unless the user explicitly chooses an external-open action.

### 27.8 Editor layout and core controls

The Editor should prioritise readable code and usable editing space on a phone.

Expected editor elements:

- Back-to-Explorer navigation.
- Current filename.
- Unsaved-change indicator when the buffer differs from the saved file.
- Syntax-aware code rendering for supported languages.
- Line numbers where practical.
- Horizontal scrolling or another deliberate strategy for long lines; do not silently wrap code in a way that changes indentation comprehension.
- Cursor and selection handling.
- Find within the current file.
- Save action and clear save state.
- Undo and redo where supported.
- A contextual editor menu for additional actions.
- A keyboard-aware layout that keeps the active line and essential controls visible.

Do not hard-code a language list or claim support for every programming language. Language detection and syntax support must reflect the actual editor engine and available grammars.

#### File previews and supported formats

The initial in-app preview scope is images, PDF documents, Markdown, JSON, logs, HTML, and plain-text files. The implementation must expose only formats and size limits supported by its actual preview engines. Markdown and JSON should offer readable preview modes while preserving source editing where supported. HTML preview must be sandboxed/restricted and must not grant untrusted project content unrestricted access to app privileges or local resources. Handle malformed, unsupported, oversized, or unsafe files with explicit states. Do not display binary data as garbled text. Video preview is outside the currently approved scope.

#### File operation confirmation and undo policy

- Create, rename, and move execute immediately after the user explicitly confirms the action through its normal UI control; do not add a redundant confirmation dialog for routine operations.
- Offer Undo for create, rename, and move wherever the underlying filesystem/provider can reliably reverse the operation. Do not show an Undo action when reversal is not supported or cannot be guaranteed.
- Delete always requires confirmation. The confirmation must identify the exact file or folder being deleted and make clear when deleting a folder will affect its contents.
- Replacing or overwriting an existing file always requires explicit confirmation and must identify the destination being replaced.
- Report success only after the filesystem/provider confirms the operation. On failure, preserve the prior state where possible, explain the failure, and refresh affected Explorer/editor state without silently losing user data.

#### External file-change conflict resolution

If the file on disk changes while its editor buffer contains unsaved local edits, detect the divergence where technically possible and present a conflict state with these actions:

- **Reload:** replace the local buffer with the latest disk version only after the user explicitly chooses Reload. Warn that this discards the local unsaved buffer.
- **Keep mine:** retain the local unsaved buffer without automatically writing it over the newer disk version.
- **Compare:** let the user inspect the local buffer against the latest disk version in a readable side-by-side or diff presentation.

Never silently overwrite either version. Preserve both versions until the user makes an explicit decision. If the user chooses to apply/save local changes, perform a deliberate write with conflict checking and report success only after the write succeeds. If reliable conflict detection is unavailable, disclose that limitation and do not claim that conflicts are safely detected.

#### Save and unsaved changes

- Track dirty/unsaved state per open editor buffer.
- Saving writes to the exact file in the active workspace.
- Show saving, saved, and save-failed states based on real filesystem results.
- If the user navigates away with unsaved edits, ask whether to save, discard, or cancel navigation. Do not silently discard edits.
- If an external agent or process changes the same file while it is open, detect the conflict where technically possible and avoid silently overwriting either version. The conflict-resolution UX requires further design.
- Do not report a successful save before the underlying write operation succeeds.

### 27.9 Responsive behaviour

#### Phone

- Explorer and Editor are mutually exclusive full-screen views within Files.
- Explorer opens first.
- Tapping a file transitions to Editor.
- Back from Editor returns to Explorer, not directly to the conversation.
- Back from Explorer returns to the originating conversation/Home screen.
- Keep touch targets practical and avoid dense desktop-only toolbars.
- The keyboard must not cover the active line, save controls, or essential editor actions.
- Do not use a permanent split-pane layout on narrow screens.

#### Tablet and larger screens

- The architecture may support a split layout with Explorer on the left and Editor on the right.
- Explorer should be collapsible/resizable only where the device size and implementation make that practical.
- Selecting a file updates the editor pane without navigating away from the Files workspace.
- The exact breakpoint, pane width, resizing gesture, and orientation behaviour remain unresolved in §27.14.
- Do not assume that all Android devices reporting a large screen have a desktop pointer or keyboard.

### 27.10 Connection to the AI agent

The Editor should provide a contextual route back to the current agent conversation. The user must not have to copy and paste source code manually just to ask the agent about the open file.

Proposed action: **Ask Agent**.

When invoked:
- Return to or reveal the originating Agent Workspace.
- Preserve the current conversation rather than starting a new one.
- Provide the selected file identity as context.
- Where supported and appropriate, include the current editor buffer content, not only the last saved disk version.
- If the user has selected text, include the selection and its file/line context.
- Clearly distinguish unsaved editor content from saved project content.
- Do not silently save edits as a side effect of asking the agent.
- Do not silently send a prompt or execute an agent action. The user must review and explicitly submit the request.
- The agent must not be told that unsaved content is saved on disk.

The exact UI presentation of Ask Agent (inline composer, action button, or return-to-chat composer with an attached file context) remains unresolved in §27.14.

### 27.11 File provenance and conversation outputs

Preserve the existing Agent Workspace Files requirement: distinguish, where runtime data supports it:

- Files created by the agent.
- Files modified by the agent.
- Files attached by the user.
- Other referenced project files.

Do not label every file in the repository as an output of the current conversation.

The unified Explorer is the canonical project file browser. Conversation-specific provenance should be represented as metadata, badges, filters, or a dedicated section only if that information is reliably available. Do not duplicate the entire project tree into separate competing file browsers.

### 27.12 State, lifecycle, and failure handling

- Opening Files must not change agent execution state.
- Returning from Files must restore the originating conversation and its state.
- Preserve editor buffers and navigation state for the lifetime of the Files session and across ordinary configuration changes where practical.
- Handle directory read failures, missing files, revoked permissions, write failures, rename/move/delete failures, unsupported file types, and external file modifications explicitly.
- A deleted or moved file that is currently open must produce a clear editor state; do not leave a stale buffer looking like the live file.
- If the workspace root becomes unavailable, explain why and provide a safe route back.
- Do not show an empty project state while a directory read is still in progress or has failed.
- Destructive file operations require confirmation and must be scoped to the exact target path.
- Project files must remain independent of conversation deletion. Deleting a conversation must not delete the project or its files, consistent with the existing conversation deletion rule.

### 27.13 Accessibility and performance

- All icon-only controls need meaningful accessibility labels/content descriptions.
- Interactive touch targets should be at least 48 dp where practical.
- Support system font scaling without clipping essential controls.
- Provide visible focus states for keyboard and accessibility navigation.
- Respect reduced-motion preferences. Avoid requiring continuous heavy animation for file navigation or editor status.
- Use lazy rendering/virtualisation for large file trees and large files.
- Avoid loading every file's contents merely to render the Explorer.
- Avoid expensive full-tree recomposition when one folder expands or one file changes.
- Keep syntax highlighting and editor rendering compatible with the supported Android device range, including older 32-bit ARMv7 devices. Do not assume a 64-bit-only native library.
- Gracefully degrade expensive visual effects and editor features on lower-memory devices.

### 27.14 Open questions requiring explicit product decisions

These are not settled by the architecture above. Resolve them one at a time before treating the Files UX as implementation-final.

1. **Files from Home for project-independent conversations — DECIDED: A.** Show the Files action whenever the conversation has an existing, persisted, accessible workspace, including a project-independent temporary task workspace. Never show it as usable when the workspace no longer exists or cannot be accessed; show an appropriate unavailable/error state if the action was already invoked.
2. **File search scope — DECIDED: C.** Search the entire workspace by default, with an explicit option to restrict the search to the currently browsed folder. Results must show enough relative-path context to distinguish duplicate filenames. Search remains filename/folder-name search unless file-content search is separately implemented and labelled.
3. **Open-file model — DECIDED: B.** The Editor supports multiple open files using tabs, including on phones. Users can switch between open files without reopening them. Tabs must remain usable on narrow screens through compact sizing, horizontal scrolling, or another clearly discoverable overflow treatment. Each tab must preserve its editor state and dirty indicator. Closing a tab with unsaved changes requires an explicit save/discard/cancel decision; switching tabs must never discard changes. Responsive layout may adapt tab presentation, but must not remove multi-file tab functionality on phones.
4. **Ask Agent presentation — DECIDED: C.** Ask Agent opens the originating conversation in the existing Agent Workspace with the relevant file context attached. It does not prefill or submit a prompt. The user remains in control of what to ask. Preserve the originating conversation and its state; do not create a new conversation or a separate agent-panel interface.
5. **Unsaved editor changes when asking the agent — DECIDED: B.** Provide the current editor buffer to the originating agent conversation as clearly labelled ephemeral/unsaved context. Do not write it to disk, silently save it, or imply that it is the saved project version. The saved disk version and unsaved buffer must remain distinguishable. Asking the agent must not discard or alter the editor buffer.
6. **Tablet split-view threshold and behaviour — DECIDED: B.** Use the actual available window width, not device category alone, to determine when Explorer and Editor can appear side by side. Establish the minimum usable width and pane constraints during responsive prototype testing. The Explorer pane must remain collapsible where practical. In narrow windows, use the single-view navigation model.
7. **Editor tabs on larger screens — RESOLVED BY DECISION 3.** Multiple open-file tabs are supported on phones and larger screens. Responsive layouts may change tab presentation, but not remove multi-file tab functionality.
8. **Git status in Explorer — DECIDED: A.** Show subtle modified, added, deleted, and untracked indicators beside file rows, plus current branch/status information where useful. Display only status returned by reliable Git metadata; never infer Git state from timestamps or visual file changes. Handle unavailable, stale, or failed Git status explicitly and do not present unknown state as clean.
9. **File preview and binary handling — DECIDED.** The initial in-app preview scope includes images, PDF documents, Markdown, JSON, logs, HTML, and plain-text files. Markdown and JSON must support a readable preview while retaining source editing where supported. HTML preview must use a restricted/sandboxed rendering approach and must not execute untrusted project content with unrestricted app privileges. Image formats and size limits must reflect actual decoder support. Unsupported, malformed, oversized, or unsafe files must receive a clear explanatory state; never render binary data as garbled text. Video preview is not included in this decision.
10. **File operation policy — DECIDED: A.** Create, rename, and move operations execute immediately after the user explicitly invokes the action, with Undo offered wherever technically reliable. Delete requires a confirmation that identifies the exact target. Overwriting an existing file requires explicit confirmation. Do not claim an operation succeeded until the filesystem confirms it; show clear failure states and preserve recoverable data where possible.
11. **External file-change conflicts — DECIDED: B.** When the underlying file changes while the editor has unsaved local changes, show a clear conflict state with three actions: **Reload** (discard the local unsaved buffer and load the latest disk version, only after an explicit user choice), **Keep mine** (retain the current local buffer without silently writing it over the disk version), and **Compare** (show the local buffer and latest disk version side by side or in a clear diff view). Never silently overwrite either version. Preserve both versions until the user makes an explicit choice; if the user chooses to apply local changes, perform a deliberate save with conflict checking and report success only after the write succeeds. If reliable conflict detection is unavailable, communicate that limitation and avoid claiming conflict safety.
12. **Explorer header actions — DECIDED: A.** Use a minimal, action-focused header. Keep Back, workspace name, Search, and Create (+) immediately visible. Put Refresh, Git information, workspace details, and other less-frequently used actions in the overflow menu. Preserve usable spacing and touch targets on narrow phone screens.

### 27.15 Acceptance criteria

- [ ] App Home conversation-row overflow menu includes Files without adding a global Files app-bar button.
- [ ] Agent Workspace overflow menu retains its existing Files action without adding a duplicate header action.
- [ ] Both entry points open the same unified Files workspace implementation.
- [ ] Files opens in Explorer view by default.
- [ ] Project-linked conversations resolve the correct project by stable project ID.
- [ ] Project-independent tasks never silently open an unrelated project.
- [ ] Opening Files preserves the originating conversation, execution state, scroll position, and composer contents.
- [ ] Phone layout displays Explorer and Editor as separate full-screen views within one Files workspace.
- [ ] Tapping a supported source file opens the integrated Editor.
- [ ] Back from Editor restores the previous Explorer state.
- [ ] Back from Explorer returns to the exact originating screen and state.
- [ ] Explorer preserves folder hierarchy and supports loading, empty, error, and permission-denied states.
- [ ] File operations are constrained by actual workspace permissions and provide accurate success/failure feedback.
- [ ] Unsaved editor changes are tracked and never silently discarded.
- [ ] Save success is shown only after the write succeeds.
- [ ] Unsupported/binary files are handled explicitly rather than rendered as garbled text.
- [ ] Ask Agent can pass selected file context without silently sending a prompt or saving edits.
- [ ] Ask Agent receives the current unsaved editor buffer as explicitly labelled ephemeral context, without writing it to disk or confusing it with saved file content.
- [ ] File provenance is shown only when supported by reliable runtime data.
- [ ] Files has no permanent bottom navigation bar.
- [ ] The layout adapts to available width rather than assuming all Android devices are phones or desktops.
- [ ] Performance and compatibility are considered for older 32-bit ARMv7 Android devices.
- [ ] All unresolved questions in §27.14 are decided before the Files experience is declared final.

### 27.16 Locked decisions from the initial Files discussion

- Project Explorer and Code Editor are combined into one unified Files workspace.
- Files is accessible from the Home conversation-row three-dot menu and the Agent Workspace three-dot menu.
- The existing Agent Workspace Files action is retained; it is not duplicated elsewhere in the header.
- Both entry points open the same workspace, in Explorer view by default.
- On phones, Explorer and Editor are separate full-screen views within the same workspace.
- On tablets and larger windows, a split Explorer + Editor layout may be used.
- The Files workspace has no permanent bottom navigation.
- Split Explorer + Editor layout is determined by actual available window width rather than device category; the exact breakpoint is established through responsive prototype testing, and the Explorer pane is collapsible where practical.
- Explorer displays subtle Git status indicators for modified, added, deleted, and untracked files, and current branch/status information where available. Git state must come from reliable Git metadata; unknown or unavailable status must never be presented as clean.
- The initial in-app preview scope includes images, PDF documents, Markdown, JSON, logs, HTML, and plain-text files. HTML preview must be restricted/sandboxed; unsupported, malformed, oversized, or unsafe files must show an explicit state rather than garbled content. Video preview is not included.
- File operations follow the approved policy: create, rename, and move execute immediately with Undo where reliably supported; delete and overwriting an existing file require explicit confirmation identifying the target. Success is shown only after filesystem confirmation.
- If a file changes externally while its editor buffer has unsaved edits, offer Reload, Keep mine, and Compare where conflict detection is reliable. Never silently overwrite either version; preserve both until the user explicitly decides.
- Files Explorer uses a minimal action-focused header: Back, workspace name, Search, and Create (+) are visible; Refresh, Git information, workspace details, and less-frequent actions live in overflow. Keep the layout usable on narrow phone screens.
- The user can return from Files to the same conversation without losing its state.
- The Editor should have an Ask Agent path that carries the selected file as context and does not automatically submit a prompt.
- Multiple open-file tabs are supported on phones and larger screens; each tab preserves editor state and dirty status, and closing dirty tabs requires an explicit save/discard/cancel decision.
- Ask Agent opens the originating conversation with file context attached and no prefilled or automatically submitted prompt.
- When asking the agent, provide the current unsaved editor buffer as clearly labelled ephemeral context without implicitly saving it to disk.
- Exact file-search scope, tab model, Ask Agent presentation, and unsaved-buffer context behaviour are decided; preview formats, Git indicators, and conflict-resolution behaviour remain open.


## 28. Review Changes

### 28.1 Screen identity and presentation — DECIDED

Review Changes is a dedicated, full-screen workflow, not a bottom sheet and not a tab inside the Files workspace. It opens as its own focused screen and provides a Back action that returns to the exact originating Agent Workspace state.

Use the supplied Google Antigravity Review Changes screenshot as the approved structural reference. Adapt its interaction pattern to Air Code rather than copying its branding or visual identity:

- A compact top bar with Back and the title **Review Changes**.
- A change summary showing the number of changed files and aggregate additions/deletions.
- A vertically scrollable list of changed-file sections.
- Each file section identifies the file name, relative path, change status, and per-file additions/deletions.
- Show readable, line-by-line inline diffs, with additions and deletions visually distinguished.
- Provide a **View File** action for opening the corresponding file in the Files workspace.
- Keep the review surface usable on phone-sized screens; do not compress the diff into an unreadable desktop-style layout.

This decision establishes the screen model and high-level structure. Detailed diff interactions, file actions, review controls, and visual styling remain open for subsequent questions.

### 28.2 Changed-file expansion behaviour — DECIDED: C

When Review Changes first opens:

- Expand the first changed-file section by default so the user immediately sees a concrete diff.
- Keep all remaining changed-file sections collapsed by default to avoid an excessively long initial screen, especially on phones.
- Each file section can be expanded or collapsed independently.
- Preserve the user's expansion state while they remain in the current Review Changes session, including ordinary navigation to a file and back where the screen state is retained.
- Do not interpret expansion state as an approval, rejection, staging, or acceptance of file changes. It is only a viewing preference.
- If there are no changed files, show the dedicated empty state rather than attempting to expand a nonexistent first item.

This is a presentation decision only. It does not define whether changes are accepted, rejected, committed, or otherwise applied.

### 28.3 View File navigation — DECIDED: A

Tapping **View File** from a changed-file section opens that exact file in the Files workspace Editor.

- Navigate to the changed file, not merely the workspace root or Explorer.
- Open the file in an editor tab using the existing Files workspace tab model.
- Preserve the Review Changes screen state, including scroll position, expanded/collapsed file sections, and the originating conversation context.
- Back from the Files workspace returns to the same Review Changes state.
- This action is for inspection and editing in the existing Editor; it does not accept, reject, stage, commit, or otherwise resolve the change.
- If the file was moved, deleted, or is no longer accessible, show an explicit unavailable/conflict state. Do not silently open a different file or substitute another path.

### 28.4 Per-file review controls — DECIDED: A

Each changed-file section provides its own **Accept** and **Reject** controls. Users can make review decisions independently for each file rather than being forced to apply one decision to the entire change set.

- Controls belong to the individual file section and must remain clearly associated with that file.
- A decision on one file must not implicitly decide any other file.
- Show the current review state for each file so decisions are visible while scrolling.
- Do not treat expanding a diff, opening a file, or navigating away as an Accept or Reject decision.
- The exact effects of Accept and Reject, including how they interact with the working tree, editor buffers, and undo/recovery, remain intentionally undefined until a separate product decision. Do not implement destructive or irreversible behaviour based on the labels alone.

### 28.5 Meaning of Accept — DECIDED: A

**Accept** means the user approves and keeps the agent's current changes for that file.

- The changes already exist in the project's working tree; Accept records the user's review decision and does not write or re-apply file contents.
- Accept does not stage the file, create a Git commit, publish, deploy, or perform any other Git operation.
- Accept must not overwrite newer disk contents or an unsaved editor buffer.
- Show the file's accepted review state in the Review Changes interface.
- If the underlying file changes after review, invalidate or visibly mark the previous approval as stale so the user is not shown as having approved content they did not inspect.

### 28.6 Meaning of Reject — DECIDED: A

**Reject** means revert that file's agent changes and restore the file to its state immediately before the agent modified it.

Because this can overwrite work, the operation must be guarded:

- Require an explicit confirmation before reverting. Identify the exact file and explain that its agent changes will be removed.
- Restore only the agent-authored change being rejected; preserve user-authored edits made before or after the agent's work.
- Before writing, verify that the current file still matches the expected post-agent version or that a safe, unambiguous patch can be applied.
- If the file has changed since the agent produced the reviewed version, or if user edits cannot be separated reliably, do not overwrite it. Show a conflict state and route the user to a manual comparison/resolution flow.
- Preserve recoverability through a reliable undo/recovery mechanism where supported. Do not report success until the filesystem confirms the restore.
- Rejecting one file must not affect any other changed file.
- After a successful revert, update that file's review state and refresh the displayed diff from the actual working tree.

### 28.7 Placement of per-file review controls — DECIDED: A

Place **Accept** and **Reject** at the bottom of each changed-file section, after that file's diff.

- The user encounters the diff before its decision controls.
- Keep each pair of controls visually and functionally associated with its own file section.
- Do not place active Accept/Reject controls in the collapsed file header.
- A collapsed section may show its review status, but the user must expand and inspect the file before making a new decision.
- Reject still requires its separate explicit destructive-action confirmation.

### 28.8 Global review actions — DECIDED: B

Provide a global **Accept All** action, but do not provide a global **Reject All** action.

- Accept All records approval for every currently changed file in the review set.
- Accept All does not write or re-apply file contents, stage files, create commits, publish, or deploy.
- Before applying Accept All, verify that the reviewed file versions have not changed since they were displayed. Files with stale approvals or unresolved conflicts must not be silently approved; show which files need individual review.
- Do not provide a bulk revert/reject control. Rejection remains an individual per-file operation with its own explicit confirmation and conflict safeguards.
- Make the scope of Accept All clear, including the number of files it will approve.

### 28.9 Accept All placement — DECIDED: A

Place **Accept All** in a persistent bottom action bar on the Review Changes screen.

- The bar remains available while the changed-file list scrolls.
- Show a concise count of files that remain unreviewed or otherwise require attention.
- Keep the action bar clear of the system navigation area and respect device insets and keyboard/window resizing.
- Disable or adapt Accept All when there are no eligible files to approve; never imply that stale or conflicted files will be approved.
- The bar must not obscure the final diff lines or per-file Accept/Reject controls; provide sufficient scroll padding for the final content.
- Accept All continues to follow the version checks and semantics defined in section 28.8.

### 28.10 After a per-file review decision — DECIDED: A

After a file is accepted or successfully rejected, keep its section visible in the changed-file list and update its review status in place.

- Display a clear **Accepted** or **Rejected** status on the file section.
- Keep the diff available for inspection after the decision.
- Do not automatically collapse, remove, or move the file to another section.
- For Reject, update the diff only after the guarded restore has succeeded and the filesystem has confirmed the resulting contents.
- If Reject is blocked by a conflict or restore failure, retain the file in the list with a clear unresolved/error state; do not label it Rejected.
- Keep the global unreviewed/attention count accurate as decisions and file states change.

### 28.11 All files reviewed state — DECIDED: A

When every changed file has a completed review decision, keep the user on the Review Changes screen and show a clear **All files reviewed** completion state.

- Keep every changed-file section, diff, and Accepted/Rejected status available for inspection.
- Do not automatically navigate back to Agent Workspace.
- The user returns to Agent Workspace using the normal Back action when ready.
- A file with a stale approval, unresolved conflict, failed revert, or other unresolved state is not considered successfully reviewed for completion purposes.
- Do not imply that review completion creates a Git commit, stages changes, publishes, deploys, or ends the agent task.

### 28.12 Undo per-file review decisions — DECIDED: A

Provide a per-file **Undo** capability for review decisions.

- Undoing **Accept** clears that file's Accepted review status and returns it to an unreviewed state. It does not change file contents.
- Undoing **Reject** may restore the rejected agent changes only when Air Code has a reliable, preserved copy of the exact pre-rejection working version and can verify that restoring it will not overwrite subsequent user or external edits.
- If safe restoration cannot be guaranteed, do not attempt an automatic restore. Keep the file's current contents and explain that the rejection cannot be undone automatically; provide the manual comparison/resolution route where available.
- Never claim an Undo succeeded until the required state change or file restore has been confirmed.
- After Undo, refresh the file's displayed diff and review status from the actual working tree.
- Undo must not affect other files, stage changes, create commits, or perform unrelated Git operations.

### 28.13 New changes arriving during review — DECIDED: B

When the agent or another process produces additional changes while Review Changes is open, preserve the user's current review snapshot and show a clear notification that new changes are available.

- Do not silently insert new files or replace displayed diffs in the active review snapshot.
- The notification should state the number of newly changed files where that count is reliable, for example **3 new changes available**.
- Tapping the notification explicitly refreshes the review set to include the new changes.
- Before refreshing, preserve the user's current scroll position and expansion state where applicable, and retain valid review decisions for file versions that have not changed.
- If a file already in the review set changes again, mark its previous review decision stale and require review of the new version.
- If a file is added, removed, renamed, or otherwise changes identity, reconcile it by stable file identity/path metadata where available; do not silently transfer approval to a different file.
- If the new change count or identity cannot be determined reliably, show a generic new-changes-available notice rather than inventing a count.

### 28.14 Agent execution while Review Changes is open — DECIDED: A (Air Code behavior)

Opening Review Changes does not pause or otherwise interrupt an active agent run. Reviewing a diff is an inspection/navigation action, not an execution-control command.

- The agent continues its normal execution while Review Changes is open, subject to the task's existing permission policy, approval gates, and runtime safety checks.
- Do not pause, cancel, restart, or alter the agent run merely because the user opened or is viewing Review Changes.
- Preserve the current review snapshot. If additional changes arrive, use the new-changes notification and explicit refresh behavior defined in section 28.13; do not silently replace the diffs being inspected.
- Any operation that requires user approval remains blocked until the user approves it. Opening Review Changes is never approval.
- If the user explicitly pauses the agent using the agent's execution controls, honor that pause and keep it paused when navigating between screens.
- If the agent was already paused before Review Changes opened, keep it paused. Leaving Review Changes must not resume it.
- Do not imply that the Review Changes screen itself provides a pause or resume action unless a separate, clearly labelled execution control is present.

### 28.15 Claude Code as the agent-behavior reference

Use Claude Code as the primary behavioral reference for Air Code's coding-agent workflow, not as a requirement to copy its desktop/terminal interface literally.

- Match the underlying interaction model where applicable: agent-led task execution, streaming progress, tool use, permission checks, approval gates, plan-first workflows, file edits, diffs, error recovery, and continuation of interrupted work.
- Preserve Air Code's already-decided Android-first navigation and screen architecture. Translate workflows into clear mobile interactions rather than reproducing desktop layouts that do not fit.
- Implement only capabilities that Air Code's runtime, Android environment, and provider integrations can actually support. Clearly expose limitations; never simulate Claude Code behavior with fake status, fabricated tool results, or unsupported permissions.
- When a behavior differs from Claude Code, document the reason and the Android/runtime-specific alternative in the relevant specification section.
- This reference principle does not override explicit Air Code decisions already locked in this specification unless the user explicitly changes them.


### 28.16 Leaving Review Changes and execution continuity — DECIDED

Leaving Review Changes does not itself pause or resume the agent. Execution state is independent of screen navigation.

- If the agent was running when Review Changes opened, it continues running while the user reviews and after the user navigates away, unless it naturally finishes, encounters a blocking approval/error, or the user explicitly pauses or stops it.
- If the agent was already paused before Review Changes opened, it remains paused after the user leaves.
- If the user explicitly pauses the agent while reviewing, it remains paused after navigation. Resume requires the user's explicit Resume action.
- Never automatically resume a run that was explicitly paused, stopped, blocked on approval, or ended.
- Preserve the exact Agent Workspace state when returning from Review Changes. Navigation must not submit prompts, approve tools, or change execution policy.
- This resolves the former open question about automatic resume: there is no screen-triggered pause, so there is nothing to auto-resume.

### 28.17 Claude Code parity versus Air Code enhancements

The product must distinguish verified Claude Code interaction patterns from Air Code-specific product decisions. Do not label an Air Code enhancement as an exact Claude Code feature.

**Behavioral patterns to follow where the runtime supports them:**
- A coding-agent session is independent of the screen currently displaying it. Opening or leaving a review screen does not itself pause, resume, cancel, or restart execution.
- Explicit user controls govern interruption and continuation. A paused, stopped, completed, or approval-blocked run must not be silently resumed by navigation.
- Plan approval, tool/permission approval, and review of resulting code changes are distinct user decisions. One must never implicitly satisfy another.
- Preserve session context and make progress, tool activity, permission requests, and failures visible. Do not fabricate activity or claim an operation succeeded before the runtime confirms it.

**Air Code-specific review enhancements (not claimed as exact Claude Code parity):**
- Dedicated full-screen Review Changes screen with per-file Accept and Reject controls.
- Accept records review approval without staging or committing.
- Reject attempts a guarded per-file restoration to the pre-agent state, with conflict checks and recovery safeguards.
- Accept All is available; bulk Reject All is intentionally not provided.
- Review snapshots remain stable while new changes are surfaced through an explicit refresh notification.
- Per-file review status and Undo are provided where safe and supported.

**Implementation rule:**
- Use current official Claude Code documentation and observable product behavior as the reference when implementing parity-sensitive features. Re-verify behavior when the reference product changes.
- For each material difference, document whether it is an Android constraint, runtime/provider limitation, or deliberate Air Code enhancement.
- Never sacrifice data safety or misrepresent capability merely to imitate a reference interaction.


## 29. Terminal access and navigation

### 29.1 Terminal entry points — DECIDED

Terminal is available from two contextual entry points. Do not add a permanent Terminal button to the Home screen or a duplicate entry in the Agent Workspace Actions menu.

1. **Agent Workspace three-dot menu:** Add **Open Terminal**. This opens the terminal associated with the current task's working environment.
2. **Files workspace file/folder context menu:** Add **Open in Terminal**. Open the terminal with the selected file's parent directory or the selected folder as its working directory, according to the selected item.

The existing Agent Workspace **Actions** menu is a separate agent-workflow menu used for actions such as Plan Mode and other supported agent capabilities. It is not the three-dot conversation menu. Terminal is intentionally omitted from Actions to avoid duplicate navigation.

### 29.2 Terminal presentation — DECIDED

- On phones, Terminal opens as a dedicated full-screen view to provide adequate space for command input, output, scrolling, and the software keyboard.
- On sufficiently wide windows, a docked or resizable terminal panel may be offered alongside the relevant workspace content.
- Back/navigation returns to the exact originating screen and preserves its state.
- Opening Terminal does not pause, cancel, restart, or implicitly approve the agent run.


### 29.3 Terminal session and tab model — DECIDED

Support multiple terminal tabs within the task's terminal workspace.

- Each tab owns an independent terminal session/process, command history, working directory, scrollback, and running state.
- Switching tabs must not terminate or reset the inactive session.
- Terminal sessions persist while the user navigates between Agent Workspace, Files, and Terminal, subject to the underlying process/runtime lifecycle.
- Users can create, rename, switch, and close terminal tabs.
- Closing a tab with a running process must require explicit confirmation and clearly explain that the process/session will be terminated. Do not silently kill a running process.
- Closing an idle tab may close directly; do not imply that its process is still running after closure.
- If the app or runtime cannot preserve a session (for example, process termination or Android lifecycle constraints), show the actual session-loss state and explain what happened. Never display a stale tab as connected or running.
- Tab labels should be concise and user-editable; use a sensible default such as **Terminal 1**, **Terminal 2**.
- Terminal tab state is scoped to its task/workspace environment. Do not accidentally share a shell process or working directory between unrelated projects or independent tasks.


### 29.4 Command execution model — DECIDED: A

Use a real interactive shell/PTY-backed terminal, not a one-shot command runner, wherever the Android runtime and workspace environment support it.

- Support interactive command input, streaming stdout/stderr, terminal resizing, shell prompts, environment variables, and normal working-directory behavior.
- Support control-key input including Ctrl+C and other terminal control sequences required by common CLI tools.
- Support long-running processes and interactive programs where the runtime permits them.
- Preserve terminal session/process state across app screen navigation. Do not promise survival across Android process death, device reboot, force-stop, or runtime termination unless the implementation demonstrably supports it.
- Use a real terminal emulator with appropriate ANSI/VT escape-sequence handling, cursor movement, colors, alternate screen behavior, and resize signaling; do not render terminal output as a plain scrolling text log.
- Use the selected workspace's actual shell and execution environment. Do not silently fall back to a different shell or working directory.
- If a shell, PTY, interactive feature, or command is unavailable due to Android/runtime constraints, show a clear actionable error or limitation. Never simulate successful execution.
- Terminal execution must remain separate from the agent's own tool execution process while sharing only the intended workspace filesystem/environment. One terminal tab's process and input must not corrupt another tab or the agent's execution stream.


### 29.5 Shell selection and defaults — DECIDED

Automatically use the configured default shell for the active workspace/runtime. Do not hardcode Bash or assume a shell exists.

- Detect and use the environment's configured default shell when available.
- Allow the user to select another installed and supported shell through Terminal Settings.
- Show the active shell clearly for each terminal session.
- Shell choices depend on the actual environment: for example, Bash or Zsh on a Linux environment, or the configured shell in an Android/Termux environment.
- Do not list shells that are not installed or supported.
- Changing the preferred shell applies to newly created terminal sessions by default; do not silently replace the shell of an already-running session.
- If the configured shell becomes unavailable, show a clear error and offer another installed shell where available. Never silently switch shells.


### 29.6 User-entered terminal commands and permissions — DECIDED

The integrated Terminal is a user-operated developer tool. Commands typed directly by the user are not agent actions and must not be routed through the agent's risky-command approval policy.

- Do not show agent permission prompts or require per-command approval for commands the user manually enters in Terminal.
- The user is responsible for commands they type and execute. Do not add an Air Code confirmation gate to ordinary user-entered shell commands.
- Keep user-entered terminal execution clearly separate from agent-issued tool commands. The agent's permission policy continues to govern agent actions and must not be bypassed by the agent through the user-terminal path.
- This does not grant root access or bypass Android's application sandbox, OS permissions, filesystem/provider grants, shell/runtime capabilities, or other platform security boundaries.
- Commands can still fail when the operating system, selected shell, workspace provider, or runtime denies access or lacks the requested capability. Show the real error; never claim unrestricted access beyond what the environment provides.
- Because user-entered terminal commands can modify the same workspace files the agent is editing, detect/report resulting file changes and use the existing file-conflict protections. Do not silently overwrite either the user's terminal edits or the agent's changes.


### 29.7 Terminal layout — DECIDED

Use a compact, mobile-first terminal layout.

- Place terminal session tabs across the top, with a clear **New Terminal (+)** action.
- The terminal viewport occupies the main available area and supports independent scrolling and selection.
- Keep the command input anchored at the bottom of the terminal view, above the software keyboard and system insets.
- Adapt the viewport when the keyboard opens; do not obscure the active prompt or newest output unnecessarily.
- Provide an overflow menu for secondary terminal actions such as shell selection, Clear Screen, and Terminal Settings.
- Preserve each tab's scroll position, input state where supported, working directory, and process/session state when switching tabs.
- Ensure touch targets, text sizing, terminal selection/copy/paste, and horizontal scrolling are usable on narrow Android screens.
- On wide windows, the same terminal session model may be presented as a docked/resizable panel; do not fork terminal behavior between layouts.


### 29.8 Standard terminal interaction and usability — DECIDED

Air Code Terminal should behave like a normal, capable developer terminal by default. Do not reduce it to a command input plus output viewer or require the user to configure basic terminal behavior.

- Support touch text selection, select all, copy, paste, and Android system clipboard integration with a contextual selection toolbar.
- Support standard terminal keyboard input and control keys, including Ctrl+C to send an interrupt signal to the foreground process, Ctrl+D for EOF where appropriate, Tab, Escape, arrow keys, Enter, Backspace, and modifier-key combinations.
- Provide an accessible on-screen extra-keys row or equivalent for terminal keys that are awkward or unavailable on a mobile keyboard. It must not replace the normal Android keyboard.
- Support command history and shell-native history behavior. Up/Down must reach shell history when the prompt is active; do not implement a competing app-level history that breaks shell behavior.
- Support shell-native completion and suggestions when provided by the configured shell. Tab must be delivered correctly to the PTY.
- Support ANSI/VT terminal rendering, colors, cursor movement, interactive full-screen CLI applications, terminal resize handling, scrollback, and reliable scrolling to the latest output.
- Provide terminal text search where practical, without altering the shell session or command output.
- Provide Clear Screen as a display operation. It must not terminate processes or erase shell history unless the shell's own command explicitly does so.
- Preserve environment variables, current working directory, process state, and terminal state per session for as long as the underlying runtime keeps that session alive.
- Do not intercept standard key combinations or input in ways that prevent normal shell/program behavior. Where Android/keyboard limitations prevent a key or interaction, provide an obvious alternative.
- These are default product expectations, not optional premium features. If a capability cannot be supported by the selected shell, PTY, terminal emulator, Android version, or runtime, disclose the specific limitation rather than presenting a fake or partial implementation as a full terminal.


## 30. Agents and Subagents

### 30.1 Subagents screen content — DECIDED: A

The Subagents screen is opened from an Agent Workspace and combines live task delegation visibility with configured-agent management in one task-contextual destination. It is not a global task-activity dashboard or a persistent top-level navigation destination.

- Show a **Current task** section containing subagents associated with the originating Agent Workspace task.
- Show each subagent's name, task/summary, truthful execution status, and relevant capability/permission summary where available.
- Support active, waiting, completed, failed, and stopped states when the runtime exposes them. Do not fabricate progress or display unsupported states.
- Provide access to an individual subagent's details, including its task, activity/tool history, and returned result where available.
- Show a separate **Configured agents** section for available built-in and custom agent definitions.
- Clearly distinguish configured agent definitions from active subagent runs. A configured agent is not necessarily running, and an active subagent run is not itself an agent definition.
- Keep both sections within the same Subagents destination; do not split live monitoring and configuration into unrelated top-level screens at this stage.
- The screen is scoped to the originating task for live runs. Configured agents may be available across tasks according to their configuration and workspace scope. Do not expose unrelated parent conversations as if they were subagents.


### 30.2 Subagent creation and delegation — DECIDED: A

The Main Agent creates and delegates work to subagents automatically when delegation is useful. Do not require the user to manually create every subagent or approve routine delegation one instance at a time.

- The Main Agent decides whether a task benefits from delegation, selects a suitable configured agent, defines a bounded task, and starts the subagent through the supported runtime.
- The Main Agent remains responsible for the overall task: coordinating delegated work, monitoring results, handling failures, and integrating returned findings or changes.
- The user can inspect active subagents and their activity from the Subagents screen.
- Where supported, the user may also manually start a configured agent for a specific task. Manual launch is an additional control, not the default delegation workflow.
- Automatic delegation does not grant extra permissions. Subagents inherit or receive only the tool access, workspace access, and permission policy explicitly enforced by the runtime. Risky actions remain subject to the applicable Air Code permission policy.
- Do not silently expand a subagent's task beyond the delegated scope. Material scope changes must be surfaced to the Main Agent and handled through the existing task/approval rules.
- If the selected runtime does not support subagents, automatic delegation must not be simulated. Show the capability as unavailable and continue with the Main Agent's supported workflow.


### Agents & Subagents — delegation model

- The Main Agent automatically decides when work should be delegated to a subagent.
- The Main Agent selects the most suitable configured agent, launches it with a specific task and relevant context, monitors its execution, and incorporates its returned result.
- Users do not need to approve ordinary subagent creation or routine delegation.
- Existing permission and safety rules continue to govern subagent tool execution and actions that require approval. Automatic delegation does not grant extra permissions or bypass runtime restrictions.
- Users can inspect active subagents, their assigned tasks, statuses, activity, outputs, and failures in the Agents & Subagents screen.
- Manual launching of a configured agent remains available as an additional user-controlled workflow.


### Agents & Subagents — delegation hierarchy

- The Main Agent is the sole orchestrator for subagent delegation in the initial implementation.
- Subagents cannot spawn or manage additional subagents by default.
- Subagents return findings and results to the Main Agent; the Main Agent decides whether further delegation is needed.
- This keeps task ownership, permission enforcement, progress reporting, and failure recovery centralized and understandable.
- Nested delegation may be considered later only if the runtime can support clear ownership, bounded depth, cancellation, and permission propagation.


### Agents & Subagents — concurrency and scheduling

- Subagent concurrency is dynamic, not a fixed user-facing worker count.
- The Main Agent decides whether parallel delegation is useful and how many subagents to launch based on task complexity, independence of work, runtime capacity, and available device resources.
- Independent tasks may run in parallel; dependent tasks must wait for required results.
- The runtime enforces a configurable concurrency ceiling and queues additional work rather than exceeding available capacity.
- Resource-aware scheduling must account for Android memory, CPU, thermal/battery constraints where available, and provider/runtime limits. Do not promise a fixed number of simultaneous agents across devices.
- The Main Agent remains responsible for coordinating results, handling failures, avoiding conflicting edits, and reporting progress.


### Agents & Subagents — Claude Code reference

- The Agents & Subagents experience follows Claude Code's subagent interface and interaction model as closely as practical, adapted to Air Code's Android form factor.
- Do not invent a separate agent-management dashboard or unrelated worker-management workflow.
- Show actual subagents spawned for the current task, including their task descriptions, execution status, and available activity/output.
- Preserve the relationship between the Main Agent and each subagent so users can understand who delegated what.
- Tapping a subagent opens the details and activity/results that the underlying runtime actually exposes.
- Show controls such as stop, retry, or resume only when supported by the Pi runtime integration and its lifecycle semantics. Never render controls that imply unsupported actions.
- Agent configuration and custom-agent discovery should follow Claude Code's documented agent configuration concepts where compatible with Pi and Air Code; keep configuration distinct from live subagent instances.
- Android adaptations may change layout, navigation, and touch interactions, but must not change the underlying agent behavior merely for visual convenience.
- Before finalizing detailed screen behavior, inspect the exact Pi version and APIs in the Air Code repository. Mark each capability as directly supported, requiring Air Code integration, or unsupported/not yet verified.


### Settings screen — Claude Code-aligned structure

- The Settings experience follows Claude Code's configuration concepts and category structure, adapted to Air Code's Android UI and Pi runtime.
- The Settings home is a clean category list with a dedicated detail screen for each category, rather than one long page of unrelated controls.
- Initial categories:
  1. General: default behavior and user preferences.
  2. Appearance: theme and interface preferences.
  3. Models: configured providers, models, and model defaults.
  4. Permissions: approval modes and supported tool permission rules.
  5. Tools: MCP servers and other supported integrations.
  6. Agents: custom agent configuration and discovery, where supported by the runtime.
  7. Advanced: supported runtime options, diagnostics, and technical configuration.
- Configuration scope must be explicit wherever the underlying setting supports it: user-wide settings, shared project settings, and project-local settings. Do not expose scopes for settings that cannot be stored or applied at that scope.
- Settings must read and write the actual underlying Pi/Air Code configuration. Do not create duplicate shadow settings that disagree with runtime behavior.
- Only expose controls backed by implemented runtime capabilities. Mark unavailable or unsupported settings clearly rather than presenting nonfunctional toggles.
- Preserve existing provider/model management behavior and integrate it into the Models category rather than creating a second provider configuration system.
- Mobile navigation uses a category list and detail pages with a clear Back path; avoid copying desktop-only tab layouts literally.


### Settings — configuration scopes

- Support three configuration scopes where the underlying setting permits them:
  - User: applies across the user's Air Code projects.
  - Project: shared project configuration.
  - Project Local: applies only to the current user's local copy of that project and must not be treated as shared project configuration.
- Show a scope selector only for settings whose storage and runtime semantics genuinely support that scope.
- Make the active scope visible while editing and preserve scope when saving.
- Do not silently copy, promote, or overwrite settings between scopes. Any scope migration or overwrite must be explicit.


### Settings — model and provider configuration

- Settings reuses the same provider and model configuration system exposed during Agent Entry. There must not be separate or conflicting configuration stores.
- Users can add, edit, and remove providers; add and remove models; configure API keys and Base URLs; and select default models.
- Expose model-specific options only when supported by the provider and Pi runtime.
- Provide a connection test only where the provider integration supports a meaningful test, and report the actual result.
- Secrets such as API keys must be stored and displayed using secure handling appropriate to Android. Never expose stored secrets in plain text by default.
- Changes made in Settings must be reflected in Agent Entry and active/new agent sessions according to the runtime's actual configuration reload behavior. Do not claim that running sessions update live unless verified.


### Settings — permission management

- Permission settings follow Claude Code's permission-management concepts, implemented through Pi's actual runtime permission and tool-execution mechanisms.
- Organize supported controls into:
  1. Default mode: Ask before risky actions / Run without restrictions, consistent with the already-defined task/session policy.
  2. Tool permissions: Allow, ask, or deny individual supported tools where Pi exposes enforceable controls.
  3. Command rules: Rules for specific shell commands, only where the runtime can reliably enforce them.
  4. File access: Accessible and restricted paths, bounded by Android sandbox rules and granted filesystem permissions.
  5. MCP permissions: Access controls for connected MCP tools, where supported.
- Settings must not create a parallel permission layer that the agent runtime does not enforce.
- Clearly distinguish user-operated Terminal commands from agent-issued tool commands: the user's own terminal input remains outside agent approval prompts, while agent-issued commands follow the configured agent permission policy.
- Changes to permissions must take effect according to verified runtime semantics. Do not imply retroactive approval of pending actions or live policy updates to an active run unless supported.
- Never present a permission option as effective unless enforcement is implemented and tested.


### Settings — tools and integrations

- Tools and integrations follow Claude Code's MCP and tool-management concepts, adapted to the integrations actually supported by Air Code and Pi.
- Provide an MCP server list with truthful connection and health states.
- Where supported, users can add, edit, remove, enable, and disable MCP servers; configure authentication; inspect tools exposed by each server; and reconnect after failures.
- Show actionable connection errors and distinguish disconnected, connecting, connected, and failed states only when the runtime can determine them.
- Keep built-in runtime tools visually distinct from external MCP integrations.
- Tool availability and connection state must come from the actual runtime. Never display fake connected states or tools that cannot be invoked.
- Do not claim that changing server configuration updates active sessions immediately unless Pi's verified reload behavior supports it.


### Settings — skills and instructions

- Provide separate settings areas for Skills, Custom Instructions, Project Instructions, Memory, and Custom Agents. These are distinct concepts and must not be collapsed into one generic prompt editor.
- Skills: discover, inspect, enable/disable, and manage installed skills only where the Pi runtime and installed skill system support those operations.
- Custom Instructions: manage user-wide instructions that apply across projects, with clear scope and precedence.
- Project Instructions: surface project-level instruction files such as AGENTS.md and other files actually recognized by the runtime. Show their source path and whether they are shared or project-local.
- Memory: expose persistent agent context only if a real persistence mechanism exists. Show what is stored and its scope; do not imply that ordinary conversation history is durable memory.
- Custom Agents: inspect and manage agent definitions using the configuration format and discovery locations actually supported by the runtime. Keep definitions separate from currently running subagent instances.
- Explain instruction precedence when sources overlap. Do not silently rewrite, merge, or overwrite project instruction files.
- All controls must reflect actual runtime discovery and behavior. Mark unsupported management operations as unavailable rather than simulating them.


### Settings — advanced

- Keep Advanced focused on diagnostics and technical maintenance, not ordinary user preferences.
- Include runtime information and diagnostics; logs and exportable error reports; context and session management; storage and cache management; and clearly labelled experimental features where implemented.
- Show runtime versions and compatibility information accurately, including Android/device constraints relevant to support.
- Provide safe, understandable maintenance actions. Destructive actions such as clearing data or deleting session history require clear consequences and explicit confirmation.
- Do not expose internal implementation switches or dangerous developer controls to ordinary users unless there is a genuine supported use case and appropriate safeguards.
- Experimental controls must be visibly labelled, default to off where appropriate, and explain their impact. Never show nonfunctional toggles.
- Logs and reports must avoid exposing API keys, credentials, or other secrets.


### Profile screen — account and personal area

- The Profile screen is the user's personal/account area, separate from project configuration and agent runtime settings.
- Include:
  1. Account identity and authentication state.
  2. Subscription and usage information only if Air Code has a real billing/entitlement system and authoritative usage data.
  3. Connected accounts and authentication management for integrations that support account-level connections.
  4. Archived conversations, including restore and permanent deletion actions with clear confirmation where destructive.
  5. App information, version, help/support, and legal/privacy links.
  6. Sign out, with confirmation and clear explanation of any local data or session effects.
- Do not invent a subscription, usage meter, or account feature before its backend exists.
- Keep provider API keys and model configuration in Settings, not duplicated in Profile.
- Keep project-specific settings and project instruction files within their project context, not in Profile.
- Preserve conversation history and project files on sign-out unless the user explicitly chooses a separate destructive data-removal action.
- Account deletion, local data clearing, and sign-out are distinct actions and must never be conflated.

### 26.14 Locked primary navigation model

Air Code does not use persistent primary navigation destinations for Projects or Agents. It also does not use a bottom navigation bar or a persistent Navigation Rail on wide windows.

- **Home** is the app's central conversation dashboard and the default app destination.
- **Workspace selector** on Home provides All workspaces, individual projects, project creation/import, and GitHub cloning. There is no standalone Projects dashboard in primary navigation.
- **Agent Workspace** is opened by selecting or creating a conversation. Task-specific Subagents are accessed from that conversation's three-dot menu. There is no global Agents dashboard in primary navigation.
- **Profile** is opened from the Home app bar. Profile contains the personal/account area and the entry point to app Settings. Settings remains a distinct destination reached through Profile, not a persistent primary-navigation tab.
- **Files**, **Review Changes**, and **Terminal** are contextual destinations opened from the relevant conversation or workspace. They must not become persistent primary-navigation tabs.
- On wide windows, use the available width for the current screen's content and responsive layouts. Do not introduce a Navigation Rail or another persistent navigation system as a substitute for the removed phone navigation.
- Back navigation returns to the originating screen and preserves its state as defined by each screen's specification.

This is a product navigation rule, not merely a visual preference. Do not reintroduce Projects, Agents, or Settings as persistent primary-navigation destinations during the redesign.



## 31. Product-wide visual redesign and premium UX requirements

**Status:** Redesign scope approved; detailed visual system and screen specifications remain in progress.

This section governs the visual and interaction redesign across Air Code. It supplements the functional requirements above; it does not replace, weaken, or reopen decisions already locked in earlier sections.

### 31.1 Source-of-truth hierarchy

- This product specification is authoritative for product behavior, navigation, screen responsibilities, and interaction rules.
- `docs/design.html` (Air Design v8) is an existing visual/prototype reference. It is not a binding final design and may be substantially redesigned.
- Existing Kotlin screens are legacy implementation. They must not override the product decisions in this document.
- Claude Code is the behavioral benchmark for coding-agent workflows. Air Code must adapt those workflows to Android rather than copy desktop UI literally.
- The redesign must not invent runtime capabilities. A visual state may be designed before implementation, but its behavior must be marked as requiring runtime support until verified.

### 31.2 Product quality objective

Air Code must feel like a coherent, carefully crafted professional product from first launch through complex coding sessions. Premium quality is defined by clarity, consistency, responsiveness, restraint, and reliable feedback, not by decorative effects.

The experience must:
- Establish a recognizable Air Code visual identity rather than look like a generic collection of Material-style cards.
- Make the next useful action obvious without filling every screen with buttons, labels, borders, or explanatory copy.
- Use typography, spacing, alignment, contrast, and content grouping to establish hierarchy before adding containers or decoration.
- Handle dense developer information without becoming visually noisy.
- Feel deliberate in both light and dark themes.
- Remain responsive and comfortable on small Android phones, large phones, tablets, and resizable windows.
- Preserve usability on lower-memory and older 32-bit Android devices.

### 31.3 Design principles

1. **Hierarchy before decoration.** Prefer type scale, spacing, alignment, and grouping over extra cards, shadows, borders, gradients, or pills.
2. **One coherent system.** Every screen must use the same underlying rules for typography, spacing, surfaces, icons, controls, motion, and feedback.
3. **Purposeful density.** Home should feel calm; coding surfaces may be information-dense. Do not force every screen into the same spacious card layout.
4. **Quiet chrome, clear content.** Navigation and controls should support the task without competing with conversation, code, diffs, or terminal output.
5. **State is part of the design.** Every important screen must define loading, empty, error, disabled, selected, focused, pending, success, and destructive states where relevant.
6. **Honest feedback.** Never display success, progress, execution, or availability that the runtime has not confirmed.
7. **Touch-first precision.** Controls must be comfortable to operate by touch while retaining the information density expected in a coding tool.
8. **Motion with a job.** Animation must communicate transitions, progress, hierarchy, or feedback. Respect reduced-motion preferences and avoid continuous decorative animation that wastes battery or CPU.


- **Rounded geometry is intentional and central to the visual language.** Do not interpret premium design as a requirement to remove rounded surfaces. Use a consistent shape hierarchy: larger radii for primary containers, sheets, dialogs, and the composer; medium radii for grouped surfaces, tool outputs, editors, and previews; smaller radii for controls, fields, and compact chips; restrained rounding for list rows and dense metadata.
- Do not make every element the same pill or card. Radius must communicate hierarchy and work with spacing, borders, and elevation as one system.
- Aim for Apple-level fit and finish without copying Apple's interface literally. Preserve Air Code's own identity and the information density expected of a serious coding tool.
### 31.4 Visual system deliverables

The redesign must define and document the following before individual screens are considered visually complete:

- **Color:** semantic light and dark palettes; background, elevated surface, text levels, borders, accent, selection, success, warning, danger, and informational states. Contrast must be checked for text, icons, borders, and controls. Avoid using color as the only status signal.
- **Typography:** font-family decision, complete type scale, weights, line heights, letter spacing, truncation rules, code typography, numeric alignment, and accessibility scaling. The current Roboto/system and 15px body styling is provisional, not a locked choice.
- **Spacing and layout:** base spacing scale, screen margins, content widths, section rhythm, list density, alignment rules, and responsive breakpoints. The current 4/8/12/16/24/32 spacing values are a starting reference, not automatically final.
- **Shape and surfaces:** consistent corner-radius scale, surface hierarchy, border use, elevation policy, sheets, dialogs, menus, and selected/focused states. Avoid rounding every element by default.
- **Iconography:** one coherent icon family, consistent stroke/optical sizing, clear meaning, and touch-target treatment. Do not mix unrelated icon styles.
- **Motion:** duration and easing tokens, screen transitions, sheet/menu motion, streaming indicators, progress feedback, and reduced-motion behavior.
- **Interaction feedback:** pressed, focused, selected, disabled, loading, pending, success, warning, error, and destructive feedback patterns.
- **Accessibility:** touch targets, contrast, screen-reader labels and order, keyboard navigation where applicable, large text, and reduced motion.

#### 31.4.1 Initial visual-system baseline — PROPOSED

Use the following as the first implementation and prototype baseline. Validate it across Home, Agent Workspace, Files, Review Changes, and Terminal before treating the values as final.

**Color direction**

- Light canvas: cool near-white, starting at `#F8FAFC`; primary surface: `#FFFFFF`; secondary surface: `#EEF2F7`.
- Dark canvas: deep neutral, starting at `#111419`; primary surface: `#1B2028`; secondary surface: `#252C36`.
- Primary text: `#17191D` light and `#F2F4F7` dark. Secondary text: `#666D76` light and `#A0A8B3` dark.
- Interactive accent: `#3978D5` light and `#83B5F5` dark. Use it for actions, focus, and selection, not as decoration on every surface.
- Keep success, warning, danger, and informational colors semantic and restrained. Pair color with labels, icons, or shape so state is never communicated by color alone.
- Keep the Home atmospheric tint extremely subtle. Coding workspaces should prioritize neutral reading surfaces over decorative gradients.

**Typography**

- Use the Android system sans-serif stack for interface text in the first pass. Do not bundle a custom font until a measurable design benefit justifies its APK size and runtime cost.
- Establish these interface roles: compact metadata 12sp; secondary labels 13sp; standard body and controls 14–16sp; emphasized body 16–18sp; section heading 20–22sp; screen title 26–30sp.
- Use regular, medium, and semibold weights as the normal hierarchy. Reserve bold for strong emphasis, not every heading.
- Use the platform monospace face for code and terminal content in the first pass. Start at 12–13sp with comfortable line spacing; allow user font scaling and horizontal scrolling for genuinely unbreakable lines.
- Treat the listed sizes as roles, not permission to hard-code text sizes that ignore Android font scaling.

**Spacing and density**

- Use a 4dp base rhythm with tokens 4, 8, 12, 16, 20, 24, 32, and 40dp.
- Start with 16dp phone screen gutters and 24dp wide-window gutters. Increase content width only when the layout benefits; do not stretch reading-heavy content edge to edge.
- Use 8–12dp internal gaps for compact controls and metadata, 16dp for normal grouping, and 24–32dp between major sections.
- Home should have generous breathing room. Agent, Files, Review Changes, and Terminal should use tighter task-appropriate density without reducing touch targets.

**Shape and surfaces**

- Use a deliberate radius scale: 8dp for compact tags and code-adjacent controls; 12dp for fields and small controls; 16dp for buttons and compact grouped surfaces; 20dp for cards and tool-result surfaces; 24dp for the composer and major containers; 28dp for sheet/dialog top corners where appropriate.
- Circular icon buttons are allowed when the control is genuinely icon-only. Avoid turning every text button or selector into a full capsule.
- Use surface contrast and spacing first, subtle borders second, and elevation only when it communicates layering. Avoid stacking multiple bordered cards inside one another.
- List rows should usually remain visually light, with clear pressed/selected states rather than a separate rounded card around every row.

**Iconography and motion**

- Use one consistent outline icon family with a consistent optical size and stroke. Standard icon artwork should generally occupy 20–24dp; touch targets should generally be at least 48dp.
- Do not mix filled, thin-outline, and unrelated platform icon styles in the same control group. Use filled variants only for clear selected/active states where the icon family supports them.
- Keep common transitions short and purposeful: approximately 120–180ms for control feedback and 180–240ms for sheets or screen transitions. Prefer native, low-cost transforms and fades; avoid blur, particle effects, and continuous decorative motion.
- Respect system animation and reduced-motion settings. Streaming indicators must communicate real runtime activity without distracting from generated content.

**Surface and component rule**

- Do not use a card as the default wrapper for every section. Choose between plain layout, divider-separated group, inset surface, elevated surface, and modal layer based on the content's relationship and interaction.
- A component's radius, padding, typography, border, and elevation must be defined together. Do not tune these independently screen by screen.
- Every semantic color and surface must have a tested light and dark value. Avoid opacity-only text treatments that become unreadable across themes.

### 31.5 Component system

Create a reusable visual and behavioral specification for at least:

- App bars, navigation controls, workspace selectors, conversation rows, menus, contextual actions, and profile controls.
- Buttons, icon buttons, text fields, selectors, switches, chips where justified, search, and composer variants.
- Bottom sheets, dialogs, popovers, confirmation flows, banners, snackbars, tooltips, and inline status messages.
- Conversation messages, Markdown, code blocks, tool calls, tool results, activity events, approvals, plan steps, and streaming states.
- File and folder rows, tree indentation, tabs, editor controls, preview surfaces, diff blocks, review actions, terminal tabs, terminal viewport, and subagent task rows.
- Loading placeholders, empty states, permission states, offline states, errors, and recovery actions.

Components must define anatomy, sizing, variants, state behavior, content rules, accessibility, and responsive behavior. Do not create variants solely for visual novelty.

### 31.6 Screen-by-screen redesign coverage

Every screen and meaningful state already specified in this document must receive a visual design. At minimum, coverage includes:

- Home dashboard, workspace selector, conversation list, search/sort, profile, and archived conversations.
- Agent Entry, project and model selection, provider setup, context attachment, composer, and usage information.
- Agent Workspace, conversation timeline, Markdown and code, tool activity, approvals, plan creation/editing/execution, activity history, and overflow actions.
- Files Explorer, search, file operations, Editor, tabs, previews, unsaved changes, external conflicts, and permission/error states.
- Review Changes, expanded/collapsed file diffs, accepted/rejected/stale/conflicted states, undo, new changes, and completion.
- Terminal, tabs, active and inactive sessions, keyboard/extra keys, shell selection, process states, and session failures.
- Subagents, actual parent/child task relationships, task activity, results, and supported controls.
- Settings categories and their detailed screens, configuration scopes, model/provider management, permissions, integrations, skills/instructions, advanced tools, and diagnostics.
- Profile, account states, archived conversations, support/legal information, and sign-out confirmations.

A screen is not complete when only its default state has been drawn. Its important interaction and failure states must also be covered.

### 31.7 Responsive and device requirements

- Design mobile-first, then adapt to wider available window sizes using actual window width rather than assumptions based on device labels.
- Do not introduce a bottom navigation bar or Navigation Rail; the navigation model in Section 26.14 remains locked.
- On phones, preserve the full-screen contextual workflows defined for Files, Review Changes, and Terminal.
- On wider windows, use additional space only where it improves the task, such as a split Explorer/Editor layout or docked Terminal where specified.
- Avoid layouts that require hover to discover essential actions.
- Keep primary touch targets usable and avoid shrinking controls merely to fit more content.
- Avoid expensive blur, large shadow stacks, continuous animation, and GPU-heavy effects that would degrade older Android devices.

### 31.8 Prototype requirements

The redesigned prototype must be a coherent, navigable representation of the product rather than a gallery of disconnected mockups.

- Include every major destination and the important transitions between them.
- Demonstrate both light and dark themes.
- Include representative short and long content, dense developer output, and realistic conversation states.
- Demonstrate responsive behavior at phone and wider-window sizes.
- Make controls behave consistently with the functional specification. Clearly label any interaction that is only simulated.
- Never imply that a mocked terminal executes commands, a mocked agent calls a real model, or a mock file operation changes a real workspace.
- Include a component reference area showing the approved system and its states.

### 31.9 Design review and acceptance criteria

The redesign is ready for engineering handoff only when:

- All screens listed in Section 31.6 have been designed, including meaningful empty, loading, error, and destructive states.
- The visual system is documented and consistently applied.
- Light and dark themes are both complete and readable.
- Phone and wide-window layouts have been reviewed.
- Navigation and interactions follow the locked product behavior in this specification.
- No important action is hidden behind hover or ambiguous iconography.
- Developer-heavy surfaces remain readable and appropriately dense.
- Motion is purposeful, reduced-motion aware, and appropriate for lower-end devices.
- The prototype does not misrepresent simulated behavior as working runtime functionality.
- The design has been checked as one complete product, not merely as a set of individually polished screens.

### 31.10 Redesign workflow

Work in this order:

1. Audit the current prototype and existing product specification; record gaps without changing locked behavior.
2. Establish and review the visual identity and design tokens.
3. Specify and review the reusable component system.
4. Redesign every screen and its important states using those components.
5. Connect the screens into a navigable responsive prototype.
6. Review the complete experience for consistency, accessibility, performance, and implementation feasibility.
7. Produce engineering handoff notes that distinguish approved design, required behavior, and runtime-dependent capabilities.

Do not declare the redesign complete after polishing Home or Agent Entry alone.
