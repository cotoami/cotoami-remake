#!/bin/sh
# mode, row count, comma-separated lanes, warmups, trials
set -eu
entry=TimelineProbe
case "$1" in profile*) entry=TimelineProfile ;; esac
if [ "$3" = direct ]; then entry=TimelineStandalone; fi
node_modules/.bin/sass --no-source-map assets/css/app/_coto-flow.scss target/flow.css
{
  cat "target/$entry.js"
  printf '\n;window.config=["%s",%s,"%s",%s,%s];\n' "$@"
  printf 'document.head.appendChild(document.createElement("style")).textContent=`'
  cat target/flow.css
  printf '`;\n'
  cat src/test/js/timeline-run.js
} > target/timeline-run.js
swift src/test/swift/BrowserProbe.swift target/timeline-run.js timeline
