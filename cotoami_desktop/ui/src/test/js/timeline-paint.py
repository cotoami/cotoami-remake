"""Run in ui with the display ID and exported session value JSON."""
import bisect
import csv
import json
import mmap
from pathlib import Path
import struct
import sys

_, batch, export, *options = sys.argv
onset = "--onset" in options
if onset:
    options.remove("--onset")
if options not in ([], ["--check-front"]):
    raise ValueError("expected ID session.json [--check-front] [--onset]")
root = Path("target") / ("display-" + batch)
# Legacy streams used one fixed offset, so validate their end drift.
# New streams resample every frame and record the largest local step.
meta = list(map(float, (root / "meta").read_text().split()))
if len(meta) not in (5, 6):
    raise ValueError("invalid capture metadata")
width, height, count, calibrated, uncertainty = meta[:5]
data = json.loads(Path(export).read_text())
if (width, height) != (1534, 800) or (data["width"], data["height"]) != (width, height):
    raise ValueError("unexpected window geometry")
if not calibrated or abs(uncertainty) > 2 or len(data["runs"]) != (160 if data.get("repeat") else 84) or data["profile"]:
    raise ValueError("invalid calibration or incomplete session")
if data.get("repeat"):
    for size in (20, 200):
        for action in ("prepend", "edit", "open", "close", "select", "clear"):
            expected = 20 if action in ("prepend", "edit") else 10
            if sum(r["size"] == size and r["action"] == action for r in data["runs"]) != expected:
                raise ValueError("incomplete action group")
cols = int(width // 8)
stride = 8 + 4 * cols * int(height // 8)
with (root / "tiles").open("rb") as stream:
    frames = mmap.mmap(stream.fileno(), 0, access=mmap.ACCESS_READ)
times = [struct.unpack_from("d", frames, i * stride)[0] for i in range(int(count))]
if times != sorted(times) or len(frames) != stride * count:
    raise ValueError("invalid frame stream")


def tiles(i):
    return memoryview(frames)[i * stride + 8:(i + 1) * stride].cast("I")


def measure(run):
    start = run["time"]
    first = bisect.bisect_left(times, start)
    last = bisect.bisect_right(times, run["end"] - 30) - 1
    if not 0 < first <= last:
        raise ValueError("missing frames")
    before, target = tiles(first - 1), tiles(last)
    # Dotted selection border and dialog center for the fixed desktop fixture.
    action = run["action"]
    if action == "prepend" and options:
        samples = run.get("motion", [])
        if not samples or not all(row[2] for row in samples):
            raise ValueError("persisted post obscured during prepend")
    x, y, w, h = run["rect"]
    if action in ("select", "clear"):
        x, y, w, h = 304, 192, 496, 16
    elif action in ("open", "close"):
        x, y, w, h = 616, 336, 304, 120
    changed = [j * cols + i for j in range(int(y // 8), int((y + h) // 8))
               for i in range(int(x // 8), int((x + w) // 8))
               if before[j * cols + i] != target[j * cols + i]]
    if not changed:
        raise ValueError(run)
    changed_half = half = first_match = None
    for k in range(first, last + 1):
        frame = tiles(k)
        fraction = sum(frame[i] == target[i] for i in changed) / len(changed)
        elapsed = round(times[k] - start, 2)
        # Use only tiles whose final value differs from the pre-action one.
        # A single match can precede a legible result, especially during FLIP.
        if onset and first_match is None and fraction > 0:
            first_match = elapsed
        if changed_half is None and sum(frame[i] != before[i] for i in changed) * 2 >= len(changed):
            changed_half = elapsed
        if fraction >= .5 and half is None:
            half = elapsed
        if fraction >= .9:
            row = run["size"], action, len(changed), run["seen"] - start, changed_half, half, elapsed
            if onset:
                return (*row, first_match, k - first + 1)
            return row


rows = [measure(run) for run in data["runs"]]
out = csv.writer(sys.stdout, lineterminator="\n")
header = ["size", "action", "tiles", "domMs", "changedHalfMs", "halfMs", "visible90Ms"]
out.writerow(header + (["firstMatchMs", "capturedFrames"] if onset else []))
out.writerows(rows)
