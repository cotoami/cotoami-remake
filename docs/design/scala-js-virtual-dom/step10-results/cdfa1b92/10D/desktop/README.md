# Desktop Timeline probes

macOS 26.7.1 (25G241), arm64, Node 22.23.4, Tauri release with
`render-metrics`, isolated synthetic Timeline 1000. Run from
`cotoami_desktop/ui` with the existing desktop-webview-v1 baseline and
a new numeric ID per launch. Keep the room visible. Leave FOOTER,
PATH and all panel overrides unset. Use the test harness from this
follow-up over the production sources at 49418512 (106001–4) or cdfa1b92
(106005 onward). Only 106003 uses the React list with TIMELINE unset.
The permission lookup optimization also applies to the React fallback.

```sh
export COTOAMI_VDOM_TIMELINE=1
sh src/test/js/readiness-release.sh "$id" prepare
COTOAMI_CHECK_TIMELINE=profile sh src/test/js/readiness-release.sh "$id" check
# For a different fresh ID, with screen capture authorization
sh src/test/js/readiness-release.sh "$next" prepare
COTOAMI_CHECK_TIMELINE=display sh src/test/js/readiness-release.sh "$next" check
sh src/test/js/timeline-display.sh "$next"
# Extract results.session.value from the matching check export as session.json
python3 src/test/js/timeline-paint.py "$next" session.json
# Another fresh ID for 80 launches with persisted-content validation
COTOAMI_CHECK_TIMELINE=latency sh src/test/js/readiness-writes.sh "$writes"
python3 ../../docs/design/scala-js-virtual-dom/write-report.py \
  ~/Library/Logs/app.cotoami.webviewwrites/render-metrics \
  "../../cotoami_node/target/desktop-webview-v1/writes-$writes" --latency
```

Checks store only the exported session value. Writes use an array by index.
Timing columns in ms use the last sample of each independent launch,
median and nearest-rank p95. Earlier arms are in 903c941f/10D/repeat.
Capture and allocation probes ran separately. The first display pilot
106002 failed before capture initialization. A late retry missed initial
actions. Keep its JS trace only. The fixed capture initializes AppKit
before enumerating windows. 106006 overlapped compilation late in the
session and is diagnostic only. The repeat 106008 adds post-commit
animation observations [elapsed ms, timestamp y, frontmost element
belongs to new article, active post animations]. For earlier display
runs the launcher was suppressed during bundling and invoked separately.

Display CSVs use 8 px tile hashes from complete ScreenCaptureKit frames
of the test window only. Metadata columns are width, height, frames,
frames with matching reference pixel and end clock drift in ms.
Compare the last frame before click with the last by 30 ms before
observation ends (normally 420 ms after DOM detection). Within changed
tiles, changedHalfMs is first observed 50% departure from baseline,
halfMs and visible90Ms are first observed 50% and 90% matches to final
pixels. domMs uses a separate JS readiness predicate. Regions are the
selection border, dialog center, edited paragraph and persisted timestamp.
The first difference can include other content. These are sampled window
frames, not guaranteed capture of every refresh or internal paint times.
Hashes and image buffers are excluded.

Profile 106001 and 106005 instrument linked constructors only during
exercise. The posts timer includes instrumentation and descriptor creation.
Each weak sample tuple is [tracked, dereferenceable, finalizers delivered].
Track all Model and repository Root allocations, every 200th article and
body input starting with the first, and four DOM targets per departure.
Visits sample after departure, natural after another 1.5 s, pressure
after 180 temporary arrays of 90,000 objects across animation frames.
No explicit WebKit GC. Counts exclude allocations outside those classes.
