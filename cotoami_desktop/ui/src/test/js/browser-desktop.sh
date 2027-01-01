#!/bin/sh
set -eu
node src/test/js/browser-shell.mjs
cd ../tauri
# http://* excludes nonstandard ports. In this dedicated release alone,
# scope the existing remote child capability to the disposable fixture.
config=$(node -e '
const child = require("./capabilities/browser-content.json")
child.identifier = "shell-fixture"
child.remote.urls = ["http://127.0.0.1:38176"]
child.webviews = ["browser-content-main-embedded"]
console.log(JSON.stringify({
  identifier:"app.cotoami.webviewchecks", productName:"Shell Checks",
  build:{beforeBuildCommand:"", frontendDist:"../ui/target/shell-dist"},
  app:{security:{capabilities:["desktop-capability","migrated",child]}},
  bundle:{createUpdaterArtifacts:false}
}))')
cargo tauri build --features render-metrics --bundles app --config "$config"
