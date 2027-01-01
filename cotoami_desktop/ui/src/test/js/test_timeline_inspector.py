"""Marker bounds and GC classification for the Desktop Inspector reader."""
from pathlib import Path
from runpy import run_path
import unittest
import json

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
        timed = dict(run, markers=run["markers"] + [
            dict(details="Timeline tick", time=i/2) for i in range(900)])
        self.assertEqual(summarize(timed, no_snapshots=True)["maxUninterruptedMs"], [500])
        edits = dict(run, markers=[dict(details="Edit cycle begin", time=2),
                                   dict(details="Edit cycle end", time=442)])
        self.assertEqual(summarize(edits, no_snapshots=True, edits=True), result)
        with self.assertRaises(ValueError):
            summarize(edits, no_snapshots=True)
        snapshots = [
            dict(type="timeline-record-type-heap-allocations", timestamp=t,
                 snapshotStringData=json.dumps(dict(version=3, type="Inspector",
                     nodeClassNames=["FunctionCodeBlock", "Object"], nodes=nodes)))
            for t, nodes in [(1, [1, 20, 0, 0]), (444, [1, 20, 0, 0, 2, 15, 0, 0, 3, 9, 1, 0])]]
        heap = summarize(dict(edits, records=records+snapshots), edits=True)
        self.assertEqual(heap["snapshots"][1][-1], 24)
        self.assertEqual(heap["newCodeBlocks"], [None, dict(FunctionCodeBlock=15, UnlinkedFunctionCodeBlock=0)])
        run["instrumentTypes"].append("timeline-record-type-heap-allocations")
        with self.assertRaises(ValueError):
            summarize(run, no_snapshots=True)


if __name__ == "__main__":
    unittest.main()
