# Step 9J–9N work order — Readiness for incremental migration

Plan only. Execute separately on `scala-js-virtual-dom` in
[Desktop UI](../../../cotoami_desktop/ui). Start from the
[9F–9I record](step9-followup.md) at c2e16cb7 and the
[overall design](../scala-js-virtual-dom.md). Check branch, revision,
history and local changes first. Preserve earlier evidence, unrelated
work and the migration PR. Document in English, report in Japanese and
commit locally. Stop at a decision. Do not push, migrate a production
subtree, switch Timeline or remove React.

## Decision to make

Can we authorize **one reversible, low-risk leaf** under the React host?
Keep separate decisions for Timeline, editing and the application root.
A defect shared by all leaves blocks entry. A risk confined to a later
surface must have a reproducer, an explicit exclusion and a named check
before that surface can move. If isolation is uncertain, block entry.

The attached [results](step9-followup-results/) give the priorities.

- A lightweight 50-item burst drained in 3 ms median, 4 ms p95. The
  reducer chose prepared frames. Keep one runtime, one FIFO, sequential
  callback dispatch, direct producer offers and cede per item. Defer
  scheduling experiments until representative work shows a problem.
- At 200 rows eager select/edit took 14/13 ms median, with 11 ms in
  construction. Nested took 5/4 ms but built 200 articles, checked 400
  predicates and retained 20 model generations in the edit fixture.
  Projected inputs yielded zero observable Models while still copying
  repository structures. Resolve the retention and construction
  trade-off together. A zero Model count alone is insufficient.
- Cleanup and callback isolation passed. Preserve those tests. No heap,
  physical IME, paint or release conclusion follows from them.

Start 9J first. Prepare native fixtures and schedule manual checks early.
Run 9K before profiling its candidates in 9L. Run 9M independently,
then review all evidence in 9N. Keep measurement runs serial.

## 9J. Define the first boundary and its rollback

1. Inventory actual mounted reads, callbacks, local state, context and
   effects of two candidate leaves. Start with the [mounted DOM
   audit](step9.md#mounted-dom-audit). Prefer static or single-action
   content with stable ownership. Exclude editors, global hotkeys,
   portals, list geometry, animation, native widgets and persistence.
2. Pick one candidate by path and call site. Specify its input type,
   semantic HTML, accessibility, event propagation, key and dispatch
   lifetime. Identify the existing React implementation as the fallback.
   Specify how to revert without losing state or leaving two DOM owners.
3. Build a **test-only** faithful example through the existing bridge
   and an independent direct root. Compare with the React reference
   under normal delivery. Check mount, unchanged parent, replaced send,
   reordered siblings, disabled actions, keyboard activation, repeated
   removal/reopen and stale callbacks. Include two roots and injected
   setup/update/cleanup failures. Check host contents before reuse.

**Pass** when the selected leaf has an explicit contract and rollback,
one action per supported activation, equivalent accessible output, no
stale delivery and balanced resources. Record any untested native behavior.
If no leaf can be isolated, stop the migration recommendation and name
the smallest prerequisite. Continue independent investigations.

## 9K. Bound retained data and reduce repeated construction

Use [Step 8](step8.md), [renderer controls](step8-followup.md),
TimelineSlice, TimelineProjection, SectionTimeline.Row and
TimelineRetentionSpec. Keep the historical fixtures unchanged.

1. Reproduce inner/nested 20, outer 1, projected 0 and teardown 0
   over three cycles of twenty edits. Track distinct generations of
   repository maps, unrelated sentinel entities, context, dispatch
   closures and viewer targets separately. Include positive retention
   controls, pending work, owner drop and a held runtime. State which
   JS closure edges are opaque. Distinguish observed fields, resource
   counts and actual collection.
2. Trace why editing one body rebuilds all 200 article shells. Attribute
   misses to changed inputs by field. Separate necessary changes such
   as selection-dependent controls from incidental identity changes.
   Measure row resolution, projection, equality, shell and body work
   using target-only copies. Count copied entries and temporary
   collections only where directly observed.
3. Compare eager, nested and existing projection with a test-only
   explicit immutable article input. Enumerate dependencies before
   changing predicates. Include missing and restored parents, roots,
   reposts, permissions, selection, theme, time, language, editing,
   map state, dispatch replacement and resource paths. Keep callbacks
   current without capturing historical contexts. Change one variable
   per experiment. Reject global caches and unbounded per-ID history.
4. Differentially replay the existing seeded tests and targeted
   invalidations against eager output. Verify text, membership, DOM
   identity, focus, selection, event payloads, independent disclosure
   and viewer teardown. Record contradictory results and rejected designs.

**Pass for a Timeline candidate** requires no obsolete whole-model or
unrelated repository generations reachable through mounted row inputs,
bounded per-occurrence state, zero owned resources after teardown and
behavioral equivalence. Explain any retained shared objects. A cheaper
predicate that misses a required update fails. If no design qualifies,
keep Timeline excluded and retain the measured controls for 9L.

## 9L. Measure real update work and delivery

1. Keep the [prepared-frame control](step9-followup.md). Add a separate
   deterministic replay using the real message and update path from
   [Main](../../../cotoami_desktop/ui/src/main/scala/cotoami/Main.scala).
   Trace initialization dependencies first. Where native effects prevent
   isolation, use the narrowest actual reducer, label omitted phases and
   verify full behavior in the release app. Use disposable fixtures,
   recorded synthetic results and controlled effect boundaries. Avoid
   live accounts, real notifications and writes to user data.
2. Exercise selection/clear, edit acknowledgement, prepend, unrelated
   repository notification and draft publication. Include input at
   8/16/33 ms with command and subscription results gated **during**
   the burst. Prove overlap and progress by source IDs. Repeat release
   with admitted backlog. Validate model and final DOM against an
   independent reference. Preserve local work outside application Msg.
3. Report intended and actual events, offer bounds, dequeue, reducer,
   subscriptions, view, reconciliation, DOM observation and next frame.
   Separate first-to-last drain from per-item tails. Preserve slow
   samples with their phase breakdown and order. Compare normal React
   at a common observable endpoint. Do not equate request return,
   synchronous patch, frame callback or paint.
4. Screen 20/200/1,000 rows. For primary select/edit and mixed input
   at 20/200 rotate three independent sets of 10 warm-ups and 100 trials
   on attached optimized WKWebView. Keep 1,000 as stress. Measure work
   counts separately, include a clean link and report n, median,
   nearest-rank p95, maximum, failures and frame gaps per set.

**Pass** requires exact delivery and reference state, no post-close
commit, and a phase-level account of repeated stalls. If delay grows
across sustained bursts in multiple sets, first distinguish event-loop
delay, service time and queueing. Propose a separate scheduling study
only for demonstrated queue pressure. Keep production scheduling unchanged.

## 9M. Resolve interaction risks and establish release evidence

Follow [WebView checks](webview-checks.md), [Step 6 geometry](step6.md#geometry-decision)
and the [performance protocol](performance-checks.md). Record baseline
and candidate failures separately. Reproduce before attempting fixes.
Use isolated test implementations. File any required production React
fix as separate work.

| Surface | Required evidence before moving that surface |
| --- | --- |
| Editing and shortcuts | Reproduce synthetic J7 unintended submission. Test composition, confirmation and settled shortcuts separately, including duplicate events and stale visits. Run physical Japanese J1–J7 on the release reference and applicable candidate. Verify persisted text and exactly one intended submit on disposable drafts. |
| Scroll ownership | Reproduce D4 loss of 350 px. Restore the same row and offset for the same timeline, isolate other timelines and verify horizontal reveal after asynchronous loading. Include stale retries, remount, focus and cancellation. |
| FLIP and layout | Compare a caller snapshot before the first root write with final connected geometry. Include preceding sibling changes, local expansion, image decode, rapid reorder, deletion, reused IDs, interruption and reduced motion. Skip motion safely on invalidation. Require evidence before adding a renderer-wide lifecycle phase. |
| Release | Verify the existing React release fixture and reproducible build. Record original and optimized baseline availability and comparable endpoints. Run P5/P7/P8 first, then P1–P9 as applicable. Use fresh performance copies for independent write sessions. Keep missing native and paint evidence open. |

Apply the existing p95 budgets at 20 and 200 posts. P3/P4 and each
P8 direction 100 ms, P5/P7 50 ms, P6 33 ms. Report P6 frame intervals
over 50 ms. Use the protocol's exact endpoints and exceptions. A
test-only slice cannot pass a release budget. If hardware, Japanese
input, fixtures or a matching build are unavailable, record the precise
blocker, remaining manual steps and affected decision. A production
candidate comparison belongs to its later reversible trial.

## 9N. Verify and decide

- Start `step9-readiness.md` before implementation. Freeze source sets,
  revisions and thresholds before timing. Save versioned runners,
  sanitized raw traces and compact reports under
  `step9-readiness-results/<revision>/<set>/`. Reject reused paths.
  Freeze runner files during execution. Preserve failed attempts and
  rerun in fresh directories. Exclude bundles, private paths and databases.
- From Desktop UI repeat [9F–9I verification](step9-followup.md#reproduction)
  with fresh paths and sbt processes. Run targeted and full Scala tests,
  Node tests, ordinary Vite with dist/.gitignore preserved, diagnostic
  exclusion, React compatibility, React-free VDOM metafile, Step 7/8
  controls and six optimized entries. Explain changes from 161 targeted,
  258 Scala tests in 40 suites and 18 JS tests. Repeat load or renderer
  comparisons for affected paths. Review production diff and working tree.
- Publish a decision table for the first leaf, Timeline, editor,
  BrowserShell, root switch and React removal. For each give evidence,
  unresolved failures, rollback and next check. Update the overall design.

**Entry rule.** Recommend a first-leaf trial only after 9J passes,
9K–9M have recorded outcomes and exclusions, the release reference is
reproducible, compatibility checks pass and no unresolved shared risk
affects that leaf. Otherwise recommend holding Step 10. Keep Timeline
blocked on 9K, representative delivery and list behavior. Keep editing
and BrowserShell blocked on applicable native checks. Root switching,
dependency removal and post-removal release comparisons remain later
Step 10 decisions. Report in Japanese and stop before changing production.
