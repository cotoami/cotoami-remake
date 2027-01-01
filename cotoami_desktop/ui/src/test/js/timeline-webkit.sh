#!/bin/sh
set -eu
sbt 'set Compile / sources ++= Seq("TimelineReplay","TimelineProjection","TimelineWebKitProbe").map(n => baseDirectory.value / "src/test/scala/cotoami/subparts" / (n + ".scala"))' \
  'set Compile / mainClass := Some("cotoami.subparts.TimelineWebKitProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "timeline-webkit"' fullLinkJS
echo "import './main.js'; import '../../src/test/js/timeline-webkit.js'" >target/timeline-webkit/entry.js
case "${COTOAMI_CHECK_OWNERSHIP:-baseline}" in
  baseline|closures|paths|clear) mode=${COTOAMI_CHECK_OWNERSHIP:-baseline} ;;
  *) echo "Unknown ownership control" >&2; exit 1 ;;
esac
node_modules/.bin/esbuild target/timeline-webkit/entry.js --banner:js="globalThis.timelineOwnership=\"$mode\";" --bundle --minify --outfile=target/timeline-webkit/probe.js
swift src/test/swift/BrowserProbe.swift target/timeline-webkit/probe.js timeline
