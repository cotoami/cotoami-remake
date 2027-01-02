# Step 10. Migrate Desktop UI from leaves to roots

This is the execution plan for [the renderer migration](../scala-js-virtual-dom.md).
Start from `f7ccff1a` on `scala-js-virtual-dom`. Record the actual starting
revision and review intervening changes before implementation. No production
switch is recorded here.

[Step 9 readiness](step9-readiness.md) supports a production trial of the
footer path alone. The subsequent React fixes for J7 and D4 belong in the
fallback. The [article experiments](article-followup.md) provide test cases
for 10D. Neither synthetic composition nor a timed article slice establishes
release parity.

**Priority update, 2027-01-02.** After the 6i/6j comparison, defer further
performance tuning and performance decisions until the migration is complete.
This supersedes timing gates throughout this plan, including list expansion,
root integration, dependency removal and DSL cleanup. Preserve measurements
and rollback points. Continue checking behavior, ownership, cleanup, native
integration and release builds. Record gaps and revisit performance after
migration before deciding release readiness.

| Batch | First deliverable | Condition for enabling it |
| --- | --- | --- |
| 10A | Footer path | Run the reversible trial now, then verify it in Desktop |
| 10B | Message button, then complete footer | Prepare tests now, enable after 10A passes |
| 10C | Messages panel, then independent dialogs and panes | Event delivery and teardown proven for the relevant controls |
| DSL-1 | Extend the VDOM HTML DSL and adopt it in migrated views | Start alongside 10D with React fallback intact |
| 10D | One complete Timeline | Article correctness, scroll, motion and representative release checks pass |
| 10E | Editor and BrowserShell, separately | Each passes its own native checks |
| 10F | Main and browser application roots | Every reachable descendant of the respective root can render without React |
| 10G | Remove React and transition code | Both roots pass the release suite with fallback still available |
| DSL-2 | Standardize application view syntax | Start after the React-free 10G release comparison passes |

Proceed to the next eligible batch after recording a pass. Keep a blocked
surface on React and continue independent work. A shared failure in dispatch,
ownership or teardown blocks all consumers of that mechanism. Prepare the
native fixtures and baseline runs during 10A so missing evidence is visible early.

## How to slice the work

Paths below are relative to [Desktop UI](../../../cotoami_desktop/ui/).
Scala application paths start at `src/main/scala/cotoami/`.

1. Create `step10-results.md` alongside this plan. Inventory the view trees
   from `Main.scala` and `browser/App.scala`, including empty/error branches,
   overlays, shared components, translated markup, external widgets and
   direct DOM calls. Search main sources for React imports, node types,
   hooks and root creation. Track each boundary, current owner, dependencies,
   test, fallback revision and outstanding checks. Update this list per batch.
2. Capture the current React behavior first. Add characterization tests,
   then a candidate behind a build-time choice at the smallest viable
   boundary. Keep the reference selectable for a fresh launch. Use the same
   model, update, subscriptions and commands. Never mount both alternatives
   into the same host or dispatch an action to both.
3. Separate adapter changes, individual surface conversions and default
   switches into reversible commits. After parity, move the boundary up
   and remove redundant nested hosts. Keep React parents until every child
   they need is available as a VNode. Avoid a root per row or control.
4. On a failure, reproduce on both builds, disable the affected candidate
   and replay the failing case on the fallback. Revert the switch commit
   if needed. Preserve the React fixes, fixtures and regression tests.
   Resume after the cause is fixed and the affected checks pass again.

## 10A. Prove the production bridge on the footer path

- Add a production adapter in `src/main/scala/marubinotto/react/` with a
  distinct name from the test-only `Bridge`. Reuse its layout-effect
  pattern. React owns the empty host. A single `marubinotto.vdom.Root`
  owns its children, renders the latest value on commit and unmounts
  on cleanup. Test repeated setup, updates, cleanup, remount and failure
  paths. Keep probes and generated sources out of the production link.
- In [AppFooter.scala](../../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/AppFooter.scala)
  change only `footer > div.browser-nav > div.path`. Pass `model.path` as
  escaped text. Keep the slot identity stable across pathname, search and
  hash changes. Preserve selectable text and ancestor events. Add no
  listener or application message. Leave the message peek on React.
- Extend `FooterReadinessSpec` to exercise the production adapter and both
  branches. Compare empty, escaped and long paths at 240 and 800 px.
  Inspect the wrapper as a flex item in `assets/css/app/_footer.scss`.
  Check clipping, width and sibling position with and without a message.
- In the release WebView navigate forward and back, change the route while
  an overlay is open, select and copy text, inspect VoiceOver output,
  tear down and reopen. Force the React branch and repeat. Enable the
  candidate only with matching content, layout, accessibility and cleanup.

## 10B. Deliver actions through the existing application loop

1. Convert the optional `model.messages.lastEntry` block in AppFooter.
   Preserve `message-peek`, category styling, icon, text and the native
   `button.open-messages-view.default`. Send `ViewMessages.Msg.Toggle`
   once through the current dispatch callback for each activation.
2. Test pointer, Enter, Space, Tab order, focus across updates, bubbling,
   replacement of the callback and category, disappearance and reappearance.
   Assert one toggle per activation and zero from detached controls.
   Verify the panel actually opens and closes in Desktop.
3. Collapse both leaves into one footer boundary. Repeat 10A including
   the long path with a visible message. Then port the selected-Cotos
   action in `subparts/AppHeader.scala` with its count, localized tooltip
   and selection dialog. Leave search input separate.
4. Inventory `ToolbarCoto`, `ToolbarReorder` and navigation actions.
   Move independent controls in small groups. Cover disabled controls,
   shortcuts and parent click suppression where applicable. Defer controls
   coupled to drag geometry, input focus or list identity to 10D or 10E.

## 10C. Move stateful views and consolidate boundaries

- Start with `ViewMessages` and `ViewConnectionStatus`. For each view list
  state, events and resources. Keep shared state in the application model.
  Use keyed local state for view-only transitions and controllers for
  listeners, observers, timers and external handles. Define when identity
  changes reset state and when it must survive a render.
- Before the first local transition, wire the existing runtime's
  `Local.Work` callback through `Browser.runWith` with `Renderer.react`
  while React owns the outer root. Test interleaved application and local
  messages in FIFO order, cancellation, stale work after remount and
  subscription cleanup. Keep one runtime per application instance.
- Port a read-only dialog, then the selection dialog and independent
  pane contents. Check Escape, outside click, focus entry and return,
  stacked overlays, reopen, resize and repeated disposal. Exercise P8
  in both directions. Keep forms with composition or native pickers pending.
- Work through `PaneStock`, `PaneSearch`, `PaneFlow`, navigation, pins and
  details by eligible child. Record dependencies on Timeline, editors,
  maps and native resources. Complete each parent when those dependencies
  pass. Verify no duplicate listeners or callbacks after closing the pane.

## DSL-1. Extend the view DSL while React is still available

Start now, before expanding 10D to more lists. This independent batch can
proceed while a surface or default switch is blocked. Keep DSL additions
and call-site conversions in separate commits from renderer changes,
migration boundaries and default switches. Record both DSL batches in
`step10-results.md`.

1. Compare `marubinotto/react/html.scala` with `marubinotto.vdom.html` in
   `marubinotto/vdom/html.scala` under `src/main/scala/`. Inventory tags,
   modifiers, events and child forms used by the application. Document
   deliberate differences and missing renderer support before 10G removes
   the reference. Preserve the familiar `tag(modifiers)(children)` and
   `field := value` forms without importing React into the VDOM DSL.
2. Add reusable names for common tags first, including `ul` and `li`.
   Cover the attributes, live properties, styles, typed events, optional
   children and collections needed by each upcoming batch before porting
   its views. Preserve key placement, escaping and modifier order. Verify
   namespace handling before exposing SVG tags. Track unsupported cases
   separately so they do not block independent HTML work.
3. Pilot on an existing list such as `NavNodes`, then convert migrated
   views by surface. Replace repeated `v.Tag("ul")` and local aliases with
   `v.ul`. Use the shared names for new views. Keep qualified imports where
   the two DSLs coexist and keep `VDomHost` at React-owned boundaries.
   Encapsulate direct `VNode.Element` and `VNode.Fields` construction in
   reusable helpers where practical. Preserve measured optimizations such
   as Timeline's shared tool fields and fresh per-row actions.
4. Compare the previous VDOM expressions and DSL equivalents in tests for
   DOM structure, identity, live values, event delivery and teardown.
   Exercise the React fallback and affected WebView checks. For hot paths
   compare construction counts, allocations and release timings before
   and after conversion. Before 10F, record remaining low-level uses and
   distinguish renderer requirements from import cleanup deferred to DSL-2.

## 10D. Migrate Timeline as a list

1. Repeat [the explicit generated-source lanes](article-followup.md#reproduction)
   before porting their contracts into production tests. Cover repository-only
   updates, hidden focused rooms in reposts, equal timestamps, reused IDs,
   permissions and translated content. Preserve stable dispatch and separate
   shell and body invalidation. At 200 rows a single isolated edit should
   rebuild one shell and body. Selection alone should rebuild no bodies.
2. Integrate one list in `SectionTimeline` with stable row keys. Test prepend,
   reorder, delete, delayed loading, filtering and room changes. Repeat
   retention checks over three rounds of 20 edits. Inspect retained runtime
   references, pending callbacks and released owners with heap evidence.
   Enumerable field scans alone cannot establish collection.
3. Replay D4 through details and back. Restore the same anchor and 350 px
   offset in the original fixture, start the other room at 0 and reject
   stale retries. Verify horizontal reveal after asynchronous loading,
   focus and cancellation after navigation.
4. For FLIP capture connected positions in a stable scroll container before
   the first root write. Compare final connected geometry including preceding
   sibling displacement. Cover image decode, local expansion, interruption,
   deletion and reuse. Skip invalid snapshots and reduced motion. Cancel
   animations on disposal. Keep the scheduler unchanged during comparison.
5. Compare the full release list including bridge cost, P3–P5 and affected
   P7/P8 paths. Check correctness and cleanup as the remaining lists
   migrate. Carry timing findings into the final review. Keep the prior list selectable as a unit.

## 10E. Verify editors and BrowserShell independently

- For `EditorCoto` and `SectionFlowInput`, preserve DOM identity during a
  visit. Allocate a fresh visit ID even for the same Coto on reopen. Key
  resources by visit and reject stale responses in update as specified in
  [the feature removal decision](../removing-fui-feature.md). Test draft
  sync, caret, selection, paste, undo, blur, shortcut ordering and disposal.
- Repeat synthetic J7 on both builds. During pre-edit expect zero submits.
  Test immediate and 500 ms post-confirmation shortcuts separately for
  Ctrl and Cmd. Verify exactly one correct persisted Japanese text per
  intended submit. Run physical Japanese J1–J7 using [WebView checks](webview-checks.md)
  on the fixed reference and candidate. Require P6 and P7 evidence.
- For BrowserShell compare native child bounds on resize, pane changes and
  hide/show. Exercise navigation, history, URL updates, focus transfer,
  subscriptions, close/reopen and late native callbacks. Verify native
  resources are released once. Test file pickers and other external
  widgets in their owning surfaces before closing the inventory.

## 10F. Switch the roots

[Comparison status](step10-results.md#9--両ルートの独立リンクとデスクトップ検証)
covers the two opt-in roots, isolated linking, Desktop checks and rollback.
Run `sh src/test/js/check-roots.sh` in the UI directory to repeat the
individual links. Keep the defaults until the native release checks pass.

Finish deferred parents through AppBody, AppMain and both entry points.
Audit translated fragments including `ModalNodeIcon_inputImage` for eager
React construction. Verify each candidate entry can link independently
of React. Switch `Main.scala` and `browser/App.scala` in separate commits
using `Browser.runWith`, `Renderer.vdom` and the existing program lifecycle.
Replace the browser's empty `ReactDOMClient.createRoot` branch as well.
Check startup, deep links, empty state, history, runtime errors, shutdown
and repeated mounts. Run the full release comparison and rehearse fallback
to the preceding build before removing any remaining compatibility code.

## 10G. Remove React and repeat the release decision

Move lasting behavioral assertions to VDOM tests before retiring bridge
and comparison suites. Preserve historical reproduction instructions with
their revisions. Delete fallback branches, adapters, unused React facade
and runtime entry points. Remove React packages from `package.json` and
refresh `yarn.lock`. Audit direct and transitive dependencies, Scala.js
imports and emitted production chunks for both entries. Resolve any
remaining React requirement before declaring removal complete.

Repeat clean installation, full tests, production builds, WebView replay
and release measurements. Compare against 10F and both historical baselines.
If removal regresses behavior or performance, revert the removal batch
and retain the verified 10F build.

## DSL-2. Standardize application views after React removal

Keep the verified 10G revision as the comparison point. By then 10F and
10G must have retired React-owned hosts, including `VDomHost`. Do not mix
this source cleanup into the dependency removal or its measurements.

1. Replace coexistence-only aliases and prefixes with
   `import marubinotto.vdom.html.*` where unambiguous. For example,
   write `ul(className := "nodes")(nodes.map(n => li()(n.name)))`.
   Retain explicit qualification for genuine Scala name conflicts.
2. Revisit the DSL-1 inventory. Remove redundant local tag definitions and
   compatibility helpers. Keep `VNode` as a view result type. Confine raw
   tag strings and field assembly to the DSL or focused helpers, documenting
   any remaining application exceptions and the evidence for them.
3. Audit both entry points for React imports, hosts and dependencies.
   Publish representative view examples and the remaining exceptions.
   Run Scala and Node tests, production builds and affected WebView and
   release comparisons against 10G. Finish when ordinary views use the
   shared DSL and the checks show no behavioral or material performance
   regression. Revert a failing conversion independently of React removal.

## Verification and evidence

Run the affected suites and the following checks from Desktop UI for each
production switch. Preserve `dist/.gitignore` across Vite builds.

```sh
sbt test
node --test src/test/js/*.test.js
node_modules/.bin/vite build
git diff --check
```

While the bridge exists, run `sh src/test/js/interactions.sh` and
`sh src/test/js/interactions.sh bridge` for adapter changes. Repeat
[compatibility and bundle checks](step9-followup.md#reproduction) for
affected entries. Record replacements for retired checks. Ordinary tests
do not cover the generated article lanes. Check the final working tree
for generated files and verify production excludes diagnostic probes.

Build Desktop with `cargo tauri build` from `cotoami_desktop/tauri`. Follow the
[release protocol](performance-checks.md) with disposable offline copies,
serial foreground runs and identical inputs. Compare original React
(`c0a4f673`), optimized React (`dfd872dd`), the fixed reference and candidate.
Start with P5/P7/P8. Run all P1–P9 before and after dependency removal.

| Scenario | p95 at both 20 and 200 posts |
| --- | --- |
| P3 prepend, P4 edit, P8 open and close separately | 100 ms each |
| P5 selection, P7 publication to matching commit | 50 ms each |
| P6 typing | 33 ms |

Use first paint for the other budgeted endpoints. Record P6 frame intervals
over 50 ms as counts and fractions per burst. Report P1/P2/P9 and 1,000
posts as diagnostics. Report median, p95, missed frames, construction counts,
allocations and GC. Investigate material regressions even within budget.
Keep DOM-only measurements separate from paint evidence.

Save sanitized traces and reports under `step10-results/<revision>/<batch>/<run>/`.
Retain failed attempts. Exclude databases, private paths and bundles.
For each batch record the builds, environment, command results, manual
observations, missing evidence, decision, rollback and next eligible work.
Missing hardware or paint data leaves the affected check open. Finish by
updating the parent design with measured trade-offs, remaining browser
tests and maintenance costs. Summarize decisions in Japanese.
