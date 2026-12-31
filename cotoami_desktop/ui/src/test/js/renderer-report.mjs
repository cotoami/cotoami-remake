import {existsSync,readFileSync} from 'node:fs'
const read=file=>{
  const line=readFileSync(file,'utf8').split('\n').find(s=>s.startsWith('events='))
  if(!line) throw Error(file)
  return JSON.parse(line.slice(7))
}
console.log('set,lane,operation,batch,n,median_ms,p95_ms,max_ms,median_per_op_ms,failures')
for(const dir of process.argv.slice(2)){
  const confirm=existsSync(dir+'/1-FollowBaseline.log')
  const [info,...micro]=confirm?[[0,0,0,true]]:read(dir+'/micro.txt')
  const files=confirm ? [1,2,3].flatMap(i=>['FollowBaseline','StableProbe'].map(v=>i+'-'+v)) : ['screen','batch']
  for(const file of files){
    const [meta,...rows]=read(dir+'/'+file+'.log')
    if(!info[3]||!meta[5]) throw Error('background '+dir)
    function report(lane,op,batch,values){
      const n=values.length
      if(n!==(lane==='micro'?20:12)) throw Error('incomplete '+dir)
      values.sort((a,b)=>a-b)
      const median=(values[n/2-1]+values[n/2])/2
      console.log([confirm?file:dir.split('/').pop(),lane,op,batch,n,
        ...[median,values[Math.ceil(.95*n)-1],values.at(-1),median/batch].map(x=>+x.toFixed(7)),0].join(','))
    }
    if(file==='screen') for(const row of micro) report('micro',...row)
    const groups=new Map()
    for(const [lane,op,i,start,,end] of rows){
      if(op==='visible'||i<0) continue
      const key=lane+','+op
      if(!groups.has(key)) groups.set(key,[])
      groups.get(key).push(end-start)
    }
    for(const [key,values] of groups) report(...key.split(','),meta[0]==='batch'?10:1,values)
  }
}
