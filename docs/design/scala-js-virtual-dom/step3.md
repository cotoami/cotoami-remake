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

## Example

```scala
import marubinotto.vdom.Root
import marubinotto.vdom.html.*

val root = Root(host)
def show(ids: Vector[String]): Unit =
  root.render(div(className := "timeline")(
    ids.map(id => article(key := id)(id))
  ))
show(Vector("a", "b"))
show(Vector("b", "a"))
root.unmount()
```

Render is synchronous. There is no scheduling, rollback or reentrant
render protocol. Keep model transitions, effect ordering and subscriptions
in fui. The standalone renderer imports neither fui nor React.

## Evidence

Commands from cotoami_desktop/ui with diagnostics unset:

- During development, sbt shell `testOnly marubinotto.vdom.*`. After
  switching source sets a long-lived 1 GiB shell exhausted its heap
  linking tests. A fresh `sbt -J-Xmx4G test` passed 152 tests in 26 suites.
  A fresh standard `sbt test` also passed all 152.
- `node --test src/test/js/render-metrics.test.js` passed all 16.
- `yarn run build` passed (Sass deprecation and chunk size warnings).
  Production can eliminate the unused renderer. No Desktop bundle needed.

In serial jsdom tests the same four Timeline scenarios pass on both
backends. EditSpec seed 3017 applies 300 insertions, deletions, moves,
reversals, tag changes, text/attribute revisions and nested group edits.
Each step checks structural equality against an independent fresh mount,
then lifetime accounting across the run. Per-step button identity and
native add/remove deltas follow the row model independently of rendering.

Fast-link jsdom MutationObserver records on three keyed spans:

| Change | childList | characterData |
| --- | ---: | ---: |
| Same tree | 0 | 0 |
| Prepend x | 1 | 0 |
| Edit b | 0 | 1 |
| Delete x | 1 | 0 |
| abc to bca | 2 | 0 |
| bca to acb | 4 | 0 |

A move emits removal and insertion. Mounting below a detached element
and detaching a subtree together eliminated extra visible records.
No attribute records here. The form setter probe counted four writes
to repair four edited controls, zero on repetition and four on model
change. Callback slots still update on retained nodes. Construction,
VNode/closure allocation and comparison still visit the eager tree.
These counts measure neither those CPU costs nor layout, paint or latency.
No geometry reads or large application replays were needed.

### Optimized standalone probe

Start `sbt` and enter these session-only commands, then exit:

```text
set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")
set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")
set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"
fullLinkJS
exit
```

Run `swift src/test/swift/BrowserProbe.swift` on macOS. The isolated
fullLinkJS entry uses only the renderer sources and BrowserProbe. The
Swift host executes the generated main.js in an offscreen WKWebView.
The final result in both WKWebView and jsdom was
`events=csi resync=abcd stable=true/1/3 moved=true/1/3`.
This exercises checkbox click generating change, dispatched select
change and text input during synthetic composition, model resync,
unchanged focus and selection, then relocation of a keyed group.
The initial moved result was false/1/3. Only the probe ran optimized.

### Limits and next decisions

Native Japanese IME J1–J7 on original React remain the first manual
priority. Synthetic events cannot establish OS candidate behavior.
Layout, animation, pointer interaction, native picker UI and physical
typing remain unverified. D4 and synthetic J7 remain React issues.
The small DSL has no tag-specific target inference or full HTML/SVG
coverage. Maintaining browser semantics, range moves and event cleanup
is now our cost. Evaluate that separately from Scala ownership, pure
transitions, hook removal and performance. No speedup claim follows
from DOM identity. Revisit explicit lazy inputs and Markdown work only
with realistic view measurements. Keep the Step 1 and 2 baselines and
resolve material regressions before any production switch.
