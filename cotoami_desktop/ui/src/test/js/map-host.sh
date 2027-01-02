#!/bin/sh
set -eu
sbt 'set Compile / sources += baseDirectory.value / "src/test/scala/marubinotto/components/MapProbe.scala"' \
  'set Compile / mainClass := Some("marubinotto.components.MapProbe")' \
  'set Compile / fastLinkJS / scalaJSLinkerOutputDirectory := target.value / "map-probe"' fastLinkJS
node_modules/.bin/esbuild node_modules/maplibre-gl/dist/maplibre-gl-worker.mjs --bundle --minify --outfile=target/interaction-worker.txt
node_modules/.bin/esbuild src/test/js/map-host.js --bundle --minify --outfile=target/map-host.js
swift src/test/swift/BrowserProbe.swift target/map-host.js attached
