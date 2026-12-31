# Step 9F–9I

Clean scala-js-virtual-dom 6c9457e6 after 83d022b8. Historical d6d0a5df
runtime 200-row select/edit medians 14–15/13–15 ms eager, 4–5/4 nested.
First reproduce cleanup loss, then audit shutdown, freeze probes and
rotate attached runs before compatibility checks. Require connected
postorder, one attempt per acquisition, inert retained callbacks and
empty hosts before reuse. Preserve the first failure and attach subsequent
cleanup failures in encounter order. No retry or successful-tree copy.

Host registry → renderer → Root → occurrences → parts, live controllers,
event handlers and local cells. Browser listeners → runtime → program,
model, failure signal, queue, supervisor and timers. View callbacks →
inbox → dispatcher and queue until close. Local submits → target → cell
and enqueue until disposal. Check ownership separately from GC.

Measure event through render return or local completion, independently
verify DOM and next frame. Require exact IDs and final state. Separate
offer bounds, service, eager construction and inclusive patch. Rotate
three sets of 10+100 for bursts and Timeline, keep counts separate.

## 9F — failure review

At 6c9457e6 with TeardownSpec added, all six red cases failed
(`sbt 'testOnly marubinotto.vdom.TeardownSpec'`). Removal, unmount,
kind replacement, mount and update lost cleanup or propagated another
exception. A failed deferred sibling left a usable local submitter.
e8379066 passed 158 targeted tests. The fixture holds a second root,
a keyed group, a scoped input and retained event, controller and local
callbacks. Two children throw after releasing their counted resources.
The expected attempt order is a,b,p. Kind takeover still releases the
old binding before patching its children. Disposal closes local targets
before descending. The host is checked before any new mount.

Root journals new occurrences only. A failed commit blocks further work
until unmount. MemoSpec now checks rejected builds on independent roots
and rejects resumption. Unmount visits published and unpublished entries,
deduplicating disposal and detach independently. It clears partial parts,
listener destinations and root references even on failure. A failed
allocator gets no dispose call without a returned instance. Its sender
is disconnected. A throwing mount has a live handle and gets dispose.
A failed render remains owned until release. A failed unmount alone
throws its first exception. Subsequent cleanup errors are suppressed on
the first error in encounter order. Recovery does not replay patches.

The mount Resource unwinds failed initialization. awaitFailure signals
the fatal loop error before owner release. run reports once, fallback
logging protects propagation from reporter failure. Root attaches later
errors to its recorded commit exception during release. For errors
outside Root the VDOM Resource attaches unmount failure on an errored
scope exit. A caller that observes awaitFailure and exits successfully
can separately get a release error. Check suppressed errors after
finalization. Arbitrary external Resource implementations retain their
own Cats Effect semantics. A hostile DOM can prevent physical detach,
and an external disposer can fail before freeing its resource. One
attempt cannot guarantee either outcome.

## 9G — reachability review

Before 2fa3fda2 the public handle owned state, renderer, queue, timer
map, supervised work and subscription fibers directly, even after inbox
closure. Draining by executing stale work would violate shutdown. Move
these into a private resource-owned Session. The session references the
handle in one direction. Keeping the handle retains program, reporter,
failure signal (including any attached errors) and disconnected inbox.
Independent data captured by those objects remains owner-held. A release
action or a running fiber can also retain the session. Drop allocated
pairs after release. The view callback only needs Inbox. The local
submitter only needs Target. Controller sends now use a separate receiver
so a retained send need not own the Instance. Removed browser push and
popstate listeners and the host registry release their respective roots.

159 targeted tests passed. Six paths × three cycles × twenty generations
use normal exit, cancellation, fatal update and throwing disposal. Live
controller count 1 per mount, 0 after release and owner drop. No late
updates. At cycle end 0 retained callbacks for none and 20 for each
other path, then 0 after dropping test ownership. The positive control
reads each retained program's original generation. The separate gated
command test observes the mounted 0 while cancellation waits, then the
empty host. The subscription-finalizer barrier holds 1/0 across admission
closure with queued local and app work. A delayed dispatcher admits 2
before 1 and rejects 3. Debounce and command cancellation are independent
of the retained callback matrix. Unmodified TimelineRetentionSpec reports
20/20/1/0 for inner/nested/outer/project each cycle and zero after teardown.
These are structural arguments and balanced registrations. We did not
inspect opaque JS closure environments, native references, transitively
retained exception data or heap collection. No forced-GC evidence.

## Reproduction

Application/runtime candidate 2fa3fda2. Baseline probe 4c7e10cf.
Freeze additional load and cost hooks/reporters at c9363b11, with no
Scala change. The cost prelude in timeline-run.sh is disabled for baseline.
Run from cotoami_desktop/ui on macOS with the window visible. Each
invocation creates a fresh directory or fails. Do not reuse a directory
for reruns. The scripts unset profiling flags and run fresh sbt processes.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK LOAD_TRACE COST_TRACE
mkdir target/4c7e10cf
caffeinate -di sh src/test/js/followup.sh target/4c7e10cf/baseline baseline
mkdir target/c9363b11
caffeinate -di sh src/test/js/followup.sh target/c9363b11/load load
caffeinate -di sh src/test/js/followup.sh target/c9363b11/cost cost
node src/test/js/cost-report.mjs target/4c7e10cf/baseline target/c9363b11/cost > target/c9363b11/cost/phases.csv
caffeinate -di sh src/test/js/followup-checks.sh target/check9
```

RuntimeProbe uses timeline.sh's standalone lazy translation copies and
target/runtime/Runtime.scala. Only the cost link also replaces Root and
TimelineSlice and wraps selected DOM methods inside WKWebView. All use
fullLinkJS, minified esbuild and the attached Swift Timeline runner,
900 × 800 at 2×. Apple M5 Pro, macOS 26.7.1 (25G241), AC, WebKit
21624.5.1.11.3. Foreground at start and lane close, no continuous
monitor. Performance clock steps about 1 ms, idle frames usually 16–17
ms after startup. No simultaneous builds during measurements. Separate
observer screens. Report milliseconds, median, nearest-rank p95 and max,
no trimming. A frame callback is not evidence of paint. The baseline
retains Step 9's coarse endpoints. Overhead here is incremental against
that control, not an estimate of all JS instrumentation.

### 9H — [load traces and report](step9-followup-results/c9363b11/load/)

The existing gated Inbox test establishes direct admission before a
delayed callback. In the load copy the application String is its source
ID and actual Local.Work objects key a test map cleared on close. The
existing IO.defer records offer attempt. A synchronous map on offer
completion records accepted IDs. No extra async operation, queue or
cede. Extra instructions and IO nodes can affect auto-yield. Acceptance
is an upper time bound, not a linearization hook. Compare actual
completion order and unique take IDs, independently check single-source
FIFO, counts, DOM, button identity and input selection. No inference of
cross-fiber invocation order. Peak is observed accepted minus taken,
including potential handoff. Wait is bounded by take minus completion
(clamped to zero) and take minus attempt. Service ends at render return
or local return. Drain spans first event through final service. lastDOM
starts at the last event. Frame is measured from final observation.
Local equal and stale deliveries may return without patching.

Three 10+100 sets, counter/mixed then mixed/counter then counter/mixed.
Each 50-item burst ends at another 50/0 or 25/25. Both lanes drain
in 3 ms median and 4 ms p95 in all three sets. Maxima 8/5/8 and
11/5/6 respectively. Observed peak 49. Per-item median 2 ms, p95
3–4 ms. Dispatcher and waiting dominate at this resolution (service
p95 0). No repeated tail growth or starvation. No scheduler change
justified for this workload.

Single screens: 1/10/50/100 app events drained in 1/2/5/5 ms.
The branch sequence includes both interleavings, equal work, removal,
queued stale work and a new target at zero. Numbered synthetic input
(20 per interval, 8/16/33 ms) had event lateness p95 4/4/4 ms and
event-to-commit p95 1/1/1 ms. In the gated run 10 subscription and
10 command IDs preceded 20 input takes. The first input arrived while
commands were pending. Per-source p95 2/2/1 ms. This short overlap
does not establish long-term fairness or native IME behavior. Shutdown
requested after the first completion admitted 70, completed 1, abandoned
69 and rejected one late dispatch. Release took 2 ms. No post-close
commit. Source IDs and ordered arrays are preserved for independent
accounting.

### 9I — [baseline](step9-followup-results/4c7e10cf/baseline/) and [cost link](step9-followup-results/c9363b11/cost/)

Each set uses 20 then 200 posts. Direct eager, runtime eager, direct
nested, runtime nested in set 1. Reverse in set 2. Nested pair first
in set 3. Same-reference skip, forced equal, dispatch replacement and
mutation screens precede select/clear/edit/base × 10 warm and 100 measured
cycles. Membership and restoration checks include final article identity.
Same posts, immutable frames and predicates as Step 9. No production
reducer or storage. Synchronous event to render return, with DOM check
and next callback separate. One callback producer here, no competing-ID
inference. Never compare a React request return to this endpoint.

| Runtime event to commit | Median by set | p95 by set | Maximum by set |
| --- | --- | --- | --- |
| 200 eager select | 14/14/14 | 18/17/16 | 21/23/18 |
| 200 eager edit | 13/13/13 | 18/16/16 | 21/43/17 |
| 200 nested select | 5/5/5 | 6/6/6 | 7/6/7 |
| 200 nested edit | 4/4/4 | 5/5/5 | 6/6/5 |

20-row edit medians 2 eager and 1 nested throughout. At 200 eager,
outer build dominates at 11 ms vs patch 3 select and 2 edit. At 200
nested, outer build generally measures zero ticks. Inclusive reconciliation
is 5/4, with 2 ms of deferred construction in each. Predicate and
wrapped DOM operation medians round to zero, even with nonzero work.
The clock cannot reliably rank those calls. No controller notifications
or part passes in these static cells. No timings inferred from counts.
Reconciliation contains matching, patch traversal, memo checks, deferred
builds and DOM work. Do not sum it with the inner intervals. Method
wrappers cover creation, insertion, removal, attributes, text, style and
selected live properties, excluding listener changes and layout. No
allocation bytes, JIT attribution or GC intervals. Across 48 matched
set/size/lane/operation medians the incremental probe delta was zero in
42, −1 in two, +1 in three and +0.5 in one. Different runs introduce
noise. No consistent small speedup can be inferred.

At 200 nested select/edit, 400 predicates, 200/199 hits, 200/201 deferred
builds, 200/200 articles and 0/1 bodies vs eager 200/200 bodies. Matching
scratch 199/1, element creates 398/0, moves 0/0, removals 199/3, text
writes 1/1, wrapped operations 2192/4 and mutation records 401/4.
Counts come from separate one-trial observer runs. The timed cost link
also pays counter overhead. See [phase report](step9-followup-results/c9363b11/cost/phases-rounded.csv).
The earlier phases.csv used unrounded differences for tick classification.
Keep it for provenance. Floating point differences just below 1 ms
need rounding before comparing clock ticks.

[Matched tails](step9-followup-results/4c7e10cf/baseline/tails.csv)
use the same 200-row sequence and endpoints. Runtime eager edit p95
minus direct was +1/0/+1 at d6d0a5df and +1/+1/0 here. Queue ticks
3/16/61 then 17/9/4 per hundred, despite the same lane positions.
Among the five longest new edits, 3/2/0 crossed a queue tick, with
median builds 16/14/13. The 43 ms runtime edit included 40 build, 2
patch and 1 wait. Direct select reached 78 with 75 build in set 1.
This preserves the [Step 8 contradiction](step8-followup.md#eager-regression-check).
Its paired eager build regression did not uniformly appear in other
controls. Different replay protocols prevent pricing that change from
these runs. Investigate row construction with projected inputs and
matched retained-generation controls next. A queue policy experiment
would need evidence from heavier real reducers or sustained contention.

## Compatibility and remaining risk

[Checks at 9d970aa8](step9-followup-results/9d970aa8/tests/) passed
161 targeted tests in 19 suites and 258 in 40 overall. Added eight
TeardownSpec cases and two RuntimeSpec cases since Step 9. The last
two teardown tests independently exercise an allocator that publishes
its sender before throwing and DOM listener removal plus detach errors.
The latter deliberately leaves one connected button. Its callback is
inert, siblings are removed and neither failed action repeats. JS 18/18.
Ordinary Vite passed with warnings, dist/.gitignore restored and no
diagnostic markers in dist JS. Fresh runtime link 2,076 metafile inputs,
zero react or react-dom paths. No production Timeline, widget, reducer,
storage, command scheduling or React entry switch.

While adding a control mode, editing the shared shell runner during an
active secondary Step 7 replay interrupted the shell at a closing brace.
[Partial traces](step9-followup-results/9d970aa8/interrupted/) excluded.
The completed primary traces preceded that edit. Checked shell syntax
and reran the entire regression and entry block serially at 21fc2c07.

```sh
mkdir target/retry9
sed -n '/^sh src\/test\/js\/runtime-regression/,$p' src/test/js/followup-checks.sh >target/retry9/run.sh
dir=target/retry9 caffeinate -di sh -e target/retry9/run.sh
caffeinate -di sh src/test/js/runtime-control.sh target/retry9/clean
node src/test/js/runtime-tails.mjs
```

[Regression](step9-followup-results/21fc2c07/regression/) includes
38 traces, Step 7 sets and experiments, Step 8 work, viewer and layout
controls and React normal delivery. renderer-work.mjs matched 180
records against Step 8 after excluding matching diagnostics. Six
optimized entry traces match step9-results/entries.txt byte for byte.
React select 20-row screen n=8 median 16 ms p95 18 to observed DOM.
This endpoint includes waiting for observation.

Use `node src/test/js/followup-archive.mjs SOURCE NEW_DIRECTORY` on a
fixture directory with a fresh destination and existing parent. The
archiver validates fixture event logs and excludes build products.
Run the tails reporter after archiving the baseline. Regenerate the
rounded phase report with the current cost-report.mjs. Only aggregate
test lines and fixture entry traces are retained from build logs.

The [clean control](step9-followup-results/21fc2c07/clean/report.csv)
keeps the same caller endpoints with no internal runtime or renderer
instrumentation. One additional set of 10+100 in set 1 order. Baseline
minus clean median was 0 in 15 of 16 cells and −1 ms for runtime eager
edit at 200. Cost minus clean ranged from −1 to +1. Clean direct eager
edit still reached 49 ms. This control cannot resolve sub-tick overhead.

Keep Step 10 blocked. The projection trade-off and retained whole-model
inputs, native J1–J7, synthetic J7, D4, FLIP, real application performance
and desktop release checks remain open. No migration PR change or push.
