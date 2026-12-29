# Evaluating a Scala.js virtual DOM for Cotoami Desktop

**Status** — Exploratory proposal. No benchmarks have been run and no migration
decision has been made.

A Scala.js renderer could outperform React on Cotoami workloads if it can skip
enough work when only a small part of the model changes. The first experiment
should measure how much of that benefit we can capture within the existing
React facade. That gives us a fair baseline for deciding whether maintaining
our own renderer is worthwhile.

## Where the current UI spends work

[Runtime.scala][runtime] processes messages sequentially. For every update,
including one that returns the same model, it stores the model and calls
`render(program.view(model, dispatch))` before running commands and updating
subscriptions. React can combine render requests, but any Scala view code
evaluated before the call to `root.render` has already run. Functional component
bodies can run later, during React rendering.

[Main.view][main] builds the top-level UI with the model available as a
`given Context`. The [React facade][react] wraps nodes, converts collections
to JavaScript arrays, unwraps children and creates React elements. External
components also encode their props. A custom renderer could avoid some of
these allocations. Their actual cost depends on the optimized Scala.js output
and the JavaScript engine.

The [timeline][timeline] is a useful test case. Building an article involves
parent links, author information, content and controls. [Text content][content]
can also involve Markdown parsing and syntax highlighting. If an unrelated
update triggers this work for many articles, skipping their views could save
more time than making the DOM diff faster. If layout or paint dominates,
reducing the number of mounted articles through list virtualization may help
more than changing renderers.

## Use structural sharing to skip views

Immutable models can retain references to unchanged data across updates.
An Elm-style lazy node would defer calling a view until the renderer knows
whether its inputs changed. In this simplified example, editing text preserves
the navigation and timeline inputs.

```scala
def view(model: Model): VNode =
  div()(
    lazyNode(model.navigation)(Navigation.view),
    lazyNode(model.timeline)(Timeline.view),
    lazyNode(model.editor)(Editor.view)
  )
```

At the same keyed position, a stable view identity and unchanged inputs let
the renderer reuse the mounted subtree. This skips the view call, node and
handler allocation, and reconciliation below that boundary. A second lazy
boundary per article could limit work when one Coto changes within the list.

The main design challenge is identifying **all** inputs. A timeline can keep
the same list of IDs while a Coto in the repository changes. Comparing only
the timeline model would leave stale content on screen. Passing the entire
application model would invalidate the cache on unrelated changes.

Define explicit inputs for each boundary, including relevant repository
entries, selection, permissions and language. Preserve references where
possible, or compare individual fields when constructing a fresh input
record. Use stable view identifiers and dispatch functions. A fresh closure
can defeat reuse, and a cached callback that captured an old model can act
on stale state. Local component updates must still reach their target.

## Scope of a prototype

Keep the existing [HTML DSL][html] where practical and add a
`marubinotto.vdom` implementation alongside `marubinotto.react`. The existing
`fui` runtime already owns message processing, commands and subscriptions.
The prototype can use synchronous reconciliation without implementing
React's general-purpose scheduling, Suspense or server hydration.

- Represent empty nodes, text, elements and lazy views directly in Scala.js.
  Consider JavaScript arrays for children and attributes to avoid repeated
  collection conversion.
- Track mounted DOM nodes and previous lazy results separately. Match siblings
  by stable keys and compatible node types so prepending a Coto preserves the
  identity of existing articles.
- Patch changed text, attributes, DOM properties and event listeners. Support
  refs, post-commit effects and cleanup on replacement or removal.
- Let React mount an empty container through a ref. Give the prototype sole
  ownership of its descendants and dispose of it when React unmounts the host.

Start with a representative list. A plain-text fixture can isolate renderer
costs, but a migration decision requires equivalent Markdown output and
interactions. If profiling still shows substantial static tree construction,
a later experiment could use Scala 3 inline methods or macros to separate
static markup from dynamic values.

## Migration constraints

The [package dependencies][packages] include React components that expect a
React tree. Each needs an explicit integration or replacement plan.

| Dependency | Possible approach |
| --- | --- |
| react-markdown | Retain a React subtree initially. Verify plugin behavior, links and highlighting before replacing it. |
| react-select, react-easy-crop | Keep isolated React components until equivalent controls are available. |
| react-dropzone, simplebar-react | Evaluate native drag-and-drop events and the underlying SimpleBar library. |
| react-flip-toolkit | Verify transitions and element identity during list changes. |

[EditorCoto][editor] and [BrowserShell][shell] use effects extensively.
Before moving either, test effect ordering and cleanup, focus, selection,
caret position and Japanese IME composition. Include repeated mount and
unmount cycles to catch leaked listeners and timers.

## Experiments and decision criteria

1. **Measure the current release build.** Use the same desktop WebView,
   hardware, viewport and fixed dataset across runs. Load 1,000 Cotos,
   prepend one, edit one, change selection, type continuously in the editor,
   and open and close a modal. Record initial load separately from repeated
   interactions after warm-up.
2. **Optimize React first.** Add an opt-in memoized functional component to
   the facade. Put expensive view calls inside that component so the comparison
   runs before constructing its children. The facade passes Scala props in a
   single `__` field, so fresh props records need a suitable comparator or
   stable references. Measure frame batching separately and check that commands,
   subscriptions and DOM-dependent effects still run in the required order.
3. **Compare the isolated Scala.js renderer.** Use the same inputs, keys,
   visible content and reuse rules as the optimized React version. Include
   the cost of crossing any remaining React boundaries. Check that unrelated
   edits skip article views and that repository-only changes refresh them.
4. **Decide whether to expand.** If the prototype delivers a repeatable,
   user-visible gain over optimized React without interaction regressions,
   parameterize the program's view result and give the runtime a
   `Renderer[Node]` with `render` and `unmount`. Migrate one subtree at a time.
   If memoization captures most of the gain, keep the React backend.

Report median and 95th-percentile input-to-paint latency, missed frames,
article render counts, allocations and garbage collection. Use traces to
separate Scala view construction, component rendering, DOM commits, layout
and paint. Timing `root.render` alone misses deferred React work. Set an
interaction budget before comparing implementations so that a faster
microbenchmark alone cannot justify a full migration.

[runtime]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala
[main]: ../../cotoami_desktop/ui/src/main/scala/cotoami/Main.scala
[react]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/react/React.scala
[html]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/react/html.scala
[timeline]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/SectionTimeline.scala
[content]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/PartsCoto.scala
[packages]: ../../cotoami_desktop/ui/package.json
[editor]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/EditorCoto.scala
[shell]: ../../cotoami_desktop/ui/src/main/scala/cotoami/browser/BrowserShell.scala
