# Original React baseline

**In progress.** The first release run covers a subset of the
[WebView checks](webview-checks.md). See the [Step 1 record](step1.md) for release
measurements and outstanding checks. Keep later renderer results separate.

## Run details

| Field | Value |
| --- | --- |
| Run ID, date and tester | R1, 2026-12-30 JST, Codex via macOS accessibility actions, synthetic key presses, scrolling and screenshots |
| Git revision and local changes | `1269206a`, clean at build time |
| Build mode | Release, Scala.js full optimization, inspector closed, no instrumentation |
| OS and engine | macOS 26.7.1 (25G241), WKWebView, system WebKit 21624.5.1.11.3 |
| Display | 900 × 800 window, 1800 × 1600 capture, Japanese UI. Refresh rate and hardware unrecorded. Dark → light → dark. |
| IME | Pasted committed text only. Input source and Live Conversion unverified. |
| [Desktop fixture v1](webview-checks.md#desktop-fixture-v1) | Opened `checks` and selected Timeline 1000. Starting DB SHA-256 `37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`. |
| Timeline size | 1,000 stored in scope. Accessibility tree exposed 20, 40 and 60 numbered posts. Model and DOM counts not measured separately. |

Built from the repository root with an isolated application identifier.
The UI was built separately before skipping the Tauri pre-build command.

```sh
cd cotoami_desktop/ui
yarn run build
cd ../tauri
cargo tauri build --bundles app --config '{"identifier":"app.cotoami.webviewchecks","productName":"Cotoami Checks","build":{"beforeBuildCommand":""},"bundle":{"createUpdaterArtifacts":false}}'
```

After quitting, a read-only SQLite connection including the WAL reported
integrity OK, 1,031 node-wide Coto rows and one repost. Only the working
copy was used for the icon change. Restore from baseline for a fresh run.

## Interaction results

PASS applies only to the stated subcase. Each remaining scope has a
NOT TESTED row. For failures record reproduction steps, actual behavior,
frequency and a sanitized trace or issue reference. Link a prior finding
before labeling a result KNOWN ISSUE.

| Check | Result | View, observations and evidence |
| --- | --- | --- |
| [A1](webview-checks.md#component-checks) | PASS | Coto editor: selecting portrait.png produced one image and enabled posting. Cancelling a second picker preserved it. Removing it disabled posting. Reselecting the same file restored one image. Removed and closed without posting. Icon dialog: picker opened, cancelled and reopened with landscape.png. |
| [A1](webview-checks.md#component-checks) | NOT TESTED | Keyboard activation in both views and same-file reselection in the icon dialog. |
| [A2](webview-checks.md#component-checks) | NOT TESTED | |
| [B1](webview-checks.md#component-checks) | NOT TESTED | |
| [B2](webview-checks.md#component-checks) | NOT TESTED | |
| [C1](webview-checks.md#component-checks) | PASS | Landscape image opened with four centered quadrants at 100%. Slider reached 300%. Drag followed by Right left the crop area focused. |
| [C1](webview-checks.md#component-checks) | NOT TESTED | Portrait crop, bounds, individual key displacement, resize and crop cancellation. |
| [C2](webview-checks.md#component-checks) | PASS | After OK and app exit, reopening SQLite showed node version 2 → 3 and the original 400 × 400 icon replaced by a 120 × 120 PNG, consistent with 360 / 3. |
| [C2](webview-checks.md#component-checks) | NOT TESTED | Reopen in Desktop and visually compare the exact asymmetric crop with the preview. |
| [D1](webview-checks.md#component-checks) | PASS | Scrolling the timeline moved past the landscape grid in 0999 to the diagrams in 0996. A vertical thumb appeared. |
| [D1](webview-checks.md#component-checks) | NOT TESTED | Physical trackpad, keyboard, track clicks, thumb dragging, fade and other views. |
| [D2](webview-checks.md#component-checks) | PASS | Two downward scrolls to the loaded end grew the list from 20 to 40 to 60. Every numbered post in the accessibility tree matched 1000 down to 0981, 0961 and 0941 respectively, without gaps or duplicates. |
| [D2](webview-checks.md#component-checks) | NOT TESTED | Resize and thumb adjustment during delayed image loading. |
| [D3](webview-checks.md#component-checks) | NOT TESTED | |
| [D4](webview-checks.md#component-checks) | NOT TESTED | |
| [E1](webview-checks.md#component-checks) | PASS | Repost on 0997 autofocused the field. Enter on 日本 staged the destination and enabled repeat. Backspace on empty input and the clear button each disabled repeat again. No repost occurred. |
| [E1](webview-checks.md#component-checks) | NOT TESTED | Pointer selection across blur, outside dismissal, Delete, new destinations and Browser search. |
| [E2](webview-checks.md#component-checks) | PASS | Repost: 日本 returned four candidates. Down cycled through three enabled names, skipping the already posted 日本語. Tab staged 日本. Station showed 11 options including creation. End → Station 15, Page Up → 20, Home → creation, Down → 24, Page Down → 19. Escape collapsed the menu. |
| [E2](webview-checks.md#component-checks) | NOT TESTED | Visual clipping and highlight visibility at window edges, Browser and Subcoto. |
| [E3](webview-checks.md#component-checks) | NOT TESTED | |
| [F1](webview-checks.md#component-checks) | PASS | 0996 showed highlighted Rust and two Start → Finish diagrams. Switching just the first to source survived a light theme switch. The other expanded, zoomed from 330% to 413% and closed with Escape. Restoring dark mode retained the first source view. |
| [F1](webview-checks.md#component-checks) | NOT TESTED | Theme change while expanded, folding, editing and reopening. |
| [F2](webview-checks.md#component-checks) | PASS | Activating the footnote and return links changed the WebView URL fragments to #user-content-fn-note and #user-content-fnref-note in order. |
| [F2](webview-checks.md#component-checks) | NOT TESTED | Visual scroll targets and HTTPS navigation from article and preview. |
| [J1](webview-checks.md#japanese-input) | NOT TESTED | |
| [J2](webview-checks.md#japanese-input) | NOT TESTED | |
| [J3](webview-checks.md#japanese-input) | NOT TESTED | |
| [J4](webview-checks.md#japanese-input) | NOT TESTED | |
| [J5](webview-checks.md#japanese-input) | NOT TESTED | |
| [J6](webview-checks.md#japanese-input) | NOT TESTED | |
| [J7](webview-checks.md#japanese-input) | NOT TESTED | |

### Committed-text control for J4

Pasting 日本語 into Timeline search preserved focus and showed matching
Markdown entries. Clearing returned the initial 20 posts starting at 1000.
This did not exercise the IME, count requests or establish node identity.

### Development diagnostics

Keep diagnostic traces separate from release measurements. For J2 include
the actual update trigger. For J4 distinguish a request from a result
appearing on screen. For J6 distinguish draft publication from saving.

| Case | Field and trial | Observation method | Result | Counts, timing and trace |
| --- | --- | --- | --- | --- |
| J2 | Node identity during update | | NOT TESTED | |
| J4 | First-page fetches during and after conversion | | NOT TESTED | |
| J6 | Draft sync during and after conversion | | NOT TESTED | |

## R2 follow-up

On Dec 31 JST, the instrumented release at `c0a4f673` used the same
system and window as R1. These additional checks ran outside the timed
replay on writable copies. R1 above remains the original observation.

- E1, Repost on 0997. Clicking a candidate with Station 2 entered
  staged Station 23. Backspace cleared it. Enter staged Station 24
  after an exact search and Delete cleared it. Both clears disabled
  submission. Clicking the new Step1 New option staged it. Two presses
  of Escape with the menu collapsed left the dialog open. The close
  button dismissed it. No repost was submitted and SQLite found no new
  Coto with that name. Outside dismissal and Browser remain unverified.
- D4, partial. Expanding and folding the side pane retained the edited
  Post 1000 in the accessibility tree. This does not check scroll offsets.
- Japanese input. With Timeline search focused, individual key presses
  for nihongo produced Latin text on both sides of a Control-Space
  toggle. Space inserted a space. The system listed Japanese Romaji
  input, but automation did not produce a candidate session. Pasting
  日本語 matched Post 0094 and clearing restored the new probe above
  Post 1000. J1–J7 remain unverified.

## R3 automated checks

Dec 31 JST on the R1 Mac. See the [test procedure](webview-checks.md#automated-webview-follow-up).
The [selection comparison](step1.md#recorder-comparison) used
`check-probe2` and `check-plain2`. Both used disposable copies.
The first driver timed out waiting for diagrams below the viewport and
for 24 Station options. The renderer uses IntersectionObserver and the
server caps partial searches at ten. The revised driver scrolls each
diagram into view and checks the returned options.

**J7 — FAIL with synthetic events.** In a valid inline draft, enter
`IME test ctrlKey` or `IME test metaKey`, wait 500 ms, dispatch
compositionstart and an input containing the draft plus に, then wait
350 ms. Dispatch keydown with Enter, the indicated modifier and
isComposing true. Before compositionend, the original React UI saved
`IME test ctrlKeyに` and `IME test metaKeyに`. Both strings were present
as separate SQLite rows on each copy. The test reports a shortcut error
on this baseline. No physical IME or candidate session was involved.

The final original-React run (`check-baseline6`, `run-MPEK9p.json`)
reproduced both submissions again. SQLite integrity passed on all
three copies. Each contained 1,035 Cotos, including the two motion
posts and the two unintended shortcut posts. No change to the editor
is included. The control and recorder pilot logs and this final log
are in `~/Library/Logs/app.cotoami.webviewchecks/render-metrics/`.
The final run used a profiler and is excluded from the timing comparison.

| Case | Observed in the final run |
| --- | --- |
| A1 | In the inline form Shift+Tab reached the file input, Space opened the native picker and Escape returned focus to the file input. The icon picker opened by click and cancelled. Its keyboard focus was inconclusive. |
| A2, C1 | Synthetic drops rejected two files and a non-image, then accepted a 300 × 600 PNG. The crop started at y=150. Up moved to 151 and Shift+Up to 161. Repeated Shift+Down stopped at zero. Cancel dismissed the dialog. |
| B1, B2 | Prepending kept the prior first row connected. Web Animations reported 250 ms then no remaining animation. With the reduced-motion query simulated, no animation was observed. This did not change the OS setting. |
| D4 | The viewport held 350 px through selection. A separate Scala test verified saved offsets are scoped to a Cotonoma. Hide/restore with a real layout remains open. |
| E1, E2, J5 | Repost returned 11 options including the new-name option. End, PageUp, Home, PageDown and arrows kept the active row in the menu and viewport. Composing ArrowDown, Escape and Enter did not change it. Tab staged a destination and Delete cleared it. |
| F1 | Both diagrams mounted on scroll. A theme round trip retained previews. Adding a summary, folding and reopening twice restored both previews. |
| J2, J6 | During a synthetic pre-edit in the body the focused node, value and caret survived a separate no-op commit. No publication occurred during the one-second pause. Publication followed the final composing input by 53 ms and the next edit by 302 ms. The model checks passed. |
| J4 | Pre-edit kept Post 1000 visible. Confirmation showed matching Japanese results. Clear replaced the field and restored the first post. The Scala test checked the fetch counter separately. This does not count native IME requests. |

A separate diagnostic trace of the final run used macOS `sample` on
WebContent for 43 seconds at 2 ms intervals, followed by `vmmap -summary`.
Stacks included JavaScriptCore heap collection, WebCore layout and paint.
Physical footprint was 421.2 MB with a 543.6 MB peak. This covers the
whole process, including diagram rendering. It cannot assign allocation
volume, pause duration or actual presentation time to an individual
interaction. Local trace files are `/tmp/coto-step1-react.txt` and
`/tmp/coto-step1-react-memory.txt`.

## R4 extended checks

The [automated checks](webview-checks.md#automated-webview-follow-up)
used four new copies on the same Mac. The common suite ran with the
recorder (`run-azAr9k.json`) and without it (`run-jtt0fC.json`).
Both had 1,039 Cotos after eight inserts and passed SQLite integrity
checks. The shorter detail suite ran with probes and Instruments
(`run-kOTjcY.json`) and without either (`run-7g3VLi.json`). Each had
1,032 Cotos after one insert and passed integrity checks. Logs are
local under the R3 identifier. No real IME candidate session was used.

| Case | Observation |
| --- | --- |
| A1, A2 | The common runs timed out waiting for a preview when reusing a FileList. The detail runs provided a fresh list with the same File on each change. Inline preview, delete and reselect worked. The icon picker reset after each selection. In both views synthetic enter/leave toggled the highlight, an outside drop was prevented, two files and text were rejected and one image was accepted. Tab traversal did not establish keyboard focus on the icon picker. |
| B1, B2 | In ModalSelection, deselecting two of four posts interrupted motion on the surviving last row. After closing the moving list both animation objects were idle. The Timeline prepend test again observed 250 ms and no animation under simulated reduced motion. |
| C1, C2 | Halving the frame width retained source y=161. The zoom control changed image width to 300% and back to 100%. Cancel preserved the icon. Shift+Up from center set y=160. Both the returned icon and the PNG read from SQLite had the red/blue boundary at row 140 of 300. The database check decoded the saved bytes with Core Graphics. |
| D1, D2 | The vertical thumb moved at 350 px. A synthetic midpoint track click reached exactly half the scroll range. Scrolling loaded all 49 further pages in order in both builds. |
| D3 | A local submission at 350 px retained that offset and showed the new-message button. Clicking it returned to zero. A model test covers posts at and away from the latest row. Remote arrival remains separate. |
| D4 | **Failed twice.** At 350 px, open Post 0998 details, then close with the focused view's close button. The remounted Timeline was at zero after 600 ms. Switching to the Japanese repost room also showed zero. The passing model test for scoped saved positions does not establish DOM restoration. |
| E1, E2 | Subcoto had one read-only destination, no clear button, an above-field menu and visible active option during keyboard navigation. Escape dismissed it. In the separate Browser window End selected Station 15, Home then Down reached Station 24 and Tab navigated there. Backspace cleared it. Clicking Station 23 navigated there and Delete cleared it. These checks do not count navigation requests or exercise a disabled destination. |
| F2 | The article opened the stock pane with the fixture URL. The inline preview opened a separate Example Domain window with its own Timeline and Cotonoma selector. |
| J3 | After synthetic Backspace and Escape with the resulting edits supplied by the driver, the focused body retained AB with a collapsed caret between the letters. |
| J4 | Timeline model fetch-number deltas were 0 during pre-edit, 1 after confirmation and 2 after clear, relative to the initial number. |
| J6 | The summary and Cotonoma name each dispatched zero field updates during a 650 ms pre-edit and one by 650 ms after confirmation. The body retained focus and caret through an unrelated commit. |
| J7 | In both builds SQLite contained the full confirmed text for Ctrl and Cmd with no delay and with a 500 ms delay. Both builds also saved the two unintended pre-edit posts from R3. |

## Release performance

See the [Step 1 measurements](step1.md#react-release-run) for P1–P9
and [per-set results](step1-results.csv) for the automated subset.
The [protocol](performance-checks.md) defines the budgets and endpoints.
