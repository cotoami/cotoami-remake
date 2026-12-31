#!/bin/sh
set -eu
mkdir -p target/walk
sed -e '/^      current.foreach(resolve/i\
      js.Dynamic.global.walkMark("resolve")
' -e '/^        current.foreach(resolve/i\
        js.Dynamic.global.walkMark("resolve")
' -e '/current.foreach(finish)/i\
      js.Dynamic.global.walkMark("finish")
' -e '/require(current.exists(refresh))/i\
        js.Dynamic.global.walkMark("search")
' -e 's/if (m eq target) finish(m)/if (m eq target) { js.Dynamic.global.walkMark("notify"); finish(m) }/' \
 src/main/scala/marubinotto/vdom/Root.scala > target/walk/Root.scala
for hook in resolve:2 finish:1 search:1 notify:1; do
  test "$(grep -Fc "global.walkMark(\"${hook%:*}\")" target/walk/Root.scala)" = "${hook#*:}" || exit 1
done
sbt 'set Compile / sources := ((Compile / scalaSource).value / "marubinotto/vdom" ** "*.scala").get.filterNot(_.getName == "Root.scala") ++ Seq(target.value / "walk/Root.scala", (Test / scalaSource).value / "marubinotto/vdom/WalkProbe.scala")' \
 'set Compile / mainClass := Some("marubinotto.vdom.WalkProbe")' \
 'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "walk-link"' fullLinkJS
cat target/walk-link/main.js > target/walk.js
cat >> target/walk.js <<'JS'
;requestAnimationFrame(()=>{
  const events=[[innerWidth,innerHeight,devicePixelRatio,document.hasFocus()]]
  for (const n of [20,200,1000]) for(const stride of [0,20,1]) for(const index of [0,n-1]){
    const raw=[]
    window.walkMark=name=>raw.push([name,performance.now()])
    walkRun(n,stride,index)
    events.push([n,stride,index,raw])
  }
  document.body.setAttribute('result','events='+JSON.stringify(events))
})
JS
swift src/test/swift/BrowserProbe.swift target/walk.js timeline
