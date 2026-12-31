#!/bin/sh
# Run only after the initial timing batch. Preserve both failed and replacement sets.
set -eu
d=$1
for phase in screen sets; do
  sh src/test/js/readiness-retry.sh "$d/$phase-retry" "$d/link1" "$d/${phase}1"
done
for mode in work clean; do
  sh src/test/js/readiness.sh "$d/$mode-build1" "$mode"
  sh src/test/js/delivery-sets.sh "$d/${mode}1" "$d/$mode-build1" "$mode"
done
mkdir "$d/interaction"
node_modules/.bin/esbuild src/test/js/readiness-interactions.js --bundle --minify --outfile="$d/interaction/check.js"
swift src/test/swift/BrowserProbe.swift "$d/interaction/check.js" timeline >"$d/interaction/attached.log"
mkdir "$d/repository"
node src/test/js/readiness-copy.mjs
node src/test/js/readiness-generations.mjs
sbt 'set Test / sources := (Test / sources).value.map(f => { val alt = target.value / "readiness-src" / f.getName; if (alt.exists) alt else f })' 'testOnly cotoami.subparts.GenerationSpec' >"$d/repository/tests" 2>&1
