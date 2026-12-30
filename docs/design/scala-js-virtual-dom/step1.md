# Step 1 — Original React behavior and cost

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
P6 has no continuous interval trace, so the fraction over 50 ms is
unavailable. Zero recorded misses for P9 does not imply smooth frames.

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
paint times, per-operation GC and instrumentation overhead against a
plain release remain unmeasured. The normal optimized UI build succeeded
and contained none of the recorder name, proxy marker or probe text.
All 125 Scala tests and 13 JavaScript recorder tests passed.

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

Step 1 remains open. [R2](react-baseline.md#r2-follow-up) adds Repost,
pane and search observations to the [R1 checklist](react-baseline.md).
The following evidence is still needed before declaring parity.

- Run J1–J7 with a working Japanese candidate session. Record the IME
  and Live Conversion setting. Capture node identity, first-page request
  counts and draft publications for J2, J4 and J6. The automated keys
  produced literal Latin text. Pasting Japanese checks committed text only.
- Finish the remaining R1 cases, including file drag and keyboard access,
  motion and reduced motion, crop geometry, scrolling and restoration,
  combobox placement and VoiceOver, Markdown folding and navigation.
- Repeat writes with restored snapshots and independent sessions.
  Cross-check paint and continuous frame intervals with a WebView trace,
  then compare the ordinary release with the instrumented release.
  Use 1,000 as a stress case and keep the budgets at 20 and 200.
