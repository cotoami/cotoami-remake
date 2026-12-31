#!/bin/sh
set -eu
entry=${1:-TimelineProbe}
sources='((Test / scalaSource).value / "cotoami/subparts" ** "Timeline*.scala").get.filterNot(_.getName.endsWith("Spec.scala")) ++ Seq("examples/Viewer.scala","examples/Driver.scala","react/Bridge.scala").map(p => (Test / scalaSource).value / "marubinotto" / p)'
# An unrelated eagerly initialized translation creates a React fragment.
# Only the standalone link gets lazy copies, never alter application sources.
prepare='show scalaVersion'
if [ "$entry" = TimelineStandalone ] || [ "$entry" = RuntimeProbe ]; then
  mkdir -p target/timeline-text
  sed 's/val ModalNodeIcon_inputImage/def ModalNodeIcon_inputImage/' src/main/scala/cotoami/i18n/Text.scala > target/timeline-text/Text.scala
  for file in src/main/scala/cotoami/i18n/text/*.scala; do
    sed 's/val ModalNodeIcon_inputImage/lazy val ModalNodeIcon_inputImage/' "$file" > "target/timeline-text/${file##*/}"
  done
  prepare='set Compile / sources := { val dir = target.value / "timeline-text"; (Compile / sources).value.map(f => if (f.getPath.contains("/cotoami/i18n/") && (dir / f.getName).exists) dir / f.getName else f) }'
fi
profile='show scalaVersion'
if [ "$entry" = RuntimeProbe ]; then
  sources="$sources"' :+ ((Test / scalaSource).value / "cotoami/subparts/RuntimeProbe.scala")'
  profile='set Compile / sources := (Compile / sources).value.map(f => if (f.getPath.endsWith("/fui/Runtime.scala")) target.value / "runtime" / "Runtime.scala" else f)'
fi
if [ "${COST_TRACE:-}" = 1 ]; then
  node src/test/js/runtime-cost.mjs
  profile='set Compile / sources := (Compile / sources).value.map(f => if (Seq("/fui/Runtime.scala","/vdom/Root.scala","/subparts/TimelineSlice.scala").exists(f.getPath.endsWith)) target.value / "runtime" / f.getName else f)'
fi
if [ "${TIMELINE_PROFILE:-}" = 1 ]; then
  node src/test/js/timeline-profile.mjs
  profile='set Compile / sources := { val dir = target.value / "timeline-profile"; (Compile / sources).value.map(f => if (Seq("/marubinotto/vdom/VNode.scala","/marubinotto/vdom/Root.scala","/cotoami/subparts/SectionTimeline.scala","/cotoami/subparts/TimelineSlice.scala").exists(f.getPath.endsWith)) dir / f.getName else f) }'
fi
sbt "$prepare" "set Compile / sources ++= $sources" "$profile" \
    "set Compile / mainClass := Some(\"cotoami.subparts.$entry\")" \
    'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "timeline"' fullLinkJS
node_modules/.bin/esbuild target/timeline/main.js --bundle --minify --outfile=target/$entry.js --metafile=target/$entry.json
if [ "$entry" = TimelineStandalone ] || [ "$entry" = RuntimeProbe ]; then
  ! grep -qE 'node_modules/(react|react-dom)/' "target/$entry.json" || exit 1
fi
if [ "${TIMELINE_PROFILE:-}" = 1 ]; then cp "target/$entry.js" target/TimelineProfile.js; fi
