# Replacing third-party React components in Cotoami Desktop

**Status** — In progress. Cotoami has replaced five of six libraries,
`react-dropzone`, `react-flip-toolkit`, `react-easy-crop`, `simplebar-react`
and `react-select`.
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
| 5 | `react-select` | [SelectCotonoma][cotonoma] | Medium to high | Implemented |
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

[SelectCotonoma][cotonoma] replaces `react-select` 5.10.2 and its Scala.js
facade. All three callers supply the selected value, including an explicit
empty selection. Supplying a query callback enables search.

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

#### Implementation decisions

- The callers own permissions, history, candidate generation and side
  effects. Display results in backend order after the creation choices.
  The old second substring filter matched internal IDs as well as labels
  and could hide backend matches.
- Each search carries a unique request object. Both callers discard stale
  successes and failures, including A → B → A and responses after clearing.
  Repost now indicates loading. Previous results disappear while loading.
- The field updates its text immediately while the app processes messages.
  Selection resets the query in the caller. Blur and Escape dismiss the
  menu and reset the query without changing the selection.
- Existing options use Cotonoma IDs. New ones use the name and typed target
  node ID. The selected label remains available outside the results. Keyboard
  navigation skips disabled options and preserves the highlight by key.
- The menu uses a manual popover where supported and fixed positioning
  otherwise. Scroll and resize listeners run only while open. The
  [styles][select-css] share label layout between the field and menu.

#### Verification

[SelectCotonomaSpec][select-test] covers navigation, stale searches, disabled
destinations, composition events, clearing and dismissal. A headless Chrome
smoke test in a clipped dialog also checked popover placement, scrolling to
the last option, selection, clearing, Japanese text input and blur.

On the same machine, Vite reported a reduction in the main JavaScript
chunk from 5,477.07 to 5,390.09 kB (1,538.61 to 1,509.36 kB gzip).
Interaction timings in the desktop WebView remain unmeasured.

In the WebView, verify pointer selection despite blur, outside dismissal,
arrow navigation, Home/End, Page Up/Down, Enter, Escape, Tab (currently
selects a focused option when applicable) and clearing via the clear button
or Backspace/Delete on empty input. Enter during Japanese IME composition
must not select or submit. Verify focus and screen-reader announcements
using the ARIA combobox pattern, including disabled and loading states.
Scroll the highlight into view and check menu clipping in both placement
modes. Check long input and caret visibility.

### 6. Markdown rendering

#### Current callers

[PartsCoto.sectionTextContent][content] is the only production caller of
[Markdown][markdown] (`react-markdown` 9.0.3). It renders optional text inside
`section.text-content`. Preserve an empty section for absent content and
avoid an extra wrapper because [existing styles][markdown-css] depend on
the generated elements. Keep parsing inside the mounted view so collapsed
details remain lazy.

| Path | Destination for a plain click on an absolute HTTP(S) URL |
| --- | --- |
| Ordinary Coto in `divContent`, including expanded details | Dispatch `PaneStock.Msg.OpenBrowser` |
| Ordinary Coto in `divContentPreview` or `divWaitingPostContent` | Call `openUrlInBrowser` |
| Cotonoma descriptions, including those in `divContent`, pins and node profiles | Call `openUrlInBrowser` |
| [Editor preview][editor-preview] | Call `openUrlInBrowser` |

The fallback passes the current locale, database folder, focused node and
Cotonoma IDs and theme. Keep routing in PartsCoto. Attached media, summary
generation (`Coto.stripMarkdown`) and HTML import (`WebClipMarkdown`) are
separate paths.

#### Replacement boundary

Keep the existing plugins. Replace the React-specific conversion with a
Scala.js traversal of the HTML abstract syntax tree (HAST). The production
API only needs source text, dark mode and a URL callback. Arbitrary plugin
lists and component overrides are only needed by the current test harness.

```text
remark-parse → remark-breaks → remark-gfm → remark-rehype
  → rehype-external-links → rehype-highlight → filtered HAST → view
```

Extend the [unified facade][processor] with `parse` and `runSync` to obtain
the tree without serializing HTML. Use the existing `Remark.remark()` parser
or import `remark-parse` directly. Declare `remark-rehype` and any other
direct imports in the [manifest][package] before removing transitive
dependencies. Keep React nodes and events out of the parser.

#### Behavior to preserve and test

- **Text and structure.** Preserve CommonMark paragraphs, headings, emphasis,
  strong text, quotes, thematic breaks, nested lists, ordered list starts,
  links, images, escapes and code whitespace. A soft line break becomes
  `<br>`. Test GFM autolinks, strikethrough, aligned tables, disabled task
  checkboxes in both states and footnotes. Convert HAST properties to the
  expected DOM representation, including class lists, cell alignment as
  `text-align`, boolean attributes, image alt text and titles.
- **Untrusted input.** Keep raw HTML as literal text through
  `remark-rehype` (`allowDangerousHtml: true` retains raw nodes), then render
  raw nodes as text. Never inject HTML. Map only expected elements and
  properties. Apply the current URL transform after plugins, before creating
  DOM attributes or callbacks. Allow HTTP(S), IRC(S), mailto and XMPP
  case-insensitively, plus references without a scheme. A colon after
  `/`, `?` or `#` does not introduce a scheme. Test mixed-case
  `javascript:`, `data:` and `file:` on links and images. Blocked URLs
  become empty strings in the tree. React omits the empty image source.
- **Links.** Preserve formatted children, `href`, `title`, `target` and
  `rel`. External HTTP(S) and protocol-relative links get `target="_blank"`
  and `rel="nofollow"`. Intercept only button 0 with no Meta, Ctrl, Shift
  or Alt, no prior default prevention and a URL accepted by
  `tauri.isSupportedBrowserUrl`. Prevent default and stop propagation only
  then. Leave other events alone, including clicks on protocol-relative
  URLs, fragments, relative paths and mailto links.
- **Code.** Keep inline code separate from blocks. Use `lowlight.all` with
  detection off and `mermaid` excluded. Preserve `pre > code`, language
  classes, highlighted token spans and trailing newlines. Test known,
  unknown and unspecified languages. Unknown languages retain plain text
  even when the plugin adds the `hljs` class.
- **Mermaid.** For a `pre` whose first child is `code` with the exact class
  token `language-mermaid`, concatenate its text and strip one final LF.
  Pass that source and dark mode to the existing `MermaidDiagram`. Keep
  component identity and keys stable across theme changes. Verify an open
  viewer stays open and the diagram updates.

**Known limitation.** The current anchor override drops footnote reference
IDs and accessibility attributes. The generated backlink therefore has no
target. Treat restoring those attributes as a deliberate change and test
for duplicate IDs across multiple Cotos.

#### Verification and optional caching

[ReactInteropSpec][markdown-test] checks Mermaid versus ordinary code and
custom link children with empty plugin lists. Add fixtures using the full
production pipeline before switching implementations. Compare rendered
DOM and exercise both routing paths in mounted tests. Check theme changes,
editing and folding in the desktop WebView.

Measure parsing time before adding a cache. If justified, bound it by
memory usage, key immutable trees by source and plugin settings and resolve
theme and callbacks at render time. Measure hit rate and retained memory
and verify edits never display stale content.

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
[select-test]: ../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/SelectCotonomaSpec.scala
[select-css]: ../../cotoami_desktop/ui/assets/css/app/_cotonoma.scss
[markdown-css]: ../../cotoami_desktop/ui/assets/css/app/_coto-html.scss
[editor-preview]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/EditorCoto.scala
[processor]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/libs/unified/package.scala
[markdown-test]: ../../cotoami_desktop/ui/src/test/scala/marubinotto/components/ReactInteropSpec.scala
