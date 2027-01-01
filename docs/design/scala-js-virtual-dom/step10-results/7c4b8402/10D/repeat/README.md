# 10D repeated display and collection probes

macOS 26.7.1 arm64, system WebKit 21624.5.1.11.3, Node 22.23.4.
Run from cotoami_desktop/ui. Dedicated synthetic Timeline 1000 only.
All test applications use separate copies of the baseline. The full
footer and 10C options are off during timing. No publication replay.

## Captured frames

Use the [previous display recipe](../../../cdfa1b92/10D/desktop/README.md)
with COTOAMI_DISPLAY_REPEAT=1 during the display build. Leave TIMELINE
unset for React, set COTOAMI_VDOM_TIMELINE=1 for the candidate. Use the
matching session value for timeline-paint.py. The final candidate also
passes --check-front. Repeat mode visits 20 then 200 rows twenty times,
returning via the other room to reset pagination after each prepend.
Each visit edits the first record then prepends one. The first pair of
visits also tests ten selection, clear, open and close cycles. These
are dependent observations in one process per arm. The database grows
but the mounted count before each action is fixed.

107001 React and 107002 candidate used the earlier fixed clock plus
repeat mode. 107001 is excluded due to clock drift. 107003 React and
107004 candidate used ab6ab3ce, with the production code at c7fdfc3d.
107005 includes the ListAnimator change at 7c4b8402. capture.txt records
ID, width, height, frame count, calibrated count, then (for 107003 onward)
maximum local clock step or bracket width in ms, then final drift in ms.
The new capture converts Mach display time using a fresh wall clock
offset per frame. Reject local errors above 2 ms or nonmonotonic frames.
No raw tile hashes retained here. Selected region and thresholds follow
the previous recipe. display.csv uses visible90Ms, nearest-rank p95 and
ms. domP95 is a separate readiness observation. Obscured counts any
failed center hit in sixteen frames after the post appeared.
Sampling cannot count every missed refresh.

## Lifetime controls

Run sh src/test/js/timeline-motion.sh and sh src/test/js/timeline-webkit.sh.
For an ownership control use the same WebKit entry with
`--banner:js=globalThis.timelineOwnership=true` in esbuild. Run the same
BrowserProbe.swift harness with the output and timeline argument.
Held objects are in visit order. Strong references clear after the
first observation. Visits alternate interruption and completion.
Indices in each category refer to that category's registrations.

- base and positive used the new weak categories and the old animator
  without the new assertion. In detach the harness additionally called
  cancel and set effect to null on the tracked animations after disposal.
- held is the positive control after repair. wk2, fixed and recheck
  are ordinary trials after repair. No private collection calls.
- isolated.txt records the minimal system WebKit test. For each detached
  div, animate transform for 250 ms, optionally install then clear a
  finish callback (cb), clear oncancel (prop), cancel, optionally null
  effect (e-) or timeline (t-), then remove the div. After 180 allocation
  frames the three flags are live element, animation, callback.
- The first attempt to detach the timeline on finish left the animation
  running. The final code cancels before detachment. See automated.txt.

## GC

Run `sh src/test/js/timeline-allocation.sh /path/to/webkit-2203/pw_run.sh`
using a local Playwright WebKit installation. No website is loaded.
One fresh process per variant per engine. Both use TimelineHeapProbe
with 200 rows, 20 renders per mount, 3 warm-up mounts and 20 measured
mounts. Compare Frame.control with MotionList. No prepend motion in this
workload. These separately linked probes include the harness and omit
Tauri, network and persistence. The React slice does not include Flipper.
The earlier inspector pilot returned zero timestamps until enabling
inspector domains and starting tracking. Reject missing clocks.

- v8 files contain Node/jsdom trace events. Times are V8 pause ms.
  Exclude initial and boundary forced collections from timing. Sum the
  difference between each before and the previous after through the
  final boundary. Raw allocated can equal the entire heap on some
  incremental cycles. Inter-GC growth estimates JS allocation and does
  not measure native bytes or peak footprint.
- jsc files contain Playwright WebKit Heap.garbageCollected intervals
  in seconds and Memory.trackingUpdate samples in bytes. Exclude warm-up
  and requested collection. Include the 500 ms post-work observation.
  GC wall intervals may include concurrent work. Sampled JavaScript
  memory is neither cumulative allocation nor a guaranteed peak.
  Do not apply these numbers to the installed Desktop WebContent process.

107005 was rejected because of a 57.6 ms local clock step. 107006 is the
replacement capture with the same code. The drift column is cumulative
and each timestamp already includes its frame's correction. The two
discarded runs retain their session exports and calibration metadata.

Memory files marked pilot used the intermediate detach attempt and
overlapped other jobs. The edit workload has no order changes. Use
the final pair from the separate run after 107006 for comparison.
