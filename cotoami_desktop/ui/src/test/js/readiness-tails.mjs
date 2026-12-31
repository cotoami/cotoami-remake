import {readFileSync,readdirSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
const dir=process.argv[2]
const percentile=(a,p)=>Math.round(a.sort((a,b)=>a-b)[Math.ceil(a.length*p)-1])
console.log('file,interval,n,overlap,drain_p95,drain_max,lateness_p95,offer_wait_upper_p95,service_p95,first_half_p95,last_half_p95,max_trial')
for(const file of readdirSync(dir).filter(f=>f.startsWith('mixed-')&&f.endsWith('.log.gz')).sort()){
  const {runs}=JSON.parse(gunzipSync(readFileSync(dir+'/'+file)).toString().split('events=')[1])
  for(const step of [8,16,33]){
    const sample=runs.filter(r=>r.i>=0&&r.step===step)
    const rows=sample.flatMap(r=>Object.values(r.items))
    const drains=sample.map(r=>Math.max(...Object.values(r.items).map(x=>x.returned))-r.items['draft-0'].event)
    const half=Math.floor(drains.length/2)
    const overlap=sample.filter(r=>['cmd','sub'].every(k=>
      r.items[k].event>=r.gate&&r.items[k].take<r.items['draft-5'].take)).length
    assert.equal(rows.length,8*sample.length)
    const worst=sample[drains.indexOf(Math.max(...drains))].i
    console.log([file.split('.')[0],step,sample.length,overlap,percentile([...drains],.95),
      Math.round(Math.max(...drains)),percentile(rows.filter(x=>x.intended!=null).map(x=>x.event-x.intended),.95),
      percentile(rows.map(x=>x.take-x.offer),.95),percentile(rows.map(x=>x.returned-x.take),.95),
      percentile(drains.slice(0,half),.95),percentile(drains.slice(half),.95),worst].join(','))
  }
}
