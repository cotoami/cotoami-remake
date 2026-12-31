;(async () => {
  const [mode,n,order,warm,trials] = config
  const host=document.body.appendChild(document.createElement('main'))
  host.className='coto-flow'
  const now=()=>performance.now()
  const tick=()=>new Promise(resolve=>requestAnimationFrame(resolve))
  const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms))
  const out={mode,n,order,warm,trials,frames:[],runs:[]}
  const check=(ok,msg)=>{ if(!ok) throw Error(msg) }
  const frame=()=>{out.frames.push(now());requestAnimationFrame(frame)}
  const article=()=>host.querySelector('article')
  async function wait(test,label){
    if(test())return
    await new Promise((resolve,reject)=>{
      const watch=new MutationObserver(()=>{
        if(test()){clearTimeout(timer);watch.disconnect();resolve()}
      })
      const timer=setTimeout(()=>{watch.disconnect();reject(Error(label))},5000)
      watch.observe(host,{childList:true,subtree:true,attributes:true,characterData:true})
    })
  }
  let run,port,current,closed,stopping
  const costs={}
  window.cost=key=>{
    if(!current)return
    const k=key.slice(1)
    if(key[0]==='+'){
      costs[k]=now()
      current[k+'N']=(current[k+'N']||0)+1
    }else current[k]=(current[k]||0)+now()-costs[k]
  }
  window.produced=id=>{run.items[id]={event:now()}}
  window.runtimeMark=(stage,id)=>{
    if(stage==='closed'){closed=now();return}
    if(stage==='take'){run.takes.push(id);current=run.items[id]}
    if(stage==='accepted')run.accepted.push(id)
    if(id)run.items[id][stage]=now()
    else if(current){
      current[stage]=now()
      if(stage==='returned'&&closed)run.late=true
      if(stage==='subscriptions'){
        current=null
        if(mode==='stop'&&!stopping)stopping=port.close()
      }
    }
  }
  const send=(id,intended)=>{run.items[id]={intended,event:now()};port.send(id)}
  async function drain(count){
    const start=now()
    while(Object.values(run.items).filter(x=>x.subscriptions!=null).length<count){
      check(now()-start<10000,'drain')
      await sleep(1)
    }
  }
  function validate(){
    if(mode==='clean')return
    check(run.accepted.join()===run.takes.join()&&new Set(run.takes).size===Object.keys(run.items).length,'FIFO')
  }
  async function open(lane,i,mixed){
    closed=stopping=current=null
    run={lane,i,items:{},takes:[],accepted:[]}
    out.runs.push(run)
    port=await openDelivery(host,lane,n,mixed)
    await wait(()=>host.querySelectorAll('article').length===n,'initial')
  }
  async function close(){
    await port.close()
    run.closed=closed
    check(!host.childNodes.length&&!run.late,'release')
  }
  try{
    for(let i=0;!document.hasFocus()&&i<120;i++)await tick()
    out.focus=document.hasFocus()
    frame()
    for(const lane of order.split(',')){
      if(mode==='stop'){
        await open(lane,0,false)
        for(let j=0;j<50;j++)send('edit-'+j)
        for(let j=0;!stopping&&j<500;j++)await sleep(2)
        check(stopping,'release request')
        await stopping
        send('late')
        await tick()
        run.closed=closed
        check(closed&&!run.late&&!host.childNodes.length&&run.accepted.length>run.takes.length,'backlog')
      }else if(mode==='mixed'){
        for(let i=-warm;i<trials;i++){
          await open(lane,i,true)
          const step=run.step=[8,16,33][(i+warm)%3]
          const start=now()
          for(let j=0;j<6;j++){
            const due=start+j*step
            if(j)await sleep(Math.max(0,due-now()))
            send('draft-'+j,due)
            if(j===1){run.gate=now();port.start()}
          }
          await drain(8)
          validate()
          check(run.takes.filter(k=>k.startsWith('draft')).join()===
            'draft-0,draft-1,draft-2,draft-3,draft-4,draft-5','draft order')
          port.verify('draft-5')
          await wait(()=>host.querySelectorAll('article').length===n+1&&
            article().textContent.includes('Post '+n),'prepend')
          run.dom=now()
          await tick()
          run.frame=now()
          await close()
        }
      }else{
        await open(lane,0,false)
        const first=article(),original=first.textContent
        for(let i=-warm;i<trials;i++)for(const op of ['select','clear','edit','base']){
          const id=op+'-'+i
          send(id)
          await wait(()=>first.classList.contains('selected')===(op==='select')&&
            first.textContent.includes('Edited')===(op==='edit'),'expected '+id)
          run.items[id].dom=now()
          check(first===article(),'identity')
          await tick()
          run.items[id].frame=now()
        }
        validate()
        port.verify('')
        check(first.textContent===original&&host.querySelectorAll('article').length===n,'restore')
        await close()
      }
      run.focus=document.hasFocus()
    }
    document.body.setAttribute('result','events='+JSON.stringify(out))
  }catch(e){document.body.setAttribute('result','failure '+e+' '+JSON.stringify(out))}
})()
