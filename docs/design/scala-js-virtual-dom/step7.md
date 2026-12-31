# Step 7 — Timeline slice

## Preflight and comparison contract

Clean scala-js-virtual-dom at b9b98b0e (plan after 0b482372).
Test-only. Keep React in Desktop. No runtime, storage or IO replay.
The viewport owns scroll. One bridge div outside .posts leaves the
.flow-entry descendant selectors and article > header intact. One root
per article would multiply layout effects and interpose a div inside
the measured section. Only the nested root writes .posts and its keyed
sections. Key and data-flip-id use post UUID, including unresolved posts.
React keeps waiting posts, sentinel, pagination, jump and length-driven
FLIP outside this experiment. No animation in measured cells.

Compare production articleRow to direct and bridged eager views.
Use fixed UTC row day, English, local node, synthetic numbered Markdown
(20/200/1000, separate from Desktop v1), shared objects except explicit
replacement. Force parent delivery. Select first, clear, unchanged,
replace first at equal timestamp, swap destination and change theme.
Require correct selection, resolved order, text and current messages.
Compare controls and content separately. Any stale output blocks switching.
Measure synchronous submission through commit, separate counts, then
check normal delivery. Material exploratory signal = at least 20% and
5 ms median difference across sets. Follow [protocol](performance-checks.md)
for native budgets and sampling. Sparse probes cannot establish budgets.

Initial diagnostic control in attached WebKit 21624.5.1.11.3:
mount, unchanged, first select, clear article/parse calls
20/20, 0/0, 20/0, 20/0. First port showed eight visible rows
against six. Added footer, room links, permissions, traversal and
location controls before collecting sets. Now six throughout.
Plan three rotated exploratory sets: 10+100 at 20, 2+8 at 200,
1+2 at 1000. No native budget inference. Separate observer passes.

The first jsdom run failed all three parent text checks because
Coto.abbreviate includes a trailing newline. Trim at the assertion only.
Six focused tests then passed. A production translation (ModalNodeIcon_inputImage)
initializes a React Fragment when resolving ordinary labels. The isolated
entry substitutes generated translations under target, making just this
unused member lazy and its abstract declaration a def (an abstract strict
val rejected a lazy override). The combined run uses unmodified translations.
