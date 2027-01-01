# Timeline Desktop 113001–113008

macOS 26.7.1, Apple Silicon, WKWebView 21624.5.1.11.3. Each ID is a fresh
isolated readiness release and synthetic data copy. 113001–3 use the product
at c6b19903 with the breakdown probe, 113004–8 use 1368b8ff. Use the final
extractor for both. Each numeric json.gz is the check result, including
the session clocks in epoch ms. All run the candidate with 10A only alongside.

From cotoami_desktop/ui, choose an unused numeric ID and run

    sh src/test/js/readiness-release.sh "$id" prepare
    COTOAMI_VDOM_TIMELINE=1 COTOAMI_CHECK_TIMELINE=breakdown sh src/test/js/readiness-release.sh "$id" check
    clang -O2 src/test/native/timeline-footprint.c -o target/sample
    target/sample "$check_pid" "$webcontent_pid" --inspect >target/native.csv

Compile before launch and start sampling immediately on launch. Identify
the unique WebContent attributed to that check host before opening Inspector.
Keep the original PID. The sampler checks attribution throughout. For
113001–3 and 113005–6 pass the session value and decompressed native CSV
(trim to started through settled) to timeline-soak.py with --plain80.
The untrimmed CSV includes later Inspector activity for 113001–2.
Plain JSON reports bytes. VM CSV is system-wide vm_stat counters (~1 Hz,
16 KiB pages), only on 113003/5/6. No induced system pressure.

After settled, capture vmmap -summary and footprint -p for that WebContent.
native.csv preserves vmmap physical footprint and WebKit Malloc zone columns
through fragmentation bytes, then footprint dirty/reclaimable WebKit malloc,
dirty JS JIT generated code and dirty owned unmapped graphics in tool units.
These are overlapping views. Largest fall is the maximum decrease between
adjacent resident samples within the session, paired with footprint change
in decimal MB. System deltas cover the session, near fall uses samples
within 2.5 s either side. Blank means unavailable.

On 113001/2 only, attach Web Inspector after native measurements. Record
JavaScript & Events and Memory for about four seconds, marking twice with
Mark memory. Export. Repeat with JavaScript Allocations enabled. Capture
native summaries again (-after). For each export run

    python3 src/test/js/timeline-breakdown.py recording.json target/native.csv

Add --snapshots for the second export. Keep only the resulting -mem and
-heap summaries. Sizes are bytes, deltaMs pairs nearest native samples.
Snapshot shallow size excludes native backing and is not retained size.

113004 uses memory, compared with 112013 from ac1eb032. count.csv sums
app, ui and library per action before median and nearest-rank p95.
113007 uses display with COTOAMI_DISPLAY_REPEAT=1 and timeline-display.sh,
then timeline-paint.py --onset --check-front. display.csv groups onset rows
by size/action. 113008 uses commits, excluding 20 warmups per group,
checking matching revisions. p5.csv uses nearest-rank p95, times in ms.
webkit.json is the separate timeline-webkit.sh baseline probe.
