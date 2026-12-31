# Step 5 — Mounted presentation state

Starting at 55471154 after Step 4. Compare a native disclosure and a
pruned occurrence map before adding a typed local boundary. Keep the
driver and examples test-only. No production runtime or widget migration.

## Disclosure

PartsCoto constructs the React details argument before calling the
component. Only the open branch mounts that ReactNode. In DisclosureSpec
the same label occurs twice in the timeline and once in pins. A Coto ID
would conflate all three. Native summary stops bubbling without cancelling
activation. Its open attribute survives a compatible parent edit and move
when omitted from the description. Keep it for cheap content. For parent
control, prune the occurrence map on every membership change and route
toggles through the model. Prefer that for coordinated selection. For
independent expensive content, keep a by-name branch inside Local.Kind.

Serial jsdom trace in order initial / open / unrelated parent / reversal /
close / reopen. Each tuple gives cumulative details builds, current element
count, live registrations, cumulative diagram starts, controller updates,
queue offers and mutation records since the previous sample. The diagram
controller models a registration and a request by counters. No network,
layout or observer scheduling is measured. Reversal moves article hosts.

| Case | Initial | Open | Parent | Move | Close | Reopen |
|---|---|---|---|---|---|---|
| native |3 13 3 3 0 0 1|3 13 3 3 0 0 1|6 13 3 3 3 0 0|9 13 3 3 6 0 4|9 13 3 3 6 0 1|9 13 3 3 6 0 1|
| model |0 10 0 0 0 0 1|1 11 1 1 0 1 3|2 11 1 1 1 1 0|3 11 1 1 2 1 4|3 10 0 1 2 2 3|4 11 1 2 2 3 3|
| local |0 10 0 0 0 0 1|1 11 1 1 0 1 3|2 11 1 1 1 1 0|3 11 1 1 2 1 4|3 10 0 1 2 2 3|4 11 1 2 2 3 3|

Native keeps three hidden diagrams initially and after closing. The other
two keep zero then. Local adds six comments to this example. Its advantage
here is avoiding the map and parent calls, with identical mutation counts.

## Identity and commit

A stable invariant Kind[S] constructs the description. Erasure loses S,
keys only select siblings, and fresh functions would reset every render.
Check reference identity before the private cast. Initialize per mount.
Keep the current closure in Mounted.node and one child between two comment
anchors, including for Empty. Equal (Scala ==) immutable values skip the
local build. Parent patches always refresh inputs. A target forwards to the
current queue and cell. Disposal clears both links before descendant cleanup.
Pending user functions can themselves capture resources until drained.
The shared-counter trace initializes twice, builds twice more on move and
twice on delivery, evaluates two increments and leaves b0b2. Remount adds
two initializations and a stale increment makes no call.

Keep eager binding discovery and a live count for surviving controllers.
After local writes rebuild all part maps if needed, then search from the
root, finish the branch in postorder and notify ancestors on unwind.
This costs up to two O(n) walks, recursion depth O(height), reused mutable
maps with entries proportional to parts and no permanent parent pointers.
Unrelated views, DOM writes and controller calls are excluded. A nearest
scope index would reduce reads but needs maintenance on replacement and
scope changes. Defer until measured. No controller passes for a controller-
free tree. The parts trace is innernested, outer2 locally then innernested,
outer2, side- on parent refresh. Another root stays silent.

## Delivery

Driver enqueues synchronously and drains explicitly. Local then remove
gives step, view true, update, store, app view, dispose, commit return,
command start, subscriptions, update1, update2, dispose1, dispose2.
Reverse drops the local entry before evaluation and omits both updates.
By default an unchanged model still stores, renders, starts commands and
reconciles subscriptions. With skipUnchanged enabled, the same reference
and Cmd.none only reconcile subscriptions. A command defeats that skip.
The fake completion adds a later entry after initiation and subscriptions. Runtime uses a sequential IO
dispatcher and Queue.offer, so these fixture traces do not prove actual
offer interleaving. Recursive drain and same-root entry fail. A thrown
step or commit propagates, stops this driver and clears pending entries.
The owner unmounts. No rollback or recovery guarantee for partial writes.

The second callback trace enqueues render twice, then drains mount1/2 and
update1/2 after both render returns. Three local changes deliver update,
dispose and mount pairs only after the last change. The seed 5005 oracle
tracks key, kind and birth step over 150 edits independently of DOM
identity. The separate alternating controller test crosses zero twenty
times (ten mounts), with a full render after each step. All counters end
at zero. A detached input and a retained old measurement callback cannot
produce new reads. No heap profiling was performed.

## Events and examples

Keep ordinary event handlers. A prebuilt message works for unconditional
actions such as copy. A Boolean transition composes rapid toggles without
reading a captured Boolean. Neither represents synchronous cancellation
on its own. The summary text sits inside a named native button with
aria-expanded and an aria-hidden indicator. Its click, and nested
controls, stop propagation. ArrowRight expansion consumes the event only
when closed. Escape remains uncancelled. This uses a fixture modifier
over the existing event map. No second event system or Context registry.
The receiver, permissions and text are ordinary fresh closure inputs.

ViewerProbe compares two mounted native dialogs (showModal survives a
parent patch), a single model-selected open dialog and a conditional
local modal for each preview. Choose the model for global exclusivity.
Local expansion is reasonable when preview ownership is independent.
Modal controllers own showModal, cancellation, close and connected opener
restoration with a focusable parent fallback. A separate source-keyed
gesture controller owns fit, horizontal mouse pan, zoom and ResizeObserver.
The fixed SVGs are 400 by 200 in a 160 by 80 viewport. Move 2 to 15 gives
13px, changing source or reopening restores the original fit. Removal
disconnects the watch, image load and mouse listeners. A late load is
dispatched to the old image. Native requestClose is used when available
with synthetic cancel fallback, plus a repeated cancel. No physical
Escape, touch or operating system focus test.

MermaidDiagram in React keys on occurrence plus source. Presentation
keeps visibility, source mode and expansion on a stable occurrence.
Only its nested result lifetime changes for source, theme or retry.
This gives each request a generation even for A to B to A. The old
queued success has a dead destination at delivery. A late callback
after disposal meets the disconnected controller sender earlier. Two
identical sources initially share one fake draw. The local choices stay
independent. The test can force failure, retry and late results across
collapse and removal. Visibility is simulated and shared jobs can finish
after removal. Copy and save pass through application messages and
simulated feedback. The race fixture uses text stand-ins for the image
and expanded surface. Keep the result API private to such a widget.
Do not turn the queue into an effect runner.

The separate real MermaidRenderer probe shares the in-flight Future,
queues a syntax failure between light and dark, rejects configuration
front matter and loads the sanitized dark SVG as a declarative image.
The unchanged strict renderer owns its temporary drawing div exclusively.
No temporary aria-hidden host remains after settlement, including failure.
The preview unmounts independently. No raw HTML or new dependencies.

## Verification

From cotoami_desktop/ui, diagnostic flags unset, each sbt invocation in a
fresh process. Test parallelism stays disabled. The ordinary build uses
the normal source set. The script selects the renderer, BrowserProbe and
all examples for standalone, adding React facades, Bridge and BridgeProbe
for bridge mode. Mermaid mode selects renderer, Mermaid sources, DOMPurify,
Driver, Viewer and MermaidProbe only. The latter two entries bundle their
npm imports with esbuild. All three use the Swift host's 500 by 300
WKWebView and 15 second deadline.

```sh
sbt 'testOnly *DisclosureSpec'
sbt 'testOnly *LocalSpec *DisclosureSpec'
sbt 'testOnly *Local*Spec *DispatchSpec *DisclosureSpec'
sbt 'testOnly *PresentationSpec'
sbt 'testOnly *LocalSpec *PresentationSpec'
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS && swift src/test/swift/BrowserProbe.swift
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
```

The sandbox denied sbt.boot.lock and Git index writes. Retried with
cache and repository access. The first local and presentation suites
failed against missing APIs. Fixed a Scala forward reference with a lazy
driver. The first extended bridge failed with a generic script error.
A stage marker localized the failure to the shared presentation scenario.
Using an exclusive main element avoids comparing body text with the
bootstrap script. The rerun passed. The tracked dist/.gitignore was clean
before Vite and restored byte for byte afterward.

The first full run passed 177 tests. A further failing initial-validation
test exposed orphaned comments when a local view produced duplicate keys.
Build and validate the immediate output before publishing the anchors,
and disconnect the cell on failure. The final run passed 178 tests across
34 suites, including that regression. Validation of generated sibling keys
follows development mode. This does not make an entire tree transactional.
Node passed 16 tests. The unchanged RootSpec three-span comparison remains
0 unchanged, 1 prepend, 1 text edit, 1 deletion, 2 rotation, 4 reversal.
ScalaTest reports multiple isolated main classes. Production build warnings
include Sass deprecations and bundle size. No Desktop benchmark replay.

### Final attached WKWebView results

| Optimized entry | Observed result |
|---|---|
| Step 3 isolated | events=csi resync=abcd stable=true/1/3 moved=true/1/3 |
| Standalone | same baseline plus disclosure=ok races=ok focus=ok viewer=ok requests=ok drag=90 resize=ok final=91/17/91 |
| React flushSync bridge | bridge disclosure=ok races=ok focus=ok viewer=ok requests=ok drag=90 resize=ok final=91/17/91 |
| Real Mermaid | events=mermaid cache=ok failure=ok theme=ok preview=ok |

Both widget hosts exercised native details, rapid toggles, moving an
editor with pending work, connected and missing openers, and the simulated
diagram sequence. A sibling local commit preserved manual scrollTop 4
and an active drag. The real Mermaid entry opened the light SVG in the
same Viewer used by the widget probes. It retained that dialog through
the dark render, waited for a decoded image with positive width and fit,
then verified zero live gesture controllers. The syntax error and rejected
configuration used the actual renderer. No service effects were invoked.

## Limits and next questions

- Local state is a narrow experimental option. Each boundary retains a
  cell, target, current description, child vector and two anchors. A step
  allocates queued work and a new eager branch. There is no quantitative
  memory or latency comparison. Purity and enqueue-only use are caller
  obligations. A driver must deliver work once, outside handlers and flush.
- Physical keyboard activation and screen reader announcements were not
  measured. Assertions cover native button markup, labels, expanded state,
  synthetic key cancellation and click activation. Real pointer capture,
  touch and keyboard-driven modal dismissal need manual verification.
  Native Japanese IME J1–J7 on original React remain first priority. D4
  and synthetic J7 remain outside this change.
- Step 6 owns editor and wider layout experiments. Step 7 must test skipped
  parents, ancestor traversal costs and real Timeline workloads. Step 8
  must prove mixed IO offer ordering, errors, outstanding command completion
  and shutdown. The adapter, callbacks and fakes here provide none of those
  runtime guarantees. Production Program, Runtime and React are unchanged.
