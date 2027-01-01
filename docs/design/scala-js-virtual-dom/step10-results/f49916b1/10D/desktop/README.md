# First-row stacking

Same environment, capture protocol and columns as cdfa1b92/10D/desktop.
106009 missed the 2 ms clock tolerance. 106010 passed clock checks but
failed the new --check-front assertion at 20 rows. CSV calculated without
that assertion for diagnosis. Both used the VDOM list and the motion
sampler introduced in 106008.

The WKWebView array is chronological. Sessions 1–4 used one collection
window, 5–8 also recorded a later sample, 9–13 added the conditional
revisit in 6f489b7b. Each used the same linked production code.
Run sh src/test/js/timeline-webkit.sh from ui. Repeat with
swift src/test/swift/BrowserProbe.swift target/timeline-webkit/probe.js timeline.
Indices are zero-based per tracked category. Each visit has one runtime
but many model generations. A nonzero count is an open observation,
not proof of a leak or of subsequent collection.
