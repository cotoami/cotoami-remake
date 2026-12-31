# Step 10 execution log

Started on `scala-js-virtual-dom` at `97f27f97`. The only change after
`f7ccff1a` was the plan. Use `97f27f97` as the fixed React fallback
for every row below, including J7 and D4. Original and optimized historical
data are in [Step 2](step2.md). See [the plan](step10.md) for acceptance gates.

## Boundary inventory

All rows currently have a React owner. The optional path host alone delegates
its text node to one VDOM root. The [source audit](step10-results/aa63ed46/10A/checks/sources.csv)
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

From Desktop UI, use a fresh sbt process for each build. Leave
`COTOAMI_VDOM_PATH` unset or set to 0 for React. Set it to 1 before
starting Vite or Tauri for the trial. The generated method is an ordinary
linker-inlineable method so a rebuild can change it without recompiling callers.
Adapter `df1894c3`, surface `aa63ed46`. No change to application messages,
CSS, history handling or the message button. Roll back by rebuilding with
the flag unset. To remove the implementation revert the surface before the adapter.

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
run and both SKIP_LINK retries timed out after the popover stage. Repeat
both on an unlocked display before promotion. The shared harness remains
an open check. The footer-only mouse probe initially failed to deliver a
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

**判断**　10A は試験ビルドに限定し、標準は React のままとする。
既存の flex 要素をホストに使い、DOM の階層は維持できた。代わりに、
レイアウトエフェクトと内側のルートの寿命、二つのビルドの検証が必要になる。
画面をロックせずに操作テストと両版のリプレイを再実行し、200件の同期停止を
切り分ける。Desktop で手動の選択・コピー、VoiceOver の読み上げ、終了・
再起動時の解放を確認するまでは既定値を切り替えない。10B の操作テストと
10C のキュー検証は準備済み。メッセージボタンからアプリルートまでの移行、
React 削除、物理 IME、実描画とヒープの検証は未完了。
