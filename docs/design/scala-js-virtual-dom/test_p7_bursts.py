import runpy
import unittest
from pathlib import Path

validate = runpy.run_path(str(Path(__file__).with_name("p7-bursts.py")))["validate"]


class Publications(unittest.TestCase):
    def setUp(self):
        event = dict(status="ok", editor="flow", source="synthetic-input", loaded=20)
        samples = []
        for revision in (1, 2):
            samples.extend(dict(event, action="input", startMs=i*100) for i in range(20))
            samples.append(dict(event, action="sync", startMs=2200, debounceMs=300,
                                mounted=20, revision=revision, committedRevision=revision,
                                durationMs=7, commitMs=7))
        self.block = dict(size=20, samples=samples)

    def test_final_publications(self):
        self.assertEqual([r["revision"] for r in validate(self.block, 2)], [1, 2])

    def test_wrong_commit_or_reused_revision(self):
        for revision in (1, 2):
            self.block["samples"][-1].update(revision=revision, committedRevision=1)
            with self.assertRaises(ValueError):
                validate(self.block, 2)

    def test_early_publication(self):
        rows = self.block["samples"]
        rows[19], rows[20] = rows[20], rows[19]
        with self.assertRaises(ValueError):
            validate(self.block, 2)

    def test_missing_input(self):
        self.block["samples"].pop(0)
        with self.assertRaises(ValueError):
            validate(self.block, 2)

    def test_timer_roundoff_only(self):
        row = self.block["samples"][-1]
        row["debounceMs"] += 1e-10
        validate(self.block, 2)
        row["debounceMs"] += 1
        with self.assertRaises(ValueError):
            validate(self.block, 2)
