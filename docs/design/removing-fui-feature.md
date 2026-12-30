# Removing Feature from marubinotto.fui

**Status** — Implemented in Cotoami’s vendored copy of scalafui. Cotoami
uses [Program][program] directly. The discussion below describes the API
before its removal.

We removed [Feature][feature], [FeatureSlots][slots] and [FeatureProgram][adapter].
Keep the execution model in the framework and let each application decide
how to divide its code into modules.

## Which boundaries need to coincide?

One useful lesson from the Elm Architecture is to resist turning every
piece of a screen into a self-contained component. A single application
model and update loop still leave plenty of room for modularity. We can
group data by the invariants it must satisfy, organize updates around user
actions, split views by layout and manage subscriptions according to the
lifetime of the resources they use.

Consider selecting a Coto. The timeline might highlight the selection,
the details pane might show its contents and the graph might move focus
to the same Coto. The selection can have one owner and three readers.
If the action also changes navigation state or triggers a fetch, one pure
update function can describe the whole transition and return the command.
Each view can still live in its own module.

The important design choice is whether the boundaries of those views
should also determine where we define state, messages and updates.
For an interaction like selection, imposing a common boundary makes it
harder to see which changes belong together.

## When does a separate model earn its place?

The [Elm Guide on application structure][elm-structure] traces the appeal
of components to a familiar object-oriented design, “local state + methods”.
It warns that “Thinking in terms of components encourages you to create
modules based on the visual design of your application.” The same chapter
recommends giving each page its own model and update function. These
recommendations fit together. A page can have its own rules for loading, editing and
discarding data. The presence of a sidebar alone tells us very little
about which rules it owns.

Even within a component tree, state ownership can change with a single
requirement. In [React's accordion example][react-sharing], each panel
can initially decide whether it is open. Once opening one panel must
close the other, the accordion owns a single active index. The panels
remain useful as views. Their layout has stayed the same while the rule
governing their state has changed.

Apply that test to Cotoami. If the graph and timeline must agree on the
selected Coto, store the ID once and let both views read it. If the graph
also supports previewing a different Coto on hover, give the preview its
own state. Clearing the preview should leave the selection intact. That
is a useful transition to test even if the graph is never reused. A local
type and a few functions can express the rule without committing the
graph to the full Feature interface.

## What does Feature cost?

A Feature runs within the application's update loop. It gives a child
much the same shape as the application itself, with initialization,
updates, a view and subscriptions. Its type captures the additional
contract needed to compose it with a parent.

```scala
trait Feature[Input, Context, Model, Msg, Out]
```

`Input` supplies initial data. `Context` supplies current external data on
each call. `Out` lets the child report events to its owner without knowing
the owner's messages. `Transition` carries those outputs alongside the
new model and commands. Bindings and slots connect child state, messages,
views and subscriptions to the parent. `FeatureProgram` adapts the result
back to a `Program`.

These mechanisms buy independence from the host application. For a module
with a single host, that independence can be expensive to maintain. Suppose
a button in the details pane should open an application modal. The pane
can emit an output, and its owner can translate that output into a request
to open the modal. A reader must then follow both definitions to discover
what the button does. If the pane already belongs to Cotoami, its view can
dispatch the application's modal message directly.

The cost grows as a view needs more of its surroundings. Each new dependency
may require changes to a context type and its projection, or to an output
type and its handler. Much of that work exists to preserve the option of
using the view in another application. We should have a concrete use for
that option before paying for it.

## Where does the complexity go?

In the [Elm discussion on child models][reuse-motive], rupert suggests
that we often want “smaller more easily understood units” long before we
have a second use for one. That is a good reason to extract a function.
To decide whether to give it an independent interface, follow one change
through the whole application and account for the work on both sides of
the boundary.

### Adapting to different contexts

In [The Wrong Abstraction][wrong-abstraction], Sandi Metz argues that
“duplication is far cheaper than the wrong abstraction”. Each caller
with a slightly different requirement can add a parameter and another
branch to the shared implementation. Dan Abramov describes the cost in
[Goodbye, Clean Code][clean-code] after factoring out common resizing
logic in a drawing editor. “My code traded the ability to change
requirements for reduced duplication, and it was not a good trade.”
Different handles on different shapes later needed their own behavior.

Suppose clicking a Coto in a search result and clicking one in the
timeline both select it. Later, search should preview a result without
changing the current selection or navigation history. A shared row
Feature might acquire a mode in its context and separate outputs for
preview and selection. If the row only needs to display a Coto and
report a click, share the rendering function and let each caller supply
the message. The two actions can evolve independently.

### Keeping state consistent

The [Dear ImGui discussion of immediate mode][imgui] asks API designers
to “Minimize state synchronization.” A separate copy of the selected ID
in each pane would turn clearing the selection into a protocol that all
panes must follow, including panes mounted after the change.

Feature already allows a child to read the current selection through
`Context` without storing a copy. In that design the cost is projecting
the value through the hierarchy. Count that wiring separately from the
risk of stale copies. A single source of truth is compatible with either
renderer in the [virtual DOM proposal][vdom].

### Finding the behavior

The htmx essay [Locality of Behaviour][locality] asks how much we can
understand by “looking only at that unit of code”. For a change to row
styling, the row is a useful unit. For a change to navigation history,
the useful unit is the selection transition. A reviewer should be able
to find where the application chooses to record a visit and see which
actions reach that decision. Naming the action at the call site can
make this clear while keeping the implementation in one place.

## Does the parent make a decision?

In an [Elm discussion of nested update loops][nested-tea], neurodynamic
describes two common destinations for a child message, “just one level
or to the very top update function.” A list decides how to delete an
item, while a central error reporter may need to hear from any depth.
The distinction gives us a way to evaluate each `Out` handler.

Suppose an editor reports that the user requested a close. One host can
discard a temporary draft immediately. Another must ask for confirmation
if the draft has changed. Here the output names an intention and leaves
a real decision to the host. It also lets us test the editor without
knowing either host's policy. For an error that every intermediate owner
simply forwards unchanged, each layer adds another place to update when
the error type changes. An application message can reach the error
handler directly.

This distinction also matters when tracing effects. In [Feature.scala][feature],
the binding installs the child's new model, maps its command into the
parent's message type and folds the outputs through `onOutput` in order.
Each handler sees the preceding state changes and can add commands.
The [runtime][runtime] still executes the commands. The binding does
not wait for a child's command to finish before handling its outputs.

For example, if an editor requests a save and emits a close request in
the same transition, the host can close it before the save succeeds.
If closing depends on success, handle the save result explicitly. Test
that a failed save leaves the draft available and that a successful save
closes the intended editor. A child-only test that checks for a save
command cannot establish either property.

For AI-assisted changes, use the same review question. Ask which handler
decides to save, which decides to close and which test covers their
interaction. If the answers require tracing several forwarding layers,
consider moving the decision into one application transition. This is a
review heuristic. Its impact on AI-assisted development remains unmeasured.

## How much should stay local?

[AppMain][app-main] already demonstrates a useful middle ground. It defines
its own messages, wraps them in `AppMsg.AppMainMsg` and gives its update
function this signature.

```scala
def update(msg: Msg)(uiState: UiState): (UiState, Cmd[AppMsg])
```

The signature makes the scope of state changes easy to check. The function
can change only `UiState`, while its commands can produce any application
message. Local messages and application-wide effects work well together.

Choose the smallest interface that makes the behavior clear.

- Pass a view the values it displays and the messages or callbacks it needs.
- Keep a local message type when it helps readers understand a related
  group of actions. A simple button can use an existing application message.
- Pass an update function a slice of the model when the change is local.
  Give it the application model when several parts must change together.
- Give a reusable widget its own state and messages when it has meaningful
  behavior independent of its host. Ordinary Scala types and functions
  are enough to start.

Direct access to the application model can obscure dependencies if every
helper receives it. Narrow function signatures remain useful even when
the module itself is specific to Cotoami.

## Which problems survive removal?

[FeatureSlots][slots] distinguishes successive visits to a child using a
generation number. That solves a real problem. If a user closes an editor,
reopens it for the same Coto and then receives the first editor's delayed
response, the Coto ID alone cannot identify the intended recipient.
Where this can happen, include a visit or request ID in the message and
check it against the current model before applying the result.

Concurrent instances also need distinct subscription identities. Closing
one editor should release its subscription while the other keeps receiving
events. Test that behavior wherever multiple instances can coexist.
Extract shared helpers if several callers need the same guarantees.

## Scope of the change

We kept `Program`, `Runtime`, `Browser`, `Cmd`, `Sub` and `RuntimeError`
unchanged. We removed the Feature composition API and its dedicated tests,
including `Transition`, which had no independent callers. Cotoami had no
production bindings to migrate. The [virtual DOM proposal][vdom] now
covers the remaining interfaces.

Revisit framework support when multiple real callers share enough state,
message routing and lifetime rules that a common abstraction would make
their behavior easier to follow.

[program]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Program.scala
[feature]: https://github.com/cotoami/cotoami-remake/blob/21c57e297d376f281cff623862024d1c16ca4349/cotoami_desktop/ui/src/main/scala/marubinotto/fui/Feature.scala
[slots]: https://github.com/cotoami/cotoami-remake/blob/21c57e297d376f281cff623862024d1c16ca4349/cotoami_desktop/ui/src/main/scala/marubinotto/fui/FeatureSlots.scala
[adapter]: https://github.com/cotoami/cotoami-remake/blob/21c57e297d376f281cff623862024d1c16ca4349/cotoami_desktop/ui/src/main/scala/marubinotto/fui/FeatureProgram.scala
[app-main]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/AppMain.scala
[vdom]: scala-js-virtual-dom.md
[elm-structure]: https://guide.elm-lang.org/webapps/structure.html
[react-sharing]: https://react.dev/learn/sharing-state-between-components
[nested-tea]: https://discourse.elm-lang.org/t/commands-and-messages-from-to-child-models/7665/4
[runtime]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala
[reuse-motive]: https://discourse.elm-lang.org/t/commands-and-messages-from-to-child-models/7665/8
[wrong-abstraction]: https://sandimetz.com/blog/2016/1/20/the-wrong-abstraction
[clean-code]: https://overreacted.io/goodbye-clean-code/
[imgui]: https://github.com/ocornut/imgui/wiki/About-the-IMGUI-paradigm
[locality]: https://htmx.org/essays/locality-of-behaviour/
