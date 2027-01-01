from pathlib import Path
from runpy import run_path
import unittest

growth = run_path(str(Path(__file__).with_name("timeline-zone.py")))["growth"]


class Zone(unittest.TestCase):
    def test_excludes_idle_and_counts_only_increases(self):
        session = dict(profile=False, actions=140, exits=[dict(size=n, time=4200) for n in [20, 200]*10],
                       started=990, ended=4200)
        rows = [dict(startMs=t*1000, endMs=t*1000+100, count=n, allocated=f"{n}.0M")
                for t, n in enumerate([1, 90, 100, 80, 82, 500])]
        self.assertEqual(growth(session, rows),
                         dict(visits=20, samples=4, elapsedMs=3100, maxSampleMs=100, countIncreases=12,
                              increasesMiB=12, discountedMiB=11.6))
        with self.assertRaises(ValueError):
            growth(session, rows[:2]+rows[3:])
        with self.assertRaises(ValueError):
            growth(session, rows, 13)
        session["exits"][13]["time"] = 3200
        self.assertEqual(growth(session, rows, 14)["increasesMiB"], 10)
        rows[1]["allocated"] = "1.0G"
        with self.assertRaises(ValueError):
            growth(session, rows)
