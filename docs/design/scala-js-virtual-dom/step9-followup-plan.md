# Step 9 follow-up work order — Teardown, retention and delivery under load

Execute **9F–9I only** on `scala-js-virtual-dom` in the cotoami-remake
checkout. Work in [Desktop UI](../../../cotoami_desktop/ui). Design,
implement, test, measure, document and commit locally. Preserve existing
changes, historical evidence and the migration PR. Do not push, migrate
widgets, switch the production application or Timeline, or start Step 10.

## Starting point and scope

Read the [overall design](../scala-js-virtual-dom.md), [Step 9 work
order](step9-plan.md), [runtime contracts and reproduction](step9.md),
[controller](step4.md), [local delivery](step5.md), [retention](step8.md)
and [renderer](step8-followup.md) records. Follow the [performance
protocol](performance-checks.md) and [WebView checks](webview-checks.md).

Step 9 ended at 83d022b8. The [final measurements](step9-results/final.csv)
use d6d0a5df. At 200 rows runtime eager select/edit took 14–15/13–15 ms
and nested 4–5/4 ms. Eager build took 11–12 ms. Nested patch includes
deferred construction. Eager edit p95 rose by 1/0/1 ms relative to direct
delivery. In set 3, 61 of 100 eager edits crossed a 1 ms queue tick.
Those tests pick prepared frames, usually one message at a time. They
do not establish sustained input latency or production reducer cost.

Check branch, revision, history and working tree. Briefly explain the
sequence and trade-offs in Japanese, then proceed autonomously. Start
`step9-followup.md` here before changing behavior. Use English for code
comments and records. Record the baseline, failure contract, ownership
graph, timing endpoints, run order and acceptance criteria. Keep scripts
versioned. Save compact reports and sanitized raw traces under
`step9-followup-results/<revision>/<set>/`. Refuse reused output paths.
Exclude bundles, private paths, personal data and databases.

Run 9F then 9G before measuring 9H and 9I. Capture failing cases before
fixes and freeze the candidate revision for measurement. Keep one runtime,
one FIFO, sequential callback dispatch, direct effect offers, cede per
item and existing no-op, subscription and command semantics. Preserve
typed React callers and the React-free VDOM link. Keep vdom independent
of fui. No batching, coalescing, priority changes, selector tuning,
storage changes, new reuse boundaries or production profiling hooks.

## 9F. Continue teardown after failures

Can every acquired resource get one cleanup attempt even if another
disposer throws? Audit [Root](../../../cotoami_desktop/ui/src/main/scala/marubinotto/vdom/Root.scala),
Controller, Local, the renderer resource and Browser ownership together.
Today a throwing child can skip its siblings, parent, listener removal,
DOM detach and clearing of current. Remounting can hide this failure.

1. Add a recording tree with nested and sibling controllers, keyed groups,
   local targets, scoped parts, event bindings and external resources.
   Retain detached nodes and callbacks. Inject one and multiple failures
   at different depths. Exercise removal, kind replacement, failed update
   followed by release and explicit unmount. Keep a second root active.
2. Preserve connected child-first disposal and existing local target
   invalidation order. Continue independent cleanup after exceptions.
   Clear parts, callbacks, listeners, ownership bookkeeping and mounted
   references even when disposal or detachment fails. Prevent duplicate
   disposal on subsequent release. Do not silently swallow errors.
3. Specify deterministic primary and secondary error handling for a
   failing commit plus failing finalizers. Preserve the initiating error
   and make additional failures observable without duplicate reporting.
   Distinguish mount acquisition, awaitFailure, run propagation and
   release. Test a throwing reporter. Never resume a failed commit.
4. Inject failures before and after root assignment, including deferred
   construction after earlier siblings mounted, part resolution and
   controller mount. Track which resources were actually acquired.
   Clean reachable partial allocations without replaying the patch.
   Document any allocator-owned resources that never returned a handle.
   Avoid imposing full-tree snapshots on successful commits.

**Pass when** every registered cleanup was attempted once, later siblings
and ancestors ran in order, retained callbacks are inert, independent
roots survive and host ownership can be reacquired. Assert host contents,
live counts and listener behavior **before** remount. Distinguish attempts
from successful release of external resources. Record limits for hostile
DOM changes or a disposer that fails to free its own resource.

## 9G. Verify reachability after shutdown

Which references survive closure, and who owns each one? Trace
[RuntimeOf and Inbox](../../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala),
Browser listeners and host registry, dispatcher, supervisor, queue,
timer map, subscriptions, program, model, renderer and Local targets.

- Use tagged generations and instrumented resources. Compare retaining
  nothing, only view dispatch, only local submit, a detached DOM node,
  and the public runtime handle. Separately account for deliberately
  retained program closures, test logs and owner-held objects. Do not
  count a closed gate as proof that queued payloads are unreachable.
- Use Deferred barriers and bounded timeouts to hold a subscription
  finalizer, queued app payloads and local closures, a delayed dispatcher
  submission, debounce timer and in-flight command. Release through
  normal exit, cancellation, fatal failure and the 9F failure cases.
  Include late completions, stale callbacks and remount on the same host.
  Check admission closes before cancellation and unmount happens last.
- Repeat at least three cycles of 20 distinct generations. Record counts
  while live, after closure, after finalizers and after dropping the
  owner. Keep a positive retention control. Reuse the Timeline generation
  checks separately (inner/nested 20, outer 1, projected 0, zero on
  teardown). Do not change their inputs to improve these numbers.
- Break demonstrated unintended ownership paths at their source. Avoid
  draining work by executing it, unsafe casts or changes to public
  failure observation. If a retained runtime necessarily holds data,
  specify the lifetime contract and assess a smaller handle separately.

**Pass when** retained view/local callbacks cannot reach a disposed tree
or pending payloads through the runtime, no late work commits, and owned
registrations and live resources return to baseline. Separate structural
reachability, balanced counters and observed collection. Weak references
and forced GC are optional corroboration. Label unavailable heap or GC
evidence. List unverified paths explicitly.

## 9H. Measure delivery under load

Extend the [runtime probe](../../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/RuntimeProbe.scala)
and reporter. The existing JS runner infers IDs from pending array order.
For competing producers carry a unique ID from source through actual
offer and dequeue in test-only instrumentation. Do not infer FIFO from
timestamps, pending position or invocation order across fibers. Keep
local work out of application Msg. Confirm instrumentation does not add
an asynchronous boundary. Use gates to prove ordering before timing it.

| Scenario | Workload | Required checks |
| --- | --- | --- |
| Counter | Single and synchronous bursts of 10, 50, 100 | Exact state, delivery count, queue depth and drain time |
| Mixed | App → local → app and reverse, two functional increments, equal steps, removal and reopen | Branch identity, stale drops, offers versus commits, no extra app phases |
| Input | Numbered synthetic input at requested 8, 16 and 33 ms intervals | Intended versus actual event time, value, selection, last visible update |
| Competing producers | Input plus gated command results and subscription emissions simulating backend notifications | Admission order, per-source wait and progress, no lost or repeated IDs |
| Timeline | Fixed 20/200-row eager and nested frames, alternating select/clear and edit/base | Identity, membership, text, final DOM and same-reference skip versus forced equal |
| Shutdown | Release with a known backlog and active producers | Pending count, rejected or abandoned IDs, time to cleanup, no post-close commit |

Record source, event, offer attempt, admission evidence, take, update,
view, render return, local completion, scheduling, DOM observation and
next frame where applicable. Distinguish dispatcher delay, queue wait,
service, event-to-commit, first-to-last and last-event-to-final-DOM.
If exact admission time is unavailable report bounds. Account for
offers that never enter the queue. Do not attribute main-thread event
delay to queue wait. Check ordering and final DOM independently of
timing. Keep synthetic input separate from native IME evidence.

**Pass when** the reference trace and final state match for every
completed run, shutdown accounts for outstanding work and the report
identifies where delay accumulates. Flag repeated tail growth or lack
of progress. Recommend a separate scheduling experiment only if the
measurements justify one. Do not change scheduling here.

## 9I. Separate construction, reconciliation and DOM costs

Use the same posts, model sharing, dispatch replacements and predicates
as Step 9. Interleave direct and runtime eager controls with nested
lanes. Keep React normal delivery as a compatibility check with its own
observable endpoint. Never compare request return with synchronous commit.

- Reproduce Step 9 with its original timing hooks first. Separate outer
  construction, reuse checks, deferred VNode construction, matching and
  patch traversal, DOM operations, parts and controller notification.
  Account for nesting with exclusive intervals or clearly labeled
  inclusive totals. Never add overlapping intervals. Use aggregated
  counters when the clock cannot resolve individual calls.
- Separate timing from work counts. Record rows built, predicates,
  memo hits, creates, moves, writes, removals and controller calls.
  Compare against Step 8 behavior controls. Count temporary objects only
  where directly observable. Do not infer allocation bytes or GC from
  a slow sample. Quantify probe overhead with an uninstrumented control.
- Investigate the earlier eager regression and Step 9 edit p95 by set,
  order and phase. Check whether slow samples coincide with construction,
  waiting or patch work. Compare historical revisions only with matching
  fixtures and endpoints. Preserve contradictory results and reruns.

**Pass when** measured costs are ranked with uncertainty, deferred work
is distinguished from DOM work as far as the tools allow, and the next
experiment has an explicit rationale. A speedup is not required.

## Measurement and verification

Use attached optimized WKWebView. Record hardware, OS, WebKit, scale,
power, focus, idle cadence and clock precision. Run serially without
competing builds. Screen all cases briefly. Rotate lanes across three
independent sets of 10 warm-ups and 100 measured trials per primary
cell. Use the counter and mixed 50-item bursts for 9H and 20/200-row
select/edit for 9I. A burst is one trial. Report per-burst and per-item
distributions separately. Label smaller screens. Report n, median,
nearest-rank p95, max, failures, work and frame gaps per set. A frame
callback does not prove paint. Preserve failed runs with reasons.

From Desktop UI, use fresh sbt processes for different source sets.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly marubinotto.fui.* marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec'
sbt test
node --test src/test/js/*.test.js
sh src/test/js/runtime-link.sh
! grep -E 'node_modules/(react|react-dom)/' target/RuntimeProbe.json
```

- [ ] Version the new test entries, runners and reporters. Record exact
      invocations, source selection, revision IDs and expected traces.
- [ ] Repeat [Step 9 reproduction](step9.md#reproduction), including
      Vite, ordinary dist diagnostic exclusion, Step 7 and Step 8 controls
      and six optimized entries. Preserve dist/.gitignore. Explain any
      differences from 151 targeted tests, 248 Scala tests in 39 suites
      and 18 JS tests. Check both React compatibility and the VDOM metafile.
- [ ] Review 9F and 9G independently of performance. Record blockers
      before recommending migration. Keep whole-model retention, native
      IME J1–J7, synthetic J7, D4, FLIP and release checks open unless
      independently resolved.
- [ ] Update the overall design and link the follow-up record, evidence,
      rejected options and remaining risks. Review the production path,
      diff, local commits and working tree.

Report in Japanese with decisions, measurements, limitations, document
paths and local commits. Stop before Step 10. Do not push.
