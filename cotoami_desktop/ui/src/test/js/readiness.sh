#!/bin/sh
# Desktop UI, serial. Keep build logs in target.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK LOAD_TRACE COST_TRACE
out=$1
mkdir "$out"
git rev-parse HEAD >"$out/revision"
node src/test/js/readiness-copy.mjs
case "$2" in
  test)
    sbt 'testOnly marubinotto.react.FooterReadinessSpec cotoami.subparts.GenerationSpec' >"$out/targeted" 2>&1
    sbt 'set Test / sources := (Test / sources).value.map(f => { val alt = target.value / "readiness-src" / f.getName; if (alt.exists) alt else f })' 'testOnly cotoami.subparts.TimelineSliceSpec cotoami.subparts.GenerationSpec cotoami.subparts.TimelineRetentionSpec' >"$out/extended" 2>&1
    sbt test >"$out/full" 2>&1
    ;;
  link|clean|work)
    profile='show scalaVersion'
    if [ "$2" != clean ]; then
      LOAD_TRACE=1 node src/test/js/runtime-instrument.mjs
      profile='set Compile / sources := (Compile / sources).value.map(f => if (f.getPath.endsWith("/fui/Runtime.scala")) target.value / "runtime" / "Runtime.scala" else f)'
    fi
    if [ "$2" = work ]; then node src/test/js/readiness-work.mjs; fi
    sbt 'set Compile / sources ++= { val p = (Test / scalaSource).value; Seq("cotoami/subparts/DeliveryProbe.scala","cotoami/subparts/ArticleInput.scala","cotoami/subparts/TimelineProjection.scala","cotoami/subparts/TimelineMarkdown.scala","cotoami/subparts/TimelineReplay.scala","marubinotto/examples/Driver.scala","marubinotto/examples/Viewer.scala").map(p / _) :+ (target.value / "readiness-src/TimelineSlice.scala") }' "$profile" \
      'set Compile / mainClass := Some("cotoami.subparts.DeliveryProbe")' \
      'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "delivery"' fullLinkJS >"$out/link" 2>&1
    node_modules/.bin/esbuild target/delivery/main.js --bundle --minify --outfile="$out/bundle.js"
    node_modules/.bin/sass --no-source-map assets/css/app/_coto-flow.scss "$out/flow.css"
    ;;
  *) exit 1 ;;
esac
