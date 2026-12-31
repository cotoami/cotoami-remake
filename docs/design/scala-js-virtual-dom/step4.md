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

## Test-only boundary

Bridge receives a VNode with current event sinks. A lifetime layout effect
creates and unmounts the exclusive root, a second layout effect renders
each commit. Consumers pass enqueue functions. No reverse bridge or
production entry. messages("first", 1) scrolls the attached marker once
per changed ID, unlike ContentArea's every-render effect. A new lifetime
replays the request. A transition must acknowledge it if replay is unwanted.

pane(Pane(100))(enqueue) uses explicit flex axis and direction. Only the
primary controller writes width, height and temporary user-select. No global
style writes or shared class tokens. Changed external size rebases the next
pointer delta, equal size leaves the live measurement alone. Disabling ends
the gesture. jsdom counted three move/up pairs with exact removals, including
mid-drag removal. A reversed keyed move delivered -95 to the new handler.

## Scoped parts

A widget keeps private val field = Part.input(), attaches field.bind and
reads parts(field): Option[dom.html.Input]. Closed factories couple tag and
result type. Generic html.Mod cannot reject a span statically. Check actual
localName and uniqueness in all builds before starting controllers (HTML
documents only). Parts on a controller host belong to its enclosing scope.
Groups are transparent. Keys and roots determine occurrence lifetime.
An unowned part is invalid widget code and ignored on controller-free trees.

With controllers, one O(n) pass after writes rebuilds maps, then one O(n)
pass invokes controllers. No per-part subtree queries. Space is O(parts +
controllers + depth) beyond two optional slots per mounted occurrence and
two optional fields per description. Empty options are shared. Without
controllers a flag set by eager patching skips both passes. Step 5 must refresh enclosing
scopes too, initially by repeating the root passes or tracking dirty scopes.

area(Area("A",12))(enqueue) keys the controller by room. A Watch owns one
scroll function and observes viewport and content. Object identity rejects
late calls even after replacement within A. No timer, frame or animation.
Track visibility uses overflow on each axis. Existing ScrollAreaSpec still
covers thumb travel, minimum and clamping. This example omits thumb drag.
Fake observers recorded 8 observe calls and 4 disconnects. The latest A
handler queued 91 before B restored 17, returning A restored 91 and React
removal delivered one final 91. This fixture does not fix production D4.

## Verification

From `cotoami_desktop/ui`, with diagnostic variables unset and serial
ScalaTest, use fresh processes for the different source sets:

```sh
sbt 'testOnly *ControllerSpec *BridgeSpec *PartsSpec'
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS && swift src/test/swift/BrowserProbe.swift
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
```

First runs of the new suites failed to compile against missing widget
and controller APIs. The sandbox denied the sbt boot lock, so reruns
used normal cache access. Corrected DOM facade calls for parentNode and
user-select. The initial bridge source expression grouped ++ with a File,
fixed by parenthesizing the base list. No heap retry. ScalaTest passed
161 tests in 29 suites, including the seed 3017 edits, the Timeline
scenarios on both backends, and nine new tests. Node passed 16 tests.
The normal production bundle passed with Sass deprecations and chunk
size warnings. Restored the tracked dist/.gitignore removed by Vite.
The test main-class warning reflects multiple isolated probe entries.

The unchanged RootSpec MutationObserver comparison still yields 0 for
unchanged, 1 prepend, 1 text edit, 1 deletion, 2 rotation and 4 reversal.
These are mutation records for three spans, excluding widget writes.
They say nothing about layout latency. In jsdom, changing a threshold
from 0 to 50 at 35 with scrollHeight 80 changed bottom from false to
true using the same observer. A separate React FIFO test drains mount,
update and removal only after flush returns. Enqueue-only dispatch is
a caller contract. The adapter cannot prevent arbitrary Scala callbacks
from invoking React APIs.

The shell script links renderer, BrowserProbe and example sources only
for standalone. Bridge mode adds the React facade, Bridge and BridgeProbe
and bundles React with esbuild. Swift polls the result with a 15 s deadline.
The isolated Step 3 replay and standalone run both preserved
`events=csi resync=abcd stable=true/1/3 moved=true/1/3`. Both widget runs
reported `requests=ok drag=90 resize=ok final=91/17/91`. They measured
attached overflow, preserved a manual scroll of 4, replaced a viewport,
waited for scroll and ResizeObserver then changed viewport height and
waited for another resize. Final readings include root unmount. Mouse
events were synthetic. No Desktop bundle or production timing hooks.

## Remaining work

The controller and widget author must maintain cleanup, generation guards,
style ownership and equality rules. The type system cannot prevent a
closure capturing application state. Keep this API outside default view
imports and review widget implementations. No services or render handle
are passed to instances. Step 5 needs ancestor refresh on local commits.
Step 6 still owns layout and editor policies. Native Japanese IME J1–J7
on original React remain the first manual follow-up, alongside physical
gestures and OS input. D4 and synthetic J7 remain open. Step 7 must revisit
controller detection, reference refresh and callback freshness before
lazy reuse, and measure actual Timeline costs. Step 8 must establish
runtime dispatch and shutdown semantics. Program, Runtime and production
React components are unchanged.
