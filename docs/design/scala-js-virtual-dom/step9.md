# Step 9 — runtime integration

Baseline scala-js-virtual-dom 16b476a1, clean, renderer evidence through
5da25685. Targeted suite 132/18 passed before edits. Main constructs
Program explicitly, browser/App infers parameters and MeasuredProgram
copies it. Preserve those forms and Runtime[M,A] via aliases. Introduce
ProgramOf[M,A,V], a stable callable dispatch with local enqueue and a
Resource renderer per exclusive host. One sequential callback dispatcher,
one FIFO (order at offer, including direct fiber producers), one consumer
with cede per item. Disconnect callbacks before cancellation and unmount last.

Init/store/view/render/subscriptions precede loop start and initial command
scheduling. Startup offers may race initial effects. Ordinary updates store,
build and return from render before scheduling independent commands and
reconciling streams. Only VDOM guarantees synchronous commit. Local work
bypasses application phases. Acquisition errors unwind, fatal consumer
errors close admission and signal the owner (run reports and propagates),
effect errors report and continue. No retry after partial mutation.

Plan: characterize React, test recording and actual roots, then screen
optimized links and rotate direct/runtime eager and nested select/edit
sets. Compare event to synchronous return and observable DOM separately
from React requests and frame callbacks. Repeat regression entries last.

## Implemented contract

The alias proposal failed at an explicit two-argument copy in RuntimeSpec.
Program remains the original React case class (including apply, copy and
extractor). It and ViewProgram implement ProgramOf. Runtime is the React
specialization of RuntimeOf. Browser.mountWith(host, Renderer.vdom) takes a
factory from enqueue to a typed program and returns a Resource. runWith owns
that scope. Browser.mount/run and Runtime.make retain their signatures.
The shared runtime's program accessor now exposes the common read-only
interface. No repository caller copies through that accessor.

Hosts are exclusive across fui mounts until their renderer finalizer exits.
Other libraries mounting on the same node are outside that protection.
Factories and adapters run inside acquisition. A failing allocator must clean
its own partial allocations. A successfully acquired renderer is released
once even if init, view, controller mount or listener setup fails.
A VDOM commit returns after part resolution and child-first controller
notification. React requests are unchanged. A layout effect observed the
connected text after the request returned in the test environment.

Callback order is dispatcher submission order within a root. Command
results and stream elements offer directly. The FIFO orders actual queue
admissions only. A gated dispatcher test admits 2 before an earlier
callback 1 and rejects delayed 3 after close. The startup trace allows
mount, immediate stream and initial command messages in any relative
order consistent with those admissions. Starting a fiber does not mean
its body has executed. An update schedules its commands before reconciling
subscriptions. Their fibers can finish during reconciliation. Each queue
item still yields. Same-reference plus Cmd.none is the only optional
render skip. Subscription evaluation still occurs. Local deliveries run
against current targets without an application phase, even across a
skipped memo ancestor. Equal local results avoid a patch.

The view receives the inbox callback, which loses both queue and dispatcher
on close. Local targets disconnect on disposal. Keeping the Runtime handle
itself, a program capturing application data, or other independent references
can still retain objects. These are reachability arguments, not heap evidence.
The loop closes admission on fatal failure. mount exposes awaitFailure,
run reports once and propagates. Command and stream errors are recoverable.
A throwing reporter falls back to console. Stop precedes popstate removal,
timer cleanup, loop cancellation and supervised producer cleanup. Renderer
release follows dispatcher shutdown. A failure during controller mount after
root assignment is disposed by unmount. Exceptions during reconciliation
before assignment or during dispose can leave DOM and resources behind.
Unmount is best effort in that case. A fresh VDOM root clears host children,
which cannot release arbitrary external resources. Never resume a failed tree.

## Mounted DOM audit

- SectionPins.ScrollToPin reads a global ID in a command. SectionTraversals
  retries scrolling via requestAnimationFrame without a cancellation
  finalizer. Move each to its owning list controller with current parts
  and a visit check. A suspended command may resume several commits later.
- AppMain reads PaneFlow/PaneStock width. ModelessDialogFrame and
  BrowserShell measure pane, toolbar and webview bounds. Keep geometry
  with the connected owner and cancel observers on teardown.
- SelectCotonoma owns popup placement, focus and active-row scrolling.
  ViewMessages and pins/DocumentLayout own scroll targets. SectionTimeline
  delegates offsets to ScrollArea. MarkdownEditor synchronizes scrolling
  and editing. Preserve selection and IME behavior before moving those
  React components. Window/listener subscriptions and history are scope
  resources. Browser theme writes target the document, outside the root.
- No production subtree switched. In the integrated button fixture only
  the controller reads the connected part. Its mount and update offers
  cannot recursively patch. The trace reaches 4/2 with two functional
  increments, one equal step and no extra whole view or subscription call.
- Main subscribes to backend messages, changes, events, window lifecycle,
  downloads and update progress. browser/App subscribes to changes, theme
  and downloads. BrowserDownloads registers event listeners by content
  label. None supplies a mounted-DOM commit barrier.

## Reproduction

From cotoami_desktop/ui on macOS. Use a new output directory per source
revision. Keep WKWebView frontmost. The isolated runtime link adds
RuntimeProbe to the Step 7 Timeline source set, reuses its lazy translation
copies and instruments only the target copy of Runtime. No React bridge or
flushSync is reachable. The esbuild metafile had 2,074 inputs, zero React
or react-dom paths. The initial link needed an execution context for
toJSPromise. The initial two-argument copy issue and a test-only Node
versus Element type mismatch were fixed before running the suites.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
sbt 'testOnly marubinotto.fui.* marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec'
sbt test
node --test src/test/js/*.test.js
cp dist/.gitignore target/s9gitignore
node_modules/.bin/vite build
cp target/s9gitignore dist/.gitignore
! grep -lE 'runtimeMark|openRuntime|timelineReplay|cotoamiMetrics|TimelineSlice' dist/assets/*.js
sh src/test/js/runtime-link.sh
! grep -E 'node_modules/(react|react-dom)/' target/RuntimeProbe.json
caffeinate -di sh src/test/js/runtime-sets.sh target/d6d0a5df
node src/test/js/runtime-report.mjs target/d6d0a5df > target/delivery.csv
caffeinate -di sh src/test/js/runtime-regression.sh target/s9reg
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS
swift src/test/swift/BrowserProbe.swift target/vdom-probe/main.js
```

The six [entry traces](step9-results/entries.txt) were collected after
the first runtime refactor. Their source sets exclude fui. The [Step 7
block](step7.md#reproduction-and-verification) uses the same invocations
with fresh output paths. Its standalone build and direct checks are
included in timeline-step8.sh build. Scala tests progressed from 132
targeted to 133 then 150 before the last pending-work test. The
final targeted run passed 151/18. The full run passed 248/39 (+19 tests in RuntimeSpec versus 229/39), Node 18/18.
Vite passed with Sass and chunk warnings. Ordinary dist JS had none of
the five diagnostic markers. dist/.gitignore was preserved.

## Measurement protocol

Apple M5 Pro, macOS 26.7.1 (25G241), AC power, WebKit
21624.5.1.11.3, attached 900 by 800 at 2x. Check focus at start and
each close. Idle callbacks generally spaced 16–17 ms apart after startup.
Clock steps about 1 ms. Numbered synthetic posts, shared precomputed
frames and the same TimelineSlice predicates on both ports. The update
chooses a prepared frame. No production reducer, persistence or network
latency is represented. A fresh equal copy forces submission. The same
base reference skips view only on the runtime path. Swap replaces the
frame's send callback, leaving the runtime dispatcher stable. The mixed
counter exercises actual local work. The static Timeline slice retains
its fixture queue for unexercised viewer controls.

Each row ID starts at a scripted send. Offers are timestamped immediately
before Queue.offer, takes at the consumer callback. IDs are assigned in
FIFO order for this single callback producer. Build ends after slice
construction. Patch includes deferred construction and controller work
through synchronous render return. Schedule records entry to command
handling (Cmd.none here), done marks subscription evaluation. The DOM
check observes identity, selection and edit text before the next frame.
Counter burst rows instead end at delivery, with the final 2/2 checked
after all four. No frame callback proves paint. over25ms counts event
to callback intervals above 25 ms, not missed frames. Neither exact
misses nor JSC heap/GC are available. Mutation records are counted in
separate runs. Reports use median, nearest-rank p95 and maximum in ms.
Failed checks abort a run. Successful rows have zero failures.

First run [9c0cb043](step9-results/9c0cb043/) with the [initial
report](step9-results/delivery.csv). A preliminary 20-row screen preceded
the recorded screens. At 200, eager select/edit medians were 14/13,
15/14 and 14/13 for both paths. Nested runtime select 4/4.5/5 and edit
4/4/4. Direct eager edit peaked at 56 ms in set 1 despite p95 of 16.
The final code adds a second active check at commit and avoids an extra
IO boundary for local work. It also marks offers inside the existing
defer instead of adding a timing IO.

The [regression replays](step9-results/regression/) include 38 foreground
traces and three reports. The Step 7 combined metrics link, experimental
lanes, profile and viewer, standalone checks, ordinary viewer, layout
and normal control passed. Build and test processes overlapped some
secondary Step 7 replays, so use them as behavior checks only. No
overlapping Swift inputs. Step 8's twelve-lane 200-row profile matches
all 180 archived operation records for observable work, excluding the
matching counters filtered by renderer-work.mjs. Direct layout remains
108/141/91. The [React compatibility control](step9-results/regression/normal.csv)
observed selection at a median 17 ms (n=8, 20 rows) using frame polling
after a normal request. It is not a synchronous commit time.
Nested held 20 generations in each of three retention cycles. Projection
held zero. These existing retention controls track reachability, not GC.

## Decision

[Final traces](step9-results/d6d0a5df/) and [per-set statistics](step9-results/final.csv)
for d6d0a5df. The three independent attached runs rotate lanes after
screens and separate count runs. Each primary cell has 10 warm-ups
and 100 measured trials per set, no failed checks. Event to commit,
200 rows, milliseconds in set order:

| Path | Select median | Select p95 | Edit median | Edit p95 |
| --- | --- | --- | --- | --- |
| Direct eager | 14/15/15 | 17/18/18 | 13/14/14 | 15/17/17 |
| Runtime eager | 14/15/15 | 17/18/18 | 13/14/15 | 16/17/18 |
| Direct nested | 5/5/4 | 6/6/5 | 4/4/4 | 5/5/5 |
| Runtime nested | 4/5/5 | 6/5/5 | 4/4/4 | 5/5/5 |

At 20 rows eager medians were 2–3 ms and nested 1 ms. At 200,
eager construction dominates at 11–12 ms, then patch at 2–3 ms.
Nested construction moves inside the patch (4–5 ms inclusive).
Mutation records match for select/clear (401), edit (4), equal and
dispatch replacement (0). The 200-row runtime eager selection maximum
was 23 ms, with 2/6/4 event-to-frame samples over 25 ms. Runtime nested
selection peaked at 9 ms. The previous 56 ms outlier did not recur.

Check the eager edit tail before calling delivery free. The p95 delta
was +1/0/+1 ms. Offer-to-take spans for those 100 edits summed to
3, 16 and 61 clock ticks. Set 3 recorded 1 ms median even though its
maximum was also 1 ms. Clear in that lane accumulated 71 ticks.
The first series did not show a consistent edit gap. Set order, JSC
state, scheduler delay and clock phase cannot be separated from these
runs. This also does not resolve Step 8's historical eager regression.
Do not extrapolate to competing I/O or sustained input load.

Next isolate deferred row construction from DOM work using fixed inputs
and counters on separate links, with an interleaved eager control and
a small burst queue trace. Preserve retention checks. No evidence here
justifies changing scheduling, selectors, storage or sharing. Native IME
J1–J7, synthetic J7, D4, FLIP and release checks remain open. Keep the
production application, Timeline and widgets on React. Step 10 is gated.
