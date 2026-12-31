"""Watch a new diagnostic session without copying unrelated log contents."""
import json
import sys
import time
from pathlib import Path

kind, marker, expected = sys.argv[1:]
assert kind in ("replay", "checks", "writes")
logs = Path.home() / "Library/Logs" / ("app.cotoami.webview" + kind) / "render-metrics"
start = Path(marker).stat().st_mtime
seen = set()
deadline = time.monotonic() + 900
while time.monotonic() < deadline:
    for path in sorted(logs.glob("run-*.json"), key=lambda p: p.stat().st_mtime):
        if path in seen or path.stat().st_mtime < start:
            continue
        block = json.loads(path.read_text())
        seen.add(path)
        if kind == "replay":
            if not block.get("run") or block.get("short"):
                continue
            print(block["run"], block.get("size"), block.get("phase"), flush=True)
            if block.get("error"):
                sys.exit("replay error")
            if block.get("complete"):
                sys.exit(0)
        elif block.get("batch") == expected:
            print(expected, block.get("index"), flush=True)
            if block.get("error"):
                sys.exit("fixture error")
            if kind == "checks" or block.get("index") == 17:
                sys.exit(0)
    time.sleep(3)
sys.exit("no completion block")
