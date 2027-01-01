"""Count only expected synthetic posts, without exporting IDs or paths."""
import sqlite3
import sys
from collections import Counter
from pathlib import Path

root = Path("../../cotoami_node/target/desktop-webview-v1").resolve()
assert sys.argv[1].isdigit()

def rows(name):
    uri = (root / name / "cotoami.db").as_uri() + "?mode=ro"
    with sqlite3.connect(uri, uri=True) as db:
        assert db.execute("pragma integrity_check").fetchone() == ("ok",)
        return dict(db.execute("select uuid,content from cotos"))

original = rows("baseline")
after = rows("check-" + sys.argv[1])
assert all(after[k] == v for k, v in original.items())
new = Counter(v for k, v in after.items() if k not in original)
for modifier in ("ctrlKey", "metaKey"):
    for delay in (0, 500):
        count = new[f"Confirmed {modifier} {delay} 日本語"]
        print("confirmed", modifier, delay, count)
        assert count == 1
    print("unintended", modifier, new[f"IME test {modifier}に"])
print("total new rows", sum(new.values()))
assert sum(new.values()) == 4
