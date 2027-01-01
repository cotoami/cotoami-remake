"""Exercise the Inspector path reader with sparse, out-of-order node IDs."""
from pathlib import Path
from runpy import run_path
import unittest

paths = run_path(str(Path(__file__).with_name("timeline-retainers.py")))["paths"]


class Retainers(unittest.TestCase):
    def test_cycles_and_marker_direction(self):
        heap = {
            "version": 3, "type": "Inspector",
            "nodeClassNames": ["root", "Window", "HTMLElement", "Object"],
            "nodes": [0, 0, 0, 0, 80, 8, 2, 0, 5, 8, 1, 0, 42, 8, 3, 0],
            "edgeTypes": ["Internal", "Property"],
            "edgeNames": ["timelinePositive", "timelineProbeControl", "cycle"],
            "edges": [0, 5, 0, 0, 5, 80, 1, 0, 80, 42, 1, 1, 42, 80, 1, 2],
        }
        result = paths(heap)["timelineProbeControl"]
        self.assertEqual(result["owner"], "HTMLElement")
        self.assertEqual(result["path"], [["root", "Internal"], ["Window", "timelinePositive"]])
        self.assertEqual(len(result["incoming"]), 2)
        heap["version"] = 4
        with self.assertRaises(ValueError):
            paths(heap)


if __name__ == "__main__":
    unittest.main()
