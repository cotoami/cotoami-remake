# Timeline memory and cleanup on macOS

Desktop release, macOS 26.7.1 on Apple Silicon, WKWebView 21624.5.1.11.3.
All runs use 10A. React and candidate below refer to the Timeline list.
10B, other 10C candidates and the draft replay were off. Numeric json.gz
files contain the dedicated check results. No raw heap, native memory map,
address, pid, unrelated application or system log is needed.

| IDs | Mode | List |
|---|---|---|
|114001, 114002|breakdown with minute samples|React, before|
|114003, 114004|exits|React, before|
|114005, 114006|breakdown|before, React|
|114007, 114008|inspect-cycles|React (article inspected), before|
|114009, 114015|inspect-cycles|after, React (header inspected)|
|114010, 114011|exits with 170 s of zone sampling|React, after|
|114012, 114017|breakdown|after, React|
|114013, 114014|display, commits|after|
|114016|exits|after|
|114018, 114019|exits with 230 s of zone sampling|after, React|

Before uses 1368b8ff product code and after uses e94d63c5. 114001–8 precede
the change. Use the same probe sources on both products when repeating.
The React list was unchanged. Check for the literal posts motion-list in
the built JS to confirm selection. Run from cotoami_desktop/ui, using
unused IDs with the dedicated desktop-webview-v1 synthetic baseline.

    sh src/test/js/readiness-release.sh "$id" prepare
    COTOAMI_CHECK_TIMELINE="$mode" sh src/test/js/readiness-release.sh "$id" check

For the candidate add COTOAMI_VDOM_TIMELINE=1. Leave PATH override unset.
For **display** use COTOAMI_DISPLAY_REPEAT=1, timeline-display.sh and
timeline-paint.py --onset --check-front. See display.csv and 114013-onset.csv.
For **commits** discard 20 warmups per group, require matching revisions
for each action and use nearest-rank p95 (p5.csv). All timings are ms.

## Footprint

Use the dedicated check host and its unique attributed WebContent as in
the [previous comparison](../../../1368b8ff/10D/desktop/README.md). Start
timeline-footprint.c --inspect sampling at launch, without attaching
Inspector. Record system vm_stat counters once a second. Save only epoch
seconds and the four counters in the VM CSV. Run vmmap -summary and
footprint -p on that same PID after settled. For the first two runs only,
also take a zone sample every 60 iterations. Do not create memory pressure.
Extract results.session.value as session.json, decompress the native CSV
and run

    python3 src/test/js/timeline-transitions.py session.json native.csv

The summary reports bytes, visit numbers starting at 1 and epoch ms. It
joins the original plain80 workload to native samples. The strict test
requires a resident fall and footprint rise of at least 100 MB each in
one sample. The exploratory largest drop uses any two samples up to 1 s
apart and selects solely by resident loss. comparison.csv uses decimal MB
for native counters. changeMB is the concurrent footprint change. VM deltas
are machine-wide within started..settled and within 3 s either side of
the end of that drop. Dirty and reclaimable WebKit malloc use footprint
display units. The last three columns use the vmmap WebKit Malloc zone.
113-series source CSVs live in the previous comparison. Blanks mean missing.

## Exit probes

**exits** tracks zero-based visits with WeakRef, without constructor hooks.
detached is sampled after navigation and 600 ms of settling. survivors
follows 1 s later. idle follows the last visit and 75 s of idle time.
Only then is allocation pressure added, followed by afterPressure and
a further 15 s before final. Edges describe direct fields, a two-field
instance link or DOM containment, never an exhaustive root search.
A dereference can keep a wrapper alive for the rest of the current job.

For the separate high-overhead zone comparison start at launch. The first
pair used the same 1 Hz vmmap command and CSV format before adding process
name checks to the sampler. Use 170 seconds and 14 visits for that pair.

    python3 src/test/js/timeline-zone.py --sample "$host" "$web" 230 >zone.csv
    python3 src/test/js/timeline-zone.py session.json zone.csv 20

Only samples entirely within started..last selected exit are counted.
Positive changes in outstanding count and MiB are added separately.
discountedMiB allows 0.1 MiB at each endpoint for display rounding.
Neither measure covers turnover between samples or represents JS allocation.

## Web Inspector

**inspect-cycles** opens a fresh 200-row list. Inspect the top heading
outside the list, select body, then Timelines. Only 114007 inspected the
first article before body. Enable JavaScript & Events and Memory. Record
Start edits through Start exits, stop and export. Add JavaScript Allocations
and record Start exits through Exits complete. Stop, export separately and
restore Inspector settings. Use

    python3 src/test/js/timeline-inspector.py edit.json --edits --no-snapshots
    python3 src/test/js/timeline-retainers.py heap.json

The first output (-gc) limits timings to 20 edit cycles. Timer marks are
JS execution witnesses, not pauses. The second (-paths) checks shortest
incoming paths to marked elements, host fibers and instances. Visit 0 has
200 rows and visits 1 and 2 have 20. The independent positive control
must be visible before release. All exports stayed local. Only derived
timings, check results and graph summaries are included here.
