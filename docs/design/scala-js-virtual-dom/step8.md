# Step 8 — mounted reuse

Baseline 2ead03d2 (plan on 7ba28d63). Use Step 7 reproduction block
unchanged before editing the renderer. sbt needs access to ~/.sbt/boot.
Freeze synchronous select, clear, same, edit, swap, theme and prepend
from show entry through return, separating preparation at built. Compare
React, eager and mounted body, article and nested (host/direct), then
matched narrower invalidation. Compare construction controls separately.
Expect body hits on selection and nested hits on equal submissions.
Require zero descendant patch on a hit, live local/controller semantics,
no stale payload and bounded retention. Use 20% AND 5 ms across sets,
inspect p95 separately. No switch based on synchronous evidence.

## Baseline and isolation

Ran the [Step 7 reproduction block](step7.md#reproduction-and-verification)
in Desktop UI at 2ead03d2. Archived [eager](step8-results/baseline/eager.csv),
[construction](step8-results/baseline/construction.csv),
[normal](step8-results/baseline/normal.csv), [sets](step8-results/baseline/sets/),
[construction raw](step8-results/baseline/experiment/) and
[profile, viewer and layout](step8-results/baseline/replays.txt).
One preliminary red test compilation overlapped the exploratory baseline.
These short runs can drift with compilation, GC and launch order. No
attribution to the bridge from these sets. The standalone link still
substitutes lazy test translations for ModalNodeIcon_inputImage and
checks esbuild inputs for react and react-dom. Combined links use the
original translations. No separate checkout or real database.

200 rows, three ranges of set medians in ms (2+8, exploratory):

| Lane | Select | Equal | Edit | Dispatch |
| --- | ---: | ---: | ---: | ---: |
| React | 4 | 0–1 | 3 | 14–14.5 |
| Host eager | 16–20.5 | 15.5–18.5 | 15.5–18 | 16–19.5 |
| Direct eager | 16 | 14.5–16 | 14.5–16 | 15–16.5 |
| Host row | 17.5–19 | 3–4 | 16–19.5 | 17.5–21.5 |
| Direct row | 15–18.5 | 2–3 | 15–17 | 17.5–25 |
| Host body | 6–7 | 4.5–6 | 5–6 | 16–18 |
| Direct body | 5–6.5 | 5–6 | 5–6 | 15.5–17 |

## Mounted experiment

MemoSpec initially submitted the same Local VNode twice. The local
view built two buttons and handlers instead of one. Wrap it in one
stable Memo.Kind. A range owns exactly one rendered child. Key or index
and kind determine compatibility. On a hit retain the original description
that produced the output. No lookup or mutation on speculative creation.
Comparison and construction errors propagate before that boundary changes.
As in the eager renderer, a failure after writes (including controller
exceptions) is nontransactional. Treat the root as failed, never retry
against a partially committed tree. No recovery guarantee for partially
mounted resources. Do not skip controls that need live property repair.

The existing live count covers controllers below skipped views. Discovery
during patch covers new controllers. Preserve final resolve and postorder
finish and local ancestor refresh. No list boundary. At 200, plain equal
nested submissions resolve 200 rows and match 401 nodes (list, 200 keyed
sections, 200 boundaries), including 200 row comparisons. Zero article,
body, mutation or descendant patch. Construction-only row reuse patched
10,201. First selection still builds 200 articles and patches 8,802 nodes
with 401 mutations versus React's 4,381 mutations. No Markdown parses.
One edit changes 200 articles and one body with broad inputs (9,004
patches), one article and body with projection (447 patches, four
mutations vs five in React). In the sparse diagram fixture a local
toggle at 200 patches seven, mounts nine, resolves 10,610, searches
95 and finishes 17. An equal submission finishes all 10,602.

## Input audit

[Step 7 inputs](step7.md#input-audit-before-construction-experiments)
still apply. Each Frame resolves posts before testing equivalence.
TimelineSliceSpec exercises these producers and consumers in all modes.
TimelineRowSpec separately checks production predicate dependencies.

| Producer | Consumer, comparison and test |
| --- | --- |
| Cotos.map and getOriginal | Key section by post, compare post and original by reference. Exercise missing original, two reposts, equal timestamp edit and current edit payload. |
| Itos.to, parent records, current room and node roots | Keep Itos identity for order, edges, traversal and pins. Compare each retained map value by identity including root presence for pin/repost permission. Exercise parent-only edit, edge and unrelated insert. |
| Nodes and Cotonomas | Retain by identity for author, privileges, focus and labels. Rename remote author and room, remove self settings. |
| Cotos selection | Compare membership and anySelected by value. Select, add, change member and clear, check other controls. |
| Root processing, geomap and modeless | Compare deleting/pinning per ID, focused location and edit/subcoto open flags by value. Check disabled controls and map class. |
| Options, day and Time | Value comparison for traversal and footer. Hide parents, advance day, change zone. |
| I18n, UiState, databaseFolder and resourceDir | Compare language, optional theme and paths by value. Check Japanese labels, resource invalidation and viewer replacement. |
| Frame.send | Compare destination, replace callback and inspect old and new offers. |

Projection builds a new subset map and context per resolved row, including
parent and root lookups even on a hit. It also allocates normalized
comparison inputs to reuse Row.reusable. React wraps the production
component, so misses pay an extra comparison. The VDOM body uses the
original sameContent predicate. The projection drops the enclosing Model
and full Cotos map but still shares Nodes, Itos, Cotonomas, processing
sets, selection, dialog and map state. Those can also retain substantial
history. No claim of a byte bound. The randomized oracle initially
failed all three seeds because range comments differ. Strip only the
two anchor markers and compare the rest of innerHTML after every
delivery. Verify focus, physical identity and payload separately.

## Protocol and results

Apple M5 Pro, macOS 26.7.1 (25G241), AC, WebKit 21624.5.1.11.3,
Scala 3.7.4 fullLinkJS, frontmost 900 × 800 at 2× on entry, nominal
~17 ms observed cadence. No thermal lock or continuous focus monitor.
The same numbered fixtures, flow SCSS, Helvetica, no transitions and
prebuilt Frame variants for each lane. Equivalent records are recreated
at each fresh root. References are shared across updates within a root.
Loaded, resolved and mounted equal n at base, six visible. Prepend adds
one, append adds twenty. Reversal and removal leave the repository
intact. Static selection, edit and dispatch frames avoid model preparation
inside show. Same forces submission. No runtime draft suppression here.

[Warm](step8-results/warm.csv), [extended](step8-results/extended.csv),
[normal](step8-results/normal.csv) and [raw files](step8-results/raw/).
Run and lane order in filenames. Each successful set at 20 and 200
uses 10 warm-ups then 100 trials per operation, three orders. At 1,000
only 1+2. Time in ms. Report set median ranges without pooling.
Nearest-rank p95 and maximum per set in CSVs. Zero means below the
clock resolution. Observer runs are separate. Rows contain lane, action,
index, start, built, returned, then either observed (normal) or article,
parse and mutation counts (zero when disabled) and optional counters.
A [59,377 ms gap](step8-results/interrupted/) before host-inner trial
57 and an elapsed wall-clock discontinuity prompted one complete rerun
of the affected 200-row order with idle sleep inhibited. Preserve the
[interrupted report](step8-results/interrupted.csv) separately. No gap
over 1 s between consecutive timed operations in the retained sets.
Adding the extended case while the sample shell was open caused a
shell syntax error after the last stress file. Verified all sample
files and restarted normal in a fresh shell.

| 200 | Select | Clear | Same | Edit | Dispatch | Theme | Prepend |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| React | 4 | 3–3.5 | 0 | 3 | 13–14 | 13 | 3 |
| Host eager | 16–17 | 17 | 17 | 16 | 17 | 17 | 16 |
| Direct eager | 15–16 | 15 | 15 | 15 | 14–15 | 16 | 15 |
| Host inner | 5 | 4–5 | 4 | 4–5 | 15–15.5 | 15 | 5 |
| Direct inner | 5 | 4 | 4 | 4 | 15 | 14 | 4 |
| Host outer | 15–17 | 14 | 0 | 13–14 | 15–16 | 14 | 14 |
| Direct outer | 15–17 | 14 | 0 | 13–14 | 15–16 | 13–14 | 14 |
| Host nested | 5 | 4–5 | 0 | 4–4.5 | 15 | 14–15 | 4–5 |
| Direct nested | 5 | 4–5 | 0 | 4–5 | 15 | 14–15 | 4–5 |
| React projected | 4 | 3–4 | 0 | 0 | 13 | 13 | 0.5–1 |
| Host projected | 7 | 5 | 0–1 | 0–1 | 14–15 | 15 | 1 |
| Direct projected | 7 | 5 | 0 | 0–1 | 15 | 14–15 | 1 |

Inner means body, outer means article. Most of the selection gain
already appeared in construction-only controls. Skipping reconciliation
alone does not clear the materiality threshold against those controls.
The nested strategy improves equal submissions and selection materially
against eager. Against React, nested edit p95 was 6–8 vs 3–4, selection
5–6 vs 5, dispatch 19 vs 15–16. Projected edit p95 was 1 for both
renderers but selection was 8 vs 6. No material full-miss median
regression vs eager. Outliers remain in the raw data. At 20, 0–2 ms
medians do not support ranking. Stress first select direct nested
30.5–37 and projected 34–40.5 vs React 23–25, exploratory.

Extended operations at 200: adding a selection and dropping the first
member cost 0–1, unrelated insert 4 nested vs 0 projected, append 6
vs 2, reverse 3–4 vs 4, remove 0, language and privileges 14–16 vs
13–14 for React controls. Normal delivery first selection: React
18–19, host eager 20–22, direct eager 15–16, host nested/projected
17, direct nested 5, direct projected 6, React projected 19–20.
React observation polls on animation frames. Direct DOM changes are
observable immediately. Do not subtract these endpoints to price the
bridge. Built includes row resolution and initial VNode construction.
Synchronous delivery includes any deferred construction, nested commit
and layout effects. No sum of overlapping intervals. No frame-loss,
allocation-byte, GC, paint or dedicated retained-heap trace.

## Controller and retention decision

[Walk phases](step8-results/walk.csv) and [raw markers](step8-results/walk.txt)
use a separate instrumented full link. One exploratory set, 10+100,
first and last local target under a memoized article with 24 spans.
Stride 0, 20 and 1 mean none, sparse and every row. The opening phase
includes preparation or delivery and patch until resolve. Search stops
at the target. Notify includes finish and ancestor unwind. Layout is a
forced rect read. Mount/disposal have one observation. Markers include
clock and array overhead. Live counts and updates are asserted.
At 200 dense last, resolve and finish totaled 27 and 35 ms across 100
equal commits. Local resolve and search totaled 30 and 19 ms, notify
below resolution. Phase p95 at most 1 ms for these walks. Without
controllers neither walk ran. Dense last at 1,000 gave 2 ms resolve
and finish p95 each. No justification for maintaining extra parent or
scope metadata on every move. Retain the simple traversal.

TimelineRetentionSpec traces enumerable fields from the actual direct
root after editing each of 20 rows once per cycle. Three cycles yielded
20 distinct Model generations each for inner and nested, one for outer,
zero for projected. All zero after unmount. This lower bound excludes
JS closure environments, native references and React fibers. Reject
whole-model inputs for integration. Keep projection as a test control.
The cost and remaining broad dependencies rule out recommending it as
the final application interface.

## Reproduction

Use Desktop UI. Start with the Step 7 block at 2ead03d2 for the original
baseline. At the Step 8 sources run in order, keeping the window in front.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly marubinotto.vdom.MemoSpec cotoami.subparts.TimelineSliceSpec'
for phase in count build sample normal extended; do
  sh src/test/js/timeline-step8.sh "$phase"
done
# Repeat the interrupted order after archiving the original.
sh src/test/js/timeline-run.sh warm 200 host-inner,direct-inner,host-outer,direct-outer 10 100
for mode in warm normal extended; do
  node src/test/js/timeline-report.mjs target/step8 "$mode" step8
done
sh src/test/js/timeline-walk.sh > target/walk.txt
node src/test/js/timeline-walk-report.mjs target/walk.txt
sh src/test/js/timeline-phases.sh > target/phases.txt
node src/test/js/timeline-phase-report.mjs target/phases.txt
```

Only WebKit and events lines from phase output are archived. For walk,
retain events only. Timing raw files use gzip -nc. Run the reporter with
../../docs/design/scala-js-virtual-dom/step8-results/raw in place of
target/step8 to reproduce CSV filenames. The reporter also reproduced
both uncompressed baseline CSVs byte for byte. A first phase diagnostic
[failed validation](step8-results/phases-invalid.txt) because an untimed
reset mutated the preceding marker object. Snapshot markers on emission.
Independent warm and normal timings do not use these markers.

## Verification and scope

Ran the final [Step 7 verification block](step7.md#reproduction-and-verification)
with target/s8/ignore as the temporary dist/.gitignore backup.
[Results](step8-results/regressions.txt): 227 Scala tests in 38 suites,
18 JS tests, Vite with chunk warning and all six optimized entries
passed. No timelineReplay, cotoamiMetrics, TimelineSlice or walkMark
in ordinary dist assets. Small mutations 0/1/1/1/2/4, focus 1..3, drag
90, offsets 91/17/91. Both interaction entries retain the input, geometry
and map assertions. Across layout lanes, wrapped growth 108, prepend
141, offset 91 and focus retained on same-length reverse. Viewer traces
include image failure, decoded replacement in an open diagram, zoom,
focus return, queued local work and teardown. The independent race test
now runs eager and memoized. Seeds 701, 811 and 997 cover 60 updates
each with dispatch, reorder, edits and local state. Pending resources
and teardown are separate deterministic cases.

The [Step 7 projection limits](step7.md#behavior-and-scope) remain.
No production list owner, FLIP pre-write snapshot fix, full accessibility
equivalence, native persistence or release comparison. Physical J1–J7
remain open, including synthetic J7 unintended submission and D4 loss
of 350 px. Keep P3/P4 and both P8 directions at 100 ms p95, P5/P7 at
50 and P6 at 33 for 20 and 200 with the original P1/P6/P7 exceptions.
No native budget claim. Retain opt-in Memo and eager callers. Continue
with Step 9 runtime integration as the next step. Use the measured gaps
to prioritize optimization even if React remains faster. Defer the
production Timeline switch pending interaction, retention and latency
checks. Step 8 left the React Timeline, Program and Runtime unchanged.

### Diagnostic checks

After correcting indentation warnings in the generated walk copy,
the [repeat](step8-results/walk-repeat.csv) ([markers](step8-results/walk-repeat.txt))
again gave 1 ms p95 for each dense 200-row resolve, finish and last
target search. Both sets are exploratory. The [phase split](step8-results/phases.csv)
([markers](step8-results/phases.txt)) uses a separate 2+8 link at 200.
Rows ends after resolution. Build ends before render. Submit ends inside
flushSync immediately after root.render. The bridge layout effect brackets
the entire nested commit. Remaining React time excludes that interval,
including rendering and other effects together. Direct delivery has no
React interval. First-select medians for host eager were 12 ms build
and 5 ms nested, direct eager 11 and 4, both nested variants 0 and 5.
Resolution, submission and residual host overhead were below resolution
at the median. Do not infer zero cost or sum component medians.
