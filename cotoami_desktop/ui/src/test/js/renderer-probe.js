;requestAnimationFrame(async start=>{
  const events=[]
  const frame=()=>new Promise(requestAnimationFrame)
  const cadence=[]
  for(let i=0;i<12;i++){
    const next=await frame()
    cadence.push(next-start)
    start=next
  }
  const t=performance.now()
  while(performance.now()===t){}
  events.push([innerWidth,innerHeight,devicePixelRatio,document.hasFocus(),performance.now()-t,cadence])
  for(const op of ['empty','tag','class','attrs','events','part','children','mount','patch','0','100','199','update','dispose']){
    const n=['empty','mount','dispose'].includes(op)?1:['patch','update','0','100','199'].includes(op)?20:20000
    const samples=[]
    for(let i=-4;i<20;i++){
      const elapsed=rendererRun(op,n)
      if(i>=0) samples.push(elapsed)
    }
    events.push([op,n,samples])
    await frame()
  }
  document.body.setAttribute('result','events='+JSON.stringify(events))
})
