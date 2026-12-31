#!/bin/sh
# Preserve the original set. Repeat only rejected files in a new directory.
set -eu
out=$1
build=$2
original=$3
mkdir "$out"
git rev-parse HEAD >"$out/revision"
sed '/^case "\$3" in/,$d; /^mkdir "\$out"/d; /^git rev-parse/d' src/test/js/delivery-sets.sh >"$out/retry.sh"
node --input-type=module - "$original" >>"$out/retry.sh" <<'JS'
import {readFileSync,readdirSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
const dir=process.argv[2]
for(const file of readdirSync(dir).filter(f=>f.endsWith('.log.gz')).sort()){
  const data=JSON.parse(gunzipSync(readFileSync(dir+'/'+file)).toString().split('events=')[1])
  if(!data.focus||data.runs.some(r=>r.focus===false)){
    const args=[file.split('.')[0],data.mode,data.n,data.order,data.warm,data.trials]
    if(!args.every(x=>/^[a-z0-9,-]+$/.test(x)))throw Error('invalid parameters')
    console.log('run',...args)
  }
}
JS
sh "$out/retry.sh" "$out" "$build"
