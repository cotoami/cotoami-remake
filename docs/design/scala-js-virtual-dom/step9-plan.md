# Step 9 work order — Integrate the Scala.js renderer with fui

Execute **Step 9 only** on `scala-js-virtual-dom` in the cotoami-remake
checkout. Work in [Desktop UI](../../../cotoami_desktop/ui). Design,
implement, test, measure, document and commit locally. Preserve existing
work and the migration PR. Do not push, switch the production application
or Timeline, migrate widgets or start Step 10.

## Question and starting point

Can one Cats Effect runtime own either browser root, serialize application
and local work and guarantee that a synchronous VDOM commit finishes
before the runtime schedules effects? What does real delivery add to
view construction and commit costs?

Read the [overall design](../scala-js-virtual-dom.md), [renderer](step3.md),
[controllers](step4.md), [local delivery](step5.md), [browser](step6.md),
[Timeline](step7.md), [reuse and retention](step8.md) and
[renderer follow-up](step8-followup.md). Use the [performance protocol](performance-checks.md)
and [WebView checks](webview-checks.md). The follow-up ends at 5da25685.
At 200 rows direct nested selection/edit took 4/3 ms in the final
synchronous slice. Direct eager selection regressed by 1–2 ms in paired
runs. These exclude real queueing and application update. Nested inputs
can retain 20 model generations. Keep those lanes test-only.

Check branch, revision, history and working tree. Briefly explain the
sequence and trade-offs in Japanese, then proceed autonomously. Use
English for records and code comments. Start `step9.md` here before
changing behavior. Record the baseline, proposed API, ownership, ordering
and error contracts, comparison endpoints and run order. Keep scripts
versioned and compact reports and sanitized raw traces in
`step9-results/`. Use fresh paths per revision and set. Exclude bundles,
private paths, personal data and databases.

## 9A. Capture existing behavior and separate the renderer

- Audit [Program](../../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Program.scala),
  [Runtime](../../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala),
  [Browser](../../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Browser.scala),
  Cmd, Sub, RuntimeError and [RuntimeSpec](../../../cotoami_desktop/ui/src/test/scala/marubinotto/fui/RuntimeSpec.scala).
  Find explicit and inferred type arguments, construction, copy and
  pattern matches, MeasuredProgram, Main and browser/App entry points.
  Run existing tests first. Add characterization traces before refactoring.
- Parameterize the program's view result and inject a resource-owned
  renderer at the browser boundary. Sketch the smallest typed API that
  preserves existing two-parameter React callers, stable dispatch,
  defaults, inference and Browser.run/mount ownership. Consider a generic
  core with compatibility aliases or factories. Compile representative
  callers. Avoid unchecked view casts and parallel runtime implementations.
- Acquire one root per exclusive host. Release it exactly once, including
  partial startup. Keep ReactDOMClient and VDOM adapters at the edge.
  Keep marubinotto.vdom independent of fui, React, widgets and Cotoami.
  Prove a minimal real-runtime VDOM fullLinkJS entry has no React or
  react-dom inputs in the esbuild metafile. Keep the production React
  build and metrics wrapper working. No bridge or flushSync in this entry.

## 9B. Prove commit and effect ordering

Use a recording renderer first, then actual roots. Specify a partial
order for each lifecycle phase. Distinguish scheduling, fiber execution,
completion, queue offer and dequeue. Use Deferred gates and event logs
instead of sleeps to force races. Bound hangs with timeouts.

| Path | Required observations |
| --- | --- |
| Startup | Preserve init → store → view → render → initial subscription reconciliation → loop start → initial command scheduling. Test controller offers during mount and immediate subscription emissions. Record possible interleavings with the initial command. |
| Ordinary update | Dequeue → update → store → view → synchronous DOM patch, part resolution and controller postorder → schedule commands → reconcile subscriptions → next dequeue. Offer during any phase must not reenter it. |
| React | Preserve render request semantics. Its return does not guarantee DOM commit. Observe actual commit separately with a test layout effect. |
| No-op | With skipUnchanged enabled, only the same model reference and Cmd.none skip view/render. Still reconcile subscriptions. Cover fresh equal values, commands with the same model, disabled skipping and initial render. |
| Effects | Preserve independent Batch fibers, debounce keys, cancellation and already-started work, keyed subscription identity and waiting for cleanup before re-addition. Do not serialize asynchronous completion behind render. |
| Navigation | Exercise pushUrl, suppressed notification, popstate, two mounts and listener removal. |

Audit commands and subscriptions that read or write mounted DOM, focus,
selection, geometry or scrolling. Record call sites and owners. Move
commit-dependent work in the integrated path to controllers and test
connected nodes and current parts. Document React-only migration work
for Step 10. Do not assume a command observes the exact originating
commit after asynchronous suspension.

## 9C. Deliver local transitions through the real queue

Replace the [test driver's](../../../cotoami_desktop/ui/src/test/scala/marubinotto/examples/Driver.scala)
manual drain in an integration fixture. Keep it as a reference. Provide
an enqueue-only capability for Local.Work alongside application dispatch
without exposing local work as an application Msg. Prefer one private
queue and one consumer. Keep the current yield and admission checks.
No frame batching, coalescing, priority queue or new reuse boundaries.

- Today callbacks use Dispatcher.sequential while command results and
  subscription emissions call offer directly. Define the FIFO boundary.
  Preserve callback order for app → local → app and the reverse, including
  two functional updates to one target. Prove ordering at actual admission
  for competing producers. Do not assume wall-clock invocation order
  across fibers. Test dispatch from handlers, controller mount/update,
  commands, subscriptions and URL changes with the real dispatcher.
- A live local step runs once against current state and latest inputs.
  It commits only its branch and required ancestors. No program update,
  whole view, commands or subscription reconciliation. Test equal steps,
  skipped parents, keyed moves, changed inputs, removal, same-key reopen,
  two occurrences, two roots and retained submitters. Compare offers,
  deliveries, DOM identity, controller traces and resource counts separately.

## 9D. Failure and shutdown

Inject failures during acquisition, init, view, update, render, controller
mount/update/dispose, local transition, subscription evaluation and
release. Distinguish acquisition failure from fatal loop failure and
recoverable command/stream failures. Verify reporting once, including a
throwing reporter. Browser.mount exposes awaitFailure without interrupting
its owner's use. Browser.run must report, propagate and release on fatal
failure. Never retry a partially committed root. Test what remains
reachable after failed mount and document any cleanup limits.

Gate release with pending application and local work, a delayed dispatcher
offer, debounce timer, in-flight command and active subscription. Verify
admission closes, no pending work commits after shutdown, listeners and
fibers finish cleanup and root unmount happens last. Cover cancellation,
normal exit, failing finalizers, late completions and remount on the same
host. Check a retained callback cannot revive or pin a disposed tree via
the queue. Verify another root continues independently.

## 9E. Measure delivery and choose the next work

Use an attached optimized WKWebView and a deterministic test program.
Exercise a minimal counter, mixed local and application updates and
numbered Timeline inputs at 20 and 200 rows. Include equal submission,
selection, clear, edit, dispatch replacement, burst delivery and teardown.
Keep fixture, model sharing and predicates fixed. Separate forced
submission from actual runtime no-op suppression. Compare direct render
and real runtime with matching eager and nested inputs. Keep React normal
delivery as a compatibility control. Never compare a request return
with a completed commit.

- Correlate message IDs from event through offer, dequeue, update, view,
  commit, effect scheduling and observable DOM. Separate local work,
  deferred construction, queue wait and browser frame observations.
  Label inclusive intervals and clock limits. A frame callback alone
  does not prove paint. Keep counters and timing runs separate.
- Record hardware, OS, WebKit, scale, power, cadence and focus. Rotate
  lanes, preserve failures and reruns. Screen briefly, then use three
  independent 10 warm-up + 100 trial sets for primary select and edit
  cells. Report per-set n, median, nearest-rank p95, max, failures,
  work and missed frames where observable. Check tails, retained
  generations and cleanup. Label unavailable GC and heap evidence.
- Rank measured costs and recommend the next experiment. Defer selector
  tuning, structural sharing, storage changes and scheduling experiments.
  A faster slice is not required for acceptance. Investigate repeated
  regressions and keep production migration gated separately.

## Verification and completion

From Desktop UI, use fresh sbt processes for different source sets.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly marubinotto.fui.* marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec'
```

- [ ] Add and run the optimized runtime probe and reporter. Record exact
      commands, source selection, dependency check, expected traces and
      failures. Verify ordinary dist assets exclude diagnostics.
- [ ] Repeat the complete [Step 7 verification block](step7.md#reproduction-and-verification)
      including sbt test, both Node suites, Vite and six optimized entries.
      Preserve dist/.gitignore. Explain differences from 229 Scala tests
      in 39 suites and 18 JS tests. Recheck the [Step 8 follow-up](step8-followup.md)
      behavior and retention controls. Keep native IME J1–J7, synthetic
      J7, D4, FLIP and release checks open unless independently verified.
- [ ] Require typed React compatibility, a React-free VDOM probe, verified
      ordering, failure handling and balanced teardown. Record unresolved
      blockers explicitly. Update the overall design and link step9.md,
      evidence and remaining migration risks. Review the diff, production
      path, local commits and working tree.

Report decisions, measurements, limitations, document paths and local
commits in Japanese. Stop before Step 10. Do not push.
