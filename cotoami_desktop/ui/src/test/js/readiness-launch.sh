#!/bin/sh
# Single P1, using the same fixture and app guards as the replay.
set -eu
unset VITE_CHECK_FIXTURE VITE_WRITE_FIXTURES VITE_WRITE_LATENCY SKIP_LINK
id=$1
case "$id" in ''|*[!0-9]*) exit 1;; esac
base=$(cd ../../cotoami_node/target/desktop-webview-v1 && pwd)
test ! -s "$base/baseline/cotoami.db-wal"
export VITE_REPLAY_FIXTURE="$base/replay-$id" VITE_RENDER_METRICS=1
mkdir "$VITE_REPLAY_FIXTURE"
cp "$base/baseline/cotoami.db" "$VITE_REPLAY_FIXTURE/"
out="target/ready-launch-$id"
mkdir "$out"
node --input-type=module - "$out" <<'JS'
import {build} from 'vite'
await build({
  build:{outDir:process.argv[2]},
  plugins:[{
    name:'readiness-launch',
    enforce:'pre',
    transform(source,id){
      if(!id.endsWith('/assets/js/metrics-entry.js'))return
      const start=source.indexOf('      link.click()')
      const end=source.indexOf('    }, 250)',start)
      if(start<0||end<start)throw Error('replay entry changed')
      return source.slice(0,start)+`
      const metrics=window.cotoamiMetrics
      metrics.start()
      await new Promise(r=>setTimeout(r,5200))
      link.click()
      setTimeout(()=>save({run:folder.split('/').pop(),phase:'initial',complete:true,hidden:document.hidden,...metrics.stop()}),6000)
`+source.slice(end)
    }
  }]
})
JS
cd ../tauri
app="Readiness Launch $id"
config=$(printf '{"identifier":"app.cotoami.webviewreplay","productName":"%s","build":{"beforeBuildCommand":"","frontendDist":"../ui/%s"},"bundle":{"createUpdaterArtifacts":false}}' "$app" "$out")
cargo tauri build --features render-metrics --bundles app --config "$config"
open "target/release/bundle/macos/$app.app"
