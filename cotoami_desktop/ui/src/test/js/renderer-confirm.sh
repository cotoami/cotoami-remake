#!/bin/sh
# Same saved links as renderer-pairs.sh. One sample is ten round trips.
set -eu
out=$1
mkdir "$out"
node src/test/js/renderer-batch.mjs
for i in 1 2 3; do
  order="FollowBaseline StableProbe"
  if [ "$i" = 2 ]; then order="StableProbe FollowBaseline"; fi
  for entry in $order; do
    sed "s/^entry=TimelineProbe$/entry=$entry/;s|src/test/js/timeline-run.js|target/renderer-batch.js|" src/test/js/timeline-run.sh >target/confirm.sh
    sh target/confirm.sh batch 200 direct-nested 3 12 >"$out/$i-$entry.log"
  done
done
