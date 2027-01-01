#!/bin/sh
set -eu
sbt 'set Compile / sources += baseDirectory.value / "src/test/scala/cotoami/browser/ShellProbe.scala"' \
  'set Compile / mainClass := Some("cotoami.browser.ShellProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "shell-probe"' fullLinkJS
