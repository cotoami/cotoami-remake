# Migrating Cotoami Desktop to a Scala.js virtual DOM

**Status** — [All six third-party React components](replacing-react-components.md)
have been replaced. The replacements passed automated tests. The [React baseline](scala-js-virtual-dom/step1.md)
is recorded, with native Japanese IME and other WebView checks outstanding.
React and React DOM remain direct dependencies in the [UI package][packages].

**Repository scope** — Make all migration changes and commits in
`cotoami-remake`. Develop and test the React facade, fui runtime and
virtual DOM directly in `cotoami_desktop/ui`. The migration must build
and run without a sibling checkout. Porting changes to `scalafui` is a
separate follow-up.

The goal is to replace React in Cotoami Desktop with a Scala.js virtual DOM.
Removing the React dependency has value in itself. A synchronous renderer
built around the existing model, message queue and explicit effects also
makes state ownership and effect ordering explicit and lets us test more
behavior in pure Scala.

The migration will proceed even if optimized React remains faster.
Measure the gap on real interactions and use it to prioritize improvements.
Each production switch still requires interaction parity, resource cleanup
and the agreed latency budgets.

## What needs to survive React?

Use a concrete interaction and a failing test to justify each renderer feature.
Keep decisions that can be expressed as pure Scala transitions outside the DOM
implementation.

| Current React mechanism | Required behavior | Proposed owner |
| --- | --- | --- |
| Functional components, children, fragments | Compose views, including zero or many siblings without extra markup | Scala functions and VNode groups |
| Element types and keys | Keep the right DOM and resources on reorder, reset them for a new instance | Renderer |
| Synthetic events and controlled inputs | Deliver edits once, preserve native focus, selection and composition | Typed native listeners and a tested form adapter |
| `useState` | Preserve interaction state across renders | Model and messages for application decisions, browser or controller for presentation, [open question](#who-owns-component-specific-ui-state) for widget state that changes view structure |
| Context | Supply current labels and pane data | [Ordinary arguments and Scala contextual parameters](#how-can-scala-replace-react-context) |
| `useCallback` | Deliver events to current handlers and reliably unregister listeners | [Renderer and controller bindings](#who-owns-event-listeners) |
| Refs and layout effects | Measure committed nodes, manage focus and release browser resources | Element-bound controllers |
| Other effects | Run work for a transition or maintain a stream | `Cmd` and `Sub` for work independent of DOM lifetime, controllers otherwise |

For example, pass labels directly to ImageViewer and pane inputs to SplitPane.
In SelectCotonoma, model keyboard navigation as transitions and have a controller
scroll the highlighted option into view. For [EditorCoto][editor], specify who
owns each draft during composition, when to publish it and how to handle an
external reset. Test those transitions while React still renders the editor.
Keep DOM handles, pointer capture and observer instances out of the model.
A controller can dispatch messages, but cannot schedule its own view.

Do not implement ordered hook slots, effect dependency arrays, a provider
registry, synthetic event propagation, concurrent scheduling, Suspense, SSR
or hydration. Start with eager views. Add explicit lazy boundaries only where
measurements justify the extra dependency tracking. If a behavior seems to
require another lifecycle phase, first write down the observable ordering it
needs and test whether the existing phases suffice.

## How could the renderer let application logic bypass fui?

React hooks give application code a second way to manage state and start
work. For example, a pane could use `useEffect` to fetch data on mount and
`useState` to store the result. The application model would tell us that
the pane is open, but a test of `update` could tell us neither that a
request started nor how its result changed the pane. Remounting the pane
could issue another request without any change in application state.

This matters for AI-assisted maintenance. An agent asked to add loading
behavior can follow a familiar hook pattern and produce a working pane
while duplicating a request already issued by `update`. Reviewers then
have to trace both the message flow and the component lifecycle to see
what a single action does.

The replacement renderer should make that bypass harder. Keep view
construction pure and expose no general-purpose local state or effect
hooks. Apply the same boundary to controllers. A controller may retain a
resize observer and dispatch a message when the element changes size.
It should neither cache application data nor initiate a fetch in response
to mounting. Scala.js still permits direct calls to browser APIs, so review
controller code for this boundary even after React is gone.

Test the distinction with a pane that loads data when opened. Without a
DOM, send the open message, observe one request through a fake data source
and verify that the response message updates the model. Then remount the
pane with the same model. Check that the controller reconnects its observer,
the loaded data remains visible and the request count stays at one.

### How do we keep controllers from becoming another `useEffect`?

Decide what should trigger the work. When a pane opens, let `update` issue
a `Cmd` to load its data. Derive a `Sub` from the model if the open pane
needs a live feed. Observe the mounted element to measure its viewport.
Even dispatching `LoadData` from a controller would tie the request to
mounting and repeat it on remount, despite routing it through `update`.

Separate the API for writing views from the API for implementing components.

**Application views** describe DOM operations through named modifiers or
component properties. Inputs are values and outputs map observations to
messages. For example, a possible API for [ScrollArea][scroll-area] is

```scala
ScrollArea(
  scrollToTopWhen = model.scrollRequestId,
  onResize = Msg.ViewportResized
)(content)
```

Keep generic `onMount`, `onUpdate`, `onUnmount` and `afterCommit` callbacks
out of the view DSL. A modifier that accepts an arbitrary
`Element => Unit` would reopen the same path. Add a named operation when
a concrete interaction needs it. Keep widget-specific operations on the
widget until another component needs the same behavior.

**Component implementations** use a separate low-level API to bind a
controller to a host element. Keep this API out of the default view
imports and hide each controller behind its component. Give the controller
its host, typed inputs and a way to emit component events. The binding
maps events to application messages using the current handler. Keep the
application model, services and runtime out of the controller's interface.

Specify when each operation repeats. A resize observer stays connected
across updates and reports only changes after its initial measurement.
For scrolling, let `update` supply a fresh ID for each request. The
controller remembers the last handled ID so unrelated updates leave the
user's scroll position alone. A fresh ID scrolls again to the same target.
A new controller will replay a still-present request on remount. If that
would be undesirable, acknowledge the scroll with a message and clear the
matching pending ID in `update`.

Test the public contract by rendering the same inputs twice, changing
only the message handler, issuing a second scroll request and removing
the host. Verify one observer registration, delivery to the latest
handler, one scroll per request and no events after disposal.

### What may a controller own?

1. **Keep presentation state local.** A controller may retain measurements,
   layout coordinates, scroll offsets and widget instances across commits.
   If a value affects application decisions, report it through a typed event
   and let `update` decide what to store. Controllers cannot schedule renders.
2. **Give each DOM property one writer.** Document the elements and attributes,
   class tokens or individual style properties a controller writes. The
   renderer must preserve them across patches, including changes to other
   styles or classes on the same element. Avoid whole-attribute replacement
   on shared elements. Clear obsolete writes when ownership ends on a
   retained node.
3. **Allow a final observation during disposal.** While the host is attached,
   ScrollArea can emit `FinalScrollPosition` synchronously. Bind it to the
   outgoing Cotonoma ID so SectionTimeline saves the offset for the correct
   timeline. Queue the message until the runtime step completes. Ignore
   callbacks from the instance once disposal finishes.
4. **Separate work that survives DOM replacement.** Keep application
   transitions in `update`, one-off work in `Cmd` and ongoing subscriptions
   in `Sub`. Give resources shared by a preview and a command an owner whose
   lifetime covers both uses.

## Can the current effects migrate?

A static audit of Desktop UI production Scala sources at `ae359254` found
60 calls to `useEffect` and four to `useLayoutEffect` across 16 files,
excluding the React bindings and tests. No call site appears to require a
public general-purpose effect hook. The proposed replacements still need
behavioral and performance tests. Counts include both hooks. SelectCotonoma
accounts for three layout effects and ScrollArea for one.

| Component | Calls | Proposed migration |
| --- | ---: | --- |
| [BrowserShell][shell] | 14 | Split native resources, application events and DOM geometry as described below. |
| [EditorCoto][editor] | 10 | Move draft synchronization, IME transitions and delayed publication into fui. |
| MapLibre | 9 | Own the map instance and synchronize camera, markers, focus and popups after initialization. |
| [ScrollArea][scroll-area] | 6 | Own scrollbar geometry, listeners, scroll requests and the final offset observation. |
| MarkdownEditor | 5 | Measure wrapped lines, align the gutter, restore selection and cancel composition timers. |
| Masonry | 3 | Measure items and apply positions through controller-owned styles. |
| SplitPane | 3 | Bind drag listeners, apply size requests and report size changes. |
| SelectCotonoma | 3 | Position the popup on commit, scroll and resize. Reveal the active row. |
| ModelessDialogFrame | 3 | Measure, center and constrain the panel during drag and viewport changes. |
| MermaidDiagram | 2 | Observe visibility and render into a dedicated host. Discard stale async results. |
| ImageViewer | 1 | Recompute image fit when the viewport changes. |
| ShiftToolButton (`components/package.scala`) | 1 | Monitor Shift while hovered and own the tooltip attribute. |
| InputFile | 1 | Prevent default document file drops while the input is mounted. |
| DocumentLayout | 1 | Observe viewport height and pin visibility. Own TOC height and the active class token. |
| ViewMessages | 1 | Preserve scrolling to the last entry on each committed update. |
| ModalNodeIcon | 1 | Pair object URL creation and revocation across preview and save. |

### Cases to prove before migration

**Measurement without a local render loop.** Masonry currently feeds measured
width back through React, then measures item heights and renders the layout
again. Let the renderer own item identity, order and content. Let the
controller set column widths, measure the resulting heights and write item
positions and container height. Check reflow cost and convergence when
images load or the container resizes. For MarkdownEditor, test fractional
line heights, wrapping and caret alignment after resizing.

**Delayed initialization.** MapLibre inputs can change before the map exists.
Retain the latest inputs and synchronize them when the current instance
becomes ready. Distinguish persistent marker state from one-shot requests
such as closing popups. Test replacement during initialization and ensure
late completion cannot mutate the replacement.

**Draft ownership.** EditorCoto uses three effects to track model values,
three to copy external changes into drafts, two to debounce publication
and two to clear timers. Prototype model-owned drafts and `Cmd.debounce`
under React first. Keep caret and selection handling in the input adapter.
Check typing latency, Japanese IME composition, blur, submit and external
reset. Reject delayed messages for superseded drafts or previous visits.

**Native WebView lifetime.** In BrowserShell, derive panel visibility in
`update`, issue navigation and theme changes through `Cmd`, and subscribe
to browser, scroll and selection events through `Sub`. Have controllers
report toolbar and slot geometry. Coordinate native attach, resize and
detach in a dedicated resource owner. Test suppression and reopening while
listener registration or attachment is pending, including cleanup of late
registrations.

**Shared object URLs.** ModalNodeIcon creates a URL in `update`, revokes it
in preview cleanup and also reads it during asynchronous cropping. Test
replacing or closing the preview during a save. Either give the crop command
its own scoped URL from the blob or retain the shared URL until both users
release it.

## Where should the current `useState` values live?

A static audit at `ed6db2a2` found 43 calls to `useState` in 14 Desktop UI
production Scala files and no calls to `useReducer`, excluding React
bindings and tests. The table proposes owners for the values. Several
calls currently serve more than one purpose.

| Component | Calls | Proposed migration |
| --- | ---: | --- |
| [BrowserShell][shell] | 11 | Model actual and draft URLs, loading, back/forward availability, errors and both panel flags. Measure toolbar height in the controller. Check whether the two unread state values for title and selection can be removed while preserving native updates. |
| [EditorCoto][editor] | 5 | Model summary, content and name drafts and the two composition flags. Test the input boundary below. |
| MermaidDiagram | 5 | Observe visibility in the controller. Decide who owns render status, source mode, expansion and action feedback together with the view that displays them. |
| SelectCotonoma | 3 | Supply a stable, unique ARIA list ID per instance. Model menu navigation and coordinate text with the input adapter. |
| ImageViewer | 3 | Keep measured fit and pan/zoom in the controller. Decide where to track the open viewer. |
| Masonry | 3 | Keep width and layout in the controller. Remeasure directly and remove the measurement counter. |
| SplitPane | 2 | Track live size and drag status in the controller. Report size changes to the owner for persistence. |
| MarkdownEditor | 2 | Keep measured line heights in the controller and drop the remeasurement counter. |
| MapLibre | 2 | Synchronize inputs when the map becomes ready and let the controller own the zoom class. |
| ShiftToolButton | 2 | Track hover and Shift locally to update the tooltip. |
| ModelessDialogFrame | 2 | Keep position and dimensions with the mounted panel while only its layout uses them. |
| FixedAspectCrop | 1 | Preview the crop locally and publish the committed area to the model. |
| InputFile | 1 | Let drag events toggle the controller-owned `drag-active` class. |
| [PartsCoto][parts] | 1 | Preserve independent disclosure state for each occurrence of a Coto. |

### When must the browser and model agree?

**Text input.** A synchronous DOM commit still leaves a delay between an
input event and [Runtime][runtime] processing its message. SelectCotonoma
currently hides old options while local text differs from the caller's
query. Distinguish the live DOM value, the last edit processed by fui and
the query that produced the options. Test rapid edits with delayed results
and an intervening unrelated commit. Stale options must be unselectable.
For both SelectCotonoma and EditorCoto, verify that an older model value
cannot overwrite composition or move the caret, and that an intentional
external reset still takes effect.

**Pointer input.** FixedAspectCrop already separates a drag preview from
the area used for saving. Preserve the starting crop on pointer down,
update the preview on movement, restore it on cancellation and publish
the final area on release. Preserve keyboard commits too. For SplitPane,
check which consumers need live resize events before deferring updates
until release.

### Who owns component-specific UI state?

Some choices change which children exist. Putting every choice in the
application model makes callers track widget internals and their lifetime.
Building each branch imperatively inside a controller duplicates the
renderer and loses declarative Scala views. Keep this decision open and
test three cases before adding any renderer API.

- **CollapsibleContent.** Show the same Coto in the timeline and pins.
  Opening one occurrence must leave the other alone. A Coto ID alone
  cannot identify the state. Preserve the choice across keyed moves and
  use the initial `opened` value on a fresh mount. Try native `details`
  and `summary`. Measure the cost of keeping hidden children mounted,
  including observers and diagrams that currently disappear on collapse.
- **MermaidDiagram.** Render several diagrams in one Markdown block.
  Keep loading, failure, preview, source, expansion and copy/save feedback
  declarative and independent per diagram. Test changing the source or
  theme while rendering and removing a diagram before completion. A late
  result must never update a different instance.
- **ImageViewer.** Compare a viewer selected by the enclosing model with
  a native dialog per preview. Verify close and focus restoration, reset
  pan and zoom on reopening, and check what happens when the source
  preview disappears while the dialog is open.

Start with browser behavior where it preserves the interaction. For
structural changes, prototype a small model and pure transitions composed
into the enclosing fui model. Compare the caller code, instance keys,
cleanup, transition tests and render cost against the following candidate.

### Candidate API for local UI state

Consider a `localState` VNode for presentation choices that belong to one
mounted instance and can disappear with it. Keep decisions shared across
widgets or driving application effects in the fui model. Even a complex
gesture can stay local if its only consequence is how the widget appears.

```scala
def localState[S](initial: => S)(
    view: (S, (S => S) => Unit) => VNode
): VNode

def collapsible(summary: VNode, details: => VNode): VNode =
  localState(false) { (opened, update) =>
    div()(
      button(onClick := (_ => update(!_)))(summary),
      Option.when(opened)(details)
    )
  }
```

The braces show where the state is available and which subtree a toggle
would rebuild. A reusable widget is an ordinary Scala function. It needs
no component registration, props class or local message type. Passing
`details` by name also lets the caller defer building a large subtree
until it opens. Since each state boundary occupies a place in the tree,
the renderer can match it without tracking hook call order or maintaining
a global current component.

Group related values in one immutable case class so a single transition
can change several fields. For example, expanding a diagram could also
switch back to the preview.

```scala
case class DiagramUi(showCode: Boolean = false, expanded: Boolean = false)

localState(DiagramUi()) { (state, update) =>
  div()(
    button(onClick := (_ => update(s => s.copy(showCode = !s.showCode))))(
      if (state.showCode) "Diagram" else "Source"
    ),
    button(onClick := (_ => update(_.copy(showCode = false, expanded = true))))(
      "Expand"
    ),
    diagramContent(state.showCode, state.expanded)
  )
}
```

As transitions grow, extract pure methods on `DiagramUi` and test them
without a DOM. The same API then accepts calls such as `update(_.expand)`.

Evaluate the pure initializer once per mount. Store the value on the
mounted node and apply each pure transition to its latest state. A parent
render supplies a fresh view closure without resetting the value. Separate
or nested nodes can have independent lifetimes, including in conditional
branches. Preserve state on keyed moves and reset it on replacement.
Define a stable node kind that distinguishes incompatible state types at
the same position. Scala type erasure makes the bare signature above
insufficient to guarantee safe reuse.

Provide no local effect watchers, `Cmd` or `Sub`. A callback can still
capture `update` in Scala.js. Review uses for application work such as
fetching data into widget state, even when the updater itself is pure.

### What should an event handler be allowed to do?

Start the prototype with typed `Event => Unit` handlers. A click has an
explicit trigger, and the handler can call `preventDefault()` or
`stopPropagation()` during native event delivery. Keep the distinction
between a presentation change and an application request visible at the
call site.

```scala
button(onClick := (_ => update(!_)))("Details")
button(onClick := (_ => dispatch(Msg.Delete(id))))("Delete")
```

The first handler submits a local transition. The second lets application
`update` decide whether to issue a command. A `Unit` handler can also
start a fetch directly, so review handlers for the same bypass as
controllers. Compare two more restrictive alternatives before committing
to the public API.

**Elm-style messages.** With `VNode[Msg]` and `Attr[Msg]`, the renderer
could dispatch a prebuilt value such as `onClick := Msg.Save`. Views could
omit `dispatch` and map child messages with `child.map(Msg.Child.apply)`.
For input events, `onInput := Msg.TextChanged.apply` would receive only
the extracted string. Scala accepts any `String => Msg` here, including
one that performs I/O. Only the prebuilt click value removes the need to
run user code to construct the message at event time. Routing every local
toggle through messages would add a local message type and an update
function even for a Boolean. They could still share the runtime queue.

**Messages and local actions.** Keep `onClick := Msg.Save` and also allow
`onClick := update(!_)`. In this variant, `update` builds an action that
pairs a mounted target with an `S => S` transition. The renderer submits
it when clicked. This avoids per-widget messages but adds action routing
and still relies on pure Scala transitions by convention. Both declarative
variants need a way to express synchronous browser behavior. Compare them
on a disclosure toggle, a nested button that stops propagation and a
SelectCotonoma key press that conditionally prevents the default action.

### How would local updates cooperate with the fui Runtime?

[Runtime][runtime] currently serializes application messages through a
`Queue[IO, Msg]`. One option to test is an internal queue entry for either
an application message or a transition addressed to a mounted instance.
This keeps one update loop. A local step would rebuild and commit only
the affected subtree, including its controller lifecycle, without running
application commands or reconciling subscriptions. The public `Msg` type
would stay unchanged. Resolve these questions before adopting the API.

- **Ordering.** When one handler calls both `update` and `dispatch`, can
  the enqueue path preserve call order? Test both orders and two rapid
  toggles. Defer events raised during commit until the current step ends.
- **Identity.** If a parent moves or replaces a child before its transition
  runs, target the original mount. Use current inputs after a move. Drop
  work for disposed instances even when a new instance reuses the key.
- **Skipped views.** Can a local update reach a child beneath a memoized
  parent? Verify the next root patch sees the updated subtree and preserves
  its state without rebuilding unrelated siblings.
- **Shutdown and errors.** Test pending updates during root teardown and
  route failed transitions or commits through runtime error handling.

## What should replace refs?

A static audit at `569a2269` found 33 direct calls to `useRef` and 24 to
`useDomRef` in 14 Desktop UI production Scala files, excluding the React
bindings and tests. The counts cover call sites. ImageViewer's dialog
callback and Flipper's raw list ref are additional lifecycle cases.

| Component | `useRef` | `useDomRef` | Proposed migration |
| --- | ---: | ---: | --- |
| [BrowserShell][shell] | 12 | 2 | Separate native resource state from URL editing and toolbar/slot measurements. |
| [EditorCoto][editor] | 8 | 0 | Revisit six previous/current model mirrors and two timers when moving drafts and debounce into fui. |
| MarkdownEditor | 3 | 5 | Coordinate textarea, highlight, line numbers, surface and measurement layer. Retain pending selection, IME guard and timer in the input adapter. |
| [ScrollArea][scroll-area] | 1 | 5 | Bind root, viewport, content and both tracks. Keep drag state in the controller. |
| SplitPane | 2 | 2 | Track separator position and live size together. Measure the container and size the primary pane. |
| ImageViewer | 1 | 2 | Keep pan origin during capture and measure viewport and image together. |
| SelectCotonoma | 1 | 2 | Guard key handling during composition and position the popup against the field. |
| ModelessDialogFrame | 2 | 1 | Keep drag and resize sessions with the panel. Move bounds reads out of view construction. |
| MapLibre | 2 | 0 | Own the map instance and last reported bounds in the controller. |
| DocumentLayout | 0 | 2 | Bind the document root and TOC for observation and sizing. |
| FixedAspectCrop | 1 | 0 | Keep the pointer ID and starting crop until release or cancellation. |
| MermaidDiagram | 0 | 1 | Observe the host for visibility. |
| Masonry | 0 | 1 | Measure items under the layout host. |
| ViewMessages | 0 | 1 | Bind the end marker as the scroll target. |

### Which state owner should an interaction use?

| Owner | Choose it when | Update behavior |
| --- | --- | --- |
| fui model | Other views or application decisions depend on the value, or it must survive a remount. | A message drives `update`, with explicit commands and subscriptions. |
| Proposed `localState` | A mounted instance needs to change its declarative subtree, such as opening details. | A pure transition requests a subtree update coordinated with the runtime. |
| Private controller fields | The next native event needs the value immediately, or it tracks a DOM resource. | A write takes effect synchronously and schedules no render. |

Keep a general mutable cell out of the view DSL. Reading one during view
construction creates a dependency that the renderer cannot track. For
example, BrowserShell reads `editingRef` to choose the displayed URL. Model
the editing transition explicitly. Let the native resource owner handle
attachment, pending resize and late completions. Test a reopen during
close and a resize arriving while another resize is in flight.

A single interaction can span owners. MarkdownEditor must suppress the
Enter that confirms Japanese IME input even if `compositionend` arrives
first. Keep the immediate guard through the current event turn and cancel
its timer on restart or disposal. Let fui decide when to publish the draft.
Restore a pending selection only after the corresponding text reaches the
textarea. Test a superseding edit before that commit.

### Candidate API for typed DOM references

Use the host directly for a single element. For a widget with several
cooperating elements, give the component private typed names for its parts.
The view can mark an element with a name. Only the mounted controller
receives a resolver. The following sketch uses ScrollArea's root as the
host and shows two of its four child references.

```scala
private object Parts {
  val viewport = ElementRef[dom.html.Div]()
  val content = ElementRef[dom.html.Div]()
}

def body(children: Seq[VNode]): VNode =
  div(ref := Parts.viewport)(
    div(ref := Parts.content)(children*)
  )

private class ScrollController(host: dom.html.Div, refs: MountedRefs) {
  def refresh(): Unit =
    for {
      viewport <- refs.get(Parts.viewport)
      content <- refs.get(Parts.content)
    } updateBars(host, viewport, content)
}
```

`ElementRef[A]` is an immutable identifier with no DOM access. Check the
element type at binding. Scope `MountedRefs.get[A]` to one controller
instance and return `Option[A]` for conditional children. Two nested
ScrollAreas can reuse the same names. Reject duplicate bindings within
one instance. Neither view construction nor a shared identifier should
retain a mounted element.

Resolve all parts before controller mount or update. Preserve bindings
on keyed moves. When a child disappears or is replaced, detach observers
from the old element and expose the new binding or `None` before the
retained controller updates. Test this on a local subtree commit as well
as a root commit. On whole-widget removal, keep final measurements
available during disposal, then invalidate the resolver and release its
references.

Check two cases beyond the hook counts. Pair ImageViewer's `showModal()`
on mount with `close()` on disposal, including a keyed move between them.
Flipper reads list geometry before child mutations. Compare a retained
snapshot with a pre-mutation measurement when layout changes between
commits. Resolving the list after commit alone cannot recover its old
geometry.

## Who owns event listeners?

A static audit at `f279d1db` found eight `useCallback` calls and no
`useMemo` calls in Desktop UI production Scala sources, excluding React
bindings and tests. Five callbacks serve native listeners and three feed
event attributes. None serve solely to skip child renders.

| Component | Native listeners | View event attributes |
| --- | --- | --- |
| SplitPane | Document `onMouseMove` and `onMouseUp` | `onMouseDownOnSeparator` |
| [ScrollArea][scroll-area] | Viewport `onScroll` | None |
| ModelessDialogFrame | Document `onMouseMove` and `onMouseUp` | `startDragging` and `startResizing` |

Two dependency mismatches suggest regression tests. SplitPane registers
document listeners when `vertical` or `reverse` changes. Changing only
`onResizing`, `onPrimarySizeChanged` or `onResizeEnd` can leave an older
handler installed. ModelessDialogFrame's `startResizing` captures
`onFocus` but omits it from its dependencies. These are risks identified
by inspection. Neither failure has been reproduced in the WebView.

Keep ordinary Scala functions in views. Omit a public `useCallback` API
and callback dependency arrays. Separate the identity of the registered
JavaScript function from the handler that should receive the next event.

**Renderer.** Own one binding per mounted event attribute. For example,
the renderer could keep the following object across patches.

```scala
private final class EventBinding[E <: dom.Event](initial: E => Unit) {
  private var handler = initial
  val listener: js.Function1[E, Unit] = event => handler(event)
  def update(next: E => Unit): Unit = handler = next
}
```

Register `listener` when the attribute appears. Update `handler` on both
root and `localState` commits. Preserve the binding on keyed moves. Remove
the listener when the attribute disappears or the element is disposed.
Rebind if the target, event type or registration options change. Keep
the exact JS function and original capture flag for removal. Converting
a Scala function to JS twice can produce distinct references.

**Controller.** Own listeners installed for a widget's DOM interactions,
including document drag listeners. Keep a stable JS listener per
registration and read current typed inputs and private gesture state at
event time. For example, changing ScrollArea's threshold or notification
handler should update the next scroll calculation without resubscribing.
Detach from the old viewport on replacement and release remaining
registrations on disposal.

Test each owner by changing only the callback and firing one event.
Assert one delivery to the new handler, none to the old one and no extra
registration. Repeat across a keyed move and check for silence on the
old target after replacement or removal. Include a drag spanning a commit.
A skipped view cannot supply a fresh closure, so include captured values
in the reuse decision or route events through a stable address.

## How can Scala replace React Context?

A static audit at `b4aad67f` found two React contexts in Desktop UI
production Scala sources, excluding bindings and tests. These uses need
no provider registry or consumer subscriptions in the renderer.

| Context | Provider sites | `useContext` calls | Proposed replacement |
| --- | ---: | ---: | --- |
| `SplitPane.splitPaneContext` | 1 | 2 | Pass layout arguments directly to Primary and Secondary. |
| `ImageViewer.labels` | 2 | 1 | Supply `ImageViewer.Labels` through Scala `given` and `using`. |

**SplitPane.** All nine call sites already give the parent both pane
descriptions. The parent can pass `vertical` and `reverse` directly to
the two child views. Only Primary uses `primarySize` and neither child
uses `setPrimarySize`. Let the controller apply the live primary size.
The current effect reads `vertical` but depends only on `primarySize`.
Test switching axes at the same size and clearing the old width or height.

**ImageViewer.** Main supplies labels around the application and the
standalone browser wraps its timeline. Bind labels where [PartsCoto][parts]
builds content in both applications. Scala resolves contextual arguments
at the call site, so wrapping an already constructed timeline cannot
provide labels to its children. Pass them along both paths, through
`sectionMediaContent` and `ImageViewer.zoomable` for images, and through
`sectionTextContent`, `Markdown` and `MermaidDiagram` for diagrams.

```scala
// In the application view that constructs the content
given ImageViewer.Labels = context.i18n.text.imageViewer

// In ImageViewer
def apply(url: String, alt: String, close: () => Unit)(
    using labels: Labels
): VNode
```

Declare `using ImageViewer.Labels` on intermediate helpers that forward
the value. This keeps reusable components independent of `cotoami.Context`
and makes the dependency visible in their signatures.

**Invalidation.** Contextual arguments have no automatic change notification.
Include labels in the reuse checks of every lazy boundary that can skip
their propagation, even when the Coto is unchanged. Refresh the view
closure of retained `localState` nodes without changing their keys. In
both applications, switch languages with an image or diagram open. Verify
that control labels and accessible names update while the dialog stays
open and preserves pan and zoom.

## Where the current UI spends work

[Runtime.scala][runtime] processes messages sequentially. For every update,
including one that returns the same model, it stores the model and calls
`render(program.view(model, dispatch))` before running commands and updating
subscriptions. React can combine render requests, but any Scala view code
evaluated before the call to `root.render` has already run. Functional component
bodies can run later, during React rendering.

[Main.view][main] builds the top-level UI with the model available as a
`given Context`. The [React facade][react] wraps nodes, converts collections
to JavaScript arrays, unwraps children and creates React elements. A custom
renderer could avoid some of these allocations. Their actual cost depends on the
optimized Scala.js output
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
on stale state. A local transition can update a mounted child independently
of its parent. Preserve its current state across an equal parent render.
If the parent also displays that state, lift it into explicit shared inputs.

## Implementation sequence

### 1. Capture the existing behavior

Step 1 is complete when the keyed Timeline regression suite runs against
React, the release measurements and interaction budgets are recorded,
and the WebView record distinguishes observed behavior, known failures
and untested cases. Preserve the original React revision and fixture for
comparisons. Replay the same message sequences against later backends,
checking visible text, emitted messages, focus, selection and node identity.

The [Step 1 record](scala-js-virtual-dom/step1.md) meets these conditions.
The [React baseline](scala-js-virtual-dom/react-baseline.md) includes
exploratory write timings and frame proxies. Use them to choose experiments.
Apply the [performance protocol](scala-js-virtual-dom/performance-checks.md)
when comparing builds. Collect more samples or traces if the evidence
cannot resolve a performance or rollout question.

Prioritize [native Japanese IME checks](scala-js-virtual-dom/webview-checks.md#japanese-input)
on the original React build before evaluating editor changes. Use the
[IME trace](scala-js-virtual-dom/ime-trace.js) for diagnostics. Carry the
[remaining WebView checks](scala-js-virtual-dom/step1.md#open-checks)
into regression testing for the affected views. Verify interaction parity before switching each affected view.

### 2. Test improvements under React

Use the release measurements to choose expensive views. Try opt-in
memoization in the local React facade with explicit inputs, including
repository entries and labels passed through `using`. In Cotoami, prototype
model-owned EditorCoto drafts and debounce. Add regression tests for the
SplitPane and ModelessDialogFrame callbacks identified in the audit.
Keep these experiments small and measure each change separately.

The [Step 2 record](scala-js-virtual-dom/step2.md) covers the optimized
React baseline, including the difference between updating an article
toolbar and reparsing its body. Selection can affect every toolbar.
Use the same no-op and modal policies in renderer comparisons. Keep
native IME checks open before changing editor ownership.

Use optimized React as a second baseline alongside the original release.
Record which improvements transfer to the new renderer and which depend
on React. Continue to the standalone renderer even if React meets every
budget and the experiments resolve the identified maintenance issues.

### 3. Build a minimal standalone renderer

[Step 3 record](scala-js-virtual-dom/step3.md) documents the standalone
implementation and optimized WKWebView probe. When moving a focused
range, rotate intervening siblings to preserve focus and selection.

Add `marubinotto.vdom` alongside `marubinotto.fui` under
`cotoami_desktop/ui/src/main/scala`, with matching tests under
`cotoami_desktop/ui/src/test/scala`. Keep Cotoami fixtures and React
compatibility adapters separate from the renderer. Start with eager views.
Keep production `Program` and `Runtime` unchanged through step 8.

1. Define immutable empty, text, element and group nodes. Retain the familiar
   [HTML DSL][html] syntax where practical. Separate attributes, properties,
   styles and handlers. Keep DOM references and cleanup functions in a
   separate mounted tree owned by one root with `render` and `unmount`.
2. Mount and remove before implementing reuse. Represent groups with start
   and end anchors so empty groups can grow and keyed groups can move as a
   unit. Test nested groups, adjacent text and repeated unmount.
3. Reuse compatible nodes by sibling key or, for unkeyed children, original
   position. Reject duplicate sibling keys in development. Replace on key,
   kind or tag change. Index old keyed children once, place matches in new
   order and dispose unmatched entries. Test prepend, deletion, reversal and
   same-key tag changes. Compare generated edit sequences with fresh mounts
   for output and separately assert identity and disposal counts.
4. Patch only changed values and remove stale styles and attributes. Treat
   `value` and `checked` as live properties. Compare with the DOM before
   writing. Map text edits to native `input` and test checkbox and select
   changes separately.
   Use `EventBinding` to replace callbacks without accumulating listeners.
   Verify bubbling, cancellation and delivery to the latest model.

Use the UI project's serial jsdom tests for DOM operations. Verify focus and
selection after moves, IME, layout and animation in the desktop WebView.

### 4. Add controllers and typed DOM references

The [Step 4 record](scala-js-virtual-dom/step4.md) covers both standalone
and React-hosted WKWebView probes. The implementation uses closed typed
part factories and checks HTML tags at resolution. A controller-only
change keeps the element and its children. The old controller releases
its own writes before patching the element. The eager renderer detects
controllers during reconciliation to skip both post-write traversals
on ordinary trees. Revisit this shortcut before skipping subtrees.

Attach a controller by stable kind to an element. On removal or replacement,
dispose descendants before parents while still attached. After all DOM writes,
mount new controllers and update retained ones with current inputs, children
first. A move preserves the controller. Release listeners, timers, observers
and animations exactly once. Queue messages raised during commit until the
current runtime step completes. Test the trace including dispatch from mount,
replacement, root teardown and late callbacks from disposed instances.

In Cotoami, mount each example through a React ref on an empty host. Pass
current inputs and dispatch after each React commit and unmount the nested
root on cleanup.
Only the nested renderer writes descendants. Keep this bridge one-way.
Removing the host adapter should restore the React path.

Start with ViewMessages scrolling to one element. Use SplitPane to test
dragging, controller-owned styles and stable listeners reading fresh inputs.
Then use ScrollArea to resolve typed child references before controller
updates. Replace the viewport and verify observer cleanup. Switch timelines
and verify one final offset for the outgoing ID, with no late scroll events.

### 5. Prototype `localState` and update ordering

The [Step 5 record](scala-js-virtual-dom/step5.md) narrows the sketch to
a stable Local.Kind[S] with an explicit enqueue destination. Keep it
experimental for independently mounted, conditional content. Prefer
native disclosure for inexpensive descendants and model selection for
shared decisions. Rebuild part maps across the root, then notify only the
updated branch and its ancestors. The test FIFO establishes synchronous
offer order. The [Step 9 integration](scala-js-virtual-dom/step9.md) checks the real dispatcher.

Start with CollapsibleContent. Compare native disclosure and an enclosing
model with the proposed state node. Test independent occurrences, nested
state, keyed moves, incompatible state types and updates after disposal.
Refresh the parent-supplied view closure while retaining local state.

Use a shared test queue in the UI tests to serialize application messages and
local transitions. Exercise both orders from one handler, two rapid toggles
and a parent replacing the target before delivery. Verify that a local
commit updates affected controllers and typed references without running
application commands or reconciling subscriptions.

Try ImageViewer and MermaidDiagram in the WebView. Check focus restoration,
source changes and late completions after removal. Give imperative diagram
writers exclusive ownership of their host's descendants. Record whether
the examples justify retaining `localState` and which ordering guarantees
need verification against the real runtime in step 9.

### 6. Test browser behavior with focused examples

Reproduce the following interactions in the desktop WebView before
extending the renderer API. A small example for each is sufficient.

- **SelectCotonoma and MarkdownEditor.** Defer conflicting writes during
  IME composition. Test delayed search results, keyboard navigation, focus,
  caret restoration, wrapped lines and scroll alignment.
- **Masonry.** Check layout convergence after resize and image load. Patch
  a renderer-owned style and verify controller-owned positions survive.
- **Flipper.** Retain previous geometry and measure again after commit.
  Test rapid prepends and layout changes between commits to determine
  whether a pre-mutation read is necessary.
- **MapLibre.** Change inputs during initialization and replace the host
  before completion. Verify current inputs win and old resources are freed.

[Step 6 evidence](scala-js-virtual-dom/step6.md) supports keeping the eager
API. For opted-in live editors omit the value binding for the whole mount.
Use visit and revision acknowledgements. In the attached WebView an unchanged
anchor moved after a local sibling update and needed explicit invalidation.
For FLIP, an earlier sibling changed list-relative geometry by 60 CSS px
within one root patch. Sample before the first mutation when exact continuity
matters. Keep that read in the fixture until a real caller demonstrates the
need for a renderer phase. Physical Japanese IME remains open.

### 7. Compare a real timeline subtree under React

Use the bridge from step 4 to port a Cotoami timeline slice with Markdown,
images and controls. Compare optimized React, eager VDOM and, where traces
justify reuse, lazy VDOM on the same workload. Include bridge costs.
Check repository-only edits, permission changes and language switches.
Preserve an open Mermaid viewer across theme changes. If using local
state, update it beneath a skipped parent and verify the next root patch.

Use the [decision criteria](#experiments-and-decision-criteria) to
identify fixes needed before switching the subtree. Keep the React path
available for comparison during integration.

[Step 7 measurements](scala-js-virtual-dom/step7.md) support keeping the
optimized React Timeline. At 200 rows, skipping body construction reduced
hosted first-select medians from 16–19 ms to 6 ms against 4 ms for React
in synchronous slice replays. Row-only reuse missed on selection. Even
complete construction hits still visited the mounted tree. Keep the
renderer eager pending a bounded retention design, matched interaction
coverage and release measurements. The test-only caches must not cross
speculative renders or migrate into the runtime.

### 8. Optimize rendering before runtime integration

The [original Step 8 work order](scala-js-virtual-dom/step8-plan.md) covers 8A–8D.
Step 7 saved view construction but still patched 10,201 nodes on an
unchanged 200-row submission. Test whether skipping reconciliation can
close the gap with optimized React without retaining old models.

1. **Skip unchanged subtrees.** Start with the body and article separately,
   then nest them using the existing React predicates. Reuse belongs to a
   mounted occurrence. Preserve local updates, moves and controller lifetimes.
2. **Measure controller traversal.** Time reference resolution, ancestor
   discovery and final notifications. Limit walks only where the savings
   justify the extra bookkeeping.
3. **Test finer inputs.** Use structural sharing to limit repository
   invalidation. Apply equivalent selectors to React and include their cost.
4. **Choose which optimizations to retain.** Compare correctness, performance, retained
   memory and maintenance cost. Keep eager rendering available. Record the
   evidence for retaining or rejecting each optimization before considering
   runtime integration.

**8A–8D decision — retain mounted reuse and continue migration.** The
[measurements and retention audit](scala-js-virtual-dom/step8.md)
support opt-in mounted reuse for explicit inputs. Keep eager callers
and the existing controller traversal. At 200 rows nested reuse cut
first selection to 5 ms from 15–17 ms, against 4 ms for React.
Broad body inputs retained 20 model generations in a 20-row edit
cycle. Projecting dependencies improved single edits in both renderers
but increased selection costs. Keep whole-model reuse out of the runtime.
Use Step 9 to verify real delivery and commit ordering. Keep the production
Timeline on React until its input lifetimes, native interactions and
latency budgets have been verified.

#### 8E–8H. Reduce renderer overhead before Step 9

The [follow-up](scala-js-virtual-dom/step8-followup.md) completed the
[8E–8H work order](scala-js-virtual-dom/step8-followup-plan.md). Keep
one renderer change. For equal lengths, check all sibling keys and
compatible kinds before writing. On success patch in reverse and reuse
the mounted occurrence vector. On mismatch use the original keyed and
positional algorithm. A matching slot still performs normal patching,
including live control repair, controller work and callback replacement.

At 200 rows paired direct nested first selection went from 5 to 4 ms
and edit from 4–5 to 3 across three sets. Direct eager synchronous
select slowed by 1–2 ms in paired runs. Round trips corroborated the
nested gains. Clear alone was inconclusive. Leave Fields, public collections,
application predicates and controller traversal unchanged. The remaining
cost of deferred construction versus DOM work, actual JSC allocations,
GC, physical IME, D4, FLIP and release performance remain open. The
whole-model retention findings still rule out copying the measured
nested inputs into production.

### 9. Integrate the renderer with the local fui runtime

[Step 9](scala-js-virtual-dom/step9.md) and its
[WebView evidence](scala-js-virtual-dom/step9-results/) integrate both
root types with one Cats Effect loop. Existing React programs retain
their entry points. Browser.mountWith takes a resource-owned renderer
and a factory that receives a local enqueue function. The dispatcher
preserves callback order. Direct effect producers share the same FIFO
at admission. Each live local step updates its branch without running
application update or subscription reconciliation.

The VDOM adapter commits DOM, parts and controllers synchronously before
command scheduling. React still returns a render request. Neither path
guarantees a suspended effect will see its originating tree. Put mounted
reads in controllers, especially pin scrolling and traversal retries.
Admission closes before teardown. A partially failed commit is fatal.
[Steps 9F–9I](scala-js-virtual-dom/step9-followup.md) continue connected
cleanup after exceptions, journal unpublished acquisitions and separate
the public handle from session state. External resources still depend
on their own disposers. The [attached measurements](scala-js-virtual-dom/step9-followup-results/)
show 3 ms median and 4 ms p95 to drain 50 lightweight events. At 200
rows, eager construction alone took 11 ms median. Nested edit rebuilt
one body but still constructed 200 rows inside reconciliation. Investigate
row construction and retained inputs before changing scheduling.

Keep the application and Timeline on React. The measured reducer picks
prebuilt inputs. Recheck real application costs and remove whole-model
retention before considering production reuse. Do not infer paint or
native input behavior from frame callbacks.

**Root comparison, 2027-01-02.** The [two candidate entries](scala-js-virtual-dom/step10-results.md#9--両ルートの独立リンクとデスクトップ検証)
now link separately without static React imports. Set both
`COTOAMI_VDOM_DESKTOP_ROOT=1` and `COTOAMI_VDOM_BROWSER_ROOT=1` for a
full comparison build. The default retains React and the footer trial.
`COTOAMI_VDOM_PATH=0` restores the React path on rebuild. Native IME and
release lifecycle checks remain open before dependency removal and DSL-2.
Revisit performance after migration.

[Steps 9J–9N](scala-js-virtual-dom/step9-readiness.md) recommend one
reversible trial under React, the selectable path text in AppFooter.
Keep the React fallback and a single owner per slot.
[Step 10A](scala-js-virtual-dom/step10-results.md) uses VDOM for the footer path by default.
Set `COTOAMI_VDOM_PATH=0` for React. The existing flex child hosts
one text root. The trial adds 11,148 bytes to the uncompressed main chunk
and requires layout-effect cleanup and tests of both builds. Twelve
WebKit layout pairs and release history checks matched. [Unlocked reruns](scala-js-virtual-dom/step10-results.md#unlocked-rerun-at-49d958fe)
passed both interaction modes and completed through 1,000 posts on both
builds. At 200 posts, selection p95 was 34 ms on React and 36 ms on the
trial using frame proxies. Both reached 33 ms for typing. The sync
timeout did not recur. Both reopened and released their database handles
on exit. The [manual clipboard check](scala-js-virtual-dom/step10-results.md#manual-clipboard-check)
passed for Station 19 on both builds. The user also confirmed equivalent VoiceOver
output on both builds.

[Step 10B](scala-js-virtual-dom/step10-results.md#10b--message-action-and-footer)
trials a single root for both footer children via `COTOAMI_VDOM_FOOTER=1`.
The existing Toggle enters the application queue once per activation.
Desktop checks passed for opening, closing and reopening the panel.
The full footer adds 5,888 uncompressed bytes over the path-only build.
[Two release runs](scala-js-virtual-dom/step10-results.md#release-replay-hold)
lost the expected draft publication on edit 68. The typing-only diagnostic
passed on both builds and an instrumented full run also completed.
The [10B follow-up](scala-js-virtual-dom/step10-results.md#10b-draft-follow-up)
fixed a reproducible late acknowledgement race in the React editor.
Both release variants completed one set through 1,000. P6 burst proxies
at 20 and 200 were 33/33 ms for path only and 32/33 ms with the footer.
Keep the full footer opt-in pending attribution and paint evidence.
[Step 10C](scala-js-virtual-dom/step10-results.md#10c--message-entries-and-connection-details)
trials message rows and connection disclosure contents separately.
Together they add 8,159 uncompressed bytes over the same revision's
path-only build. Reusing the scroll content ref and native details host
keeps the DOM shape, but requires two implementations and lifecycle
checks for each. Desktop release and paint checks remain open.
The panel shell, header, search field and application roots remain on React.
The [read-only dialog trial](scala-js-virtual-dom/step10-results.md#10c--read-only-dialog)
uses `COTOAMI_VDOM_NEW_PASSWORD=1` for a single body root (+6,967 bytes
over its default build). The shared React shell retains the header and
stack behavior. Both WebKit builds preserved selection and left Escape
and backdrop clicks without dismissal. Native copy and accessibility
checks remain open.
The [selection dialog trial](scala-js-virtual-dom/step10-results.md#10c--selection-dialog)
uses `COTOAMI_VDOM_SELECTION=1` for the heading and optional clear action
(+6,945 bytes over its default build). The shared close button retains
focus when another dialog covers Selection. The two temporary hosts
can be consolidated once rich previews and list motion move together.
The [pane header trials](scala-js-virtual-dom/step10-results.md#10c--independent-pane-headers)
use `COTOAMI_VDOM_FLOW_HEADER=1` for focused navigation and
`COTOAMI_VDOM_SEARCH_HEADER=1` for the executed query. Together they
add 7,515 uncompressed bytes. Both builds passed attached WebKit
history and resize checks. Keep Desktop D4 open for the navigation
trial. Input, scrolling and article ownership stay with React.
The [10C navigation and dialog trials](scala-js-virtual-dom/step10-results.md#10c--navigation-stock-and-dialogs)
use `COTOAMI_VDOM_NAVIGATION=1` for navigation, pin and traversal controls
and `COTOAMI_VDOM_DIALOGS=1` for dialog actions, lists and profile panels.
The eight 10C flags together add 8,711 uncompressed main-chunk bytes
relative to the path-only build at this revision. Grouped content refs
preserve the React scroll owner and let a parent own its status and
navigation rows without nested hosts. The cost is maintaining both view
descriptions until the remaining article, input and overlay dependencies
are ready. Native disclosure and repository-controlled switches need no
new local queue. The [fresh-profile comparison](scala-js-virtual-dom/step10-results.md#10c-fresh-profiles-and-stacked-dialogs)
found 18–19 ms p95 for Repost DOM changes in both builds. Opening Stock
remounts the split pane. Reopening the password dialog after confirmation
cancellation restores the value with focus on the document body. Keep
these trials opt-in pending paint, accessibility and lifetime evidence.
[DSL-1](scala-js-virtual-dom/step10-results.md#dsl-1) shares HTML tags,
attributes and typed native handlers across the migrated views. The
[HTML DSL](../../cotoami_desktop/ui/src/main/scala/marubinotto/vdom/html.scala)
keeps the existing child and modifier model. In a 200-row WebKit edit
probe the median / p95 to observed DOM change stayed at 17 / 18 ms with
fewer tag and field descriptors. Dynamic Markdown tags and prebuilt
Timeline tool fields remain deliberate exceptions. Keep qualified names
until DSL-2 after 10G. SVG requires namespace-aware rendering.

The [first 10D list](scala-js-virtual-dom/step10-results.md#10d--first-main-window-timeline)
is opt-in with `COTOAMI_VDOM_TIMELINE=1`. Main uses the existing runtime
for local work and keeps the React scroll owner. One keyed list replaces
all posts inside it. The [10D follow-up](scala-js-virtual-dom/step10-results.md#10d--prepend-invalidation-and-webkit-teardown)
moves hidden repost destinations out of render inputs and resolves them
on delivery. At 200 rows the saved prepend builds one shell. Median / p95
of the second-frame proxy fell from 78 / 88 to 66 / 73 ms against the
current React list. At 20 rows the prepend and edit tails grew. The [Desktop input and display study](scala-js-virtual-dom/step10-results.md#10d--desktop-input-cost-and-displayed-frames)
reduced sampled 20-row prepend and edit proxy p95 to 46 and 51 ms.
One weak lookup reuses stable rows and requires a dependency audit when
the projection changes. At 200 rows, edits allocated 450 instead of 1,000
inputs of each kind on average. The final trial adds 55,162 main JS bytes.
The [repeated display study](scala-js-virtual-dom/step10-results.md#10d--repeated-display-and-animation-lifetime)
observed prepend p95 of 55.7 and 79.4 ms at 20 and 200 rows.
Both list hosts now cancel completed effects and detach their document
timeline. No sampled objects survived in 104 ordinary WebKit visits after
the fix. The earlier sporadic runtime and DOM retention remains unexplained.
In separate 200-row probes, cumulative V8 heap growth and total pauses fell,
while per-collection p95 rose from 0.9 to 1.8 ms. WebKit inspector GC
intervals also fell. In the [Desktop commit and ownership study](scala-js-virtual-dom/step10-results.md#10d--desktop-commits-and-ownership),
P5 matching commit p95 passed at both sizes (7 and 14 ms for the candidate).
At 200 rows the candidate made about 1.9 times as many measured Scala.js
constructor calls during selection. A detached Desktop visit survived
allocation pressure. In the isolated probe a callback sharing the release
scope could retain the host, but that alone did not retain rows.
The [selection and heap follow-up](scala-js-virtual-dom/step10-results.md#10d--selection-construction-and-heap-paths)
reuses non-selection actions and article details while preserving the
New Ito change on 199 rows. Revisit this split if those subtrees ever
read selection state. At 200 rows, measured constructor calls fell from
244,093 to 109,523 on selection and matching commit p95 fell from 14 to
12 ms. In a separate V8 selection probe, median total GC pauses fell
from 283 to 100 ms per 100 pairs. Desktop snapshots traced a detached
viewport to ScrollArea layout cleanup and an article to Root listener
cleanup. After releasing both references, a viewport still briefly had
an internal WebKit root. The [post-cleanup measurements](scala-js-virtual-dom/step10-results.md#10d--post-cleanup-display-and-sustained-visits)
put all 120 candidate P3/P4/P8 operations below 100 ms at the 90% tile
threshold. All tracked detached DOM samples cleared during idle after
80 visits, but late post-exit WebContent footprint remained elevated.
The [editor follow-up](scala-js-virtual-dom/step10-results.md#10d--editor-actions-and-uninstrumented-visits)
isolates editor visibility from unrelated actions and details. Revisit
that split if they start reading the editor state. At 200 rows median
constructor calls on save fell by 29%, still 17% above React. Without
constructor hooks or weak samples, WebContent footprint after 80 visits
and 75 seconds idle was 38 MB higher in the candidate run. The [repeated comparison](scala-js-virtual-dom/step10-results.md#10d--repeated-footprint-live-samples-and-incremental-inputs)
reuses inputs at unchanged positions while the previous weak batch survives.
Audit Batch alongside Resolver for changes to dependencies, including
missing parents, repost originals, room labels and loaded permissions.
At 200 rows median body input construction per save fell from 400 to one.
Some saves still resolved the full list. Matching P5 commits and P3/P4/P8
display checks passed. After 80 visits and 75 seconds idle, two candidate
runs ended at 362 and 267 MB versus 254 and 253 MB for React. The
[same-process comparison](scala-js-virtual-dom/step10-results.md#10d--same-process-memory-breakdown-and-toolbar-reuse)
found more dirty and less reclaimable WebKit malloc memory in the high
run despite fewer outstanding bytes. The first post-GC JS snapshots
differed by only 1,817 shallow bytes. Sharing immutable tool fields and
icons reduced median constructor calls on save by 13% at 200 rows.
Keep row actions and localized labels current. The
[paired Desktop runs](scala-js-virtual-dom/step10-results.md#10d--paired-pressure-and-terminal-host-cleanup)
reproduced high footprint with both lists. Compare system compression
and WebKit reclaimability before attributing a difference to rendering.
MotionList now closes its root permanently on disposal to cut the path
from cleanup closures through Root to the detached host. Reusable
unmount still supports rendering again. All three marked old hosts
cleared in the follow-up heap recording. Keep Timeline opt-in during the transition. Proceed with Search and
other lists. Revisit matched high-state runs, allocation and GC pauses
after the full migration (2027-01-02 priority update).
[Desktop P7](scala-js-virtual-dom/step10-results.md#10d--desktop-p7-bursts)
met the 50 ms budget across three fresh launches per list. At 200 posts
candidate p95 was 12 ms versus 6–8 ms. Track extra commit work
for the post-migration review.
Browser still requires its own dispatch, visibility and navigation tests.

The [10E editor comparison](scala-js-virtual-dom/step10-results.md#10e--editorcoto-and-sectionflowinput)
keeps `COTOAMI_VDOM_EDITOR=1` opt-in. A delayed parent acknowledgement
rewound the React draft in the isolated test. Both release builds passed
synthetic J7. Physical IME, first paint, draft ownership and the remaining
React containers still need verification.

The [React follow-up](#react-fixes-after-step-9)
addresses the two reference failures.
Keep Timeline, editing, BrowserShell, the application root and React
removal behind their separate checks. A stable dispatch destination
materially reduced work. The [article follow-up](scala-js-virtual-dom/article-followup.md)
fixed the stale repost payload, graph state retention and FLIP origin in
test implementations. Preserve the single FIFO and current delivery policy.

#### React fixes after Step 9

The [original checks](scala-js-virtual-dom/step9-readiness-results/aee6f37a/checks/)
remain a pre-fix record. Repeating the same dedicated macOS release
driver on a fresh copy (check-9123121) gave the following results.

- J7 synthetic Ctrl+Enter and Cmd+Enter during composition saved zero
  rows. Immediately after confirmation and after 500 ms, each saved
  the correct Japanese text exactly once. The database contained four
  new rows and no changes to the original posts. Physical J1–J7 remain
  open. See [EditorImeSpec](../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/EditorImeSpec.scala).
- D4 returned from details at 350 px and opened the other timeline at
  zero. Read the viewport during layout cleanup before React removes it.
  A prior jump must not override restoration on remount. See
  [ScrollRestoreSpec](../../cotoami_desktop/ui/src/test/scala/marubinotto/react/ScrollRestoreSpec.scala).
  The asynchronous horizontal reveal check remains separate.

### 10. Migrate Cotoami incrementally and remove React

Expand the migrated subtree from leaves toward the root, keeping [BrowserShell][shell] and the
editor until focus, caret, Japanese IME and repeated teardown checks pass.
When reopening an editor for the same Coto, use a fresh visit ID as its
key to reset DOM resources. Check the visit ID in the application update
to reject stale responses as described in the
[Feature removal decision](removing-fui-feature.md).
Switch the application root when all descendants can render independently
of React. Remove the bridge and React dependencies after a production build,
dependency audit, full UI tests and WebView replay confirm the new path.
Repeat those checks with React removed and rerun the release measurements
against the original and optimized React baselines.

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
4. **Assess readiness for each switch.** Report where the renderer
   beats, matches or trails both React baselines by operation and size.
   Require interaction parity, resource cleanup and the agreed latency
   budgets. Investigate material regressions and address blockers before
   switching the affected view. Use the results to prioritize improvements
   and sequence the rollout.
5. **Assess the design separately.** Document which hook interactions
   became pure transitions, which ordering guarantees are explicit and
   which behaviors still need browser tests. Weigh those gains against
   the cost of maintaining the renderer and its adapters. Record these
   trade-offs even when timing results are mixed.

Report median and 95th-percentile input-to-paint latency, missed frames,
article render counts, allocations and garbage collection. Use traces to
separate Scala view construction, component rendering, DOM commits, layout
and paint. Timing `root.render` alone misses deferred React work. Use the
predefined interaction budgets to assess user-visible performance.

[runtime]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala
[parts]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/PartsCoto.scala
[main]: ../../cotoami_desktop/ui/src/main/scala/cotoami/Main.scala
[react]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/react/React.scala
[html]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/react/html.scala
[timeline]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/SectionTimeline.scala
[content]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/PartsCoto.scala
[packages]: ../../cotoami_desktop/ui/package.json
[editor]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/EditorCoto.scala
[shell]: ../../cotoami_desktop/ui/src/main/scala/cotoami/browser/BrowserShell.scala
[scroll-area]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/components/ScrollArea.scala
