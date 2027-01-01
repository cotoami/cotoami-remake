#!/bin/sh
set -eu
unset VITE_TIMELINE_SMOKE VITE_REPLAY_FIXTURE VITE_CHECK_FIXTURE VITE_WRITE_LATENCY SKIP_LINK
base=$(cd ../../cotoami_node/target/desktop-webview-v1 && pwd)
id=$1
case "$id" in ''|*[!0-9]*) exit 1;; esac
export VITE_WRITE_FIXTURES="$base/writes-$id" VITE_RENDER_METRICS=1
test ! -s "$base/baseline/cotoami.db-wal"
mkdir "$VITE_WRITE_FIXTURES"
last=17
if [ "${COTOAMI_CHECK_TIMELINE:-}" = latency ]; then
  export VITE_WRITE_LATENCY=1
  last=79
elif [ "${COTOAMI_CHECK_TIMELINE:-}" = 1 ]; then
  export VITE_WRITE_LATENCY=1 VITE_TIMELINE_SMOKE=1
  last=3
fi
for i in $(seq 0 "$last"); do
  mkdir "$VITE_WRITE_FIXTURES/$i"
  cp "$base/baseline/cotoami.db" "$VITE_WRITE_FIXTURES/$i/"
done
out="target/ready-writes-$id"
mkdir "$out"
yarn run build --outDir "$out"
cd ../tauri
app="Readiness Writes $id"
config=$(printf '{"identifier":"app.cotoami.webviewwrites","productName":"%s","build":{"beforeBuildCommand":"","frontendDist":"../ui/%s"},"bundle":{"createUpdaterArtifacts":false}}' "$app" "$out")
cargo tauri build --features render-metrics --bundles app --config "$config"
open "target/release/bundle/macos/$app.app"
