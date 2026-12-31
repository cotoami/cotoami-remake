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

## DOM and events

Attribute strings use HTML names (className maps to class), including
data-* and aria-*. Disabled uses presence. Missing attributes are removed.
CSS uses individual property names. Only missing owned declarations are
removed, so unrelated styles survive. Reserve style, value and checked
for their own fields. The two live properties compare against the DOM
after children, including select options. Dropping control resets once
to empty string or false, then leaves user edits alone. An authoritative
stale model can overwrite pre-edit text. Do not adopt this policy for
asynchronous editors without resolving draft ownership and composition.

One binding per element and event stores the exact JS function and swaps
the Scala callback. Use native event targets, propagation and cancellation.
Dispatch casts stay at the adapter boundary where the element is known.
Removing a handler unregisters it. Replacement and unmount recursively
release descendants even when detaching just one outer element.
The shared Timeline adapter uses controlled query input with synchronous
echo and keyed reset. React retains defaultValue.

WebKit and jsdom both dropped focus on insertBefore of a focused group
while retaining selection 1..3. Rotate intervening nodes ahead of that
range instead. This can move extra siblings once per list but avoids
imperative refocus and its side effects.
