"""Observed increases in WebKit Malloc balances, not a JS allocation counter."""
import csv
import ctypes
import json
import re
import subprocess
import sys
import time


def sample(host, web, seconds):
    # Use only the unique WebContent attributed to the dedicated fixture.
    responsible = ctypes.CDLL(None).responsibility_get_pid_responsible_for_pid

    def command(pid):
        return subprocess.check_output(["ps", "-p", str(pid), "-o", "comm="], text=True).strip()

    if (min(host, web, seconds) <= 0 or
            not re.search(r"/Readiness Checks [0-9]+[.]app/Contents/MacOS/Cotoami$", command(host)) or
            not command(web).endswith("/com.apple.WebKit.WebContent")):
        raise ValueError("expected dedicated check host and WebContent")

    def clock():
        return time.time_ns() // 1_000_000

    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow(["startMs", "endMs", "count", "allocated"])
    start = clock()
    for i in range(seconds):
        time.sleep(max(0, (start + i*1000 - clock())/1000))
        if responsible(web) != host:
            raise ValueError("lost WebContent")
        begin = clock()
        lines = subprocess.check_output(["vmmap", "-summary", str(web)], text=True).splitlines()
        end = clock()
        zone, = (line.split() for line in lines if line.startswith("WebKit Malloc_"))
        out.writerow([begin, end, zone[6], zone[7]])
        sys.stdout.flush()


def growth(session, samples, visits=20):
    if (session["profile"] or session["actions"] != 140 or
            [e["size"] for e in session["exits"]] != [20, 200] * 10):
        raise ValueError("expected 20 unprofiled visits")
    if visits < 2 or visits > 20 or visits % 2:
        raise ValueError("compare complete 20/200 pairs")
    stop = session["exits"][visits-1]["time"]
    rows = []
    for row in samples:
        start, end = int(row["startMs"]), int(row["endMs"])
        if not session["started"] <= start <= end <= stop:
            continue
        if rows and (start < rows[-1][1] or start - rows[-1][0] > 1500):
            raise ValueError("overlap or missing sample")
        if not re.fullmatch(r"[0-9]+[.][0-9]M", row["allocated"]):
            raise ValueError("expected tenths of MiB")
        rows.append((start, end, int(row["count"]), int(row["allocated"][:-1].replace(".", ""))))
    if (len(rows) < 2 or rows[0][0] - session["started"] > 1500
            or stop - rows[-1][1] > 1500):
        raise ValueError("incomplete window")

    def increases(index, margin=0):
        return sum(max(0, b[index] - a[index] - margin) for a, b in zip(rows, rows[1:]))

    # Allow one display unit on *both* endpoints. Frees within an interval,
    # reused allocator storage and allocations outside this zone are missed.
    return dict(visits=visits, samples=len(rows), elapsedMs=rows[-1][1] - rows[0][0],
                maxSampleMs=max(end-start for start, end, _, _ in rows),
                countIncreases=increases(2), increasesMiB=increases(3)/10,
                discountedMiB=increases(3, 2)/10)


if __name__ == "__main__":
    if sys.argv[1:2] == ["--sample"]:
        sample(*map(int, sys.argv[2:]))
    else:
        with open(sys.argv[1]) as s, open(sys.argv[2]) as f:
            print(json.dumps(growth(json.load(s), csv.DictReader(f), int(sys.argv[3])), indent=2))
