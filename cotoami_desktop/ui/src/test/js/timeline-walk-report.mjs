import {readFileSync} from 'node:fs'
const line=readFileSync(process.argv[2],'utf8').split('\n').find(s=>s.startsWith('events='))
const [meta,...runs]=JSON.parse(line.slice(7))
if(!meta[3]) throw Error('background')
console.log('rows,stride,index,operation,phase,n,total_ms,median_ms,p95_ms,max_ms')
for(const [n,stride,index,raw] of runs){
  const groups=new Map()
  let op, trial=-11
  for(let i=0;i<raw.length-1;i++){
    const [phase,start]=raw[i]
    if(['mount','equal','local','layout','dispose'].includes(phase)) op=phase
    if(op==='equal'&&phase==='equal') trial++
    if(op!=='mount'&&trial<0) continue
    const key=op+','+phase
    if(!groups.has(key)) groups.set(key,[])
    groups.get(key).push(raw[i+1][1]-start)
  }
  for(const [key,times] of groups){
    times.sort((a,b)=>a-b)
    const m=times.length
    if(m!==100&&!/^(mount|dispose),/.test(key)) throw Error(key)
    const summary=[times.reduce((a,b)=>a+b,0),
      (times[Math.floor((m-1)/2)]+times[Math.floor(m/2)])/2,
      times[Math.ceil(.95*m)-1],times[m-1]]
    console.log([n,stride,index,key,m,...summary.map(t=>+t.toFixed(2))].join(','))
  }
}
