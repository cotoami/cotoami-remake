# Step 1 — Original React behavior and cost

**Step 1 complete.** The recorded React baseline is sufficient to start
Step 2. Native Japanese IME verification is the highest-priority
[open check](#open-checks).

This is the reference for [the renderer experiments](../scala-js-virtual-dom.md#implementation-sequence).
Keep measurements from later implementations separate.

## What to reuse

- `95a41c4b` added the small keyed Timeline fixture and four React
  regression tests. Replay the same interactions and assertions for each
  backend, including emitted messages, optional controls, DOM identity,
  focus and text selection.
- Use the [WebView protocol](webview-checks.md) and its 1,000-post
  Desktop fixture (`1269206a`) for integration checks. Keep the closed
  original immutable and use separate copies for destructive actions.
  See [R1](react-baseline.md) for component-level observations and gaps.
  [IME tracing](ime-trace.js) is for diagnostic runs only.
- The [performance protocol](performance-checks.md) freezes the budgets
  and gives build, replay and reporting commands. The opt-in probes
  (`a7d8d258`, `c0a4f673`) cover P1–P9. Use [replay-report.py](replay-report.py)
  (`905f71a6`) to validate counts and regenerate the per-set results.

## React release run

Instrumented release at `c0a4f673`, Apple M5 Pro, 24 GiB, macOS 26.7.1,
WKWebView (WebKit 21624.5.1.11.3), Japanese UI, dark, 900 × 800 at 2×.
The measured frame interval was 17 ms. The starting database on
`step1-a` matched R1 (SHA-256
`37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`).

Raw JSON is local to the test Mac under
`~/Library/Logs/app.cotoami.webviewmetrics/render-metrics/`.
A local, untracked copy of the completed replay and the 13 navigation
and write recordings is in
`cotoami_node/target/desktop-webview-v1/step1-react.zip`.
Use run ID `2026-12-30T15:23:53.963Z` (Dec 31 JST).
An earlier attempt (`2026-12-30T15:00:24.242Z`) stopped during typing
at 200 rows when the display slept. It included a 1,157 ms outlier
during process inspection. Keep that run separate in its entirety.
The repeat used sleep prevention and no concurrent profiler.

### Replay

[Per-set CSV](step1-results.csv) lists source files, counts, failures
(`excluded`), nearest-rank p95, maximum, work medians and frame totals.
Three consecutive sets per size shared one process and database as the
timeline grew. They measure warmed repeatability, not launch variance.
Each set had 10 warm-up cycles then 100 measured cycles, selecting and
clearing both 1000 and 0999, opening and closing Repost on 0997 and
dispatching a no-op. Typing used five warm-up and five measured bursts
of 20 edits each, then separate whole-value replacements to reach
10 warm-up and 100 measured synchronizations. Keep the two sync
populations separate.

The table shows the range of set medians / range of set p95s in ms.
Inputs and clicks were synthetic. P5 and P8 stop at the second animation
frame after the DOM check, P6 at the second frame after input with a
value check. These are scheduling proxies. P7 ends at the layout effect
and excludes debounce. P9 ends at render submission.

| Action (n per set) | 20 | 200 | 1,000 |
| --- | ---: | ---: | ---: |
| P5 select (200) | 33 / 34 | 32 / 35–36 | 109–110 / 131–133 |
| P5 clear last (200) | 33 / 34 | 33 / 36–37 | 139–140 / 154–167 |
| P6 input (100) | 25 / 33 | 24.5–25 / 32–33 | 23–25 / 32–33 |
| P7 after burst (5) | 9 / 9–13 | 25–28 / 28–32 | 95–97 / 98–99 |
| P7 after replacement (95) | 8–9 / 10 | 27 / 30 | 98 / 101–102 |
| P8 open (100) | 33 / 34–35 | 33–33.5 / 36 | 104–104.5 / 127 |
| P8 close (100) | 33 / 34–35 | 33–33.5 / 36 | 98–98.5 / 104–106 |
| P9 no-op (100) | 2 / 3 | 4 / 4–5 | 17 / 19 |

All 121 CSV rows have zero exclusions. The P5–P8 timings at 20 and
200 were within the numerical targets, with P6 at the limit. Only P7
has a commit-based target. Actual presentation remains unverified.
The burst-only P7 p95 is the maximum of five observations. Median
within-burst input spacing was 103 ms at every size (285 intervals
per size, overall range 100–120 ms). Median delay before publication
was 304–305 ms after bursts and 301–302 ms after replacements.

At 200, clearing the last selection missed an estimated 543 frames
across 600 actions versus 26 for selection. At 1,000 those figures
were 3,704 and 2,969. These estimates cover only callbacks recorded
during an active operation. A stall spanning its end can be missed.
This original replay has no continuous P6 trace. See the independent
sessions below for the follow-up. Zero recorded misses for P9 does not imply smooth frames.

### Navigation and writes

- P1 used ten fresh launches. From the Timeline click to the proxy
  with 20 rows mounted took 65, 60, 67, 58, 57, 58, 61, 60, 59 and
  59 ms (median 59.5, range 57–67). Each requested seven renders and
  constructed 80 articles. Startup and image readiness are outside
  this interval. Raw file suffixes in order are Q8H1s6, c6t2RC, p9SbEq,
  Ltbxx3, WnC1UU, jVojyS, Xengit, gYUSZ3, kXclKe and EyyCBD.
- P2 dispatched the fetch directly 49 times, 20 rows per page. The
  replay checked the numbered order at 20, 200 and 1,000. The first
  fetch took 35 ms, 200 → 220 took 71 ms and 980 → 1,000 took 192 ms
  (1,980 article calls). Each starting size was sampled once.
  CSV load rows use the destination **block** size and the action
  suffix gives the actual starting count.

P4 and P3 used accessibility clicks in the running app. Each cell is
one exploratory observation, shown as proxy ms / article calls / Markdown
parses. The 200 case followed the interrupted replay. P4 preceded P3
on each copy, leaving the edited text in place. No p95 or budget
decision is justified for these writes.

| Loaded | P4 edit | P3 prepend | Local source |
| ---: | ---: | ---: | --- |
| 20 | 47 / 100 / 60 | 40 / 123 / 84 | `run-T66eQi.json` |
| 200 | 119 / 1,000 / 800 | 118 / 1,203 / 805 | `run-zKoebU.json` |
| 1,000 | 439 / 5,000 / 4,000 | 563 / 6,003 / 4,004 | `run-10llR3.json` |

Each edit requested five renders and each prepend six. Read-only SQLite
checks on all three copies found Post 1000 with its original UUID and
one appended ` updated`, one new probe with a distinct UUID and a clean
integrity check. Mounted counts rose by one. Animation completion and
optimistic state were not timed.

### Diagnostic evidence and limitations

A separate macOS `sample` of WebContent after replay reported a 319.9 MB
physical footprint. A 24-second sample at 2 ms intervals during search
included WebCore layout, accessibility cache updates and JavaScriptCore
heap collection. This includes the accessibility driver. It cannot
attribute a GC pause to an individual trial. Allocation counts, exact
paint times and per-operation GC remain unmeasured. The follow-up
below estimates recorder overhead at 20 rows. The normal optimized UI build succeeded
and contained none of the recorder name, proxy marker or probe text.
All 125 Scala tests and 13 JavaScript recorder tests passed.

## Independent write sessions

[Session results](step1-writes.csv) add 18 fresh processes on the same
Mac. The opt-in driver at `70ac5bfd` ran three rounds of six writable
copies, one mutation per launch. See the [instructions](performance-checks.md#independent-write-sessions-macos).
The run used batch `writes-r3e` and the same original as R1. Earlier
pilot batches were incomplete because of a sync wait, restored drafts
and a screen lock. They are excluded in full. In the first completed
session the runner cleared the previous trial's generated alphabet
draft and recalibrated before recording.

Each value is median [minimum–maximum] ms with **three** synthetic
trials per cell. These proxies are exploratory. Keep them separate from
the accessibility clicks above. The 200-row results warrant a larger
sample against the 100 ms target.

| Action | 20 | 200 | 1,000 |
| --- | ---: | ---: | ---: |
| P3 prepend | 49 [48–55] | 100 [100–105] | 291 [288–307] |
| P4 edit | 56 [53–57] | 102 [96–114] | 361 [342–363] |

At 1,000 the median edit made five requests, constructed 5,000
articles and parsed Markdown 3,000 times in three commits. Prepending
made five requests, constructed 5,003 articles and parsed Markdown
2,003 times in two commits. These counts differ from the earlier
single-click sessions, so compare within one protocol.

All 18 databases passed integrity checks. Comparing every Coto UUID,
scope and body with the original found only the requested mutation.
The [report](write-report.py) also checked the 348 fetches and mounted
row counts. P2 from 20 took 44.5 [33–50] ms (n=12), from 200 took
54.5 [53–61] ms (n=6), and from 980 took 198.5 [191–230] ms (n=6).

For P6 the continuous recorder (`6824416e`) observed 15 bursts per size,
each with 20 input events. Intervals over 50 ms were 0/2,028 at 20,
0/2,043 at 200 and 0/2,039 at 1,000. Each burst therefore had a 0%
long-interval fraction. The window ends at draft publication, excluding
the expensive P7 update. This does not measure native keystroke delivery.

## Recorder comparison

In two separate launches of the same release UI, a common DOM observer
measured 10 warm-up and 100 measured select/clear pairs at 20 rows.
The control had the Scala probes compiled out and no JS recorder.
Both used the test driver and the Tauri export feature. See the
[automated checks](webview-checks.md#automated-webview-follow-up).

| Build | Selection median / p95 / max ms | Clear median / p95 / max ms | Log |
| --- | ---: | ---: | --- |
| Control | 33 / 34 / 47 | 33 / 34 / 42 | `run-D2BdNY.json` |
| Recorder active | 34 / 34 / 35 | 34 / 34 / 39 | `run-YzJte2.json` |

The median difference was 1 ms in both directions and p95 was the same.
One set at frame granularity cannot isolate overhead below one frame
or establish the effect at larger sizes. Both builds used the original React editor. The first background attempt was discarded. The two timed runs
completed selection before encountering the component check issues
described in the [follow-up](react-baseline.md#r3-automated-checks).

### Latency-only write sessions

[Batch writes-lat1](step1-latency.csv) used the
[latency-only protocol](performance-checks.md#latency-only-follow-up).
All 80 launches passed SQLite integrity, identity, scope, content and
row-count checks. The CSV includes 360 setup page loads. Each operation
below has 20 independent observations, with no exclusions.

| Rows | Operation | Median / p95 / max (ms) | Above 100 ms |
| ---: | --- | ---: | ---: |
| 20 | P3 prepend | 50 / 57 / 58 | 0 |
| 20 | P4 edit | 58 / 63 / 64 | 0 |
| 200 | P3 prepend | 97 / 116 / 116 | 9 |
| 200 | P4 edit | 101 / 114 / 114 | 15 |

Both 200-row p95 estimates exceeded the 100 ms target. These synthetic
second-frame proxies are exploratory. They lack presentation timestamps
and the three full sets required for a budget decision. No composition
or shortcut events are used in these write sessions.

### Recorder comparison at larger sizes

[Individual observations](step1-selection.csv) from the R4 common
observer, in ms (median / nearest-rank p95 / max). The recorder ran
first (`run-azAr9k.json`), then the control (`run-jtt0fC.json`).
Each size used ten warm-up pairs and 100 recorded pairs per build.
Both completed all 49 bottom-scroll page loads in order. There were no
excluded selection timings. The later shortcut and image checks are
reported separately in [R4](react-baseline.md#r4-extended-checks).

| Rows | Action | Control | Recorder |
| ---: | --- | ---: | ---: |
| 20 | Select | 33 / 34 / 42 | 33 / 34 / 35 |
| 20 | Clear | 33 / 35 / 37 | 33 / 34 / 35 |
| 200 | Select | 33 / 34 / 36 | 34 / 35 / 38 |
| 200 | Clear | 33 / 36 / 43 | 34 / 36 / 38 |
| 1,000 | Select | 102 / 124 / 130 | 103.5 / 125 / 132 |
| 1,000 | Clear | 127.5 / 136 / 141 | 129.5 / 139 / 140 |

At 1,000 rows the recorder medians were 1.5 and 2 ms higher.
The slowdown at this size also appeared with probes compiled out.
A single fixed-order comparison with frame-based endpoints cannot
separate small recorder costs from run-to-run variation.

### Instruments follow-up

A separate 35-second Animation Hitches capture attached to the WebContent
process during the detail suite (`/tmp/coto-wk8.trace`, local only).
The export contained 1,917 frame-lifetime records and no rows in the
hitches table. The lifetime records lack an operation identifier. This
capture cannot establish when a particular interaction was presented,
rule out missed frames or measure JavaScriptCore GC pauses. It is
excluded from the timing comparison.

## Behavior to track during migration

[R4](react-baseline.md#r4-extended-checks) adds WebView checks, with
129 Scala tests and 15 JavaScript tests passing. A normal optimized UI
build succeeded and its JavaScript contained none of the probe names,
proxy marker or test post strings checked.

**D4 failed with and without recording.** Closing Post 0998 details reset a 350 px offset to
zero. A new post while scrolled away preserved 350 px until the new-post
button was clicked. The two cases exercise different paths. No product
fix is included.

The four synthetic J7 shortcuts after confirmation saved complete text,
including when dispatched immediately after compositionend. The failure
below concerns shortcuts during composition.

**J7 is a known failure with synthetic composition.** With an already valid
draft and an active pre-edit, Ctrl+Enter and Cmd+Enter each saved the
unconfirmed suffix on a disposable copy. Both builds reproduced this.
The current editor accepts either modifier with Enter without consulting
the composition state. Preserve this observation as a baseline defect,
not a behavior a future renderer should emulate. Native IME reproduction
remains open. No editor fix is included in Step 1.

The [automated checks](react-baseline.md#r3-automated-checks) distinguish
this from ordinary Enter, pre-edit search and draft publication.
The final profiled WebView run measured a 421.2 MB process footprint
(543.6 MB peak). See R3 for the scope and trace locations.
At R3 the Scala suite had 128 passing tests, including Timeline search
and scroll scope plus an editor test for a parent render, caret, focus,
ordinary Enter and blur. All 14 Node recorder tests passed. The WebView
tests run separately from these suites.

## Next experiment under React

1. Start with P8 and P7. At N mounted rows both construct N articles
   and parse Markdown N times (N + 1 on open). Move article construction
   inside an opt-in memoized component. Include selection, repository
   dependencies and language in invalidation tests. Verify that an
   unrelated draft or modal update skips unchanged rows.
2. Check P5 separately. Clearing the last selection issues close commands
   for Selection and NewIto in `Main.scala`. Three requests construct 3N
   articles even when React batches them into one commit with N parses.
   Test avoiding redundant requests independently of memoization.
3. P9 returns the identical model yet constructs N articles and still
   commits. At 1,000 the median time to commit was 93.5–95 ms versus
   17 ms to submission. Test an identity guard while preserving commands,
   subscriptions and DOM effects. Recheck P3/P4 after each change.

These results establish redundant work under React. They do not yet
establish a benefit from replacing the renderer.

## Open checks

Preserve [R1](react-baseline.md), [R2](react-baseline.md#r2-follow-up),
[R3](react-baseline.md#r3-automated-checks) and
[R4](react-baseline.md#r4-extended-checks) as separate observations.

1. **First priority, native Japanese IME.** Run J1–J7 on the original
   React build with a working candidate session before evaluating editor
   changes. Record the IME and Live Conversion setting, node identity,
   first-page requests and draft publications. Automated keys produced
   literal Latin text. Pasting Japanese checks committed text only.
2. **During migration**, repeat the relevant WebView cases on the
   original and changed views. Cover native file drag and icon keyboard
   access, OS reduced motion, Ito list reordering, native crop dragging,
   trackpad and horizontal restoration, remote arrivals, long and disabled
   menu options and VoiceOver. Track D4 and synthetic J7 as baseline
   defects separately from untested cases.
3. **Only if needed for a decision**, extend P3/P4 sampling at 20 and
   200, counterbalance recorder order or correlate presentation, GC and
   allocation traces with operations. Preserve the exploratory label on
   the existing write results. Apply the original budgets and
   [decision criteria](../scala-js-virtual-dom.md#experiments-and-decision-criteria)
   before expanding the migration.
