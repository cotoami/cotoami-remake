import {readdirSync,readFileSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
const path=process.argv[2]
console.log('set,lane,metric,n,median,p95,max,failures')
for(const file of readdirSync(path).filter(f=>f.endsWith('.log.gz')).sort()){
  const data=JSON.parse(gunzipSync(readFileSync(path+'/'+file)).toString().split('events=')[1])
  const {frames,runs,warm,trials,mode}=data
  assert(data.focus&&runs.at(-1).focus)
  for(const lane of data.order.split(',')){
    const samples={}
    function record(k,v){
      assert(Number.isFinite(v),k)
      ;(samples[k]??=[]).push(v)
    }
    for(const run of runs.filter(r=>r.lane===lane&&r.i>=0)){
      const rows=Object.entries(run.items)
      if(mode==='stop')continue
      if(mode==='mixed'){
        const last=Math.max(...rows.map(([,x])=>x.returned))
        record('drain',last-run.items['draft-0'].event)
        record('overlap',+['cmd','sub'].every(k=>run.items[k].take<run.items['draft-5'].take))
      }else assert.equal(rows.length,4*(warm+trials))
      for(const [id,x] of rows){
        if(id.includes('--')) continue
        const op=id.split('-')[0]
        if(x.intended!=null)record('late'+run.step,x.event-x.intended)
        if(x.dom!=null){
          record(op+'DOM',x.dom-x.event)
          record(op+'Frame',x.frame-x.event)
        }
        if(x.take!=null){
          record(op+'Dispatch',x.offer-x.event)
          record(op+'UpperWait',x.take-x.offer)
          record(op+'LowerWait',Math.max(0,x.take-x.accepted))
          record(op+'Service',x.returned-x.take)
          record(op+'Reduce',x.reduced-x.update)
          record(op+'Build',x.built-x.view)
          record(op+'Render',x.returned-x.built)
          record(op+'ReturnTotal',x.returned-x.event)
        }
        if(mode==='work')for(const k in x)if(k.endsWith('N')){
          record(op+'_'+k,x[k])
          record(op+'_'+k.slice(0,-1),x[k.slice(0,-1)])
        }
      }
    }
    if(lane===data.order.split(',')[0])
      frames.slice(1).forEach((t,i)=>record('wholeRunFrameGap',t-frames[i]))
    for(const [k,a] of Object.entries(samples)){
      a.sort((a,b)=>a-b)
      const n=a.length
      console.log([file.split('.')[0],lane,k,n,(a[(n-1)>>1]+a[n>>1])/2,a[Math.ceil(.95*n)-1],a[n-1],0].join(','))
    }
  }
}
