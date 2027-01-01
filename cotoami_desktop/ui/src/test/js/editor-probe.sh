#!/bin/sh
set -eu
sbt 'set Compile / sources += baseDirectory.value / "src/test/scala/cotoami/subparts/EditorProbe.scala"' \
  'set Compile / mainClass := Some("cotoami.subparts.EditorProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "editor-probe"' fullLinkJS
node_modules/.bin/esbuild src/test/js/editor-probe.js --bundle --minify --outfile=target/editor.js
swift src/test/swift/BrowserProbe.swift target/editor.js timeline
