# Step 3 — standalone eager renderer

Root takes exclusive ownership and clears the host on construction.
Unmount releases the output and is idempotent. A later render starts fresh.
Use one root per host and leave managed children under its control.
Immutable descriptions contain no mounted resources. Each occurrence gets
its own mounted record with inclusive endpoints and mounted children.
Empty uses one comment so None keeps a positional slot. Sequences flatten
into siblings. Groups cost two comments but need no wrapper, even at size zero.
Adjacent text stays separate. Ordinary Scala functions build the entire view.
