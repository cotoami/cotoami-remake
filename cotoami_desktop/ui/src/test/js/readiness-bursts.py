"""Report only the five P6 typing bursts for each release size."""
import csv
import gzip
import json
import math
import sys
from pathlib import Path

out = csv.writer(sys.stdout, lineterminator="\n")
out.writerow(["rows", "burst", "n", "input_proxy_p95_ms", "intervals", "over_50", "fraction"])
blocks = [json.loads(gzip.decompress(path.read_bytes())) for path in Path(sys.argv[1]).glob("*.json.gz")]
for block in sorted((b for b in blocks if b.get("phase") == "measure-typing"), key=lambda b:b["size"]):
    rows = [s for s in block["samples"] if s["action"] == "input"]
    assert len(rows) == 195
    for i in range(5):
        burst = rows[20*i:20*(i+1)]
        assert all(s["status"] == "ok" for s in burst)
        intervals = [dt for s in burst for dt in s["frameIntervalsMs"]]
        long = sum(dt > 50 for dt in intervals)
        times = sorted(s["durationMs"] for s in burst)
        out.writerow([block["size"], i+1, len(times), round(times[math.ceil(.95*len(times))-1], 2),
                      len(intervals), long, long/len(intervals) if intervals else "NA"])
