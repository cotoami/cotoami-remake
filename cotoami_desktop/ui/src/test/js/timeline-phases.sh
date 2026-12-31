#!/bin/sh
# Isolated counters for inclusive and exclusive synchronous delivery.
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE
dir=target/timeline-phases
mkdir -p "$dir"
sed -e 's/def rows = ids.map/def rows = { val result = ids.map/' \
    -e '/^    def control/i\
      js.Dynamic.global.phase("rows")\
      result\
    }
' src/test/scala/cotoami/subparts/TimelineReplay.scala > "$dir/TimelineReplay.scala"
sed 's/Sync(() => root.render(node))/Sync(() => { root.render(node); js.Dynamic.global.phase("submitted") })/' \
  src/test/scala/cotoami/subparts/TimelineProbe.scala > "$dir/TimelineProbe.scala"
sed 's/useLayoutEffect(() => nested.current.get.render(view))/useLayoutEffect(() => {\
      scala.scalajs.js.Dynamic.global.phase("enter")\
      nested.current.get.render(view)\
      scala.scalajs.js.Dynamic.global.phase("leave")\
      ()\
    })/' src/test/scala/marubinotto/react/Bridge.scala > "$dir/Bridge.scala"
for hook in TimelineReplay:rows TimelineProbe:submitted Bridge:enter Bridge:leave; do
  test "$(grep -Fc "global.phase(\"${hook#*:}\")" "$dir/${hook%:*}.scala")" = 1 || exit 1
done
sbt 'set Compile / sources ++= { val tests = (Test / scalaSource).value; val dir = target.value / "timeline-phases"; ((tests / "cotoami/subparts" ** "Timeline*.scala").get.filterNot(_.getName.endsWith("Spec.scala")) ++ Seq("examples/Viewer.scala","examples/Driver.scala","react/Bridge.scala").map(p => tests / "marubinotto" / p)).map(f => if ((dir / f.getName).exists) dir / f.getName else f) }' \
 'set Compile / mainClass := Some("cotoami.subparts.TimelineProbe")' \
 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "phase-link"' fullLinkJS
node_modules/.bin/esbuild target/phase-link/main.js --bundle --minify --outfile="$dir/run.js"
node_modules/.bin/sass --no-source-map assets/css/app/_coto-flow.scss "$dir/flow.css"
{
  echo ';document.head.appendChild(document.createElement("style")).textContent=`'
  cat "$dir/flow.css"
  echo '`;'
  sed '/^  const out =/a\
  let marks={}\
  window.phase=k=>marks[k]=performance.now()
  /const built=port.show(op,true)/i\
            marks={}
  s/end,articles,parses,mutations,.*/end,{...marks}])/
  ' src/test/js/timeline-run.js
} > "$dir/driver.js"
echo ';window.config=["phases",200,"react,host,direct,host-nested,direct-nested,react-project,host-project,direct-project",2,8];' >> "$dir/run.js"
cat "$dir/driver.js" >> "$dir/run.js"
swift src/test/swift/BrowserProbe.swift "$dir/run.js" timeline
