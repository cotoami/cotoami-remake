# Step 7 work order — A real Timeline slice under React

Execute **Step 7 only** in the cotoami-remake checkout on
`scala-js-virtual-dom`. Design, implement, test, measure, document and
commit locally. Keep the existing migration PR. Do not push, switch the
production Timeline or start Step 8.

## Question and deliverables

Can a Scala.js Timeline slice preserve the behavior of the optimized React
articles at an acceptable cost, including the React host that would remain
during migration? Identify which work dominates each operation, whether
skipping a view is justified and what would block a switch. A well-supported
decision to keep React or to keep the VDOM eager is a valid result.

1. Check the branch, recent commits and working tree. Step 6 ended at
   `0b482372`. Preserve subsequent work, including this plan. Work directly
   in [Desktop UI](../../../cotoami_desktop/ui). Keep migration artifacts
   here. Do not inspect, change or depend on the separate scalafui checkout.
2. Read the [overall design](../scala-js-virtual-dom.md), especially structural
   sharing, Steps 7–9 and decision criteria. Read [Step 1](step1.md),
   [Step 2](step2.md), [Step 3](step3.md), [Step 4](step4.md),
   [Step 5](step5.md), [Step 6](step6.md), the [React baseline](react-baseline.md),
   [WebView checks](webview-checks.md) and [performance protocol](performance-checks.md).
3. Explain the proposed slice, alternatives, evidence needed for reuse
   and implementation order briefly in Japanese. Proceed autonomously.
   Use English for code comments, documentation and measurement records.
4. Start a separate `step7.md` in this directory. Record decisions,
   discrepancies, fixes, commands, revisions, evidence and remaining gaps
   as work progresses. Keep reproducible fixtures, runners and compact
   per-set results. Link raw samples and traces, excluding private data,
   databases and generated bundles. Preserve prior baselines. Update the
   overall design where the evidence changes a decision.

## Boundaries

- Leave production fui Program and Runtime unchanged through this step.
  Keep the optimized React entry and its default behavior available.
  Prefer test sources and an opt-in optimized entry. If a release comparison
  needs a removable integration point, isolate it at the Timeline owner,
  document how it is disabled and prove ordinary builds exclude the probe.
- Keep marubinotto.vdom independent of React, fui, Cotoami and widgets.
  Preserve existing eager callers. No generic scheduler, frame batching,
  virtualization, Hook system, global Context registry or runtime queue
  integration. Do not migrate the editor, fix unrelated React failures,
  add dependencies for convenience or expand into other screens.
- The application owns repository state, selection, permissions, commands,
  subscriptions and drafts. Controllers own attached browser resources.
  Local.Kind is for independent presentation. Use stable enqueue-only
  destinations. Drain simulated work outside events, React flush and root
  commits. Keep real IO order, error routing and shutdown for Step 8.
- Use disposable fixtures. Never run write replays against user data,
  a checks copy or the closed original. Keep native IME J1–J7 open unless
  physically verified. Preserve the synthetic J7 and D4 findings. Do not
  use a passing synthetic probe as evidence of native behavior.

## Source map

Paths start under `src/main/scala` or `src/test/scala` in Desktop UI.

| Area | Inspect before changing |
| --- | --- |
| Timeline and model | `cotoami/subparts/{SectionTimeline,PartsCoto}.scala`, Row.sameContent, Row.reusable, sectionPost, articleCoto, controls, Context, repository lookups and Main dispatch |
| Real controls | `cotoami/subparts/{TimelineRowSpec,SectionTimelineSpec,MarkdownSpec}.scala`, `marubinotto/react/{React,Bridge,BridgeSpec,TimelineMemoSpec,ReactTimelineSpec}.scala` |
| Small regression fixture | `marubinotto/rendering/{TimelineFixture,TimelineScenarios}.scala`, `marubinotto/vdom/VDomTimelineSpec.scala` |
| Content | `marubinotto/components/{Markdown,ImageViewer,MermaidDiagram}.scala`, `marubinotto/libs/unified/MarkdownParser.scala`, Mermaid renderer, DOMPurify, URL handling, viewer providers and applicable CSS |
| Identity and effects | `marubinotto/vdom/{VNode,Root,Controller}.scala`, edit, parts, local and dispatch suites, `marubinotto/examples/{Driver,Viewer,Presentation,InteractionProbe}.scala`, `marubinotto/vdom/MermaidProbe.scala` |
| Scroll and motion | ScrollArea, Flipper, ListAnimator, Step 6 layout ports and cases in `src/test/js`, `src/test/swift/BrowserProbe.swift` |
| Measurement | RenderMetrics and its build flag, `assets/js/render-metrics.js`, `src/test/js/{render-metrics.test.js,widget-probe.sh,interactions.sh}`, build.sbt, Vite and the existing report scripts |

## 1. Freeze the comparison before optimizing

Start from TimelineRowSpec's real Cotoami model and the production React
article. Keep the small three-post scenarios as regressions. They cannot
establish real Markdown cost or repository invalidation.

- Draw the ownership boundary from the scrolling viewport through
  `.posts`, keyed `section.post.flow-entry`, article, body and controls.
  Compare a single list host with one host per article. Prefer one bridge
  for the slice if it preserves structure. Check the bridge's extra div
  against direct-child selectors, measured elements, focus, event bubbling
  and React providers. Never let two reconcilers own the same descendants.
  Specify where waiting posts, the loading sentinel, pagination, jump
  control, scrolling and FLIP live. Keep excluded behavior visible in
  the comparison record.
- Define a deterministic workload manifest with initial model, identity
  graph, message sequence, expected content and operation endpoints.
  Use the same inputs and reference changes for every lane. Fix date,
  time zone, locale, theme, width, fonts, media sizes and motion settings.
  Use a small mixed correctness set and matching 20, 200 and 1,000-row
  workloads. Separate the numbered Desktop dataset from any richer stress
  dataset. Record loaded, resolved, mounted and visible counts.
- Establish the current optimized React control first. Record article
  calls, body calls, Markdown parses, commits and mutations. Confirm the
  Step 2 split between row and content. A first select or last clear can
  invalidate controls on many rows without requiring a Markdown parse.
  A change to a shared repository branch can invalidate many rows.
  Capture those costs before narrowing inputs.
- Define a per-operation oracle from visible output, accessibility state,
  relevant DOM structure, retained objects, messages and resource counts.
  Freeze comparison rules, budgets, sampling plan and the criterion for a
  material regression before collecting candidate timings.

## 2. Port a vertical slice eagerly

Build the independent eager path first. Exercise it both directly and
through the removable React host. Use real model values, original/repost
resolution, Markdown parsing, highlighted code, a local decodable image,
Mermaid and actionable controls. At minimum include selection, a
permission-sensitive action, a link and a control affected by selection
elsewhere. Compare emitted application messages and payloads. Stub external
services at their boundary.

Keep the post UUID as occurrence key and flip ID. Resolve the original
before comparing inputs. Two reposts of one original must remain separate.
Preserve missing-original behavior, order, classes, labels, disabled states
and focus. Account for folded content and defer parsing until displayed.
Reuse the configured Markdown parser. Preserve literal raw HTML, allowed
tags and properties, safe URLs, link routing, task checkboxes, tables,
syntax classes, image labels and Mermaid restrictions. Never insert
untrusted markup as a shortcut. Record which helpers are shared, adapted
or duplicated and the maintenance cost of each choice.

Run the following matrix against React and eager VDOM before considering
reuse. Repeat against every retained candidate. Compare after each delivery,
including intermediate states where a delayed effect is pending.

| Stimulus | Required observation |
| --- | --- |
| Unrelated draft, query or dialog update, identical model | Same visible articles and current callbacks. Distinguish a runtime view skip from a renderer hit. Force a parent commit separately. |
| First select, add, move, deselect and last clear | Correct membership, classes, any-selection controls, messages and keyboard focus. Count article and body work separately. |
| Edit with unchanged list IDs, replace an equal-ID/timestamp object, update only a parent, author, node, Ito or Cotonoma | Correct text, links, pin state, privileges and event payloads. Include an unrelated repository entry as a negative control. |
| Repost, missing original, later resolution, waiting to saved, append page, prepend, reorder, delete and same-key reopen | Correct occurrence identity, mounted count, retained range and scroll. No leaked state, duplicate listeners or late mutation of the new visit. |
| Permission, busy state, map focus, open edit/subcoto window, traversal option, locale, date boundary, theme or resource path | Refresh affected output and handlers even when article text and IDs are unchanged. Verify links use current destinations. |
| Replace only dispatch, React host key change, conditional removal and remount, two roots | Only the current destination receives a new action. Preserve already offered application messages. Balance resources per lifetime. |
| Toggle a local disclosure, change focus or selection, replace its parent, deliver queued local work | Retain live state across moves, reject dead targets before evaluating work and verify the next root patch. |

## 3. Prove browser and bridge behavior

Use serial ScalaTest and jsdom for deterministic interleavings. Use an
attached, sized WKWebView with representative CSS and optimized Scala.js
for real layout and interaction. Include explicit fixture sources and
bounded waits for observable signals with stage diagnostics. Restore
patched globals, observers, roots, clocks and resources even on failure.

- Exercise actual React commits, callback-only changes and teardown. Keep
  a React-free entry for the independent renderer. Identify any React-only
  provider or portal the standalone viewer still needs. Never replace a
  measured body with an empty host. Report differences between lanes.
- Open an actual Mermaid viewer, change light/dark theme while open and
  verify dialog identity, latest decoded content, fit and focus. Cover
  old completion after replacement, render error, removal, gesture cleanup
  and focus return. Exercise image decode, zoom, link actions and a failed
  resource. Use controlled fakes for races and real local assets for layout.
- Check focused keyed moves and text range 1..3, native scroll and final
  offsets, late image growth, wrapped text, local expansion, outside sibling
  changes and rapid prepends. Compare list-relative positions and flip IDs.
  The current flip key is list length. Keep same-length behavior explicit.
  Step 6 found stale positions of 40 px after local expansion, 60 px after
  an earlier sibling write and 24 px after image decode. These are fixture
  observations, not new Timeline thresholds.
- Compare React's snapshot with an independent read before the first write
  of a root or local commit. Include in-flight displacement, replacement
  with the same ID, reduced motion and cancellation. Preserve final
  postorder. Prefer explicit invalidation or a caller snapshot. If neither
  works, demonstrate the gap before proposing a narrow opt-in read phase.
  Specify eligible live lists, failure behavior and untouched-tree cost.
  Never dispatch application work during measurement.

## 4. Decide whether to add lazy reuse

Profile eager construction, parsing, reconciliation, controller traversal
and browser work first. If a dominant cost is elsewhere, record the
evidence and stop the reuse experiment. Do not require a lazy API to
complete Step 7. If repeated unchanged work is material, start with the
smallest justified boundary. Compare row and content independently before
considering a list boundary.

1. Write an input audit mapping each dependency to a consumer, equality
   rule, invalidating action and regression test. Start with the same
   granularity as Row.reusable and sameContent. Keep narrower selectors
   as a separate experiment and compare equivalent React predicates.
   Count lookup and comparison costs, fresh records and retained snapshots.
   IDs, Coto equality or a captured Context alone are insufficient.
2. Start with a failing counter or correctness test. A hit requires the
   same mounted occurrence, stable view identity and equivalent complete
   inputs. Decide before building descendants. Count hits, misses, view
   calls and allocations independently. Never ignore changed dispatch,
   arbitrary children, handlers or controller inputs. Changed key or kind
   and removal must dispose exactly once. Preserve the eager path as oracle.
3. Exercise nested hits and misses, keyed moves and mixed keyed/unkeyed
   siblings. Update a Local.Kind below a skipped parent, then repeat an
   equal root render and an invalidating render. Check current local state,
   fresh event destinations, scoped parts, ancestor notifications, final
   DOM order and unrelated controller lifetimes. Verify a queued dead
   target is inert after key reuse. Count nodes visited during resolve,
   finish and ancestor discovery even when no article view ran.
4. Compare retained and fresh output over a seeded trace with repository
   changes, local work, reordered rows, pending resources and teardown.
   Check retained identity separately. Reject reuse on any stale output,
   stale callback or disproportionate retention. If the alternative is
   rejected, keep a reproducible explanation and remove speculative API.

## 5. Measure equivalent work

| Lane | Purpose |
| --- | --- |
| Original React, Step 1 | Historical reference. Rerun matched cells if a decision depends on them. |
| Current optimized React, Step 2 predicates | Live control on the same workload and host conditions. |
| Eager VDOM under React | Migration cost including input preparation, bridge and nested commit. |
| Standalone eager VDOM | Isolate bridge overhead with equivalent content and stimuli. |
| Justified reuse variants | Repeat hosted and standalone lanes, changing one boundary or selector at a time. |

Follow [performance-checks.md](performance-checks.md). Begin with P5, P7
and P8, then P2–P4, P6, P9 and cold P1 where supported. Include one
repository-only edit, a callback swap, local toggle and theme change.
Instrument counts separately from timing. Record parent submissions,
actual commits, predicate checks, article calls, Markdown parses, DOM
mutations, layout reads, style writes and active resources. Separate
bridge creation, eager view construction before React render, React work,
nested commit, effects and browser presentation. Avoid double-counting
nested phases. Use separate traces for allocations, retained heap, GC,
layout and paint. Record unavailable metrics and instrumentation overhead.

- Use fullLinkJS, matching hardware, foreground window, 900 × 800,
  scale, cadence, CSS and preparation. Counterbalance lane order. Keep
  cold, warm, synthetic, native, standalone and hosted samples separate.
  React flushSync is a correctness tool. Measure normal React delivery too.
- An isolated model replay measures only the slice. Label surrogate
  operations and missing phases. Never compare its timings directly with
  Tauri input-to-paint data. For end-to-end claims use matched release
  Desktop runs, the frozen fixture, separate disposable copies, persisted
  result checks and the protocol's full sampling. If unavailable, mark
  those cells unverified and withhold a switch recommendation.
- At 20 and 200 posts retain p95 budgets of 100 ms for P3/P4 and each
  P8 direction, 50 ms for P5 and P7, 33 ms for P6. P7 ends at the matching
  commit. Separate its 300 ms debounce and count publications. Report P6
  frame intervals over 50 ms. P1/P2/P9 are diagnostic, 1,000 is stress.
  A dispatch start, render return, mutation count or frame proxy cannot
  establish a native paint budget.
- Follow the protocol's three independent sets, warm-ups, trial counts and
  P1/P6/P7 exceptions for budget decisions. Keep raw failures and timeouts.
  Report per-set n, median, nearest-rank p95, maximum, failures, missed
  frames and work counts by size and direction. Mark sparse cells
  exploratory. Do not infer a tail percentile from the three Step 2 writes.
  Explain wins, ties, regressions and incomparable cells against both React
  references. Distinguish a bridge penalty from a renderer cost.

## Verification and completion

With diagnostic flags unset, from Desktop UI, run focused suites during
development and all of the following before completion. Use fresh sbt
processes for changed source sets. Check and preserve tracked
`dist/.gitignore` across Vite runs.

```sh
sbt test
node --test src/test/js/render-metrics.test.js src/test/js/interaction-ports.test.js
yarn run build
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
```

Replay the [isolated Step 3 entry](step6.md#verification) as well. Add and
document exact commands for the optimized Timeline lanes, reports and
any release runs. Keep ordinary bundles free of diagnostics. Step 6 passed
181 Scala tests in 35 suites, 18 JS tests and six optimized entries.
Preserve mutation counts 0/1/1/1/2/4, focused moves 1..3, drag 90, offsets
91/17/91 and the Step 6 input, geometry and map assertions. Investigate
differences. Frame counts are observations, not timing thresholds.

- [ ] Real article, Markdown, image, controls and open Mermaid viewer
      compared in matched React, hosted and independent paths.
- [ ] Repository-only, permissions, language, current callbacks, local
      state, movements, resource replacement and cleanup verified.
- [ ] Eager costs measured first. Reuse decision supported by evidence.
      If retained, skipped-parent tests and dependency audit pass.
- [ ] Results, reproducible commands, limitations and unresolved regressions
      recorded in step7.md. Interaction parity, performance and maintenance
      cost assessed separately. Identify blockers before any switch.
- [ ] Review the diff, commits, working tree and unchanged production
      Program, Runtime and default React path. Preserve unrelated work.

Report in Japanese with the slice and ownership decisions, measured
results by lane, reuse decision, remaining risks, unmet requirements,
document paths and local commits. Stop after Step 7. Do not push.
