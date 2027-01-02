#!/bin/sh
# Run from the UI directory. Each probe has a single reachable entry.
set -eu
export COTOAMI_VDOM_PATH=1 COTOAMI_VDOM_DESKTOP_ROOT=1 COTOAMI_VDOM_BROWSER_ROOT=1
sbt 'set Compile / sources ++= Seq("DesktopRootProbe.scala", "browser/BrowserRootProbe.scala").map(name => baseDirectory.value / "src/test/scala/cotoami" / name)' \
  'set Compile / mainClass := Some("cotoami.DesktopRootProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "desktop-root"' fullLinkJS \
  'set Compile / mainClass := Some("cotoami.browser.BrowserRootProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "browser-root"' fullLinkJS
for dir in target/desktop-root target/browser-root; do
  test -s "$dir/main.js"
  grep -El 'from "react(-dom)?(/[^"]*)?"' "$dir"/*.js && exit 1
  test "$?" = 1
done
