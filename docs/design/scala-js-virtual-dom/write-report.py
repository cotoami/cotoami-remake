"""Verify disposable Desktop copies and report independent samples."""
import argparse
import csv
import json
import sqlite3
import sys
from pathlib import Path


def contents(folder):
    uri = folder.joinpath("cotoami.db").as_uri() + "?mode=ro"
    with sqlite3.connect(uri, uri=True) as db:
        if db.execute("pragma integrity_check").fetchone() != ("ok",):
            raise ValueError(f"integrity check failed in {folder}")
        return {uid: (scope, text) for uid, scope, text in
                db.execute("select uuid,posted_in_id,content from cotos")}


def report(logs, root, latency=False):
    sizes = (20, 200) if latency else (20, 200, 1000)
    launches = 80 if latency else 18
    original = contents(root.parent / "baseline")
    post, = [uid for uid, (_, text) in original.items() if (text or "").startswith("Post 1000 ")]
    scope, body = original[post]
    seen = set()
    for path in sorted(logs.glob("run-*.json"), key=lambda f: f.stat().st_mtime):
        data = json.loads(path.read_text())
        if data.get("batch") != root.name:
            continue
        index = data["index"]
        size, action = data["size"], data["action"]
        if index in seen or data.get("error") or (not latency and not data.get("frameMs")):
            raise ValueError(f"{path.name}: {data.get('error') or 'duplicate or uncalibrated'}")
        seen.add(index)
        if data.get("latency", False) != latency:
            raise ValueError(f"{path.name}: wrong protocol")
        if size != sizes[index // 2 % len(sizes)] or action != ("edit", "prepend")[index % 2]:
            raise ValueError(f"{path.name}: wrong session")
        rows = contents(root / str(index))
        expected = original.copy()
        if action == "edit":
            expected[post] = (scope, body + " updated")
        else:
            new_id, = rows.keys() - original.keys()
            expected[new_id] = (scope, "Desktop performance probe")
        if rows != expected:
            raise ValueError(f"{path.name}: unexpected persisted identity, scope or text")
        samples = data["samples"]
        if any(s["status"] != "ok" for s in samples) or samples[-1]["action"] != action:
            raise ValueError(f"{path.name}: failed operation")
        pages = [s for s in samples if s["action"] == "page"]
        if [s["before"] for s in pages] != list(range(20, size, 20)):
            raise ValueError(f"{path.name}: unexpected page sequence")
        for s in pages + [samples[-1]]:
            after = s["before"] + (20 if s["action"] == "page" else int(action == "prepend"))
            if s["loaded"] != after or s["mounted"] != after:
                raise ValueError(f"{path.name}: unexpected timeline size")
            yield [index, path.name, s["action"], s["before"], round(s["durationMs"], 2),
                   s["articles"], s["markdown"], s["requests"], s["commits"], "", "", ""]
        if action == "edit" and not latency:
            edits = [s for s in samples if s["action"] == "input"]
            if len(edits) != 101:
                raise ValueError(f"{path.name}: unexpected input count")
            for burst in range(5):
                intervals = [dt for e in edits[20 * burst:20 * burst + 20] for dt in e["frameIntervalsMs"]]
                long = sum(dt > 50 for dt in intervals)
                yield [index, path.name, f"burst-{burst + 1}", size, "", "", "", "", "",
                       len(intervals), long, round(long / len(intervals), 5)]
    if seen != set(range(launches)):
        raise ValueError(f"incomplete batch ({len(seen)}/{launches})")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("logs", type=Path)
    parser.add_argument("root", type=Path)
    parser.add_argument("--latency", action="store_true")
    args = parser.parse_args()
    result = list(report(args.logs, args.root.resolve(), args.latency))
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow("index source action size proxy_ms articles markdown requests commits frames over50 fraction".split())
    writer.writerows(result)
