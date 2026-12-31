# Step 8E–8H — renderer experiments

## Preflight at f3941592

Clean scala-js-virtual-dom, Apple M5 Pro, macOS 26.7.1 (25G241), AC,
Scala 3.7.4. Use fullLinkJS and attached Step 8 WebKit. Preserve the
production path, fixtures and ownership. Expect short stable lists to
dominate scratch work and multiple modifiers to amplify immutable copies.
Test singleton, unkeyed, stable sequence, then fields separately. Consider
collections only for a residual cost large enough to justify conversion.
Run focused tests, phases, walk, counters, standalone and combined controls,
screening, then final warm, normal and extended and Step 7 verification.

Primary endpoints are synchronous direct-nested select, clear and edit at
200, with 20 as a small control. Screen against unchanged builds. Require
20% in each of three paired 10+100 sets, beyond the larger of one timer
tick and unchanged set median spread, corroborated by work and batches
for one tick. No ratios at zero. Check full misses, tails, stress, identity,
retention and cleanup independently. Reject uncertain complexity.

## 8E. Where time goes

sbt 1.12.5, Corretto 25.0.1, Node 22.23.4, WebKit 21624.5.1.11.3.
The attached 900 × 800 window at 2× recorded focus on entry, with
exceptions below. No continuous focus or thermal monitor. About 16–17 ms
between animation callbacks, 1 ms timer step and 0 ms empty interval
([samples](step8-followup-results/screen/base/micro.txt)). This does not
measure missed frames. Kept the [Step 8 preparation](step8.md#protocol-and-results),
including shared repository records, six visible of n loaded, resolved
and mounted numbered rows, the same motion settings, fonts, CSS and
separate rich viewer. Viewer/layout correctness traces are single runs.

1. [Phase medians](step8-followup-results/phases.csv), 2+8, 200 rows.
   First selection spends 12 ms building the hosted eager view and
   5 ms in the bridge commit. Direct nested spends 5 ms inside render
   including deferred construction, 0 ms before it. Equal, edit and
   dispatch commits there take 0.5, 4 and 15.5 ms respectively. Rows,
   synchronous submission and residual React work are reported separately.
   The reporter subtracts nested time once per observation. Never add
   medians or interpret a zero as no work.
2. [Counters](step8-followup-results/raw/) isolate ordinary work. Of
   5,202 nonempty reconciliations on direct-nested select, 4,201 are
   compatible positional singletons, 800 stable positional lists of
   length 2, 3 or 7, two stable keyed/mixed lists and 199 mismatches
   at index zero. Each general call creates a keyed map, keep array
   and result array before conversion to Vector. 7,202 positional
   and 1,600 keyed matches, 597 mounts, no moves. There are 13,994
   modifier applications, 1,799 scalar conversions, 1,600 callback
   refreshes, 199 listener installs and 798 setAttribute calls.
   Counts include mounting. Edit makes 9,004 patches with no mounts.
   Reverse has 199 moves with just 401 patches. Selection parses no
   Markdown. The work object is copied before resetting the fixture.
3. [Walk](step8-followup-results/walk.csv) at 200 with a controller
   in every row totals 22 ms each for resolve and finish over 100
   equal commits targeting the last row, 15 ms for 100 local searches,
   each 1 ms p95. No such walk on numbered rows. Leave it unchanged.

Instruments listed native Allocations and Time Profiler templates but
no dedicated JavaScript/WebKit template. The runner loads inline JS
in a separate WebContent process without an inspector session. No
attributed JSC stacks, allocation bytes, GC intervals, retained heap,
paint costs or profiler overhead measured. Native Swift process samples
would not isolate that work. These are source counts and controlled
timings. Generation reachability is a different test. Browser layout
reads appear in walk and correctness traces only. The relative split
of deferred construction and patching in a real commit remains uncertain.

## Controls

Ranges of three 200-row set medians in ms, 10 warm-ups and 100 trials
each. [Synchronous](step8-followup-results/warm.csv) and
[normal](step8-followup-results/normal.csv) endpoints differ. Normal
ends at observed DOM state and includes polling where needed.

| Lane | Select | Clear | Same | Edit | Dispatch | Theme | Normal select |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| React | 4 | 3 | 0 | 3 | 13 | 13 | 18–19 |
| Hosted eager | 16–16.5 | 17 | 17 | 16 | 16.5–17 | 17–18 | 20–22 |
| Direct eager | 15–16 | 15–16 | 15–16 | 15 | 14–15 | 16–17 | 15–16 |
| Hosted nested | 5 | 4–5 | 0 | 4 | 15 | 14–15 | 17 |
| Direct nested | 5 | 4–5 | 0 | 4–5 | 15 | 15 | 5 |
| React projected | 4 | 3–4 | 0 | 0–0.5 | 13 | 13 | 19–20 |
| Hosted projected | 7 | 5 | 0–0.5 | 0 | 14–15 | 15 | 17 |
| Direct projected | 7 | 5 | 0 | 0 | 14.5–15 | 15 | 6–7 |

Compare projected lanes only with each other. At 20, direct nested
select is below resolution. At 1,000, 1+2 per set, it takes 31.5–38 ms
against React 24–25.5. [Extended](step8-followup-results/extended.csv)
direct nested select p95 is 7–9 ms with one maximum of 63 ms. Add,
move selection and remove have zero medians, unrelated insert 4,
append 6, reverse 3, locale 15–16 and permissions 15. No native budget
inference. CSVs include per-set n, nearest-rank p95, maximum and failures.

## 8F–8G. Independent screens

[Screen statistics](step8-followup-results/screen.csv) and
[raw](step8-followup-results/screen/). Fresh full links, short exploratory
3+12 Timeline sets, same direct nested then eager order. Batches have
ten round trips (select → clear or operation → base), no layout read
between updates, same starting and ending state. Per-operation columns
there mean per round trip. The isolated microbenchmarks instead use
4+20 batches, 20 alternating commits on 200 groups, or 20,000
constructions escaping through a global sink. Input tags bypass child
collection. Separate construction, mount, alternating prebuilt patch,
rebuild and teardown. The alternating text and final DOM check keep
the work observable. Mismatch positions 0, 100 and 199 replace one
key in the 200 groups. Mount and teardown alone are below resolution
at the median. Timed loops have no per-node markers.

| Version | Prebuilt ×20 | Mismatch first/middle/last ×20 | Select pair ×10 | Edit pair ×10 | Dispatch pair ×10 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Unchanged | 3.5 | 4 / 3 / 3 | 91.5 | 85 | 300.5 |
| Singleton | 3 | 3 / 2 / 2 | 76 | 71 | 310 |
| Positional including size changes | 3 | 2 / 2 / 1 | 79 | 70.5 | 288 |
| Stable sequence | 2 | 2 / 2 / 1.5 | 88.5 | 70 | 291.5 |
| Fields draft | see CSV | see CSV | 100.5 | 91.5 | 316.5 |

The [work assertion](../../../cotoami_desktop/ui/src/test/js/renderer-work.mjs)
failed first (202 vs 0). The stable scan checks keys and compatibility
before writing, patches in reverse and returns the old mounted vector.
This preserves normal property repair, local delivery, listener refresh
and final controller traversal. The [counter replay](step8-followup-results/screen/stable/count.log)
passes with 401 equal patches. Select needs 199 scratch triples instead
of 5,202, edit one instead of 5,205, dispatch zero instead of 6,202.
Select scans 7,210 compatible slots plus 199 failing comparisons before
fallback. Reverse fails at the first slot and still moves 199 ranges.
A late mismatch can cost an extra full pass. The isolated numbers include
nested hits even on a parent mismatch. Neither singleton nor positional
growth justifies an additional path on the short evidence.

VNode.Element and Group expose Vector children, Root pattern matches
them and custom modifiers including Part and Kind inspect Fields then
copy. The draft prototype keeps map values immutable, preflights the
modifier list and publishes one Fields only for two or more recognized
attribute/style/event writes. Custom, mixed and special modifiers use
the original fold. A specialized Field subclass adds a writer function
and a captured modifier, and still pays for map updates. Input construction
medians for empty/class/attributes/events/part were 1/2/3/4/3 ms per
20,000 for both links. There is no gain to offset extra machinery or
justify expanding it to special fields. Discard the draft.

## Decision and noise

Retain only the stable path (364bfdbc, 16 added renderer lines).
[Paired results](step8-followup-results/pairs.csv), [raw](step8-followup-results/pairs/).
Alternate AB, BA, AB with lane order reversed in the second set.
Three independent 10+100 sets per cell. Direct nested 200 ms medians
and nearest-rank p95 are listed in execution-set order.

| Operation | Baseline medians | Stable medians | Baseline p95 | Stable p95 |
| --- | --- | --- | --- | --- |
| Select | 5 / 5 / 5 | 4 / 4 / 4 | 6 / 6 / 6 | 4 / 5 / 5 |
| Clear | 4.5 / 4 / 4 | 3 / 4 / 4 | 8 / 7 / 7 | 4 / 4 / 5 |
| Edit | 5 / 4 / 4 | 3 / 3 / 3 | 7 / 7 / 6 | 4 / 4 / 5 |

Hosted nested select also went from 5 to 4 in each pair. At 20 the
primary direct medians were 0–1 ms and p95 1 ms. No small-row claim.
At 200 edit cleared the relative threshold (40%, 25%, 25%). The
1 ms noise floor includes the unchanged 4–5 ms edit spread. Check
[ten round trips](step8-followup-results/confirm.csv) in three separate
3+12 repeats ([raw](step8-followup-results/confirm/)). Edit plus reset
fell from 86/91.5/84.5 to 63.5/66/62 ms. Each difference exceeds the
7 ms unchanged batch spread. Select plus clear fell from 90.5/99/90.5
to 75/71/71.5, exceeding the 8.5 ms spread but under 20% in the first
pair. These corroborate direction without attributing all savings
to one half. Clear alone does not qualify. Maxima are noisy (one
baseline edit 90 ms, one candidate theme 50 ms). Dispatch and theme
pairs improved by less than 20%. One theme batch p95 rose to 359 ms
from 310, with no repeated increase. No eliminated GC claim.

## 8H. Residual collections

The array screen uses the accepted path with a private, explicitly
initialized js.Array for the remaining result slots, including conversion
back by Vector.tabulate. Mismatch batches at first/middle/last were
2/2/1 ms against stable 2/2/1.5. Select plus clear 73.5 and edit plus
reset 64.5 ms are inside the stable confirmation ranges. The additional
loop and conversion do not earn a place. A second Fields screen on
stable (78.5 and 62.5 ms) also fails to justify a change.

Skip dictionary and public child storage changes. The remaining scratch
lookup applies to only 199 nine-slot lists on selection, a single slot
on edit and none on dispatch. The whole prebuilt patch of 200 groups
costs about 0.1 ms per operation in the isolated stable workload. That
is a scale check, not a bound on Timeline itself. Of 5,599 submitted
tags on selection 3,200 carry just one modifier and 400 none. Even
20,000 three-write input builds take about 3 ms including publication.
The mixed children workload takes 7 ms per 20,000 including scalar,
optional and sequence normalization. Neither experiment isolates a
millisecond of recoverable map or Vector cost per Timeline edit. A
private dictionary would need own-key handling, iteration and conversion
for public maps and retained custom snapshots. A second child buffer
would still require immutable Vector publication. No mutable aliases,
cross-render scratch, new cache or ownership changes were retained.

## Reproduction

Run from Desktop UI, serially. Keep the attached window frontmost.
The script refuses duplicate set names. Shared compiler and Swift outputs
are temporary. The initial run used f3941592 renderer sources with the
new test scripts. The second uses 364bfdbc. The standalone lane keeps
the translation workaround and React metafile check. Start with fresh
paths under target. For the initial run only, after build save
target/TimelineProbe.js as target/FollowBaseline.js. To recreate that
link without changing the checkout, use the base screen below.

```sh
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
mkdir target/follow
sbt 'testOnly marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec'
sh src/test/js/timeline-phases.sh > target/follow/phases.txt
node src/test/js/timeline-phase-report.mjs target/follow/phases.txt
sh src/test/js/timeline-walk.sh > target/follow/walk.txt
node src/test/js/timeline-walk-report.mjs target/follow/walk.txt
export STEP8_DIR=target/follow/final
for phase in count build sample normal extended; do
  sh src/test/js/timeline-step8.sh "$phase" || exit 1
done
node src/test/js/renderer-work.mjs "$STEP8_DIR"/profile-200*
for mode in warm normal extended; do
  node src/test/js/timeline-report.mjs "$STEP8_DIR" "$mode" step8
done
```

The original output directory was target/follow/f3941592. For archived
data replace STEP8_DIR with step8-followup-results/raw or final/raw.
Use warm step8 for pairs. Raw .log.gz files use gzip -nc. Phase and
walk files keep WebKit/events lines only. Decompress before reporting.
The screens read the old Root with git show for rejected alternatives.
Use the scripts at this revision with f3941592 reachable.

```sh
for v in base single plain stable fields stable-fields array; do
  sh src/test/js/renderer-screen.sh "$v" "target/follow/$v" || exit 1
  case "$v" in
    base) cp target/RendererScreen.js target/FollowBaseline.js ;;
    stable) cp target/RendererScreen.js target/StableProbe.js ;;
  esac
done
sh src/test/js/renderer-count.sh stable target/follow/stable-count
sh src/test/js/renderer-pairs.sh target/follow/pairs
sh src/test/js/renderer-confirm.sh target/follow/confirm
node src/test/js/renderer-report.mjs target/follow/{base,single,plain,stable,fields,stable-fields,array}
node src/test/js/renderer-report.mjs target/follow/confirm
```

The last two screens were run after pairs. Profile count, smoke,
timing, batches and microbenchmarks use distinct invocations. The
[excluded runs](step8-followup-results/excluded/) include four
inner/outer warm starts and one normal start without focus. Replayed
with `sh src/test/js/renderer-retry.sh target/follow/f3941592 target/follow/retry FollowBaseline`,
then retry → retry2 for the four still without focus. This waits up to
120 frames before recording focus. The first confirmation series also
had a background start and was repeated in full as confirm2. Keep
the archived foreground replacement in confirm. Display idle coincided
with throttled callbacks. Used caffeinate -di for confirmation, later
screens, interaction retry and final matrix, and a brief display wake
during the excluded batch. Power and thermal state may still vary.
No timeout limit or assertion was relaxed.

## Behavior

[Regression summary](step8-followup-results/regressions.txt).
Ran the [Step 7 verification block](step7.md#reproduction-and-verification)
with target/follow/ignore as the backup. Initial sbt lock access required
running outside the workspace sandbox. Focused tests passed 82 before
the two new cases, 84 on each screen. The full suite passed 229 tests
in 39 suites versus 227 in 38, plus 18 Node tests. Vite passed with
warnings, dist/.gitignore restored. No timelineReplay, cotoamiMetrics,
TimelineSlice, walkMark, rendererRun, rendererSink or timelineCount in
ordinary dist JS. The direct interaction entry timed out after menu
popover on its first run. Resumed at that command and both interaction
entries passed with 25 grid frames, 40/60/24 deltas and zero final map
resources. All six optimized entries passed including isolated Step 3.
Mutation counts 0/1/1/1/2/4, focus 1..3, drag 90 and offsets 91/17/91.

Seeds 701/811/997 exercise 60 steps each against eager roots. New
mixed-key sequences use an independent index/key model of surviving
buttons, expected text, click offers and controller notifications.
LocalSpec separately exercises pending work on moved, removed and
reopened targets. The immutable snapshot case covers recursion, repeated
modifiers, failed builds, two roots and rendering the old description
again. The three 20-row cycles retained inner/nested 20, outer 1,
projected 0, all zero after unmount. Keep whole-model lanes test-only.
Physical J1–J7, synthetic J7, D4, FLIP, release and runtime verification
remain open. No production Timeline, Program or Runtime changes.

## Final matrix

[Warm](step8-followup-results/final/warm.csv),
[normal](step8-followup-results/final/normal.csv),
[extended](step8-followup-results/final/extended.csv),
[raw](step8-followup-results/final/raw/). Same sampling as controls,
all foreground at entry. Ranges of three 200-row medians in ms.

| Lane | Select | Clear | Same | Edit | Dispatch | Theme | Normal select |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| React | 4 | 3 | 0 | 3 | 13 | 13 | 17–19 |
| Hosted eager | 17 | 14 | 13 | 14 | 15–16 | 13 | 20–21 |
| Direct eager | 16–17 | 13–14 | 12–13 | 12–13 | 15–16 | 12–13 | 14–15 |
| Hosted inner | 4 | 4 | 3 | 3–4 | 14–15 | 14 | — |
| Direct inner | 4 | 3 | 3 | 3 | 14 | 13 | — |
| Hosted outer | 14 | 13–14 | 0 | 13 | 13 | 13 | — |
| Direct outer | 14 | 13–14 | 0 | 13–13.5 | 13 | 13 | — |
| Hosted nested | 4 | 3–3.5 | 0 | 3 | 13 | 14 | 17 |
| Direct nested | 4 | 3 | 0 | 3 | 13 | 14 | 4–5 |
| React projected | 4 | 3–4 | 0 | 0 | 13 | 13 | 19–20 |
| Hosted projected | 4 | 4 | 0 | 0 | 14 | 14 | 17 |
| Direct projected | 4 | 4 | 0 | 0 | 14 | 14 | 5 |

Direct nested warm p95 for select/clear/edit is 4/4/4 in each set.
Theme p95 is 16–17 with one 65 ms maximum. Extended first selection
takes 4 ms (p95 5), clear 4, add/move/remove 0, unrelated insert 3,
append 5, reverse 3–4 and locale/permission 14. At 1,000, n=2 per
set, direct nested select takes 24–31 vs React 24–26 and edit 22–25
vs 16–18. Theme still ranges from 80.5 to 117.5. Neither parity nor
a stable tail follows from two trials.

Run `node src/test/js/renderer-work.mjs "$after"/profile-200* "$before"/profile-200*`
with after and before set to final/raw and raw respectively. All 180
lane/operation combinations match for mutations, articles, parses and
work outside matching. Layout traces agree including 108/141/91.
The mixed viewer records seven visible on slice lanes and five on
projected React. Plain React had six initially and five in the repeat
at the first-frame snapshot. The asynchronous viewer is a correctness
check only. Fit, zoom, focus return, queued work and teardown checks
passed. No fixture or predicate changes.

### Eager regression check

The final matrix showed slower eager select. Ran
`caffeinate -di sh src/test/js/renderer-pairs.sh target/follow/eager eager`
with the same saved links and warm reporter.
[Pairs](step8-followup-results/eager.csv), [raw](step8-followup-results/eager/).
At 200 direct eager select rose from 16/15/16 to 17/17/17 ms,
hosted from 16/16.5/16 to 17 throughout. Direct build went from
11/11/12 to 14/14/13 while delivery fell from 5/4/5 to 3 throughout.
Direct dispatch rose from 15 to 16 with two candidate maxima of
67 and 75 ms, p95 17–18 vs 18–19. Hosted dispatch fell from 17
to 16. Build precedes reconciliation. These intervals cannot tell us
whether earlier commits affected later allocation, JIT or GC behavior.
Do not dismiss the repeated slowdown or infer its cause. Direct eager
clear, equal, edit and theme improved across pairs, and normal direct
select did not repeat the regression. Keep the single path for the
confirmed primary nested edit improvement, unchanged behavior and
lower matching work. Revisit synchronous eager build and occasional
long tails before any production performance claim.
