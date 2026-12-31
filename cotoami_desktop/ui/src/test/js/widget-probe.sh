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
elif [ "${1:-}" = mermaid ]; then
  sources='((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get ++ ((Compile / scalaSource).value / "marubinotto/libs/mermaid" ** "*.scala").get :+ ((Compile / scalaSource).value / "marubinotto/libs/DOMPurify.scala") :+ ((Test / scalaSource).value / "marubinotto/examples/Driver.scala") :+ ((Test / scalaSource).value / "marubinotto/examples/Viewer.scala") :+ ((Test / scalaSource).value / "marubinotto/vdom/MermaidProbe.scala")'
  entry=vdom.MermaidProbe
  out=mermaid-probe
fi
sbt "set Compile / sources := $sources" \
    "set Compile / mainClass := Some(\"marubinotto.$entry\")" \
    "set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / \"$out\"" \
    fullLinkJS
file=target/$out/main.js
if [ "$out" != widget-probe ]; then
  node_modules/.bin/esbuild "$file" --bundle --minify --outfile=target/$out.js
  file=target/$out.js
fi
swift src/test/swift/BrowserProbe.swift "$file"
