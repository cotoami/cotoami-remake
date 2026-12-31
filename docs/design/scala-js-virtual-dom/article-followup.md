# Timeline article and layout experiments after Step 9

Test sources only, following the [readiness decision](step9-readiness.md)
and React fixes through 41e41e79. No production rollout. Keep the prior
measurements as historical evidence.

## Repost identity

The [pre-fix run](step9-readiness-results/4cbe671d/tests/before.txt)
added a real button click to the existing mounted article comparison.
Both explicit lanes sent Room instead of Renamed here when only the
focused room name changed at the same timestamp. React and eager
delivery agreed on the replacement. The focused room is omitted from
the visible labels, so equal markup alone cannot detect the stale action.

At 4cbe671d ArticleInput.same checks the actual dialog's post,
original and ordered alreadyPostedIn entities by reference in addition
to structural equality. This keeps the existing domain equality rules
and construction of Modal.Repost. There is no deferred repository lookup.
The negative control still proves structural equality for the changed
input. The new predicate misses only at the shell for this case. A fresh
dialog over the same immutable references can still reuse the article.
[Extended tests](step9-readiness-results/4cbe671d/tests/extended.txt)
include the direct root, React bridge, original React article, seeded
differentials, focus, disclosure, pending work, body and viewer checks.

## Retention and work

The projection control now constructs Root from the dependencies used
by this article. It excludes graphLoaded, graphLoading and reordering
and scopes deletion and pinning to the current entity. Nodes, rooms,
links and selection are still shared by that control. It is not a
general replacement for application Context. Prefer the explicit
article for further experiments. It carries individual entities and
presentation data, without a Root, Model or per-ID cache.

Three rounds of twenty edits retained zero enumerable original Models,
post maps, unrelated sentinel posts or changing graphLoaded sets in
both project and explicit. Project previously retained twenty graphLoaded
sets. Inner and nested still expose twenty of each and outer one as
positive controls. Teardown reached zero. The identity walk cannot
observe closure environments, native references or garbage collection.

[Work counts](step9-readiness-results/4cbe671d/work/report.csv) at 200
confirm one explicit shell and one body built for an edit, with 200
input resolutions and comparisons. Selection still changes 200 shells.
See the [screen including 1,000 rows](step9-readiness-results/4cbe671d/screen/).
The two React fixes since Step 9 are outside the timed slice.

## Reproduction

From Desktop UI on macOS, use a fresh parent and keep the attached window
foregrounded. Use the source sets at 4cbe671d. The before log used the
new click assertion with the old predicate on 41e41e79. The final run
adds the graph churn hook. See [Step 9](step9-readiness.md) for the
timing endpoints, order, budgets and archive commands.

```sh
mkdir target/NEW
node src/test/js/readiness-copy.mjs
node src/test/js/readiness-generations.mjs
sbt 'set Test / sources := (Test / sources).value.map(f => { val alt = target.value / "readiness-src" / f.getName; if (alt.exists) alt else f })' 'testOnly cotoami.subparts.TimelineSliceSpec cotoami.subparts.GenerationSpec cotoami.subparts.ArticleReadinessSpec cotoami.subparts.TimelineRetentionSpec'
caffeinate -di sh src/test/js/readiness-stable.sh target/NEW/stable
```

## Observations and limits

[Attached results](step9-readiness-results/4cbe671d/sets/report.csv),
10 warm cycles then 100 measured per set, three sets, no endpoint
focus retries. At 200 rows the explicit edit event-to-observed-DOM
p95 was 1/1/2 ms versus React 6/7/7 ms. Selection was 7/6/7 versus
7/8/7 ms. The explicit edit range matches the prior 1/2/1 ms p95
within the clock resolution. The [mixed bursts](step9-readiness-results/4cbe671d/sets/tails.csv)
at 200 and 8 ms intervals drained in 42 ms p95 in every set, including
40 ms intended spacing. See the [clean runtime](step9-readiness-results/4cbe671d/clean/).
These are slice observations. No paint or full-app latency conclusion.

## FLIP

At 7ee68975 the test caller captures positions before the first root
write relative to a stable common scroll container. Subtract its origin
and add its scroll offset in both snapshots. This accounts for preceding
sibling changes without animating scroll. The caller clears its snapshot
after commit. Without a fresh snapshot skip motion. Cancel on invalidation,
reduced motion or disposal. Discard retained elements after disposal.

[Attached checks](step9-readiness-results/7ee68975/tests/attached.txt)
measured 100 px of motion including 60 above the list. List-relative
geometry saw only 40. The updated calculation saw all 100. Direct and
bridged runs also checked interruption, replacement under a reused ID,
focus, selection, wrapping, image decode and reduced motion. Reproduce
from Desktop UI with the existing interaction runners and the isolated
WebKit check.

```sh
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
node_modules/.bin/esbuild src/test/js/readiness-interactions.js --bundle --minify --outfile=target/NEW/check.js
swift src/test/swift/BrowserProbe.swift target/NEW/check.js timeline
sbt test
node --test src/test/js/*.test.js
```

Keep Timeline on React. The measured slice and caller-owned geometry
cover the reproduced failures. Before a production trial check the
complete article and viewer lifetimes, actual heap after pending work,
scroll restoration through pagination, native interaction and paint.
No renderer-wide lifecycle or scheduling change.
