import {readFileSync} from 'node:fs'
import {gunzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
const docs='../../docs/design/scala-js-virtual-dom/'
console.log('revision,set,position,lane,op,n,median,p95,max,waitTicks,tailWaitTicks,tailBuildMedian,tailPatchMedian,maxBuild,maxPatch,maxWait')
for(const [revision,path] of [['d6d0a5df',docs+'step9-results/d6d0a5df'],['4c7e10cf',docs+'step9-followup-results/4c7e10cf/baseline/raw']]){
  for(const set of [1,2,3]){
    const [meta,...rows]=JSON.parse(gunzipSync(readFileSync(path+'/'+set+'-200.log.gz')).toString().split('events=')[1])
    assert(meta.focus&&meta.trials===100&&meta.warm===10)
    for(const [index,lane] of meta.order.split(',').entries())for(const op of ['select','edit']){
      const duration=r=>Math.round(r.commit-r.event)
      const group=rows.filter(r=>r.i>=0&&r.op===op&&r.lane===lane).sort((a,b)=>duration(b)-duration(a))
      assert.equal(group.length,100)
      const wait=r=>Math.round(r.take-r.offer),build=r=>Math.round(r.built-r.view),patch=r=>Math.round(r.commit-r.built)
      const ticks=rs=>rs.filter(r=>wait(r)>0).length
      const tail=group.slice(0,5), peak=group[0]
      const median=f=>tail.map(f).sort((a,b)=>a-b)[2]
      console.log([revision,set,index+1,lane,op,group.length,(duration(group[49])+duration(group[50]))/2,duration(group[5]),
        duration(peak),ticks(group),ticks(tail),median(build),median(patch),build(peak),patch(peak),wait(peak)||0].join(','))
    }
  }
}
