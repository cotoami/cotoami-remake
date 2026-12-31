# Step 3 work order — Build a standalone Scala.js virtual DOM renderer

Execute this plan in the `cotoami-remake` checkout. Take over the Cotoami
Desktop migration from the completed React experiments. Design, implement,
test, document and commit **Step 3 only**. Stop when the completion checklist
below is satisfied. Step 4 requires a separate instruction.

## Start here

1. Check the working tree and recent commits. Work on `scala-js-virtual-dom`.
   Step 2 ended with a clean tree at `f4c9a086`. Preserve subsequent work.
   The migration uses one PR. Commit coherent increments locally. Do not push.
2. Read the [overall design](../scala-js-virtual-dom.md), especially the
   behavior to preserve, fui boundaries, effects, state ownership, references,
   listeners, structural sharing, implementation sequence and decision criteria.
   Read the [Step 1 record](step1.md), [Step 2 decisions](step2.md),
   [performance protocol](performance-checks.md), [WebView and IME checks](webview-checks.md)
   and [React behavior baseline](react-baseline.md).
3. Inspect the source and tests listed below, plus representative application
   views using keys, fragments, events and form fields. Check the actual
   Scala.js build and test configuration before choosing APIs.
4. Briefly explain the proposed design, important trade-offs and implementation
   order to the user **in Japanese**. Then proceed autonomously through
   implementation, verification, documentation and commits. Do not stop at
   a proposal. Use English for documentation, verification records and code
   comments. Use Japanese for all user communication, including the final report.
5. Create `docs/design/scala-js-virtual-dom/step3.md` for the execution record.
   Record decisions, rejected alternatives, evidence, limitations and open
   questions as you go. Update the overall design where evidence warrants it.
   Keep this plan separate from the record of what actually happened.

Keep all migration source, tests, documentation and commits in this repository.
Develop shared libraries directly in `cotoami_desktop/ui`. Do not inspect,
modify, synchronize with or add a dependency on `../scalafui`. Porting shared
changes to that project is separate work.

## Goal and boundaries

The decision to replace React and React DOM with a synchronous Scala.js
renderer integrated into fui stands. Evaluate performance independently
from Scala state ownership, explicit transitions and effect ordering,
pure Scala testability, removal of Hooks, and clearer responsibilities
between the application and renderer. Include maintenance costs. Winning
every metric is unnecessary. Resolve serious regressions before switching
the affected views.

Build an **eager, standalone** renderer in Scala 3 and Scala.js using
scalajs-dom. It must run without React, React DOM, another virtual DOM
library, fui or Cotoami application code. Keep the existing React path
working. Separate application fixtures and compatibility adapters from
the renderer. Use ordinary Scala functions for view composition.

**Leave production fui Program and Runtime unchanged through Step 7.**
Do not port production components, change EditorCoto, switch the actual
Timeline or remove dependencies in this step.

Defer controllers, typed DOM reference APIs, a React host bridge,
`localState`, lazy views, memoization and runtime integration. Do not
implement ordered Hook slots, effect dependency arrays, a provider registry,
synthetic event propagation, frame scheduling, concurrent rendering,
Suspense, SSR or hydration. Avoid speculative abstractions. Use a concrete
interaction and a failing test to justify new behavior. Treat API sketches
in the design as hypotheses and document any revisions.

## Source map

Paths below are relative to [the Desktop UI](../../../cotoami_desktop/ui).

| Purpose | Files or directories |
| --- | --- |
| New independent implementation | `src/main/scala/marubinotto/vdom/` |
| New renderer tests | `src/test/scala/marubinotto/vdom/` |
| Existing DSL and event conventions | `src/main/scala/marubinotto/react/` — `React.scala`, `Events.scala`, `html.scala`, `PropsEncoder.scala` |
| Runtime contracts to understand | `src/main/scala/marubinotto/fui/` — `Program.scala`, `Runtime.scala`, `Cmd.scala`, `Sub.scala` |
| Shared scenarios | `src/test/scala/marubinotto/rendering/` — `TimelineFixture.scala`, `TimelineScenarios.scala` |
| React comparison and mount harness | `src/test/scala/marubinotto/react/` — `ReactSpec.scala`, `ReactTimelineSpec.scala`, `TimelineMemoSpec.scala` |
| Queue and effect regression tests | `src/test/scala/marubinotto/fui/RuntimeSpec.scala` |

## Evidence to carry forward

Step 1 established the keyed fixture, a 1,000-post Desktop database,
WebView observations, synthetic composition tests, P1–P9 probes, recorder
overhead checks and original React release measurements. Step 2 established
optimized React as a second baseline. Its commits, newest first, are
`f4c9a086` (results), `dfd872dd` (replay), `c79b59e2` (draft prototype),
`4b9fae18` (callback fixes), `7ffb850a` (Timeline and redundant requests)
and `2a33466f` (opt-in Scala props comparison).

Step 2 passed 140 Scala tests, 16 JavaScript tests, normal UI and Tauri
release builds, the three-size replay and 18 independent write sessions
with database verification. Preserve these results for later comparison.

| Median ms, original → optimized | 20 posts | 200 posts | 1,000 posts |
| --- | ---: | ---: | ---: |
| P3 prepend | 49 → 43 | 100 → 83 | 291 → 191 |
| P4 edit | 56 → 42 | 102 → 65 | 361 → 165 |
| P5 select | 33 → 33 | 32 → 33 | 109 → 41 |
| P5 deselect | 33 → 34 | 33 → 33 | 139 → 35 |
| P6 input | 25 → 25.5 | 25 → 25.5 | 25 → 25.5 |
| P7 draft replacement | 9 → 4 | 27 → 5 | 98 → 8 |
| P8 open | 33 → 33 | 33.5 → 34 | 104.5 → 34 |
| P8 close | 33 → 34 | 33 → 33 | 98 → 33 |
| P9 no-op | 2 → 0 | 4 → 0 | 17 → 0 |

P3–P6 and P8 are frame proxies. P7 ends at commit and excludes debounce.
P9 ends at submission or the skip decision. Zero is below clock resolution.
Use the first replay set of each build and three write trials per cell.
See [original replay](step1-results.csv), [original writes](step1-writes.csv),
[optimized replay](step2-results.csv) and [optimized writes](step2-writes.csv).
Do not repeat the large application benchmarks in Step 3. The real Timeline
comparison belongs in Step 7 or later.

- Building views and parsing Markdown can dominate before DOM reconciliation.
  Step 2 separated article and body reuse. Selection can affect every toolbar
  while leaving all bodies unchanged. Eager construction must still preserve
  compatible DOM nodes.
- IDs alone cannot determine reuse. Related repository data, authors,
  permissions, selection, language, theme, local date, time zone, open
  dialogs and dispatch can change behavior. Leave explicit lazy inputs for
  later work.
- Step 2 stabilized dispatch, suppressed unnecessary modal close commands
  and opted into skipping an identical model with an empty command. Keep
  those policies intact. Frame coalescing was deferred.
- SplitPane and ModelessDialogFrame exposed stale callbacks. Preserve
  listener identity while replacing the logic that reads the latest model.
- The test-only EditorCoto prototype used an owner and revision to reject
  obsolete deliveries. Per-edit root updates and asynchronous input remain
  unresolved. Production retains local drafts. Avoid unnecessary DOM writes.

## Implementation sequence

### 1. Define immutable nodes and a small HTML DSL

Define empty, text, element and group nodes. Specify sibling keys, nested
children and conditional content. Keep attributes, properties, styles and
event handlers distinct. Keep DOM handles, installed listeners, cleanup
functions and mutable mount state in a separate root-owned mounted tree.
Explain the representation and ownership choices.

Keep the existing DSL familiar where practical. Aim for type-safe events
and targets, text and numeric children, options and sequences, concise
migration and few unnecessary allocations. For example, explore this syntax
without treating it as a fixed API.

```scala
div(className := "timeline")(
  header()(h1()("Timeline")),
  posts.map(post => articlePost(post))
)
```

Implement only the HTML surface needed for the renderer tests and fixture.
Full HTML and SVG coverage can wait.

### 2. Mount and remove before implementing reuse

Give one root ownership of one DOM subtree. Provide creation, synchronous
`render` and `unmount`. On successful return from `render`, DOM writes for
that call must be complete. Specify how existing container children,
empty output, independent roots, repeated unmount and render after unmount
are handled. Test teardown and resource release.

Mount and remove every node kind. Test adjacent text and nested elements.
Use start and end anchors for groups so an empty group can grow, shrink
back to zero and move as a keyed range without extra HTML wrappers.
Exercise nested groups and complete subtree removal.

### 3. Reconcile children and preserve identity

Match keyed children by sibling key and unkeyed children by original
position. Define mixed-list behavior. Replace incompatible key, kind or
tag combinations. Detect duplicate sibling keys during development.
Index old keyed children once, place matches in new order and dispose
unmatched entries exactly once. Avoid repeated linear searches. Defer
minimum-move algorithms until measurements justify them.

Test unchanged renders, text edits, append, prepend, middle insertion,
deletion, arbitrary reorder, reversal, same-key tag changes, key changes,
group moves and replacement, empty transitions, mixed lists and duplicate
keys. Assert node identity and disposal independently of final output.
Check that unchanged renders avoid unnecessary DOM mutations.

### 4. Patch DOM values and forms

Patch changed attributes, properties and individual styles. Define removal
and reset semantics. Cover boolean attributes, class mapping, `data-*` and
`aria-*`. Remove stale renderer-owned styles while preserving unrelated
styles written by another owner.

Treat `value` and `checked` as live properties. Compare the target with
the current DOM before writing, even when old and new VNodes agree.
Test text inputs, textarea, checkbox and select. Cover model updates,
resynchronization after user edits, redundant setter suppression, focus,
caret and selection. Use native `input` for text edits and verify checkbox
and select change delivery separately. Document composition conflicts
that require later browser work.

### 5. Bind native events

Use the design's `EventBinding` approach. Keep the registered JavaScript
function stable and replace its current callback. Preserve the exact
reference needed by `removeEventListener` across Scala-to-JavaScript
function conversions. Remove bindings when handlers disappear or nodes
are replaced or disposed.

Test registration, latest-model delivery, callback replacement on the
same node, absence of duplicate calls, removal, bubbling,
`stopPropagation`, `preventDefault`, `target` and `currentTarget`.
Exercise detached nodes to verify cleanup.

### 6. Replay common scenarios and generate edit sequences

Implement a renderer-specific adapter such as `VDomTimelineSpec.scala`
using the existing Timeline fixture and shared scenarios. Run the same
assertions under React and the standalone renderer. Keep existing React
expectations intact. Cover initial output, add, edit, remove, reorder,
selection, conditional controls, emitted messages, identity, focus, text
selection and unmount.

Generate reproducible sequences combining inserts, deletes, moves,
reversals, text and attribute changes, tag changes and group edits.
After each operation compare the observable DOM with a fresh mount of
the same VNode in a separate root. Check identity and disposal counts
separately. Record a fixed seed or replayable operation history on failure.
Prefer the existing test stack where sufficient.

## Verification

Use the project's serial ScalaTest and jsdom setup. Restore window,
document and other globals after each test, including failures. Run focused
tests during development and the full suite before completion. From the
repository root, with diagnostic environment flags unset, run:

```sh
cd cotoami_desktop/ui
sbt test
node --test src/test/js/render-metrics.test.js
yarn run build
```

Verify that optimized Scala.js actually links and exercises the renderer.
An unused library can disappear through dead code elimination. Use an
optimized test or isolated test entry point as appropriate. Record the
exact commands, coverage and any limitations. Do not wire the renderer
into production just to keep it reachable.

When a Desktop bundle is needed, run the following from the UI directory
after building the UI:

```sh
cd ../tauri
cargo tauri build --bundles app --config '{"build":{"beforeBuildCommand":""},"bundle":{"createUpdaterArtifacts":false}}'
```

Use a small standalone WebView example where necessary to verify browser
behavior, especially focus and selection after DOM moves, native form
events and composition. Separate jsdom evidence from WebView observations.
Record any unverified layout, animation or native input behavior. Keep
native Japanese IME checks J1–J7 on original React as the highest-priority
manual follow-up. Synthetic events cannot verify OS candidate selection.
D4 (Timeline scroll reset after returning from details) and synthetic J7
(Ctrl/Cmd+Enter submitting pre-edit text) are known React defects. Leave
them outside this step and do not encode them as required behavior.

Use small fixtures to check DOM work for unchanged renders, prepend,
edit, deletion and moves. Distinguish view construction, VNode allocation,
comparison, DOM operations, handler updates and browser layout or paint.
Avoid interleaved layout reads and writes. Keep instrumentation lightweight.
Label build modes and avoid interpreting jsdom timings as browser latency.

## Completion checklist and final report

Before declaring Step 3 complete, verify every item below.

- [ ] The independent eager renderer, immutable nodes, mounted tree, small
      DSL and synchronous root lifecycle work for all four node kinds.
- [ ] Keyed, unkeyed and mixed reconciliation, anchored group ranges,
      identity, compatible reuse, replacement and cleanup have passing tests.
- [ ] Attributes, properties, individual styles, live form fields and
      native event binding satisfy the tests above.
- [ ] Shared Timeline scenarios pass on both backends. Generated edits
      match fresh mounts and independently verify identity and disposal.
- [ ] Existing and new tests and the normal release build pass. Record
      optimized renderer verification separately from the application build.
- [ ] The Step 3 record documents design choices, alternatives, complexity,
      DOM work, verification commands, results, limitations and open issues.
      Update the main design if needed. Explain any unavailable checks.
- [ ] Review the final diff and working tree. Commit all task changes in
      coherent units within this checkout. Preserve unrelated work. Confirm
      production Program and Runtime are unchanged and no later step began.

Report in Japanese. Include the architecture, VNode and mounted tree
representations, DSL and root usage examples, reconciliation algorithm
and complexity, key and identity rules, DOM value and form behavior,
event replacement and cleanup, rejected designs and reasons, test and
build results, DOM operation evidence, separate jsdom and WebView coverage,
remaining risks, lessons for later steps, document paths and commit list.
Identify concrete blockers if any requirement remains unmet.

**Stop after Step 3. Do not push or begin Step 4.**
