# Step 3 — standalone eager renderer

Root takes exclusive ownership and clears the host on construction.
Unmount releases the output and is idempotent. A later render starts fresh.
Use one root per host and leave managed children under its control.
Immutable descriptions contain no mounted resources. Each occurrence gets
its own mounted record with inclusive endpoints and mounted children.
Empty uses one comment so None keeps a positional slot. Sequences flatten
into siblings. Groups cost two comments but need no wrapper, even at size zero.
Adjacent text stays separate. Ordinary Scala functions build the entire view.

## Reuse

The mount-only version failed the mixed-list identity check. Match by
sibling key or the same absolute unkeyed slot, then require the same kind
and HTML tag. Development builds reject duplicate keys before any writes.
Unique keys are a caller invariant in optimized builds. Remove unmatched
entries before positioning the suffix right to left. This avoids moving
survivors after deletion. Skip adjacent ranges. Expected linear sibling
work and temporary space with a hash index, plus field comparisons and
the actual DOM nodes traversed in moved ranges (nested moves can revisit
descendants). Recursion uses stack proportional to depth. A longest
increasing subsequence could reduce moves for some rotations but adds
complexity without application measurements.
