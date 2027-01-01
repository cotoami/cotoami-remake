#!/bin/sh
set -eu
node src/test/js/browser-shell.mjs
cd ../tauri
cargo tauri build --features render-metrics --bundles app --config '{"identifier":"app.cotoami.webviewchecks","productName":"Shell Checks","build":{"beforeBuildCommand":"","frontendDist":"../ui/target/shell-dist"},"bundle":{"createUpdaterArtifacts":false}}'
