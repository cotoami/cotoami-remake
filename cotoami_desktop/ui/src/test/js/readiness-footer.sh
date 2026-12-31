#!/bin/sh
set -eu
unset VITE_RENDER_METRICS TIMELINE_PROFILE SKIP_LINK LOAD_TRACE COST_TRACE
out=$1
mkdir "$out"
sbt 'set Compile / sources ++= Seq("marubinotto/react/Bridge.scala","cotoami/subparts/FooterProbe.scala").map(p => (Test / scalaSource).value / p)' \
  'set Compile / mainClass := Some("cotoami.subparts.FooterProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "footer"' fullLinkJS >"$out/link" 2>&1
node_modules/.bin/esbuild target/footer/main.js --bundle --minify --outfile="$out/footer.js"
node_modules/.bin/sass --no-source-map assets/css/app/_footer.scss "$out/footer.css"
{
  cat "$out/footer.js"
  printf '\n;document.head.appendChild(document.createElement("style")).textContent=`'
  cat "$out/footer.css"
  printf '`;\n'
  cat <<'JS'
;(async()=>{
  const observations=[]
  const tick=()=>new Promise(r=>requestAnimationFrame(r))
  const paths=()=>[...document.querySelectorAll('footer .browser-nav .path')]
  for(const width of [800,240]){
    document.querySelectorAll('.app').forEach(a=>a.style.width=width+'px')
    for(const raw of ['/?q=検索#1','/long/'+ 'ab/'.repeat(90),'/'+'x'.repeat(190)]){
      const text=showPath(raw)
      for(let i=0;i<120&&(paths().length!==3||paths().some(p=>p.textContent!==text));i++)await tick()
      const nodes=paths()
      if(nodes.length!==3||nodes.some(p=>p.textContent!==text))throw Error('delivery')
      const readings=nodes.map(p=>{
        const box=p.getBoundingClientRect(),base=p.closest('footer').getBoundingClientRect()
        const range=document.createRange()
        range.selectNodeContents(p)
        const selection=getSelection()
        selection.removeAllRanges()
        selection.addRange(range)
        if(String(selection)!==text||p.tabIndex>=0||p.hasAttribute('role'))throw Error('semantics')
        return [box.left-base.left,box.top-base.top,box.width,box.height,p.scrollWidth,getComputedStyle(p).webkitUserSelect]
      })
      observations.push({width,length:text.length,readings})
      if(new Set(readings.map(x=>JSON.stringify(x))).size!==1)throw Error('geometry '+JSON.stringify(observations))
    }
  }
  closePaths()
  if(paths().length)throw Error('teardown')
  document.body.setAttribute('result','events='+JSON.stringify(observations))
})().catch(e=>document.body.setAttribute('result',String(e)))
JS
} >"$out/run.js"
swift src/test/swift/BrowserProbe.swift "$out/run.js" timeline >"$out/attached.log"
