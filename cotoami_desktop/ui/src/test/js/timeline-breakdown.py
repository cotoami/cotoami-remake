"""Correlate a delayed Inspector recording with the same WebContent's native samples."""
import argparse
from bisect import bisect_left
import csv
import json
from statistics import median


def heap_summary(raw):
    heap = json.loads(raw)
    nodes = heap["nodes"]
    if heap["version"] != 3 or heap["type"] != "Inspector" or len(nodes) % 4:
        raise ValueError("unsupported heap format")
    names = heap["nodeClassNames"]
    code = sum(nodes[i+1] for i in range(0, len(nodes), 4)
               if names[nodes[i+2]] in ("FunctionCodeBlock", "UnlinkedFunctionCodeBlock"))
    return dict(nodes=len(nodes)//4, shallow=sum(nodes[1::4]), code=code)


def summarize(recording, native, snapshots=False):
    # Web Inspector can append the second recording to the first export.
    # Use only the last contiguous segment, including its own clock marks.
    gaps = recording["discontinuities"]
    if gaps and not snapshots:
        raise ValueError("discontinuous recording")
    start = gaps[-1]["endTime"] if gaps else recording.get("startTime", 0)
    offsets = [int(m["details"].split()[1]) - m["time"] * 1000
               for m in recording["markers"]
               if m["time"] >= start and m.get("type") == "timestamp" and m.get("details", "").startswith("Footprint ")]
    if not offsets or max(offsets) - min(offsets) > 10:
        raise ValueError("missing or inconsistent clock markers")
    offset = median(offsets)
    times = [r["timeMs"] for r in native]
    if len(times) < 2 or any(b <= a for a, b in zip(times, times[1:])):
        raise ValueError("invalid native clock")

    def pair(t):
        ms = round(t * 1000 + offset)
        i = bisect_left(times, ms)
        nearest = min((j for j in (i-1, i) if 0 <= j < len(times)), key=lambda j: abs(times[j]-ms))
        if abs(times[nearest]-ms) > 250:
            raise ValueError("missing concurrent native sample")
        return dict(timeMs=ms, deltaMs=times[nearest]-ms, footprint=native[nearest]["footprint"])

    memory, heaps, gc = [], [], []
    for r in recording["records"]:
        if r.get("timestamp", r.get("startTime", -1)) < start:
            continue
        if r["type"] == "timeline-record-type-memory":
            categories = {c["type"]: c["size"] for c in r["categories"]}
            if set(categories) != {"javascript", "jit", "images", "layers", "page", "other"}:
                raise ValueError("unexpected memory categories")
            memory.append(dict(**pair(r["timestamp"]), **categories))
        elif r["type"] == "timeline-record-type-heap-allocations":
            heaps.append(dict(**pair(r["timestamp"]), **heap_summary(r["snapshotStringData"])))
        elif r.get("eventType") == "garbage-collected":
            gc.append(dict(**pair(r["startTime"]), kind=r["details"]["type"],
                           durationMs=(r["endTime"]-r["startTime"])*1000))
    if len(memory) < 4 or bool(heaps) != snapshots:
        raise ValueError("check recording length and JavaScript Allocations setting")
    return dict(markers=len(offsets), clockSpreadMs=max(offsets)-min(offsets),
                memory=memory, heaps=heaps, gc=gc)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("recording")
    parser.add_argument("native")
    parser.add_argument("--snapshots", action="store_true")
    args = parser.parse_args()
    with open(args.native) as source:
        native = [{k: int(v) for k, v in row.items()} for row in csv.DictReader(source)]
    with open(args.recording) as source:
        print(json.dumps(summarize(json.load(source)["recording"], native, args.snapshots), indent=2))
