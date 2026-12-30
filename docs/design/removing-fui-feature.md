# Removing Feature from marubinotto.fui

**Status** — Proposal. Cotoami uses [Program][program] directly. The Feature
API is still present in the framework.

Remove [Feature][feature], [FeatureSlots][slots] and [FeatureProgram][adapter].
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

The [Elm Guide on application structure][elm-structure] warns that
“Thinking in terms of components encourages you to create modules based
on the visual design of your application.” The same chapter recommends
giving each page its own model and update function. These recommendations
fit together. A page can have its own rules for loading, editing and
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

Keep `Program`, `Runtime`, `Browser`, `Cmd`, `Sub` and `RuntimeError`.
Remove the Feature composition API and its dedicated tests. Remove
`Transition` with it unless a caller needs its composition semantics
independently of child outputs.

Cotoami has no production Feature bindings to migrate. Removing the API
now would also simplify the [virtual DOM proposal][vdom], which currently
includes the Feature view interfaces in the renderer migration. If this
proposal is accepted, update that plan to cover the remaining interfaces.

Revisit framework support when multiple real callers share enough state,
message routing and lifetime rules that a common abstraction would make
their behavior easier to follow.

[program]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Program.scala
[feature]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Feature.scala
[slots]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/FeatureSlots.scala
[adapter]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/FeatureProgram.scala
[app-main]: ../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/AppMain.scala
[vdom]: scala-js-virtual-dom.md
[elm-structure]: https://guide.elm-lang.org/webapps/structure.html
[react-sharing]: https://react.dev/learn/sharing-state-between-components
[nested-tea]: https://discourse.elm-lang.org/t/commands-and-messages-from-to-child-models/7665/4
[runtime]: ../../cotoami_desktop/ui/src/main/scala/marubinotto/fui/Runtime.scala
