// Assemble a fresh validated directory. Keep rejected attempts separate.
import {mkdirSync,readFileSync,readdirSync,writeFileSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
const [dest,...dirs]=process.argv.slice(2)
mkdirSync(dest)
const accepted=new Set()
for(const dir of dirs){
  for(const f of readdirSync(dir).filter(f=>f.endsWith('.log.gz'))){
    const bytes=readFileSync(dir+'/'+f)
    const text=gunzipSync(bytes).toString()
    assert(!/\/Users\/|\/private\/|@example|sqlite|file:\/\//i.test(text))
    const data=JSON.parse(text.split('events=')[1])
    if(!data.focus||data.runs.some(r=>r.focus===false)){
      mkdirSync(dest+'/rejected',{recursive:true})
      writeFileSync(dest+'/rejected/'+dir.split('/').pop()+'-'+f,bytes,{flag:'wx'})
    }else{
      assert(!accepted.has(f))
      accepted.add(f)
      writeFileSync(dest+'/'+f,bytes,{flag:'wx'})
    }
  }
}
for(const dir of dirs)for(const f of readdirSync(dir).filter(f=>f.endsWith('.log.gz')))assert(accepted.has(f),f)
writeFileSync(dest+'/report.csv',execFileSync(process.execPath,['src/test/js/delivery-report.mjs',dest]),{flag:'wx'})
