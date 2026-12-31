import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
const archive='../../docs/design/scala-js-virtual-dom/step9-followup-results/'
const read=path=>JSON.parse(gunzipSync(readFileSync(path+'.log.gz')).toString().split('events=')[1])
console.log('size,lane,op,n,failures,median,p95,max,baselineDelta,costDelta,frameP95,over25ms')
for(const size of [20,200]){
  const [meta,...rows]=read(process.argv[2]+'/'+size)
  const controls=['4c7e10cf/baseline','c9363b11/cost'].map(d=>read(archive+d+'/raw/1-'+size))
  assert(meta.focus&&meta.trials===100&&meta.warm===10&&controls.every(c=>c[0].order===meta.order))
  for(const lane of meta.order.split(',')){
    assert(rows.some(r=>r.lane===lane&&r.closed&&r.focus))
    for(const op of ['select','edit']){
      const select=r=>r.lane===lane&&r.op===op&&r.i>=0
      const group=rows.filter(select)
      assert(group.every(r=>r.offer==null&&r.take==null&&r.schedule==null&&r.commit<=r.dom))
      const times=(rs,key='commit')=>rs.filter(select).map(r=>Math.round(r[key]-r.event)).sort((a,b)=>a-b)
      const median=xs=>{assert.equal(xs.length,100);return (xs[49]+xs[50])/2}
      const t=times(rows),f=times(rows,'frame')
      console.log([size,lane,op,t.length,0,median(t),t[94],t[99],
        ...controls.map(c=>median(times(c))-median(t)),f[94],f.filter(v=>v>25).length].join(','))
    }
  }
}
