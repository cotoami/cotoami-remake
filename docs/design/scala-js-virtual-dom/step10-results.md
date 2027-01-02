# Step 10 execution log

Started on `scala-js-virtual-dom` at `97f27f97`. The only change after
`f7ccff1a` was the plan. Use `97f27f97` as the fixed React fallback
for every row below, including J7 and D4. Original and optimized historical
data are in [Step 2](step2.md). See [the plan](step10.md) for acceptance gates.

## Boundary inventory

React owns both application roots. The default path host now delegates
its text node to one VDOM root. The 10B trial moves that root up to the
footer and includes the message button. The [source audit](step10-results/aa63ed46/10A/checks/sources.csv)
indexes imports, types, hooks, root calls and DOM access by file. Counts
are matching source lines, including facades and dead branches, not runtime calls.

| Boundary | Dependencies and resources | Required evidence before changing owner |
| --- | --- | --- |
| Main → ImageViewer labels provider | URL, Program, subscriptions, app errors, no database, Welcome/password/update modals | deep links, startup, shutdown, repeated mounts, independent link |
| AppHeader | current node and room or absent focus, home, geolocation, delete, selected count and localized Selection action, search/clear | selection dialog and disabled states, shortcuts, search IME separately |
| AppFooter → browser-nav → path | pathname + query + hash, selectable flex item | FooterReadinessSpec, footer-probe, native history, copy and VoiceOver |
| AppFooter → optional message-peek | last entry, category, materialSymbol, Toggle | focus, one native activation, detached button, actual panel |
| ViewMessages | model.open and entries, close, ScrollArea, bottom ref scroll on effect | P8, reopen and dispose, scroll and focus |
| ViewConnectionStatus | derived icon, localized title and optional error, no local resources | disabled, connecting, init failure, unauthorized, expired, disconnected and connected |
| AppBody | empty until UI state and self exist, NavNodes, optional current NavCotonomas, SplitPane, PaneSearch | resize, folded and missing nodes, navigation and listener teardown |
| AppMain → PaneFlow / PaneStock | pane toggles, size callbacks, pins, details, embedded browser, map | resize, focus, async reveal, external handles, disposal |
| ToolbarCoto / ToolbarReorder | permissions, pin pending, edit and subcoto dialogs, first/last and reordering guards | parent suppression, disabled actions, drag geometry |
| SectionTimeline and shared articles | repository, Markdown, translated content, FLIP, image viewer, scroll refs | generated article lanes, heap, D4, P3–5 and P7–8 with release list |
| SectionFlowInput / EditorCoto | draft and visit identity, caret, native composition and pickers | J1–7, stale responses, paste, undo, P6–7 |
| Modal stack and modeless overlays | Coto, edit, geomap, new, profile and subcoto, dialog order, crop and file input | Escape, outside click, focus return, stacked reopen, resources |
| Shared components and i18n | React fragments including eager ModalNodeIcon_inputImage, Markdown, Mermaid, MapLibre, observers, timers | widget probes, translation audit, non-React link |
| browser/App | absent props createRoot(div), standalone BrowserShell, trail/download empty and error states, shared timeline/input, native child and Tauri events | history, bounds, focus, hide/show, late callbacks, shutdown, empty mount |
| Both roots and dependencies | Browser.run and renderer lifetime, package manifest and lock, emitted modules | separate root switches, rollback rehearsal, P1–9 before and after removal |

## 10A — reproduction

At the original 10A trial revision, use a fresh sbt process per build. Leave
`COTOAMI_VDOM_PATH` unset or set to 0 for React. Set it to 1 before
starting Vite or Tauri for the trial. The generated method is an ordinary
linker-inlineable method so a rebuild can change it without recompiling callers.
Adapter `df1894c3`, surface `aa63ed46`. No change to application messages,
CSS, history handling or the message button. At that revision, roll back by rebuilding with
the flag unset. See 10B below for the current flags. To remove the implementation revert the surface before the adapter.

### Automated coverage

- Run `sbt 'testOnly *FooterReadinessSpec'` (4 before, 7 after). The
  existing ordinary-commit test still covers the historical Bridge. New
  checks run both branches on the same footer implementation, exercise
  StrictMode and recover after throwing mount, update and disposal.
  The existing class and direct flex child are retained. There is no
  additional wrapper, role, tab stop, event handler or path-derived key.
- On macOS run `sh src/test/js/footer-probe.sh` in the foreground. It
  compiles the actual stylesheet and compares footer, nav, path and
  optional message rectangles, scroll extents and overflow at 240 and
  800 CSS pixels. It checks empty, literal markup with Japanese and
  a 513-character unbroken path. Equality preserves any pre-existing
  overflow. Message peek remains absolutely positioned.
- React still owns the native button. Both branches exercise category,
  text, icon, focus, callback replacement, exact Toggle, bubbling,
  removal, detached clicks and reappearance. The test-only program in
  RuntimeSpec uses Browser.runWith and Renderer.react with an actual
  VDomHost. App and local transitions share one FIFO. Closing the host
  invalidates its submitter. Cancellation releases the subscription.
  This deliberately waits for React commits at visit boundaries.
  No production local transition or second runtime was introduced.
- Repeated the [generated article tests](article-followup.md#reproduction)
  through the four-suite sbt invocation (55 passed). Attached article
  timing sets, heap analysis, full-list migration and the broad Timeline
  performance regression matrix remain with 10D. No article code changed.
- Initial WK probe compilation used parentElement on a Scala DOM Element.
  This blocked both that probe and the first generated test run. Selecting
  the nav explicitly fixed both. The first sandboxed sbt invocation lacked
  lock access. All sbt results below are from permitted reruns.

### Native builds

macOS 26.7.1 arm64, WebKit 21624.5.1.11.3. Desktop fixture v1 baseline
SHA-256 `37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`.
Each fresh copy was byte-compared before use. Run
`sh src/test/js/readiness-release.sh ID prepare` then use `check` or
`replay` instead of `prepare` with the matching flag. Use new numeric IDs.
These builds use cargo tauri build with the diagnostic identifier, app
bundle and render-metrics feature. Check builds disable the JS recorder.
The builds here separated the script's final open from compilation to
serialize foreground sessions. No production database or bundle is archived.

| Run | React | Path trial |
| --- | --- | --- |
| Replay | 103101 at 97f27f97 | 103102 at aa63ed46 |
| History and J7/D4 | 103101 at aa63ed46, flag 0 | 103102 at aa63ed46, flag 1 |
| Repeat after waiting for timeline | 103103 at 94f81188, flag 0 | 103104 at 94f81188, flag 1 |

The first two check builds included both paths with a constant boolean at
the call site. Inlining the footer helper in 94f81188 let the linker remove
the unused code. The uninstrumented Vite main chunks were 5,367,059 and
5,378,207 bytes respectively (+11,148 uncompressed). Only the trial
contains the nested root's recursion guard. Neither build contains the
Step 9 diagnostic markers, footer probe globals or check driver strings.
Repeat with `node_modules/.bin/vite build` (save and restore dist/.gitignore)
and `COTOAMI_VDOM_PATH=1 node_modules/.bin/vite build --outDir target/step10-on`.

### Desktop replay

One warmed set per size on independent disposable copies. Use
`replay-report.py LOG_DIRECTORY RUN --sets 1`. The CSV includes medians,
p95, exclusions, missed frames and construction counts. Raw compressed
blocks contain synthetic counters. Burst fractions count sampled intervals
over 50 ms in each group of 20 inputs. P7 ends at commit, P5, P6 and P8
use frame proxies. Builds and automated tests also ran during collection,
so treat differences as exploratory. No paint, allocations or GC trace.
The historical columns use [the recorded comparison](step2.md) on the same
fixture. No fresh historical builds were made.

| p95 ms at 20 / 200 | c0a4f673 | dfd872dd | Fixed React | Trial, excluded run |
| --- | --- | --- | --- | --- |
| P5 select | 34 / 35 | 35 / 35 | 34 / 34 | 35 / — |
| P5 clear | 34 / 36 | 36 / 35 | 34 / 34 | 35 / — |
| P6 input | 33 / 33 | 33 / 33 | 33 / 33 | 33 / — |
| P7 burst | 13 / 32 | 12 / 9 | 11 / 9 | 14 / — |
| P7 replacement | 10 / 30 | 5 / 6 | 5 / 5 | 5 / — |
| P8 open | 34 / 36 | 35 / 35 | 34 / 34 | 35 / — |
| P8 close | 34 / 36 | 36 / 35 | 34 / 34 | 35 / — |

- [Fixed reference](step10-results/97f27f97/10A/reference/report.csv)
  `2026-12-31T11:25:25.222Z` completed through 1,000 posts.
  [All 15 bursts](step10-results/97f27f97/10A/reference/bursts.csv)
  had zero sampled intervals over 50 ms.
- [Excluded trial](step10-results/aa63ed46/10A/failed/)
  `2026-12-31T11:32:27.329Z` stopped at 200 during warmup-typing
  with `sync missing` and a 33 ms frame interval. The 20-row column
  describes the completed blocks for diagnosis only. No budget decision.
  The fixed build completed that workload. A fresh 94f81188 trial,
  [103105](step10-results/94f81188/10A/interrupted/run-vsVSis.json),
  reported Interrupted before sampling. The screen was locked when
  checked. The first failure's cause remains unknown.

### Checks and decision

[Automated log](step10-results/94f81188/10A/checks/automated.txt).
Both build settings passed sbt test (275 tests, 44 suites). Unsetting
the flag restored the reference and the seven footer tests still passed.
Node passed 19 tests. RuntimeProbe linked without react or react-dom in
the esbuild metadata. BrowserProbe and direct, bridge and Mermaid widget
checks passed. Both interactions.sh modes initially passed. A later direct
run and both SKIP_LINK retries timed out after the popover stage. Both subsequently passed on the unlocked display as recorded below. The footer-only mouse probe initially failed to deliver a
window-level click. Targeting the hit-tested view delivered the event.
The final full footer probe passed keyboard (Option-Tab, Enter, Space),
pointer, panel, selection, geometry and unmount checks on both branches.
The panel probe uses the real ViewMessages update and view in WKWebView,
with a test dispatcher. It does not establish Desktop panel parity.

[First checks](step10-results/aa63ed46/10A/checks/) passed history,
overlay, selection and synthetic J7 on both builds. D4 on React saw a
missing scroll viewport immediately after navigation. The driver now
waits for the original timeline and first post after closing the overlay.
[React](step10-results/94f81188/10A/checks/check-103103.json) and
[trial](step10-results/94f81188/10A/checks/check-103104.json) both
restored 350 px and started the other room at 0. Synthetic Ctrl/Cmd
checks passed during composition and after confirmation. Physical
Japanese input remains unverified.

### Unlocked rerun at 49d958fe

[Direct, bridge and footer probes](step10-results/49d958fe/10A/checks/automated.txt)
passed with fresh links and sleep prevention. Both initial replay attempts
(103106 trial and 103107 React) detected an existing inline draft before
sampling. See [the two preflight errors](step10-results/49d958fe/10A/checks/).
Fresh database copies alone do not isolate WebView local storage.
The draft was left untouched.

For each repeat use a fresh numeric ID, prepare a fresh copy and replace
the exact diagnostic identifier `app.cotoami.webviewreplay` with
`app.cotoami.webviewreplay<ID>` in the release script, metrics-entry.js
and the render-metrics allowlist in tauri/src/main.rs for that build only.
Restore all three after compilation. These substitutions were the only
source differences from 49d958fe. Both builds finished before launch.
With `caffeinate -di`, run the trial first, wait for its completion record
and process exit, then run React. No concurrent test windows or builds.
Both used the same verified baseline, 17 ms frame interval and one set
per size. No excluded operations. Times are p95 ms, React → trial.

| Endpoint | 20 | 200 | 1,000 diagnostic |
| --- | --- | --- | --- |
| P5 select | 34 → 35 | 34 → 36 | 45 → 45 |
| P5 clear | 34 → 35 | 34 → 35 | 41 → 41 |
| P6 input | 33 → 33 | 33 → 33 | 33 → 32 |
| P7 burst | 8 → 12 | 9 → 9 | 14 → 15 |
| P7 replacement | 5 → 5 | 6 → 5 | 9 → 10 |
| P8 open | 34 → 35 | 34 → 35 | 36 → 36 |
| P8 close | 34 → 35 | 34 → 35 | 34 → 35 |

- [Trial 103108](step10-results/49d958fe/10A/trial/report.csv),
  `2026-12-31T11:48:25.056Z`. [P6 intervals](step10-results/49d958fe/10A/trial/bursts.csv)
  over 50 ms were 0/2,028.
- [React 103109](step10-results/49d958fe/10A/react/report.csv),
  `2026-12-31T11:54:32.646Z`. [P6 intervals](step10-results/49d958fe/10A/react/bursts.csv)
  over 50 ms were 0/2,029.
- P7 burst has only five samples per cell. At 20 posts both medians were
  4 ms. P6 reaches the 33 ms target on both builds. At 1,000 posts
  selection missed 205 frames on the trial versus 202 on React.
  The trial had one interval over 50 ms there. One set with fixed order
  cannot attribute small differences to the renderer. P5, P6 and P8
  still require paint evidence. The sync failure did not reproduce.
- Separate reopen checks for [trial](step10-results/49d958fe/10A/checks/reopen-103108.json)
  and [React](step10-results/49d958fe/10A/checks/reopen-103109.json)
  reused their respective disposable copies after measurement. Both
  reached the 20-row load checkpoint. lsof found the fixture database
  open during load and no remaining open handle before launch or after
  process exit. These checks ended intentionally after load and are
  excluded from timings. Process exit cannot establish heap reclamation.

### Manual clipboard check

The user copied the Station 19 footer path from Cotoami VDOM Preview
(manual-path-103110) and Cotoami React Preview (manual-react-103111)
into chat. Both strings matched exactly. Read-only lookups confirmed
the path against the Station 19 UUID in each disposable database.

### 10A acceptance

The user reported equivalent VoiceOver output for the same footer path
in React Preview and VDOM Preview. Together with the clipboard comparison,
unlocked replays and lifecycle checks this passes 10A. Set
`COTOAMI_VDOM_PATH=0` for the React reference on a fresh build.

**判断**　画面ロック解除後は両版とも1,000件まで完走した。200件の同期停止は
再現しなかったが、原因は未特定。既存の flex 要素をホストに使い、DOM の階層を
維持できた。レイアウトエフェクトと内側のルートの寿命、二つのビルドの検証が
引き続き必要になる。両版の手動コピー結果は一致した。VoiceOver の読み上げも一致した。
10A を合格とし、パスの既定値を VDOM に切り替える。

## 10B — message action and footer

10A switched in `3ef5c4fd` after the VoiceOver comparison. Current build
choices from Desktop UI, with a fresh sbt process for each launch:

| Environment | Owner |
| --- | --- |
| Neither flag set | 10A default, React footer and button, VDOM path text |
| `COTOAMI_VDOM_FOOTER=1` | One VDOM root inside the React-owned footer element |
| `COTOAMI_VDOM_PATH=0` | Entire React reference, overriding the footer flag |

The [button trial](step10-results/de3bb5b4/10B/button/) used the existing
message-peek div as a temporary host. Desktop opened the panel twice
through the application's existing dispatch. The second activation
closed it on the first visit and the panel close button closed it on the
second. No new message, state or subscription was needed.
`32f03aaa` extracted a shared host hook. In `bd772963` React creates the
empty footer, and a single root renders its browser-nav and optional
message-peek children together. No per-button owner remains in that
branch. The panel stays on React. Rebuild with both flags unset to fall
back to 10A. Keep `3ef5c4fd` as the preceding source fallback.

The [full footer checks](step10-results/bd772963/10B/checks/) used
`readiness-release.sh` with fresh copies, check-103113 for the trial and
check-103114 for React. Both passed two panel visits, selection, a long
query with an open overlay and a visible message button, back/forward,
D4 (350 → 350 px and 0 in the other room), and synthetic J7.
The attached WebKit probe compares 12 geometry and selection pairs and
uses native key and mouse events to exercise the actual ViewMessages
update and view. FooterReadinessSpec runs React, path-only and full modes,
including callback replacement and a retained button after full unmount.

### Remaining action inventory

- AppHeader selected-Cotos depends on the selected ID count, translated
  ModalSelection title, bottom tooltip and the Selection dialog. Keep
  search composition separate. The adjacent map button owns hover state
  and window key listeners for Shift. Preserve their cleanup before
  combining the toolbar.
- ToolbarCoto opens link, edit, subcoto, repost, promotion, confirmation
  and traversal views. Pin and editor guards, permission changes,
  selection state, row reuse and parent click suppression must survive.
  Migrate with the owning article group to avoid per-row roots.
- ToolbarReorder stops propagation for all four moves. First, last and
  pending order determine disabled states. Verify with the ordered list.
- NavNodes has switch-back, incorporate, unfocus, focus and folded-pane
  bubbling. NavCotonomas home and room links prevent default navigation.
  Preserve the focused non-link, more-subrooms action, scrolling and
  asynchronous pagination before moving those boundaries.

### Verification and current decision

The [automated report](step10-results/bd772963/10B/checks/automated.txt)
covers 276 Scala tests on both default and full-footer builds, 19 Node
tests, both interactions.sh modes, the footer probe and a final return to
the path-only setting (8 tests). RuntimeProbe again linked without React
packages in the esbuild metadata. Both ordinary Vite builds excluded
the metrics, standalone probe and dedicated check markers. Restored
dist/.gitignore. The uncompressed application chunk was 5,378,403
bytes on the default and 5,384,291 on the trial (+5,888 bytes).

Cotoami Footer Preview uses the full-footer Vite output with an isolated
app identifier and disposable copy manual-footer-103115. It sets only
the startup database folder before initialization. The user reported no issues
when asked to compare Station 19 copy and VoiceOver output with the
10A React reference and check message-panel activation. The historical path-only
timings do not measure the grouped footer.

### Release replay hold

Use the same isolated identifier procedure as the unlocked 10A rerun.
Each launch used a new offline database copy, a separate diagnostic
identifier and sleep prevention. The app code was bd772963. Runs after
103117 also include failure-only diagnostics from the working tree
committed as 29397957 (the archived error has an extra Error prefix).
No editor, model, timer or production scheduler changes.

| Build and trace | Outcome |
| --- | --- |
| [Footer 103116](step10-results/bd772963/10B/interrupted/) | Interrupted after the first warm-up sample at 20. Exclude. |
| [Footer 103117](step10-results/bd772963/10B/sync-timeout/) | 200 posts, measured edit 68 missing its sync after 67 publications. |
| [React 103118](step10-results/bd772963/10B/react/report.csv) | Forced React, completed to 1,000. P6 frame proxy p95 32/32/34 ms and P7 replacement commit p95 5/5/9 ms. |
| [Footer 103119](step10-results/bd772963/10B/sync-timeout-103119/) | Completed 200, then the same timeout at 1,000. Field connected, current and focused, value differed from the requested value at timeout, recorder idle, last sample input. |

Both failed typing blocks recorded 163 inputs (95 intermediate events and
68 final values) and 67 syncs. The last input passed its second-frame
check. Frames continued throughout the 15 s wait. The two final inputs
started 30,972 and 31,026 ms after the first input in their respective
blocks. Do not infer application data loss or attribute the timeout to
the footer from these observations. Reject both incomplete runs as
performance evidence. The earlier path-only trial also had a sync
timeout, with different input statuses.

A separate diagnostic omitted selection, dialogs, warm-ups and 20 posts.
It retained pagination, the 200 and 1,000 sizes, five bursts and 95
whole-value replacements. A temporary build-only observer classified
input events, textarea setter calls and changes at 50 ms intervals into
upper, lower, other or empty, retaining only the last 20 observations.
[React 103120](step10-results/bd772963/10B/typing-react/observations.csv)
and [footer 103121](step10-results/bd772963/10B/typing-footer/observations.csv)
each produced 195 successful inputs and 100 matching syncs at both sizes.
The altered workload and observation overhead preclude a timing comparison.
The observer and temporary identifier changes are absent from production.

One [full-sequence diagnostic](step10-results/bd772963/10B/full-diagnostic/report.csv)
(103122, `2026-12-31T12:48:31.540Z`) kept the original order and trial
counts. A temporary observer retained recent editor changes, render
values, model reconciliation, debounce callbacks and DOM setter events
as categories in memory. Its failure-only dump never fired. The run
completed through 1,000, so the writer of the mismatched value remains
unknown. Exclude this instrumented run from release acceptance.
After removing the observer, the 10 footer and editor IME tests passed
with the path-only default.

### Edit 68 investigation

The last input accumulated 900 and 901 frame intervals respectively.
In `assets/js/render-metrics.js`, only entries still in `inputs` collect
intervals. A recorded `publish` for the flow editor removes the entry
before starting P7. Neither failure reached that point for edit 68.
The 15 s wait therefore precedes measured publication. The P6 check
uses `startsWith` against the value read during event capture. It cannot
establish that the synthetic setter wrote the intended string or that
React received it.

In an isolated WKWebView probe, drive the controlled textarea through
its prototype setter and a bubbling input event. Manually fire the
300 ms callback and feed each published value back through the form.
Both footer modes completed 100 edits. Holding back the 67th form
update until just after input 68 caused both modes to restore value 67
and skip publication of 68. The content effect in `EditorCoto.scala`
copies a changed form value over a differing draft. The next debounce
then sees a draft equal to the model. This demonstrates a separate
ordering hazard. In the failures, P7 for edit 67 had already committed
10 and 8 ms before input 68. The logs do not show when the passive
effect ran.

A follow-up jsdom probe observed React commits through the DevTools
hook. It dispatched the next whole-value input from the commit promise
continuation or after an additional 8 or 10 ms, without forcing a
synchronous parent render. Both footer modes passed all 100 edits for
each delay. This isolates ordering with manually fired debounce callbacks
and does not reproduce WebKit scheduling.

Desktop diagnostic 103123 (2026-12-31T13:04:43.015Z) added temporary
event, setter, change handler, render, reconciliation and timer probes
from edit 61 to a copy of the 103119 bundle. All three sizes recorded
195 input samples and 100 successful syncs each. Commit 67 preceded
input 68 by 14, 8 and 7 ms for 20, 200 and 1,000 posts respectively.
The interval alone does not distinguish failure from success. Exclude
this run from performance comparisons. A failing trace is still needed
to distinguish an incorrect DOM value at dispatch, a missed change
handler and a subsequent draft reset.

**判断**　パスのみを VDOM にした10A を既定とする。10B の手動確認と
メッセージパネルの実機検証は通過した。統合版の通常リプレイで2回、
68回目の入力後に同期が止まった。入力単独および診断を追加した通常順の
実行では再現せず、原因は未特定。統合版は試験用に限定する。次は実際に
失敗した実行で、下書きとモデルのどちらが先に変わったかを確認する。
原因の修正と再検証後に既定値の切り替えとヘッダーの選択操作に進む。
検索入力は分ける。

## 10C — message entries and connection details

Started at `28cc4841`. Recorded the outstanding 10B investigation in
`b3b71578`. React characterization `dd4f835a`, host access and switches
`a48e8c15`, entries `0efceb6b`, disclosure `ff5d17df`. Rebuild from Desktop UI
with a fresh sbt process. Both switches default off and can be combined.
Neither requires the 10B footer. Unset each to restore its React view.
`COTOAMI_VDOM_PATH=0` overrides all trials. Keep `dd4f835a` as the source
fallback before the host changes.

- `COTOAMI_VDOM_MESSAGES=1` gives one root the children of the existing
  scroll-content div. Main still owns open and the bounded queue.
  The header and close button stay on React to avoid a separate button
  root. Both buttons use the same Toggle and current application dispatch.
  Each open visit keeps the viewport and focus across updates. Commit
  scrolls the last marker into view in the existing passive effect phase.
  Close unmounts the root. Reopen creates a fresh viewport. ScrollArea
  retains drag state, pointer capture, scroll and mouse listeners, resize
  and mutation observers and the hide timer. Its layout effect tracks
  the stable content ref. No jump, restore or horizontal retry is requested.
- React characterization exposed duplicate timestamp keys. Root.validate
  rejects duplicate sibling keys. Both branches now suffix the timestamp
  with its occurrence within the queue. A same-time group can renumber on
  eviction. Rows are read-only and hold no local state or handles. Test
  two equal dates and eviction at capacity. No queue or renderer change.
- `COTOAMI_VDOM_STATUS=1` renders the summary and optional paragraph in
  PartsNode for SectionNodeTools and SectionAsServer. React owns details
  and its classes. Native disclosure state and summary focus survive
  status changes until removal. A new mount starts closed. No listener,
  timer or subscription. NavNodes still renders a React icon per node
  from the shared symbol description. Avoid a root per navigation row.
- Neither boundary introduces a local transition. RuntimeSpec already
  exercises Browser.runWith and Renderer.react with one application/local
  FIFO, closed visits, cancellation and subscription release. Keep that
  wiring requirement for the first production Local.Work consumer.
  No shared dispatch or teardown failure observed. The unresolved 10B
  evidence concerns draft publication and does not exercise these slots.

### Verification

[Sanitized results](step10-results/f753d2bc/10C/checks/automated.txt).
Run `sbt test` and `sh src/test/js/footer-probe.sh` first without flags
and again with `COTOAMI_VDOM_MESSAGES=1 COTOAMI_VDOM_STATUS=1`.
Both passed 278 tests across 45 suites and the attached WKWebView probe.
The combined full suite preceded the final detached-scroll assertion,
which was rerun in PanelSpec. Initial compilation needed explicit model
fixture fields and a qualified HTML className. Both were corrected.
The probe runs both footer variants with the build-selected panels,
including an overflowing 100-entry reopen at the bottom, a detached
second click, and native disclosure toggle across a content update.
PanelSpec exercises all seven status variants, focus, latest dispatch,
queue eviction and scroll listener cleanup. Direct and bridge
interactions.sh passed. Node passed 19 tests.

Vite builds used `node_modules/.bin/vite build --outDir target/panel-off`
and the combined flags with `--outDir target/panel-on`. Main chunk sizes
were 5,378,902 and 5,387,061 bytes (+8,159). Neither assets directory
matched showFooter, closeFooter, footer-keys or render-metrics.
No Desktop release, heap, paint or manual acceptance claim. Protocol P8
opens and closes Repost. The message panel probe cannot substitute for
it. Leave P8 for the dialog work and release comparison.

**判断**　10C は一覧と接続詳細の中身を個別に試せる段階とした。既定は
10A のまま。10B の同期問題は保留し、再調査していない。次は読み取り専用
ダイアログのフォーカスと解放を検証する。パネル全体の統合には ScrollArea の
ドラッグ、監視、タイマーの移行と実機確認が残る。

### 10C — read-only dialog

Started at `563856e6`. React characterization `03321e32`, shell extraction
`8f9ff2d5`, candidate `c26aa714`, attached probe `18105741`.
Use `COTOAMI_VDOM_NEW_PASSWORD=1` for a fresh build. Unset it to restore
the React body. The path override `COTOAMI_VDOM_PATH=0` wins. No dependency
on either panel flag or the full footer. For source rollback remove the
candidate before the shell extraction.

**Selection.** ModalNewPassword displays a completed result from
SectionAsClient. It has no edit, submit, asynchronous command or local
transition. Confirm accepts arbitrary React markup and performs an action.
Welcome, client management and update screens own additional commands.
The existing owner-password tests concern input validation. The panel and
runtime tests cover host lifetime and queue ordering. None exercised
selection in this read-only field or its optional node action.

**Ownership.** Modal.Stack keeps the model and renders only the top.
Modal.view still supplies the standard body element for other dialogs.
Modal.shell shares the open dialog, drag region, article, header, close
button and error slot. One VDomHost replaces the body div in the trial.
The node image borrows Node.iconUrl. The view must not revoke the model's
URL. The profile action and OK use the current dispatcher. Header close
and OK each send CloseModal for NewPassword. No extra runtime, Local.Work,
observer, timer, document listener or focus manager. A normal update
retains the native input and its selection when the value is unchanged.
Covering with Confirm removes the body and its listeners. Returning
mounts a fresh input. The existing open attribute does not call showModal.

**Checks.** Use only synthetic values. Never trigger a real client reset
for the fixture. Run from Desktop UI in separate processes.

```sh
sbt test
COTOAMI_VDOM_NEW_PASSWORD=1 sbt test
COTOAMI_VDOM_PATH=0 COTOAMI_VDOM_NEW_PASSWORD=1 sbt 'testOnly *ReadOnlyDialogSpec'
sh src/test/js/footer-probe.sh dialog
COTOAMI_VDOM_NEW_PASSWORD=1 sh src/test/js/footer-probe.sh dialog
```

ReadOnlyDialogSpec mounts the production stack with and without a principal.
It checks text, icon alt, changed values, selection, callback replacement,
profile and close messages, stacked return, and detached clicks. The
initial jsdom run logged a legacy React attachEvent error despite passing.
The fixture now provides the same local event shims as existing input
tests. The clean React characterization preceded implementation.

Both attached WebKit runs kept focus on the opener on entry. They
preserved a selected range on redraw and field focus through native
Escape and window resize to 640 × 480. A programmatic click on the
hit-tested backdrop did not dismiss the dialog. Three OK dismissals
returned focus to document.body. Retained buttons sent no further
actions. These are parity observations. Automatic entry or return focus
and Escape dismissal would require a separate shared interaction decision.

[Automated results](step10-results/18105741/10C/read-only/automated.txt).
Both builds passed 279 Scala tests across 46 suites. The forced fallback
passed ReadOnlyDialogSpec. Node passed 19 tests. The original footer
probe also passed. Vite builds with `--outDir target/dialog-off` and
`--outDir target/dialog-on` produced main chunks of 5,379,042 and
5,386,009 bytes (+6,967). Neither assets directory contained
finishReadOnlyDialog, readonly-ready, fixture-123 or showFooter.

**判断**　読み取り専用の本文を試験用に移行し、既定は10A のままとした。
実際のパスワード再発行は行わず、架空の値で検証した。Desktop リリースでの
手動コピー、読み上げ、描画時間は未確認。次は選択ダイアログの依存関係を
確認する。P8 の Repost 開閉計測は今回のダイアログ確認とは別に残る。

### 10C — selection dialog

Started at `e2631083`. React characterization `ea9a475a`, heading slot
`99b3cebe`, trial `4de83790`, WebKit fixture `c357783e`. Set
`COTOAMI_VDOM_SELECTION=1` on a fresh build to try the title, count
and optional clear action. Unset it to restore both React regions.
`COTOAMI_VDOM_PATH=0` overrides the selection flag. No dependency on
the footer, messages, status or read-only dialog trials. For source
rollback revert the selection change before the heading slot.

**Scope and ownership.** AppHeader opens the normal dialog. NewIto
opens Selection(false) on top of its own model. The count uses all
selected IDs. Only resolved Cotos appear in the preview list. The
existing selection model, messages and command queue are unchanged.
The heading and optional buttons container each host one root. The
number of roots is independent of the row count. Both are disposed
on removal. There is no new local transition, subscription or timer.

The first React test expected the old close button to detach when
Confirm covered Selection. React actually retains that focused button
and routes the next click to CloseModal(Confirm). The corrected test
checks both identity and the new receiver. Modal.shell now accepts
the heading element while keeping the common header and close button
under React. Removing the entire stack does detach the button.
The read-only dialog now supplies its own h1 to the same shell.

Keep ScrollArea, Flipper and keyed Flipped articles together on React.
FlipList captures connected geometry before a change in selected ID
count and cancels animation on removal. Each Deselect tool retains its
tooltip and mouseover suppression. PartsCoto.divContentPreview also
depends on repository room resolution, collapsible state, media,
Markdown, diagram rendering and link handling. Moving these rows would
require the article and motion work tracked under 10D. Do not create a
root for each preview. Consolidate the two regions when the body and
shared shell can move together.

**Reproduction.** From Desktop UI, run the following in separate processes.

```sh
sbt test
COTOAMI_VDOM_SELECTION=1 sbt test
COTOAMI_VDOM_PATH=0 COTOAMI_VDOM_SELECTION=1 sbt 'testOnly *SelectionDialogSpec'
sh src/test/js/footer-probe.sh selection
COTOAMI_VDOM_SELECTION=1 sh src/test/js/footer-probe.sh selection
sh src/test/js/footer-probe.sh dialog
COTOAMI_VDOM_NEW_PASSWORD=1 sh src/test/js/footer-probe.sh dialog
```

SelectionDialogSpec covers the actual stack, empty and unresolved
selection, Markdown preview, Japanese relabeling, focus and callback
replacement, NewIto's hidden clear action and Confirm cover/return.
It also runs both command effects after Clear and checks the exact
Selection and NewIto close messages. TimelineRowSpec already covers
the last individual deselection with zero, one or both dialogs open.
No timeline or editor change.

Both attached WKWebView fixtures kept focus on the opener at entry
and on the clear button through native Escape and resize to 640 × 480.
A programmatic click on the hit-tested backdrop sent no action.
Starting with 20 Markdown rows, removing the first retained the next
article, the viewport, its 64 px offset and clear focus. The fixture
records one Deselect, one Clear and one CloseModal and manually supplies
the next view. It checks three removals with detached clicks and focus
return to the document body. This isolates dispatch from command
execution. Both read-only dialog probes also passed after the shared
heading change. No new shared lifecycle failure was observed.

[Automated results](step10-results/c357783e/10C/selection/automated.txt).
Both builds passed 281 Scala tests across 47 suites. Forced fallback
passed both SelectionDialogSpec tests. Node passed 19 tests. Vite
with `--outDir target/selection-off` and `--outDir target/selection-on`
produced main chunks of 5,379,250 and 5,386,195 bytes (+6,945).
Neither assets directory matched selection-ready, finishSelectionDialog,
finishReadOnlyDialog or showFooter.

**判断**　見出しと全解除の領域を試験用に移行した。共通の閉じるボタンは
重ね表示時のフォーカスと配送先を維持するため React に残す。一覧は記事の
プレビューとアニメーションの移行後に統合する。既定は10A のまま。
Desktop リリースでの実操作と P8 の Repost 開閉計測は未実施。次は一覧や
エディタから独立したペインの子要素を調べる。

### 10C — independent pane headers

Started at `fbbefa69`. React characterization `15c8b25f`, header host
and mouseover binding `14eef997`, focused navigation `3a845c8b`,
executed query `bf51c94b`, attached probe `e98a4218`. Set either flag
independently before a fresh build. Unsetting a flag restores that
React header. `COTOAMI_VDOM_PATH=0` overrides both. Revert the two
surface commits before removing the host. No default switch.

| Flag | Candidate | Retained owner |
| --- | --- | --- |
| `COTOAMI_VDOM_FLOW_HEADER=1` | Back and Close together inside the focused Coto header | React chooses the focused branch and owns SectionCotoDetails, its keyed ScrollArea and articles |
| `COTOAMI_VDOM_SEARCH_HEADER=1` | Search symbol and executed query inside the results header | React owns the AppHeader input, results, loading marker and scroll pagination |

**Scope.** D4 already checks returning from details to Timeline on the
reference. It did not check Back versus UnfocusCoto delivery, tooltip
updates or detached controls on the candidate. The existing panel
probes exercise ScrollArea cleanup. Here the header remains independent
of the details viewport key. The two native buttons stop mouseover
propagation as toolButton does, while clicks still bubble. Back calls
window.history.back once. Close sends UnfocusCoto through the current
dispatcher. Main retains URL, focus and geomap updates. The search
header reads only executedQuery, even when a different query is pending.
Neither view owns local state, subscriptions, observers or timers.
The existing VDomHost layout effects dispose the nested root and its
event bindings. No new Local.Work producer or runtime.

PaneStock switches between the embedded browser and the graph. Keep
map controls with the split orientation and native map lifecycle.
Graph scrolling depends on traversal identity and horizontal reveal.
The SectionPins layout switch is a separate candidate with disabled
and selected states, room-specific preferences and a Masonry width.
Keep the article toolbar and drag geometry with their respective lists.

**Checks.** From Desktop UI run the following with the two header flags
unset, then repeat with both set to 1.

```sh
sbt test
sh src/test/js/footer-probe.sh panes
```

PaneHeaderSpec mounts both production panes. It covers a changed Coto,
a fresh details viewport, stable button focus, English and Japanese Back
labels, hover suppression, bubbling, callback replacement, removal and
reopen. Search checks empty, literal markup and a long Japanese query,
pending input, loading and viewport focus. The attached fixture uses
the app stylesheet and both panes in sequence. It navigates from
#detail back to #previous, resizes the window, activates Close, retries
the detached controls, checks escaped query text and unmounts.

The first candidate probe timed out. With loadHTMLString and no base
URL the page stayed on #detail with history length 1 after two pushes,
even when deferred. The pane probe now loads one generated local HTML
file with read access limited to that file and checks history length
before activation. The same bundle passed without delays. Both fresh
file-based builds passed. Other fixtures retain their existing loader.
No application navigation change.

[Automated results](step10-results/e98a4218/10C/panes/automated.txt).
Both builds passed 283 Scala tests in 48 suites. Forced React with
both flags requested passed PaneHeaderSpec. Node passed 19 tests.
Both interactions.sh modes and the original footer probe passed.
Vite with `--outDir target/panes-off` and `--outDir target/panes-on`
produced 5,379,250 and 5,386,765 byte main chunks (+7,515).
Neither assets directory matched the pane result, missing history
assertion, footer or selection probe globals or render-metrics marker.

**判断**　詳細のナビゲーションと検索結果の見出しを独立した試験対象にした。
既定は10A のまま。検索入力、記事、エディタ、Timeline は変更していない。
Desktop リリースでの D4 のスクロール復元と描画時間は未確認。次の候補は
PaneStock 内の SectionPins のレイアウト切り替え。

### 10C — navigation, stock and dialogs

Started at `3639a964` on `scala-js-virtual-dom`. Evidence for the expanded
driver at `e4263f6d` is in [panels](step10-results/e4263f6d/10C/panels/).
Characterizations `16d49889`, `791624e6`, `6d930f4e` and the action checks
in `a5cc5160` ran against the React controls first. Use a fresh build
for each choice. The default still selects only 10A. The draft investigation,
10B default, application runtime, update, commands and subscriptions are unchanged.

| Flag | VDOM ownership | Existing React boundary |
| --- | --- | --- |
| `COTOAMI_VDOM_NAVIGATION=1` | Three pin layouts, both super-room lists and traversal parent choices (`bd2e74da`) | Existing section or div, one root per group. Toolbar, article content and scrollable graph stay together |
| same | NavNodes contents including remote switch-back, unread and status marks. NavCotonomas home and node tools, current, parent, sub and recent lists with pagination (`4cebb737`) | nav retains folded click propagation. Header and ScrollArea content are separate hosts. No roots inside rows or disclosure |
| same | Paired fold/unfold actions in AppBody and AppMain (`c0dac1d5`) | SplitPane retains the layout key, resizing and folded parent click |
| `COTOAMI_VDOM_DIALOGS=1` | Confirm actions, SwitchNode and ParentSync bodies (`08090bba`) | Shared shell, error, title and close position, arbitrary ReactNode confirmation message |
| same | Welcome recent databases, Repost destination history, Clients add/count and all client rows (`3c37a453`) | ScrollArea, native pickers, editable controls, combobox, rich article preview and table labels |
| same | Node profile sidebar and server/client field groups including status, reset confirmation request and read-only fields (`f585d140`) | Modeless frame, resizing, editable fields, description and owner settings |
| same | EditIto disconnect/save and Incorporate preview cancel/add (`a5cc5160`) | The input, validation, connect form, rich previews and actual effects stay with their owners |

A parent flag owns its descendants even with the standalone status flag
off. The native details element keeps its open state across updates.
The status description and profile link are shared with the earlier trials.
ScrollArea attaches a single content ref, still owns its scroll callbacks,
resize and mutation observers, auto-hide timer and animation frames, and
disconnects them on cleanup. VDomHost releases the nested root and listeners
during layout cleanup. Node.iconUrl belongs to the model and must survive
other views closing. The test releases its own URLs. Controlled switches
restore the committed checked property before dispatch while the request
is pending. PaginatedItems may repeat a client at a page boundary and
ParentSync.end prepends repeated sessions. Keep occurrences distinct so
root validation accepts both. No production local transition, additional
runtime, controller or new subscription was needed. RuntimeSpec already
covers interleaving, stale work, cancellation and subscription cleanup.
Before introducing ShiftToolButton hover or other local transitions,
connect Browser.runWith and Renderer.react to the existing Local.Work queue.

**Remaining boundaries**

- SectionPins title is a single double-click target next to ToolbarCoto.
  The Masonry range is a single live input. Keep them with the next larger
  boundary. DocumentLayout observes connected pin geometry, directly marks
  TOC classes and disconnects ResizeObserver and IntersectionObserver.
  Columns and Masonry share sibling identity and rich posts. Port with 10D.
- Traversal Close alone would add a host per traversal for one button.
  Step and detail move/insert controls depend on row order, parent suppression
  and modeless editing. Step scroll retries currently schedule animation
  frames without a cancellation finalizer. Verify cancellation, lazy data
  and horizontal reveal before transferring the graph owner in 10D.
- PaneSearch loading and pagination share the article viewport. PaneFlow
  still requires Timeline or the keyed details article group and input.
  Stock map overlay buttons are direct siblings of the map and depend on
  split orientation and modeless ownership. Preserve layout and native
  handles with the map and BrowserShell checks. No new wrapper for them.
- AppHeader selected count opens Selection. Its tool group includes browser,
  theme, swap and the Shift map button with window listeners. Keep 10B
  controls together until local state and teardown pass. Home, geolocation
  and delete also need the current focus, permissions and confirmation.
  ToolbarCoto and ToolbarReorder need per-row permissions, pending guards,
  article identity, suppression and motion in 10D.
- Messages Close and the single node-profile switch button would each
  create a single-action root. Selection rich previews and motion, Repost
  article and picker, and the common overlay stack prevent consolidating
  these parents. Keep stack focus and close ownership stable. Update and
  Welcome update messages use translated ReactNode markup. Update also
  owns a native subscription. Password, registration, promotion, linking,
  image crop, child privilege editing and modeless forms need their input,
  editor or external-resource checks in 10E. Roots and dependency removal
  remain 10F and 10G.

**Reproduction** from Desktop UI, with no other flags inherited.

```sh
sbt test
node --test src/test/js/*.test.js
node_modules/.bin/vite build --outDir target/final-ref
COTOAMI_VDOM_NAVIGATION=1 sbt 'testOnly *PaneHeaderSpec'
COTOAMI_VDOM_DIALOGS=1 sbt 'testOnly *PaneHeaderSpec'
unset COTOAMI_VDOM_FOOTER
export COTOAMI_VDOM_MESSAGES=1 COTOAMI_VDOM_STATUS=1
export COTOAMI_VDOM_NEW_PASSWORD=1 COTOAMI_VDOM_SELECTION=1
export COTOAMI_VDOM_FLOW_HEADER=1 COTOAMI_VDOM_SEARCH_HEADER=1
export COTOAMI_VDOM_NAVIGATION=1 COTOAMI_VDOM_DIALOGS=1
COTOAMI_VDOM_PATH=0 sbt test
COTOAMI_VDOM_PATH=0 sh src/test/js/footer-probe.sh panes
sbt test
node_modules/.bin/vite build --outDir target/final-all
for mode in panes dialog selection footer; do sh src/test/js/footer-probe.sh "$mode"; done
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
git diff --check
```

For a local rollback unset the corresponding flag. For a full rollback
set `COTOAMI_VDOM_PATH=0` before the build. The generated methods were
checked with all eight requested, first all false, then all true with
fullFooter false. No default switch commit. The prior code is at
`3639a964`. Keep fixes and test fixtures when disabling a surface.

**Evidence.** macOS 26.7.1 arm64, WebKit 21624.5.1.11.3. Default, forced
and combined suites each passed 284 tests across 48 suites, then 285
after `2f242bae` added the recent-room reorder test. That test retains
a keyed link and 73 px scroll position, checks current pagination dispatch
and retries scroll and click after teardown. Individual PaneHeaderSpec
runs passed three tests each before the final addition. Node passed 19 tests.
The shared NavigationChecks fixture runs in jsdom and attached WebKit
and calls production views with synthetic models. It checks current
dispatch, disabled states, updated language and room, retained controls,
focus, disclosure, repeated visits, stale clicks and model-controlled
switches. It does not connect to a server, open a real recent database,
reset credentials, or exercise live network or native picker resources.
The first test compile needed explicit Blob parts. The jsdom focus check
needed the same legacy input shim as ReadOnlyDialogSpec. Both were fixed
in test code. The sandbox denied sbt.boot.lock on the first Desktop attempt.
The retry used a new fixture ID. Vite main chunks were 5,379,802 bytes
(default) and 5,388,513 (combined, +8,711). Both assets scans excluded
probe, replay and render-metrics markers. These are uncompressed main
chunk sizes, not a measurement of startup or memory.

All four production fixtures passed on the combined build. The pane
fixture also passed with all eight requested and PATH=0. Direct and
bridge interactions both reported zero remaining maps, markers, popups,
listeners and timers in the map probe. These counts apply to that fixture.
They do not prove heap collection in the application. No change to
the renderer, VDomHost, ScrollArea or the shared runtime. The standard
ScrollArea unmount and controller tests still cover their lifetimes.
See [automated checks](step10-results/e4263f6d/10C/panels/automated.txt).

**Desktop release checks.** Use a fresh numeric ID per run. The check
driver verifies the diagnostic identifier, fresh session, offline fixture
and expected timeline. Keep the window visible and do not interact until
the report appears. Use the flags above for the candidate and set PATH=0
via `COTOAMI_VDOM_PATH=0` for the React reference.

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_PANELS=1 sh src/test/js/readiness-release.sh "$id" check
```

The dedicated cargo tauri builds used the render-metrics feature for
report transport with the JS recorder off. Check 103212 was the initial
10A-default reference with the original readiness checks. Checks 103213
(React) and 103214 (combined through f585d140) used the first independent
driver from 202f4e12. Both passed layout changes through Columns, Masonry
and Document with one selected button, D4 (350 → 350, other room 0),
history and overlay, two message visits, interrupted selection animations
(idle after unmount) and the 11-option Repost menu. Their ten Repost pairs
targeted the first article and did not assert focus. Keep them separate
from the expanded Post 0997 run. No draft replay or 10B switch.

**Repost DOM observations.** [React check 103215](step10-results/e4263f6d/10C/panels/check-103215.json)
and [combined check 103216](step10-results/e4263f6d/10C/panels/check-103216.json)
used `e4263f6d` production sources. Both passed all seven checks including
the same D4 offsets and pin transitions. From the loaded Timeline 1000
page, click Post 0997's Repost button, poll for the posted-room list,
verify focus on the destination field, then time Close until the dialog
is absent. Retry the detached Close between visits. At 200 rows use
ordinary 20-row pagination first. For each size the JSON arrays contain
three ordered sets of 110 [open, close] pairs in ms. Exclude the first
ten warm-ups of each set. Numbers below are median / nearest-rank p95 /
max in ms, rounded to whole milliseconds. Zero failed pairs.

| Rows | Action | React sets 1, 2, 3 | Combined sets 1, 2, 3 |
| --- | --- | --- | --- |
| 20 | Open | 17/19/19, 17/18/18, 17/19/19 | 17/18/18, 17/18/19, 17/18/19 |
| 20 | Close | 17/19/20, 17/18/19, 17/18/18 | 17/19/19, 17/19/19, 17/19/19 |
| 200 | Open | 17/19/19, 17/19/19, 17/19/19 | 17/18/19, 17/19/19, 17/19/23 |
| 200 | Close | 17/19/19, 16/18/18, 17/19/19 | 17/19/20, 17/18/18, 16/18/18 |

DOM polling is frame-quantized. Background Scala testing overlapped
part of reference startup. These probes establish repeatability and focus
in a release build, without establishing a speedup or a P8 paint pass.
No native input timing, frame-loss trace, allocation/GC or heap evidence,
old-release pair, P5/P7 budget claim or physical accessibility sign-off.
No server-side actions were executed. The check app for 103216 was left
open with its disposable database for manual keyboard and focus checks.

**判断**　10C の独立した操作群と一覧は試験用に移行した。通常起動は
10A のみ。実機でのキーボード操作、支援技術、重ね表示と復帰、外部接続の
状態変化、描画と解放の証拠が残るため既定化しない。10B の下書き問題は
保留を継続する。共通の配送・解放機構の失敗は確認していない。
10D の記事比較と最初の Timeline の試験には着手できる。親の統合は
各リストの同一性、動き、復元、解放とリリース検証を通した後に行う。

## 10D — first main-window Timeline

**Decision.** Keep the path-only default. Build with
`COTOAMI_VDOM_TIMELINE=1` for the main window's complete `.posts` list.
Omit it to switch that list back together. `COTOAMI_VDOM_PATH=0` overrides
all candidates. The 10B footer was off throughout. No draft investigation,
scheduler change, editor change or change to the eight 10C defaults.

Reference `85e5fea2`, content `b30be346`, production list `8b6b78e6`,
release driver `7b17edec`, probes `c2c593c7`. macOS 26.7.1 arm64, WebKit
21624.5.1.11.3, Node 22.23.4. [Run records](step10-results/8b6b78e6/10D/).
The release checks use disposable offline copies of the same Timeline
1000 database under desktop-webview-v1. No personal database was opened.

### Ownership and invalidation

- Main creates one TimelineView in Browser.runWith using Renderer.react.
  Its stable kinds and the existing dispatch destination travel through
  AppDispatch. Disclosure, diagram and image work enters the same runtime
  FIFO. BrowserApp and call sites without this dispatch use React.
- React keeps the room-keyed ScrollArea, filter, pagination callbacks and
  jump controls. MotionList owns one Root on the existing posts div, with
  separate keys for pending and persisted IDs. A repost keeps its slot
  while the original is unavailable. The original ID keys the article.
  Explicit inputs include hidden repost destinations and reference checks
  on replaced entities. The article and its Markdown body invalidate
  independently. No article stores the application model for callbacks.
- Before React changes siblings, the host snapshots a connected viewport
  on order changes. It measures surviving elements in the same viewport
  after patching, accounts for scrolling and cancels interrupted animation.
  Same-order local expansion and image decode feed the next measurement.
  The original Flipper keeps its list-relative coordinates.
- Markdown shares the parser, allowed tags and safe URLs. The two render
  paths still duplicate attribute projection, toolbar, diagram and dialog
  markup. Revisit these together on UI changes. The dialog shares zoom
  math with React. Controllers disconnect observers, remove listeners
  and release capture. Late Mermaid results check the request generation
  again on delivery. Export and clipboard still depend on native APIs.

### Automated evidence

Repeated [the generated experiments](article-followup.md#reproduction)
before integration. All 55 tests passed, then 57 with the two production
cases included. [Three repeated sets](step10-results/8b6b78e6/10D/generated/sets/report.csv)
at 200 rows gave explicit edit DOM p95 of 1–2 ms versus 6 ms React,
selection 6–7 versus 7–8 ms. These are isolated lanes. The real app also
pays for input resolution across all rows and the React host.

The production suite covers focus, selection, permissions, language,
same-timestamp replacement, hidden room changes, current action payloads,
pending posts, filtering, delayed originals, prepend, reorder, removal,
ID reuse, stale work and keyed visits. With 200 stable rows one isolated
replacement built one shell and one body. Selection built zero bodies.
A viewer replacement test counted 1 → 3 → 1 → 3 → 0 observed elements
and delivered an old close action after replacement.

**Heap.** Run `sh src/test/js/timeline-heap.sh`. V8 WeakRefs and forced GC
across event-loop turns cover three visits of 20 edits at 200 posts through
the production React host. Each mounted visit retained the current and
alternate edit and one watched host and row. All watched model, repository,
unrelated entity and graph generations were gone. After unmount every
watched reference cleared even with one Local.Work queued, and stayed
clear after drain. The view and queue remained live. The first development
bundle retained 3 model generations while mounted and 1 after unmount.
A local V8 snapshot traced this to React debug stacks. Production React
cleared the models. jsdom's selector cache still held the test host and
row until the probe switched from querySelector to class lookup. No
production workaround. This measures the host with a controlled queue,
not the WebKit heap, native resources or a live application runtime.

**Attached WebKit.** Both interactions.sh variants passed. The existing
readiness-interactions fixture restored 350 px, horizontal 280 px and
anchor offset 10 after delayed content, retained focus and rejected a
cancelled visit. That horizontal experiment is separate from the vertical
app list. `sh src/test/js/timeline-motion.sh` exercised the actual MotionList
with local expansion and a decoded 50 px image, 60 px preceding sibling
plus 40 px prepend, interruption, deletion, reuse, reorder and unmount.
The measured transform compensated all 100 px. Desktop motion observed
250 ms and no animation under reduced motion.

### Desktop and build comparison

From cotoami_desktop/ui, use a fresh numeric ID per run and wait for its
export before starting another. The scripts build signed local Tauri
release apps with dedicated identifiers. No notarization was requested.

```sh
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_TIMELINE=1 sh src/test/js/readiness-release.sh "$id" check
# Separate fresh ID for each four-process latency smoke
COTOAMI_CHECK_TIMELINE=1 sh src/test/js/readiness-writes.sh "$write_id"
```

[DOM and frame observations](step10-results/8b6b78e6/10D/desktop/observations.csv)
exclude ten warm-ups per direction and set. 104001 used the reference
list, 104002 the candidate. Both passed 9 checks including D4 (350 → 350,
other room 0), track seek 0.5, selection interruption, menu keyboard
handling, edit/fold/theme redraw, Mermaid viewer actual size and close.
P5 click through a frame after observing selection on Post 1000 had
35–36 ms p95 in both builds at 20 and 200 rows, 100 observations per
direction. P8 Repost 0997 open/close DOM p95 was 19/19 ms for reference
and 19/18 for candidate at each size (3 × 100 per direction, focus
checked). Candidate 200-row open max reached 94 ms versus 28 ms.
The frame polling, background compilation on some runs and sparse
outliers limit the conclusions. These are not first-paint measurements.

[Instrumented write traces](step10-results/8b6b78e6/10D/desktop/) use
104011 and 104012 with one process per operation and size. All eight
operations succeeded. Values are second-frame proxies in ms, one sample
per cell. Counts span the entire operation including other commits.

| Action | Rows | React ms | Trial ms | React shells / Markdown | Trial shells / Markdown |
|---|---:|---:|---:|---:|---:|
| P3 prepend | 20 | 32 | 33 | 21 / 22 | 21 / 4 |
| P3 prepend | 200 | 62 | 66 | 201 / 202 | 201 / 4 |
| P4 edit | 20 | 46 | 41 | 40 / 20 | 20 / 1 |
| P4 edit | 200 | 60 | 46 | 400 / 200 | 200 / 1 |

The P4 editor closes and changes edit-button availability for all rows.
The isolated one-shell result therefore does not describe the whole
release action. P3 still builds all shells and the trial sample is slower
at both sizes. Repeat and profile before expanding. Incidental publication
samples from disposable prepends cannot qualify P7. No draft replay.

**Additional checks.** 104003 forced React with all flags requested
(9/9). 104004 enabled all eight 10C flags and Timeline (11/11).
Both verified selection count and D4 anchor identity, −247 px relative
to the viewport before and after, plus 350/0 scroll offsets. Only
104004 also timed 0999, p95 35 ms in both directions and sizes. The
driver evolved during the runs. Earlier runs omitted the added assertions.
The combined run is a compatibility check, not a separate baseline.

[Tests and probes](step10-results/8b6b78e6/10D/probes/): sbt test
289/289 each for default and combined, Node 19/19. Four Vite production
builds passed. Uncompressed index JS bytes were 5,381,079 default,
5,368,926 forced React, 5,432,820 Timeline and 5,433,091 combined.
Only the two trials contained the new waiting and post key prefixes.
No test driver, motion or heap entry markers appeared in the four main
chunks. The generated experimental traces and sanitized release exports
are retained separately from builds and local heap snapshots.

**判断**　メイン画面の投稿一覧は一括切替で試験できる。10B の下書き同期、
10C と 10D の既定化は保留。先頭追加の全行更新と再投稿の外れ値を調べ、
初期 React、最適化 React、修正版、候補版で P3〜P5・P8 の反復測定と
実描画、割当、GC、実アプリの解放を確認する。P7 は別課題の解決後に再開する。
実機ではキーボードと支援技術、画像のドラッグとフォーカス復帰、図のコピーと
保存、外部リンクの受け渡しが残る。ブラウザ側の Timeline、検索結果、ピン、
詳細、トラバーサルへの拡大は、それぞれのスクロール・配置・リソース所有者を
確認し、最初の一覧の判定を終えてから行う。

## 10D — prepend invalidation and WebKit teardown

Reference `ae59d537`, repost fix `903c941f`, driver `df6c0f92`, animation
cleanup and probes `2c6a893d`. Same machine and offline fixture as the
first trial. [Evidence](step10-results/903c941f/10D/repeat/). The folder
names the first production fix. The final trial contains both fixes.
The full footer and all 10C flags were off for the release comparison.

### Why every row changed

The old TimelineArticle held a complete Modal.Repost, including the
focused room even when its label was hidden. Refreshing that record
invalidated every payload. A disposable comparator diagnostic counted
changed field names and identity checks without exporting user content.
In [105004](step10-results/903c941f/10D/repeat/writes-105004.json.gz)
all 200 existing misses on prepend were `dialog,payload`. No body, author,
visible room or destination name changed. This was a dedicated fresh
200-row prepend using the diagnostic bundle from 105001. Its timing is
excluded. Separately the unchanged-room-copy test reproduced 401 shells
and 201 bodies for initial display plus prepend. Replacing the equality
check with timestamp or ID equality would lose same-timestamp renames.

Only the trial now sends OpenRepost with the displayed original ID.
Modal.update rechecks existence and eligibility and builds the form from
the current repository. The measured path observes the new message and
checks the committed ID. The regression builds 201 shells and 201 bodies
total, including 200 on initial display. The retained button sees a
renamed room. A removed post or newly ineligible root cannot open a
dialog. Visible room and original-content invalidation remain independent.
This still resolves row inputs for the entire list. Construction counts
are not a count of comparisons, allocations or DOM writes.

### WebKit ownership

Run `sh src/test/js/timeline-webkit.sh` and `sh src/test/js/timeline-motion.sh`
from cotoami_desktop/ui. The attached probe mounts Browser.mountWith and
Renderer.react with the production TimelineView and MotionList, a small
fixture program, and a real image blob owned by the fixture. It edits
20 times at 200 rows per visit, expands a summary and viewer, prepends,
then releases the runtime. It replays events on removed nodes. A separate
probe tests both the legacy Flipper and MotionList through interruption
and unmount. No production GC or scheduling changes.

[WebKit 21624.5.1.11.3 observations](step10-results/903c941f/10D/repeat/webkit.txt):

- The first shorter allocation pass left one runtime and model reachable.
  With more collection opportunities both cleared, while all 8 sampled
  rows, unrelated rows, triggers and dialogs survived across 8 visits.
  Detached controls cleared. The issue persisted without the listener
  counter. Removing the prepend animation cleared the retained nodes.
- Disconnecting animation callbacks before cancel cleared all samples
  without needing to unset the effect. The shared animator now also
  disconnects on completion. No geometry or duration change.
- Four interrupted and four completed visits alternated. Each had 3,221
  tracked native listeners at the observation point and zero on disposal.
  Both observer target counts and live object URLs returned to zero.
  All sampled runtime, model, host, row, control, trigger and dialog weak
  references cleared. The fixture explicitly revokes the media URL.
  The offscreen diagram tests observer disposal, not an outstanding native
  export. WeakRef results after allocation pressure are observations,
  not a deterministic GC assertion or a whole-Desktop heap profile.

### Release protocol

Use two fresh numeric ids per build. Keep the window foreground through
the final export. Set `COTOAMI_VDOM_TIMELINE=1` only for the candidate.

```sh
COTOAMI_CHECK_TIMELINE=latency sh src/test/js/readiness-writes.sh "$write_id"
python3 ../../docs/design/scala-js-virtual-dom/write-report.py \
  "$HOME/Library/Logs/app.cotoami.webviewwrites/render-metrics" \
  "../../cotoami_node/target/desktop-webview-v1/writes-$write_id" --latency
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_TIMELINE=repeat sh src/test/js/readiness-release.sh "$id" check
```

The first diagnostic script changed while running and required launching
its finished bundle separately. 105001 and 105002 both stopped on hidden
windows at index 1. Their partial exports are archived separately.
The latency driver now requests visibility and focus inside its dedicated
app before measurement and still checks visibility. Fresh batches ran
serially. Some compilation overlapped both arms. The pre-cleanup builds
105005 and 105007 were superseded before launch. Each compressed trace
contains an array of original exports sorted by launch index. The write
report checked the integrity and exact post changes of each database copy.
No independent P7 replay was run. Incidental draft events are excluded.

### Results

[Write samples](step10-results/903c941f/10D/repeat/writes.csv). Desktop
release 105003 (React list) and 105008 (trial). Twenty independent launches
per operation and size per build, zero failures in all 160 verified copies.
Median / nearest-rank p95 / max in ms, synthetic click through the
second-frame proxy, including host cost. These reset-limited observations
are exploratory.

| Operation | Rows | React | Trial | React → trial shells | React → trial Markdown |
|---|---:|---:|---:|---:|---:|
| P3 prepend | 20 | 40.5 / 45 / 50 | 40 / 52 / 54 | 21 → 1 | 22–23 → 4 |
| P3 prepend | 200 | 78 / 88 / 88 | 66 / 73 / 75 | 201 → 1 | 202–203 → 4 |
| P4 edit | 20 | 43.5 / 48 / 48 | 46.5 / 57 / 57 | 20–40 → 20–21 | 20 → 1 |
| P4 edit | 200 | 58 / 74 / 74 | 52.5 / 73 / 75 | 200–400 → 200–201 | 200 → 1 |

Counts include intermediate states. Four Markdown renders on P3 include
work outside the new article. All 40 trial prepends constructed one shell.
The 200-row prepend recorded 8/55 React intervals over 50 ms versus 0/59
in the trial. All other write cells had zero. P4 continues to invalidate
buttons when the editor closes. The P4 median at 200 rows is below the
historical original and optimized values of 102 and 65 ms and P3 below
100 and 83 ms. At 20 rows P4 is above the historical optimized 42 ms.
Those [older measurements](step2.md) had three samples per cell and a
different protocol. They are context, not new paired runs.

**Smaller lists.** P3/P4 p95 at 20 rows increased by 7/9 ms. The p95
from click to matching commit was 33/31 ms in React and 29/29 ms in the
trial. The two slowest trial samples in each cell spanned four recorded
frame intervals. Median accumulated view time increased from 5/4 to 8/6
ms and from 6/6 to 12/10 at 200 rows. The trial does more work before
the React commit, including resolving inputs and constructing the list.
The tails cannot be attributed to extra commits alone. Profile this
work and repeat under controlled load before extrapolating the gains.

[Selection and Repost sets](step10-results/903c941f/10D/repeat/checks.csv).
105006 and 105009 passed all nine groups. Each operation used 3 sets of
10 warm-ups plus 100 measured observations per direction, size and target.
P5 checked Post 1000 and 0999, node identity, class and selection count.
P8 checked Post 0997, destinations, input focus, closing and stale clicks.
The table shows the range of per-set p95s in ms. Medians were 33–34 ms
for P5 and 16–17 ms for P8. Click through the frame after observing
selection and DOM polling for dialog presence are different endpoints.

| Endpoint | React 20 | Trial 20 | React 200 | Trial 200 |
|---|---:|---:|---:|---:|
| P5 select | 34–35 | 35–36 | 35–36 | 35–36 |
| P5 clear | 35 | 35–36 | 35–36 | 35–36 |
| P8 open | 18 | 18–19 | 18–19 | 18–19 |
| P8 close | 18–19 | 19 | 18 | 18 |

The previous 94 ms open was not reproduced (trial max 19 ms at 200).
D4 retained the same anchor at −247 px, restored 350 px, and started
the other room at 0. Both releases recorded 250 ms motion and none with
reduced motion. Menu, interrupted selection, diagram zoom, edit and
folding also passed. The smoke probes cannot establish first paint.

[Automated checks](step10-results/903c941f/10D/repeat/automated.txt).
Scala passed 291 tests each with default flags and all 10C flags plus
Timeline. The generated suites passed 57 and Node passed 19. Vite built
default, forced React, Timeline and combined. Checked production chunks
for probe markers and candidate keys. Repeated the V8 heap check,
direct and bridge interactions, and both motion hosts. Two additional
eight-visit WebKit runs had zero sampled survivors each, for 24 visits
across the three final runs. No first-paint, allocation profile or GC
pause trace from the actual Desktop WebContent process was obtained.

### Decision on other lists

**判断**　先頭追加での全行再構築と、アニメーション中の破棄で確認した
DOM 保持は修正済み。実描画の判定、20行での遅いサンプル、実アプリでの
保持と GC、保留中の P7 が残るため、step10.md の展開条件は未達。
通常起動はパスのみ。試験は `COTOAMI_VDOM_TIMELINE=1`、解除はこの変数を
外して再ビルド、全 React は `COTOAMI_VDOM_PATH=0`。10B と 10C の判断は維持。

| 対象 | 移行判断と必要な確認 |
|---|---|
| PaneSearch | 条件を満たした後の最小候補。親記事と詳細の操作は ModelessCoto を開く。検索固有の配送とページ追加、検索切替でのキーとスクロールを検証する。 |
| Browser CotoTimeline | SectionTimeline を共用するが別のランタイムと配送を持つ。ブラウザ側のキュー接続、非表示・再表示、リンク先と部屋切替を確認する。 |
| SectionPins | Document、Columns、Masonry 間で記事を再配置する。列移動、寸法監視、画像読み込みとスクロール所有者の検証が必要。 |
| SectionTraversals・詳細 | 同じ記事が複数の経路に出現する。出現単位のキー、横方向の遅延表示と取り消し、フォーカス復帰、グラフの解放が必要。 |

## 10D — Desktop input cost and displayed frames

[実行手順・環境・生データ](step10-results/cdfa1b92/10D/desktop/README.md)。
本番差分は 49418512 → cdfa1b92、検証用コードは 97a31bb2。
通常データは使わず、書き込みごとに専用の複製を用意した。
10B の下書き同期と P7 は調査対象から除外した。

### 入力解決と保持

1件の編集保存で一覧の構築要求が5回あり、行の memo 判定より前に
毎回全行の外枠・本文の入力を生成していた。1回の解決で共通の投稿先、
テーマ等をまとめ、現在の部屋・ノードの投稿 ID は不変の repository ごとに
遅延解決する。後者は React でも共用する。直近1組の一覧と入力を
WeakRef で参照し、回収済み、未対応環境、依存の変化時は全件を再解決する。
Model 自体はキーに含めない。記事は順序と参照を比較し、同一日時の差し替えを
検出する。送信待ちとローダーは再利用の対象外。新しい入力依存を追加する際は
TimelineArticle.Resolver と TimelineView の判定を一緒に見直す必要がある。

Desktop 106001 / 106005 で20行1回と200行3回の入退室、選択と解除各48回、
編集61回を実行。200行の保存60回では外枠・本文の生成がそれぞれ平均
1,000 → 450件、一覧入力処理の合計が保存当たり平均3.83 → 1.42 ms。
選択は repository が変わり、引き続き200件を解決する。平均1.33 → 1.39 ms。
全635回の一覧構築で各109,018 → 61,655件、計541 → 294 ms。
カウンター込みで各構成1セッションのため、絶対時間の比較には使わない。

両版とも最終離脱後の自然回収時点で Model は1,172件中3件、repository は
689件中3件が生存し、追加の割当負荷後も同数。残りは finalizer 到達を確認。
離脱直後に残っていた画面要素も、最終観測では一覧・スクロール領域・記事・
ボタン各4件すべて回収。抽出した外枠・本文も各546 → 309件すべて回収。
この範囲で保持の増加は見られない。生存3件の参照元、全ヒープの割当バイト、
GC の回数・停止時間、長時間運用の上限は未確定。

### 反復した書き込み

[集計](step10-results/cdfa1b92/10D/desktop/timings.csv)。
各20回、クリックから第2フレームまでの中央値 / p95（ms）。
先行2列は前回の105003 / 105008。106007 では他のビルドを停止し、
80件すべてで保存内容・ページ順・表示件数を確認した。

| 操作 | 行 | React | 前回 VDOM | 今回 VDOM | view 中央値 前回 → 今回 | commit p95 前回 → 今回 |
|---|---:|---:|---:|---:|---:|---:|
| P3 先頭追加 | 20 | 40.5 / 45 | 40 / 52 | 38 / 46 | 8 → 6 | 29 → 29 |
| P4 編集 | 20 | 43.5 / 48 | 46.5 / 57 | 45 / 51 | 6 → 5 | 29 → 26 |
| P3 先頭追加 | 200 | 78 / 88 | 66 / 73 | 65 / 70 | 12 → 8.5 | 52 → 48 |
| P4 編集 | 200 | 58 / 74 | 52.5 / 73 | 55 / 62 | 10 → 7 | 51 → 49 |

今回の20行で最も遅い先頭追加54 ms・編集53 ms は、対応する commit まで
30・26 ms で、いずれも4つのフレーム間隔をまたいだ。20行の差は縮小したが
React 比で p95 が1・3 ms 長い。200行の編集中央値は前回より2.5 ms 増えた。
全248区間で50 ms 超は0。実行時の負荷条件とフレーム境界の影響があり、
入力処理だけで遅延の全差分を説明できない。

### Desktop の画面反映

ScreenCaptureKit の対象を検証用アプリの PID とウィンドウに限定した。
クリック直前と操作後で異なる8px四方の領域のうち、90%以上が最終表示と
一致した最初の取得フレームまでの時間（ms）。観測対象は投稿時刻、編集本文、
選択枠、ダイアログ中央。フレーム欠落の可能性があり、WebKit 内部の paint
時刻や、ユーザーが変化を最初に識別できた時刻は確定できない。
P5 の予算は commit に対するもので、この表で代用しない。

| 操作 | 行 | React 106003 | 入力改善後 106008 | 重なりと移動の修正後 106011 |
|---|---:|---:|---:|---:|
| P3 単発 | 20 | 53.4 | 166.7 | 51.6 |
| P3 単発 | 200 | 65.2 | 185.7 | 84.7 |
| P4 単発 | 20 | 42.8 | 41.1 | 42.2 |
| P4 単発 | 200 | 75.0 | 43.8 | 45.9 |
| P5 選択 中央値 / 最大 | 20 | 40.5 / 44.5 | 55.8 / 59.8 | 40.6 / 63.5 |
| P5 選択 中央値 / 最大 | 200 | 39.5 / 41.9 | 40.5 / 49.3 | 40.5 / 44.2 |
| P8 開く 中央値 / 最大 | 20 | 43.5 / 61.0 | 61.0 / 68.5 | 52.8 / 62.2 |
| P8 開く 中央値 / 最大 | 200 | 54.9 / 62.6 | 45.1 / 63.1 | 43.5 / 46.5 |
| P8 閉じる 中央値 / 最大 | 20 | 48.8 / 57.3 | 40.1 / 57.6 | 56.9 / 59.0 |
| P8 閉じる 中央値 / 最大 | 200 | 55.4 / 57.6 | 48.9 / 58.8 | 55.7 / 58.0 |

選択・解除・開閉は各10回（この数で最近順位法の p95 は最大値）。
[全84操作](step10-results/25402e0c/10D/desktop/106011.csv)。
初回の取得失敗106002、後半にビルドが重なった106006、
時計ずれが許容2 msを超えた106009 は比較から除外した。

106008 では投稿時刻の位置は一定で、画面変化は51〜54 msから始まったが、
その中央に新記事が最前面で現れるまで173 / 191 ms を要した。
f49916b1 で VDOM の先頭記事だけを移動中の兄弟より前に置いた。
[106010](step10-results/f49916b1/10D/desktop/106010.csv) では200行で改善したが、
20行で新記事自体が約84px下から移動し267.8 ms かかった。
送信待ちの間に保存済み記事が先に届く順序でこの動きを
[再現](step10-results/25402e0c/10D/desktop/motion.txt)した。
25402e0c でアニメーション対象外の先頭行が消えた際、最初の既存記事を
最終位置に直接置く。他の行は従来どおり移動する。キャンセルで待ち行だけが
消える場合も同じ扱いになる。106011 は両サイズで16回の位置判定すべてに成功。
200行は React より19.5 ms 長く、反復するまで優劣の判断は保留する。

### 回帰検証と展開判断

- [入力改善後](step10-results/cdfa1b92/10D/desktop/automated.txt)に生成ソース4 suite 57件、
  V8 の強制 GC 3回分の入退室で解放後の監視対象はすべて0。
- [最終版](step10-results/25402e0c/10D/desktop/automated.txt)は sbt test で
  通常・10C全候補＋Timeline 各293件、Node 19件成功。Vite 本番の main JS は
  通常5,381,222、全 React 5,369,069、Timeline 5,436,384、同時5,436,653 bytes。
  最初の2構成で一覧候補の印がなく、全構成で診断コードの印がないことを確認。
  共有ランタイムや direct・bridge アダプターは変更していない。
- WebKit 21624.5.1.11.3 の[専用試験13回](step10-results/f49916b1/10D/desktop/webkit.json.gz)
  では毎回8画面を作成・破棄し、リスナー・Observer・URL 残数0、破棄後の配送0。
  一方、1回目には runtime と DOM が各2組、8回目には最後の1組が
  2度の割当負荷後も弱参照から取得できた。Model は0。追加の5回では
  初回観測から0で、残った場合にさらに8画面を作る条件分岐は実行されなかった。
  [最終版の再試験](step10-results/25402e0c/10D/desktop/webkit.txt)も両観測で0。
  残存した同一グラフのその後と参照元は未確認。Desktop の自然回収結果と分けて扱う。

**判断**　他の一覧への展開は保留。Desktop の入力割当と20行の応答は改善したが、
最終版での P3・P4 実描画の反復、P5 commit と P8 の再比較、弱参照が残る条件の
再現と保持経路、割当量・GC 停止時間、保留中の P7 が残る。
上記の一覧別の前提を維持し、通過後は PaneSearch から再評価する。
通常は10Aのみ。試験は COTOAMI_VDOM_TIMELINE=1 で再ビルドし、
解除時は同変数を外す。COTOAMI_VDOM_PATH=0 で全 React に戻す。
10B の下書き同期と10C・10Dの既定化は保留。

## 10D — Repeated display and animation lifetime

[実行条件と手順](step10-results/7c4b8402/10D/repeat/README.md)。
c7fdfc3d を基準に、ab6ab3ce で反復計測、483b3c9f で割当と GC の比較、
7c4b8402 で ListAnimator の終了処理を変更した。通常データには触れず、
各 Desktop ビルドに別々の Timeline 1000 複製を使用した。

### WKWebView の保持経路

システム WebKit 21624.5.1.11.3 で、各画面の先頭にあった1行の Animation、
配送関数、破棄関数、非同期処理のスコープを弱参照の監視に追加した。
[修正前](step10-results/7c4b8402/10D/repeat/base.json.gz)の3試験すべてで、
8画面の破棄後に Animation 8件が残り、同じ WebView でさらに8画面を
開閉すると16件に増えた。DOM ラッパーと runtime はこの試験では0だった。
effect を null にするだけでも16件残った。

[最小試験](step10-results/7c4b8402/10D/repeat/isolated.txt)で、
React と一覧を使わない div でもキャンセル後に Animation が残り、
document timeline を切り離すと回収されることを確認した。
完了時に直接切り離す試みでは playState が running に戻った。
完了・割込・破棄のいずれでも、ハンドラー解除、cancel、timeline 切断の
順に統一した。完了時は finished の解決を待ち、その後 idle と切断を確認する。
この変更は React の Flipper と VDOM の MotionList に共通する。

[対照試験](step10-results/7c4b8402/10D/repeat/held.json.gz)では
画面ごとに異なる対象を強参照した。配送関数または破棄関数を残すと
runtime とホストも残った。行またはダイアログでは同じ記事の要素が残り、
Animation 単独では runtime の残存を再現しなかった。強参照解除後はすべて0。
修正後の通常試験は [1回](step10-results/7c4b8402/10D/repeat/wk2.json.gz)、
[3回](step10-results/7c4b8402/10D/repeat/fixed.json.gz)、
[追加9回](step10-results/7c4b8402/10D/repeat/recheck.json.gz)の計104画面で、
各8画面の破棄後に2度の観測とも全項目0。イベント解除、Observer、
URL 解放、古い操作の無効化も成功。前回断続的に残った DOM と runtime の
参照元は特定できていない。今回確認した Animation の保持とは区別する。

### Desktop 反復測定

1起動で20行と200行を交互に20回ずつ開き直した。各訪問で編集保存と
先頭追加を行い、各サイズの最初の訪問では選択・解除、再投稿ダイアログの
開閉も各10回測定した。独立起動の反復とは異なる。前回と同じ判定領域で、
変更タイルの90%以上が最終状態に一致した最初の取得フレームを使用した。
WebKit 内部の初回 paint や全リフレッシュの欠落数は判定できない。
時計ずれの大きい107001、107005は除外し、失敗記録は残した。
107002は旧時計での補助測定。107003以降はフレームごとに時計を較正し、
局所的なずれが2 msを超えた場合は計測全体を無効にする。

[各操作の集計](step10-results/7c4b8402/10D/repeat/display.csv)。
中央値 / 最近順位法 p95、単位 ms。各10回のものは p95 が最大値に相当する。

| 操作 | 行 | React 107003 | 修正前 107004 | 修正後 107006 |
|---|---:|---:|---:|---:|
| P3 先頭追加 | 20 | 52.2 / 168.0 | 52.8 / 55.0 | 53.4 / 55.7 |
| P3 先頭追加 | 200 | 82.1 / 194.8 | 70.6 / 74.0 | 71.5 / 79.4 |
| P4 編集 | 20 | 41.8 / 59.4 | 42.7 / 44.1 | 38.1 / 43.7 |
| P4 編集 | 200 | 58.8 / 72.4 | 49.3 / 58.7 | 49.5 / 60.5 |
| P8 開く | 20 | 43.9 / 59.6 | 45.1 / 61.2 | 43.6 / 60.1 |
| P8 開く | 200 | 43.3 / 60.4 | 42.9 / 62.4 | 44.8 / 63.3 |
| P8 閉じる | 20 | 55.8 / 57.9 | 56.5 / 59.0 | 55.2 / 58.0 |
| P8 閉じる | 200 | 39.4 / 55.2 | 39.2 / 58.9 | 39.1 / 41.0 |

React では40回の先頭追加中、100 msを超えた8回すべてで投稿時刻の
中央に新記事がないフレームを観測した。VDOM では修正前後とも0回。
最終版の P3・P4・P8 はこの画面判定で100 ms内。P5 は選択クラスを
確認した時点の p95 が20行29 ms、200行31 ms。対応する DOM 更新の
上限の参考値で、ランタイムの commit 時刻を直接記録したものではない。
同じ操作の画面反映 p95 は46.3 / 43.1 ms。

### 割当と GC

[計測結果](step10-results/7c4b8402/10D/repeat/memory.csv)。
各エンジン・各版ごとに別プロセスで200行のマウント、20回の描画、
破棄を3回ウォームアップし、20回測定した。React は Frame.control、
VDOM は MotionList。並び替えなし。下表は他のビルド終了後の final の値。
試行版は別途 pilot に保存した。

| 指標 | React | VDOM |
|---|---:|---:|
| V8 GC 間の JS ヒープ増加累計 | 25.72 GB | 3.37 GB |
| V8 自然 GC 数 | 1,613 | 239 |
| V8 停止時間 p95 / 最大 / 合計 ms | 0.9 / 8.1 / 765.8 | 1.8 / 3.6 / 248.7 |
| Playwright WebKit JS メモリ観測最大 | 364.5 MB | 129.8 MB |
| WebKit GC イベント数 | 80 | 20 |
| WebKit GC 経過時間 p95 / 最大 / 合計 ms | 4.31 / 5.33 / 190.2 | 1.86 / 1.92 / 28.5 |

V8 の累計は Node と jsdom を含む割当の推定値。前回 GC 直後と次回直前の差を
加算し、境界の強制 GC は停止時間の集計から除いた。生の allocated が
増分の代わりに GC 前のヒープ全体と一致する区間があったため、両値を残した。
停止時間合計は下がったが1回の p95 は増えた。Scavenge だけでも同じ差があり、
回数は1,607 → 238、回収直後のヒープ中央値は223 → 274 MB。増加の因果は未確定。
WebKit の計測は Playwright WebKit 2203 の Inspector で行った。
GC イベント時間には並行処理が含まれ得る。サンプル最大値は累計割当ではない。
Desktop の WebContent 全体の割当バイトと実際の停止時間は未測定。

### 判断

[回帰試験](step10-results/7c4b8402/10D/repeat/automated.txt)は通常と10C全候補＋
10D 各293件、Node 19件、WKWebView の direct・bridge、React と VDOM の
移動・割込・破棄で成功。Vite 本番 main JS は通常5,381,261、全 React
5,369,108、候補5,436,423、同時5,436,692 bytes。診断用の印は全構成で不在。
ListAnimator の変更は React に戻しても有効。

**他の一覧への展開は引き続き保留。** 反復した画面反映とアニメーション解放は
改善した。旧 DOM・runtime の残存は再現しておらず、解消の断定は避ける。
P5 の直接 commit 比較、保留中の P7、実アプリのヒープと停止時間の確認を残す。
PaneSearch を通過後の最初の候補とし、Browser・Pins・Traversals の
固有条件は維持する。通常は10Aのみ。COTOAMI_VDOM_TIMELINE=1 で試験し、
解除は同変数を外して再ビルド、COTOAMI_VDOM_PATH=0 で全 React。
10B の調査、10C・10D の既定化は行っていない。

### 10D — Desktop commits and ownership

隔離した Desktop release の Main で React と Timeline 単独を比較した。
10B・10C は無効。P5 は各行数で先頭と次の投稿を各3セット、選択と解除を
110往復ずつ実行。先頭10往復を各セットから除き、方向ごとに600件を集計した。
操作から対応する revision の layout effect までの時間で、前節の画面反映とは別。
両版とも全件で revision が一致し、50 ms 超は0件。単位は ms、中央値 / p95。

| 行 | 操作 | React | VDOM |
|---|---|---:|---:|
|20|選択|5 / 7|5 / 7|
|20|解除|5 / 7|5 / 7|
|200|選択|10 / 13|11 / 14|
|200|解除|9 / 12|11 / 14|

200行では解除の差が大きい。Markdown 再生成の中央値は双方0。
各版1起動内の反復であり、1 ms 単位の差を起動間でも一定とはみなさない。

メモリ試験は P5 と別起動。各回20・200・200・200行で選択と解除各48回、
編集保存61回。計測用 release で fullLinkJS 後に残る Scala.js のコンストラクタを
数えた。親クラスの呼び出しを含み、インライン化、React 内部の JS、DOM、
ネイティブ割当を網羅しない。WebContent の物理 footprint は検証アプリとの
対応を確認して約100 ms 間隔で採取した。表の MB は十進、中央値 / 観測最大。

| 回 | 版 | コンストラクタ呼び出し | 標本数 | MB |
|---|---|---:|---:|---:|
|1|React|36,622,727|577|525 / 735|
|1|VDOM|56,435,545|573|444 / 798|
|2|React|35,222,220|579|435 / 661|
|2|VDOM|56,617,138|575|372 / 639|

2回目の増分は Function1 の共通ラッパーが約1,671万、VNode.Fields が約390万、
Tuple2 が約260万。共通ラッパーから呼出元までは確定できない。
200行の選択1回の観測区間の中央値は127,571→244,093、解除119,121→227,883。
初回もほぼ同じ差があり、次の割当調査ではこの操作で行のフィールド構築と
イベント関数の生成元を分ける必要がある。footprint の最大値の順は逆転しており、
呼び出し数から割当バイト数やヒープの優劣は判定できない。

両版とも最終退出1.5秒後、4訪問中1組の viewport、一覧、記事、ボタンが生存。
2回目に追跡した訪問番号は両版とも3（0始まり）。さらに5秒後も3、再訪して
退出すると3と4。計測終了後に一時オブジェクトを作る負荷をかけると React は
全回収、VDOM は4が消え、3の一組と Model 5、Repository 3、標本の Article と
Body 各5が残った。同時に残ったことだけでは参照の向きや恒久リークは確定しない。
Main の runtime はアプリ存続中のため、次の破棄試験とは寿命が異なる。

macOS の保護対象である当該 WebContent に xctrace Allocations を attach できず、
プロセスのログにも GC 記録がなかった。SIP の設定は変更していない。

WKWebView の専用試験では、配送を本番と同じ view に渡される Inbox 経由に変更し、
強参照を1訪問につき1つ残す対照を各3回実施した。以下は毎回一致した。

- runtime 単体、または別スコープで runtime.dispatch を呼ぶ関数を保持すると
  runtime は残るが host は消える。view の配送関数、enqueue、view、
  program、解決済み Promise の各単独保持で runtime と host は残らない。
- release と同じスコープで生成した旧試験の配送関数、または破棄関数を保持すると
  runtime、host、解決済み Promise が残る。行やダイアログまでは残らない。
  強参照を外すと次の観測で全回収。旧試験の関数が本番と異なる保持経路を
  作り得ることは確認できたが、通常時に誰が保持するかまでは分からない。
- 意図的な保持なしでも、最後の訪問7の DOM、runtime、破棄関数、Promise と、
  試験のローカル変数にしか置かない scope が2回の観測で一緒に残った。
  別スコープの関数と未接続の対照要素は回収済み。追加8訪問後にすべて消えた。
  試験の非同期処理も調査対象になる。Desktop の訪問3とは再訪後の挙動が異なる。
- 破棄後に関数内の参照を明示的に null にする対照と通常版を交互に各2回追加。
  対照では残存なし。通常版の1回でアニメーション完了を待った訪問3・5・7の
  scope、DOM、runtime が残り、再訪後には全回収。試行数が少なく、参照消去の
  効果やアニメーション起因とは断定できない。全試行で監視した listener、
  Observer、Blob URL は破棄後0、アニメーションの切断と古いイベントの無効化も成功。

別途、実アプリの検証用 release で Web Inspector を有効にして、200行の先頭を
110往復した。各版1回、P5 begin と end の間に収まるイベントを集計した。
ウォームアップを含む。上の commit 計測とは負荷も計測区間も異なる。

| 版 | 操作区間 秒 | partial / full | GC 区間中央値 / p95 ms | GC 区間合計 ms | 操作前 / 途中 / 直後 / 記録終了時のヒープ MB |
|---|---:|---:|---:|---:|---:|
|React|14.70|48 / 1|76.9 / 134.2|4,246|26.28 / 40.08 / 37.39 / 36.90|
|VDOM|15.65|56 / 1|112.8 / 129.9|5,441|25.50 / 41.64 / 39.30 / 36.89|

前回のスナップショットになかった ID の shallow size は順に React 16.34、
3.90、0.18 MB、VDOM 18.56、4.90、0.17 MB。標本間に消えた割当は含まない。
途中標本は開始後7.27秒と6.93秒で進捗は揃わない。full は両版とも途中標本の直前。
両版とも GC 区間内に開始した rAF は0だが、並行処理と停止の内訳は取れない。
Inspector 自身の負荷もあり、通常動作での累積割当 bytes と GC 停止時間は未確定。

Scala 293件、Node 20件、Vite 本番通常版・Timeline 候補版に成功。
検証用の識別文字列は両方の本番 JS で不検出。製品実装・共有アダプターの変更なし。
[実測値と再現手順](step10-results/c6fc7d21/10D/desktop/README.md) に記録した。

**P5 は50 ms の基準を満たすが、他の一覧への展開は保留する。**
選択時の構築増、退出後の参照元と実際の停止時間、保留中の P7 が残る。
PaneSearch、Browser、Pins、Traversals への展開条件は維持する。
通常は10Aのみ。COTOAMI_VDOM_TIMELINE=1 で候補を有効化し、外せば一覧は React、
COTOAMI_VDOM_PATH=0 で全 React。10B の下書き同期と10C・10D の既定化には触れていない。

### 10D — Selection construction and heap paths

[実測値・実行手順](step10-results/58abca90/10D/selection/README.md)。
macOS 26.7.1 arm64、システム WKWebView、Node 22.23.4。比較元は前節の
React と変更前 VDOM。今回も合成 DB の専用コピーで実行した。

最初の選択と最後の解除では、選択対象以外の全行で newIto が切り替わる。
200行なら199行のボタンが本当に増減する。旧 shell はそのたびに編集・削除・
ピン等の操作、見出し、投稿時刻まで構築した。本文の再利用だけでは防げなかった。
選択と newIto だけを除いた入力を既存の Memo で比較し、他の操作群と記事詳細を
別々に再利用した。選択状態の CSS、選択ボタンと新規イトの操作は従来通り更新する。
同一時刻での差し替え、権限、配送先等の比較は維持。今後この2領域で選択状態を
参照する場合は入力の分離も見直すこと。ルート・ランタイム・共有アダプターは変更なし。

200行での初回はコンストラクタ呼び出しの中央値が選択244,093→109,523、
解除227,883→93,113。前節の React は127,571と119,121。
20行でも32,053→17,543と30,423→15,893。編集を含む全区間では
56,617,138→48,100,170。VNode.Fields は1,087,842回、Function1 の
共通ラッパーは2,438,633回減った。一方で選択時は比較用のコピーを作るため、
TimelineArticle 自体は200→400回。編集保存時の全クラスの中央値も
323,426→335,618で、選択以外に同じ効果は見込めない。
Scala.js の親クラスを含む回数であり、実際の割当個数やサイズではない。

Desktop Web Inspector の200行110往復は14.92秒。区間内の GC は
partial 41、full 1、中央値88.5、p95 129.7、合計4,133 ms。
前節の VDOM は57件・5,441 ms、React は49件・4,246 ms。
操作前・途中・終了後の shallow size は38.81、40.00、36.27 MB。
直前標本にない ID のサイズは途中15.04、終了後2.00 MB。初期サイズ、標本時刻、
ビルド負荷が揃わず、各版1回。途中の full はスナップショット直前に重なる。
イベントの減少は参考値とし、累積割当量や JS 停止時間への換算はしない。

別の DB コピーでも200行の選択・解除は109,523と93,113で一致し、20行は
17,542と15,892。編集は332,418、全区間47,691,766。各571標本の WebContent
物理メモリ中央値 / 最大値は初回419 / 480 MB、2回目691 / 779 MB。
構築数が安定していても物理メモリは大きく変動する。

初回は4訪問の旧 DOM が退出1.5秒後に全回収。2回目は前節と同じく訪問3が
退出1.5秒後とさらに5秒後に残り、再訪直後は3と4が残った。追加の負荷後は
両回とも旧 DOM、追跡した Model、Repository、Article、Body が全回収された。
専用 WKWebView では listener、Observer、Blob URL の解放を確認した一方、
訪問5と7の DOM と runtime、試験の scope が2回の観測で一緒に残り、
さらに8回訪問した後に消えた。アプリの runtime とこの試験の runtime は
寿命が異なる。Node の20編集×3回では破棄後に監視対象の残存なし。

**Desktop の保持経路。** 最初の調査ビルド 109004 は編集78で保存操作の準備が
間に合わず中断した。調査専用にボタンの有効化を待ち、109007 で再実行。
旧 viewport と旧記事にそれぞれ訪問番号付きのプロパティを付けた。
別の未接続要素を window.timelinePositive から保持し、解析の対照とした。
退出直後に弱参照で見えた訪問3は最初のヒープ標本では既に消えていた。
再訪して退出した訪問4は開始後19.54秒と29.45秒で同じ経路を観測した。
同ビルドの最適化済み JS と照合した結果は次の通り。

- viewport は Function → JSLexicalEnvironment.Te → HTMLDivElement。
  Te.scrollTop を読む ScrollArea の layout effect の終了関数。
  Te 以外からの直接の入力はなかった。
- 記事は Function → JSLexicalEnvironment.t → TU → mF 配下の子孫 →
  TU.kf / tf。TU は Root.Mounted、mF は children、kf と tf は first と last。
  同じ環境に Root と Cleanup があり、dispose の bindings.foreach から
  イベント解除のために m.first を読む関数と一致する。最上位の Group にも
  空の bindings 用の関数ができていた。
- 30.93秒の最後の標本で対照も訪問4も消失した。上記は一時的な保持経路で、
  Inspector の root → Function は Internal。エンジン側の保持理由や前回の
  訪問3まで同じ原因だったかは確定していない。

**V8 の独立試験。** 200行固定で100往復、ビルドと重ならないように順序を巡回し
各3回。各列は3回の中央値。GC の pause は V8 のトレースで直接測定。

| 版 | GC 間のヒープ増加累計 MB | GC 回数 | 停止合計 ms | 停止 p95 ms |
|---|---:|---:|---:|---:|
|React|3,726|250|236.1|1.4|
|変更前|4,257|300|283.3|1.3|
|選択改善後|1,657|119|100.2|1.2|

選択改善後はヒープ増加が約61%減った。並行ビルド等があった試行では
停止時間のばらつきが大きく、別集計とした。これらは jsdom を含む Node の値であり、
Desktop の JavaScriptCore に適用しない。

**保持対策と再検証。** ScrollArea は接続中に位置を取得し、保存処理の finally で
viewport 参照を外す。Root は bindings がある時だけイテレータで解除し、Mounted
を捕捉する foreach を除去。範囲の detach に必要な子参照は処理後に空にする。
終了後のコードと Inspector の両方で確認した。109008 の再訪では19.46秒と
29.43秒の標本に旧記事はなく、保存関数から viewport への辺も消失。
負荷後の WeakRef では記事とボタンが消え、一覧と viewport は残った。
viewport への入力は root (ID 0) の Internal だけで、31.24秒の最終標本で消えた。
対照は削除前の4標本で検出し、削除後に消失。対策前後各1回なので、
WebKit 内部で一時的に生存する理由や発生頻度まで解明したとはみなさない。

P5 の直接比較は選択改善後、保持対策前に2起動。各起動2,400件で revision が
一致し50 ms 超は0。表はビルドと重ならない2回目の中央値 / p95（ms）。
初回の p95 は20行で4 / 4、200行で11 / 10（選択 / 解除）だった。

| 行・操作 | React（前節） | 変更前（前節） | 選択改善後 |
|---|---:|---:|---:|
|20 選択|5 / 7|5 / 7|4 / 6|
|20 解除|5 / 7|5 / 7|4 / 6|
|200 選択|10 / 13|11 / 14|9 / 12|
|200 解除|9 / 12|11 / 14|8 / 11|

最終版は Scala 通常・全 React・Timeline 各293件、Node 20件、経路解析の
Python 試験1件に成功。追加した解除失敗試験の初回は Node の Event を jsdom が
拒否し292件成功。対象 window の Event に修正して再実行した。WKWebView の
widget-probe.sh direct・bridge、timeline-motion.sh、timeline-webkit.sh に成功。
専用試験の8訪問は初回標本から追跡対象の残存なし。Vite 本番 main JS は通常
5,381,368、全 React 5,369,153、候補5,437,058 bytes。診断用の印は全構成で不検出。

**他の一覧への展開は保留。** P5 と選択時の構築増には改善の根拠が得られた。
新しい境界での P3・P4・P8 の実描画の反復、終了処理変更後の再測定、
旧 DOM の長期的な増加の有無、実アプリの累積割当量と GC 停止時間、
保留中の P7 が残る。通過後の最初の候補は PaneSearch。Browser は配送と
可視性・ナビゲーション、Pins と Traversals は固有の並べ替えや操作の検証を要する。
10B は未調査のまま、10C・10D は既定化せず通常10Aのみ。
COTOAMI_VDOM_TIMELINE=1 を外して再ビルドすると React 一覧、
COTOAMI_VDOM_PATH=0 で全 React に戻る。ScrollArea の参照解放は全構成に適用される。

### 10D — Post-cleanup display and sustained visits

[実行条件・標本・再現手順](step10-results/b1af1d5e/10D/desktop/README.md)。
製品コードは 3b507ea0 の状態で固定。選択時の再利用境界と ScrollArea、
Root の終了処理の修正をともに含む。React と Timeline 候補を合成データの
別コピーで順に実行した。10A のみ既定のまま。下書き同期の再調査や P7 は行わない。

**画面反映。** 1起動160操作、各行数で先頭追加と編集を各20回、再投稿
ダイアログの開閉を各10回。操作直前から、対象領域の変更タイルの90%以上が
最終値と一致した最初の取得フレームまで。中央値 / 最近順位法 p95、単位 ms。
10回の群では p95 が最大値。DOM 確認と最初の1タイルの一致は別列に保存した。

| 操作 | 行 | React 110001 | Timeline 110002 |
|---|---:|---:|---:|
|P3 先頭追加|20|40.6 / 172.0|38.9 / 50.8|
|P3 先頭追加|200|77.2 / 207.9|65.5 / 78.3|
|P4 編集|20|35.1 / 45.4|30.9 / 45.3|
|P4 編集|200|60.5 / 64.3|45.7 / 58.5|
|P8 開く|20|46.8 / 60.8|45.2 / 61.5|
|P8 開く|200|40.6 / 51.6|42.5 / 53.3|
|P8 閉じる|20|38.8 / 57.9|48.6 / 57.4|
|P8 閉じる|200|42.9 / 57.8|39.9 / 47.2|

候補は対象120操作すべて100 ms内。P8 は20行の閉じる操作の中央値が
9.8 ms増えた一方、p95 はほぼ同じ。React の P3 は各サイズ4件ずつ100 msを
超過し、8件すべてで投稿時刻の中央が他要素に覆われるフレームを確認した。
候補は40件すべてで16回の前面確認に成功。局所時刻誤差は最大0.050 / 0.122 ms。
候補の終了時の時計差は −4.83 ms。各フレームで補正しており、従来の局所誤差
2 ms以内の条件を満たす。WebKit 内部の初回 paint、全リフレッシュの欠落数、
独立起動間のばらつきはこの方法では確定しない。

**連続訪問。** WebContent の physical footprint を約10 Hzで取得。
20行と200行を交互に40訪問、各版で選択・解除80往復と編集保存120回。
退出ごとに600 ms待った後の1秒間の中央値を求め、10件ずつ中央値を取った。
単位は十進 MB。待機は最終退出後15秒、負荷後は一時オブジェクト生成と
さらに15秒の待機を経た時点。いずれも末尾1秒を使用した。

| 版 | 1–10 | 11–20 | 21–30 | 31–40 | 待機 | 負荷後 |
|---|---:|---:|---:|---:|---:|---:|
|React 110003|488.7|376.9|372.0|362.1|289.7|268.5|
|Timeline 110004|491.0|373.8|379.0|400.6|304.4|310.9|

操作期間の中央値 / 最大は React 387 / 750 MB、候補 401 / 757 MB。
各退出で観測した旧 DOM の最古のものは双方とも4訪問前まで。
最後の退出直後の観測では React 2訪問分、候補1訪問分が残ったが、
15秒待機で双方とも0。候補の Article、Body の標本も0、負荷後の
Model、Repository は双方とも各3件。未監視のオブジェクトの解放は保証しない。

**割当の手掛かり。** 40訪問の Scala.js コンストラクタ呼び出しは
React 63,823,280回、候補75,518,575回。200行での操作ごとの中央値は
選択127,571 → 109,324、解除119,121 → 92,715、編集201,646 → 332,418。
選択の改善は編集には及ばず、編集時の再構築範囲は次に調べる価値がある。
累計には部屋移動やページ追加も含むため、差の全てを編集に帰属できない。

**Desktop の GC。** 200行 P5 を各1起動、初回10往復を含む110往復。
Inspector の JavaScript & Events と Memory だけを有効にして、前回の
ヒープスナップショット取得に伴う負荷を外した。

| 指標 | React 110005 | Timeline 110006 |
|---|---:|---:|
|記録対象区間（秒）|11.155|11.219|
|partial / full 件数|44 / 2|49 / 3|
|GC イベント合計（ms）|168.9|157.0|
|イベント中央値 / p95 / 最大（ms）|3.3 / 5.2 / 11.4|2.6 / 8.2 / 11.3|
|GC と重なる rAF 間隔 p95 / 最大（ms）|19.76 / 24.67|20.84 / 24.32|
|全 rAF 間隔 p95 / 最大（ms）|17.65 / 91.08|17.66 / 92.76|
|JavaScript カテゴリ範囲（各22標本、MB）|272.7–438.9|123.8–131.6|

候補は合計が短い一方で件数と p95 は増えた。50 ms超の間隔は3 / 4件で
全件が記録された GC の区間外。今回 GC 中に rAF の開始は観測しなかったが、
並行処理の有無や JS が実行できなかった時間は分からない。前回のスナップショット
付き記録と合算しない。Inspector の影響と起動差があり、JS カテゴリの増減や
コンストラクタ数から累積割当 bytes は求められない。保護された WebContent への
Instruments の接続制約は未解決で、Desktop の正確な GC 停止時間も未測定。

**80訪問への延長。** 40訪問の候補で後半の退出後メモリが増えたため、
別の DB と新規プロセスでまず候補を再実行した（110007、504秒、560操作）。
10訪問ごとの退出後中央値は 658.9、381.4、374.2、376.7、679.3、697.6、
512.2、500.8 MB。操作中の最大は834.3 MB。最古の旧 DOM は5訪問前まで。
最後の自然観測で直近3訪問分が残った。15秒の待機後には監視した旧 DOM と
Article、Body の標本は全件消え、Model と Repository は各3件となった。
物理メモリは同時点で396.9 MB、割当負荷と再待機後で375.0 MB。
200行の選択・解除・編集の呼び出し中央値は40訪問時と一致した。

同じ80訪問を React でも実施（110008、508秒、560操作）。
退出後中央値は 370.3、369.7、375.3、370.3、378.8、510.9、504.2、
501.0 MB。最古の旧 DOM は4訪問前まで。15秒待機後も直近1訪問分が残り、
割当負荷と再待機後に0、Model と Repository は各3件。物理メモリは
431.8 → 376.4 MB。200行の呼び出し中央値は React でも40訪問時と一致した。

両版とも最後の10訪問は31–40回より約125–130 MB高く、負荷後は約376 MBに
近づいた。候補だけの単調な増加や監視対象の累積保持は確認されなかった。
一方、操作中の中央値 / 最大は React 424.5 / 784.8 MB、候補508.4 / 834.3 MB。
特に41–60回の差が大きい。各1起動、約8分半で計測器自身の蓄積もある。
長時間の安定性を判断するには、カウンターと WeakRef を外した反復が必要。

**判定。** Scala 293件、Node 20件、Python 3件が成功。隔離した Vite 本番ビルドと
Desktop リリース検証アプリ8本で測定。製品と共有アダプターは変更していない。
P3・P4・P8 の画面反映は今回の条件で良好だが、長時間のメモリ、編集時の生成量、
Desktop の割当量・停止時間、別途保留中の P7 が残る。Search への拡大は保留。
Browser にはさらに独自の配送・可視性・ナビゲーションの検証が必要。
10A のみ既定。Timeline は COTOAMI_VDOM_TIMELINE=1 で有効、未設定で React、
COTOAMI_VDOM_PATH=0 で全体を React に戻す。10B・10C の扱いも変更なし。

### 10D — Editor actions and uninstrumented visits

[実行条件・標本](step10-results/6ee0c838/10D/desktop/README.md)。
10A のみ既定、10B・10C と下書き同期は変更せず。合成 DB の個別コピーを使用。

**原因と境界。** 編集ダイアログの有無は全行の編集ボタンの disabled と
ツールチップに影響する。従来は選択と New Ito だけを除外した入力を
他の操作と記事詳細にも渡したため、開閉のたびに両方のメモ化が外れた。
本文自体には別の比較がある。fdcfc17e で DOM 順を保ったまま Pin と Edit を
分離し、残る操作と詳細には editing の変化を渡さない。投稿は同じ更新日時でも
参照を比較し、Edit は保存後の最新の投稿を送る。この分割は他の操作や詳細が
editing を読まないことが前提。今後依存を加える場合は比較も変更する。
200行の回帰試験では開く操作で残りの操作群と本文の再構築は0件、
1件を変更して閉じると各1件。フォーカス、ボタンの同一性、無効化と
ツールチップの復帰、最新のイベント引数を確認した。

**長時間比較。** 各版80訪問、560操作。計測用コンストラクタフックと
弱参照追跡を外し、終了後の人工的な割当負荷も廃止した。自動操作と退出の
時刻記録は残し、専用 WebContent の physical footprint を外部から計測。
各10訪問の退出後中央値と操作期間・待機後の値は以下の通り。単位は十進 MB。

| 版 | 1–10 | 11–20 | 21–30 | 31–40 | 41–50 | 51–60 | 61–70 | 71–80 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
|React 111001|677.9|431.8|409.6|403.8|416.4|420.7|424.6|415.4|
|候補 111002|595.9|627.4|585.7|583.7|581.5|438.7|455.7|454.7|

| 版 | 操作期間（秒） | 中央値 | 最大 | 15秒後 | 75秒後 |
|---|---:|---:|---:|---:|---:|
|React|506.6|438.7|789.2|350.2|319.1|
|候補|502.5|541.3|773.9|382.0|357.1|

前回の両版の後半の段階的増加は再現せず。候補は51訪問以降に下がったが、
最後の10訪問は39.3 MB、75秒後も38.0 MB高い。前回から製品と試験条件の両方が
変わり、各版1起動で前半には別ビルドも重なった。差を追跡コードだけに帰属
できず、長期リークの有無や保持元もこの指標からは確定できない。

**生成量の再測定。** 同じ memory 手順で200行を20編集ずつ3巡。
数値は操作ごとの Scala.js コンストラクタ呼び出し中央値。保存はクリックから
本文の反映とダイアログ終了を確認して約100 ms待つまでを含み、編集を開く操作は含まない。

| 版 | 保存60件 | 選択36件 | 解除36件 | 保存から DOM 確認 p95 |
|---|---:|---:|---:|---:|
|React 108006|201,646|127,571|119,121|53 ms|
|変更前 109005|332,418|109,523|93,113|39 ms|
|変更後 111003|235,173.5|111,922|95,313|34 ms|

保存時は29.3%減、React 比では16.6%多い。UI の中央値は38,702 → 20,985、
ライブラリは277,347 → 195,621.5。選択・解除には比較入力が増え、約2%増加した。
保存時の入力解決は引き続き中央値5パス、Article と Body の入力生成はそれぞれ
400回。今回減ったのはその後の再構築であり、全行分の再解決は残る。
負荷後の監視対象は旧 DOM、Article、Body が0、Model と Repository は各3。
過去の別起動との比較であり、計測中の DOM 確認時間を実描画時間として扱わない。

**Desktop での編集20回。** 保存単体とは別に、200行で編集開始、入力、保存、
本文と同一性の確認、待機を含む全サイクルを Web Inspector で比較した。
各版1起動。スナップショットを無効にした記録のみで GC 区間を集計した。

| 指標 | React 111004 | 候補 111005 |
|---|---:|---:|
|操作区間（秒）|10.538|10.160|
|partial / full 件数|25 / 2|24 / 2|
|GC イベント合計（ms）|113.1|95.4|
|GC イベント p95 / 最大（ms）|9.4 / 10.2|8.7 / 10.0|
|全 rAF 間隔 p95 / 最大（ms）|26.29 / 101.38|21.66 / 98.54|
|GC と重なる rAF 間隔 p95 / 最大（ms）|43.60 / 45.53|92.29 / 97.15|
|JS カテゴリ範囲（MB）|128.8–165.1|155.5–172.6|

50 ms超の間隔は13 / 12件。GC と重なったのは候補の92.29 msと97.15 msの
2件で、重なった partial イベントは2.30 msと3.94 ms。長い間隔全体を
GC 停止とみなせない。rAF にはアプリ側のコールバックも含む。

別起動でヒープを採取した。React 111006 の浅いサイズ合計は開始前26.29、
9.31秒時点48.28、終了後41.94 MB。候補 111007 は25.99、9.15秒時点43.82、
終了後44.43 MB。中間標本で開始前になかった ID は24.93 / 19.08 MB、
うち FunctionCodeBlock と UnlinkedFunctionCodeBlock が18.66 / 16.55 MB。
採取時の編集段階は一致せず、短命な割当は抜け、コードの生成も含む。
保護された WebContent への Instruments 接続制約は残り、累積割当 bytes と
実際の JS 停止時間は依然未測定。両指標の改善とは断定しない。

**判定。** Scala 294件、Node 20件、Python 4件が成功。Vite 本番ビルドを
使う隔離 Desktop アプリ7本、WKWebView の timeline-webkit と timeline-motion
を実行。8巡の終了時にイベント、Observer、URL、監視対象の残存は0。
共有アダプターは未変更。今回の変更後に画面反映の全比較は再実施していない。
編集の生成量と待機後のメモリ差、実際の割当・停止時間、P7 が残るため
Search への展開は保留。Browser にはさらに個別の配送と表示遷移の検証が必要。
COTOAMI_VDOM_TIMELINE=1 でのみ候補、未設定で React 一覧、
COTOAMI_VDOM_PATH=0 で全 React。10B の調査と10C・10D の既定化は保留。

### 10D — Repeated footprint, live samples and incremental inputs

[生データの抜粋・集計と再現手順](step10-results/ac1eb032/10D/desktop/README.md)。
前回と同じ合成データを毎回複製。10A のみ既定、10B と10C は無効。
下書き同期と P7 は対象外。製品は変更前 96b0e11c、変更後 ac1eb032。

**再現性。** 計測用フック、弱参照追跡、人工負荷を入れない plain80。
初めに React と変更前の候補を交互に2回ずつ実行し、変更後の候補は別に2回実行。
各回80訪問、560操作、操作期間約503–508秒。ビルドと試験の重複を避けた。
各行は別のプロセス。専用 WebContent の physical footprint、十進 MB。

| 版 | 操作中中央値 | 最大 | 最後の10訪問の退出後中央値 | 15秒後 | 75秒後 |
|---|---:|---:|---:|---:|---:|
|React 112001|396.5|747.1|357.8|304.7|254.1|
|変更前 112002|468.4|750.7|457.1|381.2|350.2|
|React 112003|375.8|752.0|361.6|303.1|253.1|
|変更前 112004|383.0|713.0|370.6|309.8|268.3|
|変更後 112008|481.5|718.4|474.2|394.1|362.0|
|変更後 112009|378.1|697.2|367.5|318.8|267.1|

変更前の75秒後の差は順に +96.1、+15.2 MB。変更後も両起動で React の
範囲を上回った。112008 は51–60回で526.6 MBまで上がった後に下がり、
112009 は31–40回351.4 MBから最後の10回367.5 MB。毎回同じ傾きで増える
現象は再現していないが、高い水準にとどまる起動がある。各版2回で順序は固定。
差の原因を特定したり、今回の変更で物理メモリが改善したと結論したりはできない。

**入力の差分化。** 一覧全体の一致を先に確認し、外れた場合にも直前の弱参照が
生きていれば同じ位置の同じ投稿を調べる。投稿 ID や日時だけでは再利用しない。
元記事、読み込み前を含む親記事、表示される部屋、ルート投稿の有無、選択、
権限、配送先などを検査する。部屋情報更新時は転載とコトノマ本文を再解決。
編集ダイアログの開閉だけなら既存の入力からフラグを更新する。編集ボタンの
無効化が全行に及ぶのでシェル用の入力は引き続き生成する。強参照キャッシュや
別ランタイムは追加していない。弱参照が消えたときや共通の依存が変わったときは
従来どおり全行を解決する。Resolver に依存を追加するときは Batch も更新すること。

**生成量と生存標本。** 別の lifetime 試験で200行を20編集ずつ3巡。
保存60回の本文入力（TimelineBody）生成中央値は変更前112005の400、
投稿と親参照だけを差分化した中間版112006の200、部屋更新にも対応した
112007の1。112007 の内訳は1個が38回、200個が2回、201個が20回。
全行解決が起きた回の個別原因は未特定。入力パスの所要時間の中央値は
2 → 1 ms。選択時は全行に New Ito の変更が波及し得るため、選択変更を
この再利用の対象にはしていない。

追加の112010では60回中48回が1個、12回が201個。lifetime の最終版2試行を
合わせると120回中86回が1個。全行の操作状態を切り替える際の浅いコピーも
含む TimelineArticle は各回の中央値201個。入力の再解決回数と区別する。

| lifetime | 本文入力の総生成数 | 表示中の負荷後に残った本文標本（各巡） | 退出・負荷後に残った本文標本 | 同時点の旧 viewport |
|---|---:|---|---|---|
|変更前 112005|67,410|4 / 6 / 4|0 / 0 / 5|0 / 0 / 1|
|中間 112006|45,535|3 / 12 / 12|0 / 0 / 0|0 / 0 / 0|
|変更後 112007|30,591|2 / 3 / 18|0 / 0 / 0|0 / 0 / 0|
|変更後 112010|24,836|2 / 2 / 3|0 / 3 / 0|0 / 1 / 0|

総数は準備・選択・ページ追加も含む。本文は197件に1件の標本で、負荷を
かけても GC は保証されない。変更前は20編集直後の本文標本63 / 72 / 25件の
多くが表示中の負荷で消えた。変更後112010も6 / 5 / 15件から減った。
表示中の Mounted 生存標本は変更前66 / 66 / 67件、変更後112010も同じ。
Mounted の生成累計は4試行とも69,176件。入力の一時生成と表示中の保持は
異なる動きを示した。全件監視した Batch は各巡の表示中の負荷後に全て0件。

112007 は200行の3巡終了後に対象 DOM が0件となったが、別途最後に再訪した
20行の DOM（番号4）が負荷後に残った。112010では2巡目の退出後に1訪問分が
残り3巡目に消えた。最後の再訪後の負荷と追加15秒待機でも旧 DOM は0件。
同じ参照が常に回収されることの証明にはならず、弱参照で未監視の JS、
WebKit 内部の領域や物理メモリ差の内訳も不明。

**従来手順との比較。** 途中で負荷をかけない memory 112013 では200行保存
60回中33回が本文入力1個、27回が201個。生成数の中央値は前回111003の
235,173.5 → 210,873（10.3%減、既存 React 108006の201,646より4.6%多い）。
p95 は250,497 → 226,622。選択と解除の中央値は111,922 → 112,346、
95,313 → 95,737とわずかに増えた。保存時の DOM 確認 p95 は34 → 35 ms。
累積割当バイト数と GC 停止時間は引き続き不明。

**P5。** 対応する commit までを測定（112012）。20行の選択 / 解除 p95 は
6 / 6 ms、200行は13 / 12 ms。各600件、リビジョンの不一致と50 ms超は0件。

**画面反映。** 112011 で変更タイルの90%以上が最終状態に一致した取得
フレームまでの p95（ms）。各サイズ P3 と P4 は各20回、P8 は開閉各10回。

| 行 | P3 先頭追加 | P4 保存 | P8 開く | P8 閉じる |
|---|---:|---:|---:|---:|
|20|56.05|41.32|61.71|57.02|
|200|72.94|55.25|62.09|55.11|

対象120件で100 ms超は0件。全40件の追加で前面確認成功。
各フレームの局所時間誤差は最大0.032 ms、終了時の時計差は3.97 ms。
別途選択・解除の画面反映には最大57.92 msかかった。P5 の判定点は上記の
commit。WebKit の内部 paint 時刻、全リフレッシュの欠落数は未確定。

**判定。** Scala 296件、Node 21件、Python 4件、WKWebView の
timeline-webkit と timeline-motion に成功。共有アダプターの変更なし。
入力再利用を維持し、Search への展開と既定化は保留。生成量減少と
測定した時間予算は良好だが、起動ごとに大きく変わる物理メモリ差、
最終再訪直後の断続的な DOM 生存、Desktop の累積割当・停止時間、P7 が残る。
特に高い水準に入った同じプロセスの退出前後で JS ヒープとネイティブ側の
内訳を対応付ける必要がある。現時点では累積リークとも解消済みとも判定しない。
COTOAMI_VDOM_TIMELINE=1 で候補、未設定で React 一覧、
COTOAMI_VDOM_PATH=0 で全 React。10B の同期と10C・10D の既定は変更なし。

通常、候補、候補指定と PATH=0 の併用で通常配布用 Vite ビルド成功。
3構成の JS で timelineTrace、timelineProbeViewport、Start edits、
Edit cycle begin がないことを確認。今回の強制フォールバック確認はビルドまで。

### 10D — Same-process memory breakdown and toolbar reuse

[再現手順と測定値](step10-results/1368b8ff/10D/desktop/README.md)。
隔離した Desktop リリースで 10A と Timeline のみ有効。20行と200行を交互に
80回訪問、560操作。生成計測や弱参照を入れず75秒待機し、その後にだけ
時刻マーカーのボタンを追加した。各回で同じ WebContent を起動時から追跡。
MB は十進、vmmap の M は MiB。開始前に高水準を330 MB以上、低水準を
290 MB以下とした。今回は候補内の比較で React の再測定はしていない。

| ID | 製品 | 操作中中央値 MB | 最大 MB | 待機75秒 MB | その後の WebKit Malloc zone SWAPPED MiB |
|---|---|---:|---:|---:|---:|
|113001|変更前|466.2|770.8|339.8|224.8|
|113002|変更前|378.9|719.0|265.8|0|
|113003|変更前|386.5|718.8|282.9|1.5|
|113005|変更後|381.8|733.1|257.3|0|
|113006|変更後|376.3|711.7|264.0|0|

**高水準に移った時点。** 113001 は退出時中央値が21–30回目の368.7 MBから
31–40回目の655.9 MBへ上昇。隣接する約100 msの標本で常駐量が213.3 MB
減ったとき、物理フットプリントは206.4 MB増えた。他4回では最大の常駐量
減少時にフットプリントも減った。起動直後からの固定差では説明しにくい。
変更後も最初の10回の退出時中央値は628.0、596.3 MBと高く、その後低下した。

**Inspector 接続前。** 113001 / 113002 の順に、待機終了後の vmmap では
物理358.4 / 253.7 MiB、WebKit Malloc zone の常駐145.8 / 798.9 MiB、
割当中259.1 / 480.4 MiB、件数1,106,621 / 1,253,606。高水準側の割当残は
むしろ少ない。footprint の WebKit malloc Dirty は274 / 163 MB、
Reclaimable は57 / 668 MB、JIT Dirty は35 / 34 MB、graphics は23 / 23 MB
（各ツールの表示単位）。差の中心は WebKit malloc の回収可能量と物理計上。
これらは重複する別の集計で、待機終了時とも時点が異なる。

圧縮や回収状態の違いと整合するが、SWAPPED だけでディスクへの退避や
圧縮の契機は確定できない。113003 / 5 / 6 で追加したシステム全体の
圧縮ページ増分は32,022 / 0 / 36,783、swapout は全て0。各回の最大常駐減少
前後約2.5秒では圧縮増分0。高水準の回にはこのカウンターがなく、特定の
プロセスへの帰属もできない。端末全体への意図的な負荷は加えていない。

**同じプロセスでのヒープ。** 113001 / 2 の各2記録をマーカー2点で同期
（時刻差の幅0.61 ms以内、最寄りのネイティブ標本まで52 ms以内）。
接続後、割当記録前の中央値は物理386.42 / 323.20 MB、Inspector の
JavaScript 67.68 / 152.86、Page 280.53 / 201.81、JIT 36.57 / 1.59 MB。
接続と記録自体で変動し、低水準側では既に partial GC が4回発生した。

JavaScript Allocations を追加すると両方で full GC が発生。最初のヒープは
240,926 / 240,946ノード、shallow 合計19,824,696 / 19,826,513 bytes。
次も両方約20 MB。記録中の JavaScript 中央値34.66 / 34.83 MB、
Page 202.89 / 203.44 MB。採取後の WebKit 割当中88.7 / 88.8 MiB。
この差から持続的な JS 生存量の増大は見えない。採取前の一時生成、
ネイティブ保持、JIT 解放の寄与までは分離できない。full GC イベントの
67.75 / 75.55 ms は採取時の値で通常操作の停止時間には使えない。

**改善と回帰。** TimelineView ごとにツールの不変属性・アイコン・hover
処理を共有。行別のクリック、busy、翻訳は描画ごとに設定する。旧112013
と113004の memory で200行の生成呼び出し中央値は選択112,346→96,393、
解除95,737→87,744（各36件）、保存210,873→182,717（60件）。
全期間の VNode.Fields は1,435,851→622,918。弱い入力キャッシュの生存も
変わるため、差の全てをツールに帰属させない。負荷後の追跡対象で
Article、Body、旧DOMは生存0、Model と Repository は各3で従来どおり。
生成回数は累積割当バイト数とは異なる。

Scala 297、Node 21、Python 7件成功。WKWebView の timeline-webkit と
timeline-motion 成功。113007 の20/200行で P3・P4・P8 と選択・解除を
含む160操作は90%タイル一致まで最大77.39 ms、遮蔽0。113008 の P5 は
対応する revision が2,400件全て一致、最大16 ms。通常、候補、候補と
PATH=0 併用の Vite 本番ビルド成功。配布 JS に計測マーカーなし。
強制フォールバックは今回ビルドまで。共有アダプター変更なし。

**Search は保留。** 変更後2回は従来の低水準と重なり、高水準を防げた
根拠には足りない。次の比較では React と候補の両方で常駐量急減を捕捉し、
同じ圧縮・回収状態で退出後の差を確認する。通常の退出直後に断続的に残る
DOM、Desktop の累積割当と通常時の GC 停止、P7 も未決。10B の下書き同期、
10C・10D の既定は変更なし。COTOAMI_VDOM_TIMELINE=1 で候補、未設定で
React 一覧、COTOAMI_VDOM_PATH=0 で全 React。

### 10D — Paired pressure and terminal host cleanup

[再現手順と検証データ](step10-results/e94d63c5/10D/desktop/README.md)。
高い物理メモリ使用量は両版で再現した。一方、候補で一覧の外枠を
一時的に保持する経路を特定できたため、この経路だけを修正した。
10B の下書き同期、P7、10C・10D の既定設定は変更していない。

#### 高使用量の条件

隔離した Desktop リリースで、各回新しい合成 DB と WebContent を使用。
10A は有効。計測フック、弱参照、Inspector 接続なしで各80訪問・560操作。
システム全体への意図的な負荷は加えていない。従来どおり75秒待機後
330 MB以上を高水準、290 MB以下を低水準とした。1組目のみ約1分ごとに
vmmap を採取し、2組目は逆順で途中の採取を外した。最後の2回は修正後の
製品で別々に実行した。MB は十進、右端は footprint の表示単位。

|ID|一覧|操作中中央値 MB|最大 MB|待機75秒 MB|システム圧縮ページ増分|WebKit malloc Dirty / Reclaimable|
|---|---|---:|---:|---:|---:|---:|
|114001|React|488.7|741.2|351.3|675,833|253 / 313 MB|
|114002|候補・修正前|463.3|674.1|343.1|189,264|243 / 352 MB|
|114005|候補・修正前|548.2|719.8|374.4|816,437|273 / 172 MB|
|114006|React|562.4|771.8|338.0|81,916|231 / 459 MB|
|114012|候補・修正後|375.6|598.9|280.1|28,378|184 / 463 MB|
|114017|React|461.3|898.2|331.8|375,342|233 / 454 MB|

前2組の待機後の候補差は −8.2 / +36.4 MB。高水準の原因を候補固有の
割当や起動順だけには帰せない。前回113001の隣接標本で見た常駐100 MB以上減・
物理100 MB以上増の同時発生は今回0回。高水準になる必要条件ではない。
変化が複数標本にまたがったため、探索的に1秒以内の最大常駐減も調べた。
114001、114002、114005、114017では1、2、8、12訪問目に299、80、693、
386 MB減り、同じ区間で物理は7、68、77、118 MB増えた。各末尾の前後3秒内に
システムで約32.2万、5.1万、35.6万、34.5万ページの圧縮増があった。
114006は最大常駐減と同時に物理も減った。全回で swapout 増分0。

カウンターのある前回分を含め、低水準4回の全区間圧縮増は0～36,783ページ、
高水準5回は81,916～816,437ページ。高水準では待機後の WebKit malloc Dirty
も大きい。圧縮・回収状態は比較条件として有用だが、OS全体の観測値から
個別プロセスの圧縮や因果、一般的なしきい値は確定できない。114012と
114017の割当残は265.0 / 266.9 MiB。圧縮条件の異なる物理差51.7 MBを
修正効果とはみなさない。

#### 退出後の保持経路と対策

**Inspector なし。** exits で20訪問し、退出約0.6秒後とさらに1秒後に
弱参照を確認した。直前の一覧は React 114003 で20 / 19回、候補114004と
修正後114016で各20 / 20回見えた。後者の時点で遡って見えた最大訪問差は
順に6 / 7 / 4。React は viewport 内の一覧から記事とボタンまでつながり、
候補は一覧と記事が分離した。調べた React Fiber の stateNode 等に直接の
保持辺は見つからなかった。いずれも75秒後には全対象が消えた。
弱参照の読み出し自体もそのジョブ中の生存に影響する。

**Inspector あり。** 同じ200行の編集20回を終えてから別区間でヒープを採取。
訪問0は200行、1・2は20行。外枠、記事、ボタン、React 側の所有者等に外向きの
識別用プロパティを付け、独立した未接続要素を window.timelinePositive から
保持した。114008 で開始9.4 / 19.4 / 29.5秒後に旧一覧が1 / 2 / 3個見えた。
49.5秒でも3個、50.8秒の最終標本で0個。記事とボタンは既に消えていた。

- 一覧への入力は各1本。root → Internal → Function → Internal →
  JSLexicalEnvironment.this → wz.b46 → HTMLDivElement。環境に bz も存在。
  同じ最適化済み JS で wz は marubinotto.vdom.Root、b46 はコンストラクタで
  受け取って reconcile に渡す host、bz は Root.Cleanup と確認した。
  Function が内部ルートに残る理由や個別の後処理関数までは特定していない。
  viewport には root からの Internal 辺があった。
- e94d63c5 で MotionList の componentWillUnmount に限って Root.close() を使い、
  後処理が失敗しても finally で host を切る。再帰的な close は拒否し、
  終了済みのルートは再描画できない。従来の unmount() は再利用可能。
- 修正後114009は同じく一覧外の見出しから接続。約0.6秒後の弱参照には
  各回の DOM があったが、9.4～46.6秒の全標本で旧一覧・viewport・記事・
  ボタン・所有者のマーカーは0件。対照は解放前の3標本で検出し解放後に消失。
- React 114007では最初の記事から Inspector を開いた。body に選択を移しても
  訪問0のDOMだけが最終標本まで root の Internal で残った。見出しから接続した
  React 114015では旧DOMは全て消失した。Inspector の選択履歴による保持と
  整合し、114007を通常のリークの根拠にはしない。

#### 割当と GC

保護された WebContent に対する xctrace Allocations の接続は再度拒否された。
SIP 設定は変更していない。代わりに別起動で1秒ごとに vmmap の WebKit Malloc
zone の割当中サイズを採取し、隣接残高の正の差だけを合計した。

|対象区間|React|修正後候補|標本数 React / 候補|
|---|---:|---:|---:|
|114010 / 114011 最初の14訪問|577.1 MiB|390.6 MiB|136 / 136|
|114019 / 114018 逆順・全20訪問|911.0 MiB|497.7 MiB|192 / 195|

初回170秒の採取では両版とも20訪問の終端を覆えず、共通する完全な7組を
集計した。再試験は230秒に延長。1標本最大685 ms、初回の20訪問は約182秒
（通常約127秒）で観測負荷が大きい。各区間内の生成と解放の相殺、
アロケータ内再利用、他領域を含まないため、累積割当 bytes や削減率には
換算できない。114018は75秒後も最終訪問の DOM と無関係な対照要素・
プレーンオブジェクトが一緒に見え、追加負荷後に全て消えた。全試行で
直ちに回収される保証はない。

**通常の編集操作。** ヒープ採取も強制負荷も行わない区間で JavaScript &
Events、Memory を記録。200行の20編集サイクルの開始～終了だけを抽出した。
Inspector と5 msタイマー自体の負荷は含む。各1起動。

|ID|一覧|秒|partial / full|GCイベント合計 ms|p95 / 最大 ms|
|---|---|---:|---:|---:|---:|
|114007|React・記事から接続|10.26|24 / 2|120.6|10.92 / 13.26|
|114008|候補・修正前|9.94|21 / 1|82.4|4.64 / 10.58|
|114009|候補・修正後|9.85|20 / 1|75.3|4.00 / 9.78|
|114015|React・見出しから接続|10.46|26 / 2|120.5|8.65 / 11.45|

各区間1,185～1,210件のタイマーマーカーのうち GC イベント内の発火は0件。
コールバックの不在から全区間で JS が停止したとは言えず、停止と並行処理の
内訳は未確定。今回の修正は退出時に働くため、編集区間の差を直接の効果としない。

#### 検証と判断

Scala 298、Node 22、Python 11件成功。WKWebView の interactions と widget-probe
は direct・bridge 両方、timeline-webkit と timeline-motion も成功。
114013の実画面は20/200行の計160操作で90%タイル一致まで最大78.25 ms、
遮蔽0。114014のP5は2,400件全て対応する revision が一致し最大15 ms。
通常・候補・候補と PATH=0 併用の配布用 Vite ビルド成功。計測マーカーなし。
posts motion-list は候補にだけ含まれた。全 React 強制は今回ビルドまで。

**Search の実装は引き続き保留。** 高使用量の再現だけを候補固有の問題とは
みなさず、確認した Root の保持辺は対策済み。修正後の高水準同士の比較、
通常の累積割当・GC停止の裏付けと、step10.md 10D(5) の保留中の P7 が残る。
PaneSearch は ScrollArea の FetchMore、結果の差し替え、親・詳細の
ModelessCoto への配送を持つため、移行時はこの境界で別に確認する。
COTOAMI_VDOM_TIMELINE=1 で候補、未設定で React 一覧、
COTOAMI_VDOM_PATH=0 で全 React。Search の見出しと検索入力は変更なし。

## DSL-1

基準は `69305f8f`、適用後は `56aba9d4`。Step 10 の既定設定と所有境界は維持。
対象は Desktop UI の main Scala 全体。React の
[html.scala](../../../cotoami_desktop/ui/src/main/scala/marubinotto/react/html.scala)
と VNode、Root、Controller を照合し、VDOM の公開名を保ったまま
[html.scala](../../../cotoami_desktop/ui/src/main/scala/marubinotto/vdom/html.scala)
に DSL を分離した。以下の出現数は静的な記述箇所で、実行回数とは異なる。

### 差分と採用範囲

| 項目 | 調査と判断 |
| --- | --- |
| HTML | React の名前付きタグ55種のうち、VDOM は既存9種と追加27種。input は引き続き子なし。cotoami 配下で ul と li は直接生成が各11か所。リスト、リンク、見出し、記事、details / summary、form、dialog、progress、画像、コードなどを共有。静的呼び出しの見当たらない abbr、aside、b、canvas、em、fieldset、figcaption、figure、h3–6、hr、table とその行・セル等は保留。Markdown の動的要素とは区別。 |
| 属性 | className は class、htmlFor は for。id、title、href、src、alt、name、type、role、placeholder、accept、リンク先、リスト開始値などを共有。tabIndex は整数、min / max は文字列または数値。disabled、readOnly、hidden、open、autoFocus は真なら存在、偽なら削除。draggable と spellCheck は false も文字列で残す。aria-busy、aria-label、data-tooltip、data-placement などは共有し、個別の aria-* / data-* は attr でも指定できる。 |
| ライブ値 | 既存の value と checked は Root が再描画時に DOM を照合。select は子の後。progress の valueAttr は文字列属性。React の defaultValue は AppHeader と SectionTimeline の検索入力で使用。初回だけの初期化・再マウント・編集保持をコントローラーまたはレンダラーで検証してから移行。autofocus 属性だけで React のマウント時 focus を保証しない。 |
| スタイル | CSS クラスは既存の文字列。React の JS オブジェクトは使わず、style("text-align") のように CSS 名と単位を明示し、Root が個別に更新・削除。textAlign、transform、zIndex、left、top を共有。 |
| イベント | React の SyntheticEvent とタグ別 currentTarget、引数なし形式に対し、VDOM はネイティブイベントを1引数で受ける。MouseEvent、PointerEvent、WheelEvent、KeyboardEvent、FocusEvent、CompositionEvent、DragEvent と汎用 Event を名前に対応付け、既存のイベント表へ同じ関数を格納。InputFile 固有だった drag/drop も利用可能。dblclick、input と change の区別、focus / blur の非バブリングを維持。未使用の pointer 境界イベント等は追加せず。IME、ポインター捕捉、フォーカス復元は 10E 等で実機検証。 |
| 修飾子 | React の Option 変換、属性と子の混在、withKey に対し、VDOM は別々の引数列。既存どおり左から順に適用し key は照合専用。field.optional(None) と when(false)(mod) は何もせず、以前の修飾子を消さない。新しい描画で省略した属性は差分で削除。 |
| 子とグループ | 既存の VNode、String、Int、Double、Option[VNode]、Seq[VNode]（Vector を含む）で対応。None は位置を保つ Empty、空の列は0個。Option.when、map と group(Some(key)) で条件分岐・複数ノードの移動を表現。文字は Text ノードで扱い、React の未使用の dangerouslySetInnerHTML や汎用暗黙変換は導入しない。 |
| 所有と名前空間 | ref / cleanup は Controller の bind、Part、dispose、React 境界は VDomHost。SVG 画像の URL 表示とインライン SVG は別。Root は createElement のみであり、createElementNS、名前空間を含む照合、foreignObject の HTML 復帰と属性のテストが必要。共通 SVG タグは公開しない。 |

### 適用箇所

最初に NavNodes の `v.Tag("ul")(v.className := "nodes")` を
`v.ul(v.className := "nodes")` に変更し、行の key とイベントを保持。
NAVIGATION 有効で PaneHeaderSpec、RootSpec、HtmlSpec の14件成功。
初回コンパイルで header と衝突した TimelineMotionProbe の引数を
headerHeight に改名した。計測用ソース生成も html.scala に追従させた。

- ナビゲーションとパネルは NavNodes、NavCotonomas、PaneFlow、PanelNodes、
  PartsNode、SectionNodeTools、SectionPins、SectionTraversals。
- ダイアログは ModalClients、ModalConfirm、ModalEditIto、ModalIncorporate、
  ModalNewPassword、ModalParentSync、ModalRepost、ModalSelection、
  ModalSwitchNode、ModalWelcome、ModelessNodeProfile、SectionAsClient、SectionAsServer。
- 記事とメディアは TimelineView、VMarkdown、VImageViewer。
- ViewMessages、PaneSearch と AppFooter の既存 DSL は維持。単一のパスには
  VNode.Text が必要で、要素や group のアンカーを追加しない。PaneStock と
  ViewConnectionStatus に直接変換する VDOM 記述はなく、子のビューで適用。

静的な Tag("…") はビューから解消。VMarkdown は解析したタグ名と可変の
修飾子列を使うため Tag(tag) を維持。data-footnotes、data-tauri-drag-region、
data-flip-id は用途固有で、毎行使う flipId はビューで1回だけ作る。
TimelineView.Tool の Fields と Element は共有アイコンの Vector、通常・無効時の
フィールドを直接再利用するために残す。翻訳ラベルとクリック処理は毎回更新。
記事本体と外枠の Memo、入力解決、Root.close、モデル、配送、購読に変更なし。

### WKWebView 比較

macOS 26.7.1 arm64、WebKit 21624.5.1.11.3。各版で
`sh src/test/js/timeline-webkit.sh` を実行。8訪問後のリスナー、監視対象、
URL、弱参照の残存は両版とも0。
[変更前](step10-results/56aba9d4/DSL-1/webkit/before.json) と
[変更後](step10-results/56aba9d4/DSL-1/webkit/after.json) の runs は別の短時間測定。

fullLinkJS 結果のコピーで html$Tag、html$Field、VNode$Fields、VNode$Element
の各コンストラクター入口だけにカウンターを入れ、同じ esbuild と BrowserProbe
で前・後・後・前の順に実行。各回200行×8訪問。各訪問20回の changeRows 直前から
既存の until が対応する revision を DOM で確認するまでを performance.now で測定。
8訪問後に集計し、短時間測定から GC 用負荷は除外。生成数は初期化を含む1実行分、
両反復で一致。時刻は各版320件、ウォームアップ除外なし。別ビルドの実行と
一部重なったため最大値の差は参考値。

|版|Tag|Field|Fields|Element|中央値 / p95 / 最大 ms|
|---|---:|---:|---:|---:|---:|
|前|12,117|42,573|277,456|74,488|17 / 18 / 31|
|後|4,969|92|277,456|74,488|17 / 18 / 38|

共有により記述子の生成が減り、DOM 観測までの中央値と p95 に悪化なし。
総割当バイト、インライン化された割当、GC 停止時間、実画面への反映は
この比較から判断できない。10D の既存の未測定項目を引き継ぐ。

### 回帰検証

Desktop UI から各設定で新しい sbt プロセスを起動。候補は
COTOAMI_VDOM_ に続く NAVIGATION、DIALOGS、FOOTER、MESSAGES、FLOW_HEADER、
SEARCH_HEADER、SELECTION、NEW_PASSWORD、STATUS、TIMELINE の10個をすべて1にした。
強制 React はそのまま COTOAMI_VDOM_PATH=0 を追加。

|検証|結果|
|---|---|
|sbt test|通常、全候補、強制 React で各301件・50スイート成功。新規 HtmlSpec は低レベル記述との等価性、修飾子順、遅延評価、キー付きリスト、エスケープ、属性・入力値、KeyboardEvent の更新と解除、再マウントを検証。スタイルの差分、checked、グループ、最終破棄は既存テストも使用。|
|node --test src/test/js/*.test.js、python3 -B -m unittest discover -s src/test/js|22件、11件成功。|
|node_modules/.bin/vite build|通常、全候補、強制 React 成功。Sass の非推奨とチャンクサイズの警告あり。3構成の配布 JS に fixtureRun、render-metrics、timelineTrace、timelineOwnership、今回の生成カウンターなし。posts motion-list は全候補のみ。|
|sh src/test/js/footer-probe.sh|全候補と強制 React で引数なしと panes が成功。全候補で dialog、selection 成功。選択、フォーカス、画面サイズ変更、操作配送、破棄を確認。|
|その他の WKWebView|interactions.sh、widget-probe.sh の direct と bridge、timeline-motion.sh 成功。共有アダプター、レンダラーは変更なし。|

### Desktop リリース

各設定で新しい ID を用いて `sh src/test/js/readiness-release.sh "$id" prepare`
でオフラインの合成 DB を複製し、`COTOAMI_CHECK_TIMELINE=1 COTOAMI_CHECK_NO_OPEN=1 sh src/test/js/readiness-release.sh "$id" check`
で専用識別子の署名済み Tauri リリースを作成。各アプリを順番に前面で実行し、
エクスポート後に終了。通常 DB と配布用アプリは使用していない。公証は未実施。

[候補 115001](step10-results/56aba9d4/DSL-1/desktop/check-115001.json)、
[強制 React 115002](step10-results/56aba9d4/DSL-1/desktop/check-115002.json)
とも11項目成功。別の部屋で0、復帰時350 px、アンカー位置保持、トラック比0.5、
選択の割り込み、メニュー、再投稿、Markdown、通常250 ms・動きの軽減時0本を確認。

選択・解除から DOM 状態を確認した次のフレームまでの中央値 / p95 / 最大値（ms）。
列ごとに最初の10往復を除外した200操作。各条件1回の回帰確認であり、
publication から一致する commit までの P5 やディスプレイ計測とは分ける。

|設定|20行の先頭|20行の2行目|200行の先頭|200行の2行目|
|---|---:|---:|---:|---:|
|候補|34 / 34 / 35|33 / 34 / 39|33 / 34 / 48|33 / 34 / 35|
|強制 React|33 / 34 / 35|33 / 34 / 39|33 / 34 / 35|33.5 / 34 / 44|

### 判定と次の作業

計測用コピーでも `sh src/test/js/renderer-count.sh stable target/dsl-renderer-count`
が成功。stable-fields 生成版で HtmlSpec と RootSpec の10件も成功した。
配布用の Root は変更していない。

**DSL-1 完了。** 10A のみ既定。10B の下書き同期、10C・10D の既定化、
Search への展開は引き続き保留。全 React に戻す場合は
COTOAMI_VDOM_PATH=0 で再ビルド。ソース単位の切り戻しは 56aba9d4、
5fd799a6、648ddaa5、d91108e2 の対象面を個別に戻せる。共通定義を戻す場合は
全利用箇所と計測スクリプト e882788c を戻してから 5379fc89 を戻す。

次は独立して進められる 10E の BrowserShell の既存動作を記録する。
ネイティブ子ウィンドウの境界、フォーカス、再表示、破棄後のコールバックを
比較できるようにする。エディタの実機 IME と P6・P7、一覧展開前の
10D(5) の P7 は個別に扱う。10G 後の DSL-2 で import と接頭辞を整理し、
実際の名前衝突と低レベル構築の再監査、両エントリの依存確認、10G との比較を行う。

## 10E BrowserShell

### React 基準 8215f91a

- browser/App はクエリ不成立なら空 div。成立時は独立ウィンドウのタイトルを更新。
  PaneStock は固定ラベルの埋め込みで、モーダルによる抑止と明示的な detach/attach、
  別窓化と閉じる操作を持つ。両方とも履歴、ダウンロードとタイムラインは親の React 要素。
- browser-state の購読後、scaleFactor と innerSize から上端の差を加えた slot の
  論理座標で attach。Rust はラベルを再利用し、位置を0以上、サイズを1以上に制限。
  toolbar と slot の ResizeObserver、2フレーム後の再測定、window resize と
  50 ms 後の補正。履歴とダウンロードは排他。タイムライン幅と開閉で SplitPane を再作成。
- 空ページは空文字、テーマ同期。入力中は実 URL が変わっても下書きを保持、blur で戻す。
  Go の mousedown はフォーカスを奪わない。URL 正規化、検索、無効入力のエラー、
  戻る・進む・再読込、親の要求と履歴からの移動。読込完了時に URL が一致すれば
  2フレーム後にスクロール復元。state、scroll、selection-state、selection-capture の
  4購読。選択範囲の表示と clip/post は権限と URL に依存。タイトルと選択の
  React state は読み手なし。capture 要求 ID の ref は常に None。
- pagehide、beforeunload、閉じる、unmount は attached の場合だけ close。
  WKWebView の遅延試験では登録完了後の解約は成功。attach 完了前の unmount は
  close 0回、破棄後の state 通知3回。resize 完了待ちでは close 1回、破棄後の通知1回。
  候補ではこの2件を修正対象にする。

### 実装と境界

5d1d3d8c で基準を採取し、520dad12 で候補を追加、a3f6f086 で検証を拡張。
`COTOAMI_VDOM_BROWSER=1` で有効。指定なしと `COTOAMI_VDOM_PATH=0` は React。
10A の既定、他の各スイッチ、両エントリ、Rust の API と配布用権限は変更なし。
候補を取り除く場合は a3f6f086、520dad12 の順に戻せる。

- BrowserShell.surface は両版共通の React SplitPane と子画面の受け渡しを担当。
  VBrowserShell は toolbar の中身と slot の placeholder を共通 DSL で構築し、
  VDomHost でマウント。toolbar は保持し、ペイン構成に依存する slot だけ再マウント。
  shell、header、main、slot の外枠は React。親の Cmd、Sub とモデルへの接続は変更なし。
- 状態は State と update に集約。フォーカス中の下書き、実 URL、履歴ボタン、
  読込、エラーと各ペインを管理。タイトルはウィンドウ更新の重複防止に保持し、
  選択範囲はオーバーレイへ直接送る。未使用の React state と capture ID は持たない。
- BrowserSession が各マウントの Tauri 呼び出し、4購読、ウィンドウイベント、
  ResizeObserver とフレームの所有者。最新の props と URL でイベントを絞り込む。
  slot の実測値とウィンドウの上端差を使い、初回も slot がある状態でのみ attach。
  resize は同時に1件と保留1件。抑止・破棄で世代を進め、古い完了を無視。
  旧 attach が遅れて成功したら close し、その完了まで同一ラベルの次の attach を待たせる。
  登録が遅れた listener は登録完了時に解除する。
- 設計初期案の全操作を FUI Cmd/Sub と VDOM Controller へ移す段階は未到達。
  現在の親が ReactNode を渡す境界に合わせ、React の layout effect が所有者を起動・終了する。
  SplitPane、履歴・ダウンロード一覧、タイムライン、エディタ、アプリルートは対象外。

### 再現方法

macOS 26.7.1 arm64、WebKit 21624.5.1.11.3。Desktop UI ディレクトリで
次の手順を各設定で実行。別のテスト窓がフォーカスを奪わないように順番に起動する。

```sh
set -e
export COTOAMI_VDOM_BROWSER=1
for mode in 1 0; do
  export COTOAMI_VDOM_PATH=$mode
  sbt test fullLinkJS
  sh src/test/js/browser-shell.sh
  sh src/test/js/browser-pack.sh
  sh src/test/js/browser-desktop.sh
  python3 src/test/js/browser-run.py
  python3 src/test/js/browser-run.py
done
unset COTOAMI_VDOM_BROWSER COTOAMI_VDOM_PATH
sbt test fullLinkJS
```

ShellProbe はメモリ上のモデルと仮のペインを用意。通常の Main、DB の復元、
下書き保存と投稿を通さず BrowserShell.component を直接マウント。
WKWebView は製品 CSS と Tauri のテストダブルを使用。Desktop は render-metrics
付きの専用リリース Shell Checks（app.cotoami.webviewchecks、アドホック署名、公証なし）。
実際の Rust コマンドと子 WebView を使用。Python がループバック上で合成ページ2枚を配信し、
新規の検証ログだけを読み、起動したプロセスを終了する。検証対象はシェルの終了処理。
通常のアプリ全体の終了シーケンスは通らない。

配布設定のままでは 38176 番ポートの子ページからの browser_scroll_state が
ACL で拒否された。検証ビルドのみ、既存の browser-content 権限の対象を
`http://127.0.0.1:38176` と `browser-content-main-embedded` に限定。
配布時の外部サイトでの権限確認とは区別する。

### 比較結果

[WKWebView 候補](step10-results/520dad12/10E/candidate-wk.json) と
[強制 React](step10-results/520dad12/10E/react-wk.json) の遅延試験。
各セルは close 呼出数 / 破棄後の状態通知数 / 残った購読数。
React の ok は基準の操作が最後まで走ったことを表し、既知の不具合を許容する。
候補は遅延時の数もアサートする。

|破棄時点|React|候補|
|---|---|---|
|4購読の登録待ち|0 / 0 / 0|0 / 0 / 0|
|attach 待ち|0 / 3 / 0|1 / 0 / 0|
|resize 待ち|1 / 1 / 0|1 / 0 / 0|

候補では attach と close を別々に保留し、抑止、破棄、同ラベル再マウント後に
保留を解除。先行 child の close 前に次の attach が走らず、2回の作成と2回の解放、
購読残り0を確認。明示 detach/attach、ダウンロード表示要求、URL 入力中の通知、
blur、検索文字列の変換、非対応 scheme の拒否、履歴のスクロール復元コマンドも検査。
検索はテストダブル内だけで外部アクセスなし。WK の上端補正は合成値7 px。

Desktop の記録は [候補1](step10-results/520dad12/10E/candidate-desktop-1.json)、
[候補2](step10-results/520dad12/10E/candidate-desktop-2.json)、
[強制 React 1](step10-results/520dad12/10E/react-desktop-1.json)、
[強制 React 2](step10-results/520dad12/10E/react-desktop-2.json)。
expected は slot の DOMRect と上端補正、actual は子 WebView の position と size
を scaleFactor で割った論理 px。比較の許容差は各成分2 px 未満。各操作の450 ms 後を採取。
初期、ウィンドウ変更、履歴ペイン、タイムライン折畳み、展開、幅変更、
ダウンロード切替、サイドバーを閉じる、抑止解除、閉じて再オープンの順。

|主な操作|x|y|幅|高さ|
|---|---:|---:|---:|---:|
|ウィンドウ変更後|0|54|1050|646|
|履歴ペイン|343|54|707|646|
|タイムライン展開|343|54|464|646|
|タイムライン幅300|343|54|404|646|
|抑止解除|0|54|747|646|
|再オープン|0|54|1050|646|

ページ one → two、戻る、進む、再読込、履歴から one へ移動。
アドレス欄の DOM 同一性と focus、Go の mousedown 抑止、子ページの input の
focus イベント、実ページのスクロールと選択に対するオーバーレイの clip/post を検査。
投稿先は probe のコールバック。抑止、閉じる、pagehide と beforeunload の連続送出後は
getAllWebviews から対象ラベルが消えることを確認。正確な呼出数は WK のテストダブルで測定。

予備試験では候補で戻った後の URL が空の回と、別の回で2ページ目の post が
時間内に届かなかった例が各1回。どちらも同じバイナリの再試行で成功。
単一接続の HTTP サーバーで GET が数秒遅れる例もあり、最終比較では
ThreadingHTTPServer に変更し、前面の試験を直列化した。原因は確定していない。

### 判定と未検証範囲

最終 Desktop 比較は両版各2回成功。計40組の実測と期待値の差は全成分0。
candidate フラグを除く結果 JSON は4回とも一致。WK の両版も完走し、
候補の遅延解放条件が成立。**BrowserShell はこの境界での選択制を維持**。
既定の React 版には上記の遅延時の問題が残る。

- 実機でも操作は自動化。物理マウスでのペイン連続ドラッグ中の全フレーム、
  実キーボードでのフォーカス移動、複数ディスプレイ間の倍率変更は未検証。
- モードとペインの props は合成。通常の親から別ウィンドウを起動する経路、
  実 DB への保存、外部サイト、実ファイルのダウンロード、OS による強制終了、
  Rust の close 失敗と再試行は未検証。遅延は WK で注入しており、Rust 側から
  同ラベルの新規作成後に届く旧イベントには世代 ID がないため区別できない。
- 10B の下書き、10C・10D の既定化、他の一覧、エディタの IME と P6・P7、
  10F 以降の判断は変更なし。

候補、強制 React、既定の各設定で sbt test（51 suites、304件）と fullLinkJS 成功。
最後の生成設定は FooterBuild.useVDom のみ true、PanelBuild.browser は false。
通常のリンク先に ShellProbe モジュールなし。検証バンドルは各 target 配下に分離。

### 10E — EditorCoto and SectionFlowInput

**選択制を維持。** 開始時は f46728cb。32e1519e は検証用、
e1882b3d は製品候補と単体試験、bc467627 は WK 比較用。既定は 10A のみ。
`COTOAMI_VDOM_EDITOR=1` で入力候補を選び、未指定または
`COTOAMI_VDOM_PATH=0` で React に戻す。ビルドごとに固定し、変換中に
切り替えない。訪問 ID と遅い応答の照合は両経路共通。そこまで戻す場合は
e1882b3d より前の版を使用する。

#### 入力の所有と差分

- React では要約と本文が一組、名前が別のフックで、直前の props と最新の
  モデル値、編集中の文字列を保持する。300 ms の待機は変換中に止まり、
  確定、blur、送信で同期。Markdown の通常の Enter はリストを継続し、
  確定直後の同一ターンでは継続を抑える。Tab / Shift+Tab は字下げを変更。
  Cmd/Ctrl+Enter は repeat、変換中、229 を除外する。
- 候補は React が空のホストを持ち、DraftEditor の訪問ごとに一つの Root
  が要約と本文、または名前を描画する。ブラウザの input で現値を読み、
  編集中または通知済みの新しい値を遅れたモデル反映で上書きしない。
  変換終了時も DOM を読み、送信前に要約、本文の順で変更分だけを通知。
  送信可否は Flow の update でも再確認する。通常の文字挿入と undo は
  WebKit に任せ、リスト操作だけ選択範囲を明示的に戻す。
- 共通 DSL で Markdown の強調、計測、行番号、入力欄、Flow の投稿先、
  種別選択、クリア、プレビュー切替、投稿を描画。字句解析とリスト処理は
  共有。ResizeObserver、確定直後と 300 ms のタイマー、入れ子の Root は
  訪問終了時に破棄。React の外側の section、SplitPane、ファイル入力、
  メディア、属性、検証表示、プレビュー本体、別枠を開くボタンは残る。
  下書きと待機は現状このホストが所有し、fui への全面移管は未完。
- 同じ Coto や同名でも再度フォームを作ると新しい ID。復元、遅延 blur、
  画像の EXIF とエンコード、名前検証、編集保存、新規投稿、昇格を照合。
  画像と名前には世代も付ける。旧投稿の完了は自身の待機行を処理し、
  新しい投稿の busy を解かない。EditorVisitSpec は遅延反映、同名の再検証、
  画像差し替え、クリア後の復元と blur、再オープン後の応答を確認した。

#### ネイティブ比較

macOS 26.7.1 arm64、WebKit 21624.5.1.11.3。通常データは使用せず、
Desktop fixture v1 の基準 DB（SHA-256
`37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`）
から個別コピー。検証用識別子、render-metrics feature、cargo tauri build
の app バンドル。検証用フロントエンドは UI の target 配下。

- `COTOAMI_CHECK_TIMELINE=editor` と `readiness-release.sh` の check。
  JS 記録なし。強制 React f46728cb の [110701](step10-results/e1882b3d/10E-editor/checks/110701.txt)
  と候補の [110703](step10-results/e1882b3d/10E-editor/checks/110703.txt)
  とも、変換のキャンセルと caret、合成 J7 が成功。Ctrl と Cmd 各々で
  変換中 0 件、確定直後と 500 ms 後に指定の日本語本文を各 1 件。
  `readiness-persistence.py` で integrity_check、既存本文、追加行合計 4 件を確認。
- `sh src/test/js/editor-probe.sh` は別リンクで Swift の WKWebView に装着。
  親再描画中の焦点・選択、選択範囲の置換、execCommand undo、合成
  insertFromPaste、blur、リスト継続と字下げ、変換中の待機、確定直後の
  送信、名前と要約の再編集と破棄を確認。親の値を更新しない試験では
  [React](step10-results/e1882b3d/10E-editor/checks/react.txt) は本文を 3 回、
  [候補](step10-results/e1882b3d/10E-editor/checks/candidate.txt) は 1 回通知。
  送信は両方 1 回。[初期失敗と修正](step10-results/e1882b3d/10E-editor/checks/attempts.txt)も保存。
- 43b9f5da で編集 67 を通知し、68 を入力して 40 ms 後に 67 を親から
  反映する試験を追加。両版で同じ textarea と focus を維持したが、
  React は 67 に巻き戻り 68 の通知なし。候補は 68 を保持し、67、68 の
  順に各 1 回通知した。候補で 68 の反映後に空文字へリセットし、次の
  未通知編集を残して訪問を切り替えても旧タイマーは発火しなかった。
  この試験では親の反映を故意に遅らせており、実際の 10B の失敗順序の
  証明ではない。

#### P6 と P7

固定 React は `COTOAMI_VDOM_PATH=0`、候補は 10A と editor のみ。
`readiness-release.sh` の replay と同じ 1 セットを順番に実行。
最初の 110701 は検証用 WebView に既存の下書きを検出し、
[計測前に停止](step10-results/e1882b3d/10E-editor/checks/react-preflight.json)。
削除せず、以後は識別子に ID を付加。生成後の JS とビルド時の Rust
許可リストとアプリ識別子を揃えた。React は同じフロントエンドの
フォルダ参照も新 ID に更新した。計測中は caffeinate -di を使用。
React の 20 件の途中に候補の Scala コンパイルが重なったため、
数 ms の差の原因は断定しない。

- [固定 React の記録](step10-results/e1882b3d/10E-editor/react/report.csv)
  110702、`2027-01-01T15:12:09.591Z`。
- [候補の記録](step10-results/e1882b3d/10E-editor/candidate/report.csv)
  110703、`2027-01-01T15:23:11.218Z`。
- `replay-report.py LOG_DIRECTORY RUN --sets 1`、
  `python3 src/test/js/editor-timing.py ID OUT` と
  `python3 src/test/js/readiness-bursts.py OUT` を使用。
  各サイズで連続入力 20 文字 × 5 回と全文置換 95 回を分離。
  P6 は先頭 100 入力の第 2 フレーム代理値。P7 は debounce 後の通知から
  同じ revision の commit まで。連続入力後の P7 は 5 標本のみ。
  以下は p95 ms、固定 React → 候補。1,000 件は参考値。

| 指標 | 20 | 200 | 1,000 |
| --- | --- | --- | --- |
| P6 連続入力 | 34 → 34 | 33 → 33 | 33 → 33 |
| P7 連続入力後 | 9 → 9 | 9 → 10 | 14 → 11 |
| P7 全文置換 | 5 → 5 | 4 → 6 | 11 → 10 |

両版とも全サイズで 195 入力と 100 同期、除外 0。P7 は全件で revision
が一致し、20・200 件は 50 ms 以内。候補の待機 p95 は連続入力後 305 / 304 ms、
全文置換 303 / 302 ms。[React](step10-results/e1882b3d/10E-editor/react/bursts.csv)
と[候補](step10-results/e1882b3d/10E-editor/candidate/bursts.csv)
とも各 15 組で 50 ms 超の区間は各 0 件、0%。P6 代理値は 20 件で
33 ms を超えた。初回描画、割当、GC は未測定。過去の c0a4f673 と
dfd872dd は上記 10A の履歴値（ともに P6 は 33 / 33 ms）を参照。
通常の投稿以外の組合せや別機種への一般化はできない。

#### 判定と引継ぎ

- 候補、editor 指定かつ PATH=0、既定で sbt test は各 52 suites / 309 件。
  fullLinkJS 成功。検証リンクは別出力、最後の通常リンクは 10A のみ、
  editor と計測は false。通常 JS に EditorProbe と draft-host なし。
- 物理日本語 IME の J1–J7 は両版とも未実施。日本語入力ソースで実際の
  候補窓を操作する必要がある。webview-checks.md の手順でライブ変換の
  入切、検索欄を含む各欄、確定時の caret、保存と再オープンを確認する。
  実クリップボードからの貼付、長文折返しの位置精度、実際の画像選択、
  プレビューやメディアによるツリー変更をまたぐ未通知下書きと focus、
  メモリ解放のヒープ確認も残る。合成試験を代用しない。
- 次は 10B。統合フッターは今回無効。以前の 68 回目の停止の原因は未確定。
  既定 React エディタで 10B の有無を比較し、遅延したモデルの反映と
  input 未受信の区別を優先する。10C、10D と BrowserShell の判定は変えない。

## 10B draft follow-up

### 下書きの同期

React 版の本文・要約・名前で、親から届いた値を未通知の編集に
上書きしていた。a2029e24 で 10E の Field を共有し、入力時に同期的に
下書きを更新する。反映済みの値と送信済みの値を区別し、確定・ショートカット・
タイマーが続いても同じ変更を再送しない。visit が変わると欄を再利用したまま
下書きを作り直す。d97abcbf では、最初の編集中に保存値が復元され、その後
空に戻した場合も空文字を通知するよう、両版の比較元を更新した。

### Desktop release

a2029e24、既定の React editor、macOS、独立した検証識別子と
desktop-webview-v1 の baseline コピー。readiness-release.sh prepare 後、
VITE_RENDER_METRICS=1 と専用 VITE_REPLAY_FIXTURE で Vite をビルド。
識別子の末尾に番号を付け、検証バンドルと Rust の許可対象を一致させ、
cargo tauri build --features render-metrics --bundles app 後に Rust を復元。
各 1 セット、選択・ダイアログ・ウォームアップ込み。数値は順に
20 / 200 / 1,000 件の p95（ms）。d97abcbf と d926ef9a はこの計測後。

| 版 | P6 連続入力代理値 | P6 全文置換代理値 | P7 連続入力後 | P7 全文置換 |
| --- | --- | --- | --- | --- |
| [統合 110711](step10-results/a2029e24/10B/footer/report.csv) | 32 / 33 / 33 | 35 / 36 / 35 | 8 / 7 / 13 | 5 / 6 / 11 |
| [10A 110712](step10-results/a2029e24/10B/path/report.csv) | 33 / 33 / 33 | 35 / 35 / 35 | 7 / 11 / 13 | 5 / 6 / 10 |

editor-timing.py と replay-report.py --sets 1 で各サイズ 195 入力・100 同期、
全 revision 一致、除外 0。50 ms 超の区間は[統合](step10-results/a2029e24/10B/footer/bursts.csv)・
[10A](step10-results/a2029e24/10B/path/bursts.csv)とも各 15 組すべて 0 件（0%）。
P7 は予算内。全文置換の代理値は 33 ms を超過。初回描画、割当、GC は未測定。

### 回帰試験と判断

- d926ef9a、WKWebView 21624.5.1.11.3。既定、FOOTER=1、EDITOR=1、
  FOOTER=1 と EDITOR=1 に PATH=0 を併用した切戻し（各 COTOAMI_VDOM_ 接頭辞）
  で sh src/test/js/editor-probe.sh と sbt test fullLinkJS が成功。
  各 52 suites、310 件。入力 68 の 40 ms 後に 67 を反映しても 68 を保持し、
  67 と 68 を順に各 1 回通知。名前と要約も保持。合成 IME 確定は本文通知と
  post が各 1 回。物理 IME は未確認。統合設定の footer-probe.sh は 12 組、
  Tab、Enter、Space、ポインター、パネル、破棄を通過。Node は 23 件通過。
- 以前の停止時は 67 の commit が 68 より先だった。今回の遅延反映と同じ
  原因かは不明。再発時は d926ef9a のリプレイで setter 直後、dispatch 直後、
  同期待ちのどこで値が変わったかを切り分け、後者なら change 受信と
  モデル反映の順序を確認する。診断に本文を出さない。
- 10B は COTOAMI_VDOM_FOOTER=1 に限定。既定リンクは 10A のみで計測無効、
  EditorProbe と draft-host なし。COTOAMI_VDOM_PATH=0 の切戻しを維持。
  次の 10C では統合フッターを無効にし、今回の修正を含む既定版と比較する。

## 10C fresh profiles and stacked dialogs

10B 修正後の既定 10A と、上記の 10C 全8設定を比較。両方とも統合
footer、Timeline、editor、BrowserShell は無効。Desktop fixture v1 の
baseline を毎回別の check フォルダに複製し、readiness-release.sh の
prepare と COTOAMI_CHECK_PANELS=1 の check を使用。検証専用の識別子
app.cotoami.webviewchecks に番号を付け、JS の検査、Tauri 設定と
Rust の計測許可対象を一致させた。ビルド後は毎回 Rust を復元。
110721 は sbt.boot.lock の権限で起動前に停止し、番号は再利用しなかった。

- [初回の既定 110723 と候補 110722](step10-results/eb7e90fc/10C/fresh/)
  は両方とも pinLayouts の columns だけがタイムアウト。初期状態で
  Stock は折りたたまれている。非表示のボタンに直接 click すると
  親の展開でも SplitPane のキーが変わり、検査が古いボタンを待ち続ける。
- 9790a46a から、折りたたまれたペインを先にクリックし、旧ペインが外れ、
  新しいペインの操作部分が現れてから参照を保持する。レイアウト変更中に
  同じ操作部分を保ち、無効なボタンが選択中の1個だけである検査は維持。
- [修正後の既定 110724 と候補 110725](step10-results/9790a46a/10C/fresh/)
  は各7項目成功。両方 openedStock=true、列 → Masonry → 文書。
  メッセージ2往復、選択・履歴・重ね表示、スクロール 350 → 350
  （アンカー −247 px、別室 0）、中断後 idle 2回、メニュー11件も一致。

Post 0997 の再投稿を各行数で 110 往復 × 3 セット。先頭10往復ずつを
除外し、各セットの中央値 / nearest-rank p95 / 最大（ms）を記す。
開く側は投稿先の DOM 出現、閉じる側は dialog 消失。入力欄のフォーカスを
毎回確認してから閉じ、取り外した閉じるボタンを再クリックした。

| 件数 | 動作 | 既定 110724 | 候補 110725 |
| --- | --- | --- | --- |
| 20 | 開 | 17/18/18, 17/18/18, 17/18/19 | 17/18/19, 17/19/21, 17/19/20 |
| 20 | 閉 | 17/18/19, 17/18/19, 17/18/18 | 17/19/33, 17/19/19, 17/18/19 |
| 200 | 開 | 17/18/19, 17/18/19, 17/19/19 | 16.5/18/29, 17/19/19, 17/19/19 |
| 200 | 閉 | 17/18/19, 17/18/19, 17/18/19 | 16/19/19, 17/18/19, 17/19/19 |

ade35a1d の ReadOnlyDialogProbe は Modal.Stack と Modal.update を通し、
パスワード表示 → 確認 → 取消 → 元の表示 → OK を3周。確認時に旧入力は
外れ、取消で値を復元した別の入力に置換。フォーカスはどちらの遷移でも
body。取り外し後の OK と取消の再クリックで追加通知なし。Escape は
AppKit 合成、外側は DOM click、リサイズは 640 × 480。既定、8設定、
8設定＋COTOAMI_VDOM_PATH=0 の順に sbt test 各52 suites 310件、
sh src/test/js/footer-probe.sh dialog 各成功（WebKit 21624.5.1.11.3）。
Node 23件成功。既定 fullLinkJS を復元し、プローブの識別文字列なし。

**判断**　10C は既定化保留。DOM 観測では P8 初回描画を判定できない。
旧版との描画比較、フレーム欠落、割当・GC、実接続の変化、物理キーと
VoiceOver の確認が残る。body への復帰は既定と一致するが、呼び出し元へ
自動で戻らない。フォーカス方針は外枠移行時にも確認する。各設定を外して
再ビルド、全 React は COTOAMI_VDOM_PATH=0。次の 10D は 10B・10C を
無効にして現行 10A と比較。P7 は修正後の下書き同期で再確認する。

## 10D — Desktop P7 bursts

**P7 は予算内。Timeline は既定化しない。** macOS Desktop release、10A のみと
10A + COTOAMI_VDOM_TIMELINE=1 を比較。10B・10C・10E はオフ。
各起動で desktop-webview-v1 の baseline を別コピーし、新しい
app.cotoami.webviewreplay 番号を JS・Tauri 設定・一時的な Rust 許可対象で
一致させた。各ビルド後に Rust を復元。posts motion-list は候補にだけ存在した。

### 通常リプレイ

9a3dbef0 候補 [110731](step10-results/9a3dbef0/10D/mixed/report.csv)、
1セット。20 / 200 / 1,000 件の順。選択・解除の2フレーム代理値 p95 は
35 / 35 / 39 と 35 / 35 / 36 ms、再投稿の開閉は全て35 ms。
[下書き](step10-results/9a3dbef0/10D/mixed/details.csv)は全300同期で
revision 一致。連続入力後5回と全文置換95回の P7 p95 は 9 / 10 / 24 と
5 / 11 / 26 ms。P6 の代理値は 33 / 33 / 33 と 35 / 35 / 33 ms。
初回描画は未測定。1,000件の全文置換後の中央値は前回10A 110712 の
8 ms から21 ms、view は4から6 ms。異なる版で各1回の診断値。

### 連続入力専用

c5c9ea94。readiness-release.sh prepare 後、VITE_RENDER_METRICS=1、
VITE_REPLAY_FIXTURE に専用コピーの絶対パス、VITE_P7_BURSTS=1 で
yarn run build --outDir に専用出力先を渡し、cargo tauri build
--features render-metrics --bundles app で同出力先を指定。
[手順](performance-checks.md)の通り20文字を100 ms間隔で合成入力、
サイズごとに10回ウォームアップ後100回。表は各セルが中央値 / p95 / 最大 ms。
各リンクの隣に圧縮した全ブロックを保存した。

|起動順|一覧|20件|200件|
|---|---|---|---|
|[110732](step10-results/c5c9ea94/10D/110732/report.csv)|10A|4 / 6 / 14|4 / 6 / 13|
|[110733](step10-results/c5c9ea94/10D/110733/report.csv)|候補|5 / 9 / 18|8 / 12 / 18|
|[110734](step10-results/c5c9ea94/10D/110734/report.csv)|候補|5 / 10 / 14|8 / 12 / 18|
|[110735](step10-results/c5c9ea94/10D/110735/report.csv)|10A|4 / 5 / 12|4 / 7 / 15|
|[110736](step10-results/c5c9ea94/10D/110736/report.csv)|10A|4 / 7 / 12|5 / 8 / 14|
|[110737](step10-results/c5c9ea94/10D/110737/report.csv)|候補|4 / 8 / 18|8 / 12 / 17|

p7-bursts.py で測定1,200回と準備120回の各20入力・最終同期1回、
対応する revision の一致を確認。初回集計で時刻の差分に約1.46e-11 ms の
丸め差があり、b42a203a で debounce 比較だけ絶対許容差1e-8 ms とした。
除外0。最終入力から通知までは各組 p95 約305～306 ms、通知後の50 ms予算とは別。
測定中の記事・Markdown 構築は全て0、P7 内の missed frames は10A計3、候補計5。

200件で候補の中央値は3～4 ms増えた。view 中央値は全て2 ms。
MotionHost.componentDidUpdate は順序不変でも root.render を呼び、
TimelineView.posts は rows 再利用時も group を作る。次の切り分けは
同一入力時の reconcile、React 側の処理、弱参照のヒット率を個別に測ること。
差の原因は未確定。ローカル更新や待機投稿、読み込み変化を落とす一括省略は避ける。
修正後の高使用量同士の比較、累積割当と GC 停止の区別も未解決。
10D(5) の一覧展開は保留し、独立した10E BrowserShell を次に進める。
既定は10A、全 React への切戻しは COTOAMI_VDOM_PATH=0。

既定に復元後 sbt test fullLinkJS 成功（52 suites、310件）。Node 23件、
集計の Python 回帰試験5件成功。

### 10E BrowserShell 再検証（acd74898 → 5ba7791f）

旧 React 版の attach 待ちでの解放漏れと、attach / resize 完了時の
破棄後通知を修正。両描画経路が BrowserSession と State / update を共有し、
contentLabel が変われば所有者ごと作り直す。React 側の toolbar と slot は
React DOM のまま。PATH=0 でも修正後の所有者を使用する。旧実装に戻すには
5ba7791f を revert する（既知の不具合も戻る）。

Rust の browser_close は対象がなければ成功し、close 成功後に登録を削除する。
そのため失敗時のみ同一ラベルのキュー内で一度再試行する。通常の連続終了では
一度だけ呼び出す。WK では最初の拒否後に計2回の呼び出しを確認し、
解除前に取得した4種のハンドラーを破棄後に呼び出して親への通知が増えないことも確認。
実 Rust での失敗注入ではない。両試行が失敗すれば解放保証はなく、
同一ラベルで再作成後に新 listener が受ける旧 Rust イベントも世代情報がなく識別できない。

前節の ShellProbe 手順を使用。Desktop の識別子は既定 110741、候補 110742 を
app.cotoami.webviewchecks に付加し、検証用 config、配信用 JS、ログ読取先、
render-metrics 許可リストを一致させた。通常の DB や下書きを使わず、
ループバックの2ページのみで実施。検証用の一時手順は UI の target/shell-check.sh。

Desktop 各1回。前節と同じ10地点、計20組の位置とサイズは全成分差0。
URL 編集と blur、Go、子 input の focus、戻る・進む・再読込、履歴移動、
scroll、clip/post、抑止と復帰、閉じて再作成、pagehide + beforeunload 後の
子の消失まで成功。candidate を除き JSON は一致。以前の一過性の停止は
今回再現しなかったが原因確定には至らない。

既定、BROWSER=1、BROWSER=1 + PATH=0（いずれも COTOAMI_VDOM_ 接頭辞）
で sbt test fullLinkJS 各310件成功。Rust の許可リストを復元。通常リンクに
ShellProbe なし。生成設定は10Aのみ有効に復元。

[WK と Desktop の結果](step10-results/5ba7791f/10E/)。WK 全3構成で
登録待ち 0/0/0、attach・resize 待ち各 1/0/0（close / 破棄後通知 / 残存購読）。
同ラベル再開の直列化と再試行も成功。登録中の抑止→登録完了→再表示の追加試験は
候補と強制 React で成功。既定の採取後に追加した。

**選択制を維持。** 前節の物理入力、倍率変更、親からの別窓、実保存・実ダウンロード、
OS 強制終了は未確認。React 外枠と SplitPane、親の Cmd/Sub 接続は後続。
次は10D(5)の判定を守り、未移行の一覧と子・親画面を棚卸しし独立対象から進める。

## 6a — 未移行境界の再点検と ModalAppUpdate

e9b2e7bb から開始。冒頭の Boundary inventory と同じ固定参照 97f27f97。
`src/main/scala/cotoami` で `rg -l 'react\.|ReactNode' browser subparts`
は72ファイル。候補と切戻しが同居するため未移行画面数ではない。
以下は呼び出し元を含めた作業順。各行の中でも独立した対象ごとにセッションを分け、
親の統合は子が揃ってから行う。既にある候補は再実装せず不足部分を扱う。

|順|React が残る境界と次の確認|
|---|---|
|6b|ModalInputPassword 本文。ModalNewPassword と PartsNode の候補を参照し、対象ノード有無、入力、submit、送信中、失敗と取消を検証。|
|6c|FieldOwnerPassword → ModalSetOwnerPassword、ModalWelcome、ModalIncorporate、ModalNewClient。初期画面・認証エラーと再試行。|
|6d|ModalConfirm の message と呼出元、ModalEditIto / NewIto / Promote、ParentSync / SwitchNode の本文・タイトル。ReactNode をモデルに保持する箇所と訳文を確認。|
|6e|InputFile と ModalNodeIcon の訳文・FixedAspectCrop・URL 解放。FieldImageMaxSize、SectionAsChild / AsClient / AsServer / SelfNodeServer、ModelessNodeProfile。|
|6f|EditorCoto / SectionFlowInput の React 外枠、ファイル選択、fui、ModelessEditCoto / NewCoto / Subcoto。物理 J1–7 と P6–7 を維持。|
|6g|SplitPane、ScrollArea、BrowserShell 外枠と Cmd/Sub、SectionGeomap / ModelessGeomap と MapLibre。ドラッグ中破棄、ネイティブ子と購読の解放。|
|6h|AppHeader、SectionNodeTools、ToolbarCoto / ToolbarReorder、PartsNode / Cotonoma / Ito / Coto、Markdown・Mermaid・ImageViewer、SectionCotoDetails と ModelessCoto。単体で分離可能な部分から。|
|6i|10D(5) 再判定後のみ PaneSearch の記事 → browser/CotoTimeline の SectionTimeline → SectionTraversals → SectionPins の DocumentLayout / MasonryLayout。検索ヘッダーだけの候補を一覧移行と数えない。|
|6j|一覧保留に含める残りは NavNodes / NavCotonomas、ModalClients / Selection / Repost、SelectCotonoma と browser/CotonomaSelect、BrowserTrail / BrowserDownloads。既存部分候補の行、スクロール、選択、空・失敗分岐を確認。|
|6k|Modal.shell とスタック、ModelessDialogFrame、ViewMessages / ConnectionStatus、AppFooter、PaneFlow / Stock / Search の親統合。10F で AppBody / AppMain と両エントリの到達可能性を再監査。|

10D は前節の追加 commit 時間、高使用量同士の比較、累積割当と GC 停止の
切り分けが残る。ブラウザーは Main.AppDispatch の候補分岐を通らない。
一覧の展開と既定変更は行わない。各段階で独立作業を優先し、未達の親は保留。

97a72d86 で変更前の React を jsdom で確認。3638619a で
`COTOAMI_VDOM_DIALOGS=1` のときだけ Modal.shell 内の dialog-body を
単一の VDomHost に移した。8言語の版番号前後の文字列を両実装で共有。
進捗の DOM 同一性、版番号のテキスト扱い、完了時の再起動通知1回、
再起動中の非表示と取り外したボタンの無効化を AppUpdateSpec で確認。
更新 API はダミーで、実ダウンロード、OS 再起動、Desktop の描画と
フォーカス、P8 は未確認。Modal.shell と購読の所有者は変えていない。

候補で sbt test fullLinkJS 311件成功、node --test src/test/js/*.test.js
23件成功、Vite build --outDir target/update-dist 成功（大きい chunk の警告あり）。
出力 JS に ShellProbe / EditorProbe / FooterProbe / TimelineProbe の名前なし。
DIALOGS=1 + PATH=0 と既定で AppUpdateSpec 成功。既定 fullLinkJS と
FooterBuild の true が10Aのみであることを確認。Desktop 識別子は未使用、
次回110751から。Rust 変更なし。

### 6b — ModalInputPassword 本文

95dc54e0 の InputPasswordSpec で現行 React を先に確認。b0fe2975 で
`COTOAMI_VDOM_DIALOGS=1` の本文を単一の VDomHost に移し、
PanelNodes.profile を再利用。見出し、エラー、閉じる操作は Modal.shell に残した。
候補の本文は layout effect で取り付けるため、OwnerPasswordSpec の静的 HTML
検査はこのフォームの候補だけ除外し、ボタンの種類と個数は両経路の実 DOM で確認。

jsdom で対象ノードと説明の有無、プロフィール通知、失敗状態から再入力して
エラー解除、空白を含む値と入力要素の維持、空・送信中の submit 抑止、
有効時の通知1回、aria-busy、取消、取り外し後のイベント停止を確認。
実認証、Desktop での物理 Enter、フォーカス、パスワード自動入力は未確認。

候補で sbt test fullLinkJS 312件、JS 23件、Vite build --outDir target/login-dist
成功（大きい chunk の警告あり）。出力 JS に ShellProbe / EditorProbe /
FooterProbe / TimelineProbe の名前なし。DIALOGS=1 + PATH=0 と既定で
InputPasswordSpec / OwnerPasswordSpec 各構成12件成功。既定 fullLinkJS 成功、
FooterBuild の true は10Aのみ。Rust 変更なし。次は6c FieldOwnerPassword、
Desktop 識別子は110751から。

### 6c — FieldOwnerPassword

003a7b16 で OwnerPasswordSpec のプロフィール項目を静的 HTML から jsdom に
移し、現行 React で11件成功。801e3443 で COTOAMI_VDOM_DIALOGS=1 のとき
既存の div.field.owner-password を VDomHost に使用。表示条件と変更用の
OpenModal 通知は両経路で共有。独自状態や購読は持たない。

設定済みのローカル自身だけに表示され、再描画で同じボタンを保持し、
クリックごとに changing=true を1回通知。親への切替で外したボタンからは
通知されず、戻ると再度開けることを確認。認証失敗後の再入力とエラー解除は
既存のモデル・入力フォームテストで確認。実認証、Desktop でのフォーカスや
物理操作、P8 は未確認。Rust 変更なし。次は ModalSetOwnerPassword、識別子110751から。

候補で sbt test fullLinkJS 312件、JS 23件成功。強制 React と既定で
OwnerPasswordSpec / InputPasswordSpec 各12件成功。Vite は内部で再リンクするため
既定と候補を別々にビルドし、両方成功（大きい chunk の警告あり）。
target/field-candidate の JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe の名前なし。既定 fullLinkJS を再実行し FooterBuild の true は10Aのみ。

### 6c — ModalSetOwnerPassword

360370ed で初回設定と変更の静的 HTML 検査を jsdom に移し、現行 React で
OwnerPasswordSpec / InputPasswordSpec 計12件成功。入力イベントの模擬を共有。
8557754a で COTOAMI_VDOM_DIALOGS=1 のときフォームと保存後の警告を
VDomHost に移した。タイトル、閉じる操作、保存エラーは Modal.shell に残した。

説明とラベル、各ボタンの種類、表示切替、空白を含む一致判定、保存中の
二重送信抑止、認証失敗を模擬した後の入力保持・編集によるエラー解除・
再送、警告への切替後の旧 form の無効化と確認通知を検証。
実際の認証・保存、Desktop の物理キー、フォーカス、自動入力、P8 は未確認。
Rust 変更なし。次は ModalWelcome。隔離用の識別子は110751から。

候補の sbt test fullLinkJS 312件、JS 23件、Vite build --outDir target/setup-dist
成功（大きい chunk の警告あり）。出力 JS に ShellProbe / EditorProbe /
FooterProbe / TimelineProbe の名前なし。
DIALOGS=1 + PATH=0 と既定で対象各12件成功。既定 fullLinkJS 成功、FooterBuild の true は10Aのみ。

### 6c — ModalWelcome

fa0f752b で初期表示・作成と開く操作の可否・処理中の抑止・フォルダー選択通知・
名前入力を jsdom で確認。模擬認証失敗時の processing 解除と、再入力した
パスワードと同じフォルダーを渡す再試行メッセージも検査した。現行 React で
OwnerPasswordSpec / InputPasswordSpec 計13件成功。更新案内の版表示と
通知も追加し、移行前に OwnerPasswordSpec 12件成功。

44745cad で COTOAMI_VDOM_DIALOGS=1 のとき作成・既存 DB 用フォームと
更新案内を移行。8言語の訳文を版番号前後の文字列に分け、両経路で共有。
最近の DB の既存候補を維持し、Modal 外枠・タイトルと一覧の ScrollArea は React。
候補 sbt test fullLinkJS 313件、JS 23件成功。候補 Vite target/welcome-dist
成功（大きい chunk 等の警告あり）。JS に ShellProbe / EditorProbe /
FooterProbe / TimelineProbe の名前なし。DIALOGS=1 + PATH=0 と既定で
対象各13件成功。既定 fullLinkJS 成功、FooterBuild の true は10Aのみ。

実フォルダー選択、DB 作成・認証・更新、Desktop 物理操作、IME、P8 は未確認。
Rust 変更なし。次は ModalIncorporate の既存ボタン候補以外。隔離用識別子は110751から。

### 6c — ModalIncorporate

6f248146 で現行 React の OwnerPasswordSpec / InputPasswordSpec 計14件成功。
jsdom で初期状態、URL エラー、接続中の入力ロックと二重送信抑止、
模擬認証失敗後の入力保持、URL の trim とパスワードの空白を保った再試行、
模擬成功後の読み取り権限表示、プロフィール通知、取消後の URL を確認。

812315d2 で COTOAMI_VDOM_DIALOGS=1 の接続フォーム、ノード表示と権限を移行。
PanelNodes.profile と既存の登録・取消ボタン候補を再利用。説明は6h の
PartsCoto、タイトルとエラーは6k の Modal 外枠に残る。実接続・認証・登録、
Desktop 物理操作と P8 は未確認。Rust 変更なし。次は ModalNewClient。
隔離用識別子は110751から。

候補 sbt test fullLinkJS 314件、node --test src/test/js/*.test.js 23件成功。
候補 Vite target/inc-dist 成功（大きい chunk 等の警告あり）。JS に ShellProbe /
EditorProbe / FooterProbe / TimelineProbe の名前なし。DIALOGS=1 + PATH=0 と
既定で対象各14件成功。既定 fullLinkJS 成功、FooterBuild の true は10Aのみ。

### 6c — ModalNewClient

87bdb0d4 で現行 React の OwnerPasswordSpec / InputPasswordSpec 計15件成功。
jsdom で初期状態、ID 不正と未登録応答、固定権限と3種の切替、登録中のボタン、
模擬認証失敗時の通知コマンド生成と ID・権限を保持した再試行、成功後の
生成パスワード・読取専用状態・OK の閉じる通知を確認。

1c650c40 で COTOAMI_VDOM_DIALOGS=1 の本文を VDomHost に移し PanelNodes.field を再利用。
候補 sbt test fullLinkJS 315件、JS 23件成功。Vite target/client-dist 成功
（大きい chunk 等の警告あり）。JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe の名前なし。DIALOGS=1 + PATH=0 と既定で対象各15件成功。
既定 fullLinkJS 成功、FooterBuild の true は10Aのみ。

実認証・登録、共通エラー通知の実表示、Desktop 物理操作と P8 は未確認。
Rust 変更なし。次は6d ModalConfirm の message と呼出元。識別子110751から。

### 6d — ModalConfirm

f210da8b で現行 React の PaneHeaderSpec 4件成功。NavigationChecks に通常文、
英語・日本語の投稿者位置、アイコン、プロフィールを開く通知、投稿者不明の表示を追加。
db1ef642 で message を String | DeleteOthersPrompt に限定。ToolbarCoto と
TimelineView は投稿者データを渡し、開く時の訳文を保持。全8言語の原文と
投稿者位置を変更前と照合。再投稿取消の英語固定文は従来どおり。
DIALOGS=1 の本文は PanelNodes.sectionHost / profile を再利用。タイトルは6kの共通枠に残る。

候補 sbt test fullLinkJS 315件、JS 23件成功。Vite target/confirm-dist 成功
（大きい chunk の警告あり）。JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe / ReadOnlyDialogProbe / PaneHeaderProbe の名前なし。
DIALOGS=1 + PATH=0 と既定で PaneHeaderSpec / ReadOnlyDialogSpec /
SelectionDialogSpec 各構成7件成功。既定 fullLinkJS 成功、FooterBuild の true は10Aのみ。
実削除、Desktop 物理操作・P8 未確認。Rust 変更なし。次は6d ModalEditIto、識別子110751から。

### 6d — ModalEditIto

3af9f24a で NavigationChecks に Pin / Ito タイトル、両端のプレビュー、説明欄の
未変更・長さ超過・有効状態、切断確認の文言と対象 ID、処理中の抑止を追加。
現行 React で PaneHeaderSpec 4件成功。8言語の関連6キーを確認。モデルに ReactNode なし。
f2dfc9fb で DIALOGS=1 の矢印・説明入力・検証を PanelNodes.sectionHost に移行。
既存のボタン候補を維持し、再描画後の入力通知も確認。プレビューは ScrollArea
と PartsCoto（6g・6h）、タイトルは共通枠（6k）に残る。

候補 sbt test fullLinkJS 315件、JS 23件成功。Vite target/edit-ito-dist 成功
（大きい chunk の警告あり）。JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe / ReadOnlyDialogProbe / PaneHeaderProbe の名前なし。
DIALOGS=1 + PATH=0 と既定で PaneHeaderSpec 各4件成功。既定 fullLinkJS 成功。
実保存・切断、Desktop 物理操作・IME・P8 未確認。Rust 変更なし。
次は6d ModalNewIto。選択1件の場合のみ PartsIto.sectionDescription の入力を表示。
識別子110751から。

### 6d — ModalNewIto

68a06ac8 で NavigationChecks に日本語タイトルと操作名、両端の反転、選択解除、
説明の長さ超過、処理中、複数選択時の件数・一覧通知を追加。現行 React 4件成功。
8言語の ModalNewIto 4キーを確認。モデルに ReactNode なし。a1d48abe で
DIALOGS=1 の反転・接続・チェックボックス・複数選択ボタンに VDomHost を使用。
PartsIto.sectionDescription は選択1件のみ入力を表示。プレビューは6g・6h、共通枠は6k。

候補 sbt test fullLinkJS 315件、JS 23件成功。Vite target/new-ito-dist 成功
（大きい chunk の警告あり）。JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe / ReadOnlyDialogProbe / PaneHeaderProbe の名前なし。
DIALOGS=1 + PATH=0 と既定で PaneHeaderSpec 各4件成功。既定 fullLinkJS 成功。
実接続・Desktop 物理操作・IME・P8 未確認。Rust 変更なし。
次は6d ModalPromote の CotonomaForm / CotoForm と操作。識別子110751から。

### 6d — ModalPromote

2c36f86d で NavigationChecks に日本語タイトル、名前・本文欄、名前検証待ちから
有効化、プレビュー通知、確認文と変換通知、処理中の無効化を追加。現行 React 4件成功。
8言語のタイトル・確認文・操作名を確認。モデルに ReactNode なし。
0b9ab2ee で DIALOGS=1 の操作を VDomHost にし、SectionFlowInput と
CotoForm.previewButtonView を共有。名前・本文は既存 EDITOR=1 候補を再利用。
検証表示とフォーム外枠は6f、メディアの SplitPane は6g、タイトルと共通枠は6k。

DIALOGS=1 + EDITOR=1 で sbt test fullLinkJS 315件成功、JS 23件成功。
同条件の Vite target/promote-dist 成功（大きい chunk の警告あり）。JS に
ShellProbe / EditorProbe / FooterProbe / TimelineProbe / ReadOnlyDialogProbe /
PaneHeaderProbe の名前なし。両候補 + PATH=0 と既定で PaneHeaderSpec 各4件成功。
既定 fullLinkJS 成功。実変換・プレビュー実表示・メディア・Desktop 物理操作・IME・P8
未確認。Rust 変更なし。次は6d ParentSync。識別子110751から。

### 6d — ModalParentSync

0c84aa94 で NavigationChecks を補強。同期のみ → 完了と混在 → エラーで終了の順に
進捗要素の維持と値更新、未登録ノード、範囲と件数、OK の無効化と Close 通知を確認。
既存 DIALOGS=1 本文候補では同じ親の再完了を先頭に追加しても前の行を維持。
モデルに ReactNode なし。タイトル・本文は英語固定で専用訳文キーなし。
既存表示を維持し、本番コードは変更せず。タイトルと共通枠は6k。

現行 React、DIALOGS=1 + EDITOR=1 + PATH=0、既定で PaneHeaderSpec 各4件成功。
両候補で sbt test fullLinkJS 315件成功、JS 23件成功。Vite target/parent-sync-dist
成功（大きい chunk の警告あり）。JS に ShellProbe / EditorProbe / FooterProbe /
TimelineProbe / ReadOnlyDialogProbe / PaneHeaderProbe の名前なし。既定 fullLinkJS 成功。
実親同期、Close 後の実リロード、Desktop 物理操作・P8 未確認。Rust 変更なし。
次は6d SwitchNode。識別子110751から。

### 6d — ModalSwitchNode

d7bf2c5b で NavigationChecks を補強。既存 DIALOGS=1 本文と PanelNodes.profile
を再利用。モデルに ReactNode なし。タイトル・本文・切替ボタンは8言語の String、
(local) は両経路とも固定。英語→日本語でタイトル・本文・両ボタン、現在と切替先の名前、
ローカル表示、処理中の同一ボタンと二重通知抑止、失敗時のエラーと再有効化、
プロフィールとキャンセルの通知、破棄後の無通知を確認。タイトルと共通枠は6k。

既定、DIALOGS=1 + EDITOR=1 + PATH=0、既定復元で PaneHeaderSpec 各4件成功。
DIALOGS=1 + EDITOR=1 の sbt test 315件、JS 23件成功。本番変更なし、
リリース再生成なし。実切替・データセット更新・Desktop 実表示と物理操作・P8 未確認。
Rust 変更なし。次は6e InputFile（ModalNodeIcon と EditorCoto が利用）。識別子110751から。

### 6e — InputFile

90efb2c4 で InputFile.view(VNode, dom.Blob => Unit) を追加。EDITOR=1 の
EditorCoto は既存 div.input-image をホストに使用し Msg.FileInput に渡す。
単一画像の判定と document の dragover / drop 抑止は React と共用。
Controller が drag-active とリスナーの寿命を管理。ModalNodeIcon は
ModalNodeIcon_inputImage が ReactNode のため次回訳文と一緒に接続する。

ReactSpec の両経路で合成 change / drop、複数・空・非画像除外、
再描画中の input 同一性・訳文・強調・通知先更新、対象外のファイルのみ
既定動作抑止、破棄後の解除と無通知を確認。EDITOR=1 + DIALOGS=1 で
sbt test 316件成功。テストを個別名に整理後、同設定 + PATH=0 で
ReactSpec / PaneHeaderSpec 20件、既定復元で全316件、JS 23件成功。
実機 A1/A2（同一ファイル再選択を含む）、プレビュー、P8 未確認。
リリース再生成・Rust 変更なし。次は6e ModalNodeIcon の訳文、
FixedAspectCrop、URL 解放。識別子110751から。

### 6e — ModalNodeIcon / FixedAspectCrop

a5f58c52 で DIALOGS=1 本文に InputFile.view と FixedAspectCrop.view を接続。
8言語の案内文を2文字列に分け両経路で改行。モデルに Blob のみ保持し、
画像選択で旧範囲をクリア。プレビューは Controller または React の
layout effect が URL を管理し、保存側は IO.bracket で別 URL を確保・解放。
共通枠は6k。既定の表示経路は変更なし。

NavigationChecks で英日切替、読み込み前と保存中の OK 無効化、保存・取消通知、
URL 維持を両経路で確認。ReactSpec でドラッグの取消・確定・サイズ変更、
候補の Shift+矢印・ズーム・画像差し替え・破棄時の URL 解放と無通知を確認。
IconUrlSpec でプレビュー URL 解放後も保存用 URL が有効で、
切り抜き失敗後に解放されることを Node の resolveObjectURL で確認。

DIALOGS=1 + EDITOR=1 と既定復元で sbt test 各318件、同フラグ + PATH=0
で PaneHeaderSpec / ReactSpec / IconUrlSpec 22件、JS 23件成功。
Desktop A1/A2、C1/C2（実画像の切り抜き・保存・再表示）、P8 未確認。
リリース再生成・Rust 変更なし。次は6e FieldImageMaxSize。識別子110751から。

### 6e — FieldImageMaxSize

fffa37f9 で self の画像サイズ上限欄を DIALOGS=1 で VDomHost に接続。
既定は React。両経路で保存中の編集と重複送信を抑止し、保存失敗時に
入力を残して再試行可能にした。空欄は上限解除、整数の判定は従来どおり。

OwnerPasswordSpec で self 以外の非表示、編集・取消・保存通知、不正入力、
処理中表示、失敗時の復帰、成功時の設定反映を確認。DIALOGS=1 と既定復元で
sbt test 各319件、DIALOGS=1 + PATH=0 で同 Spec 15件、JS 23件成功。
保存結果は合成。Desktop 実保存・共通エラー表示・物理操作・P8 は未確認。
リリース再生成・Rust 変更なし。次は6e SectionAsChild。識別子110751から。

### 6e — SectionAsChild

6720210e から開始。3b9944b2 で DIALOGS=1 の権限欄を VDomHost に接続。
ModalNewClient と PartsNode.childPrivilegeInputs を共有。見出し、読込中表示、
外枠は React。両経路で保存中の入力と再送を抑止し、失敗時は編集を維持。
取消で元の権限に戻し、再送・取消でエラーを消す。

OwnerPasswordSpec で非表示・読込中・local の編集不可、固定の投稿権限、
3項目の変更、処理中、失敗、取消、再試行と成功を確認。DIALOGS=1 と既定復元で
sbt test 各320件、DIALOGS=1 + PATH=0 で OwnerPasswordSpec / PaneHeaderSpec
20件、JS 23件成功。結果は合成。Desktop 実権限の保存・再取得、物理操作、
P8 は未確認。リリース再生成・Rust 変更なし。次は6e SectionAsClient。
隔離識別子は110751から。

### 6e — SectionAsClient

2ce4ce1c から開始。DIALOGS=1 の取得後の sectionHost は既存。読込中は React。
067a7a41 で両経路の再設定を local・未取得・対象違い・処理中に拒否し、
再試行時にエラーをクリア。別ノードの取得成功と再設定結果を無視するため、
処理中に別プロフィールへ移ると新パスワードは表示されない。同一 ID の
世代判別、ID を持たない取得失敗は未対応。

OwnerPasswordSpec で非表示・読込中・読み取り専用欄と接続元の着脱、
確認通知、再送防止、失敗と再試行、成功時のコマンド生成を合成検証。
DIALOGS=1 と既定復元で sbt test 各321件、DIALOGS=1 + PATH=0 で
OwnerPasswordSpec / PaneHeaderSpec 21件、JS 23件成功。Desktop 実再設定、
新パスワード表示、物理操作、P8 は未確認。リリース再生成・Rust 変更なし。
次は6e SectionAsServer。隔離識別子は110751から。

### 6e — SectionAsServer

024b3706 から開始。DIALOGS=1 の sectionHost と PartsNode.statusView は既存。
79eb922a で NavigationChecks の URL 更新検証を拡張。接続中、初期化失敗、
認証失敗、セッション期限切れ、切断、無効、接続済みへ順に更新し、
訳文・状態クラス・詳細メッセージの着脱・busy 表示・詳細の展開と URL の
フォーカス維持を合成検証。実装変更なし。

DIALOGS=1 と既定復元で sbt test 各321件、DIALOGS=1 + PATH=0 で
PaneHeaderSpec 4件、JS 23件成功。Desktop 実接続・物理操作・P8 未確認。
リリース再生成・Rust 変更なし。次は6e SectionSelfNodeServer。隔離識別子は110751から。

### 6e — SectionSelfNodeServer

b00db66c から開始。3da49f5c で DIALOGS=1 の稼働中サーバー欄を sectionHost に接続。
クライアント数は ModalClients と共通化。読み込み中の外枠は React のまま。
両経路で匿名読み取りの重複送信・対象外の操作を防ぎ、失敗時にロックを解除。
OwnerPasswordSpec で非表示、URL、件数、一覧を開く指示、有効化確認、送信中、
失敗と再試行、成功後の接続数リセット、無効化指示を合成検証。

DIALOGS=1 と既定復元の sbt test 各322件、DIALOGS=1 + PATH=0 の
OwnerPasswordSpec / PaneHeaderSpec 22件、JS 23件成功。Desktop 実保存・再取得、
実接続数、共通エラー表示、物理操作、P8、プロフィール切替をまたぐ旧応答は未確認。
リリース再生成・Rust 変更なし。次は6e ModelessNodeProfile。隔離識別子は110751から。

### 6e ModelessNodeProfile と 6f エディター群

36a04ff1 から開始。以降はユーザー指定で対象ごとの分割をまとめ、6g、6h、
6i＋6j、6k の順に各1セッション。10D(5) 未達のまま一覧へ広げない。

- 7bd434bb で DIALOGS=1 の既存 sidebar に加え、読み取り専用 ID・名前と
  自ノードの名前欄からの編集を接続。NavigationChecks でプロフィールを
  切り替えたときの両入力の値を確認。説明本文・ノード切替は PartsCoto /
  PartsNode、スクロールと外枠は 6g / 6k に依存。実編集と権限別表示は未確認。
- EDITOR=1 で既存 DraftEditor、InputFile、Flow ヘッダー・投稿操作を再利用。
  EditorCoto の画像、日時・位置属性、検証エラー、Flow の別枠起動、
  ModelessNewCoto の投稿先表示、EditCoto / NewCoto / Subcoto の
  プレビュー・保存・投稿操作を接続。画像 URL は候補で同一 Blob の間保持し、
  差し替え・破棄で解放。React 切戻しは従来の load 時解放。
- 両経路で3画面の update でも送信条件を照合。子投稿の投稿先未選択での
  busy 固着を防ぎ、完了通知に visit を付与。EditorVisitSpec は未選択、
  再オープン後の旧応答、失敗時の編集保持を確認。EditorControlsSpec は
  busy、再描画後のクリック、位置削除、画像差し替えと候補 URL 解放を確認。
- React が引き続き Flow のフォーカス・折り畳み境界、SplitPane、
  ScrollArea、プレビュー本文、子投稿元と SelectCotonoma、タイトル・外枠、
  各入れ子のマウントを所有。fui は既存の Cmd と update を使用。
  DraftEditor.Session の未確定入力と 300 ms 待機を移すには、blur / shortcut
  直前の同期 flush と IME の順序を保つ必要がある。移管と親統合は未完。
  この差分の Desktop 合成 J7 再測定、物理 J1–7、実ファイル選択・ペースト、
  実投稿・保存、レイアウト、初回描画・GC、P6–8 は未確認。以前の測定を
  この差分の合格根拠にしない。既定化なし。Rust・リリース生成物は変更なし。

44ebb597 で EDITOR=1 と DIALOGS=1 併用、既定復元の sbt test 各324件成功。
同フラグ＋PATH=0 の Editor*Spec / SectionFlowInputSpec / PaneHeaderSpec 15件、
JS 23件、style.scss の Sass コンパイル成功。次は6g全体。隔離識別子110751から。

### 6g — ペイン、BrowserShell と地図の寿命

74a9d094 から開始。f9ce4b66 で SplitPane の Context と子のサイズ用 effect を
外し、親が向き・寸法を直接渡す。連続 mousemove のたびに保持値を更新し、
mouseup の確定値が最後の React commit に依存しないようにした。
document の購読は layout cleanup で解除。ScrollArea はトラックが接続されている
間に捕捉中のポインターを解放。jsdom で 100→120→150 の同一バッチ、次の
ドラッグ中の破棄と後続通知なし、スクロールバーの捕捉解除1回を確認。

BrowserSession は履歴復元の2フレームを次の移動・detach で取り消し、
resize 補正タイマーも detach 時に解除。両描画経路共通。ShellProbe を
COTOAMI_VDOM_BROWSER=1、PATH=0 と 1 で再リンク。WebKit の各10組の bounds
が一致。listen / attach / resize 待ちの終了で close 回数は各 0 / 1 / 1、
破棄後通知・残存購読は全て0。遅延と再試行は模擬 Tauri。
Desktop は検証用ラベル末尾110751（React）、110752（候補）で Vite と
Tauri を再ビルド。ループバック2ページ、各10組の bounds 一致、フォーカス、
スクロール、clip / post の親通知、再表示、終了を確認。Rust 許可リスト復元済み。

ae17c316 で ModelessGeomap 内の SectionGeomap は DIALOGS=1 で地図と
位置指定投稿ボタンを同じ仮想 DOM で描画。両版とも地図の section を直接渡し、
Session が生成待ちの最新入力、ズームクラス、カメラ、マーカーと通知を管理。
ホストの交換と終了時に初期化予約、リスナー、ポップアップ予約・表示、
マーカー、Map を解放。PATH=0 は React のホストに戻る。jsdom で生成前の
交換、最新 style、終了を検査。UI で `sh src/test/js/map-host.sh` を実行。
WebKit 21624.5.1.11.3、ローカルの空スタイルで実 MapLibre を両経路各2回生成、
計4回 remove、クリック4件、ポップアップ2件。終了直前の hover と古い要素の
操作で追加表示・通知なし。実タイル、通信失敗、投稿保存、物理操作は未確認。

SplitPane と ScrollArea の子、BrowserShell.surface の履歴・ダウンロード・
タイムラインは ReactNode。10D(5) 保留中の一覧は広げず、外枠は維持。
browser/App の既存 Sub は変更ログ・テーマ・ダウンロード。ネイティブ子の
4購読とコマンドは埋め込みと別窓の BrowserSession に残し、親の Cmd/Sub への
移管は両方の訪問開始・終了を扱う親統合時に再検討する。旧 Rust イベントの
世代識別、実 close 失敗、倍率変更、実親 DB は引き続き未確認。
ModelessGeomap のタイトルは PartsNode と ModelessDialogFrame に依存（6h / 6k）。

DIALOGS=1 + BROWSER=1 と既定復元の sbt test 各328件、同フラグ + PATH=0 の
PaneLifetimeSpec / ScrollRestoreSpec / BrowserShellSpec 計8件、JS 23件成功。
既定 fullLinkJS 成功。次は6h全体。新規の隔離識別子は110753以降を使う。

## 6h — ヘッダーと投稿詳細の部分移行

0b77bf37 から開始。f42c118f を COTOAMI_VDOM_DIALOGS=1 で有効化。
AppHeader の現在地と検索は既存の section / div 内に描画する。
検索は入力中の value プロパティへの書き戻しを避け、クリア時だけ
queryInputKey で input を交換する。SectionNodeTools.view は既に
NavCotonomas の候補から使用。PartsNode / PartsCotonoma 相当の
PanelNodes.image / link / label を再利用した。

SectionCotoDetails の主投稿と子投稿は ToolbarCoto / ToolbarReorder の
操作定義を両経路で共有し、子の Ito 編集も接続。本文には TimelineView の
renderContent（VMarkdown、Mermaid、VImageViewer、開閉状態）を使用。
Main.AppDispatch に渡すインスタンスを DIALOGS 単独でも生成し、Local.Work
を fui に渡す。SectionTimeline の切替条件は引き続き TIMELINE。
通常投稿のリンクは PaneStock、コトノマ本文は従来の別窓経路を維持。
ModelessCoto と ModelessGeomap は共通枠の h1 内だけを候補にした。

DetailContentSpec は同一投稿の独立した開閉、訳文と操作対象の更新、
検索の合成イベントと DOM 交換、並べ替え権限・移動先・処理中、
Ito 説明クリックを確認。検索メッセージ列の検査は候補のみ。

DIALOGS=1 + TIMELINE=1 と既定で sbt test 各331件、fullLinkJS 成功。
DIALOGS=1 + PATH=0 の DetailContentSpec 3件、JS 23件成功。
Vite は DIALOGS=1 単独と既定の順で target/h-{dialog,default}-vite に
生成、両方成功（500 kB 超のチャンク警告）。生成設定は既定に復元。
InteractionProbe / MermaidProbe の文字列は両方の JS になし。

AppHeader の Shift 地図ボタン等のツール、記事の親・属性・著者・
フッター、兄弟グループの Flipper、スクロールとダイアログ外枠は React。
Modeless のタイトルは候補でも React 側の引数を構築する。
今回 Desktop 起動なし。物理 IME、ドラッグ、詳細内の実図・画像、
別窓、実際の並べ替えと保存、P6–8 は未確認。次は6i・6jをまとめて
10D(5) の再判定から。未達時は一覧を広げない。識別子は110753以降。

## 6i・6j — 10D(5) の再判定と一覧の監査

e33c5dc6 から開始。75ff8037 で TimelineView の既存の弱参照がヒットし、
前後とも待機投稿がなく loading が同じとき、記事群と末尾を含む同じ
VNode を返す。MotionHost は直前に渡されたツリーと参照が同じ場合に限り
Root.render を省く。順序比較と FLIP は維持。ローカル更新は Root.step で独立して
実行する。キャッシュ失効時は再構築。待機行は記事とは別の Context を読むため
毎回作る。読み込み中だけ変わった場合も末尾を更新する。

### 同一入力の切り分け

UI で変更前後に sh src/test/js/timeline-heap.sh と
`node src/test/js/timeline-unchanged.cjs "$PWD/target/timeline-heap/probe.cjs"`。
前版にも同じ測定スクリプトを使用。Node 22.23.4、jsdom、fullLinkJS、
React production。200件の同一モデルを選択なしで再提示し flushSync まで。
マウントごとに20回準備、100回計測、先頭 DOM と件数を確認。
[各回の生データと回収結果](step10-results/75ff8037/10D/unchanged/)。

|ms|1回目 中央値 / p95|2回目|3回目|
|---|---|---|---|
|変更前|0.083 / 0.185|0.110 / 0.162|0.077 / 0.113|
|変更後|0.019 / 0.035|0.011 / 0.013|0.011 / 0.020|

同期ループ中は弱参照が生きやすい。実際の通知間隔でのヒット率や描画は測れない。
別試験の各3周×20編集で、ローカル作業が残った解放直後と消化後に強制 GC を
挟み、監視した旧モデル、行、ホスト等の生存数はいずれも0。

### 6j の独立確認

a9ce01e7。BrowserListsSpec は履歴の現在グループの削除抑止、子を開く際の
保存座標 (17, 350)、空表示、同一 URL の別ダウンロードで処理中・失敗時の
無効化、成功時の open と失敗行の削除メッセージを検証。実ファイルは開かない。
SelectCotonomaSpec に古い検索失敗の無視と最新失敗時の待機解除を追加。
Browser の検索失敗は現状、候補なしで query が残り、専用エラー表示はない。

- PaneSearch は見出しのみ。記事と FetchMore の ScrollArea は React。
  browser/CotoTimeline は SectionTimeline を使うが Main.AppDispatch を通らない。
  SectionTraversals は親リンク、SectionPins はレイアウト選択等まで。
  記事列と DocumentLayout / MasonryLayout は未移行。
- NavNodes / NavCotonomas の既存候補は NavigationChecks でフォーカス、追加取得、
  読み込みを確認。ModalClients は行、処理中の無効化、重複行とスクロール枠が
  部分候補で、空表示は React。ModalRepost の投稿済み行は逆順、ModalSelection
  の選択記事列は React。SelectCotonoma のキーボード選択と無効行は既存試験あり。
  実スクロールでの追加取得、通信失敗からの再試行、実ダウンロードは未確認。

COTOAMI_VDOM_ 接頭辞で TIMELINE、NAVIGATION、SEARCH_HEADER、SELECTION、
DIALOGS を全て1にした構成と既定で sbt test 各333件、fullLinkJS と Vite 成功
（500 kB 超の警告）。同じ候補指定に PATH=0 を加えて BrowserListsSpec、
SelectCotonomaSpec、TimelineProductionSpec、PaneHeaderSpec 計20件成功。
Node の *.test.js 23件成功。

### Desktop P7 再測定と優先順位変更

a9ce01e7。前述の連続入力専用手順（UI の一時 target/ij-run.sh、
editor-release.sh、VITE_P7_BURSTS=1）。新規識別子と別々の baseline コピー。
候補だけ TIMELINE=1、生成物の posts motion-list も候補だけ。
各1起動、各セルは通知から一致 commit までの中央値 / p95 / 最大 ms。

|起動順|20件|200件|
|---|---|---|
|[候補 110753](step10-results/a9ce01e7/10D/110753/report.csv)|4 / 6 / 12|5 / 11 / 16|
|[既定 110754](step10-results/a9ce01e7/10D/110754/report.csv)|4 / 6 / 8|4 / 6 / 11|

p7-bursts.py で準備40回と測定400回の各20入力・1同期、revision 一致を確認。
除外0。測定時の最終入力から通知まで p95 約305 ms。記事・Markdown 構築0。
missed frames は候補200件で2、他は0。200件で候補の中央値は前回8から5 ms、
p95 は12から11 ms。50 ms 予算内だが今回の既定との差は残る。単発比較で
因果や実ヒット率は確定できない。初回描画、P3–5、P8 は今回未再測定。
Rust 許可リストと生成設定を既定に復元。次は110755以降。

**2027-01-02 ユーザー指示で従来の一覧保留を解除。** 今回は性能改善と監査まで。
次の新規セッションで6i・6jの一覧実装をまとめて進め、6k親統合へ。
性能差、同じ高使用量での比較、累積割当と GC 停止の切り分けは全体移行後に再検討。
性能を理由に移行を止めない。動作、解放、切戻し、実機確認の状態は個別に記録する。

## 6i・6j — 一覧の候補を接続（2027-01-02）

b114c28b から開始。性能差の再計測は全体移行後。既定は変えず、
`COTOAMI_VDOM_LISTS=1` を追加。今回の候補は LISTS に加え、同じ接頭辞の
SEARCH_HEADER、TIMELINE、DIALOGS、NAVIGATION、SELECTION、BROWSER を全て 1。
Vite にも同じ環境を渡す。PATH=0 で全候補を無効にできる。

- b3300389。Main のローカル作業キューを使い、検索記事・追加取得・読み込み表示を
  ScrollArea 内で更新。Browser の App は runWith + Renderer.react のまま
  AppDispatch に TimelineView を渡す。TIMELINE で CotoTimeline の記事列にも
  既存候補を適用し、ブラウザ固有の showItoTraversalParts=false を維持。
- 同じ変更でトラバーサルの各段、Document / Masonry / Columns 共通のピン記事、
  子記事、文書目次に候補を追加。子記事と目次は Ito ID、選択は Coto ID で
  MotionList を更新。React のスクロール枠、段とピンの外枠、上位 Flipper、
  Document の監視と Masonry の計測・配置は残る。10F 前にこれらの所有権を移す。
- d7b7568b。履歴・ダウンロード、SelectCotonoma の選択肢（Browser も共通）、
  ModalSelection の選択記事、Repost のプレビュー、Clients の空表示を接続。
  選択肢はポップアップを開いたときだけ Root を持ち、位置・スクロール計算前に描画。
  入力・popover 本体と作成ボタンはまだ React。NavNodes / NavCotonomas、
  Clients の行・追加取得、Repost の投稿先一覧は既存候補を使用。

検証は UI 内で sbt test fullLinkJS と node_modules/.bin/vite build
（出力先は target/lists-vite と target/lists-default-vite）。候補・既定それぞれ
335件成功、リンク・ビルド成功。生成 JS の posts motion-list は候補だけ。
両方で cotoamiMetrics / TimelineSlice / timelineReplay は検出なし。
候補フラグに COTOAMI_VDOM_PATH=0 を加えた関連14件、Node の JS 23件も成功。
ArticleListsSpec は検索の並び替え・選択・空、欠落段以降の打切り、目次クリック、
Masonry への切替と ResizeObserver の解除、辿った子の非表示と選択解除を確認。
jsdom にない HTMLElement と cancelAnimationFrame は試験側で補った。
初回の候補全件で成功表示後にも出た ScrollRestoreSpec の解放例外は
ドラッグ試験にも cancelAnimationFrame を用意して再確認。
候補335件再実行と既定復元時の関連8件に同例外なし。生成設定の復元も確認。

実際のスクロール位置・追加取得、目次ハイライト、並べ替えの動き、別窓での
タイムライン操作、実機の監視・購読解放、物理 J1–7 は未確認。既定切替の判定は保留。
通常データ、WebView 下書き、Rust 許可リストには触れず、次の隔離 ID は110755以降。
次は6k（上の表）。6i・6j の React 外枠を含めて親の移行時に引き継ぎ、
両ルートの独立リンクと起動・解放を確認するまで React 除去に進まない。

## 6k — 親と子の統合（部分移行）

26fe2021 から開始。既定切替なし。6i・6j の候補を使用。

- c155dbbe。検索の見出しから一覧、システムメッセージの閉じるボタンから
  末尾までを各 section 内の単一ツリーに統合。ScrollArea.view は通常の
  自動非表示、末尾通知、メッセージ追従用。監視とタイマー管理は既存経路と共有し、
  ドラッグは Controller ごとに保持。保存位置復元や横方向の自動移動が必要な
  呼出元は従来経路のまま。AppFooter.content、ViewConnectionStatus.iconView
  と PaneFlow.navigation は VNode として取り出せる。
- 6bd019a1。Modal.topDialog は最上段の Confirm、AppUpdate、ParentSync、
  SwitchNode、NewClient、NewPassword（専用フラグ併用）、InputPassword、
  SetOwnerPassword に対応。Dialog.view は直接描画用。選択画面の上に
  Confirm を表示した際、dialog 全体を交換する試作で SelectionDialogSpec の
  フォーカス保持に失敗。混在中の shell は React の共通 close を維持し、
  タイトルと本文を VDOM に渡す。本文に画面別キーを付けた。既存判定は維持。
  PaneStock.mapContent は地図と向き変更・別窓ボタンを一緒に描画。
- 311a966d。ModelessGeomap のレイヤー内で measuredPanel がサイズと位置、
  四隅のリサイズ、ドラッグ、ウィンドウと文書のリスナー解放を担当。
  ModelessCoto の候補はタイトルと閉じるボタンを統合。配置範囲の切替や
  サイズ固定なしの汎用フレームは従来経路を使う。

回帰試験では検索末尾の通知と破棄後の無通知、スクロールバーを掴んだまま
再描画・破棄した場合の接続中のキャプチャ解除、スタックを戻した後の旧ボタン、
地図の向き変更、モデルレスの移動・リサイズ・破棄後のイベントを確認。

10F への引継ぎ。Main は Renderer.react、browser/App は Renderer.react と
空画面の ReactDOMClient.createRoot を使用中。AppBody と AppMain の
SplitPane 以下は独立リンクの前提を満たさない。未対応の最上段は
Welcome、Promote、EditIto、Selection、NewIto、Incorporate、NodeIcon、
Clients、Repost。topDialog の None を空画面と解釈せず remaining で表示する。
PaneFlow のエディター、詳細、タイムラインの保存位置と MotionList、
PaneStock の分割・ブラウザー・ピンと辿りの監視・計測、他のモデルレスと
各 React ホストも残る。両ルートの独立リンクと起動・解放まで React 除去は保留。
実機の地図位置・ズーム・リサイズ、スクロール、フォーカス、物理 J1–7、
ネイティブ子と購読の解放は未確認。通常データ、既存 WebView 下書き、
Rust 許可リストに変更なし。隔離 ID は110755以降から。性能は全体移行後に再検討。

UI で COTOAMI_VDOM_ 接頭辞の LISTS、TIMELINE、BROWSER、NAVIGATION、
DIALOGS、SELECTION、SEARCH_HEADER、FLOW_HEADER、MESSAGES、STATUS、
NEW_PASSWORD、FOOTER を1にした候補と既定で sbt test fullLinkJS、
node_modules/.bin/vite build を実施。各337件と両ビルド成功。
target/6k-candidate-vite と target/6k-default-vite の JS で posts motion-list
は候補のみ。cotoamiMetrics、TimelineSlice、timelineReplay は双方なし。
同じ候補に COTOAMI_VDOM_PATH=0 を加えた9スイート35件と
node --test src/test/js/*.test.js の23件も成功。生成設定は既定に復元済み。

## 7 — 10F 両エントリと親の監査、切替保留

0d2c1bab から開始。10F の独立リンク条件は両方とも未達。

- eda1fbf5。Welcome（更新表示、最近の DB、作成と選択）、Clients（見出し、
  空状態、表、追加取得）、NodeIcon（入力、切り抜き、保存）を Modal.Dialog
  に統合。タイトルのロゴと本文の追加クラスに対応。候補の共通 close は維持。
  i18n 配下に React 参照なし。ModalNodeIcon_inputImage は全8言語で
  文字列の組で、改行は描画時に追加される。
- 0f0f197e。browser/App の引数欠落時はコンテナ内に空の div を1つ作る。
  静的な空画面に購読やルートを割り当てない。再表示で古い内容が消えることを検証。
- 7beb4d27。SplitView は Controller ごとにサイズとドラッグ開始点を保持。
  ドラッグ中だけ文書を監視。反転、上限、再描画後の通知先、Action の一回性、
  ドラッグ中の破棄と古い仕切りの無効化を jsdom で確認。
- 61c6ee62。AppBody.frame、AppMain.frame に子の VNode を渡すと
  分割を入れ子にできる。NavigationChecks で向き、折り畳み、ブラウザーを
  開いた場合のボタン、検索が非表示のときの遅延評価を確認。
  これらの frame はテストから利用。実行経路は子が揃うまで従来の apply。

次の実装箇所と確認順

1. Modal.topDialog は専用フラグ込みで11種。Promote、EditIto、Selection、
   NewIto、Incorporate、Repost の6種は remaining で描画。Selection の
   MotionList は React の getSnapshotBeforeUpdate で先行兄弟の変更前に計測する。
   変更後に計測すると同じ位置を得られない。共通 close の Selection → Confirm
   と復帰時のフォーカスを維持する。ModelessDialogFrame の位置制約、可変サイズ、
   フォーカス、Coto、EditCoto、NewCoto、NodeProfile、Subcoto の本文も残る。
2. PaneFlow の入力と詳細、タイムライン保存位置と並べ替え、PaneStock のピン・
   辿りの計測とブラウザーを統合し、ナビゲーションとともに frame に渡す。
   BrowserShell.Props は timeline、cotonomaSelect、履歴・ダウンロードなどに
   ReactNode を含み、ネイティブ子の監視と BrowserSession の更新もフック経由。
3. Main.view は ImageViewer.labels.Provider 以下の親とモデルレスを要求し、
   browser/App の通常経路も Renderer.react を使用。単独で React なしにリンクし、
   起動、深いリンク、履歴、異常時、再マウント、終了、購読・ネイティブ子の解放を
   確認した上で各ルートを別々に切り替える。10G の削除と DSL-2 は保留。
   実機 WebView、物理 J1–7、リリース比較と旧ビルドへの復帰は未確認。
   性能は全体移行後に再検討。通常データ、既存下書き、Rust 許可リストは未変更。
   隔離 ID は110755以降が未使用。

検証は6k末尾と同じ候補フラグ（Vite 再リンクにも指定）と既定で各339件、
fullLinkJS と Vite 成功。target/10f-{candidate,default}-vite の JS では
posts motion-list は候補のみ。cotoamiMetrics、TimelineSlice、timelineReplay
は双方なし。候補に COTOAMI_VDOM_PATH=0 を加えた9スイート33件、
node --test src/test/js/*.test.js の23件も成功。生成設定は既定に復元。

## 8 — 10G 依存監査と残りのダイアログの統合

開始 0c2935f6。10F の両ルート切替・リリース検証は未完了。
React の削除、切戻しの廃止、DSL-2 の一括変更は保留。

- d587b2a1。EditIto、NewIto、Incorporate を Modal.topDialog に接続。
  Dialog の本文は入力、検証、操作とプレビューを同じツリーで描画。
  ArticleLists.current が取れる構成で使用する。入力とボタンを更新し、
  接続方向、複数選択、送信中、ピンの切断確認、最新の通知先を確認。
- ec2e15fa。Controller.LayoutReader は Root のコミット冒頭で計測し、
  破棄時に登録を解除。ControllerSpec で先行兄弟の変更前後と破棄を検証。
- 8d75efec。Selection を共通 shell に接続。MotionList.section は
  同じスクロール領域に残る行を更新前の位置から動かす。NavigationChecks で
  行の削除前後の計測、残る行の同一性、Selection → Confirm → Selection の
  close ボタンとフォーカス、画面を離れた後の計測停止を jsdom で確認。
  計測範囲は同じ Root 内。混在中の React 側の変更は範囲外。
  並びが同じ場合も計測し、再生は順序が変わった時だけ。性能検討は移行後。

6k 末尾のフラグに加えて実行時には Main.AppDispatch の TimelineView が必要。
専用フラグを含む候補で topDialog は15種。利用できない場合は remaining に戻す。
残る Promote は EditorCoto の入力、メディア URL 解放、分割とプレビュー、
Repost は SelectCotonoma の検索、IME、メニュー位置・フォーカスを扱う。
続いて Modeless、PaneFlow と PaneStock、BrowserShell と両ルートは7の順序を維持。
タイムラインの pending 先頭行の扱いと辿りの MotionList は React 版に残る。

10G の確認。package.json と yarn.lock に react と react-dom 19.3.1、
react-dom から scheduler と peer の react。候補 fullLinkJS の cotoami.-Main$.js と
cotoami.browser.-App$.js が共に参照する internal-*.js に react と react-dom/client
への静的 import がある。Vite の index チャンクでも react.transitional.element を検出。
両者は同じリンク結果を調べたもの。独立リンク、React 削除後のクリーンインストール、
リリース比較、旧ビルドへの復帰は実施していない。実機 WebView の移動量と
フォーカス、物理 J1–7、起動・終了とネイティブ子の解放も未確認。
通常データ、既存下書き、Rust 許可リストには触れていない。次の隔離 ID は110756以降。

6k 末尾の候補設定と既定で各340件、fullLinkJS と Vite 成功。
候補に COTOAMI_VDOM_PATH=0 を加えた10スイート38件、JS 23件も成功。
target/10g-{final,default}-vite では posts motion-list は候補のみ、
react.transitional.element は両方、cotoamiMetrics、TimelineSlice、timelineReplay
は双方なし。生成された FooterBuild.scala は既定に復元済み。

## 9 — 両ルートの独立リンクとデスクトップ検証

3718670f から開始。fb56a58f〜3e267367 で Repost、SelectCotonoma、
Promote、EditorCoto、分割プレビュー、Modeless、詳細と辿り、PaneFlow、
Timeline、PaneStock、ピン3配置、BrowserShell、AppBody、AppMain を接続した。
デスクトップ候補は17種のダイアログを直接描画する。Selection から Confirm を
閉じて Selection に戻るときの閉じるボタンのフォーカスも検査した。
1eb5bf3f、9359a278 でブラウザとデスクトップを個別に選択可能にし、
d74d9c0a でエディタの自動選択を該当ウィンドウに限定した。

UI ディレクトリで以下を実行する。各ビルドで Vite からの再リンクにも
同じ環境変数を渡す。従来の部分移行フラグは不要。

```sh
sh src/test/js/check-roots.sh
(
  export COTOAMI_VDOM_BROWSER_ROOT=1 COTOAMI_VDOM_DESKTOP_ROOT=1
  sbt test fullLinkJS && node_modules/.bin/vite build --outDir target/roots9-vite
)
```

各 Probe の fullLinkJS は別々の main からリンクした。初回に残った React の
初期化とセレクタへの React 描画関数の受け渡しを分離し、再検査で両方とも
react と react-dom/client の静的 import はゼロ。両候補の通常の Vite 成果物にも
react.transitional.element、cotoamiMetrics、TimelineSlice、timelineReplay はなかった。
片方だけを有効にした場合は他方が React を使う。依存パッケージは保持した。

### WebView の確認

- 110756、110757 は大きなスクリプトを HTML に埋め込んだ WKWebView が
  読み込みを完了せずタイムアウト。110758 は非永続ストアでページ読み込み後に
  注入し成功。25ac0ec8 で shell 用に反映して再実行した。WebKit 21624.5.1.11.3。
  ネイティブ呼び出しを模した購読中の非表示、attach/close 中の再表示、
  close 再試行と後始末を含む。
- 110759 は専用 Tauri の BrowserShell。実際の子 WebView で初期表示、
  リサイズ、履歴パネル、幅変更、ダウンロード、再表示、再開等の10状態で
  座標と寸法が一致。フォーカス、戻る・進む、選択範囲の取り込みと投稿イベント、
  スクロール、子の終了と再作成を確認した。
- 110760 は両候補のデスクトップ。footerMessages、footerPath、restore、
  pinLayouts、interrupt、menu、repostVisits、cancelDraft、confirmed、shortcuts
  が成功。履歴と選択範囲、オーバーレイ、350px への復元とアンカー位置
  −247px、3配置、20件と200件で各330回の Repost 開閉と入力フォーカスを確認。
- 110761 は同じ両フラグに COTOAMI_VDOM_PATH=0 を追加して再ビルド。
  上記から repostVisits を除く9項目が成功。過去の配布物の再インストールは未実施。
- 110762 は両候補で search、scroll、subcoto、inlineImage、markdown、motion、
  awayPost、crop が成功。通常時のアニメーションは250ms、動きを減らす設定では
  発生せず、先頭を離れた状態で投稿しても350px を維持。検索は合成イベントで、
  初回リクエスト数は未計測。
- 110763 は両候補の Vite 出力にローカルの検査コードを追加し、Main から
  browserShell=1 と contentLabel、initialUrl を持つ経路で起動した。DB 指定なし。
  子1個、フォーカス、2ページ目への移動、戻る・進むに成功。ただし新規プロファイルで
  .recent.json の保存に失敗したため、b5d4d449 で親ディレクトリを作るようにした。
  110764 で空リストの保存に成功し、同エラーは消えた。戻る操作の1秒後に
  期待した URL が得られなかった。この回の進む操作は成功扱いにしない。
  110765 ではボタンの有効化と各 URL への変化をそれぞれ最長10秒待ち、
  子1個、初期 URL、フォーカス、移動、戻る・進むが成功。110764 の原因は未確定。

### テストと再開地点

両候補、6k のフラグと COTOAMI_VDOM_EDITOR=1 の混在構成、両候補と
COTOAMI_VDOM_PATH=0、既定で各62スイート341件と fullLinkJS が成功。
両候補と既定の Vite、切り戻しの Vite、JS 23件が成功。両候補で初回に
React の遅延処理が jsdom 解放後に window.event を参照してテストプロセスが終了。
再実行は成功。90c99517 で ReactMount と FooterReadinessSpec の解放前に
Node の check フェーズも待つようにし、変更後に既定の全件を確認した。
既定の Vite には React があり、上記の計測用マーカーはない。
生成設定は既定に復元した。通常データや既存の下書きは使わず、専用識別子と
使い捨ての DB 複製を使用。Rust の検査用許可リストは毎回復元した。
target 内の検証用スクリプトは一時物。次の識別子は110766以降を使う。

10F の両ルートは比較用。既定切替と10G、DSL-2 は未完了。
次は [実機手順](webview-checks.md) の J1–J7 をシステム日本語 IME と物理キーで
比較し、変換中の別更新と確定後の投稿内容も確認する。専用アプリをプロセス終了
した試験では通常終了の解放を証明できない。DB を伴うブラウザウィンドウ、
実アプリでの異常終了処理、通常終了と再起動の反復、旧配布物への復帰も残る。
RuntimeSpec の例外・購読解放・再マウント試験や子 WebView の解放確認とは区別する。
両ルートのリリース確認後に React 依存・互換層を除去し、クリーンインストールと
両ルートの再検証を経て DSL-2 に進む。性能は移行後に P1–P9 と過去の比較を再開する。
