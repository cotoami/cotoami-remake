# Step 2 — React experiments

**Step 2 complete.**

Use the [release comparison](#release-comparison) as the optimized React
baseline alongside [Step 1](step1.md). The migration remains planned.
Evaluate [performance and design outcomes](../scala-js-virtual-dom.md#experiments-and-decision-criteria)
separately.

## Keyed Timeline rows

[TimelineMemoSpec](../../../cotoami_desktop/ui/src/test/scala/marubinotto/react/TimelineMemoSpec.scala)
uses the [Step 1 fixture](step1.md#what-to-reuse) in jsdom. Run
`sbt 'testOnly marubinotto.react.TimelineMemoSpec'` in `cotoami_desktop/ui`.
Both variants construct a fresh Scala props record per row on every
parent render. The memoized variant compares the records inside React's
`__` prop before building the article. Both use the post ID as key.

| Update, in test order | Ordinary row calls | Memoized row calls |
| --- | ---: | ---: |
| Initial mount | 3 | 3 |
| Unrelated query change | 3 | 0 |
| Select A | 3 | 1 |
| Move selection from A to B | 3 | 2 |
| Edit A | 3 | 1 |
| Change only A's author in a separate lookup | 3 | 1 |
| Translate the button label | 3 | 3 |
| Move C to the front | 3 | 0 |
| Prepend D | 4 | 1 |
| Replace dispatch | 4 | 4 |

The original A element survived the move and prepend. Clicking its button
after replacing dispatch reached only the new callback. A fresh dispatch
on each render would defeat reuse. Ignoring it in the comparison could
retain stale behavior.

The fixture now exercises the shared facade. These are construction
counts in jsdom. Desktop timings below use the application.

## Decisions

### Adopt two opt-in boundaries

[FunctionalComponent.memo](../../../cotoami_desktop/ui/src/main/scala/marubinotto/react/React.scala)
wraps the component once and compares the Scala values stored in React
props. The caller supplies the equality predicate. Separate children force
a refresh because they are outside the predicate. Normal components keep
their previous behavior. React still owns local state, context updates,
key matching, mounting and cleanup.

[SectionTimeline](../../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/SectionTimeline.scala)
keeps the existing keyed Flipped section around the article. This leaves
the measured DOM element, animation and order under the same owner.
Resolve the original for reposts before comparing rows. Missing originals
remove the article. Waiting posts remain eager.

| Input | Reason to refresh |
| --- | --- |
| Original and post references | Content, media URL lifetime, repost header and handler payloads. Coto equality alone uses ID and timestamp. |
| Nodes and Cotonomas | Author, unread status, focus, root and other locations, privileges, links and icons. |
| Coto map and Itos | Parent labels, pin state, traversal controls, current root and repost eligibility can change independently of the article. |
| Selection membership and any selection | Checkbox, class and New Ito visibility. First select and last clear affect all eligible non-selected rows. |
| Pin/delete work, map focus, edit and subcoto windows | Disabled buttons, processing state and location highlighting. |
| Traversal option, locale, theme, database and resource paths | Labels, diagrams, resources, link actions and differences between main and browser views. |
| Time zone and current local date | Relative date formatting on the next render after midnight. No periodic timer was added. |
| Dispatch | Retained event handlers must still send to the same runtime. |

Runtime retains one function per instance. The main and diagnostic adapters
are immutable function objects whose equality includes the underlying send
function. They capture no model. The separate browser integration may still
supply a fresh adapter, which safely prevents reuse. React Context consumers
such as ImageViewer still receive provider updates.

The second comparison covers only the body inputs used by PartsCoto.
Checkbox changes can rebuild a toolbar without parsing Markdown. The
outer comparison deliberately invalidates on any change to shared
repository branches. This bounds comparison cost and avoids duplicating
parent and permission queries in a selector. It leaves work on edits and
pagination. The list still walks all rows. A retained row can keep an
earlier application snapshot alive through Context. Revisit retained heap
and the predicates whenever a helper gains a dependency. No memory saving
is claimed.

### Reduce requests at their source

- **P5, adopted.** Check Selection and NewIto independently before sending
  close commands on the last deselection. Preserve the command path for
  open dialogs. No close command is needed for absent dialogs. This decision
  is independent of row equality.
- **P9, adopted.** The main program opts into skipping the view for the
  identical model reference and an empty command batch. Initial mount
  remains unconditional. Reconcile subscriptions even on a skip. With a
  command, keep the order of view submission, command scheduling and
  subscription reconciliation. Submission alone never guarantees a DOM
  commit. The default for other programs remains eager.
- **Frame coalescing, deferred.** P5, P7 and P8 normally submit once after
  these changes. A frame delay would also change the relationship between
  commands and DOM availability. Write operations still have multiple
  updates. There is no general frame scheduler in this experiment.

### Retain local drafts in production

[DraftExperimentSpec](../../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/DraftExperimentSpec.scala)
models the body with EditorCoto.CotoForm.Model, a composition flag and
a dirty flag. A 300 ms fui debounce carries an owner and revision. A
delivery reads the current value only if both still match. A new session
must get a new owner. Cancellation, newer input, blur and remount can
invalidate a delivery already queued before timer cancellation.
The test drives deliveries explicitly so their order is deterministic.

For 20 successive edits the prototype generates 20 model changes and 20
debounced commands for one publication. The production input keeps those
edits local until publication. Moving every edit into the current root
would also visit the Timeline on each input. The prototype removes local
draft mirrors and timers but requires lifecycle messages and a stable
session identifier. It does not establish the latency of asynchronous
controlled input. Keep the prototype test-only. Summary and Cotonoma name
validation, external replacements, preview and submit ordering would need
separate integration before adoption.

[EditorImeSpec](../../../cotoami_desktop/ui/src/test/scala/cotoami/subparts/EditorImeSpec.scala)
exercises the local form and a synchronous model adapter around the real
MarkdownEditor. The synthetic check covers pre-edit, a parent render,
focus, caret and blur. The jsdom fallback cannot verify native confirmation
or the asynchronous fui queue. No native Japanese input session was
available to verify candidate selection or the OS event sequence.
J1–J7 on original React remain the first manual follow-up. D4 and the
synthetic J7 shortcut failure remain open. Neither is a target behavior.

### Refresh callbacks

SplitPane now binds document listeners to the actual move and release
functions. ModelessDialogFrame includes onFocus in resize callback
dependencies. The trade-off is listener replacement when callers allocate
fresh callbacks. The tests change callbacks without changing orientation
or panel geometry and exercise unmount. jsdom does not validate physical
drag geometry.

## Release comparison

Compare [Step 1](step1.md#react-release-run) at `c0a4f673` with
`dfd872dd`. The timed sources were built in the worktree before the
commits were split. The resulting application code matches that revision.
The same Mac (M5 Pro, 24 GiB, AC power) ran macOS 26.7.1,
WKWebView and the 900 × 800 window configuration. The replay did not
independently log the display scale, theme or system motion settings.
Both runs used full Scala.js optimization and Tauri release with
render-metrics and the inspector closed. The baseline
database SHA-256 was
`37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`.
The first launch under the old metrics identifier stopped before sampling
because of an existing draft. A new identifier isolated the replay
without removing that draft.

[Single-set replay](performance-checks.md#single-set-desktop-replay),
`2026-12-31T01:14:20.011Z`, folder `replay-1798679614`.
Raw JSON is local under the app log directories in the protocol.
The [optimized CSV](step2-results.csv) uses the same per-set sample sizes
and warm-up as the [original CSV](step1-results.csv). Use set 1 of each
for a direct comparison. Step 1 has two additional repeat sets. This run
cannot measure between-set or launch variance. No separate timing runs
for every combination of switches were made. Attribute work counts using
the isolated tests and action types, and timings to the combined build.

P5 and P8 end two animation callbacks after the observed commit. P6
ends two callbacks after synthetic input. These are scheduling proxies.
The CSV commit column starts at click capture or draft dispatch and ends
at the matching layout effect. It includes any queue delay and is not a
paint timestamp. P7 excludes the debounce. P9 compares time to submission
with time to the skip decision. Zero on the millisecond clock means below
resolution. An absent commit has no latency.

### Timing and work

Each cell is original median / p95 → optimized median / p95 in ms.
The 73 reported groups have zero exclusions. The calibrated interval
was 17 ms. Each size has 10 warm-up cycles and 100 measured cycles.
Typing used five measured bursts of 20 edits at median spacing 103 ms
and 95 whole-value replacements. The burst sync p95 is the maximum of
five observations.

| Action (n per size) | 20 | 200 | 1,000 |
| --- | ---: | ---: | ---: |
| P5 select (200) | 33/34 → 33/35 | 32/35 → 33/35 | 109/133 → 41/47 |
| P5 clear (200) | 33/34 → 34/36 | 33/36 → 33/35 | 139/154 → 35/42 |
| P6 input (100) | 25/33 → 25.5/33 | 25/33 → 25.5/33 | 25/32 → 25.5/33 |
| P7 burst (5) | 9/13 → 4/12 | 25/32 → 6/9 | 95/98 → 10/14 |
| P7 replacement (95) | 9/10 → 4/5 | 27/30 → 5/6 | 98/102 → 8/11 |
| P8 open (100) | 33/34 → 33/35 | 33.5/36 → 34/35 | 104.5/127 → 34/36 |
| P8 close (100) | 33/34 → 34/36 | 33/36 → 33/35 | 98/104 → 33/35 |
| P9 decision (100) | 2/3 → 0/1 | 4/5 → 0/1 | 17/19 → 0/1 |

Median time to commit in ms. For P7 subtract queueMs from commitMs
per sample before taking the median. For clicks the recorder does not
separate capture-to-dispatch from update-to-commit, so use the full
click-to-commit interval.

| Interval | 20 | 200 | 1,000 |
| --- | ---: | ---: | ---: |
| Select click | 7 → 5 | 20 → 11 | 102 → 31 |
| Clear click | 9 → 5 | 27 → 10 | 132 → 26 |
| Burst update | 8 → 3 | 25 → 5 | 94 → 9 |
| Replacement update | 8 → 3 | 27 → 5 | 98 → 8 |
| Open click | 9 → 6 | 21 → 4 | 96 → 5 |
| Close click | 6 → 3 | 19 → 3 | 94 → 4 |
| No-op dispatch | 8 → absent | 19 → absent | 95 → absent |

At N rows the median select still builds N articles. Clear falls from
3N to N and from three requests to one. Both drop from N Markdown
parses to zero. P7 and P8 drop from N articles to zero. Opening Repost
retains one parse in the dialog. P9 drops from one request and one
commit to neither. The 1,000-row P5 missed-frame estimates remain 204
and 198 for select and clear, down from 989 and 1,234. At 200, clear
falls from 178 to 2.

The largest savings at ordinary sizes are visible before the second
frame. Small proxy increases at 20 and 200 do not establish slower
presentation. The P6 proxy is at its 33 ms limit. The P7 commit budget
is met at both ordinary sizes. Median input-to-publication delays were
303–304 ms after bursts and 301–302 ms after replacements. P2 from
980 to 1,000 took 110 ms versus 192 ms in Step 1, one sample per build.
It still rebuilt and parsed all 1,000 rows on page arrival. P1 was
setup only and has no new standalone timing.

### Independent edits and prepends

Use the [three-round protocol](performance-checks.md#independent-write-sessions-macos)
with `writes-s21798680017`. Compare [Step 1](step1-writes.csv) with
[Step 2](step2-writes.csv) by operation and starting size. These sessions
use synthetic clicks on fresh copies in separate processes. Each cell
has three observations. Report median [min–max] proxy ms. No p95 or
paint budget conclusion is justified.

| Action | 20 | 200 | 1,000 |
| --- | ---: | ---: | ---: |
| P3 prepend | 49 [48–55] → 43 [43–44] | 100 [100–105] → 83 [77–86] | 291 [288–307] → 191 [189–252] |
| P4 edit | 56 [53–57] → 42 [39–47] | 102 [96–114] → 65 [62–69] | 361 [342–363] → 165 [162–165] |

Every cell improved in this sample. At 1,000 rows the median edit still
requested five renders, built 2,000 articles and parsed 1,000 bodies
(previously 5,000 and 3,000). Prepend requested five, built 1,001 and
parsed 1,002 (previously 5,003 and 2,003). At 200 the edit built 200 or
400 articles and parsed 200. Commit counts vary, so keep request,
construction and parse counts separate.

The write report checked all 18 databases for integrity and compared
every UUID, scope and body with the original. Only the intended edits
and new rows changed. All 348 pagination samples passed the size checks.
P6 intervals over 50 ms were 0/2,035, 0/2,034 and 0/2,033 in increasing
size order. Each of the 45 bursts therefore had a 0% fraction before
publication. This says nothing about native keystroke delivery.

## Verification and remaining work

- In `cotoami_desktop/ui`, `sbt test` passed 140 tests across 23 suites
  and `node --test src/test/js/render-metrics.test.js` passed 16.
  TimelineRowSpec mounts the real article, changes permissions, selection,
  language, text and dispatch, checks theme invalidation and verifies
  keyed movement, insertion and removal. The fixture covers text selection.
  RuntimeSpec covers both policies, stable dispatch, subscriptions and
  command delivery. DragCallbackSpec covers callback replacement.
- The normal `yarn run build` succeeded. From `cotoami_desktop/tauri`,
  `cargo tauri build --bundles app --config '{"build":{"beforeBuildCommand":""},"bundle":{"createUpdaterArtifacts":false}}'`
  used that build without the metrics feature. The app bundle completed
  with local signing. Distribution notarization and updater artifacts
  were outside this check. The normal JS contained none of the recorder
  name, skip endpoint, second-frame marker or probe post string.
- The original three-set report regenerated unchanged. Keep both CSV
  baselines. Repeat independent sessions if a decision depends on a
  small difference, actual presentation or a write tail percentile.

Stable dispatch, explicit dependencies, splitting content from controls,
and suppressing redundant messages transfer independently of React.
React.memo and Hook dependencies are specific to this baseline. The
remaining costs are maintaining input comparisons, retaining Context,
walking the list and handling repository churn. This experiment has
not removed React state or demonstrated the maintenance cost of a new
renderer. Keep those design questions separate from the measured gains.
