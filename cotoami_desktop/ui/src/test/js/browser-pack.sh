#!/bin/sh
set -eu
mkdir -p target/shell-run
node_modules/.bin/esbuild src/test/js/browser-shell.js --bundle --minify --outfile=target/shell-run/main.js
node_modules/.bin/sass --no-source-map --quiet assets/css/style.scss target/shell-run/style.css
node -e 'const fs=require("fs"),dir="target/shell-run/";fs.writeFileSync(dir+"probe.js","document.head.appendChild(document.createElement(\"style\")).textContent="+JSON.stringify(fs.readFileSync(dir+"style.css","utf8"))+";\n"+fs.readFileSync(dir+"main.js","utf8"))'
swift src/test/swift/BrowserProbe.swift target/shell-run/probe.js timeline
