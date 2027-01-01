import {build} from 'vite'
const outDir = 'target/shell-dist'
await build({configFile:false,publicDir:'assets/static',build:{outDir},
  plugins:[{name:'shell',transformIndexHtml:{order:'pre',handler:s=>s.replace('/assets/js/main.js','/src/test/js/browser-shell.js')}}]})
