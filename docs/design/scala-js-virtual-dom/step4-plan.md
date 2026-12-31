# Step 4 work order — Controllers and typed DOM references

Execute **Step 4 only** in the cotoami-remake checkout. Design, implement,
test, document and commit the changes locally on `scala-js-virtual-dom`.
Keep the single migration PR. Do not push or start Step 5.

## Start here

1. Check the working tree and recent commits. Step 3 ended clean at
   `3970ec56`. Preserve subsequent work, including this plan.
2. Read the [overall design](../scala-js-virtual-dom.md), especially
   the fui boundary, controller ownership, effects, references, listeners,
   Context and steps 4–8. Read the [Step 3 record](step3.md),
   [Step 2 decisions](step2.md), [Step 1 record](step1.md),
   [React baseline](react-baseline.md), [WebView checks](webview-checks.md)
   and [performance protocol](performance-checks.md).
3. Inspect the implementations and tests below. Briefly explain the proposed
   design, trade-offs and implementation order in Japanese, then proceed
   autonomously. Use Japanese for user communications and English for code
   comments, documentation and verification records.
4. Create `docs/design/scala-js-virtual-dom/step4.md` as the execution
   record. Keep this plan separate. Record decisions, rejected alternatives,
   traces, commands, limitations and open questions as work progresses.
   Revise the overall design where evidence warrants it.

Work directly in `cotoami_desktop/ui`. Keep all migration artifacts in
this repository. Do not inspect, modify, synchronize with or depend on
`../scalafui`. Porting shared changes there is separate work.

## Goal and boundaries

Prove that an element-bound controller can coordinate committed DOM,
retain presentation state across compatible patches, receive fresh typed
inputs and report typed events, then release resources deterministically.
Use three focused Cotoami examples through a removable React host. Keep
the current React implementations available and production behavior
unchanged. Prefer test fixtures or an isolated opt-in entry point.

- Preserve the independent eager renderer. No React, fui or application
  imports in `marubinotto.vdom`. Keep the adapter and widget code outside it.
- **Leave production fui Program and Runtime unchanged through Step 7.**
  Keep application decisions in Scala transitions, one-off work in Cmd
  and streams in Sub. No application model, services, runtime, render
  capability or arbitrary application effects in controller interfaces.
- Keep the low-level binding API out of default view imports. Expose
  named widget operations. Do not introduce public lifecycle callbacks,
  arbitrary DOM effects, Hook slots, dependency arrays, a Context registry,
  synthetic event propagation or a general scheduler.
- Defer localState and local commits to Step 5, editor/IME policies and
  broader layout experiments to Step 6, the actual Timeline comparison
  and lazy reuse to Step 7, runtime integration to Step 8. Do not migrate
  production widgets, change EditorCoto, remove dependencies or repeat
  the full Desktop benchmarks.
- Treat API sketches as hypotheses. Start each capability with a concrete
  interaction and failing test. Prefer a small explicit implementation.
  Commit coherent, passing increments.

## Source map

Paths below are relative to [Desktop UI](../../../cotoami_desktop/ui).
Scala package paths start under `src/main/scala` or `src/test/scala`.

| Purpose | Inspect |
| --- | --- |
| Renderer | `marubinotto/vdom/{VNode,Root}.scala`, especially Fields, Mounted, reconcile, patch, mount, updateElement, dispose and detach |
| Existing checks | `marubinotto/vdom/{Environment,RootSpec,EditSpec,VDomTimelineSpec,BrowserProbe}.scala`, `src/test/swift/BrowserProbe.swift` |
| React host | `marubinotto/react/{React,html,Events,PropsEncoder}.scala`, ReactMount and Flush in ReactSpec, ReactTimelineSpec |
| Queue contracts | `marubinotto/fui/{Program,Runtime,Cmd,Sub}.scala` and RuntimeSpec |
| Single host | `cotoami/subparts/ViewMessages.scala`, especially ContentArea and its bottom marker |
| Drag and sizing | `marubinotto/components/SplitPane.scala`, its callers and `assets/css/components/_SplitPane.scss` |
| Multiple parts | `marubinotto/components/ScrollArea.scala`, ScrollAreaSpec, `assets/css/components/_ScrollArea.scss`, `cotoami/subparts/SectionTimeline.scala` |
| Browser and build | `src/test/js/webview-checks.js`, `build.sbt`, `package.json` and Vite configuration |

## Evidence to preserve

Step 3 passed 152 Scala tests in 26 suites, 16 JavaScript tests, the normal
UI build and an isolated fullLinkJS probe in WKWebView. Both backends ran
the same four Timeline scenarios. EditSpec seed 3017 checked 300 operations
against fresh mounts with independent node and listener accounting.

- Root clears the exclusive host on creation. Render is synchronous.
  Unmount is idempotent and the root is reusable. Mounted resources belong
  to an occurrence, never to an immutable VNode.
- Keyed siblings match by key, unkeyed siblings by absolute slot, then
  kind and tag. Groups use two anchors. The right-to-left placement pass
  can mount elements below detached parents. Running controller mount
  inline there would expose incomplete DOM and the wrong sibling order.
- Step 3 dispose currently removes the parent's native listeners before
  recursing. Audit this order explicitly. Detaching a whole element must
  still release every descendant. Do not conflate DOM removal with cleanup.
- Moving a focused group directly with insertBefore lost focus in jsdom
  and WebKit. Rotating intervening siblings preserved focus and selection
  1..3. Neither path may remount a retained controller.
- Step 2 found stale callbacks during drag. Step 3 EventBinding retains
  the exact JS function and replaces its Scala callback. Extend this
  discipline to controller listeners. The style patcher preserves unrelated
  declarations, but class is currently one attribute. Decide ownership
  before sharing tokens. Avoid speculative class reconciliation.

## Implementation sequence

### 1. Specify and test the commit contract

Write a small trace fixture with nested controllers, keyed siblings, a
group and a separate root. Record instance IDs, host identity, connectivity,
observable child order, input revisions, event destination and cleanup
counts. Assert ordering constraints independently of final HTML. Define
sibling ordering deliberately and document what callers may rely on.

| Situation | Required observation |
| --- | --- |
| Initial render | Finish all renderer DOM writes and resolve parts, then mount children before parents. A child can see later siblings and final form values. |
| Compatible render | Retain the instance, expose current inputs and handler, then update once after children. Identical inputs must not repeat one-shot work. |
| Keyed element or range move | Preserve host, instance, refs, gesture state and registrations. Observe final order at update. |
| Removal, incompatible replacement or root teardown | Dispose descendants before parents while the outgoing subtree is still attached to its host. Allow final reads and synchronous final events, then invalidate bindings and detach. |
| Controller added, removed or changed on a compatible element | Define and test the lifetime boundary separately from DOM identity. Clear obsolete writes and old resources before the new owner acts. |
| Repeated unmount and later render | No duplicate disposal. New instances have fresh state. Independent roots remain unaffected. |

Use a stable controller kind with compatible input and event types.
A fresh description or callback must not create a new kind. Test reuse of
the same description at two sites and incompatible kinds with different
input types. Keep any unavoidable erasure checks or casts private. Explain
the choice between retaining and replacing a host on a kind change,
including consequences for focus and child controllers.

Separate removal, patching and post-write work as needed. Verify outgoing
measurements are taken before the relevant subtree is mutated or detached.
Do not promise a global pre-mutation layout snapshot for every controller.
Test a retained parent with replaced children and simultaneous sibling
insertions. Render returns only after controller work completes. Document
failure and reentrancy behavior without adding a rollback framework.

### 2. Prove dispatch ordering and single-host scrolling

Use a small test-owned FIFO around an explicit update/commit step. The
renderer must not run application updates recursively. Trace dispatch
from mount, update and disposal, including multiple events in a commit.
Finish the current step, including simulated command and subscription
work, before consuming queued messages. Verify outgoing events keep their
original identity and are delivered once even when the host is gone.
Distinguish already accepted messages from callbacks arriving after
disposal. Keep real fui integration and shutdown guarantees open for Step 8.

Model ViewMessages.ContentArea with an attached bottom marker and a
named scroll request. Use the host directly. The current React effect
calls scrollIntoView(false) after every render. Test an explicit request
ID so unrelated commits preserve manual scrolling, a new ID scrolls
again to the same target, and remount behavior is intentional. Document
this difference and whether acknowledgement is needed. Do not change the
production model. Confirm the scroll sees the committed entries.

### 3. Build the removable one-way React host

Use an empty React-owned host and a ref. Create one nested Root per host
lifetime. Render the current view and dispatch after each React commit.
Separate per-commit updates from lifetime cleanup so ordinary React
rerenders do not unmount the nested tree. Verify cleanup timing while
the host is attached. Only the nested renderer writes descendants.

Use the existing React test harness. Exercise actual React commits for
all three examples as they become available. Cover callback-only updates,
host key changes, conditional removal, unmount and remount. Check that
dispatch during a nested commit cannot recursively render React. Exercise
repeated setup/cleanup and stale callbacks. Keep React-specific bindings
at the boundary and make removal of the adapter sufficient to restore
the original path. Do not require a reverse bridge.

### 4. Exercise SplitPane across commits

Pass axis and reverse explicitly to the pane views. Keep live size and
drag state with the controller. Report size changes through typed events.
Document which element owns width, height, drag feedback and global styles.

- Begin a drag, rerender with new callbacks and inputs, move, then end.
  Assert one delivery per event to the current handler without listener
  churn. Repeat across a keyed move and remove the pane mid-drag.
- Test reverse direction, switching axes at the same size, clearing stale
  dimensions, disabling resize and preserving unrelated renderer styles.
  Define how externally supplied size changes interact with a live drag.
- Count document registrations and removals by target, type and function
  identity. Restore temporary global writes. Fire old handlers after
  teardown and verify silence.

### 5. Add typed references and exercise ScrollArea

Introduce private immutable part identifiers only where cooperating
elements need them. Bind the expected element type safely and document
compile-time and runtime checks. A controller-scoped resolver returns
typed optional elements. Views and shared identifiers cannot read or
retain mounted nodes. Test wrong types, duplicate bindings within one
scope, missing optional parts, sibling instances, nested instances using
the same identifiers, groups and independent roots.

Resolve parts before mount/update. Preserve bindings on moves. Replace or
remove a viewport under a retained controller and expose the new element
or None before update. Disconnect the old observer and listeners before
using the replacement. Guard queued callbacks from the obsolete viewport
even while the controller itself remains live. On whole-widget disposal,
keep final reads available through disposal, then invalidate the resolver.
Avoid repeated whole-subtree searches for each reference. Record traversal
cost and how a future local commit could refresh an ancestor's bindings.

Build a focused ScrollArea with root, viewport, content and both tracks.
Reuse or compare the existing geometry tests. Cover initial measurement,
resize, threshold and handler changes without resubscription, programmatic
offset restoration and scroll notifications. Count observer registrations
and disconnects. Exercise pending timers, frame callbacks or animations
where used. Use controllable fakes to verify cancellation and late delivery
without adding a general resource manager.

Model SectionTimeline switching from Cotonoma A to B and back. Reconcile
the widget lifetime explicitly, for example by keying the host by ID.
Set a nonzero offset, change the outgoing handler, switch and verify one
final measurement for A with the latest A handler before detachment.
Restore B independently. Queue the final message and verify the saved A
offset on return. Repeat on root unmount and through React host removal.
No stale scroll, resize or delayed event may target B. Distinguish this
fixture's contract from the known React D4 defect.

## Verification and evidence

Use serial ScalaTest with jsdom. Restore globals, patched prototypes,
fakes and both roots on failure. Keep Step 3 tests intact. Add deterministic
lifecycle and reference checks across generated edits, or a focused trace
covering the same replacement and move cases. Track creations, updates,
disposals and active resources separately. Verify zero live registrations
after repeated teardown. Check the no-controller path for additional
traversals and allocations. Explain time and space costs.

From `cotoami_desktop/ui` with diagnostic flags unset, run focused suites
during development and the following before completion:

```sh
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
```

Use a fresh sbt process if changing source sets. Step 3 recovered from
a long-lived shell exhausting its heap with `sbt -J-Xmx4G test`. Record
any retries. Keep the ordinary application build separate from optimized
renderer verification. Dead code elimination can remove unreferenced code.

1. Replay the [Step 3 optimized probe](step3.md#optimized-standalone-probe).
   Extend it or add a dedicated fullLinkJS entry point that reaches the
   controller and typed reference code without React. Include required
   fixture sources explicitly. Record the exact reproducible commands.
2. Run small WKWebView examples for scrolling, drag across commits,
   viewport replacement, real ResizeObserver delivery and final offsets.
   Use attached, sized, overflowing content. Wait for actual async signals
   with bounded failure timeouts. The synchronous Step 3 Swift runner may
   need a completion signal. Verify focus and selection across group moves.
   Exercise the React host in a browser-capable fixture where feasible.
   Distinguish standalone, bridged and jsdom evidence.
3. Record DOM writes separately from controller measurements, event
   delivery and browser layout. Compare Step 3's three-span mutation
   records (0 unchanged, 1 prepend, 1 text edit, 1 deletion, 2 rotation,
   4 reversal). Investigate regressions. Do not infer browser latency
   from jsdom or add timing instrumentation to production.
4. A Desktop bundle is only needed if the isolated host cannot answer a
   concrete question. In that case use the Step 3 plan's UI and Tauri
   commands and a disposable fixture. Record unverified browser behavior,
   including physical gestures and OS input. Native Japanese IME J1–J7
   on original React remain the highest-priority manual follow-up. Leave
   D4 and synthetic J7 outside this change.

## Completion checklist and report

- [ ] Stable typed controllers pass lifecycle, replacement, move, cleanup,
      latest-handler and queued delivery traces. No callbacks leak.
- [ ] Scoped references pass type, isolation, replacement, final-read and
      invalidation checks. The independent renderer still runs without React.
- [ ] ViewMessages, SplitPane and ScrollArea examples run through a
      removable React host. The outgoing ID and final offset are correct.
- [ ] Existing and new suites, normal release build and optimized probe
      pass. Record WebView observations and any concrete blockers separately.
- [ ] Step 4 record includes API examples, ownership, ordering, complexity,
      alternatives, evidence, maintenance costs and unresolved questions
      for Steps 5–8. Keep the plan and execution record distinct.
- [ ] Review the diff, commits and working tree. Preserve unrelated work.
      Confirm production Program, Runtime and React paths remain unchanged.

Report in Japanese with the architecture, lifecycle trace, reference
scope, dispatch boundary, three example outcomes, verification results,
remaining risks, document paths and local commits. Identify any unmet
requirement explicitly. Stop after Step 4. Do not push.
