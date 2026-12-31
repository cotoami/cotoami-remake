#!/bin/sh
# Run serially from Desktop UI. Keep compiler logs outside archived traces.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK COST_TRACE LOAD_TRACE
dir=$1
mkdir "$dir"
sbt 'testOnly marubinotto.fui.* marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec' >"$dir/targeted" 2>&1
sbt test >"$dir/full" 2>&1
node --test src/test/js/*.test.js >"$dir/node" 2>&1
cp dist/.gitignore "$dir/ignore"
trap 'cp "$dir/ignore" dist/.gitignore' EXIT
node_modules/.bin/vite build >"$dir/vite" 2>&1
cp "$dir/ignore" dist/.gitignore
if grep -lE 'runtimeMark|openRuntime|timelineReplay|cotoamiMetrics|TimelineSlice|openLoad' dist/assets/*.js; then exit 1; fi
sh src/test/js/runtime-link.sh
if grep -E 'node_modules/(react|react-dom)/' target/RuntimeProbe.json; then exit 1; fi
sh src/test/js/runtime-regression.sh "$dir/regression"
sh src/test/js/widget-probe.sh
sh src/test/js/widget-probe.sh bridge
sh src/test/js/widget-probe.sh mermaid
sh src/test/js/interactions.sh
sh src/test/js/interactions.sh bridge
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/BrowserProbe.scala")' 'set Compile / mainClass := Some("marubinotto.vdom.BrowserProbe")' 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "vdom-probe"' fullLinkJS
swift src/test/swift/BrowserProbe.swift target/vdom-probe/main.js
