#!/bin/sh
# Run from ui, passing the local Playwright WebKit pw_run.sh path.
set -eu
webkit=${1:?expected path to pw_run.sh}
test -x "$webkit"
out=target/timeline-heap
sh src/test/js/timeline-heap.sh
node_modules/.bin/esbuild "$out/main.js" --bundle --minify --outfile="$out/browser.js"
for variant in react timeline; do
  node --expose-gc --trace-gc-nvp src/test/js/timeline-allocation.cjs \
    "$PWD/$out/probe.cjs" "$variant" >"$out/$variant.trace"
  python3 src/test/js/timeline-allocation.py <"$out/$variant.trace" >"$out/v8-$variant.json"
  node src/test/js/timeline-jsc.mjs "$webkit" "$variant" >"$out/jsc-$variant.json"
done
