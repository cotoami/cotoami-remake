"""Summarize only the marked region of Node --trace-gc-nvp output."""
import json
import re
import sys

prefix, measured = sys.stdin.read().split("BEGIN\n")
region, tail = measured.split("BOUNDARY\n")
boundary, _ = tail.split("END\n")


def events(log):
    for line in log.splitlines():
        fields = dict(re.findall(r"(\w+)=([^ ]+)", line))
        if "gc" in fields:
            yield dict(kind=fields["gc"], pauseMs=float(fields["pause"]),
                       before=int(fields["total_size_before"]),
                       after=int(fields["total_size_after"]),
                       allocated=int(fields["allocated"]))


start = list(events(prefix))[-1]
natural = list(events(region))
final, = events(boundary)
if not natural or start["kind"] != "mc" or final["kind"] != "mc":
    raise ValueError("incomplete GC trace")
# During incremental marking, allocated occasionally repeats the entire
# before size. Keep the raw counter but calculate inter-GC growth directly.
growth = [curr["before"] - prev["after"]
          for prev, curr in zip([start] + natural, natural + [final])]
print(json.dumps(dict(events=natural, initial=start, boundary=final,
                      growthBytes=sum(growth))))
