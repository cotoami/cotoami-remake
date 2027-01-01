"""Join post-exit WebContent footprint samples with weak visit IDs. Input: session value, sampler CSV."""
import csv
import json
import statistics
import sys


def report(session, samples, pairs=20, plain=False):
    exits = session["exits"]
    if [e["size"] for e in exits] != [20, 200] * pairs:
        raise ValueError("incomplete visit pairs")
    if plain:
        if (session["profile"] or session["runs"] or "visits" in session
                or session["actions"] != 7 * len(exits)):
            raise ValueError("expected complete uninstrumented workload")
        if not session["started"] <= exits[0]["left"] < exits[-1]["time"] <= session["ended"]:
            raise ValueError("invalid workload bounds")
        if session["idleEnd"] - session["ended"] < 14900 or session["settled"] - session["idleEnd"] < 59900:
            raise ValueError("incomplete idle windows")
    elif len(session["visits"]) != len(exits) or len(session["runs"]) != len(exits) * 7:
        raise ValueError("incomplete actions")
    if any(b[0] <= a[0] for a, b in zip(samples, samples[1:])):
        raise ValueError("non-monotonic footprint clock")

    def window(begin, end):
        values = [size for t, size in samples if begin <= t <= end]
        if len(values) < 5:
            raise ValueError("missing post-exit footprint samples")
        return int(statistics.median(values))

    if plain:
        workload = [size for t, size in samples if session["started"] <= t <= session["ended"]]
        footprints = [window(e["left"], e["time"]) for e in exits]
        blocks = [statistics.median(footprints[i:i+10]) for i in range(0, len(exits), 10)]
        return dict(exits=footprints, blocks=blocks, median=statistics.median(workload),
                    peak=max(workload), idle15=window(session["idleEnd"]-1000, session["idleEnd"]),
                    idle75=window(session["settled"]-1000, session["settled"]))

    rows = []
    for i, (exit_data, visit) in enumerate(zip(exits, session["visits"])):
        actions = session["runs"][7*i:7*i+7]
        if ([a["action"] for a in actions] != ["select", "clear"] * 2 + ["edit"] * 3
                or any(a["size"] != exit_data["size"] for a in actions)):
            raise ValueError("unexpected action sequence")
        counts = exit_data["counts"]
        if sum(counts[k] for k in ("app", "ui", "library")) <= 0:
            raise ValueError("no constructor counters")
        dom = exit_data["dom"]
        ids = set().union(*dom.values())
        if any(x < 0 or x > i for x in ids) or visit["viewport"][0] != i+1:
            raise ValueError("inconsistent weak visit IDs")
        rows.append(dict(visit=i, size=exit_data["size"],
                         footprint=window(exit_data["left"], exit_data["time"]),
                         constructors=sum(counts[k] for k in ("app", "ui", "library")),
                         liveVisits=len(ids), oldestAge=i-min(ids) if ids else None,
                         models=visit["Model"][1], repositories=visit["Repository"][1]))
    tails = {key: window(session[key]-1000, session[key]) for key in ("idleEnd", "settled")}
    return dict(exits=rows, tails=tails)


if __name__ == "__main__":
    with open(sys.argv[1]) as f:
        session = json.load(f)
    with open(sys.argv[2]) as f:
        samples = [(int(r["timeMs"]), int(r["footprint"])) for r in csv.DictReader(f)]
    if sys.argv[3:] not in ([], ["--soak80"], ["--plain80"]):
        raise ValueError("expected session.json samples.csv [--soak80|--plain80]")
    print(json.dumps(report(session, samples, 40 if sys.argv[3:] else 20, plain="--plain80" in sys.argv), indent=2))
