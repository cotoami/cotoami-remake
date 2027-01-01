# Desktop rendering performance checks

Use this protocol for the [original React baseline](react-baseline.md#release-performance),
optimized React and subsequent renderers. It defines the measurements for
[Step 1](../scala-js-virtual-dom.md#1-capture-the-existing-behavior).
The opt-in recorder covers P1–P9. The replay below automates a subset.

Start with P5, P7 and P8. These operations leave post bodies unchanged.
Compare article construction and Markdown parsing per operation as the
timeline grows. Then complete the remaining scenarios before evaluating
the [migration criteria](../scala-js-virtual-dom.md#experiments-and-decision-criteria).

## Interaction budgets

These provisional targets apply separately at 20 and 200 loaded posts.
Use 1,000 as a stress test and report the same metrics. Freeze the targets
before comparing builds. Document any revisions and retain the original
results.

| Scenario | p95 target | Interval |
| --- | ---: | --- |
| P3 Prepend | 100 ms | Submit to first paint of the saved post |
| P4 Edit | 100 ms | Save to first paint of the revised article |
| P5 Selection | 50 ms | Click to first paint of the new selection state |
| P6 Typing | 33 ms | Input to first paint containing the edit |
| P7 Draft sync | 50 ms | Publication to commit of the corresponding model update |
| P8 Open and close | 100 ms each | Click to first paint with the dialog present or absent |

P1, P2 and P9 are diagnostic measurements without a pass threshold. For P6
also report the number and fraction of frame intervals over 50 ms per burst.
Investigate recurring stalls even when the latency target is met.

## Prepare each run

1. Follow the [fixture instructions](webview-checks.md#desktop-fixture-v1).
   Make a fresh performance copy from the same closed original for each
   independent run. Record its original checksum and the build revision.
   Leave the checks copy and original untouched.
2. Use full Scala.js optimization and a release Tauri build. Record build
   commands, instrumentation mode, hardware, OS, WebView version, refresh
   rate, power mode and display scale. Keep the window foregrounded at
   900 × 800, default zoom, dark theme and normal motion. Keep pane sizes
   fixed. Close the inspector during timing runs.
3. For P1 begin outside Timeline 1000. Otherwise focus Timeline 1000, clear
   search and selection, and disable the Cotonoma-only filter. Load pages
   through normal pagination until 20, 200 or 1,000 posts are present.
   Check descending numbers without gaps or duplicates. Record stored,
   model-loaded and mounted article counts separately. A database count or
   accessibility snapshot alone cannot establish the mounted count.
4. Return to Post 1000 at the top unless the scenario specifies another
   position. Wait for outstanding fetches, visible images, diagrams and
   animations to settle. Check that the target is visible before starting.
   Repeat the same preparation between trials outside the measured interval.
5. Measure idle frame cadence for five seconds with requestAnimationFrame.
   Record the median interval T. Repeat after a display or refresh-rate
   change. Reject runs interrupted by backgrounding or a display change
   and record why they were repeated.

## Scenarios

Use a monotonic clock in the WebView. For clicks start at the capture-phase
click timestamp and for text edits use the native input timestamp. Record
whether the start is the event timestamp or handler entry. Use a consistent
clock origin. A replay starting at dispatch measures a shorter interval.
Report it separately from native input and exclude it from input budgets.

| ID | Action and completion check |
| --- | --- |
| P1 | From a fresh app launch with the DB open, select Timeline 1000. End at first paint of the initial page with Post 1000 visible. Verify 20 posts loaded. Record app startup and later media readiness separately. |
| P2 | Scroll to the loaded end at 20 and 200 posts. Time the fetch trigger through the first paint containing the next numbered row. Verify 20 additional posts in order. Restore the starting count before repeating. At 1,000 there is no next page. |
| P3 | At the top submit the fixed text `Desktop performance probe`. Verify a new persisted ID above Post 1000. Record any optimistic placeholder and animation completion separately. Restore the starting snapshot before repeating. |
| P4 | Edit Post 1000 by appending ` updated` to its original text and save. Verify that the same post ID displays the new text after the editor closes. Restore the text outside timing and verify the starting order. |
| P5 | Select and deselect Post 1000 using its selection control. Repeat on 0999. Verify the target and selection count after each click. Report the two directions separately. |
| P6 | In a new Coto body, type `abcdefghijklmnopqrst` at a requested 100 ms between keys with composition off. Record actual intervals, verify the final value and retain per-edit timestamps. If one paint covers several edits, assign each the first paint containing it. Clear and settle between bursts. |
| P7 | After the last P6 edit allow the draft to sync. Start when EditorCoto publishes the changed content and stop at the commit reflecting that model revision. Verify one final publication and the expected value. Report the last-input-to-publication delay separately, including the nominal 300 ms debounce. |
| P8 | Open Repost on 0997. Verify the destination field receives focus. Close without posting and verify the dialog disappears. Time opening and closing separately. Exclude the pause between actions. |
| P9 | In a diagnostic build dispatch a message returning the identical model reference and no command. Measure queue time, update, view construction and render submission separately. Record whether a commit occurred. No visible change is expected. |

For approaches that publish each edit immediately, report publication count
and total work per burst alongside P7. Mark missing phases as inapplicable.
Never infer zero latency from an absent commit.

## Record in Desktop

From the repository root build the instrumented macOS app in a separate
output directory. Set the environment variable in the shell so Vite and
the sbt process it starts see the same flag. Restart any existing development
servers when changing modes.

```sh
cd cotoami_desktop/ui
VITE_RENDER_METRICS=1 yarn run build --outDir target/metrics-dist
cd ../tauri
VITE_RENDER_METRICS=1 cargo tauri build --features render-metrics --bundles app --config '{"identifier":"app.cotoami.webviewmetrics","productName":"Cotoami Metrics","build":{"beforeBuildCommand":"","frontendDist":"../ui/target/metrics-dist"},"bundle":{"createUpdaterArtifacts":false}}'
```

Open `target/release/bundle/macos/Cotoami Metrics.app` from the Tauri
directory. Follow the preparation steps above. Use a disposable fixture
copy. The ordinary build omits the probes. The recorder runs in the main
Desktop window and leaves the inspector closed.

1. Warm up the intended action before recording. Press **Control+Shift+M**
   once in the WebView. Recording starts silently. Leave it idle for at
   least five seconds to calibrate frame cadence.
2. Perform one operation at a time. For P5 click the selection checkbox on
   the timeline toolbar. For P8 click the Repost toolbar button and close
   with the dialog's × button. For P7 type into the body of the inline
   editor or New Coto window, then pause for draft publication. Keep each
   setup/reset out of the recording or identify those samples separately.
   The recorder does not drive the UI or discard warm-ups.
3. After the final update settles press **Control+Shift+M** again. Copy
   the JSON from the selected text area and save it with the run details.
   Close the dialog. The next recording resets the buffer. Raw samples
   contain post IDs but omit input text. For development the equivalent
   console calls are `window.cotoamiMetrics.start()` and
   `window.cotoamiMetrics.stop()`.
4. Verify action order and count against the performed trials. A missing
   publication produces no P7 sample. Document missing trials as failures.
   Check `loaded` (timeline IDs) and `mounted` (timeline article elements)
   before comparing groups. The summary groups successful durations by
   operation, input source, editor, endpoint and size. Inspect `excluded`
   and the raw statuses before interpreting percentiles.

Each sample begins at click capture or at the main program's dispatch of
a body change. `queueMs` runs from dispatch to the matching update.
`revision` identifies its render request and `committedRevision` identifies
the first corresponding or later root commit observed by a layout effect.
`commitMs` is relative to the start. For P7 this ends the sample. Its
`debounceMs` measures the preceding interval from the last input event.
For P5 and P8, `durationMs` ends at the second animation frame callback
after commit. This proxy cannot establish input-to-paint compliance.

Counts cover all work observed in the sample window, including follow-up
messages. `requests` counts completed Scala views submitted for rendering.
`articles` counts timeline article construction and `markdown` counts parser
calls across the app. `updateMs` and `viewMs` are aggregate timings of the
wrapped program, including probe overhead. Inspect `frameIntervalsMs`
alongside the idle median `frameMs`. Short samples may end before a frame
callback. Missing calibration leaves the missed-frame estimate unavailable.

Only `ok` samples enter the summary. A P7 update observed only in a later
commit is marked `batched`. Other exclusions include a mismatched input,
target, model or DOM, overlapping actions, a five-second timeout or stopping
during an operation. Evaluate latency targets separately from the state checks.

### Additional probes

In the same recording mode, click the Timeline 1000 navigation link for
P1, submit the fixture text for P3, or save the modified first article for
P4. These checks depend on the fixture strings and inspect the DOM at each
commit. Verify the saved ID and persistence in the DB independently.
P6 records each body input until the second frame after the input event
and checks the typed prefix. It can end before a React commit. It measures
a different boundary from the commit-based P5 and P8 proxies.

With the Rust feature and identifier above, manual recordings and replay
blocks are also written to unique JSON files in
`~/Library/Logs/app.cotoami.webviewmetrics/render-metrics/` on macOS.
The feature uses a fixed output directory. No path is supplied by the page.

### Replay on a disposable copy

Start with an empty inline draft and an unfiltered Timeline 1000 showing
the first 20 posts. Keep the window visible. Press **Control+Shift+B**
once with manual recording off. Adding **Option** runs a short smoke check.
Pressing the shortcut again requests cancellation at the next check.
Avoid other UI input until the final JSON contains `complete: true`.
Inspect the last file for an error if the run stops early. Discard partial
runs for comparisons. The replay changes local selection and drafts but
does not submit posts. Never run it on personal data.

The [replay](../../../cotoami_desktop/ui/assets/js/metrics-replay.js)
uses ordinary application pagination messages without scrolling the viewport.
P2 therefore measures request to DOM growth plus two frame callbacks, which
may cover offscreen content. P9 dispatches a successful AppWindowShown
message and checks model identity. On the original React build it ends
at render submission and separately observes the later commit. With
the identity guard enabled the endpoint is the skip decision. No commit
latency exists for that update. Each size gets three consecutive sets within the
same process, with separate warm-up blocks. These sets share caches.

For each cycle the replay selects and deselects both posts, opens and
closes Repost and issues P9. For each typing block it sends five full
20-character bursts at 100 ms spacing, then single whole-value replacements
to isolate the remaining draft publications. Case alternates to ensure a
change. Limit P6 burst statistics to the first 100 input events. Keep P7
burst and replacement populations distinguishable. The input source is
synthetic. No physical typing or IME latency can be inferred.

For the P7 budget, set `VITE_P7_BURSTS=1` when building the isolated
automatic replay below. This runs only pagination and draft blocks at
20 and 200 rows, with 10 warm-up and 100 measured full bursts each.
Use three fresh launches per build. After each launch run
`python3 p7-bursts.py LOG_DIRECTORY NEW_OUTPUT_DIRECTORY` from this
directory with the dedicated render-metrics log for that launch.
It checks event order, debounce origin and revision identity and saves
compressed traces and a P7 report. Keep these runs separate from the
mixed replay. The ordinary report expects the mixed event counts.

Run `node --test src/test/js/render-metrics.test.js` in the UI directory
to check the collector independently of the Scala tests.

Use the UTC `run` string from one replay block to reproduce per-set CSV
statistics. Run the following from this directory, substituting the actual
run ID. The script checks sample counts and sizes and flags incomplete runs.

```sh
python3 replay-report.py "$HOME/Library/Logs/app.cotoami.webviewmetrics/render-metrics" "$RUN_ID"
```

### Single-set Desktop replay

For a shorter comparison with the same warm-up and per-set counts, use
the following from the repository root on macOS. It automatically opens
a disposable database in a separate app identifier. It sends synthetic
clicks and draft input. Keep the window foregrounded and awake. An existing
inline draft stops the run. Use a fresh folder for every run.

```sh
(
  set -e
  fixture="$PWD/cotoami_node/target/desktop-webview-v1"
  test ! -s "$fixture/baseline/cotoami.db-wal"
  export VITE_REPLAY_FIXTURE="$fixture/replay-$(date +%s)"
  mkdir "$VITE_REPLAY_FIXTURE"
  cp "$fixture/baseline/cotoami.db" "$VITE_REPLAY_FIXTURE/"
  export VITE_RENDER_METRICS=1
  cd cotoami_desktop/ui
  yarn run build --outDir target/metrics-dist
  cd ../tauri
  cargo tauri build --features render-metrics --bundles app --config '{"identifier":"app.cotoami.webviewreplay","productName":"Cotoami Replay","build":{"beforeBuildCommand":"","frontendDist":"../ui/target/metrics-dist"},"bundle":{"createUpdaterArtifacts":false}}'
  open "target/release/bundle/macos/Cotoami Replay.app"
)
```

After the completion record, run this from the documentation directory.

```sh
python3 replay-report.py "$HOME/Library/Logs/app.cotoami.webviewreplay/render-metrics" "$RUN_ID" --sets 1
```

## Collect and interpret measurements

- **Release timing.** Compare an ordinary release with a minimally instrumented
  release on the same operations to estimate overhead. Buffer samples in memory
  and export after the run. Keep per-event logging and the IME trace off.
- **Frame timing.** Record consecutive animation frame intervals while each
  operation is active. Estimate missed frames per interval as
  `max(0, round(interval / T) - 1)`. Count each interval once per burst.
  Report long intervals separately. Variable refresh and throttling limit
  this estimate.
- **Paint.** Match a visible result to the corresponding update and commit.
  When presentation timestamps are unavailable, record the second animation
  frame callback after the result appears in the DOM as a proxy. Label this
  interval explicitly. It includes scheduling delay and cannot confirm a
  paint budget. Cross-check representative samples against WebView traces.
- **Work counts.** Correlate operation IDs with messages, updates, calls to
  program.view, render requests and actual commits. React may batch requests
  and execute component bodies later. Count SectionTimeline.articleCoto calls
  separately from Markdown parses and DOM mutations. Reset counters after
  setup. Keep work during the P7 tail separate from P6.
- **Diagnostic traces.** In separate profiling runs capture representative
  and slow samples. Break down queueing, backend requests, Scala view work,
  component rendering, DOM commit, layout, paint, allocations and GC where
  available. Record tool versions and any build differences. Mark unavailable
  metrics explicitly. Avoid adding nested durations together.

## Sampling and reporting

The [Step 1 baseline](step1.md) is sufficient for choosing experiments.
Keep its undersampled cells exploratory. For a budget decision, collect
comparable samples for the affected actions on both builds. Extend traces
or recorder comparisons when uncertainty could change that decision.

For each build, size and repeatable action, run three independent sets of
10 warm-ups followed by 100 measured trials. For typing use five warm-up
bursts and five measured bursts per set for 100 measured edits. For P7 run 10 warm-up and 100 measured bursts per set,
including eligible P6 bursts. Each burst contributes only one final sync. For P1 use ten fresh launches and report median and
range as exploratory data. Where resetting state limits sampling, report
the actual count and mark undersampled results exploratory.

Retain raw samples with run ID, operation, input source, size, trial index,
start and end markers, counts and outcome. Log timeouts and incorrect results
as failures. Do not silently drop them or trim slow samples. Report median,
nearest-rank p95 (rank ceil(0.95 × n)), maximum and failure count per set.
Keep cold, warmed, native, replayed and proxy measurements separate.

Expand the [baseline table](react-baseline.md#release-performance) by size,
direction and scenario, including P2, P7 and P9. Link raw samples and traces.
Compare the same cells across builds. If results vary across sets or only a
proxy is available, record the uncertainty before drawing conclusions.
Use the breakdown to choose the next experiment. For example, rising article
counts during P8 justify testing view reuse. Dominant layout time warrants
investigating the number of mounted rows.

## Independent write sessions (macOS)

This optional build **edits or submits a post and relaunches itself**.
Use only a fresh test directory. It consumes 18 private copies in three
rounds of edit then prepend at 20, 200 and 1,000 rows, starting a new
process for each cell. The test identifier isolates both draft storage
and logs. Keep the window visible and the Mac awake. Do not interact
during a session. Each edit session also records five P6 bursts before
the edit. This is an exploratory sample, too small for a write p95.

From the repository root in zsh, with the fixture generator finished
and the original database closed, use the following commands.

```sh
(
  set -e
  fixture="$PWD/cotoami_node/target/desktop-webview-v1"
  export VITE_WRITE_FIXTURES="$fixture/writes-$(date +%s)"
  echo "$VITE_WRITE_FIXTURES"
  test ! -s "$fixture/baseline/cotoami.db-wal"
  mkdir "$VITE_WRITE_FIXTURES"
  for i in {0..17}; do
    mkdir "$VITE_WRITE_FIXTURES/$i"
    cp "$fixture/baseline/cotoami.db" "$VITE_WRITE_FIXTURES/$i/"
  done
  export VITE_RENDER_METRICS=1
  cd cotoami_desktop/ui
  yarn run build --outDir target/writes-dist
  cd ../tauri
  cargo tauri build --features render-metrics --bundles app --config '{"identifier":"app.cotoami.webviewwrites","productName":"Desktop Trials","build":{"beforeBuildCommand":"","frontendDist":"../ui/target/writes-dist"},"bundle":{"createUpdaterArtifacts":false}}'
)
```

Launch Desktop Trials.app once. A failed session leaves its copy for
inspection. Start a new batch with a new directory after an interruption.
Do not reuse a batch after clearing application storage. The runner
recognizes its own generated values in the isolated draft store and
stops on other existing content. After the last session quit the app.
From this document's directory run the following, using the absolute
directory printed above as the second argument.

```sh
python3 write-report.py "$HOME/Library/Logs/app.cotoami.webviewwrites/render-metrics" "$BATCH_DIR"
```

The report verifies the edited UUID and text or a separate new row,
SQLite integrity, pagination, mounted counts and completion. P6 rows
give total intervals, intervals over 50 ms and their fraction per burst.
Each callback interval belongs to the most recent input until publication.
An interval that straddles the first key can include time before it.
The first callback after publication belongs outside the burst.

### Latency-only follow-up

For an independent 20 observations per operation and size, use the same
recipe with `export VITE_WRITE_LATENCY=1` inside the subshell, replace
`{0..17}` with `{0..79}`, and pass `--latency` to write-report.py.
This repeats edit then prepend at 20 and 200 rows for 20 rounds. It
waits 600 ms after starting the recorder, skips frame calibration and
P6 bursts and goes directly to the editor for P4. Keep these results
separate from the original sessions. The second largest observation
is the nearest-rank p95, still exploratory at this sample size.
