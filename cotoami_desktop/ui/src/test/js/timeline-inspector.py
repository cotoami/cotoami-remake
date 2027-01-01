"""Extract only P5 timings and shallow snapshot sizes from a local Web Inspector export."""
import json
import sys


def summarize(recording):
    markers = [m for m in recording["markers"] if m.get("details") in ("P5 begin", "P5 end")]
    if [m["details"] for m in markers] != ["P5 begin", "P5 end"] or recording["discontinuities"]:
        raise ValueError("expected a single uninterrupted P5 recording")
    start, end = (m["time"] for m in markers)
    events, samples, heaps = [], [], []
    previous = set()
    for row in recording["records"]:
        if row.get("eventType") == "garbage-collected":
            begin, finish = row["startTime"], row["endTime"]
            if start <= begin <= finish <= end:
                kind = row["details"]["type"]
                if kind not in ("full", "partial"):
                    raise ValueError("unknown collection type")
                events.append([begin - start, kind, (finish - begin) * 1000])
        elif row["type"] == "timeline-record-type-memory":
            if start <= row["timestamp"] <= end:
                size = next(c["size"] for c in row["categories"] if c["type"] == "javascript")
                samples.append([row["timestamp"] - start, size])
        elif row["type"] == "timeline-record-type-heap-allocations":
            heap = json.loads(row["snapshotStringData"])
            nodes = heap["nodes"]
            if heap["version"] != 3 or heap["type"] != "Inspector" or len(nodes) % 4:
                raise ValueError("unknown snapshot format")
            # Inspector v3 stores id, shallow size, class index and flags.
            ids = set(nodes[::4])
            if len(ids) * 4 != len(nodes):
                raise ValueError("duplicate heap node")
            added = sum(nodes[i+1] for i in range(0, len(nodes), 4)
                        if nodes[i] not in previous) if previous else None
            heaps.append([row["timestamp"] - start, len(ids), sum(nodes[1::4]), added])
            previous = ids
    if not events or not samples or len(heaps) < 2:
        raise ValueError("enable JavaScript & Events, Memory and JavaScript Allocations")
    # A collection interval can overlap JS execution. Never sum it as a pause.
    frames = [r["startTime"] - start for r in recording["records"]
              if r.get("eventType") == "animation-frame-fired"]
    overlaps = sum(any(t < frame < t + ms / 1000 for frame in frames)
                   for t, _, ms in events)
    return dict(seconds=end-start, gc=events, gcWithAnimationFrame=overlaps,
                js=samples, snapshots=heaps)


if __name__ == "__main__":
    with open(sys.argv[1]) as source:
        print(json.dumps(summarize(json.load(source)["recording"]), indent=2))
