# Pending-prefix fix

Use the capture recipe and field definitions in cdfa1b92/10D/desktop,
with COTOAMI_VDOM_TIMELINE=1. Use a fresh ID for each build. Apply
timeline-paint.py with --check-front as the last argument for the
additional hit test. 106011 is a new capture after f49916b1 and 25402e0c.
No renderer counters are installed in this build.
motion.txt records the same interrupted prepend test before and after
the fix. From cotoami_desktop/ui run sh src/test/js/timeline-motion.sh
and sh src/test/js/timeline-webkit.sh. For the visit IDs see the notes
for f49916b1. The Scala runs are default then all 10C plus Timeline,
both with the full footer disabled. Node used src/test/js/*.test.js.
