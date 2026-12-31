#!/bin/sh
# Repeat with a stable row callback. No change to the runtime or workload.
set -eu
d=$1
mkdir "$d"
for mode in work link clean; do
  sh src/test/js/readiness.sh "$d/$mode-build" "$mode"
  phases=$mode
  if [ "$mode" = link ]; then phases='screen sets'; fi
  for phase in $phases; do
    sh src/test/js/delivery-sets.sh "$d/$phase" "$d/$mode-build" "$phase"
    sh src/test/js/readiness-retry.sh "$d/$phase-retry" "$d/$mode-build" "$d/$phase"
  done
done
