#!/bin/sh
set -eu
sources='((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get ++ Seq("Driver","Editing","MapSession","InteractionProbe").map(n => (Test / scalaSource).value / "marubinotto/examples" / (n + ".scala"))'
entry=examples.InteractionProbe
out=interactions
if [ "${1:-}" = bridge ]; then
  sources="($sources)"' ++ ((Compile / scalaSource).value / "marubinotto/react" ** "*.scala").get ++ Seq("Bridge","InteractionBridge").map(n => (Test / scalaSource).value / "marubinotto/react" / (n + ".scala"))'
  entry=react.InteractionBridge
  out=interactions-bridge
fi
if [ "${SKIP_LINK:-}" != 1 ]; then
  sbt "set Compile / sources := $sources" \
      "set Compile / mainClass := Some(\"marubinotto.$entry\")" \
      "set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / \"$out\"" fullLinkJS
fi
node_modules/.bin/esbuild node_modules/maplibre-gl/dist/maplibre-gl-worker.mjs --bundle --minify --outfile=target/interaction-worker.txt
echo "import '../src/test/js/interactions.js'; import './$out/main.js'" > target/$out-entry.js
node_modules/.bin/esbuild target/$out-entry.js --bundle --outfile=target/$out.js
swift src/test/swift/BrowserProbe.swift target/$out.js attached
