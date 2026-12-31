#!/bin/sh
# From Desktop UI on macOS. Each source set gets a fresh sbt process.
set -eu
sources='((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get ++ ((Test / scalaSource).value / "marubinotto/examples" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")'
entry=examples.WidgetProbe
out=widget-probe
if [ "${1:-}" = bridge ]; then
  sources="($sources)"' ++ ((Compile / scalaSource).value / "marubinotto/react" ** "*.scala").get ++ ((Test / scalaSource).value / "marubinotto/react" ** "Bridge.scala").get :+ ((Test / scalaSource).value / "marubinotto/react/BridgeProbe.scala")'
  entry=react.BridgeProbe
  out=bridge-probe
fi
sbt "set Compile / sources := $sources" \
    "set Compile / mainClass := Some(\"marubinotto.$entry\")" \
    "set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / \"$out\"" \
    fullLinkJS
file=target/$out/main.js
if [ "$out" = bridge-probe ]; then
  node_modules/.bin/esbuild "$file" --bundle --minify --outfile=target/bridge.js
  file=target/bridge.js
fi
swift src/test/swift/BrowserProbe.swift "$file"
