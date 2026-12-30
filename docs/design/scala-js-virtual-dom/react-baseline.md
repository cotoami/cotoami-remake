# Original React baseline

**Pending.** No Desktop WebView checks or release measurements have been
recorded here. The candidate revision is `95a41c4b`, which added the
[React timeline scenarios](../../../cotoami_desktop/ui/src/test/scala/marubinotto/react/ReactTimelineSpec.scala).
Record the revision actually tested. Keep this baseline unchanged once
captured and use separate reports for optimized React and other renderers.

## Run details

Copy this section and the relevant tables per environment. Follow the
[WebView checks](webview-checks.md) and give each run a unique ID.

| Field | Value |
| --- | --- |
| Run ID, date and tester | |
| Git revision and local changes | |
| Build mode, commands and instrumentation | |
| OS, WebView engine and versions | |
| Hardware, display refresh rate and scale | |
| Viewport, zoom and accessibility settings | |
| IME, input mode and Live Conversion | |
| [Desktop fixture v1](webview-checks.md#desktop-fixture-v1) revision, original DB checksum and setup steps | |
| Cotos stored, loaded and mounted | |

## Interaction results

Use PASS, FAIL, KNOWN ISSUE or NOT TESTED. Split rows by view or field if
outcomes differ. For failures record reproduction steps, actual behavior,
frequency and a sanitized trace or issue reference. Link a prior finding
before labeling a result KNOWN ISSUE.

| Check | Result | View, observations and evidence |
| --- | --- | --- |
| [A1](webview-checks.md#component-checks) | NOT TESTED | |
| [A2](webview-checks.md#component-checks) | NOT TESTED | |
| [B1](webview-checks.md#component-checks) | NOT TESTED | |
| [B2](webview-checks.md#component-checks) | NOT TESTED | |
| [C1](webview-checks.md#component-checks) | NOT TESTED | |
| [C2](webview-checks.md#component-checks) | NOT TESTED | |
| [D1](webview-checks.md#component-checks) | NOT TESTED | |
| [D2](webview-checks.md#component-checks) | NOT TESTED | |
| [D3](webview-checks.md#component-checks) | NOT TESTED | |
| [D4](webview-checks.md#component-checks) | NOT TESTED | |
| [E1](webview-checks.md#component-checks) | NOT TESTED | |
| [E2](webview-checks.md#component-checks) | NOT TESTED | |
| [E3](webview-checks.md#component-checks) | NOT TESTED | |
| [F1](webview-checks.md#component-checks) | NOT TESTED | |
| [F2](webview-checks.md#component-checks) | NOT TESTED | |
| [J1](webview-checks.md#japanese-input) | NOT TESTED | |
| [J2](webview-checks.md#japanese-input) | NOT TESTED | |
| [J3](webview-checks.md#japanese-input) | NOT TESTED | |
| [J4](webview-checks.md#japanese-input) | NOT TESTED | |
| [J5](webview-checks.md#japanese-input) | NOT TESTED | |
| [J6](webview-checks.md#japanese-input) | NOT TESTED | |
| [J7](webview-checks.md#japanese-input) | NOT TESTED | |

### Development diagnostics

Keep diagnostic traces separate from release measurements. For J2 include
the actual update trigger. For J4 distinguish a request from a result
appearing on screen. For J6 distinguish draft publication from saving.

| Case | Field and trial | Observation method | Result | Counts, timing and trace |
| --- | --- | --- | --- | --- |
| J2 | Node identity during update | | NOT TESTED | |
| J4 | First-page fetches during and after conversion | | NOT TESTED | |
| J6 | Draft sync during and after conversion | | NOT TESTED | |

## Release performance

Follow the [experiment plan](../scala-js-virtual-dom.md#experiments-and-decision-criteria).
Set budgets before comparing builds. Record the fixed 1,000-Coto dataset,
warm-up, trial count, start and end markers, missed-frame definition and
profiling tools. Report initial load separately. Label paint estimates and
unavailable metrics explicitly. A dash means no measurement.

| Interaction | Budget (p95 ms) | Median ms | p95 ms | Missed frames | Article renders | Allocations / GC | Trace |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Initial load | — | — | — | — | — | — | — |
| Prepend one | — | — | — | — | — | — | — |
| Edit one | — | — | — | — | — | — | — |
| Change selection | — | — | — | — | — | — | — |
| Continuous typing | — | — | — | — | — | — | — |
| Open modal | — | — | — | — | — | — | — |
| Close modal | — | — | — | — | — | — | — |
