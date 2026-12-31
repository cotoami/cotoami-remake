# Step 5 work order — Local presentation state and update ordering

Execute **Step 5 only** in the cotoami-remake checkout. Design, implement,
test, document and commit the changes locally on `scala-js-virtual-dom`.
Keep the single migration PR. Do not push or start Step 6.

## Start here

1. Check the working tree and recent commits. Step 4 ended clean at
   `f1d031af`. Preserve subsequent work, including this plan.
2. Read the [overall design](../scala-js-virtual-dom.md), especially
   component-specific UI state, the candidate API, event handlers, runtime
   ordering, references, listeners, Context and steps 5–8. Read the
   [Step 4 record](step4.md), [Step 3 record](step3.md),
   [Step 2 decisions](step2.md), [Step 1 record](step1.md),
   [React baseline](react-baseline.md), [WebView checks](webview-checks.md)
   and [performance protocol](performance-checks.md).
3. Inspect the implementations and tests below. Briefly explain the
   proposed alternatives, trade-offs and implementation order in Japanese,
   then proceed autonomously. Use Japanese for user communications and
   English for code comments, documentation and verification records.
4. Create `docs/design/scala-js-virtual-dom/step5.md` as the execution
   record. Keep this plan separate. Record decisions, rejected alternatives,
   traces, commands, limitations and open questions as work progresses.
   Revise the overall design where evidence warrants it.

Work directly in `cotoami_desktop/ui`. Keep all migration artifacts in
this repository. Do not inspect, modify, synchronize with or depend on
`../scalafui`. Porting shared changes there is separate work.

## Goal and boundaries

Decide whether a mounted state node earns its cost for declarative,
per-occurrence presentation changes. Compare browser behavior, an enclosing
Scala model and a small `localState` prototype on the same interactions.
Demonstrate how local transitions could share application ordering without
making the renderer responsible for application updates. A documented
decision to narrow or reject the API is a valid result after the trials.

- Preserve the independent eager renderer. No React, fui or application
  imports in `marubinotto.vdom`. Keep the queue driver, examples and
  removable React host in tests. Preserve existing root callers.
- **Leave production fui Program and Runtime unchanged through Step 7.**
  Keep shared decisions, persistence and service requests in application
  transitions, one-off application work in Cmd and streams in Sub.
  Controllers own DOM resources and gestures. Local transitions are pure
  functions of presentation state. No render capability in controllers.
- No Hook slots, effect watchers, dependency arrays, Context registry,
  public lifecycle callbacks, general scheduler, batching or lazy reuse.
  Do not migrate production widgets, change EditorCoto, add dependencies
  for convenience or repeat the full Desktop benchmarks.
- Defer editor/IME and broader layout experiments to Step 6, the actual
  Timeline comparison and skipped parents to Step 7, runtime integration
  and shutdown guarantees to Step 8.
- Treat API sketches as hypotheses. Start each capability with a concrete
  interaction and failing test. Prefer small, passing local commits.

## Source map

Paths below are relative to [Desktop UI](../../../cotoami_desktop/ui).
Scala package paths start under `src/main/scala` or `src/test/scala`.

| Purpose | Inspect |
| --- | --- |
| Renderer | `marubinotto/vdom/{VNode,Root,Controller}.scala`, especially Mounted, validate, reconcile, patch, move, dispose, detach, hasControllers, resolve, finish and the commit guard |
| Existing checks | `marubinotto/vdom/{Environment,RootSpec,EditSpec,ControllerSpec,PartsSpec,VDomTimelineSpec,BrowserProbe}.scala` |
| Step 4 examples and adapter | `marubinotto/examples/{Widgets,WidgetProbe}.scala`, `marubinotto/react/{Bridge,BridgeSpec,BridgeProbe,ReactSpec,ReactTimelineSpec}.scala` |
| Queue contracts | `marubinotto/fui/{Program,Runtime,Cmd,Sub}.scala` and RuntimeSpec, especially dispatch, offer, model storage, render, subscription and command ordering, failure and termination |
| Disclosure | `cotoami/subparts/PartsCoto.scala`, especially sectionCotoContent and CollapsibleContent, and callers in Timeline and pins |
| Viewer | `marubinotto/components/ImageViewer.scala`, zoomable, dialog, fit, pan, zoom and labels, `assets/css/components/_ImageViewer.scss` |
| Diagrams | `marubinotto/components/{Markdown,MermaidDiagram}.scala`, `marubinotto/libs/mermaid/{Mermaid,MermaidRenderer}.scala`, DOMPurify and `assets/css/components/_MermaidDiagram.scss` |
| Browser and build | `src/test/js/{widget-probe.sh,webview-checks.js}`, `src/test/swift/BrowserProbe.swift`, `build.sbt`, `package.json` and Vite configuration |

## Evidence to preserve

Step 4 passed 161 Scala tests in 29 suites, 16 JavaScript tests, the
normal build and optimized standalone and React-hosted WKWebView probes.

- Mounted occurrences own resources. Keys match siblings, unkeyed nodes
  match absolute slots, then kinds must agree. Groups use two anchors.
  Moving a focused range directly lost focus in WebKit. Rotating intervening
  siblings preserved focus and selection 1..3.
- Render is synchronous and same-root reentry throws. After DOM writes,
  resolve parts, then mount/update in final left-to-right postorder.
  Dispose descendants before parents while attached. Synchronous final
  events survive disposal. Late senders become silent. Changing only a
  controller kind retains the element and independent children.
- Parts belong to the nearest enclosing controller. Its own host can be
  a part of an outer scope. A retained resolver sees replacements before
  update and is invalidated after disposal. Watch identity guards delayed
  callbacks even when the controller survives.
- Root resets `hasControllers` and discovers controllers during a complete
  eager patch. Two O(n) passes run only when needed. A local commit cannot
  infer whole-root coverage from the visited branch. A new state node must
  also participate in validation, range movement, recursive cleanup and
  the next root diff.
- Bridge renders after each React commit and cleans up on lifetime changes.
  Step 4's FIFO consumed notifications after simulated application work.
  It did not serialize two kinds of work or prove real runtime ordering.
  Both browser probes observed drag size 90 and final offsets 91/17/91.

## Implementation sequence

### 1. Establish the CollapsibleContent alternatives

Render the same Coto in a timeline and pins, twice in one list and in
independent roots. Exercise the summary and toggle button inside a clickable
row. Keep row selection independent. Check keyboard activation, accessible
names and expanded state. Preserve the initial `opened` choice only on
fresh mounts. Record the existing React distinction between constructing
the details argument and actually mounting its children.

Try native `details`/`summary` and a small enclosing model with pure
transitions first. Give the model explicit occurrence identity and cleanup
on removal. Show why Coto ID alone is insufficient. Use a counted details
builder, a controller with a live registration and a diagram request.
Compare initial collapse, open, unrelated parent edit, move, close and
reopen. Count hidden mounted descendants and active work. Check whether
native toggles survive a parent patch and whether hiding releases resources.
Keep browser defaults where they meet the interaction.

Write the same expectations for the candidate node. Delay building details
until needed. Compare caller code, identity bookkeeping, cleanup, testing
and work performed. Do not assume every widget needs the same owner.

### 2. Specify mounted state and subtree reconciliation

Prototype a typed, stable kind and a by-name pure initializer. For example,
a private disclosure kind could accept `opened` and a view receiving the
current Boolean and a submitter for `Boolean => Boolean`. Explain why
erasure, a key or a fresh closure cannot establish type compatibility.
Keep casts private and checked. Store state and the current view on the
mounted occurrence. Give queued work a lifetime distinct from the key.

| Situation | Required observation |
| --- | --- |
| Shared description at two sites | Initialize once per occurrence. Toggling one leaves the other unchanged. |
| Compatible parent patch | Preserve state and replace the view closure. The next local step sees current content, labels, permissions and event destination. |
| Keyed move or unkeyed slot change | Follow Step 3 identity rules. Retained targets move with their host or range. Test focus and selection. |
| Nested or conditional boundaries | Inner updates leave outer state intact. Removing the inner branch ends its lifetime. Reopening initializes it afresh. |
| Same slot with incompatible kinds | Reset safely even with the same key and different state types. Reject stale submitters. |
| Empty, text, element and group output | Replace the current range without touching adjacent siblings. A later root patch diffs the latest local output. |
| Teardown, repeated unmount and root reuse | Drop outstanding transitions for dead mounts. Never revive one by reusing its key or description. |

Choose a range representation and document anchor cost. Test duplicate keys
inside locally generated output under the existing validation policy.
Define equal-state behavior and distinguish it from refreshing parent
inputs. Count initializations, transition evaluations, view builds, DOM
writes and disposal separately. Check that retained submitters do not
keep obsolete view closures or detached subtrees alive unnecessarily.

### 3. Prove shared dispatch ordering

Build one test-owned FIFO with typed application messages and opaque
mounted transitions. Drive it explicitly. Enqueue at the call site,
evaluate transitions against the latest state at delivery and check
liveness before evaluation. No recursive draining during handlers, React
flush, reconciliation or controller callbacks. Keep application Msg
unchanged. Trace enqueue, dequeue, model/state change, view, DOM commit,
controller events, subscription reconciliation and command initiation.

- Submit local then application work and the reverse from one handler.
  Make outcomes observably different. Two rapid toggles must compose.
- Move the target or refresh its inputs before delivery. Replace it with
  the same key, collapse its ancestor or remove the React host before
  delivery. Verify moved targets use current inputs and dead ones do
  no work. Repeat with pending inner and outer transitions in both orders.
- Enqueue multiple messages from mount, update and disposal during both
  step types. Finish the current step before consuming new entries.
  Preserve accepted outgoing application messages exactly once even
  after removal. Drop late callbacks and dead local work independently.
- Local commits must not rebuild the application view, render React,
  reconcile subscriptions or run application commands. Follow the real
  Runtime's order for simulated application steps, including unchanged
  models. Distinguish command initiation from asynchronous completion.
- Test a throwing transition, a failed commit, recursive entry and pending
  work at teardown. Record failure reporting, cleanup and queue policy.
  Avoid a rollback framework. Separate fixture guarantees from Step 8.

Keep synchronous preventDefault and stopPropagation in native delivery.
Compare typed handlers, prebuilt messages and local actions on the toggle,
a nested button and a conditional key press. Document trade-offs without
introducing a second event system or migrating SelectCotonoma.

### 4. Refresh affected controllers and references

Put a state boundary inside a retained controller, across a group and
above a nested controller using the same part identifiers. Keep a sibling
outside the boundary and a second root. Use the Step 4 ScrollArea fixture
or an equivalent counted viewport. Exercise these changes locally and
repeat each with a following root render.

- Add the first controller to a previously controller-free tree. Remove
  the last one, then add it back. Keep a controller in another branch
  while removing the last one inside the local subtree.
- Add, replace, move and remove an optional part. Resolve the entire
  affected scope, including unchanged siblings. Reject duplicates across
  the boundary. Preserve nested isolation and final reads during teardown.
- Verify old listeners and observers disconnect before using a replacement.
  Deliver stale callbacks deliberately. Check current handlers, final DOM
  order, form values and child-before-parent updates. Include a retained
  ancestor whose measurement depends on changed descendants.
- Trace exactly which controllers update and why. Unrelated siblings must
  retain identity and registrations without replaying lifecycle work.
  Verify an unchanged scroll request leaves manual scrolling alone and a
  live drag survives a local sibling change.

Compare a correctness-first scope rebuild with narrower invalidation.
Record ancestor lookup, map rebuilding, traversal and allocation costs.
A wider read pass may be justified. Distinguish it from rebuilding views,
writing DOM or invoking unrelated controllers. Preserve the ordinary
controller-free path. Leave skipped-parent integration to Step 7.

### 5. Exercise ImageViewer and MermaidDiagram through the removable host

Use real React commits, callback-only changes, host key changes, conditional
removal and remount. Verify a local change is visible before any subsequent
React render and survives the next compatible commit. Keep the examples
small enough to run independently where practical.

**ImageViewer.** Compare enclosing-model selection, a native dialog per
preview and local expansion. Use two previews and a deterministic local
image. Open via keyboard or click, move focus into the dialog, close by
button and native cancel, and restore focus to the correct connected
opener. Remove the opener while open and define a safe fallback. Change
source while open, reopen and verify fit, pan and zoom reset as intended.
Keep high-frequency gesture data with the controller. Check late image
loads, observer cleanup and repeated close notifications.

**MermaidDiagram.** Put several diagrams in one Markdown-like block,
including identical sources. Compare the existing source-dependent React
key with a stable occurrence and request generation. Define which choices
reset on source change. Preserve an open viewer across theme changes.
Exercise visibility, loading, failure, retry, preview/source, expansion
and copy/save feedback. Use test doubles for clipboard and file actions.
Keep application effects outside local transitions.

Control completion order with fakes. Change source A to B to A, switch
theme mid-render, collapse and reopen, remove and reuse a key. Deliver
old successes and failures before and after queueing a newer result.
Check both mount identity and request freshness at delivery. Shared
in-flight work must not couple independent presentation state. Disconnect
observers, cancel owned work where possible and ignore obsolete results.

Exercise the existing Mermaid rendering path in WKWebView where feasible.
Preserve validation, strict configuration, sanitization, serialized theme
initialization and cache behavior. Distinguish temporary drawing hosts
from declarative image previews. Give any imperative writer exclusive
ownership of an empty host's descendants and verify cleanup on failure
and removal. Do not add general raw HTML support or expose arbitrary
asynchronous effects through the state API.

## Verification and evidence

Use serial ScalaTest with jsdom. Restore globals, patched prototypes,
observers, fakes and roots on failure. Keep Steps 3 and 4 tests intact.
Add a deterministic edit trace or a seeded model-based test interleaving
root renders, local transitions, moves, replacements and stale delivery.
Compare with an independent expectation keyed by occurrence lifetime.
Report active resources after repeated teardown.

From `cotoami_desktop/ui` with diagnostic flags unset, run focused suites
during development and the following before completion:

```sh
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
```

Use fresh sbt processes when changing source sets. Record any retries.
Check the tracked `dist/.gitignore` before and after Vite and preserve
prior work. Keep the ordinary bundle separate from optimized probes.

1. Replay the [Step 3 optimized probe](step3.md#optimized-standalone-probe)
   and [Step 4 probes](step4.md#verification). Extend them or add dedicated
   fullLinkJS entries reaching local state and the shared queue. Include
   fixture sources explicitly. Keep a React-free run. Record exact commands.
2. Run attached, sized WKWebView cases for disclosure, focus and selection
   across moves, viewer close and restoration, diagram source/theme races
   and late completion after removal. Wait for actual signals with bounded
   timeouts. Separate standalone, bridged, simulated and physical evidence.
   Use a disposable Desktop fixture only for a concrete unanswered question.
3. Compare the three disclosure alternatives on identical actions. Record
   builds, nodes, active observers, diagram starts, controller updates,
   queue entries and mutation records separately from browser layout.
   Preserve the Step 3 three-span counts of 0 unchanged, 1 prepend, 1 text
   edit, 1 deletion, 2 rotation and 4 reversal. Investigate regressions.
   Do not infer latency from jsdom or instrument production.
4. Record unverified browser behavior and blockers explicitly. Native
   Japanese IME J1–J7 on original React remain the highest-priority manual
   follow-up. Leave D4 and synthetic J7 outside this change.

## Completion checklist and report

- [ ] Compare native, enclosing-model and local ownership. Decide per
      example whether to retain, narrow or reject the proposed API.
- [ ] Verify typed identity, fresh closures, nested state, moves, local
      range replacement, subsequent root patches and stale target rejection.
- [ ] Trace both queue orders, rapid transitions, controller dispatch,
      errors and teardown. Verify zero application work on local steps.
- [ ] Refresh affected ancestor scopes and controllers, preserve unrelated
      siblings and demonstrate balanced cleanup across repeated lifetimes.
- [ ] Exercise disclosure, viewer and diagrams through the removable host.
      Record real WebView results and distinguish simulated completions.
- [ ] Run existing and new suites, normal build and optimized probes.
      Document commands, costs, rejected alternatives and open questions
      for Steps 6–8 in the separate Step 5 record.
- [ ] Review the diff, commits and working tree. Preserve unrelated work.
      Confirm production Program, Runtime and React paths remain unchanged.

Report in Japanese with the ownership decision, API and lifetime rules,
queue and commit traces, example outcomes, verification results, remaining
risks, document paths and local commits. Identify any unmet requirement
explicitly. Stop after Step 5. Do not push.
