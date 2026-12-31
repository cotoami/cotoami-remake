#!/bin/sh
# Replay the work assertion on a generated Root, separately from timings.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
out=$2
mkdir "$out"
node src/test/js/renderer-copy.mjs "$1"
sed 's|node src/test/js/timeline-profile.mjs|node src/test/js/timeline-profile.mjs target/renderer-copy/Root.scala|' src/test/js/timeline.sh >target/renderer-profile.sh
TIMELINE_PROFILE=1 VITE_RENDER_METRICS=1 sh target/renderer-profile.sh
sh src/test/js/timeline-run.sh profile 200 direct-nested,host-nested 0 1 > "$out/count.log"
node src/test/js/renderer-work.mjs "$out/count.log"
