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
