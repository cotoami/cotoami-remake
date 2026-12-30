# Desktop WebView checks

Use these checks for [Step 1](../scala-js-virtual-dom.md#1-capture-the-existing-behavior)
and repeat them on later builds. They cover the remaining
[component replacement checks](../replacing-react-components.md) and Japanese
input. Record the original run in [react-baseline.md](react-baseline.md).
Keep later runs separate. A failing expectation on React is a finding to
investigate before making it a requirement for another renderer.

## Prepare a run

1. Start with macOS, WKWebView and the system Japanese IME in Hiragana mode.
   Turn Live Conversion off for reproducible Space/Enter steps. Repeat the
   confirmation cases with it on and record the setting. Record other
   platforms separately. Use the actual Desktop window, starting at 900 × 800.
2. Follow the [UI](../../../cotoami_desktop/ui/README.md) and
   [Tauri](../../../cotoami_desktop/tauri/README.md) instructions. For development
   run `sbt ~fastLinkJS` and `yarn run dev` in separate UI terminals after
   installing dependencies, then `cargo tauri dev` in the Tauri directory.
   Use development runs for diagnosis. Repeat the user-facing checks in the
   release app built with `cargo tauri build`, with the inspector closed.
3. Use the disposable fixture below. Keep it offline from other nodes.
   Record unavailable prerequisites as NOT TESTED.

## Desktop fixture v1

Run the [generator](../../../cotoami_node/crates/db/examples/desktop_fixture.rs)
from the repository root. Choose a fresh output name for each generation.
An existing directory fails before any writes.

```sh
cd cotoami_node
cargo run --locked -p cotoami_db --example desktop_fixture -- target/desktop-webview-v1
```

Open the **checks** folder in Desktop for manual tests and **performance**
for measurements. Both start as copies of **baseline**. Keep the original
closed. For a fresh trial close Desktop and copy the entire baseline folder
to a new path. Use one copy at a time since all copies share a node identity.
The build directory is disposable. Keep an offline copy outside it before
cleaning build artifacts. Regeneration preserves content and order but assigns
fresh IDs and timestamps. Compare builds using copies of the same original.

Focus **Timeline 1000** with search cleared and the Cotonoma-only filter off.
The node-wide view also includes room records and a repost. The generator
checks all 1,000 posts in descending order and verifies 251 matches for
日本語 in the focused room. Allow pagination to finish before measuring a
fully loaded timeline. Record actual loaded and mounted counts separately.

| Cases | Starting data |
| --- | --- |
| A, C | Beside the database folders, use landscape.png, portrait.png and not-image.txt. The grid and four colored quadrants identify the crop. |
| B, D | Posts 0001–1000 include 500 short notes, 250 Markdown lists, 100 code samples, 100 linked quotes and 50 embedded PNGs. Post 0998 has six outgoing Itos to 0991–0996. Select several posts for ModalSelection. |
| E, J | Search for Station (24 matching destinations, 10 returned per partial search) or 日本 (日本, 日本語, 日本語入力 and a long name). Repost 0997 to see 日本語 already used. Use 1000 for an unused destination. |
| F | Post 0996 contains Rust, duplicate Mermaid diagrams, a local footnote and an HTTPS link. Compare the link in article and preview. |
| Performance | Prepend a short note, edit 1000, switch selection between 1000 and 0999, type in the editor and open and close Repost on 0997. Restore the same starting data between independent trials. |

The fixture does not generate incoming network traffic or trigger J2 by itself.

## Component checks

Run each row in every named view. Record exceptions per view. Use the same
window size and starting data when comparing builds.

| ID | Action | Expected observation |
| --- | --- | --- |
| A1 | In both the Coto editor and node icon dialog, open the picker by click and keyboard. Cancel, select an image, remove it and reselect the same file. | Cancel leaves the prior state intact. Each selection produces one preview. |
| A2 | In both views, drag across the target boundary, then drop one image, multiple files, a text file and a file outside the target in separate attempts. | Highlight tracks the boundary and clears. Only one image is accepted. The app stays open on the same page. |
| B1 | In Timeline, an Ito list and ModalSelection, add or remove items and change order where supported. Repeat during motion and while scrolling. | Surviving rows settle at the right positions without jumps or extra movement from scrolling. Check the roughly 250 ms transition at normal speed. |
| B2 | Repeat B1 with reduced motion enabled, then restore the setting. Close a moving list. | Layout changes immediately with reduced motion. Closing leaves no animation or error. |
| C1 | In the icon dialog load each image, drag to edges, use arrows, zoom from 100% to 300%, resize and cancel. | Initial square is centered, stays in bounds and preserves its crop on resize. Cancel preserves the old icon. |
| C2 | Choose an asymmetric crop, save with OK and reopen the database. | The persisted square matches the preview, including orientation and corner details. |
| D1 | In Timeline, panes and modals, use wheel, trackpad, keyboard, track clicks and thumb dragging. Hover again during fade-out. | Thumb and content agree at both ends on each available axis. Hover restores the scrollbar. |
| D2 | Scroll to the bottom twice, waiting for each page. Resize a pane and let images load. | Next pages appear in order without gaps or duplicates. Thumb size follows the new extent. |
| D3 | Receive a post at the top, then another while reading older posts. Activate the new-post indicator. | Latest stays visible at the top. Away from the top the reading position holds until jumping to latest. |
| D4 | Note a numbered row and offset. Hide and restore the timeline for the same Cotonoma, then switch to another. Open a horizontally scrolling pane with asynchronously loaded content. | The same timeline restores its offset. Another timeline does not inherit it. The requested rightmost content comes into view after loading. |
| E1 | In Browser and Repost search, select by pointer despite blur, dismiss outside, then try clear and Backspace/Delete on empty input. | One selection per click. Browser navigates, Repost stages only. Clearing removes the selection. Choosing a new name alone creates nothing. |
| E2 | In both searches and the Subcoto destination list, try arrows, Home/End, Page Up/Down, Enter, Escape and Tab. Test near window edges and with long names. | Highlight stays visible and skips disabled entries. Escape dismisses. Tab accepts a focused option where applicable. Automatic and above-field menus remain visible. Subcoto disallows typing and clearing. |
| E3 | With VoiceOver, focus the combobox and navigate during loading and after results appear. | Focus and active option announcements match the UI. Record disabled and loading feedback and any state too brief to observe. |
| F1 | Render the Markdown sample, expand one diagram, change theme, fold, edit and reopen. | Code highlights, SVGs render, the expanded viewer updates and the two blocks retain independent state. |
| F2 | Follow a footnote and return. Open the HTTPS link from the article and from the preview. | Footnote navigation works, the article opens the browser pane and the preview opens a separate Desktop browser window. |

## Japanese input

Use real keystrokes. Pasting text or dispatching synthetic events skips the
candidate window. For J1–J3 cover Timeline search, Browser and Repost
Cotonoma searches, Coto summary and Markdown body, and Cotonoma name.
The Subcoto destination list is read-only. Record results per field.

| ID | Action | Expected observation |
| --- | --- | --- |
| J1 | Type にほんご, press Space, choose 日本語 and confirm with Enter. | One 日本語 remains at the caret. Confirmation does not add a newline, navigate, submit or select a destination. |
| J2 | While candidates are open, let a pending unrelated update complete without moving focus. Confirm after the update. | The same node remains focused, candidates stay open and the draft survives. Verify an update actually occurred. A timer alone is insufficient. |
| J3 | Insert between A and B in AB. Use Escape to cancel conversion, Backspace to edit, then convert and confirm again. | Surrounding text survives, caret stays at the edit and subsequent conversion works. Record intermediate cancellation behavior. |
| J4 | In Timeline search, wait a second mid-conversion, confirm, wait for results and clear. | No new search starts for pre-edit text. Results match the committed query. Check for duplicate first-page requests on confirmation. Clear restores the unfiltered view and replaces the input node. |
| J5 | In both Cotonoma searches use arrows and Escape in the IME, then convert again. Confirm 日本語, highlight the existing option and press Enter separately. | IME keys do not operate the app menu. Only the separate selection navigates or stages the destination. |
| J6 | In summary, body and name, pause a second during conversion and again after confirmation. Repeat with a second edit within 300 ms of confirmation. Save and reopen. | No stale timer replaces the draft. After settling, the saved value contains the final edits once. Check model synchronization separately. |
| J7 | In a disposable valid draft try Cmd+Enter and Ctrl+Enter during conversion, immediately after confirmation and after settling, in separate trials where submission is enabled. | Flag any accidental submission during conversion. After confirmation a supported shortcut submits the latest draft once. Check the persisted text. |

For J2, start with a pending result or delayed content update. If necessary,
use a development-only delayed dispatch of an unrelated message known to
rerender the view. Record the trigger. For D3 use a controlled incoming post
if available. Mark these cases NOT TESTED if the trigger cannot be reproduced.

## Inspect an IME sequence

1. In a development Web Inspector console paste [ime-trace.js](ime-trace.js).
   Inspect the field and choose a stable CSS selector unique to it. Avoid
   selectors based on focus or DOM position. For Timeline search try
   `cotoamiImeTrace.start('input[type="search"][name="query"]')`.
2. Focus the field and run one case. The script listens in capture phase and
   records keys and **literal input values** in memory. Use only test text.
   A selector matching zero or several fields skips events. A changed node
   number for the same selector indicates replacement. Compare active and
   node IDs during input. Moving to the inspector can itself cause blur.
3. Run `console.table(cotoamiImeTrace.stop())`. Save a sanitized excerpt with
   the case ID. Run `cotoamiImeTrace.clear()` and clear the console. Starting
   another trace discards the previous internal log.
4. Compare observable effects across builds. Raw event order may vary.
   DOM events cannot establish command counts. For J4 inspect first-page
   fetches in SectionTimeline and for J6 inspect draft publication in
   EditorCoto with temporary development logpoints. A logpoint can call
   `cotoamiImeTrace.mark("draft sync")` during a trace. Record the observation
   method and leave unobserved internal checks NOT TESTED.

## Automated WebView follow-up

The [WebView suite](../../../cotoami_desktop/ui/src/test/js/webview-checks.js)
runs on a **disposable copy**. It changes the node icon, edits Post 0996, prepends test posts
and tries submission shortcuts while composing. Never use a working
database. The driver uses DOM events in WKWebView. It cannot open a
system candidate window or establish physical keyboard or pointer behavior.

Build each variant separately from the repository root using zsh.
Set `VITE_RENDER_METRICS` to 0 for the control and 1 for the recorder.
The control still has the common driver, clock and Tauri JSON export.
Use a new folder for each launch. Quit other builds using this identifier.

```sh
(
  set -e
  export VITE_RENDER_METRICS=0
  fixture="$PWD/cotoami_node/target/desktop-webview-v1"
  export VITE_CHECK_FIXTURE="$fixture/check-$(date +%s)"
  test ! -s "$fixture/baseline/cotoami.db-wal"
  mkdir "$VITE_CHECK_FIXTURE"
  cp "$fixture/baseline/cotoami.db" "$VITE_CHECK_FIXTURE/"
  cd cotoami_desktop/ui
  yarn run build --outDir target/check-dist
  cd ../tauri
  cargo tauri build --features render-metrics --bundles app --config '{"identifier":"app.cotoami.webviewchecks","productName":"Cotoami Checks","build":{"beforeBuildCommand":"","frontendDist":"../ui/target/check-dist"},"bundle":{"createUpdaterArtifacts":false}}'
)
```

Launch the dedicated build. On the welcome screen press Ctrl+Shift+Y
once. The driver reloads to open the copy and selects Timeline 1000.
Leave the application in front. Inspect the latest `run-*.json` under
`~/Library/Logs/app.cotoami.webviewchecks/render-metrics`. Check the
batch name, instrumented flag and each result, including failures.
Do not merge these timings with the main performance replay.

- Both variants run 10 warm-up and 100 measured select/clear pairs at
  each of 20, 200 and 1,000 rows. The driver scrolls to the bottom
  for each page and checks the numbered order at both larger sizes.
  The common observer measures click to the next animation
  callback after observing the expected class, then waits another frame
  before the next click. Even array indices are selection, odd are clear.
- The remaining tests check scroll stability, theme redraw and folding,
  pre-edit search and reset, Repost keyboard navigation, animation
  lifetime under both simulated motion preferences, shortcut behavior
  and invalid/multiple/portrait drops with keyboard crop and cancellation.
  The recorder variant also checks draft synchronization, focus and caret
  across a confirmed unrelated commit. See J1–J7 for native follow-up.

Run `python3 selection-report.py CONTROL_JSON RECORDER_JSON` here for
the paired observations. Check failures in the rest of each log separately.
The `scale` results use the same clock as `compare`. Avoid other builds,
profiling and foreground interaction during this comparison.

The recorder also reports changes in Timeline's model fetch number
during pre-edit, after confirmation and after clearing, and dispatch
counts for the inline summary and Cotonoma name. These count application
messages, not network calls. The synthetic cancellation supplies the
value and caret that an IME would normally supply. Confirmed shortcuts
run in Ctrl then Cmd order, immediately and again after 500 ms. Verify
each generated body in SQLite and inspect the saved icon after quitting.

To include F2, append `_links` to the fixture folder name before building.
This opens the public fixture link at https://example.com/ from an article
and the inline preview. Verify the separate window and its Browser menu
manually. Clear the generated preview draft before the next launch.

For a shorter component run use `check-detail$(date +%s)` as the
directory name. This skips timing, exercises Timeline unmount and
restoration via Post 0998, switches to the Japanese repost destination,
tests inline file selection, posts while scrolled away and repeats
the icon checks. The same optional `_links` suffix works here.
The image cases provide a fresh FileList for each choice of the same
File. The saved portrait starts with a red upper half and blue lower
half. A 300-pixel square starting at y=160 should change from red to
blue at row 140 (zero-based). Inspect the decoded node icon separately
from the CSS preview.
