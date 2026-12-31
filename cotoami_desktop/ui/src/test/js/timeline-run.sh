#!/bin/sh
# mode, row count, comma-separated lanes, warmups, trials
set -eu
entry=TimelineProbe
if [ "$1" = runtime-control ] || [ "$1" = load ] || [ "$1" = runtime ] || [ "$1" = runtime-count ]; then entry=RuntimeProbe; fi
case "$1" in profile*) entry=TimelineProfile ;; esac
if [ "$3" = direct ]; then entry=TimelineStandalone; fi
node_modules/.bin/sass --no-source-map assets/css/app/_coto-flow.scss target/flow.css
{
  cat "target/$entry.js"
  printf '\n;window.config=["%s",%s,"%s",%s,%s];\n' "$@"
  printf 'document.head.appendChild(document.createElement("style")).textContent=`'
  cat target/flow.css
  printf '`;\n'
  if [ "${COST_TRACE:-}" = 1 ]; then cat src/test/js/runtime-dom.js; fi
  if [ "$1" = runtime-control ]; then cat target/runtime/control.js; elif [ "$1" = load ]; then cat src/test/js/load-run.js; elif [ "$entry" = RuntimeProbe ]; then cat src/test/js/runtime-run.js; else cat src/test/js/timeline-run.js; fi
} > target/timeline-run.js
swift src/test/swift/BrowserProbe.swift target/timeline-run.js timeline
