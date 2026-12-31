;(async()=>{
  const [, , order,warm,trials]=config, out=[], host=document.body.appendChild(document.createElement('main'))
  const now=()=>performance.now(), tick=()=>new Promise(r=>requestAnimationFrame(r))
  const check=(v,m)=>{if(!v)throw Error(m)}
  let shutdown, id=0, active, current, issuing, batch
  const rows=new Map()
  function begin(key,intended){
    check(!rows.has(key),'duplicate '+key)
    const row={key,event:now(),intended}
    rows.set(key,row)
    batch.items.push(row)
    return row
  }
  window.localId=()=>issuing
  window.produced=key=>begin(key)
  window.runtimeMark=(name,key)=>{
    if(name==='closed'){batch.closed=now();return}
    const row=key?rows.get(key):current
    if(!row)return
    if(batch.closed!=null&&['commit','update','local'].includes(name))batch.afterClose=true
    if(name==='take')current=row
    if(name==='commit'&&row.key.startsWith('input')){
      const field=host.querySelector('input')
      row.visible=field.value
      row.caret=[field.selectionStart,field.selectionEnd]
    }
    if(name==='accepted')batch.peak=Math.max(batch.peak,batch.accepted.length+1-batch.take.length)
    row[name]=now()
    if(key)batch[name].push(key)
    if(name==='local'||name==='done'){
      current=null
      batch.completed++
      if(batch.lane==='stop'&&batch.completed===1){
        batch.request=now()
        shutdown=active()
      }else if(batch.completed===batch.expected)active()
    }
  }
  try{
    for(let i=0;i<120&&!document.hasFocus();i++)await tick()
    const cadence=[]
    for(let i=0;i<10;i++)cadence.push(await tick())
    out.push({order,warm,trials,cadence,focus:document.hasFocus(),scale:devicePixelRatio})
    for(const lane of order.split(',')){
      rows.clear()
      const competing=lane==='compete', stop=lane==='stop', input=lane.startsWith('input')||competing
      const port=await openLoad(host,competing||stop)
      let app=0,local=0,button=host.querySelector('button')
      const field=host.querySelector('input')
      if(input)field.focus()
      for(let i=-warm;i<trials;i++){
        const size=parseInt(lane.match(/\d+/)?.[0]||50)
        const ops=input?Array(20).fill('input'):lane==='branch'?
          ['local','app','local','local','equal','app','local','app','remove','local','open']:
          Array.from({length:size},(_,j)=>lane.startsWith('mixed')&&j%2===0?'local':'app')
        batch={lane,i,peak:0,items:[],offer:[],accepted:[],take:[],completed:0,expected:ops.length+(competing?20:0)}
        out.push(batch)
        const done=new Promise(r=>active=stop?()=>{const release=port.close();r();return release}:r)
        const start=now(),initial=id
        if(competing||stop)port.start()
        for(const op of ops){
          const intended=input?start+(id-initial)*(competing?8:size):undefined
          if(input)await new Promise(r=>setTimeout(r,Math.max(0,intended-now())))
          issuing=op+(++id)
          begin(issuing,intended)
          if(input){
            field.value=issuing
            field.setSelectionRange(issuing.length,issuing.length)
            field.dispatchEvent(new Event('input',{bubbles:true}))
          }else port.send(issuing)
          if(op==='local')local++
          else if(op!=='equal')app++
          if(op==='open')local=0
        }
        if(stop){
          await done
          await shutdown
          batch.cleanup=now()
          begin('late')
          port.send('late')
          await tick()
          check(batch.closed!=null&&!batch.afterClose&&batch.peak>1&&batch.completed<ops.length&&!host.childNodes.length,'stop')
          break
        }
        await done
        if(competing)app+=20
        check(batch.take.join()===batch.accepted.join()&&new Set(batch.take).size===batch.expected,'admission')
        if(!competing)check(batch.take.join()===batch.items.map(r=>r.key).join(),'FIFO')
        if(lane==='branch'){
          port.send('stale'+id)
          check(button!==host.querySelector('button'),'reopen')
          button=host.querySelector('button')
        }
        check(button===host.querySelector('button')&&host.textContent===app+'/'+local,'state '+host.textContent)
        if(input)check(field===host.querySelector('input')&&field.value===issuing&&field.selectionStart===issuing.length&&field.selectionEnd===issuing.length,'input')
        batch.dom=now()
        await tick()
        batch.frame=now()
      }
      if(!stop)await port.close()
      check(!host.childNodes.length,'cleanup')
      batch.focus=document.hasFocus()
    }
    document.body.setAttribute('result','events='+JSON.stringify(out))
  }catch(e){document.body.setAttribute('result','failure '+e+' '+JSON.stringify(out))}
})()
