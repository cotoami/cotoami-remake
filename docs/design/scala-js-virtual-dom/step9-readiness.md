# Step 9J–9N readiness

**Decision — [one reversible footer trial only](#9n--decision).**
Production remains on React.

Started on scala-js-virtual-dom, clean c5b0340b (plan over c2e16cb7).
Freeze the [work order](step9-readiness-plan.md) and [budgets](performance-checks.md)
unchanged. First boundary under review is AppFooter.browser-nav's path.
Use c5b0340b followup-checks.sh source sets unchanged for regression.
Separate test additions by commit. Never pool diagnostic and release runs.

## 9J — footer boundary

Main.view calls [AppFooter.apply](../../../cotoami_desktop/ui/src/main/scala/cotoami/subparts/AppFooter.scala).
Its two leaves have no refs, effects, subscriptions, hooks, context consumers
or local state. Neither reads mounted DOM.

* Choose the path. Its sole input is a String, Model.path (pathname,
  search and hash). Render escaped text in div.path under div.browser-nav.
  Keep ordinary selectable text, no role, tab stop, keyboard binding,
  disabled state, live region or action. Let clicks bubble. One stable
  key per footer slot, independent of URL. No dispatch edge.
* Leave message-peek in React. Last-entry presence, category name and
  icon, message and the current send determine its class, material symbol,
  text and single native button click dispatching ViewMessages.Msg.Toggle.
  This adds keyboard activation, accessible naming and sibling lifetime
  concerns for no benefit to this first experiment.

FooterReadinessSpec uses ordinary asynchronous React commits, a keyed
Bridge and an independent direct root. The parent click observer is a
test sentinel for propagation and latest callback delivery. The static
leaf itself has no supported activation. Failure injection adds a
controller only for the direct-root teardown cases. Existing teardown
suites cover listener removal and partly acquired resources.

Rollback at a commit boundary by replacing the keyed bridge with the
existing React div.path(model.path). React owns the bridge div, the
nested root alone writes its children. Release it in layout cleanup
before host reuse. Discard a dirty host on failure. No model state to
transfer. Text selection may be lost on replacement. The test bridge
adds a div as the flex item. Descendant selectors still match in
_footer.scss. Check long paths, clipping, selection/copy, message overlay
and the accessibility tree in the real footer before accepting a trial.

## 9K — hypothesis and dependencies

SectionTimeline.Row.reusable tests cotos.map by identity. A single
replacement invalidates every shell. sameContent omits that check.
Selection also changes anySelected (potentially every new-Ito button).
The target-only explicit lane resolves selected and permission flags,
busy states, both root-dependent permissions, original and repost payload,
parents and rooms, author, geolocation focus, traversal, timestamp,
language and day before memoization. The body retains the entity,
dispatch, theme and resource paths. Compare immutable values. No per-ID
history. Compare against eager with the same slice, not the full app.
The historical projection still carries nodes, cotonomas, itos, geomap,
modeless state and other Root fields. Reject treating its Model count as
proof of bounded retention.

## 9L — measurement boundary

Main.init restores drafts, UI and database state, queries system info,
initializes the map and shows the native window. Replace it with an
offline model, draft persistence off, no media. DeliveryProbe uses
Main.update with Select/Deselect, CotoUpdated with empty related data,
sequenced BackendChange(CreateCoto) inside and outside the room, and
the editor ContentInput publication. Discard returned commands. Only
probe commands and subscriptions may run. The FIFO carries source IDs,
decoded in the reducer. The React lane uses normal Renderer.react and
Frame.control. Compare verified DOM observation, not submission return.
This omits the application shell, real backend, subscription effects,
debounce and paint. Keep the historical prepared frames separate.

### Test evidence

* [Unmodified verification](step9-readiness-results/c5b0340b/verification/)
  and [Step 7/8 regression](step9-readiness-results/c5b0340b/regression/).
  The first invocation failed before sbt startup on the sandbox boot
  lock. The authorized fresh check completed all stages. Scala 161
  targeted and 258 full (40 suites), Node 18. Vite restored the tracked
  ignore file. Diagnostic exclusion, React-free runtime metafile, work
  comparison and the six optimized browser probes passed.
* [First attempt](step9-readiness-results/8a368106/t1/) caught a fixture
  error. Coto.equals uses (id, updatedAtUtcIso). Cotos.put ignored a
  content-only edit. The apparent twenty map hits could count the same
  identity twenty times. Advance timestamps for real puts and retain
  identity checks for historical same-timestamp map replacement.
* [Fresh tests](step9-readiness-results/310dc1e3/t2/) passed. Four footer
  and five generation tests add two suites, giving 267 tests in 42
  suites. Separate extended run, 52 tests with direct and bridged
  explicit rows plus all three 60-step seeds (701, 811, 997). Coverage
  includes membership, focus, payload, language, permissions, editing,
  geolocation, parent replacement, unresolved originals, independent
  disclosure, changed destination and late visits.
* Three rounds of twenty edits. Model, original cotos.map and an
  unrelated changing Coto each give 20/1/20/0/0 in inner/outer/nested/
  project/explicit. All zero after unmount, stopped driver and no live
  viewer. The history array is a deliberate positive control. The
  current replacement send is visible and the previous one absent.
  A single real put at 200 rows leaves 199 body hits, zero reusable
  shells, 199 after normalizing the context (only map changed), 199
  projected hits and 200 total output map entries. This counts entries,
  not temporary allocations or structural sharing.
* Counts are identity matches in enumerable JS fields. Closure
  environments, DOM internals and collection are opaque. A released
  runtime handle still exposes its program. RuntimeSpec exercises held
  handle, callback, local, node, dropped owner and deliberately retained
  program controls, queued cancellation and stale work. Functional
  isolation does not prove heap reclamation.

### Measurement protocol and reproducibility

Desktop UI, macOS, attached BrowserProbe.swift timeline window 900×800,
WebKit 21624.5.1.11.3. Use a new output directory per invocation and
keep the window foregrounded. Serial fullLinkJS and esbuild. Event =
JS request just before dispatch. Offer completion gives an upper bound
on admission. Wait lies between max(0,take-accepted) and take-offer.
Service ends at renderer return. Subscriptions marks the call to the
subscription function after command scheduling, not completion of
background effects. DOM = first successful expected-state observation.
Frame = next requestAnimationFrame callback. The frame-gap series covers
the entire window including initial construction and mixed remounts.
No inference of paint or continuous focus from endpoint samples.

Primary runs rotate lane order and row count, with ten warm cycles and
100 measured select/clear/edit/base cycles per set. Mixed runs have
ten warm and 100 measured **bursts per size and set**, rotating 8, 16,
33 ms across bursts. Each fresh runtime receives six draft publications
and two results gated after the second request. Stop uses a separate
50-request backlog. Keep local delivery in RuntimeSpec and the separate
[prepared control](step9-followup.md), outside application messages.
Raw records retain all ordered source IDs, phases and warm-ups. Service
times include instrumentation. No intermediate draft DOM is expected in
the article-only view. Check final form, room order, unselected state,
original article, outside-room repository addition and prepend DOM.

From cotoami_desktop/ui, reserve a new target parent first. At c5b0340b
run `caffeinate -di sh src/test/js/followup-checks.sh target/NEW/check`.
At 310dc1e3 use the following with new paths. The timing runner and
report are separate so rejected files remain available.

```sh
d=target/NEW
sh src/test/js/readiness.sh "$d/t2" test
sh src/test/js/readiness.sh "$d/link1" link
for phase in screen sets; do
  caffeinate -di sh src/test/js/delivery-sets.sh "$d/${phase}1" "$d/link1" "$phase"
done
```

At 6ca1a5ef run `caffeinate -di sh src/test/js/readiness-next.sh "$d"`
for endpoint focus retries, counts, clean runtime, interaction checks
and an independent additional repository generation. At ceb1a4be run
`caffeinate -di sh src/test/js/readiness-stable.sh "$d/stable"`.
Archive each phase with `node src/test/js/readiness-archive.mjs DEST SOURCE RETRY`
(new DEST, omit RETRY if none), then `node src/test/js/readiness-tails.mjs DEST`
on the mixed sets. Build logs, JS bundles and databases stay outside git.
Use the scripts at the named revisions. The flags are cleared in the build
runner. Both runtime variants keep the probe's application-level marks.
Clean removes Runtime.scala hooks. Work separately times overlapping
regions in a disposable TimelineSlice. Shell includes eager body creation.
Missing work counters mean the region was not called.

### Counterexamples

[Changing graphLoaded](step9-readiness-results/6ca1a5ef/repository/tests.txt)
adds a different unrelated repository set per edit. Project has zero
original maps and sentinel Cotos yet **twenty** observable graphLoaded
sets. Explicit has zero of all four, also after teardown. No heap claim.

The first [screen](step9-readiness-results/310dc1e3/screen/) and
[three sets](step9-readiness-results/310dc1e3/sets/) allocated a fresh
no-op send inside every view. Endpoint focus rejected the 1,000-row
screen and set 1 at 20, repeated separately. This is a useful dispatch
replacement control. [Work counts](step9-readiness-results/6ca1a5ef/work/)
show 200 bodies built for one edit in **every** lane. See also the
[clean runtime](step9-readiness-results/6ca1a5ef/clean/). At 200,
explicit edit event-to-observation p95 was 18/17/18 ms. The 64 ms
maximum in set 3 edit 26 had 2 ms before take and 62 ms from built to
renderer return. No evidence assigning this to GC. At requested 8 ms,
mixed input lateness p95 was 66/64/67 ms, service 18/17/17 and upper
wait 18/18/19. These six-input bursts did not show monotonic drain
growth. The actual Main.AppDispatch is value-equal across views with
the same runtime send. Change only that destination lifetime before
drawing performance conclusions.

### Stable row destination

[Work](step9-readiness-results/ceb1a4be/work/), three diagnostic cycles
at each size. At 200, one edit builds the following counts. Equality
and projection timings often round to zero on this clock. Do not sum
rounded nested intervals or infer allocations.

| Lane | Shells | Bodies | Article comparisons | Body comparisons |
| --- | ---: | ---: | ---: | ---: |
| Eager | 200 | 200 | 0 | 0 |
| Nested | 200 | 1 | 200 | 200 |
| Project | 1 | 1 | 200 | 1 |
| Explicit | 1 | 1 | 200 | 1 |

Explicit still resolves 200 inputs including repost payloads. Selection
builds 200 shells, zero bodies. The [stress screen](step9-readiness-results/ceb1a4be/screen/)
at 1,000 rows shows single select/edit DOM observations in ms of 153/29
React, 114/105 eager, 42/31 nested, 41/10 project, 33/9 explicit.
Cold order, n=1. Use these to identify scale risks only.

[Stable sets](step9-readiness-results/ceb1a4be/sets/report.csv).
Event to observed DOM in ms, n=100 per cell per set, nearest-rank p95,
rounded to clock ticks. Same requested operations and checks, different
article implementations. Neither lane ran the entire application.

| Rows, lane, operation | Median by set | p95 | Max |
| --- | --- | --- | --- |
| 20 React select | 2/2/2 | 3/3/2 | 4/3/7 |
| 20 explicit select | 1/1/1 | 2/2/2 | 3/2/3 |
| 20 React edit | 2/2/2 | 3/4/3 | 4/4/9 |
| 20 explicit edit | 1/1/1 | 1/1/1 | 2/2/1 |
| 200 React select | 6/6/6 | 7/7/7 | 13/15/13 |
| 200 explicit select | 6/5/5 | 7/6/7 | 7/7/11 |
| 200 React edit | 5/5/5 | 6/6/6 | 7/8/8 |
| 200 explicit edit | 1/1/1 | 1/2/1 | 2/2/2 |

[Mixed tails](step9-readiness-results/ceb1a4be/sets/tails.csv).
Both producer takes preceded the sixth draft in 600/600 bursts. At
200, 8 ms input, p95 first request through last return was 42/42/42
ms including the 40 ms requested span. Lateness 3/1/1, upper queue
wait 1/1/1 and service 1/1/1. At 16 and 33 ms the drain p95 was
82/82/84 and 167/167/167. No repeated tail growth. No scheduling
experiment proposed. The stop screen admitted 50, handled one and
closed without a later observed render. See [clean](step9-readiness-results/ceb1a4be/clean/)
for the short comparison without FIFO instrumentation. Three cycles
are insufficient to estimate instrumentation overhead in the tails.

These are short synthetic bursts with independent mounts, no proof of
sustained fairness. Mixed input is draft publication, not text entry.
The dispatch control shows how a fixture can dominate delivery cost.
Do not promote the article slice. Its explicit input represents only
the exercised surface. Verify full article dependencies, event payload
identity in related data, viewer targets, pending closures and heap
after owner drop before considering a Timeline trial.

## 9M — interaction evidence

[Attached isolated checks](step9-readiness-results/6ca1a5ef/interaction/attached.txt)
used the existing field and FLIP ports. During composition and duplicate
confirmation no Ctrl+Enter escaped, one settled submit, none after
disposal. Synthetic events cannot establish IME or persistence. The
separate owner fixture reopened row 9 at +10 px (scrollTop 350),
revealed 280 px horizontally after deferred insertion, left the other room
at zero and preserved focus. A cancelled stale visit did nothing. This
is a fixed-size illustration. Require actual pagination, back navigation,
variable heights and user cancellation before moving either list.

A caller snapshot before any root write gave 100 px of viewport movement
versus 40 list-relative after a preceding sibling grew by 60. The existing
port omits origin motion. It cancelled on invalidation after interruption
and ID replacement. The two original attached interaction runs also
measured local expansion 40, wrapping 80, sibling 60 and image 24 px,
checked reduced motion and ended with zero map resources. Use a caller
snapshot with a declared coordinate space or skip animation when invalid.
No renderer-wide lifecycle change justified.

### React release protocol

Original c0a4f673 and optimized dfd872dd are available locally as
commits with [Step 1](step1.md) and [Step 2](step2.md) reports.
Existing bundles are not assumed to correspond to either revision.
The closed Desktop v1 baseline had an empty WAL and SHA-256
`37ece7ee5bec5375f9db1ef7f4fdbc08c9329b8fe5f1dd529a9ce797d067b8e3`,
matching Step 2. Compare only matching endpoints. No production VDOM
release exists. The current React release uses the same production tree
as c5b0340b, ad hoc signed, separate diagnostic identifiers and new
bundle names to preserve earlier bundles. Run from Desktop UI, one
session at a time. Replace 9123101 with a new numeric suffix. Close
each finished test app before reusing its identifier.

```sh
sh src/test/js/readiness-release.sh 9123101 prepare
sh src/test/js/readiness-release.sh 9123101 replay
# Wait for the complete export in app.cotoami.webviewreplay
sh src/test/js/readiness-release.sh 9123101 check
# Wait for check-9123101 in app.cotoami.webviewchecks
```

The ordinary Desktop replay uses one full set. P2 is request to growth
plus two frame callbacks. P5/P8 use capture to the second callback after
commit. P6 uses the second callback after input, possibly before commit.
P7 starts at publication and ends at commit. P9 observes the skip
decision. Use replay-report.py with --sets 1. Retain new synthetic
blocks only with readiness-export.py. The separate control check uses
a Vite transform of the driver to arm its existing shortcut automatically
and run only restore, confirmed and shortcuts. It retains the fresh
session, fixture path, app identifier and node checks. No recorder in
that control.

[Replay 2026-12-31T09:45:28.375Z](step9-readiness-results/ceb1a4be/replay/report.csv)
completed. One set, idle median 17 ms. No exclusions in measured
operations. P2 reached 200 and 1,000 in numbered order. No actual
scroll trigger or paint time measured. P9 p95 1 ms at each size.

| p95 ms | 20 | 200 | 1,000 stress | Interpretation |
| --- | ---: | ---: | ---: | --- |
| P5 select / clear (200 each) | 34 / 34 | 34 / 34 | 47 / 40 | Proxy below 50 at both primary sizes |
| P7 burst / replacement (5 / 95) | 12 / 5 | 8 / 5 | 13 / 10 | Commit under 50, burst p95 is max |
| P8 open / close (100 each) | 34 / 34 | 34 / 34 | 36 / 35 | Proxy below 100 each way at primary sizes |
| P6 input (100) | 32 | 33 | 33 | Proxy reaches the 33 ms budget at 200 |

Median debounce before P7 burst publication was 305/304/305 ms.
[P6 per burst](step9-readiness-results/ceb1a4be/replay/bursts.csv)
reports zero intervals over 50 ms in each burst. At 200 one burst
had p95 34 ms. Do not infer paint from these samples. At 1,000 an
individual P8 open reached 102 ms. No production candidate comparison.

[First-page diagnostic](step9-readiness-results/aee6f37a/launch/) via
`sh src/test/js/readiness-launch.sh 9123102` recorded one cold navigation
after DB open and idle calibration. 20 loaded and mounted, Post 1000
verified, commit 46 ms, second callback 56 ms. Synthetic click.
Startup, media readiness and paint remain unmeasured.

[Separate checks](step9-readiness-results/aee6f37a/checks/) reproduced
both reference defects. D4 went from 350 to 0, other room 0. Ctrl+Enter
and Cmd+Enter each persisted one unintended pre-edit suffix に. Confirmed
日本語 saved exactly once per shortcut both immediately and after 500 ms.
The disposable copy has six new rows, integrity OK and original contents
unchanged. Use `python3 src/test/js/readiness-persistence.py 9123101`
after closing the check app. Track two separate React fixes for composition
gating and timeline restoration. Do not use these failures as acceptance
criteria for the replacement.

Physical J1–J7 were unavailable. The automation can dispatch synthetic
WebKit events but cannot operate and observe a physical Japanese input
session or candidate window. Follow [Japanese input](webview-checks.md#japanese-input)
on an offline copy with a real keyboard. Record input source, Live
Conversion and candidate visibility, provoke J2 with a controlled
unrelated update, check node, focus, caret and final text, then verify
exact saved row counts and contents. Repeat on each candidate. No
native candidate implementation ships in this work.

### Independent write sessions

The [first batch](step9-readiness-results/aee6f37a/writes-first/) stopped
at launch two with a hidden window. Exclude the whole batch. At 3fd9d9f3
run `sh src/test/js/readiness-writes.sh 9123103` with a new number,
then `swift src/test/swift/ForegroundWrites.swift 9123103` once.
It checks the exact dedicated bundle and attempts activation once per
new PID. Require all 18 successful exports and close that test app.
Use [write-report.py](write-report.py) as specified in performance-checks.

[Fresh writes](step9-readiness-results/3fd9d9f3/writes/report.csv):
all 18 independent copies passed integrity, persisted ID, scope, text,
page order and mounted-count checks. Three observations each, synthetic
click to second-frame proxy, median [range] ms. P3 prepend 46 [45–48]
at 20, 82 [78–82] at 200, 243 [241–243] at 1,000. P4 edit 47 [42–49],
59 [58–68], 146 [141–166]. Insufficient for a p95 against 100 ms.
Of 45 additional typing bursts, only index 4 burst 4 at stress size had
a frame gap over 50 ms (1/134, 0.746%). No write sessions reused.

### Attached footer follow-up

[AppFooter comparison](step9-readiness-results/7246de37/footer/attached.txt)
via `sh src/test/js/readiness-footer.sh target/NEW/footer` uses three
connected owners, real AppFooter, ordinary bridge and direct root,
plus the footer Sass partial. For 800 and 240 px containers and three
paths, x/y/width/height/scrollWidth, selectable text and tab semantics
agreed. The long examples overflow all three equally. Programmatic
range selection passed, teardown left no path nodes. No OS copy,
VoiceOver, full window overlay or physical keyboard inference.

### Final verification and rejection

[Final verification](step9-readiness-results/3fd9d9f3/final/) used fresh
sbt processes with the original testOnly filter plus FooterReadinessSpec,
GenerationSpec and ArticleReadinessSpec. All 172 targeted tests passed.
Full Scala 269 in 43 suites, Node 18. The increase over 161/258 in 40
suites is 4 + 5 + 2 tests. The ordinary dist ignore file is byte-identical.
No delivery, footer or prior diagnostic entry markers in the ordinary JS.
The sandbox boot lock failure preceded compilation. The rejected focus
files, original fixture failure and interrupted writes remain separate.
Only test sources and design evidence changed.

**Reject the measured explicit predicate.** ArticleReadinessSpec adds
a missing/restored parent and current-root pin check and a passing
negative control. Replace the focused room with a different name but
the same ID and timestamp. It is deliberately absent from the visible
other-room list, yet present in Repost.model.alreadyPostedIn. Cotonoma
equality hides this replacement. The measured memo predicate accepts
both inputs, and a deferred click observes Room instead of Renamed.
This is a synthetic same-timestamp replacement, not a claim of observed
backend behavior. A follow-up must validate payload identities including
the focused room, or resolve the action against the current repository.
Repeat differential tests and timings for any changed predicate.
No production fix or trial is included.

## 9N — decision

Recommend a **single reversible trial of the footer path under React**.
Stop at the decision. Nothing in production has been switched. Authorize
no second leaf implicitly. Keep the original footer available throughout
the trial and revert immediately on a shared host or cleanup problem.

| Surface | Decision and evidence | Unresolved risk and next check | Rollback |
| --- | --- | --- | --- |
| AppFooter path | Trial only. Ordinary React, bridge and independent root agree. No supported activation, controller or state. | Check long URL and overlapping messages in full Desktop, VoiceOver, selection/copy, route changes, forced fallback and clean reopen. | Replace keyed bridge with React path after layout cleanup. |
| Timeline | Hold. Explicit reduces work but misses a repost payload. Project retains unrelated generations. | Check full dependency and callback audit, heap with pending work, sustained live delivery, variable-height D4 and interrupted FLIP. | Keep SectionTimeline and its React scroll owner together. |
| Editor | Hold. Reproduced two persisted pre-edit submissions. | Separate React fix, physical J1–J7 and duplicate/late visit checks on disposable drafts. | Keep React editor through the visit. Never swap mid-composition. |
| BrowserShell | Hold. Isolated reveal and resize checks do not exercise the native webview. | Run connected geometry, async horizontal reveal, focus, navigation and listener teardown with the native shell. | Retain existing React shell and window lifetime. |
| Root | Hold. Compatibility and standalone links pass, no full candidate. | Exercise all mounted reads, history, subscriptions, release, failures and paint after leaf trials. | Keep React bootstrap. On failure close the candidate before reacquiring the root. |
| React removal | Hold. React and React DOM remain required by production. | Audit imports and bundles after the last consumer, repeat P1–P9 and native checks before and after removal. | Retain dependencies, lockfile and last verified React build. |

The known failures depend on editing, scrolling, article callbacks or
geometry outside the path slot. None is needed to derive or display
the footer string. Do not generalize from a text-only leaf to interactive
or persistent content.
