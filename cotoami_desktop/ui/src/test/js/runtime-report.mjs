import {readFileSync, readdirSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'

const dir=process.argv[2]
const phases={dispatch:['event','offer'],queue:['offer','take'],update:['take','view'],
  build:['view','built'],patch:['built','commit'],total:['event','commit'],
  observed:['event','dom'],frame:['event','frame']}
console.log(['file','rows','lane','op','n','failures','writes','over25ms',
  ...Object.keys(phases).flatMap(p=>['median','p95','max'].map(q=>p+'_'+q))].join(','))
for(const file of readdirSync(dir).filter(f=>f.endsWith('.log.gz'))){
  const content=gunzipSync(readFileSync(dir+'/'+file)).toString()
  const [meta,...data]=JSON.parse(content.split('\n').find(l=>l.startsWith('events=')).slice(7))
  assert(meta.focus,file)
  if(/^[123]-/.test(file)) {
    assert.equal(meta.warm,10)
    assert.equal(meta.trials,100)
  }
  const lanes=meta.order.split(',')
  assert.equal(data.filter(r=>r.closed && r.focus).length,lanes.length,file)
  for(const [index,r] of data.entries()){
    if(r.closed) continue
    assert.equal(r.id,index+1)
    let last=-Infinity
    for(const key of ['event','offer','take','update','view','built','commit','schedule','done','dom','frame']){
      if(r[key]===undefined) continue
      assert(r[key]>=last,file+' '+key)
      last=r[key]
    }
    if(meta.n && r.op!=='skip') {
      assert(r.event<=r.view && r.view<=r.built && r.built<=r.commit)
      assert(r.commit<=r.dom && r.dom<=r.frame)
    }
    if(r.lane.startsWith('runtime')){
      assert(r.offer<=r.take)
      if(r.op==='local') assert(r.take<=r.local && r.update===undefined)
      else if(r.op==='skip') assert(r.update<=r.done && r.view===undefined)
      else assert(r.update<=r.view && r.commit<=r.schedule && r.schedule<=r.done)
    }
  }
  if(!meta.n) continue
  for(const lane of lanes){
    const rows=data.filter(r=>r.lane===lane && r.i>=0 && r.op!=='skip')
    for(const op of ['select','edit','clear','base','same','swap']){
      const group=rows.filter(r=>r.op===op)
      if(['select','edit','clear'].includes(op)) assert.equal(group.length,meta.trials)
      if(!group.length) continue
      if(meta.mode==='runtime-count' && op!=='base'){
        const control=data.find(r=>r.lane===lane.replace('runtime','direct') && r.op===op)
        assert.equal(group[0].writes,control.writes)
      }
      const stats=Object.values(phases).flatMap(([a,b])=>{
        if(group[0][a]===undefined||group[0][b]===undefined) return ['','','']
        const times=group.map(r=>Math.round(r[b]-r[a])).sort((x,y)=>x-y)
        const n=times.length
        return [(times[(n-1)>>1]+times[n>>1])/2,times[Math.ceil(n*.95)-1],times.at(-1)]
      })
      console.log([file,meta.n,lane,op,group.length,0,
        meta.mode==='runtime-count' && group.length===1?group[0].writes:'',
        group.filter(r=>r.frame-r.event>25).length,...stats].join(','))
    }
  }
}
