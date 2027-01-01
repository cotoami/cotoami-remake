#!/bin/sh
set -eu
sbt 'set Compile / sources ++= Seq("TimelineReplay","TimelineProjection","TimelineHeapProbe").map(n => baseDirectory.value / "src/test/scala/cotoami/subparts" / (n + ".scala"))' \
  'set Compile / mainClass := Some("cotoami.subparts.TimelineHeapProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "timeline-heap"' fullLinkJS
node_modules/.bin/esbuild target/timeline-heap/main.js --bundle --define:process.env.NODE_ENV='"production"' --platform=node --format=cjs --outfile=target/timeline-heap/probe.cjs
node --expose-gc src/test/js/timeline-heap.cjs "$PWD/target/timeline-heap/probe.cjs"
