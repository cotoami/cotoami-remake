# Step 6 — Browser interactions

Started clean at bc0884c0 after c773345c. macOS 26.7.1 (25G241).
Physical Japanese input unavailable. J1, J2, J3, J4, J5, J6 and J7
are each unverified across the original fields in [the protocol](webview-checks.md).
No input source, candidate UI, native update trigger or persistence observation.
No Desktop data touched. The React baseline still includes unintended synthetic
J7 submissions and D4's lost 350 px offset.

## Input contract

The Step 3 replay restores abcd over 仮. A repair after this write cannot
recover browser composition. Omit value for the entire editor lifetime.
Keep ordinary controlled fields unchanged. Application owns accepted text,
revision and visit (including a new visit on explicit reset). The element
owns live text, composition, the highest offered edit and the Enter fence.

| Stimulus | Immediate effect | Delivery |
| --- | --- | --- |
| Browser input | Preserve live value, offer increasing revision | Accept newer revision for current visit |
| Parent/local commit | No write for same visit, even with pending input | A matching ack retires pending work |
| Composition | Fence shortcuts, ignore pre-edit, invalidate choices | End compares live text to last offer, duplicate final input is inert |
| Cancel back to original | No edit | No search |
| Blur | Drop fence and abandon unfinished pre-edit | Flush accepted draft |
| Reset or external replacement | New visit cancels old work, restore even if model text repeats | Ignore prior visit |

Text alone cannot distinguish an A to B to A request or a reset to A while B
is pending. Offers are synchronous, delivery is explicit, neither implies paint.

## Initial experiments

Standalone and React flushSync runs use the same Scala descriptions, Local
work queue and element controllers. Browser-specific test ports are JS
so the probes can use prototype descriptors, native events, popovers,
observers and Web Animations directly. The browser script advances application
messages explicitly outside delivery. No production adapter or library change.

- Both ordinary elements returned to abcd. An early reset check failed
  because the fixture mutated the previous props in place. Snapshot the
  visit, don't compare two aliases. Clear is an independent action even
  when no result has arrived.
- At 180 px the first Markdown run measured 1127/943/1127 px for textarea,
  highlight and gutter. Maximum drift was 184 px. Use the textarea's
  clientWidth for **both** mirror and highlight, including scrollbar space.
  At 15 px monospace, line-height 1.55, pre-wrap and break-word, observed
  1127/1127/1127 at 180 and 575/575/575 at 360. Maximum highlight/gutter
  boundary difference over all rows at top/middle/end was 0 px (budget 1).
  This checks layers and overall extent, not glyph positions inside native UI.
- Masonry initially got a WebKit window error ("Script error.") with
  synchronous observer writes. The message doesn't establish the cause.
  Defer only the resize callback's layout to a cancellable animation frame.
  Commit layout remains synchronous. Compare React's integer clientWidth,
  state and measurement-version effects to fractional bounding rect, changed
  widths, one height pass, shortest column (first tie), positions and extent.
  Three consecutive frames with unchanged counters, limit 12 per stimulus,
  no window errors. Initial run across five waits: 25 frames, six deliveries,
  46 geometry reads and 38 changed writes. Independent literal geometry at
  209.75 and 210.5 px around the 210 threshold, gutters 10 then 8, row gap
  6, 0.1 px tolerance. With decoded 60 by 44 SVG and local expansion,
  final tops 0/0/26/50, height 115. Repeat wrote nothing. Color removal
  preserved width. Detaching the controller cleared its styles, a stale
  notification was inert and the other grid stayed 20 px high.
- The retained Flipper rectangle missed 40 px after local expansion and
  another measurement changed 80 px on wrapping. Scrolling and moving the
  whole list did not alter relative positions. At 100 ms into a 250 ms
  ease-out, the displayed offset was -8.58 px. Read the displayed positions
  before cancellation, then all final rectangles, then animate only retained
  DOM identities. First synchronous position tolerance 1 px. No claim about
  the compositor's actual first displayed frame.

## Map ownership

MapSession gives each attempt a separate child inside an empty keyed div.
Only the parent renders the label. The factory owns delayed completion,
the attempt owns the resource and the resource owns listeners, markers,
popup timer and descendants. The current callback is selected at offer.
A queued offer survives disposal. Failure releases the attempt and reports
once. Retry requires a new generation. A stale creation removes its own
resource. Delayed setup callbacks check attempt identity, even on a retained
host. No per-map PMTiles registration.

A new instance takes the latest camera unless fit was requested. Fit wins
over apply-camera in the same batch. Camera and bounds prop changes alone
do not undo manual motion. Markers reconcile on definitions or refresh,
subsuming single-marker updates. Focus follows the latest definition and
close runs last. Increasing nonzero request IDs are consumed per instance,
including replay on recreate. The fake records nine attempts, both orders
of late delivery, two concurrent maps and zero maps, markers, popups,
listeners, timers and connected attempt nodes after removal. MapLibre GL
6.17.0 also loaded an empty v8 style with bundled worker on WebGL 2,
320 by 180 host, jump to [139,35] zoom 4, remove once. No tile service.
Only the fake establishes the race and resource counts.

## Final input and menu traces

Both optimized hosts used WebKit 21624.5.1.11.3 in an attached NSWindow,
800 by 600 CSS px, resized to 800 by 740. The standalone source set has no
React. The second uses React DOM flushSync and Bridge. See
[the entry](../../../cotoami_desktop/ui/src/test/js/interactions.sh) and
[the cases and CSS](../../../cotoami_desktop/ui/src/test/js/input-cases.js).
Only test-owned nodes have value and setSelectionRange wrappers. Counts
are calls made through JS, excluding native internal edits.

- Ordinary input and textarea: set 仮, render abcd, one setter each. Editor
  and search: input A, input A😀B, select 1..3, reverse keyed siblings,
  local click and drain, deliver A, deliver A😀B, render again. Both kept
  focus and range with zero setters or range calls. Offer pending, change
  visit with the *same* accepted string, render and deliver the obsolete
  edit. One restorative setter, no repair pass. Model revision is the ack,
  live revision is the last offer. Their difference represents outstanding
  input. External text always starts a fresh visit.
- Start, input 仮, select 0..1, parent render, ArrowDown and modified
  Enter: no writes, no parent shortcut, no preventDefault and no offers.
  End fences Enter synchronously. Final input can precede end or replace
  provisional DOM text just after end. Coalesce through that turn. A
  cancellable zero-delay fallback samples the live value if no final event
  follows. One edit in each test. Restart clears the old fence, blur restores
  last offered text during unfinished composition. Cancel back to the last
  offer produces no edit. Tested isComposing and keyCode 229 independently.
  This timing is a hypothesis for native delivery, especially across tasks.
- Search model tracks visit, revision and result token independently for
  each field. One request per delivered edit in this fixture. A/B/A, older
  success before and after current, older failure after current. Live input
  dismisses immediately. Old pointer, Enter and Tab yielded only the edit.
  A queued choice followed by another edit failed the live revision check.
  Application delivery also checks current result membership. Removal
  invalidates the visit. No backend was contacted.
- A clickable article, two labeled comboboxes, distinct list IDs and a
  modal dialog exercised a manual top-layer popover. Disabled entries
  were skipped. Down/up/down/down/end/page-up/page-down/home yielded
  one/new/one/two/new/3/new/one. Reordering retained one. Tab on the
  selected item passed through, Tab on new selected it. Empty lists have
  no active descendant. Escape cleared the query, Delete offered clear,
  pointer kept focus and a separate Enter chose new. Menu commands consume
  the key synchronously. Mousedown prevents focus transfer. Reveal uses
  list scrollTop, with 22 px rows and 66 px maximum height.
- Capture scroll (14 px ancestor scroll), viewport resize, input resize and
  root updates remeasure. A local sibling changed position without resizing
  the field. The popup stayed stale until explicit place(). A replaced
  list stayed open. At top 550 it opened above at 600 and below at 740,
  edge error below 1 px. Replacing the anchor closed it and disconnected
  old callbacks. AbortSignal scopes registrations. The jsdom delivery
  test counts one capture response after replacement and none on removal.
- Markdown commands synchronously prevent default, offer the pure Scala
  selection edit, then validate source value, range, focus and visit before
  applying it. Enter after "- 日本😀" continued the list with zero early
  selection calls and one after acceptance. Tab moved 2..6 to 4..8 and
  Shift+Tab restored it. New input, moved selection, blur, reset and
  unmount supersede pending work. Scope is one line prefix. The scrolling
  textarea drives both layers. With a 73 px highlight viewport against
  98 px input, measured ratio error 0.47 px. Also checked horizontal
  mirroring and zero range after clearing.
- Debounce window: two edits, two model changes, one queued due token after
  300 ms, a newer edit before token delivery, zero stale publications,
  one blur publication and one Ctrl submission. Cmd separately submitted
  once. This simulates Cmd delivery with a timer and FIFO. The existing
  DraftExperimentSpec checks actual Cmd metadata and twenty changes for one
  publication. EditorImeSpec's synchronous React control retained AにほんごB
  at offset 5 through render and 400 ms, then published A日本語B once on
  blur. It cannot exercise native confirmation. No new stream or Sub needed.
  The fixture measures offers and transitions, never IO completion or
  persisted submissions.

## Geometry decision

Same-key updates skip animation. Local expansion changed the focused
item's relative y by 40. An explicit pre-write snapshot repaired the start
for a prepend. Rapid prepend, reorder, deletion and replacement retained
focus 1..3 and excluded the new element with the reused flip ID. Resizing
300 to 130 px added 80 px of wrapping. A preceding sibling acquired a
second child, triggering a CSS max-width of 90 px on the list. Its relative
y changed **60 px in that same commit** with unchanged list items.
A decoded image added 24 px above the reserved minimum. Explicit
invalidation works for known changes but cannot reconstruct an earlier
frame after sibling writes or ongoing animation. The independent control
samples the mounted list before calling render. The controller observes
final geometry after cancelling transforms. Tested finish, interrupt,
unmount and simulated reduced-motion and missing-animation branches.

Keep the renderer unchanged. As in React getSnapshotBeforeUpdate and
ListAnimator, sample before any mutation for exact FLIP. A read just
before patching that element can already be late. A future opt-in phase
would need the last attached tree after validation and before the first
root write, or after accepting changed local state and before rebuilding
its branch. Only live registered lists requesting continuity should read.
Even unrelated branches may affect geometry, so an unscoped scan would
cost a traversal plus layout reads on untouched lists. Prefer a caller
snapshot for known changes or skip motion on invalidation. A missing or
failed measurement should skip animation without dispatching application
work. No new lifecycle, scheduler or change to postorder is justified.

## Verification

From cotoami_desktop/ui, diagnostic flags unset. Use a fresh sbt process
for every source set. The initial sandboxed sbt launch could not create
its boot lock. Retried with access to the local sbt cache and WebView.
The first Node teardown restored globals before grid disposal. Fixed the
cleanup order and reran. The first two focused Scala tests passed before
adding the UTF-16 case. The final serial suite includes all three.

```sh
sbt 'testOnly marubinotto.vdom.InteractionSpec'
sbt test
node --test src/test/js/render-metrics.test.js
node --test src/test/js/interaction-ports.test.js
yarn run build
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS
swift src/test/swift/BrowserProbe.swift
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
SKIP_LINK=1 sh src/test/js/interactions.sh
SKIP_LINK=1 sh src/test/js/interactions.sh bridge
```

- 181 Scala tests in 35 suites, 16 metrics and two additional Node/jsdom
  tests passed. RootSpec mutation records remain 0/1/1/1/2/4 for unchanged,
  prepend, edit, delete, rotation and reversal. Fake geometry verifies
  width-before-height ordering and cancelled resize delivery.
- Ordinary Vite build passed with Sass and chunk warnings. Preserved
  dist/.gitignore byte for byte. Probe output is separate under target.
  SKIP_LINK reuses only the previously optimized Scala entry for JS-only
  reruns. All six entries passed. Existing offscreen entries retained csi,
  abcd, stable and moved true/1/3, drag 90, offsets 91/17/91, disclosure,
  races, viewer and Mermaid checks. Both attached runs yielded the same
  numbers reported above. JS timeout 11 s, Swift limit 15 s.
- React key replacement and conditional removal during delayed creation
  were followed by remount. The callback-only change delivered new:click,
  then two new:failed messages. No old callback reached the destination.
  Two-root isolation is tested with jsdom maps. The two browser grids
  share a root. No cross-root browser timing claim.

## Limits

Physical J1–J7 remain outstanding. The synthetic end fence, browser
selection and line-layer measurements do not prove native candidate,
accessibility technology or first-paint behavior. The tests use selected
Menu and Markdown behavior, fake request results and map commands, and
simulated motion preferences. No production draft move, real tile or
PMTiles integration, Desktop benchmark, Timeline comparison, runtime IO
ordering, error routing or shutdown guarantee. Revisit these only in
their respective work items. Production Program, Runtime, renderer and
React widgets remain unchanged.
