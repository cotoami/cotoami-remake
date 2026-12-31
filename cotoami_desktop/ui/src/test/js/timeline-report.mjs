import {readdirSync,readFileSync} from 'node:fs'
const directory=process.argv[2] || 'target/sets'
console.log('file,lane,operation,n,median_ms,p95_ms,max_ms,build_median_ms,delivery_median_ms,failures,missed_frames')
function stats(values){
  values.sort((a,b)=>a-b)
  const n=values.length
  return [(values[Math.floor((n-1)/2)]+values[Math.floor(n/2)])/2,
    values[Math.ceil(.95*n)-1],values[n-1]].map(x=>Number(x.toFixed(2)))
}
for(const file of readdirSync(directory).sort()){
  if(!file.endsWith('.log')) continue
  const text=readFileSync(directory+'/'+file,'utf8')
  const line=text.split('\n').find(s=>s.startsWith('events='))
  if(!line) throw Error('failed run: '+file)
  const [meta,...data]=JSON.parse(line.slice(7))
  if(meta[0]!=='warm') continue
  if(!meta[5]) console.error('Background:',file)
  const groups=new Map()
  for(const [lane,op,i,start,built,end] of data){
    if(op==='visible'||i<0) continue
    const key=lane+','+op
    if(!groups.has(key)) groups.set(key,[])
    groups.get(key).push([end-start,built-start,end-built])
  }
  for(const [key,rows] of groups){
    const [total,build,delivery]=[0,1,2].map(j=>stats(rows.map(r=>r[j])))
    console.log(['"'+file+'"',key,rows.length,...total,build[0],delivery[0],0,'NA'].join(','))
  }
}
