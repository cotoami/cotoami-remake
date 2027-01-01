#!/bin/sh
# Run from ui with a new, already-built display check. No screen-wide capture.
set -eu
id=$1
case "$id" in ''|*[!0-9]*) exit 1;; esac
base=../../cotoami_node/target/desktop-webview-v1
cmp "$base/baseline/cotoami.db" "$base/check-$id/cotoami.db"
test ! -e "$base/check-$id/cotoami.db-wal"
dir="target/display-$id"
mkdir "$dir"
swiftc -O -parse-as-library src/test/swift/TimelineFrames.swift -o "$dir/frames"
app="$(cd ../tauri && pwd)/target/release/bundle/macos/Readiness Checks $id.app"
open "$app"
sleep 2
pid=$(ps -ax -o pid=,command= | awk -v exe="$app/Contents/MacOS/Cotoami" 'index($0,exe) && !/awk/ {print $1; exit}')
test -n "$pid"
umask 077
touch "$dir/tiles"
"$dir/frames" "$pid" "$id" "$dir/tiles" >"$dir/meta" &
capture=$!
for i in $(seq 1 165); do
  kill -0 "$capture" || break
  if grep -ql "check-$id" "$HOME"/Library/Logs/app.cotoami.webviewchecks/render-metrics/*.json; then break; fi
  sleep 1
done
touch "$dir/tiles.stop"
wait "$capture"
cat "$dir/meta"
