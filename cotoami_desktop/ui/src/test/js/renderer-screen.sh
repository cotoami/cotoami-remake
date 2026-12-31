#!/bin/sh
# Run sequentially after the Step 8 matrix. Each set must be new.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK
variant=$1
out=$2
mkdir "$out"
node src/test/js/renderer-copy.mjs "$variant"
copy='set Compile / sources := { val dir = target.value / "renderer-copy"; (Compile / sources).value.map(f => if (f.getPath.contains("/marubinotto/vdom/") && (dir / f.getName).exists) dir / f.getName else f) }'
sbt "$copy" 'testOnly marubinotto.vdom.* cotoami.subparts.TimelineSliceSpec cotoami.subparts.TimelineRetentionSpec' > "$out/tests.txt"
sbt 'set Compile / sources := Seq((Compile / scalaSource).value / "marubinotto/vdom/Controller.scala") ++ (target.value / "renderer-copy" ** "*.scala").get :+ ((Test / scalaSource).value / "marubinotto/vdom/RendererProbe.scala")' \
  'set Compile / mainClass := Some("marubinotto.vdom.RendererProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "renderer-link"' fullLinkJS
cat target/renderer-link/main.js src/test/js/renderer-probe.js > target/renderer.js
swift src/test/swift/BrowserProbe.swift target/renderer.js timeline > "$out/micro.txt"
sources=$(sed -n "s/^sources='\(.*\)'$/\1/p" src/test/js/timeline.sh)
test -n "$sources"
sbt "$copy" "set Compile / sources ++= $sources" \
  'set Compile / mainClass := Some("cotoami.subparts.TimelineProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "renderer-timeline"' fullLinkJS
node_modules/.bin/esbuild target/renderer-timeline/main.js --bundle --minify --outfile=target/RendererScreen.js
sed 's/^entry=TimelineProbe$/entry=RendererScreen/' src/test/js/timeline-run.sh > target/renderer-run.sh
sh target/renderer-run.sh warm 200 direct-nested,direct 3 12 > "$out/screen.log"
node src/test/js/renderer-batch.mjs
sed 's|src/test/js/timeline-run.js|target/renderer-batch.js|' target/renderer-run.sh >target/renderer-batch.sh
sh target/renderer-batch.sh batch 200 direct-nested 3 12 > "$out/batch.log"
