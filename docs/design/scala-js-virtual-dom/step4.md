# Step 4 — Element controllers

The stable token is a Kind[I,E]. Widget code calls kind.bind(input)(enqueue).
A description is shareable. Only a mounted occurrence owns a Live instance.
The private erased update checks token identity before recovering I and E.
One handler changes before each update. Disposal can still send to that
handler synchronously. A retained sender becomes silent afterwards.

For replacement by tag or key, release children, controller and native
listeners in that order before detaching the subtree. Sibling removals
run in old order within a list. Other branches may already have changed.
Changing just the kind ends the old binding before patching that host,
even before diffing its children. This retains focus and independent
child resources. The old owner must undo its private writes. Replacing
the host instead would also destroy retained children.

After placement, visit in final left-to-right postorder. For AB the trace
is 1m1, 2m1, 3m1. For BA it is 2u2, 1u2, 3u2. Replacing B and appending D
gives 2d reading BA then 1u3 and 3u3 reading CAD. The test FIFO consumes
these after transition, render, subscription and command work. Recursive
same-root commits throw. Exceptions propagate without rollback. Discard
a failed root after best-effort cleanup. Real queue shutdown is Step 8.
