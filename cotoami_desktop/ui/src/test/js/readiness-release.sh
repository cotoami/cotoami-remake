#!/bin/sh
# Fresh paths for the two dedicated builds in performance- and webview-checks.
set -eu
unset VITE_WRITE_FIXTURES VITE_REPLAY_FIXTURE VITE_CHECK_FIXTURE SKIP_LINK
base=$(cd ../../cotoami_node/target/desktop-webview-v1 && pwd)
id=$1
case "$id" in ''|*[!0-9]*) exit 1;; esac
case "$2" in
  prepare)
    test ! -s "$base/baseline/cotoami.db-wal"
    for name in replay check; do
      mkdir "$base/$name-$id"
      cp "$base/baseline/cotoami.db" "$base/$name-$id/"
      cmp "$base/baseline/cotoami.db" "$base/$name-$id/cotoami.db"
    done
    exit ;;
  replay)
    export VITE_REPLAY_FIXTURE="$base/replay-$id" VITE_RENDER_METRICS=1
    app="Readiness Replay $id"
    identifier=app.cotoami.webviewreplay ;;
  check)
    export VITE_CHECK_FIXTURE="$base/check-$id" VITE_RENDER_METRICS=0
    if [ "${COTOAMI_CHECK_TIMELINE:-}" = commits ]; then export VITE_RENDER_METRICS=1; fi
    app="Readiness Checks $id"
    identifier=app.cotoami.webviewchecks ;;
  *) exit 1 ;;
esac
test ! -s "$base/baseline/cotoami.db-wal"
cmp "$base/baseline/cotoami.db" "$base/$2-$id/cotoami.db"
out="target/ready-$2-$id"
mkdir "$out"
if [ "$2" = check ]; then
  node src/test/js/readiness-check.mjs "$out"
else
  yarn run build --outDir "$out"
fi
cd ../tauri
config=$(printf '{"identifier":"%s","productName":"%s","build":{"beforeBuildCommand":"","frontendDist":"../ui/%s"},"bundle":{"createUpdaterArtifacts":false}}' "$identifier" "$app" "$out")
features=render-metrics
case "$2/${COTOAMI_CHECK_TIMELINE:-}" in
  check/breakdown|check/inspect|check/inspect-edit|check/inspect-cycles|check/retain) features=render-metrics,tauri/devtools ;;
esac
cargo tauri build --features "$features" --bundles app --config "$config"
if [ "$2" = check ] && [ "${COTOAMI_CHECK_TIMELINE:-}" = display ]; then
  echo "Launch with sh src/test/js/timeline-display.sh $id"
elif [ "${COTOAMI_CHECK_NO_OPEN:-}" != 1 ]; then
  open "target/release/bundle/macos/$app.app"
fi
