# Step 8 work order — Optimize rendering before runtime integration

Execute **Step 8 only** on `scala-js-virtual-dom` in the cotoami-remake
checkout. Work in [Desktop UI](../../../cotoami_desktop/ui). Design,
implement, test, measure, document and commit locally. Preserve subsequent
work and the existing migration PR. Do not push, switch the production
Timeline or start Step 9.

## Question and evidence

Can mounted subtree reuse bring the Scala.js Timeline close to or ahead
of optimized React on common updates while preserving predictable local
delivery, bounded memory and a small renderer? Determine which savings
come from skipping construction, reconciliation, controller walks and
repository invalidation. A decision to keep the renderer eager or to
pause migration is a valid result.

Start with the [overall design](../scala-js-virtual-dom.md), especially
structural sharing, Steps 7–10 and the decision criteria. Read the
[Step 7 record](step7.md), [raw sets](step7-results/), [Step 2 predicates](step2.md),
[renderer](step3.md), [bridge](step4.md), [local delivery](step5.md),
[browser findings](step6.md), [WebView checks](webview-checks.md) and
[performance protocol](performance-checks.md). Older records use the
previous numbering. Runtime integration is now Step 9 and application
migration is Step 10.

Step 7 ended at `7ba28d63`. The table gives ranges of three set medians
in ms for 200 mounted rows, with two warm-ups and eight trials per set.
These are exploratory synchronous slice measurements. The body variant
reused constructed VNodes and still reconciled descendants.

| Operation | Optimized React | Hosted eager | Direct eager | Hosted body | Direct body |
| --- | ---: | ---: | ---: | ---: | ---: |
| First select | 4 | 16–19 | 15.5–17.5 | 6 | 5–5.5 |
| Last clear | 3–4 | 16–19 | 14–17 | 5–5.5 | 5 |
| Equal parent submission | 0–0.5 | 16.5–18.5 | 15–16.5 | 5–5.5 | 5 |
| One repository edit | 3 | 16–17.5 | 15–15.5 | 5 | 5 |
| Replace dispatch | 14 | 16–19 | 15–17.5 | 15.5–17 | 15–15.5 |
| Change theme | 13.5–14 | 17–19 | 14.5–17 | 15–17 | 15–16 |
| Prepend | 3 | 16–17 | 15.5 | 5–6 | 5 |

- First select and last clear affect every toolbar. Row-only reuse still
  parsed all 200 bodies. Body reuse reduced that to zero and a repository
  edit to one. Dispatch and theme invalidated all bodies in every lane.
- [Equal row hits](step7-results/profile.log) avoided article calls but
  still patched 10,201 nodes. The plain list had no controller walk.
  [One local disclosure](step7-results/profile-viewer.log) with a diagram
  in 20 rows patched seven nodes, mounted nine, resolved 1,030, visited
  91 during ancestor discovery and finished 17. Counts alone do not
  establish elapsed cost.
- At 1,000 rows direct body reuse still took 41–44.5 ms on select versus
  25–27 ms React. Each set had only two measured trials. At 20 rows
  several differences were within clock resolution. No consistent material
  bridge penalty was established at 200. Repeat matched cells before
  attributing a change to a renderer or the bridge.

## Boundaries and deliverables

1. Check branch, history and working tree. Preserve the plan and other
   changes. Do not inspect or depend on a separate scalafui checkout.
   Briefly explain the experiment sequence and trade-offs in Japanese,
   then proceed autonomously. Use English for code comments and records.
2. Start `step8.md` here. Record the baseline revision, hypotheses,
   acceptance rules, failed attempts, decisions, exact commands and gaps
   as work progresses. Keep reproducible runners, compact per-set reports
   and linked raw data under `step8-results/`. Preserve prior results.
   Exclude generated bundles, databases and private data.
3. Keep production fui Program, Runtime and the default React entry
   unchanged. Keep `marubinotto.vdom` independent of React, fui, Cotoami
   and widgets. Preserve eager callers. No scheduler, batching, virtualization,
   runtime queue, Hook system, global registry or unrelated application work.
4. Use the same single bridge outside `.posts`, keyed post sections and
   resolved originals. The application owns state, permissions and message
   destinations. Controllers own attached resources. Local.Kind owns
   independent presentation. Drain test work outside events and commits.
   Leave real IO, error routing and shutdown to Step 9.
5. Keep each phase independently measurable and removable. Stop a variant
   on stale behavior, leaks or unjustified complexity. Preserve the failing
   case and evidence. Remove rejected implementation APIs.

## Baseline and source map

From Desktop UI, reproduce the [Step 7 commands](step7.md#reproduction-and-verification)
before optimizing. Capture current optimized React, hosted and direct
eager, row-only and body-only construction controls. Confirm article and
body counts, mutation records and controller visits. Explain drift.
Use a separate output directory for new sets. Check the standalone
esbuild input graph for React. Preserve the test-only translation workaround
and disclose it. Keep diagnostic source copies out of ordinary builds.

| Inspect | Purpose |
| --- | --- |
| `src/main/scala/marubinotto/vdom/{VNode,Root,Controller}.scala` | Mounted identity, ranges, reconciliation, local targets, parts and final order |
| `src/main/scala/cotoami/subparts/{SectionTimeline,PartsCoto,ToolbarCoto}.scala` | Row.reusable, sameContent, permission checks and consumed repository data |
| `src/test/scala/cotoami/subparts/Timeline*.scala` | Frame, eager slice, old construction experiments, Markdown, browser ports and seeded oracle |
| `src/test/scala/marubinotto/{react,vdom,examples,rendering}` | Bridge, memo controls, small keyed regression, controller and local delivery suites |
| `src/test/js/timeline*.{sh,js,mjs}`, `src/test/swift/BrowserProbe.swift` | Full links, instrumentation, sampling, reports and attached WebView |

## 8A. Skip reconciliation below a mounted hit

Begin with a failing counter test. Today an unchanged row still patches
its descendants. Require zero descendant view calls, VNode and handler
construction and descendant patches on a hit. Count work above the
boundary separately, including fresh Row records, key matching, lookups
and comparisons. Do not require constant time for a submitted list.

- Prototype a small opt-in, typed boundary with stable view identity,
  explicit inputs and equivalence. Decide before building descendants.
  Resolve the original before comparison. Start with exactly
  `Row.sameContent` and `Row.reusable`. Keep renderer policy generic.
  Compare body-only, article-only and nested article/body boundaries
  independently. Defer a list boundary until residual costs justify it.
- Store reuse state on the live mounted occurrence. A discarded React
  render must never advance it. Define behavior on failed comparison,
  construction or commit. Test interrupted or superseded submissions,
  conditional removal, host key changes, two roots and same-key reopening.
  Never use the Step 7 mutable previous-frame map as a commit record.
- Match the normal keyed or positional identity plus boundary kind.
  A move can retain a range. A changed key or incompatible kind must
  dispose exactly once. Cover empty, text, element and group output,
  mixed siblings and changing range length. Never silently ignore changed
  children, controller inputs, handlers or dispatch.
- Exercise an outer miss with inner hits and an outer hit after a local
  update. Toggle beneath a skipped article, move it, submit an equal root,
  invalidate the article and then the body. Preserve current local state,
  DOM identity and focus. Queue work, remove and reopen the same key,
  then drain. Reject the old target before evaluating its transition.
  Preserve messages already offered and route new events to the current
  destination exactly once.
- An equal parent may still contain live controllers. Initially preserve
  all required resolve and finish work, including discovery of controllers
  hidden by a hit. Verify scoped parts, refreshed callbacks, ancestor
  notifications, unrelated lifetimes and final postorder. Measure retained
  walks explicitly before attempting 8B.

## 8B. Measure and bound controller work

Compare plain lists, sparse diagrams, many controllers and nested local
boundaries. Vary update position and list size. Time reconciliation,
reference resolution, ancestor discovery, notifications and browser work
separately. Measure the no-controller path and mount/disposal overhead.

If walks materially contribute, try one change at a time, such as a
subtree controller count, parent links or invalidating affected part
scopes. Include the cost of maintaining metadata across moves, removals
and local replacements. Check controller input changes with unchanged
children, changed children under a retained controller, part rebinding,
last controller removal and the first controller created by local work.
Prove equivalent observable order and cleanup against eager traces.
Preserve required measurements after outside layout changes. An equal
VNode does not imply unchanged geometry. Keep the Step 6 pre-write
snapshot issue separate. If time savings are negligible, retain the
simpler traversal and document why.

## 8C. Test structural sharing at the application boundary

Start from the [input audit](step7.md#input-audit-before-construction-experiments).
For every consumed value record its producer, consumer, equality rule,
invalidation and test. Compare broad predicates first. Then try narrower
inputs in both React and VDOM, holding the renderer strategy fixed.

- Include post and original references, parent content and order, author,
  node privileges, Ito and pin state, Cotonoma labels, selection membership
  and any-selection, busy flags, focused location, dialog flags, traversal,
  day, zone, language, theme, resource paths and dispatch. Equal IDs and
  timestamps can hide changed data. Avoid retaining an entire Context
  through a selector, event closure or previous input.
- Change each branch independently. Include a negative control with an
  unrelated repository entry, missing then resolved originals, two reposts,
  equal-timestamp replacement and a parent-only edit. Confirm selected
  controls on other rows and current message payloads. Measure selector
  work, derived collections and allocation before any hit.
- Compare retained output with an independent eager root after each
  delivery using seed 701 and additional recorded seeds. Mix repository
  edits, reordered rows, pending resources, local transitions, callback
  replacement and teardown. Check identity separately from output.
  Track how many distinct model generations remain reachable after
  sequentially editing every row, repeated cycles and unmount.

## 8D. Evaluate the migration decision

Freeze lanes and endpoints before timing. Use identical model references,
content, controls, CSS, viewport, fonts, media, theme, motion and preparation.
Record loaded, resolved, mounted and visible counts. Keep the Step 7 mixed
viewer fixture separate from numbered rows. Describe remaining differences
in the control projection, accessibility, viewer and production list owner.
Compare each retained variant both directly and under React. Use matched
React selectors for 8C and preserve the optimized production control.

| Stimulus | Evidence needed |
| --- | --- |
| Equal parent and unrelated draft | Separate a runtime skip from a forced commit. No article or body construction or patches below valid hits. |
| First select, add, move, deselect, last clear | Correct membership, other controls, focus and messages. Zero unchanged Markdown parses. |
| Edit, prepend, append, reorder, remove | Work proportional to invalidated descendants where possible. Retain unaffected occurrences and count remaining list work. |
| Dispatch, theme, locale and permission changes | Current output and destinations. Measure full misses and compare overhead with eager. |
| Disclosure, image and Mermaid | Test queued and late results, failure, decoded replacement while open, fit, zoom, focus return and balanced resources. |
| Focused moves, scrolling and rapid prepends | Preserve range 1..3, list-relative geometry and final offsets. Record same-length behavior and unresolved FLIP gaps. |

Use fullLinkJS and attached foreground WKWebView at 900 × 800. Rotate
lane order and record build, hardware, OS, WebKit, scale, cadence and power
conditions. Separate counters from timings. Record parent preparation,
construction, React submission, nested commit and effects without counting
nested intervals twice. Measure normal delivery separately from flushSync.
Use dedicated allocation, retained heap, GC, layout and paint traces where
available. Report unavailable metrics and instrumentation overhead. A count
of cached entries cannot establish retained bytes.

Follow [performance-checks.md](performance-checks.md) for sampling and
budgets. For repeatable comparisons at 20 and 200 use three independent
sets of 10 warm-ups and 100 measured trials per cell. Treat 1,000 as
stress. Keep failures and timeouts. Report per-set n, median, nearest-rank
p95, maximum, failures, work counts and missed frames where applicable.
Label undersampled cells exploratory. Update the Step 7 reporter's fixed
sample counts in a separate runner or parameterize them without changing
historical results. Use the Step 7 exploratory signal of at least 20%
and 5 ms median change across sets. Inspect tail regressions separately.
Treat sub-resolution differences as inconclusive.

Target parity or better for selection and single edits, negligible work
below unchanged boundaries and no material regression on full misses.
Assess correctness, latency, retention and maintenance separately. For
native decisions preserve P3/P4 and each P8 direction at 100 ms p95,
P5/P7 at 50 ms and P6 at 33 ms for 20 and 200 rows. Respect P1/P6/P7
sampling exceptions. Slice timings cannot establish native budgets.
Only use disposable fixtures for release comparisons. Without matched
end-to-end runs with persisted checks, withhold a switch recommendation.
Keep native IME J1–J7 open unless physically verified and preserve the
synthetic J7 and D4 findings.

## Verification and completion

From Desktop UI run focused suites during development. With diagnostic
flags unset, use fresh sbt processes for different source sets. Preserve
tracked `dist/.gitignore` across Vite builds.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt test
node --test src/test/js/render-metrics.test.js src/test/js/interaction-ports.test.js
yarn run build
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
```

Replay the isolated Step 3 entry and Step 7 optimized lanes using the
[recorded commands](step7.md#reproduction-and-verification). Document
exact additional commands for each Step 8 lane and report. Check ordinary
bundles exclude diagnostics. Step 7 passed 197 Scala tests in 36 suites,
18 JS tests and six prior optimized entries. Preserve the small mutation
sequence 0/1/1/1/2/4, focused moves 1..3, drag 90, offsets 91/17/91 and
the Step 6 input, geometry and map assertions. Investigate differences.

- [ ] Baselines reproduced and construction savings isolated from patch savings.
- [ ] Nested hits, local state, current callbacks, resource races and teardown verified.
- [ ] Traversal costs measured and each retained optimization justified.
- [ ] Equivalent React inputs, seeded oracle and retention evidence reviewed.
- [ ] Per-set results, limitations and rejected alternatives linked from step8.md.
- [ ] Overall design updated with a decision to proceed, revise or pause.
- [ ] Diff, local commits, working tree and unchanged production path reviewed.

Report in Japanese with measured results by lane, remaining uncertainties,
document paths and local commits. Stop after Step 8. Do not push.
