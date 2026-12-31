#!/bin/sh
# Run from Desktop UI on macOS. Pass dialog, selection or panes for a dedicated fixture.
set -eu
entry=FooterProbe
if [ "${1:-}" = dialog ]; then entry=ReadOnlyDialogProbe; fi
if [ "${1:-}" = selection ]; then entry=SelectionDialogProbe; fi
if [ "${1:-}" = panes ]; then entry=PaneHeaderProbe; fi
extra="set Compile / sources ++= Seq.empty[File]"
if [ "$entry" = PaneHeaderProbe ]; then
  extra='set Compile / sources += (Test / scalaSource).value / "cotoami/subparts/NavigationChecks.scala"'
fi
sbt "$extra" 'set Compile / sources += (Test / scalaSource).value / "marubinotto/react/'"${entry}"'.scala"' \
  'set Compile / mainClass := Some("marubinotto.react.'"${entry}"'")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "footer-probe"' fullLinkJS
node_modules/.bin/sass --quiet --no-source-map assets/css/style.scss target/footer.css
cat >target/footer-entry.js <<'JS'
import css from './footer.css'
document.head.appendChild(document.createElement('style')).textContent = css
import('./footer-probe/main.js')
JS
node_modules/.bin/esbuild target/footer-entry.js --bundle --loader:.css=text --minify --outfile=target/footer.js
if [ "$entry" = PaneHeaderProbe ]; then
  {
    echo '<body><script>window.onerror=m=>document.body.setAttribute("result",m);'
    cat target/footer.js
    echo '</script>'
  } >target/pane-headers.html
  swift src/test/swift/BrowserProbe.swift target/pane-headers.html panes
else
  swift src/test/swift/BrowserProbe.swift target/footer.js footer
fi
