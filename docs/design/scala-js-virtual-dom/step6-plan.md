# Step 6 work order — Browser input, layout and delayed initialization

Execute **Step 6 only** in the cotoami-remake checkout. Design, implement,
test, document and commit the changes locally on `scala-js-virtual-dom`.
Keep the single migration PR. Do not push or start Step 7.

## Start here

1. Check the working tree and recent commits. Step 5 ended clean at
   `c773345c`. Preserve subsequent work, including this plan.
2. Read the [overall design](../scala-js-virtual-dom.md), especially draft
   ownership, effects, typed references, event listeners, measurement
   and steps 5–8. Read the [Step 5 record](step5.md), [Step 4 record](step4.md),
   [Step 3 record](step3.md), [Step 2 decisions](step2.md),
   [Step 1 record](step1.md), [React baseline](react-baseline.md),
   [WebView checks](webview-checks.md) and [performance protocol](performance-checks.md).
3. Inspect the implementations and tests below. Briefly explain the
   alternatives, trade-offs and implementation order in Japanese, then
   proceed autonomously. Use Japanese for user communications and English
   for code comments, documentation and verification records.
4. Create `docs/design/scala-js-virtual-dom/step6.md` as the execution
   record. Keep this plan separate. Record decisions, rejected alternatives,
   traces, commands, limitations and open questions as work progresses.
   Revise the overall design where evidence warrants it.

Work directly in `cotoami_desktop/ui`. Keep all migration artifacts in
this repository. Do not inspect, modify, synchronize with or depend on
`../scalafui`. Porting shared changes there is separate work.

## Goal and boundaries

Find out where the eager renderer and element-bound controllers suffice
for browser interactions. Use small examples of SelectCotonoma,
MarkdownEditor, Masonry, Flipper and MapLibre. For each, identify who
owns each value, DOM write and resource, when it can change and how to
reject work from a previous lifetime. Reproduce the interaction in an
attached, sized WKWebView before extending renderer capabilities.

- Start with a failing test or measured discrepancy. Try browser defaults,
  pure Scala transitions and test-owned adapters first. Keep an API change
  only if a concrete case needs it. A documented decision to keep the
  existing renderer or defer an unsupported behavior is a valid outcome.
- Preserve existing root callers and the independent eager renderer. No
  React, fui, application or widget imports in `marubinotto.vdom`. Keep the
  examples, queue driver, fakes and removable React host in tests. Prefer
  small, passing local commits.
- **Leave production fui Program and Runtime unchanged through Step 7.**
  Do not migrate production widgets, change EditorCoto or repair unrelated
  React issues. Keep the React path available as a control. No production
  instrumentation, new convenience dependencies or full Desktop benchmarks.
- Keep shared decisions, drafts that affect other views, search, validation
  and persistence in application transitions. Model one-off application
  work with Cmd and streams with Sub. Use the test driver to simulate
  delivery. Controllers own browser resources, immediate input guards,
  geometry and gestures. Give them no render handle. Use Local.Kind only
  for independent declarative presentation choices.
- No general scheduler, frame batching, Hook slots, effect watchers,
  Context registry, public component lifecycle or lazy reuse. Leave the
  Timeline comparison and skipped parents to Step 7, runtime integration,
  error routing and shutdown guarantees to Step 8.

## Source map

Paths below are relative to [Desktop UI](../../../cotoami_desktop/ui).
Scala package paths start under `src/main/scala` or `src/test/scala`.

| Purpose | Inspect |
| --- | --- |
| Renderer | `marubinotto/vdom/{VNode,Root,Controller}.scala`, especially live form writes, event slots, range moves, Local targets, validation, resolve, finish, step and dispose |
| Tests and driver | `marubinotto/vdom/{Environment,RootSpec,EditSpec,ControllerSpec,PartsSpec,LocalSpec,LocalPartsSpec,DispatchSpec,DisclosureSpec,BrowserProbe}.scala`, `marubinotto/examples/{Driver,Widgets,WidgetProbe,Presentation,PresentationProbe,Viewer,ViewerProbe}.scala` |
| React control and host | `marubinotto/react/{Bridge,BridgeSpec,BridgeProbe,PresentationSpec,ReactSpec}.scala`, `marubinotto/components/ReactInteropSpec.scala` |
| Search and drafts | `cotoami/subparts/{SelectCotonoma,EditorCoto,SelectCotonomaSpec,EditorImeSpec,DraftExperimentSpec}.scala`, Browser and Repost callers, Timeline search and the current fui debounce implementation |
| Editor | `marubinotto/components/MarkdownEditor.scala`, `assets/css/components/_MarkdownEditor.scss`, [IME trace](ime-trace.js) |
| Layout and motion | `marubinotto/components/{Masonry,Flipper,ListAnimator}.scala`, `cotoami/subparts/pins/MasonryLayout.scala` and callers supplying flip keys and item IDs |
| Map | `marubinotto/components/MapLibre.scala`, `marubinotto/libs/geomap/maplibre/`, PMTiles registration, Action triggers, `assets/js/maplibre.js` and `assets/css/components/_MapLibre.scss` |
| Browser and build | `src/test/js/{widget-probe.sh,webview-checks.js}`, `src/test/swift/BrowserProbe.swift`, `build.sbt`, `package.json` and Vite configuration |

## Evidence to preserve

Step 5 passed 178 Scala tests in 34 suites, 16 JavaScript tests, the normal
build and four optimized WKWebView entries. Carry forward these constraints.

- Keyed occurrences follow siblings by key, unkeyed ones by absolute slot,
  then kinds must agree. Groups and local boundaries use two anchors.
  Rotating intervening siblings preserved focus and selection 1..3 in
  WebKit. The existing controlled input probe deliberately resynchronizes
  a synthetic pre-edit to `abcd`. It demonstrates the conflict to resolve
  for an opted-in editor. Preserve ordinary controlled-field behavior.
- Local.Kind initializes per mount, refreshes the view on parent patches,
  skips equal local values and rejects dead targets before evaluation.
  A key alone cannot protect against stale callbacks on a retained host.
  Guard replaced parts, revisions, requests and resources separately.
- Root commits are synchronous and reject same-root reentry. Dispose
  descendants first while attached. Resolve parts after writes, then
  mount or update in final left-to-right postorder. A local commit can
  rebuild all part maps, then finish its branch and notify ancestors.
  Unrelated controllers retain registrations without lifecycle replay.
  A changed sibling can still move an unrelated element on screen.
- The test FIFO offers synchronously and drains explicitly outside handlers,
  React flush and commits. A local step does no application view, command
  or subscription work. Accepted application messages survive disposal.
  Record the difference between enqueue, delivery and browser paint.
  Actual IO offer order remains open.
- Step 2 kept production drafts local. Its test-only debounce uses owner
  and revision. Twenty edits produced twenty model changes for one
  publication. Synthetic J7 submitted pre-edit text and D4 lost a saved
  offset in React. Keep both findings visible. Neither defines desired
  behavior for the examples.

## Implementation sequence

### 1. Establish the input contract and browser controls

Prioritize [native Japanese IME J1–J7](webview-checks.md#japanese-input)
on the original React build before judging editor changes. Follow the
disposable fixture and trace instructions. Record OS, input source,
build, field, actual update trigger and persisted result where relevant.
If physical interaction is unavailable, mark each unverified case and
continue with independent automated work. Never equate dispatched events,
a timer or an offscreen WebView with OS candidate selection.

Reproduce the current live-value overwrite on input and textarea. Compare
an ordinary controlled field, a controller-owned live value with explicit
model acknowledgements and, only if needed, a narrow form adapter. Avoid
two writers to the same property. An unconditional renderer assignment
followed by a controller repair may already have destroyed composition.
Count actual setter calls and selection writes, including transient ones.

Write a transition table distinguishing the live text, last accepted
model revision, pending edits, composition session, external replacement
and editor visit. Drive the queue one delivery at a time where necessary.
Specify cancellation, blur and reset precedence, including a deliberate
reset to the same model string. Show why comparing text alone is
insufficient. Test both root and local commits, then the next root render.

| Situation | Required observation |
| --- | --- |
| Two edits before acknowledgement, intervening unrelated render | Older input cannot overwrite newer text or move the caret. A matching acknowledgement makes no redundant write. |
| Pre-edit, candidate navigation, confirmation and cancellation | Preserve the live field, focus and selection. No app selection, newline, submission or search from pre-edit. Publish a confirmed edit once. |
| Final input before or after compositionend, Enter in the same turn | Cover isComposing, keyCode 229 and the synchronous guard. Suppress app shortcuts without blocking native conversion. Release the guard for a later deliberate action. |
| Restart, blur, explicit reset or replacement with a timer pending | Cancel or invalidate old work. Apply the chosen reset once. A later edit or visit cannot inherit a stale guard or selection. |
| Keyed move, removal, same-key reopen and independent roots | Retain a moved field. Reject old deliveries even after key reuse. Verify registrations and timers return to zero. |

Trace native delivery, synchronous preventDefault and stopPropagation,
enqueue, transition, acknowledgement, DOM writes and subsequent events.
Keep IME-sensitive decisions that must happen during delivery out of a
deferred queue. Do not infer application request counts from DOM events.

### 2. Exercise SelectCotonoma and MarkdownEditor

**SelectCotonoma.** Use two fields and a clickable enclosing row. Track
live text, the query processed by the model and the request that produced
the displayed options. Drive A to B to A, delayed successes and failures,
clear, dismiss, reopen and unmount. Deliver an older result both before
and after a newer one. Hide or disable stale choices immediately, including
the interval before queue delivery. Try pointer, Enter and Tab selection
during that interval. Reject stale application messages at delivery too.

Exercise empty, disabled, selected, new-name and reordered options.
Check arrow wrapping, Home, End, PageUp, PageDown, Escape, Tab, Enter
and clear against the current Menu rules. Keep native focus on the field,
use unique IDs and verify accessible name, expanded state, controls and
active descendant after each relevant commit. Reveal the active row
inside the menu without scrolling the surrounding dialog unexpectedly.

Measure placement above and below the anchor, including a scrolling
ancestor, a dialog, viewport resize and a local sibling change that moves
the anchor without resizing it. Exercise the top layer where supported.
Record which events or explicit invalidations reposition the popup.
Replace the anchor or list while open. Check capture listener removal,
old callbacks, current event destinations and teardown.

**MarkdownEditor.** Use textarea, highlighted text, line numbers, surface
and measurement layer with representative production CSS. Keep parsing
and editing examples small. Test list continuation on Enter and indent
or outdent on Tab alongside IME confirmation and Cmd/Ctrl+Enter. Apply a
pending selection only when the corresponding edit reaches the live
textarea. Supersede it with another edit, a user selection, blur, reset
and a new visit. Include Japanese text, a surrogate pair and a range.

Measure narrow and wide wrapping, fractional line heights, long lines,
empty and trailing lines, resize and a hidden surface becoming visible.
Compare line boundaries and gutter alignment at top, middle and bottom.
Check horizontal scroll and the current ratio-based vertical mirroring
when scroll ranges differ or vanish. Record CSS pixel error and tolerance.
Keep the textarea as the scrolling surface. Verify cleanup of measurement
nodes, observers, timers and stale pending selection.

Replay the Step 2 owner/revision debounce with a 300 ms pause, a newer
edit before delivery, blur and submit. Count edits, model changes, queued
publications and submissions separately. Compare the synchronous React
control with delayed fixture delivery. Do not move production drafts.

### 3. Prove Masonry convergence and style ownership

Start with the current shortest-column calculation and an independent
expected layout for a small keyed list. Cover empty, one column, ties,
different gutters, fractional widths near a column threshold and a
zero-width host becoming visible. Include prepend, reorder, removal,
content replacement and an image whose intrinsic size arrives later.

Let the renderer own item identity, order, content and one unrelated
style. Let the controller own item widths, positions and container height.
Read available width, write changed widths, measure resulting heights,
compute positions, then write changed positions and height. Compare
with the existing React measurement cycle. Avoid alternating reads and
writes per item. Patch and remove the unrelated style while preserving
controller writes. Release owned styles on controller replacement.

Use real ResizeObserver and a deterministic local image. Trigger resize,
image load and local expansion between commits. Verify no overlap, correct
gutters and final extent. Define a bounded settling criterion and report
frames, observer deliveries, geometry reads and style writes to stability.
An unchanged repeat must stop writing. Fail on feedback loops, observer
errors or timeout. Deliver stale notifications after removal and prove
that a second layout and unrelated roots remain independent.

### 4. Decide whether Flipper needs a pre-mutation read

Compare React's getSnapshotBeforeUpdate and ListAnimator with a retained
post-commit snapshot. In the fixture take an independent measurement just
before the mutation as a control. Record list-relative rectangles, item
identity, flip key, in-flight displacement, cancellation, final rectangles
and the first visible position. Compare deltas in CSS pixels.

- Prepend once and rapidly, reorder, delete, replace an element with the
  same flip ID and patch with the same flip key. Distinguish new, removed,
  retained and intentionally replaced items. Preserve focus and selection.
- Change geometry **between** commits via image load, width change or
  wrapping. Scroll an ancestor without changing relative positions.
  Trigger a local change inside the list and one outside it. Include a
  sibling mutated earlier in the same root commit.
- Interrupt an animation mid-flight. Read the displayed position before
  cancelling, measure the final layout without residual transforms and
  start animations after the last read. Verify reduced motion, absent
  Web Animations support, finish, cancellation and unmount.

If retained geometry is stale, compare explicit invalidation and a
test-only pre-write measurement. A read during patch may already follow
sibling mutations. Define the earliest required point for root and local
commits, eligible controllers, cost on untouched trees and failure behavior.
Only propose a narrow renderer change for a demonstrated gap. Document
whether to keep, narrow or defer it. Preserve ordinary postorder updates
and never run application work from a measurement.

### 5. Exercise MapLibre initialization and replacement

Use a controllable map factory with an operation log. Separate delayed
construction, instance creation, readiness, failure and removal. Reuse
the example under the removable host. Where feasible exercise the existing
MapLibre library in WKWebView with a local empty style and no remote tiles,
tokens or services. Record WebGL availability and distinguish library
results from fake behavior. Keep global protocol registration separate
from per-instance resources.

Give the map exclusive ownership of an empty host's descendants. Keep
declarative labels and controls outside it. Trace persistent camera,
bounds, marker definitions, focus and current callbacks separately from
requests to recreate, apply center/zoom, fit bounds, refresh or update a
marker and close popups. Define precedence, replay and supersession for
requests received before readiness. An unrelated render must not repeat
a consumed request or undo manual pan and zoom.

Change inputs and callbacks while waiting. Replace the instance on the
same host, replace the host with the same logical ID and remove the React
host before completion. Complete old and new attempts in both orders,
including a failure and retry. Also remove during setup, while a popup
timer is pending and after a map event is enqueued. Verify current inputs
win, obsolete instances are released exactly once and late work cannot
clear the replacement. Count live maps, markers, popups, listeners,
timers and owned nodes after repeated teardown. Check two concurrent maps.

## Verification and evidence

Use serial ScalaTest with jsdom for deterministic transitions, retained
identity, call order, fake geometry and resource accounting. Restore
globals, patched prototypes, clocks, fakes and roots on failure. Preserve
Steps 3–5 tests. Add a deterministic interleaving trace covering both
root and local commits, replacement, stale delivery and teardown.

From `cotoami_desktop/ui` with diagnostic flags unset, run focused suites
during development and the following before completion:

```sh
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
```

Use fresh sbt processes when changing source sets. Record retries. Check
the tracked `dist/.gitignore` before and after Vite and preserve prior
work. Keep the ordinary bundle separate from optimized probes.

1. Replay the [Step 3 optimized probe](step3.md#optimized-standalone-probe)
   and [Step 5 entries](step5.md#verification). Preserve the three-span
   mutation counts of 0 unchanged, 1 prepend, 1 text edit, 1 deletion,
   2 rotation and 4 reversal. Investigate regressions. Keep the focused
   move at 1..3, drag size 90 and final offsets 91/17/91.
2. Extend the probes or add dedicated fullLinkJS entries for all five
   examples. Include fixture sources explicitly. Keep a React-free run
   and exercise real React commits, callback-only changes, host key
   replacement, conditional removal and remount. Record exact commands.
3. Use attached, sized WKWebView cases for actual layout, selection,
   scrolling, image load, observers and animation. Wait for observable
   signals with bounded timeouts and useful stage diagnostics. Separate
   measured geometry from fake readings, synthetic input from physical
   input and application offers from completed effects. Do not infer
   latency from jsdom or a mutation count.
4. Record browser versions, dimensions, CSS, stimuli, expected and observed
   traces, tolerances, active resources and unverified cases. Use a
   disposable Desktop fixture for the native baseline or a concrete
   question the isolated probes cannot answer. Preserve user data.

## Completion checklist and report

- [ ] Compare ordinary and composition-aware value ownership. Verify
      delayed acknowledgement, external reset, caret, visit and guard rules.
- [ ] Reject stale search choices, preserve keyboard behavior and measure
      popup placement, wrapped lines, gutter and scroll alignment.
- [ ] Demonstrate convergent Masonry layout and independent style ownership.
- [ ] Compare retained and pre-mutation Flipper geometry and decide whether
      an additional read phase is justified.
- [ ] Verify latest MapLibre inputs, request semantics, replacement during
      initialization, late callbacks and balanced cleanup.
- [ ] Run existing and new suites, normal build and optimized probes.
      Distinguish physical IME, WKWebView, jsdom and simulated results.
- [ ] Record decisions and remaining risks in the separate Step 6 record.
      Review the diff, commits and working tree. Preserve unrelated work.
      Confirm production Program, Runtime and React paths remain unchanged.

Report in Japanese with the ownership and API decisions, input and
measurement traces, example outcomes, verification results, remaining
risks, document paths and local commits. Identify any unmet requirement
explicitly. Stop after Step 6. Do not push.
