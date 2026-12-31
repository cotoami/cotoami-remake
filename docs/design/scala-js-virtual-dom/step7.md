# Step 7 — Timeline slice

## Preflight and comparison contract

Clean scala-js-virtual-dom at b9b98b0e (plan after 0b482372).
Test-only. Keep React in Desktop. No runtime, storage or IO replay.
The viewport owns scroll. One bridge div outside .posts leaves the
.flow-entry descendant selectors and article > header intact. One root
per article would multiply layout effects and interpose a div inside
the measured section. Only the nested root writes .posts and its keyed
sections. Key and data-flip-id use post UUID, including unresolved posts.
React keeps waiting posts, sentinel, pagination, jump and length-driven
FLIP outside this experiment. No animation in measured cells.

Compare production articleRow to direct and bridged eager views.
Use fixed UTC row day, English, local node, synthetic numbered Markdown
(20/200/1000, separate from Desktop v1), shared objects except explicit
replacement. Force parent delivery. Select first, clear, unchanged,
replace first at equal timestamp, swap destination and change theme.
Require correct selection, resolved order, text and current messages.
Compare controls and content separately. Any stale output blocks switching.
Measure synchronous submission through commit, separate counts, then
check normal delivery. Material exploratory signal = at least 20% and
5 ms median difference across sets. Follow [protocol](performance-checks.md)
for native budgets and sampling. Sparse probes cannot establish budgets.

Initial diagnostic control in attached WebKit 21624.5.1.11.3:
mount, unchanged, first select, clear article/parse calls
20/20, 0/0, 20/0, 20/0. First port showed eight visible rows
against six. Added footer, room links, permissions, traversal and
location controls before collecting sets. Now six throughout.
Plan three rotated exploratory sets: 10+100 at 20, 2+8 at 200,
1+2 at 1000. No native budget inference. Separate observer passes.

The first jsdom run failed all three parent text checks because
Coto.abbreviate includes a trailing newline. Trim at the assertion only.
Six focused tests then passed. A production translation (ModalNodeIcon_inputImage)
initializes a React Fragment when resolving ordinary labels. The isolated
entry substitutes generated translations under target, making just this
unused member lazy and its abstract declaration a def (an abstract strict
val rejected a lazy override). The combined run uses unmodified translations.

## Input audit before construction experiments

At 200, unchanged eager submissions parse 200 times (target zero),
including ~11 ms construction against ~4 ms remaining work in set one.
Compare construction only, with no renderer API. Use exactly Row.sameContent
and Row.reusable. Never look up before resolving the occurrence.

| Invalidation | Consumer and checks |
| --- | --- |
| original reference, dispatch equality | Body, links and edit payload. Replace equal timestamp and dispatch separately. |
| nodes and cotonomas reference | Permissions, author and room labels. Remove self settings. |
| locale, optional theme, database/resource paths by value | Tooltip, diagram, current destinations. Japanese, theme and path replay. |
| post reference, options/day/time by value | Repost identity, parents and footer. Reorder, hide traversal, advance day. |
| Cotos.map and Itos reference | Parent text and pin. Replace only parent and add edge. |
| membership and anySelected by value | Article and new Ito. Select, add, move, clear. |
| deleting/pinning, focused location and two open flags by value | Busy, map and editor controls. Exercise disabled states. |

A reused VNode still undergoes reconciliation, local view delivery, scoped
resolution and controller finish. Measure this as a lower-complexity
alternative to skipping reconciliation. Reject for integration if retaining
old whole models, remount ambiguity or remaining costs are material.

## Result and decision

Keep the production Timeline in React and the renderer eager. Skipping
unchanged body construction is worth pursuing if migration resumes.
A row-only predicate misses on the important selection and repository
transitions. Neither benchmark cache is an integration proposal.

The [eager sets](step7-results/eager.csv) come from 32efba7f.
The [construction sets](step7-results/construction.csv) extend that
fixture with one boundary at a time before the subsequent media and
counter probes. Each CSV filename identifies the [raw run](step7-results/)
or [construction run](step7-results/experiment/). Timings in ms below
are ranges of the three **set medians**, with no pooling.

| 200 mounted | Select | Clear | Same | Edit | Dispatch | Theme | Prepend |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| React | 4 | 3–4 | 0–0.5 | 3 | 14 | 13.5–14 | 3 |
| Hosted eager | 16–19 | 16–19 | 16.5–18.5 | 16–17.5 | 16–19 | 17–19 | 16–17 |
| Direct eager | 15.5–17.5 | 14–17 | 15–16.5 | 15–15.5 | 15–17.5 | 14.5–17 | 15.5 |
| Hosted row | 17.5–18 | 15–16 | 2.5–3 | 16–18 | 17.5–19 | 15–15.5 | 18–19 |
| Direct row | 15–16 | 15–15.5 | 2.5–3 | 15–16 | 17–18 | 14–15 | 17–19.5 |
| Hosted body | 6 | 5–5.5 | 5–5.5 | 5 | 15.5–17 | 15–17 | 5–6 |
| Direct body | 5–5.5 | 5 | 5 | 5 | 15–15.5 | 15–16 | 5 |

- At 20, the three p95s for select/clear were each 1 ms in React,
  2 ms eager and row, 1 ms body, in both VDOM hosts. Differences
  below the material threshold are hard to separate at 1 ms resolution.
- At 200, first select, clear, equal submission, edit and prepend
  materially regress for eager. Body construction reuse removes most
  of this gap, although equal submission still costs ~5 ms. Theme and
  destination changes invalidate everything. No consistent material
  bridge penalty at this size. No demonstrated material win over React.
- Stress select at 1,000 was 25–27 React, 102.5–132.5 hosted eager,
  94–114.5 direct eager, 37.5–45.5 hosted body and 41–44.5 direct body.
  Even row hits on unchanged data took 20–26.5 against 1.5 React.
  Two observations per set cannot characterize a tail. The isolated
  197 ms hosted clear median needs a repeat before attributing it to
  the bridge. Step 1 and Step 2 release intervals have different data,
  start points and endpoints. Only the Step 2 work split is comparable.

[Separate counters](step7-results/profile.log) confirm the mechanism.
Each parent builds N fresh rows with N lookups of posts and original
resolution (an extra map read for reposts). At 200, React selection
checks 200 rows and 400 content predicates including the nested test,
runs 200 articles, zero bodies and produces 4,381 mutation records.
Eager runs 200 articles and parses with 401 records. Keyed VDOM tools
avoid positional churn, but fewer records do not imply faster delivery.
A single equal-timestamp edit runs 200 React articles and one body.
The body experiment does 200 lookups, 199 hits and one parse there.
Dispatch and theme produce 200 parses each even with zero mutations.
An equal row hit avoids article creation but still patches 10,201 nodes.
No controller walk occurs on the plain list.

In the [20-row diagram run](step7-results/profile-viewer.log) even all
row hits require 1,022 patch, resolve and finish visits each. One local
expansion patches seven, mounts nine, resolves 1,030, visits 91 searching
for ancestors and finishes 17. The initial profiling script accidentally
kept mutable counters through reset operations. Copy each record before
any subsequent submission. Only corrected counter logs are included.
These counters are invasive and excluded from timing.

This experiment stores at most one entry per resolved occurrence in
one synchronous owner. A hit retains the previous Row including a full
Context and closures. Incremental edits can retain many old model
versions. A speculative React render could advance that cache without
committing it. The test owner resets on replacement. There is no renderer
support for skipping a live subtree and no evidence justifying a list
cache. Keep only the reproducible test variants. Any production proposal
needs commit-scoped lifetime, bounded inputs and a retained-heap trace.

## Behavior and scope

The [fixture](../../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/TimelineReplay.scala)
uses UTC, Jan 1 2026 posts, Jan 2 comparison day, English and default
dark setting. Time.display still uses the actual UTC clock. IDs are
synthetic strings 0 through N-1. Every timed row has bold text and a
routed URL. Each cycle starts at base, selects 0, clears, forces base
again, edits 0, then restores base before each swap, theme and prepend.
Prepend adds ID N. Loaded, resolved and mounted equal N except N+1
on prepend and N+20 on the separate page append. Six rows start in
view. The mixed viewer case has a folded second item and asynchronous
diagram, so early visibility differs (5–6 React vs 7 VDOM). It is
excluded from numbered timings.

[Serial cases](../../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/TimelineSliceSpec.scala)
exercise seven lanes. They check selection messages, current edit object
identity, link routing, map, windows, busy flags, pin, parent, remote
author, room name, language, traversal, reorder, delayed original resolution,
two repost visits, removal and dead local work. A seeded 60-step trace
compares independent eager, row and body DOM after root and local delivery.
The DOM comparison uses the live eager oracle to preserve local state.
A controlled renderer rejects both an obsolete completion and one already
enqueued when the theme changed. Controller generation is checked again
when the owner drains the queue. Disposed local targets reject new work.

- [Viewer](step7-results/viewer.log) uses the real sanitized Mermaid
  renderer. The dialog remains open and focused across dark to light,
  decoded source changes, fit scale is 0.487805, zoom changes transform,
  close returns focus and VDOM active gestures reach zero. React uses
  default ImageViewer label context. No portal required. VDOM reuses
  the Step 5 viewer with explicit labels and local work. It lacks the
  complete localized toolbar, copy/export, pointer and visibility policy.
- [Layout](step7-results/layout.log) uses local SVG and a malformed
  blob. WebKit reported 80×24 for a 160×48 source. The initial exact
  width assertion failed. Require positive dimensions and 10:3 ratio,
  and zero width on failure. All seven lanes decoded, zoomed and closed.
  Wrapped disclosure moved the reference by 108 px. An independent
  pre-submit list-relative read showed a 141 px prepend displacement,
  scrollTop 91 retained. Rapid prepend/reset and same-length reversal
  retained the target, focus and disclosure. Reopening reset the visit.
  [Standalone viewer](step7-results/standalone.log) and
  [layout](step7-results/standalone-layout.log) also passed without
  React packages in the esbuild input graph.
- Markdown shares parser, highlighter, safeUrl, browser URL checks,
  Mermaid validation and sanitization. The VDOM tag/property whitelist
  and control projection duplicate React code. Literal raw text,
  unsafe links, task inputs, syntax and table structure have test coverage.
  Maintaining two projections risks drift. Full repost actions, Cotonoma
  bodies, date ranges, unread marks, remote deletion, author icons on
  parents and double-click behavior are outside this slice. The React
  owner would have to coordinate waiting children inside the real Flipper.
  No claim of full visual or accessibility equivalence.

## Measurement limits

Apple M5 Pro, macOS 26.7.1, WebKit 21624.5.1.11.3, foreground at start,
900×800, scale 2, Helvetica 14/20, compiled flow CSS and probe overrides,
motion disabled. Power mode and hardware refresh rate were not recorded.
The combined bundle runs all timed lanes, direct without mounting React.
Three fresh processes per size rotate lanes, sharing caches inside each.
Separate experiment runs introduce drift. A standalone link was started
during the initial counter runs. Counter builds used the metrics flag
with global callbacks installed only in count passes. The flag check
remains in warm runs. Its overhead was not isolated.

Raw log header is mode, N, viewport, scale, focus. After visible counts,
warm/count tuples are lane, operation, trial (negative warm-up), start,
built, end, article calls, parses, mutation records and optional profile
map. Warm counter fields are inactive. Each trial has one forced
submission. Built ends after constructing the view or React description.
End includes synchronous React flush, bridge layout effect and nested
commit where applicable. React defers article work into delivery.
These phases are disjoint. No claim about paint. Reports use nearest-rank
p95 and actual maxima. Failed probes exit nonzero and the reporter rejects
missing result lines. No measured set failed.

[Normal delivery](step7-results/normal.csv) at 20 (2+8) uses
[return and first observed DOM](step7-results/normal.log) as the final
two timestamps. React and hosted select were 16.5 and 17 ms median
versus 2.5 direct. The poll checks synchronous changes immediately,
otherwise waits for animation frames. This quantizes deferred React
updates. It cannot identify an exact commit or paint.

No end-to-end release runs, persisted writes or budget decisions.
P2 append, P3 prepend, P4 edit, P5 selection and P9 forced parent
are surrogates. P1 cold launch, P6 typing and missed frames, P7 publication
and debounce and P8 Repost dialog remain unverified. Viewer timings cannot
substitute for P8. No allocation, heap, GC, native layout/paint or style
write traces, independent React commit profiler or per-controller resource
inventory. The bridge and React portions of delivery are not separately timed.
The layout probe does not reproduce React FLIP snapshots, in-flight
replacement, cancellation, reduced motion or every late-growth race in
the real list. Keep Step 6 caller snapshot question open. Native J1–J7,
synthetic J7 and D4 findings stand. No runtime integration or switch.

## Reproduction and verification

Use Desktop UI on macOS. Source revision 6ede1ba9 includes the final
correctness and profiling probes. Use the earlier revision above for
the exact pre-experiment eager link. Keep the attached window in front.
Run sequentially because the link and Swift input paths are shared.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly cotoami.subparts.TimelineSliceSpec'
VITE_RENDER_METRICS=1 sh src/test/js/timeline.sh
sh src/test/js/timeline-sets.sh
sh src/test/js/timeline-experiment.sh
node src/test/js/timeline-report.mjs target/sets > target/eager.csv
node src/test/js/timeline-report.mjs target/experiment > target/construction.csv

lanes=react,host,direct,host-body,direct-body,host-row,direct-row
TIMELINE_PROFILE=1 VITE_RENDER_METRICS=1 sh src/test/js/timeline.sh
sh src/test/js/timeline-run.sh profile 200 "$lanes" 0 1
sh src/test/js/timeline-run.sh profile-viewer 20 "$lanes" 0 1
sh src/test/js/timeline.sh TimelineStandalone
sh src/test/js/timeline-run.sh viewer 3 direct 0 1
sh src/test/js/timeline-run.sh layout 20 direct 0 1
sh src/test/js/timeline.sh
sh src/test/js/timeline-run.sh viewer 20 "$lanes" 2 8
sh src/test/js/timeline-run.sh layout 20 "$lanes" 2 8
sh src/test/js/timeline-run.sh normal 20 "$lanes" 2 8 > target/sets/normal.log
node src/test/js/timeline-report.mjs target/sets normal > target/normal.csv
```

Viewer and layout are single correctness traces regardless of timing
arguments. Only the single-lane direct command selects the React-free
bundle. The profiling build instruments copies in target. Rebuild the
ordinary probe before running other combined modes. The first profiling
build failed due to Scala indentation at the injected line. Preserve
the indentation of the following statement. No production hooks added.

[Regression trace](step7-results/regressions.txt). With flags unset,
197 Scala tests in 36 suites and 18 JS tests passed. Reran Scala after
adding the remote author assertions. Vite passed with chunk warning.
Preserved dist/.gitignore. No timelineReplay, cotoamiMetrics or TimelineSlice
found in ordinary dist JS. Six optimized replays passed. RootSpec retained
0/1/1/1/2/4 mutations. Input ranges remained 1..3, drag 90 and offsets
91/17/91. Both interaction entries recorded 25 grid frames, local 40,
sibling 60, image 24 and zero final map resources. These are observations.

```sh
sbt test
node --test src/test/js/render-metrics.test.js src/test/js/interaction-ports.test.js
cp dist/.gitignore target/s7-ignore
yarn run build
cp target/s7-ignore dist/.gitignore
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS
swift src/test/swift/BrowserProbe.swift
```
