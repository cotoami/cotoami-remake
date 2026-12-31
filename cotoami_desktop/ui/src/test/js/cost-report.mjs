import {readFileSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
function read(dir,file){
  const [meta,...rows]=JSON.parse(gunzipSync(readFileSync(dir+'/raw/'+file+'.log.gz'))
    .toString().split('\n').find(l=>l.startsWith('events=')).slice(7))
  assert(meta.focus&&rows.filter(r=>r.closed&&r.focus).length===4)
  return rows.filter(r=>r.i>=0)
}
function stats(values){
  const xs=values.map(Math.round).sort((a,b)=>a-b),n=xs.length
  assert(xs.every(Number.isFinite))
  return [(xs[(n-1)>>1]+xs[n>>1])/2,xs[Math.ceil(.95*n)-1],xs.at(-1)]
}
const [, ,baseline,cost]=process.argv
const phases=['reconcile','predicate','deferred','parts','finish','domWrite']
const counts=['row','body','predicateCalls','hit','deferredCalls','match','scratch','patch','create','move','text','drop','notify','domWriteCalls','writes']
console.log(['file','lane','op','n','failures','baseMedian','probeMedian','delta','waitTicks','tailWaitTicks','tailBuild','tailPatch',
  ...phases.flatMap(p=>['Median','P95','Max'].map(q=>p+q)),...counts].join(','))
for(const size of [20,200]){
  const work=read(cost,'count-'+size)
  for(const set of [1,2,3]){
    const file=set+'-'+size,base=read(baseline,file),probe=read(cost,file)
    for(const lane of new Set(base.map(r=>r.lane)))for(const op of ['select','edit']){
      const keep=r=>r.lane===lane&&r.op===op
      const a=base.filter(keep), b=probe.filter(keep), w=work.find(keep)
      assert(a.length===100&&b.length===100&&w.patch>0)
      const total=r=>r.commit-r.event
      const tail=a.toSorted((x,y)=>total(y)-total(x)).slice(0,5)
      const ticks=rs=>rs.filter(r=>Math.round(r.take-r.offer)>=1).length
      const x=stats(a.map(total))[0], y=stats(b.map(total))[0]
      console.log([file,lane,op,a.length,0,x,y,y-x,ticks(a),ticks(tail),
        stats(tail.map(r=>r.built-r.view))[0],stats(tail.map(r=>r.commit-r.built))[0],
        ...phases.flatMap(p=>stats(b.map(r=>r[p]??0))),...counts.map(k=>w[k]??0)].join(','))
    }
  }
}
