"""Validate the isolated replay and retain only synthetic editor measurements."""
import csv
import gzip
import json
import math
from pathlib import Path
import sys
from statistics import median

identifier, output = sys.argv[1:]
assert identifier.isdigit()
folder = Path.home() / "Library/Logs" / ("app.cotoami.webviewreplay" + identifier) / "render-metrics"
blocks = [json.loads(file.read_text()) for file in folder.glob("run-*.json")]
assert len({b["run"] for b in blocks}) == 1 and any(b.get("complete") for b in blocks)
assert not any(b.get("error") for b in blocks)
measure = sorted((b for b in blocks if b.get("phase") == "measure-typing"), key=lambda b: b["size"])
assert [b["size"] for b in measure] == [20, 200, 1000]
out = Path(output)
out.mkdir(parents=True, exist_ok=False)
writer = csv.writer(sys.stdout, lineterminator="\n")
writer.writerow(["rows", "p6_burst", "p6_single", "p7_burst", "p7_single"])
details = []
for block in measure:
    assert all(row["status"] == "ok" for row in block["samples"])
    data = json.dumps(block, separators=(",", ":")).encode()
    assert not any(s in data for s in [b"/Users/", b"/private/", b"file://"])
    (out / f'{block["size"]}.json.gz').write_bytes(gzip.compress(data, mtime=0))
    times = []
    for action, burst in [("input", 100), ("sync", 5)]:
        rows = [r for r in block["samples"] if r["action"] == action]
        assert len(rows) == burst + 95
        if action == "sync":
            assert all(r["revision"] == r["committedRevision"] for r in rows)
        for group in [rows[:burst], rows[burst:]]:
            durations = sorted(r["durationMs"] for r in group)
            rank = math.ceil(.95 * len(group)) - 1
            times.append(round(durations[rank], 2))
            details.append([
                block["size"], action, len(group), round(median(durations), 2), times[-1],
                sum(r["missedFrames"] for r in group) if all("missedFrames" in r for r in group) else "",
                sum(r.get("articles", 0) for r in group),
                sum(r.get("markdown", 0) for r in group),
                round(sorted(r["debounceMs"] for r in group)[rank], 2) if action == "sync" else ""
            ])
    writer.writerow([block["size"], *times])
with (out / "details.csv").open("w") as f:
    table = csv.writer(f, lineterminator="\n")
    table.writerow(["rows", "action", "n", "median_ms", "p95_ms", "missed_frames",
                    "articles", "markdown", "debounce_p95_ms"])
    table.writerows(details)
