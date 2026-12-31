#!/bin/sh
set -eu
entry=${1:-TimelineProbe}
sources='((Test / scalaSource).value / "cotoami/subparts" ** "Timeline*.scala").get.filterNot(_.getName.endsWith("Spec.scala")) ++ Seq("examples/Viewer.scala","examples/Driver.scala","react/Bridge.scala").map(p => (Test / scalaSource).value / "marubinotto" / p)'
# An unrelated eagerly initialized translation creates a React fragment.
# Only the standalone link gets lazy copies, never alter application sources.
prepare='show scalaVersion'
if [ "$entry" = TimelineStandalone ]; then
  mkdir -p target/timeline-text
  sed 's/val ModalNodeIcon_inputImage/def ModalNodeIcon_inputImage/' src/main/scala/cotoami/i18n/Text.scala > target/timeline-text/Text.scala
  for file in src/main/scala/cotoami/i18n/text/*.scala; do
    sed 's/val ModalNodeIcon_inputImage/lazy val ModalNodeIcon_inputImage/' "$file" > "target/timeline-text/${file##*/}"
  done
  prepare='set Compile / sources := { val dir = target.value / "timeline-text"; (Compile / sources).value.map(f => if (f.getPath.contains("/cotoami/i18n/") && (dir / f.getName).exists) dir / f.getName else f) }'
fi
sbt "$prepare" "set Compile / sources ++= $sources" \
    "set Compile / mainClass := Some(\"cotoami.subparts.$entry\")" \
    'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "timeline"' fullLinkJS
node_modules/.bin/esbuild target/timeline/main.js --bundle --minify --outfile=target/$entry.js
