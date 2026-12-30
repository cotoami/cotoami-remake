# Replacing third-party React components in Cotoami Desktop

**Status** — In progress. Cotoami has replaced four of six libraries,
`react-dropzone`, `react-flip-toolkit`, `react-easy-crop` and `simplebar-react`.
Automated tests pass. Manual checks in the desktop WebView and performance
measurements are pending.

React and React DOM remain the renderer. Each migration can ship independently
so the team can reassess the remaining work after each step.

The goal is to make component behavior reusable across renderers. This work
can proceed independently of the [Scala.js virtual DOM proposal](scala-js-virtual-dom.md).
Even if Cotoami keeps React, isolating file handling, geometry, selection and
Markdown processing makes those behaviors easier to test. Each replacement
also transfers responsibility for accessibility, browser compatibility and
bug fixes to Cotoami. Evaluate that trade-off for each component.

## Where React should remain

Keep the existing HTML DSL and component entry points where practical. Move
behavior out of the React adapters as each component changes.

| Layer | Responsibilities | Example |
| --- | --- | --- |
| Scala model and update functions | Represent state and compute transitions without a browser | Convert a crop rectangle to source pixels |
| Browser integration | Own DOM measurements, native listeners and animations | Measure keyed elements and cancel active animations |
| React adapter | Render the view, attach refs and coordinate effects and cleanup | Connect a mounted scroll container to its controller |

Keep React nodes, synthetic events and hooks inside the adapter. Pass ordinary
Scala values or native DOM types across the boundary. Replace library-specific
callback metadata with the actions callers actually use. For example, a file
picker can report a DOM `File` without exposing dropzone options to its caller.

For each mounted controller, specify when it reads the DOM, when it applies
updates and how it releases resources. A future renderer will need to provide
those lifecycle guarantees. Removing the packages alone leaves dependencies
on hooks, context, refs and React nodes in the view layer.

## Migration status and suggested order

| Step | Package | Component | Estimated effort | Status |
| --- | --- | --- | --- | --- |
| 1 | `react-dropzone` | [InputFile][file] | Low | Implemented |
| 2 | `react-flip-toolkit` | [Flipper and Flipped][flip] | Low to medium | Implemented |
| 3 | `react-easy-crop` | [FixedAspectCrop][crop] | Medium | Implemented |
| 4 | `simplebar-react` | [ScrollArea][scroll] | Medium | Implemented |
| 5 | `react-select` | [Select][select] | Medium to high | Proposed |
| 6 | `react-markdown` | [Markdown][markdown] | High | Proposed |

### 1. File input

[InputFile][file] now uses a labeled native `<input type="file">` covering
the drop area. The browser handles click and keyboard activation. Both the
Coto editor and the node icon dialog accept one image, so callers no longer
pass a dropzone configuration. The Scala.js facade and the `react-dropzone`
package have been removed.

The picker and drop handlers share a check that accepts exactly one file
whose reported MIME type starts with `image/`. Clearing the picker after
each selection lets users choose the same file again. React state controls
the drag highlight. While the component is mounted, document-level listeners
prevent a file dropped outside the target from navigating the WebView away
from Cotoami. The effect removes both listeners on unmount.

**Verification** — All 183 UI tests passed and Sass compiled successfully.
The new tests cover picker and drop events, rejection of non-images and
multiple files, and clearing the drag highlight. Manual checks in both
desktop views are still pending for keyboard activation, cancellation,
reselecting the same file and dragging across the target boundary.

### 2. List animations

[SectionTimeline][timeline], [PartsIto][ito] and [ModalSelection][selection]
use [Flipper and Flipped][flip] with the same keys and DOM structure as before.
When the list's `flipKey` changes, React's `getSnapshotBeforeUpdate` captures
the visible positions of direct children marked with a `flipId`. After the
commit, `componentDidUpdate` passes that snapshot to [ListAnimator][animator].

The animator cancels previous motion, measures all final positions relative
to the list and matches surviving children by ID. This excludes scrolling of
the surrounding pane and lets interrupted moves resume from the displayed
position. The Web Animations API translates each moved item into place over
250 ms with ease-out timing. Only position changes animate. Reduced motion
or missing Web Animations support leaves the new layout in place immediately.
Finished animations are released and unmount cancels outstanding animations.

**Verification** — All 184 UI tests passed. The production build reduced
total minified JavaScript from 9,485,605 to 9,464,211 bytes before compression.
The mounted React test uses simulated geometry and
animations in jsdom to cover insertion, removal, reordering, scrolling,
interruption, reduced motion and unmount. Check the timing and scrolling
in the desktop WebViews on a representative dataset.

### 3. Fixed-aspect image cropping

[ModalNodeIcon][icon] uses [FixedAspectCrop][crop] for square icons.
[SquareCrop][square] starts with the largest centered square and keeps the
selection inside the source image. The preview uses percentages derived from
the same integer pixel rectangle as Canvas, so resizing the frame preserves
the selection.

The frame captures one pointer at a time. Releasing it commits the selection.
Cancellation or unexpected capture loss restores the previous selection.
Arrow keys move the image by one source pixel, or ten with Shift. A native
range input adjusts zoom from 100% to 300%. The dialog now encodes the
selected area once when the user presses OK, avoiding races between exports.

**Verification** — All 188 UI tests passed. A standalone browser check in
Chromium and WebKit compared the exported pixels with the source region
calculated from the rendered frame and image bounds. They matched after
zoom, resize, drag, cancellation and keyboard movement. The production
build reduced minified JavaScript by 16,985 bytes and added 675 bytes of
CSS before compression. Saving through the desktop backend remains untested.

### 4. Scroll containers

[ScrollArea][scroll] uses Scala.js and CSS to draw overlay scrollbars
consistently across operating systems. A focusable viewport with
`overflow: auto` and hidden native scrollbars handles wheel, trackpad,
touch and keyboard scrolling. Its ref still supports position restoration,
bottom detection and requests to scroll to the top or right.

Each axis maps the scroll range to the space the thumb can travel.
Dragging with pointer capture and clicking the track use the inverse
mapping. Scroll events update thumb transforms directly. A `ResizeObserver`
watches the viewport and content. A `MutationObserver` also detects added
or removed columns that change the scroll width of a fixed-size container.

With `autoHide` enabled by default, entering the area or scrolling reveals
the bars immediately at 50% opacity. Moving within the content does not
restart the timer. After 175 ms of inactivity, CSS waits another 500 ms
then fades the bars out linearly over 200 ms, matching SimpleBar’s timing.
Hovering over a track keeps its bar visible and dragging
keeps both visible. With `autoHide` disabled, bars stay visible on scrollable
axes. The outer horizontal viewport in the pins column layout leaves vertical
scrolling to the nested areas.

**Verification** — All 191 UI tests passed. The production build reduced
minified JavaScript by 23,620 bytes and CSS by 2,102 bytes before compression.
A standalone check in Chromium and WebKit covered restoration, keyboard
scrolling, hover previews, re-entry during fade-out, track clicks, dragging
on both axes, bottom detection, resizing and dynamically added content.
Check the timeline, panes and modals in desktop WebViews, including
pagination and scrolling to the right as content arrives asynchronously.

### 5. Searchable Cotonoma selection

All production uses of `react-select` 5.10.2 go through [Select][select] and
[SelectCotonoma][cotonoma]. Replace them with one Cotonoma-specific single
select with searchable and fixed-list modes. All three callers supply the
selected value, even when empty. None supplies `inputValue` or `defaultValue`.

#### Current callers

| Caller | Candidates | Selection and presentation |
| --- | --- | --- |
| [Browser timeline][browser-select] | Blank query shows up to 10 recent Cotonomas. Otherwise search without a node restriction. Offer creation on the current node if it has a root. | Show the pending new option or the focused Cotonoma. Selecting an existing one navigates immediately. Clearing removes focus from the Cotonoma. A separate button confirms creation. |
| [Repost modal][repost] | Blank query shows no candidates. Search only target nodes and offer creation per target node. Disable destinations already posted to. | Autofocus, show root marks and allow clearing. Selection stages a destination. The Repost button performs creation if needed and reposts. |
| [Subcoto form][subcoto] | Fixed list of existing destinations. Disable those lacking posting or Ito editing permission. Initially select the first enabled destination, if any. | Open above the field, mark the current Cotonoma and allow neither typing nor clearing. Selection updates the posting destination. |

Both search callers use automatic menu placement, allow clearing and show a
localized prompt when no candidates are available. They prepend new options
only for nodes without an exact name match in the results. Selecting a new
option must never create a Cotonoma by itself.

#### Replacement contract

- Keep candidate generation, permissions, history, requests and side effects
  in the callers. Accept ordered options, an optional selection, loading state,
  placeholder and empty text. Emit query changes and selection changes
  (including `None`). No caller needs the JavaScript action metadata beyond
  distinguishing edits from input resets.
- Identify existing options by Cotonoma ID and new ones by name and target
  node ID. Render the same node icon, name, optional marks and localized
  creation prefix in the menu and selected field. Keep the selection visible
  even when absent from the current results. Show disabled rows but prevent
  activation by any input method.
- Keep query text, selection, highlighted option, menu visibility and loading
  independent. Synchronize input resets on selection, menu close and blur with
  the caller. Dismissing the menu must preserve the selection. Reconcile the
  highlight when results change. Distinguish loading from an empty result.
- Check filtering before removing the library. Its default substring filter
  also runs on backend results, matching the combined label and value with
  trimming and case and accent folding. This includes internal IDs. Decide
  explicitly whether backend results alone should determine visibility.
- Fix two gaps in Repost when integrating search. It currently resets
  `optionsLoading` without setting it to true and accepts stale responses.
  The browser checks the query. Test both callers with reversed responses,
  clearing during a request and repeated queries (A → B → A). Use request
  identity to ensure only the latest success or failure updates the field.

#### Acceptance checks

Test state transitions separately from DOM behavior. [ReactInteropSpec][select-test]
checks label rendering, clearing and JS encoding. Replace encoding assertions
with selection and reset tests, including duplicate names across nodes and
all-disabled lists.

In the WebView, verify pointer selection despite blur, outside dismissal,
arrow navigation, Home/End, Page Up/Down, Enter, Escape, Tab (currently
selects a focused option when applicable) and clearing via the clear button
or Backspace/Delete on empty input. Enter during Japanese IME composition
must not select or submit. Verify focus and screen-reader announcements
using the ARIA combobox pattern, including disabled and loading states.
Scroll the highlight into view and check menu clipping in both placement
modes. Revisit [Pico input overrides][select-css] and check long input and
caret visibility after removing library-specific markup.

### 6. Markdown rendering

Keep the existing remark and rehype plugins where possible. Replace the
React-specific conversion step with a Scala.js traversal of the HTML abstract
syntax tree (HAST). Keep the parser independent of the HTML DSL so a future
renderer can consume the same tree.

```text
Markdown source → remark → rehype → HAST → Scala.js view → React
```

[PartsCoto][content] configures line breaks, GitHub Flavored Markdown,
external links, syntax highlighting and custom link handling. [Markdown][markdown]
also recognizes Mermaid code blocks and keeps viewers mounted across theme
changes. Build regression fixtures for each behavior, including plain and
modified clicks on links. Explicitly preserve URL filtering and the handling
of untrusted HTML and attributes before rendering user content.

A separate parsing stage makes caching possible. Key a bounded cache by
source and all settings affecting the tree, including plugin configuration.
Treat cached trees as immutable. Resolve theme, click handlers and other
view-specific values during rendering. Verify that editing a Coto invalidates
its entry and that changing the theme updates Mermaid without closing an open
viewer. Measure parsing time, cache hits and retained memory before adopting
the cache.

## How to decide whether to proceed

Before each remaining change, record release bundle size and representative
interaction timings on a fixed dataset and WebView. Capture the existing
behavior of each component before replacing it. Use one pull request per
library so regressions and changes in bundle size can be attributed to a
specific replacement.

For each step, run pure Scala tests for state transitions and browser tests
for DOM behavior. Exercise repeated mounting and unmounting to catch leaked
listeners, observers and animations. Remove the old facade, package and unused
styles only after checking all callers. Compare the release build against the
previous one and document any deliberate behavior changes.

If all six migrations succeed, React and React DOM should be the remaining
direct React runtime dependencies in the [UI package manifest][package].
Reassess performance with memoized React views before deciding whether a
custom renderer warrants its maintenance cost.

[file]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/InputFile.scala
[animator]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/ListAnimator.scala
[flip]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/Flipper.scala
[square]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/SquareCrop.scala
[crop]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/FixedAspectCrop.scala
[scroll]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/ScrollArea.scala
[select]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/Select.scala
[markdown]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/Markdown.scala
[timeline]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/SectionTimeline.scala
[ito]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/PartsIto.scala
[selection]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/modals/ModalSelection.scala
[icon]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/modals/ModalNodeIcon.scala
[cotonoma]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/SelectCotonoma.scala
[content]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/PartsCoto.scala
[package]: ../../cotoami_desktop/ui/package.json
[browser-select]: ../../cotoami_desktop/ui/src/main/scala/cotoami/browser/CotonomaSelect.scala
[repost]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/modals/ModalRepost.scala
[subcoto]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/modeless/ModelessSubcoto.scala
[select-test]: ../../cotoami_desktop/ui/src/test/scala/marubinotto/components/ReactInteropSpec.scala
[select-css]: ../../cotoami_desktop/ui/assets/css/app/_cotonoma.scss
