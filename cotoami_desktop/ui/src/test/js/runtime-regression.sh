#!/bin/sh
# Repeat Step 7 with fresh report paths, then compare Step 8 work.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
out=$1
mkdir "$out"
VITE_RENDER_METRICS=1 sh src/test/js/timeline.sh
for phase in sets experiment; do
  sed "s|target/$phase|$out/$phase|g" "src/test/js/timeline-$phase.sh" >"$out/$phase.sh"
  sh "$out/$phase.sh"
  node src/test/js/timeline-report.mjs "$out/$phase" >"$out/$phase.csv"
done
lanes=react,host,direct,host-body,direct-body,host-row,direct-row
export STEP8_DIR="$out/control"
sh src/test/js/timeline-step8.sh count
node src/test/js/renderer-work.mjs "$STEP8_DIR"/profile-200* \
  ../../docs/design/scala-js-virtual-dom/step8-followup-results/final/raw/profile-200*
sh src/test/js/timeline-run.sh profile 200 "$lanes" 0 1 >"$out/profile.log"
sh src/test/js/timeline-run.sh profile-viewer 20 "$lanes" 0 1 >"$out/profile-viewer.log"
sh src/test/js/timeline-step8.sh build
for mode in viewer layout normal; do
  sh src/test/js/timeline-run.sh "$mode" 20 "$lanes" 2 8 >"$out/sets/$mode.log"
done
node src/test/js/timeline-report.mjs "$out/sets" normal >"$out/normal.csv"
