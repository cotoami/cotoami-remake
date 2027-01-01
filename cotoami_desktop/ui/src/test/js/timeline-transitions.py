"""Compare resident drops and footprint steps in the same Desktop WebContent."""
import csv
import json
import sys
from runpy import run_path
from pathlib import Path

report = run_path(str(Path(__file__).with_name("timeline-soak.py")))["report"]


def transitions(rows, exits):
    events = []
    for before, after in zip(rows, rows[1:]):
        t, footprint, resident = after
        duration = t - before[0]
        if not 0 < duration <= 500:
            raise ValueError("invalid native sample interval")
        fall, rise = before[2] - resident, footprint - before[1]
        if min(fall, rise) < 100_000_000:
            continue
        visit = next((i+1 for i, x in enumerate(exits) if x["time"] >= t), None)
        events.append(dict(timeMs=t, intervalMs=duration, residentFall=fall,
                           footprintRise=rise, visit=visit))
    return events


def largest_drop(rows):
    # A compression burst may span several native samples. Select by
    # resident loss alone, even if footprint went in the same direction.
    best = None
    start = 0
    for i, (t, footprint, resident) in enumerate(rows):
        while rows[start][0] < t - 1000:
            start += 1
        for when, previous, rss in rows[start:i]:
            if best is None or rss - resident > best["residentFall"]:
                best = dict(timeMs=t, intervalMs=t-when, residentFall=rss-resident,
                            footprintRise=footprint-previous)
    return best


def analyze(session, native):
    rows = [(int(r["timeMs"]), int(r["footprint"]), int(r["resident"])) for r in native
            if session["started"] <= int(r["timeMs"]) <= session["settled"]]
    summary = report(session, [(t, f) for t, f, _ in rows], 40, plain=True)
    summary["transitions"] = transitions(rows, session["exits"])
    summary["largestDrop"] = largest_drop(rows)
    return summary


if __name__ == "__main__":
    with open(sys.argv[1]) as s, open(sys.argv[2]) as f:
        print(json.dumps(analyze(json.load(s), csv.DictReader(f)), indent=2))
