"""Extract the paired selection timings from two WebView check logs."""
import argparse
import csv
import json
import math
import sys
from pathlib import Path


def report(path, instrumented):
    data = json.loads(path.read_text())
    if data["instrumented"] is not instrumented:
        raise ValueError(f"wrong build: {path}")
    results = data["results"]
    for key in ("compare", "scale"):
        if not results[key].get("ok"):
            raise ValueError(f"{path}: {key} failed")
    for size in (20, 200, 1000):
        times = (results["compare"]["value"] if size == 20
                 else results["scale"]["value"][str(size)])
        if len(times) != 200 or not all(math.isfinite(t) and t > 0 for t in times):
            raise ValueError(f"{path}: invalid samples at {size}")
        for i, elapsed in enumerate(times):
            yield [path.name, data["batch"], int(instrumented), size, i // 2 + 1,
                   ("select", "clear")[i % 2], round(elapsed, 3)]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("control", type=Path)
    parser.add_argument("recorder", type=Path)
    args = parser.parse_args()
    rows = list(report(args.control, False)) + list(report(args.recorder, True))
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow("source batch instrumented size pair action proxy_ms".split())
    writer.writerows(rows)
