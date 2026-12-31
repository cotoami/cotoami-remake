# Step 8 follow-up work order — Renderer costs before runtime integration

Execute **8E–8H only** on `scala-js-virtual-dom` in the cotoami-remake
checkout. Work in [Desktop UI](../../../cotoami_desktop/ui). Design,
implement, test, measure, document and commit locally. Preserve existing
changes, historical evidence and the migration PR. Do not push, switch
the production Timeline or start Step 9.

## Question and evidence

Replacing React is the goal. Removing the dependency, explicit state
ownership and predictable effect ordering have value even if React
remains faster. How much of the remaining gap comes from constructing
and reconciling ordinary nodes? Which changes improve real updates
without complicating the application API or retaining more state?

Read the [overall design](../scala-js-virtual-dom.md), the
[original work order](step8-plan.md), [8A–8D findings](step8.md),
[performance protocol](performance-checks.md) and
[WebView checks](webview-checks.md). Use the [renderer](step3.md),
[bridge](step4.md), [local delivery](step5.md), [browser](step6.md)
and [Timeline](step7.md) records for behavior that must survive.
The current design supersedes the earlier option to pause migration.

At 97ad7cea the [warm sets](step8-results/warm.csv) gave the following
ranges of three set medians in ms for 200 mounted rows. The targets
are exploratory goals for direct nested reuse with unchanged inputs.
They are neither native budgets nor prerequisites for Step 9.

| Synchronous operation | Optimized React | Direct eager | Direct nested | Target |
| --- | ---: | ---: | ---: | ---: |
| First select | 4 | 15–16 | 5 | 3–4 |
| Last clear | 3–3.5 | 15 | 4–5 | 3 |
| Equal parent | 0 | 15 | 0 | Preserve |
| Single edit | 3 | 15 | 4–5 | 3 |
| Replace dispatch | 13–14 | 14–15 | 15 | 12–14 |
| Change theme | 13 | 16 | 14–15 | 12–14 |

- [Counters](step8-results/raw/) show 8,802 patches and 597 mounts on
  first select with nested reuse, 401 patches on equal submission and
  9,004 on edit. Selection parses no Markdown in either optimized lane.
  React records 4,381 mutations against 401 in the slice. Neither mutation
  counts nor the different control projections establish CPU cost.
- [Phase markers](step8-results/phases.csv) place almost all nested
  selection time inside commit. That includes deferred view construction.
  [Walk measurements](step8-results/walk.csv) do not justify changing
  controller bookkeeping. Plain numbered rows have no controller walk.
- Stress selection at 1,000 took 30.5–37 ms direct nested vs 23–25 ms
  React with only two trials per set. At 20, clock resolution obscures
  many differences. Reproduce matched controls before attributing savings.

## Boundaries and deliverables

1. Check branch, revision, history and working tree. Briefly explain
   the sequence and trade-offs in Japanese, then proceed autonomously.
   Use English for code comments and records. No sibling checkout.
2. Start `step8-followup.md` here. Record revision, hypotheses, endpoints,
   acceptance rules and run order before optimizing. Keep reusable runners,
   compact per-set reports and linked raw data in `step8-followup-results/`
   or link to versioned runners in Desktop UI. Exclude bundles, private
   paths, databases and sensitive traces. Never overwrite old sets.
3. Keep production Program, Runtime and React entry unchanged. Keep
   `marubinotto.vdom` independent of React, fui, Cotoami and widgets.
   Preserve eager callers, Memo.Kind, Local.Kind, the declarative DSL
   and observable VNode immutability. Audit direct constructors, pattern
   matching, Fields.copy and custom modifiers before changing storage.
4. Freeze the bridge, fixture, predicates and projection. No new memo
   boundaries, selector tuning, scheduling, batching, virtualization,
   pooling across renders or changes to controller traversal. Keep the
   existing whole-model lanes test-only. Do not carry their inputs into
   production or mask retention by changing the fixture.
5. Test one change at a time. Compare each candidate with the preceding
   accepted version and the untouched baseline. Keep an eager fallback
   and a way to replay rejected cases. Remove losing code and switches.
   A measured decision to keep the original implementation is valid.

## 8E. Locate CPU and allocation costs

Start from [reproduction](step8.md#reproduction). Before running, give
the runner a fresh output directory per revision and set. The existing
script reuses target/step8 and shared link and Swift paths. Run sequentially.
Keep the standalone translation workaround and esbuild React exclusion
check. Archive toolchain, linker mode, hardware, OS, WebKit, scale,
power conditions, cadence and window focus.

| Inspect | Separate or count |
| --- | --- |
| TimelineReplay, TimelineSlice, TimelineProbe, Bridge | Row resolution, initial view construction, submission, deferred article/body work, nested commit and other effects |
| VNode.scala, html.Tag, fields, children | Modifiers, Fields copies, attribute/style/event updates, child normalization, scalar conversion and collection sizes |
| Root.scala, reconcile, patch, mount | Child-list sizes, keyed and positional matches, unchanged order, mismatches, scratch maps/arrays, moves, mounts and disposal |
| Root.updateElement, Controller, Local | Field comparisons, native writes, listener replacement, live properties, resolve, finish and local ancestor discovery |
| BrowserProbe.swift and timeline scripts | JavaScript execution, allocation, retained heap, GC, style/layout and paint where observable |

- Obtain sampled CPU stacks and allocation/GC traces in the attached
  optimized WebView where available. Record profiler availability and
  overhead. If unavailable, use isolated instrumented copies under target,
  count creation sites and compare controlled variants. Distinguish source
  operations, actual allocations, reachable generations and retained bytes.
  Do not infer one from another or extrapolate a different JS engine.
- Keep timing, counters and profiler runs separate. Use exclusive intervals
  or label inclusive ones. Subtract nested work exactly once. Snapshot
  markers before untimed resets. Avoid per-node clock reads on timed paths.
- Add focused workloads for construction without mounting, patching
  prebuilt alternating trees, initial mount, repeated updates and teardown.
  Consume outputs, vary inputs and verify work survives fullLinkJS.
  Measure timer granularity and empty harness cost. For small effects,
  time batches of independent updates with identical start/end states,
  report batch size and per-operation averages separately from latency.
- Publish a ranked cost breakdown with uncertainty. Choose common cases
  for 8F and 8G from observed distributions. Record which costs could
  still justify 8H. An unavailable profiler alone need not block the work.

## 8F. Fast paths for child reconciliation

First add a failing work-count test for unnecessary scratch structures
on unchanged lists. Retain the current general algorithm as the oracle
and fallback. Measure each path independently, starting with the simplest.

1. Try one old and one new child with matching key and compatible kind.
2. Try positional children without keys, including growth and shrinkage.
3. Try matching key sequence and compatible kinds in unchanged order.
   Count the scan and measure mismatches near the start, middle and end.

Decide eligibility before writes or prove a safe handoff to the fallback.
Never patch twice, match an unkeyed child at a different original index,
or let a changed key or kind inherit state. Preserve reverse patch order,
range adjacency, focus-safe movement, duplicate-key diagnostics, disposal
and final controller postorder. A matching slot still needs normal patch
semantics. VNode reference equality alone cannot skip live value repair,
callback refresh, local delivery or controller work.

Compare eager and candidate traces after each edit. Include empty, text,
group and variable-length ranges, mixed keys, prepend, append, remove,
rotation, reverse, replacement, focused moves and same-key reopening.
Count scratch allocation sites avoided and any extra passes. Reject
paths whose overhead on real mismatches outweighs the common-case gain.

## 8G. Reduce Fields construction work

First measure empty tags, one class, multiple attributes/styles, event-heavy
toolbars and custom Controller.Part or binding modifiers. Isolate field
construction from child collection and reconciliation.

- Prototype construction-local mutation with a single immutable publication.
  Test common modifiers independently before adding special fields.
  Account for conversion, copying and any extra closures. Keep the existing
  Scala DSL and semantics for arbitrary Fields => Fields modifiers. If a
  modifier can observe or retain intermediate values, preserve its snapshot
  and order or use the original path. Do not break callers for a benchmark.
- Test repeated names and last-write behavior, disabled true then false,
  absent vs empty, style removal, event replacement/removal, changed
  dispatch, checked/value repair, select options and duplicate part or
  controller errors. Reuse modifiers across tags, recursive construction
  and two roots. Throw during construction, then build again.
- Keep old VNodes and render them again after building new ones. Verify
  no aliasing, state leakage, stale handler or mutating published map.
  Compare full misses as well as partial hits. Retain only measured gains.

## 8H. Evaluate internal collections where justified

Use residual 8E–8G evidence. If collection work is too small or a safe
representation requires disproportionate complexity, document the cost
bound and skip the corresponding prototype.

- Compare Vector with private js.Array storage for children or mounted
  scratch results. Try one site at a time. Include construction, traversal,
  conversion back to public types, order, empty/singleton cases, optional
  children and group ranges. Check that removed children become unreachable.
- Separately compare small Scala maps with private js.Dictionary or a
  compact representation for attributes, styles, events or keyed lookup.
  Exercise empty strings, numeric-looking keys, Unicode, `__proto__`,
  `constructor` and `toString`. Preserve own-key lookup, missing values,
  iteration semantics, deletion and duplicate detection.
- Keep mutable storage private to a build or mounted occurrence. Never
  expose writable aliases to callers or share scratch storage across roots.
  Require the same semantics in development and fullLinkJS. Re-run the
  individual winning changes together and remove redundant special cases.

## Sampling and decisions

Use the same foreground 900 × 800 WKWebView, CSS, fonts, motion, media,
model sharing and preparation as Step 8. Record loaded, resolved, mounted
and visible counts. Separate numbered rows, mixed viewer, controller
stress and focused microbenchmarks. Use optimized React, unchanged direct
and hosted eager and nested controls. Compare projected inputs only with
their matching React control. Preserve inner/outer controls for isolation.

| Stimulus | Evidence |
| --- | --- |
| Equal, first select, add, move, last clear | No work below valid hits, correct membership, other controls and unchanged Markdown counts |
| Single edit, unrelated insert, append, prepend, remove, reverse | Stable occurrences, current messages, moves, fallback costs and DOM mutations |
| Dispatch, locale, theme, permissions | Full-miss overhead, refreshed listeners and output |
| Disclosure, image, Mermaid, controls | Queued and late work, failures, decoded replacement, focus, fit, zoom and balanced resources |
| Mount, teardown and repeated edit cycles | Time, transient allocation, GC, reachable generations and cleanup |

Use short runs for screening and mark them exploratory. Before accepting
an optimization, repeat its primary cells at 20 and 200 with three
independent sets of 10 warm-ups and 100 measured trials per cell.
Alternate baseline and candidate order, rotate lanes, and repeat the
final combined warm, extended and normal matrix. Keep flushSync and
normal delivery separate. Repeat 1,000 as stress, reporting actual n.
Preserve timeouts, failures, interrupted sets and reasons for reruns.
Report per-set n, median, nearest-rank p95, maximum, failures, work
counts and missed frames where measured. Do not pool set medians.

Predeclare primary operations and a noise floor from repeated unchanged
builds and clock resolution. For this follow-up, replace the old joint
20% and 5 ms rule with a **proposed** relative signal of at least 20%
on a primary operation across all three matched sets. Require consistent
direction beyond measured noise and corroborating work reductions.
A 5 to 4 ms change merits investigation. Confirm a one-tick change with
batched measurements or finer traces before claiming a gain. Never
compute ratios against a zero median. Report smaller or uncertain changes
as such. Inspect p95, full misses, stress, memory and code complexity
separately. Investigate repeatable regressions before retaining a change.
Reject stale behavior, resource leaks and unproven complexity regardless
of median gains. Do not infer native budgets from slice measurements.

## Verification and completion

From Desktop UI use fresh sbt processes for different source sets. Adapt
diagnostic insertion points to fail on stale hooks. Keep old reporters
compatible. Start with these commands, recording exact additional commands
for each variant and any new output-directory options.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec'
sh src/test/js/timeline-phases.sh > target/phases.txt
node src/test/js/timeline-phase-report.mjs target/phases.txt
sh src/test/js/timeline-walk.sh > target/walk.txt
node src/test/js/timeline-walk-report.mjs target/walk.txt
for phase in count build sample normal extended; do
  sh src/test/js/timeline-step8.sh "$phase"
done
```

Run the [Step 8 reporters](step8.md#reproduction) against each archived
directory. With diagnostics unset run the complete [Step 7 verification
block](step7.md#reproduction-and-verification) including sbt test, both
Node suites, Vite, the five widget and interaction entries and isolated
Step 3. Preserve tracked dist/.gitignore. Verify ordinary bundles exclude
diagnostics. Compare with [227 Scala tests, 18 JS tests and six optimized
entries](step8-results/regressions.txt). Investigate differences.

- [ ] Replay seeds 701, 811 and 997 and new adversarial sequences against
      an independent reference. Compare output, identity, offers, local
      targets and controller traces separately.
- [ ] Preserve mutation sequence 0/1/1/1/2/4, focus 1..3, drag 90,
      offsets 91/17/91 and Step 6 input, geometry and map assertions.
- [ ] Repeat generation checks over three 20-row cycles and unmount.
      Baseline inner/nested 20, outer 1, projected 0, all zero on teardown.
- [ ] Link before/after sets, profiler gaps, rejected variants, code cost
      and remaining uncertainties. Keep native IME J1–J7, synthetic J7,
      D4, FLIP and release checks open unless independently verified.
- [ ] Update the overall design with retained changes and remaining gaps.
      Review the diff, local commits, working tree and production path.

Report in Japanese with measurements by lane, decisions, limitations,
document paths and local commits. Stop before Step 9. Do not push.
