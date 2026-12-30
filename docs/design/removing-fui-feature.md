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
