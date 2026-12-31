#!/bin/sh
# Additional matched endpoint control with no hooks in any main source.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK LOAD_TRACE COST_TRACE
dir=$1
mkdir "$dir"
mkdir -p target/runtime
cp src/main/scala/marubinotto/fui/Runtime.scala target/runtime/Runtime.scala
sh src/test/js/timeline.sh RuntimeProbe
# Only one outstanding send in this Timeline lane.
sed "s/if(lane.startsWith('direct')) current=row/current=row/" src/test/js/runtime-run.js >target/runtime/control.js
grep -q '^ *current=row$' target/runtime/control.js
for n in 20 200; do
  sh src/test/js/timeline-run.sh runtime-control "$n" direct-eager,runtime-eager,direct-nested,runtime-nested 10 100 >"$dir/$n.log"
  gzip "$dir/$n.log"
done
node src/test/js/runtime-control.mjs "$dir" >"$dir/report.csv"
