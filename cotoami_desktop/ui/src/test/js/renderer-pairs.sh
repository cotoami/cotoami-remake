#!/bin/sh
# Save TimelineProbe.js as FollowBaseline.js after build, and RendererScreen.js
# as StableProbe.js after screening stable, before starting the next variant.
set -eu
out=$1
mkdir "$out"
sed '/^    out.push(\[mode,n/i\
    for(let attempt=0;!document.hasFocus() && attempt<120;attempt++) await tick()
' src/test/js/timeline-run.js >target/foreground.js
for i in 1 2 3; do
  order="FollowBaseline StableProbe"
  lanes=direct-nested,host-nested
  if [ "$i" = 2 ]; then
    order="StableProbe FollowBaseline"
    lanes=host-nested,direct-nested
  fi
  if [ "${2:-}" = eager ]; then
    lanes=direct,host
    if [ "$i" = 2 ]; then lanes=host,direct; fi
  fi
  for entry in $order; do
    sed "s/^entry=TimelineProbe$/entry=$entry/;s|src/test/js/timeline-run.js|target/foreground.js|" src/test/js/timeline-run.sh >target/pair.sh
    for n in 20 200; do
      sh target/pair.sh warm "$n" "$lanes" 10 100 >"$out/$i-$entry-$n.log"
    done
  done
done
