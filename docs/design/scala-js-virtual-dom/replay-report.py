"""Summarize one Desktop replay. Pass the directory of JSON files and UTC run ID."""
import argparse
import csv
import json
import math
import statistics
import sys
from collections import defaultdict
from pathlib import Path


def groups(block):
    phase = block["phase"]
    size = block["size"]
    batches = defaultdict(list)
    for sample in block["samples"]:
        action = sample["action"]
        if action == "page":
            action = f'page-{sample["before"]}'
        batches[action].append(sample)
    if phase == "measure-typing":
        # Five 20-character bursts followed by 95 whole-draft replacements.
        if len(batches["input"]) != 195 or len(batches["sync"]) != 100:
            raise ValueError(f"unexpected draft events at {size}, set {block['set']}")
        batches["input"] = batches["input"][:100]
        sync = batches.pop("sync")
        batches["burst-sync"] = sync[:5]
        batches["replacement-sync"] = sync[5:]
    elif phase == "measure":
        expected = {"select": 200, "deselect": 200, "open": 100, "close": 100, "noop": 100}
        if {k: len(v) for k, v in batches.items()} != expected:
            raise ValueError(f"unexpected operations at {size}, set {block['set']}")
    elif phase == "load":
        first = {20: 20, 200: 20, 1000: 200}[size]
        if [row["before"] for row in block["samples"]] != list(range(first, size, 20)):
            raise ValueError(f"unexpected pagination at {size}")
    return batches


def summarize(rows):
    good = [s for s in rows if s["status"] == "ok"]
    times = sorted(s["durationMs"] for s in good)
    n = len(times)

    def median(field):
        values = [s[field] for s in good if field in s]
        return round(statistics.median(values), 2) if values else ""

    return {
        "n": n,
        "excluded": len(rows) - n,
        "median_ms": median("durationMs"),
        "p95_ms": round(times[math.ceil(.95 * n) - 1], 2) if n else "",
        "max_ms": round(max(times), 2) if n else "",
        "update_ms": median("updateMs"),
        "view_ms": median("viewMs"),
        "commit_ms": median("commitMs"),
        "debounce_ms": median("debounceMs"),
        "requests": median("requests"),
        "commits": median("commits"),
        "articles": median("articles"),
        "markdown": median("markdown"),
        "missed_total": sum(s["missedFrames"] for s in good)
        if n and all("missedFrames" in s for s in good) else "",
        "long_frames": sum(dt > 50 for s in good for dt in s.get("frameIntervalsMs", []))
        if n and all("frameIntervalsMs" in s for s in good) else "",
    }


def report(directory, run, sets=3):
    results = []
    seen = set()
    complete = False
    for path in directory.glob("run-*.json"):
        block = json.loads(path.read_text())
        if block.get("run") != run:
            continue
        if block.get("error") or block.get("short"):
            raise ValueError(f"excluded run {path.name}: {block.get('error') or 'smoke test'}")
        if block.get("complete"):
            complete = True
            continue
        phase = block["phase"]
        if phase not in ("load", "measure", "measure-typing"):
            continue
        size = block["size"]
        index = 0 if phase == "load" else block["set"]
        key = size, index, phase
        if key in seen:
            raise ValueError(f"duplicate block {key}")
        seen.add(key)
        for action, rows in groups(block).items():
            for s in rows:
                if s["status"] != "ok":
                    continue
                expected = size if phase != "load" else s["before"] + 20
                if s["loaded"] != expected or s.get("mounted", expected) != expected:
                    raise ValueError(f"unexpected size in {path.name} at {s['index']}")
            results.append(dict(size=size, trial_set=index, action=action,
                                frame_ms=round(block["frameMs"], 2),
                                **summarize(rows), source=path.name))
    if not results:
        raise ValueError("no samples for this run")
    expected = {(size, 0, "load") for size in (20, 200, 1000)}
    expected.update((size, index, phase) for size in (20, 200, 1000)
                    for index in range(1, sets + 1) for phase in ("measure", "measure-typing"))
    if not complete or seen != expected:
        print("Incomplete replay. Treat results as exploratory.", file=sys.stderr)
    return sorted(results, key=lambda r: (r["size"], r["trial_set"], r["action"]))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("run")
    parser.add_argument("--sets", type=int, choices=(1, 3), default=3)
    args = parser.parse_args()
    data = report(args.directory, args.run, args.sets)
    writer = csv.DictWriter(sys.stdout, fieldnames=data[0].keys(), lineterminator="\n")
    writer.writeheader()
    writer.writerows(data)
