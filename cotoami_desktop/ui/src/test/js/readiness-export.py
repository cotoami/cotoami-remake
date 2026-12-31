"""Retain only the selected synthetic fixture blocks, never compiler logs."""
import gzip
import json
import re
import sys
from pathlib import Path

kind, run, directory = sys.argv[1:]
assert kind in ("replay", "checks", "writes")
logs = Path.home() / "Library/Logs" / ("app.cotoami.webview" + kind) / "render-metrics"
out = Path(directory)
out.mkdir()
selected = []
for path in sorted(logs.glob("run-*.json"), key=lambda p: p.stat().st_mtime):
    block = json.loads(path.read_text())
    if block.get("run" if kind == "replay" else "batch") != run:
        continue
    text = json.dumps(block, separators=(",", ":"))
    if re.search(r"/Users/|/private/|file://|sqlite|@example", text, re.I):
        raise ValueError("unexpected path or address in fixture trace")
    selected.append(block)
    with (out / (path.name + ".gz")).open("xb") as target:
        target.write(gzip.compress(text.encode(), mtime=0))
assert selected
print(kind, run, len(selected))
