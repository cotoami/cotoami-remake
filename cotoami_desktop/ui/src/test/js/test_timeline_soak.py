from pathlib import Path
from runpy import run_path
import unittest

report = run_path(str(Path(__file__).with_name("timeline-soak.py")))["report"]


class Soak(unittest.TestCase):
    def test_plain_excludes_idle_and_rejects_instrumentation(self):
        exits = [dict(size=n, left=i*2000, time=i*2000+1000)
                 for i, n in enumerate([20, 200]*40)]
        session = dict(exits=exits, profile=False, runs=[], actions=560,
                       started=0, ended=160000, idleEnd=175000, settled=235000)
        samples = [(t, t) for t in range(0, 235001, 100)]
        result = report(session, samples, 40, plain=True)
        self.assertEqual(result["blocks"][-1], 149500)
        self.assertEqual(result["peak"], 160000)
        self.assertEqual(result["idle75"], 234500)
        for change in (dict(actions=559), dict(profile=True), dict(visits=[])):
            with self.assertRaises(ValueError):
                report({**session, **change}, samples, 40, plain=True)

    def test_age_and_sample_windows(self):
        exits, visits, actions = [], [], []
        for i, size in enumerate([20, 200] * 20):
            exits.append(dict(size=size, left=i*2000, time=i*2000+1000,
                              dom=dict(viewport=[0], article=[0, i], button=[], list=[]),
                              counts=dict(app=1, ui=2, library=3)))
            visits.append(dict(viewport=[i+1, 1, i], Model=[2, 1, 1], Repository=[3, 0, 3]))
            for action in ["select", "clear"] * 2 + ["edit"] * 3:
                actions.append(dict(action=action, size=size))
        session = dict(visits=visits, exits=exits, runs=actions, idleEnd=82000, settled=90000)
        samples = [(t, t) for t in range(0, 90001, 100)]
        data = report(session, samples)
        last = data["exits"][-1]
        self.assertEqual((last["footprint"], last["liveVisits"], last["oldestAge"]), (78500, 2, 39))
        self.assertEqual(data["tails"], dict(idleEnd=81500, settled=89500))
        with self.assertRaises(ValueError):
            report(session, samples[:-10])
        with self.assertRaisesRegex(ValueError, "incomplete visit pairs"):
            report(session, samples, pairs=40)
        actions.pop()
        with self.assertRaises(ValueError):
            report(session, samples)


if __name__ == "__main__":
    unittest.main()
