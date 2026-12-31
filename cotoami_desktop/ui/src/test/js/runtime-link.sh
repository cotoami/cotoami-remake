#!/bin/sh
set -eu
unset TIMELINE_PROFILE VITE_RENDER_METRICS
node src/test/js/runtime-instrument.mjs
sh src/test/js/timeline.sh RuntimeProbe
