import {readFileSync,readdirSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'

const dir=process.argv[2]
console.log('file,lane,source,metric,n,median,p95,max,failures')
for(const file of readdirSync(dir).filter(f=>f.endsWith('.log.gz'))){
  const [meta,...data]=JSON.parse(gunzipSync(readFileSync(dir+'/'+file)).toString()
    .split('\n').find(l=>l.startsWith('events=')).slice(7))
  assert(meta.focus)
  for(const lane of meta.order.split(',')){
    const batches=data.filter(b=>b.lane===lane&&b.i>=0)
    assert.equal(batches.length,meta.trials)
    assert(batches.at(-1).focus,lane)
    const report=(source,name,xs)=>{
      xs=xs.map(Math.round).sort((x,y)=>x-y)
      const n=xs.length
      assert(xs.every(Number.isFinite))
      console.log([file,lane,source,name,n,(xs[(n-1)>>1]+xs[n>>1])/2,xs[Math.ceil(.95*n)-1],xs.at(-1),0].join(','))
    }
    const end=r=>r.local??r.commit
    if(lane==='stop'){
      const [b]=batches
      assert(b.items.every(r=>end(r)==null||end(r)<=b.closed))
      for(const [key,value] of Object.entries({issued:b.items.length,accepted:b.accepted.length,
        rejected:b.items.length-b.accepted.length,abandoned:b.accepted.length-b.completed,
        completed:b.completed,cleanup:b.cleanup-b.request}))report('shutdown',key,[value])
      continue
    }
    for(const b of batches){
      assert.deepEqual(b.accepted,b.take)
      assert.equal(new Set(b.take).size,b.expected)
      assert.deepEqual(b.items.map(r=>r.key).sort(),[...b.take].sort())
      for(const r of b.items){
        if(r.key.startsWith('input')){
          assert.equal(r.visible,r.key)
          assert.deepEqual(r.caret,[r.key.length,r.key.length])
        }
        assert(r.event<=r.offer&&r.offer<=r.accepted&&r.offer<=r.take&&r.take<=end(r))
        if(/^(local|equal)/.test(r.key))assert(r.update==null&&r.view==null&&r.done==null&&r.local!=null)
        else assert(r.update<=r.view&&r.view<=r.built&&r.built<=r.commit&&r.commit<=r.schedule&&r.schedule<=r.done)
      }
    }
    for(const [metric,f] of Object.entries({
      drain:b=>Math.max(...b.items.map(end))-b.items[0].event,
      lastDOM:b=>b.dom-b.items.at(-1).event,frame:b=>b.frame-b.dom,
      peak:b=>b.peak,over25:b=>+(b.frame-b.items[0].event>25)
    }))report('burst',metric,batches.map(f))
    const items=batches.flatMap(b=>b.items)
    const source=r=>r.key.replace(/\d+$/,'')
    for(const kind of new Set(items.map(source))){
      const rows=items.filter(r=>source(r)===kind)
      for(const [metric,f] of Object.entries({
        dispatch:r=>r.offer-r.event,waitUpper:r=>r.take-r.offer,
        waitLower:r=>Math.max(0,r.take-r.accepted),service:r=>end(r)-r.take,total:r=>end(r)-r.event
      }))report(kind,metric,rows.map(f))
      if(kind==='input')report(kind,'lateness',rows.map(r=>r.event-r.intended))
    }
  }
}
