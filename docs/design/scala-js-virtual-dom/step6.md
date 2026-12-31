# Step 6 — Browser interactions

Started clean at bc0884c0 after c773345c. macOS 26.7.1 (25G241).
Physical Japanese input unavailable. J1, J2, J3, J4, J5, J6 and J7
are each unverified across the original fields in [the protocol](webview-checks.md).
No input source, candidate UI, native update trigger or persistence observation.
No Desktop data touched. The React baseline still includes unintended synthetic
J7 submissions and D4's lost 350 px offset.

## Input contract

The Step 3 replay restores abcd over 仮. A repair after this write cannot
recover browser composition. Omit value for the entire editor lifetime.
Keep ordinary controlled fields unchanged. Application owns accepted text,
revision and visit (including a new visit on explicit reset). The element
owns live text, composition, the highest offered edit and the Enter fence.

| Stimulus | Immediate effect | Delivery |
| --- | --- | --- |
| Browser input | Preserve live value, offer increasing revision | Accept newer revision for current visit |
| Parent/local commit | No write for same visit, even with pending input | A matching ack retires pending work |
| Composition | Fence shortcuts, ignore pre-edit, invalidate choices | End compares live text to last offer, duplicate final input is inert |
| Cancel back to original | No edit | No search |
| Blur | Drop fence and abandon unfinished pre-edit | Flush accepted draft |
| Reset or external replacement | New visit cancels old work, restore even if model text repeats | Ignore prior visit |

Text alone cannot distinguish an A to B to A request or a reset to A while B
is pending. Offers are synchronous, delivery is explicit, neither implies paint.
