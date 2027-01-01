"""Validate and archive one isolated VITE_P7_BURSTS Desktop launch."""
import csv
import gzip
import json
import math
import re
import runpy
import sys
from pathlib import Path

summarize = runpy.run_path(str(Path(__file__).with_name("replay-report.py")))["summarize"]


def validate(block, count):
    samples = block["samples"]
    size = block["size"]
    if len(samples) != count * 21:
        raise ValueError("Expected 20 inputs and one publication per burst")
    previous = 0
    for i, row in enumerate(samples):
        sync = i % 21 == 20
        if (row["action"] != ("sync" if sync else "input") or row["status"] != "ok"
                or row["source"] != "synthetic-input" or row["editor"] != "flow"
                or row["loaded"] != size):
            raise ValueError(f"Unexpected event at {size} rows, sample {i + 1}")
        if sync:
            if (row["mounted"] != size or row["revision"] <= previous
                    or row["committedRevision"] != row["revision"]
                    or row["durationMs"] != row["commitMs"]
                    or not math.isclose(row["debounceMs"], row["startMs"] - samples[i-1]["startMs"],
                                        rel_tol=0, abs_tol=1e-8)):
                raise ValueError(f"Unmatched publication at {size} rows, sample {i + 1}")
            previous = row["revision"]
    return samples[20::21]


def archive(folder, out):
    blocks = []
    for path in folder.glob("run-*.json"):
        data = path.read_bytes()
        if re.search(rb"/Users/|/private/|file://|sqlite|@example", data, re.I):
            raise ValueError("Unexpected fixture content")
        blocks.append(json.loads(data))
    if (len({b["run"] for b in blocks}) != 1 or len(blocks) != 7
            or sum(bool(b.get("complete")) for b in blocks) != 1
            or any(b.get("error") or b.get("short") for b in blocks)):
        raise ValueError("Expected one complete isolated run")
    results = []
    for size in (20, 200):
        for phase, count in (("warmup-bursts", 10), ("measure-bursts", 100)):
            block, = [b for b in blocks if b.get("phase") == phase and b["size"] == size]
            rows = validate(block, count)
        delays = sorted(r["debounceMs"] for r in rows)
        results.append(dict(size=size, **summarize(rows),
                            debounce_p95_ms=delays[math.ceil(.95 * count)-1],
                            article_total=sum(r["articles"] for r in rows),
                            markdown_total=sum(r["markdown"] for r in rows)))
    out.mkdir(parents=True)
    with (out / "report.csv").open("w") as f:
        writer = csv.DictWriter(f, fieldnames=results[0], lineterminator="\n")
        writer.writeheader()
        writer.writerows(results)
    for b in blocks:
        name = "complete" if b.get("complete") else f'{b["size"]}-{b["phase"]}'
        data = json.dumps(b, separators=(",", ":")).encode()
        (out / (name + ".json.gz")).write_bytes(gzip.compress(data, mtime=0))


if __name__ == "__main__":
    archive(*map(Path, sys.argv[1:]))
