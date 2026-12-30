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

## Release performance

See the [Step 1 measurements](step1.md#react-release-run) for P1–P9
and [per-set results](step1-results.csv) for the automated subset.
The [protocol](performance-checks.md) defines the budgets and endpoints.
