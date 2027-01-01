"""Marker bounds and GC classification for the Desktop Inspector reader."""
from pathlib import Path
from runpy import run_path
import unittest

summarize = run_path(str(Path(__file__).with_name("timeline-inspector.py")))["summarize"]


class Inspector(unittest.TestCase):
    def test_snapshot_free_window(self):
        records = [dict(type="script", eventType="animation-frame-fired", startTime=i)
                   for i in range(445)]
        records += [dict(type="timeline-record-type-memory", timestamp=i,
                         categories=[dict(type="javascript", size=100)]) for i in (1, 2, 3)]
        records += [dict(type="script", eventType="garbage-collected",
                         startTime=t, endTime=t+1.5, details=dict(type="partial"))
                    for t in (0, 3.25, 442)]
        run = dict(instrumentTypes=[], discontinuities=[], records=records,
                   markers=[dict(details="P5 begin", time=2), dict(details="P5 end", time=442)])
        result = summarize(run, no_snapshots=True)
        self.assertEqual(result["gc"], [[1.25, "partial", 1500]])
        self.assertEqual(result["gcWithAnimationFrame"], 1)
        self.assertEqual([g[0] for g in result["frameGaps"] if g[2]], [1, 2])
        self.assertEqual(result["js"], [[0, 100], [1, 100]])
        with self.assertRaises(ValueError):
            summarize(run)
        edits = dict(run, markers=[dict(details="Edit cycle begin", time=2),
                                   dict(details="Edit cycle end", time=442)])
        self.assertEqual(summarize(edits, no_snapshots=True, edits=True), result)
        with self.assertRaises(ValueError):
            summarize(edits, no_snapshots=True)
        run["instrumentTypes"].append("timeline-record-type-heap-allocations")
        with self.assertRaises(ValueError):
            summarize(run, no_snapshots=True)


if __name__ == "__main__":
    unittest.main()
