# Step 9F–9I

Clean scala-js-virtual-dom 6c9457e6 after 83d022b8. Historical d6d0a5df
runtime 200-row select/edit medians 14–15/13–15 ms eager, 4–5/4 nested.
First reproduce cleanup loss, then audit shutdown, freeze probes and
rotate attached runs before compatibility checks. Require connected
postorder, one attempt per acquisition, inert retained callbacks and
empty hosts before reuse. Preserve the first failure and attach subsequent
cleanup failures in encounter order. No retry or successful-tree copy.

Host registry → renderer → Root → occurrences → parts, live controllers,
event handlers and local cells. Browser listeners → runtime → program,
model, failure signal, queue, supervisor and timers. View callbacks →
inbox → dispatcher and queue until close. Local submits → target → cell
and enqueue until disposal. Check ownership separately from GC.

Measure event through render return or local completion, independently
verify DOM and next frame. Require exact IDs and final state. Separate
offer bounds, service, eager construction and inclusive patch. Rotate
three sets of 10+100 for bursts and Timeline, keep counts separate.
