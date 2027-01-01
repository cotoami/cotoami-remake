import json
from pathlib import Path
from runpy import run_path
import unittest

summarize = run_path(str(Path(__file__).with_name("timeline-breakdown.py")))["summarize"]


class Breakdown(unittest.TestCase):
    def setUp(self):
        self.native = [dict(timeMs=10000 + i*100, footprint=200+i) for i in range(30)]
        self.recording = dict(discontinuities=[], markers=[
            dict(type="timestamp", details="Footprint 12000", time=4)],
            records=[dict(type="timeline-record-type-memory", timestamp=2.07+i/2,
                          categories=[dict(type=k, size=10) for k in
                                      ("javascript", "jit", "images", "layers", "page", "other")])
                     for i in range(4)])

    def test_nearest_sample_and_separate_heap(self):
        data = summarize(self.recording, self.native)
        self.assertEqual(data["memory"][0]["footprint"], 201)
        self.assertEqual(data["memory"][0]["deltaMs"], 30)
        heap = dict(type="Inspector", version=3, nodeClassNames=["FunctionCodeBlock", "Object"],
                    nodes=[1, 40, 0, 0, 2, 50, 1, 0])
        self.recording["records"].append(dict(type="timeline-record-type-heap-allocations",
                                              timestamp=3, snapshotStringData=json.dumps(heap)))
        with self.assertRaises(ValueError):
            summarize(self.recording, self.native)
        snapshot = summarize(self.recording, self.native, True)["heaps"][0]
        self.assertEqual((snapshot["shallow"], snapshot["code"]), (90, 40))

    def test_appended_snapshot_uses_only_the_last_segment(self):
        self.recording["discontinuities"].append(dict(startTime=1, endTime=2))
        self.recording["markers"].insert(0, dict(type="timestamp", details="Footprint 500", time=0))
        self.recording["records"].insert(0, dict(type="timeline-record-type-memory", timestamp=0))
        heap = dict(type="Inspector", version=3, nodeClassNames=["Object"], nodes=[1, 10, 0, 0])
        self.recording["records"].append(dict(type="timeline-record-type-heap-allocations",
                                              timestamp=3, snapshotStringData=json.dumps(heap)))
        with self.assertRaises(ValueError):
            summarize(self.recording, self.native)
        result = summarize(self.recording, self.native, snapshots=True)
        self.assertEqual(len(result["memory"]), 4)
        self.assertEqual(result["markers"], 1)

    def test_reject_mismatched_clocks_and_missing_samples(self):
        with self.assertRaises(ValueError):
            summarize(self.recording, self.native[:4])
        with self.assertRaises(ValueError):
            summarize(dict(self.recording, markers=[]), self.native)
        self.recording["markers"].append(dict(type="timestamp", details="Footprint 13500", time=5))
        with self.assertRaises(ValueError):
            summarize(self.recording, self.native)
