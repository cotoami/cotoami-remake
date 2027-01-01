"""Extract P5 or edit-cycle timings and shallow snapshot sizes from a local Web Inspector export."""
import argparse
import json


def summarize(recording, *, no_snapshots=False, edits=False):
    scenario = "Edit cycle" if edits else "P5"
    bounds = [scenario + " begin", scenario + " end"]
    markers = [m for m in recording["markers"] if m.get("details") in bounds]
    if [m["details"] for m in markers] != bounds or recording["discontinuities"]:
        raise ValueError("expected a single uninterrupted recording")
    start, end = (m["time"] for m in markers)
    if end <= start:
        raise ValueError("reversed markers")
    if no_snapshots and "timeline-record-type-heap-allocations" in recording["instrumentTypes"]:
        raise ValueError("disable JavaScript Allocations for this comparison")
    events, samples, heaps = [], [], []
    code_blocks = []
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
            if edits:
                # Keep JSC code storage separate from application data.
                names = heap["nodeClassNames"]
                code_blocks.append({
                    name: sum(nodes[i+1] for i in range(0, len(nodes), 4)
                              if nodes[i] not in previous and names[nodes[i+2]] == name)
                    for name in ("FunctionCodeBlock", "UnlinkedFunctionCodeBlock")
                } if previous else None)
            heaps.append([row["timestamp"] - start, len(ids), sum(nodes[1::4]), added])
            previous = ids
    if no_snapshots:
        if heaps or not events or len(samples) < 2:
            raise ValueError("expected GC and memory samples without snapshots")
    elif not events or not samples or len(heaps) < 2:
        raise ValueError("enable JavaScript & Events, Memory and JavaScript Allocations")
    # A collection interval can overlap JS execution. Never sum it as a pause.
    frames = [r["startTime"] - start for r in recording["records"]
              if r.get("eventType") == "animation-frame-fired"]
    overlaps = sum(any(t < frame < t + ms / 1000 for frame in frames)
                   for t, _, ms in events)
    result = dict(seconds=end-start, gc=events, gcWithAnimationFrame=overlaps,
                  js=samples, snapshots=heaps)
    if no_snapshots:
        # Bounding rAF callbacks describe scheduling gaps, not GC pauses.
        frames = sorted(f for f in frames if 0 <= f <= end - start)
        if len(frames) < (200 if edits else 440):
            raise ValueError("missing frame callbacks")
        result["frameGaps"] = [
            [a, (b - a) * 1000, any(t < b and t + ms / 1000 > a for t, _, ms in events)]
            for a, b in zip(frames, frames[1:])
        ]
    ticks = sorted(m["time"] - start for m in recording["markers"]
                   if m.get("details") == "Timeline tick" and start <= m["time"] <= end)
    if ticks:
        if not no_snapshots or len(ticks) < 100:
            raise ValueError("incomplete timer run or snapshots enabled")
        # Bound only the uninterrupted portion inside each reported event.
        # No callback does not imply GC blocked JavaScript.
        longest = []
        for t, _, ms in events:
            finish = t + ms / 1000
            cuts = [t, *(x for x in ticks if t < x < finish), finish]
            longest.append(max(b-a for a, b in zip(cuts, cuts[1:])) * 1000)
        result["ticks"] = ticks
        result["maxUninterruptedMs"] = longest
    if code_blocks:
        result["newCodeBlocks"] = code_blocks
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("file")
    parser.add_argument("--no-snapshots", action="store_true")
    parser.add_argument("--edits", action="store_true")
    args = parser.parse_args()
    with open(args.file) as source:
        print(json.dumps(summarize(json.load(source)["recording"],
                                   no_snapshots=args.no_snapshots, edits=args.edits), indent=2))
