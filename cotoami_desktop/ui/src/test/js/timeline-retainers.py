"""Find paths to outgoing visit markers in a dedicated WebKit Inspector v3 heap."""
from collections import defaultdict, deque
import json
import re
import sys


def paths(heap):
    if heap["type"] != "Inspector" or heap["version"] != 3:
        raise ValueError("expected Inspector v3")
    n, e = heap["nodes"], heap["edges"]
    classes = {n[i]: heap["nodeClassNames"][n[i+2]] for i in range(0, len(n), 4)}
    names = heap["edgeNames"]
    types = heap["edgeTypes"]
    parents = defaultdict(list)
    variables = defaultdict(list)
    markers = {}
    for i in range(0, len(e), 4):
        src, dst, kind, name = e[i:i+4]
        relation = types[kind]
        if relation in ("Property", "Variable"):
            relation = names[name]
            if types[kind] == "Variable":
                variables[src].append((dst, relation))
            elif re.fullmatch(r"timelineProbe(Control|(?:Article|Viewport|List|Button|Instance|Host|Owner)\d+)", relation):
                markers[relation] = src
        parents[dst].append((src, relation))

    def describe(node, relation):
        # Never export arbitrary property values, identifiers or heap strings.
        label = relation if re.fullmatch(r"[a-zA-Z_$][\w$]{0,45}", relation) else "other"
        name = "root" if node == 0 else classes[node]
        return [name if re.fullmatch(r"[a-zA-Z_$][\w$ ]{0,45}", name) else "other", label]

    def trace(target):
        queue = deque([target])
        route = {target: None}
        while queue:
            node = queue.popleft()
            if node == 0:
                break
            for parent, relation in parents[node]:
                if parent not in route:
                    route[parent] = node, relation
                    queue.append(parent)
        path = []
        captures = []
        node = 0
        while node in route and node != target:
            child, relation = route[node]
            if classes[node] == "JSLexicalEnvironment":
                # Sibling captures help match minified variables to the linked code.
                captures.append([describe(*pair) for pair in variables[node]])
            path.append(describe(node, relation))
            node = child
        return dict(owner=classes[target], incoming=[describe(*p) for p in parents[target]],
                    path=path, captures=captures)

    return {name: trace(node) for name, node in markers.items()}


if __name__ == "__main__":
    with open(sys.argv[1]) as file:
        recording = json.load(file)["recording"]
    start = next(m["time"] for m in recording["markers"] if m.get("details") == "Timeline detached")
    result = []
    for record in recording["records"]:
        if record["type"] == "timeline-record-type-heap-allocations":
            result.append(dict(seconds=record["timestamp"] - start,
                               markers=paths(json.loads(record["snapshotStringData"]))))
    if not any("timelineProbeControl" in x["markers"] for x in result):
        raise ValueError("no detached positive control in recording")
    print(json.dumps(result, indent=2))
