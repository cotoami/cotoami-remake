from pathlib import Path
from runpy import run_path
import unittest

module = run_path(str(Path(__file__).with_name("timeline-transitions.py")))
transitions = module["transitions"]


class Transitions(unittest.TestCase):
    def test_opposite_movement_and_visit_boundary(self):
        rows = [(0, 0, 500_000_000), (100, 100_000_000, 400_000_000),
                (200, 200_000_000, 400_000_000), (300, 0, 300_000_000),
                (400, 120_000_000, 150_000_000)]
        events = transitions(rows, [{"time": 100}])
        self.assertEqual([e["visit"] for e in events], [1, None])
        self.assertEqual(events[1]["residentFall"], 150_000_000)

    def test_one_second_drop_can_span_samples(self):
        rows = [(0, 30, 100), (500, 10, 80), (1000, 20, 50), (1500, 25, 40)]
        self.assertEqual(module["largest_drop"](rows),
                         dict(timeMs=1000, intervalMs=1000, residentFall=50, footprintRise=-10))

    def test_do_not_bridge_sampling_gaps(self):
        with self.assertRaises(ValueError):
            transitions([(0, 0, 500_000_000), (900, 200_000_000, 0)], [])
