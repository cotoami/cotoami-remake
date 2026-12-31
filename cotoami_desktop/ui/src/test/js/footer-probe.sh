#!/bin/sh
# Run from Desktop UI on macOS. Only this test link includes FooterProbe.
set -eu
sbt 'set Compile / sources += (Test / scalaSource).value / "marubinotto/react/FooterProbe.scala"' \
  'set Compile / mainClass := Some("marubinotto.react.FooterProbe")' \
  'set Compile / fullLinkJS / scalaJSLinkerOutputDirectory := target.value / "footer-probe"' fullLinkJS
node_modules/.bin/sass --quiet --no-source-map assets/css/style.scss target/footer.css
cat >target/footer-entry.js <<'JS'
import css from './footer.css'
document.head.appendChild(document.createElement('style')).textContent = css
import('./footer-probe/main.js')
JS
node_modules/.bin/esbuild target/footer-entry.js --bundle --loader:.css=text --minify --outfile=target/footer.js
swift src/test/swift/BrowserProbe.swift target/footer.js footer
