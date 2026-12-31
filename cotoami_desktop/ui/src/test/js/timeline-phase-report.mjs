import {readFileSync} from 'node:fs'
const line=readFileSync(process.argv[2],'utf8').split('\n').find(s=>s.startsWith('events='))
const [meta,...data]=JSON.parse(line.slice(7))
if(!meta[5]) throw Error('background')
const groups=new Map()
for(const [lane,op,i,start,built,end,m] of data){
  if(op==='visible'||i<0) continue
  const host=lane.startsWith('host')
  const direct=lane.startsWith('direct')
  const submitted=direct?built:m.submitted
  const commit=host?m.leave-m.enter:direct?end-built:0
  const parts=[m.rows-start,built-m.rows,submitted-built,commit,end-submitted-commit]
  if(parts.some(t=>!Number.isFinite(t)||t< -1e-6)) throw Error(lane+' '+op)
  const key=lane+','+op
  if(!groups.has(key)) groups.set(key,[])
  groups.get(key).push(parts)
}
console.log('lane,operation,n,rows_ms,build_ms,submit_ms,vdom_commit_ms,react_remaining_ms')
for(const [key,rows] of groups){
  if(rows.length!==8) throw Error(key)
  const medians=rows[0].map((_,j)=>{
    const values=rows.map(r=>r[j]).sort((a,b)=>a-b)
    return +((values[3]+values[4])/2).toFixed(2)
  })
  console.log([key,rows.length,...medians].join(','))
}
