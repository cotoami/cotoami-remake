# Step 2 — React experiments

The migration to a Scala.js virtual DOM is planned regardless of the
React results. Use these experiments to establish an optimized comparison
and isolate improvements that can benefit both implementations. Track
[performance and design outcomes](../scala-js-virtual-dom.md#experiments-and-decision-criteria)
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

This test isolates construction counts. It does not measure release
latency or exercise the full Cotoami repository. For the next experiment,
audit the actual Timeline row inputs and dispatch lifetime before adding
an opt-in boundary. Compare P7 and P8 with the [original React results](step1.md#react-release-run).
