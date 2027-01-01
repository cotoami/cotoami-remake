#!/bin/sh
set -eu
sbt 'set Compile / sources ++= Seq("TimelineReplay","TimelineProjection","TimelineMotionProbe").map(n => baseDirectory.value / "src/test/scala/cotoami/subparts" / (n + ".scala"))' \
  'set Compile / mainClass := Some("cotoami.subparts.TimelineMotionProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "timeline-motion"' fullLinkJS
echo "import './main.js'; import '../../src/test/js/timeline-motion.js'" >target/timeline-motion/entry.js
node_modules/.bin/esbuild target/timeline-motion/entry.js --bundle --minify --outfile=target/timeline-motion/probe.js
swift src/test/swift/BrowserProbe.swift target/timeline-motion/probe.js timeline
