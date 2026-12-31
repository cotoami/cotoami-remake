;(async () => {
  const [mode,n,order,warm,trials] = config
  const out = []
  const host = document.body.appendChild(document.createElement('main'))
  host.className = 'coto-flow'
  document.head.appendChild(document.createElement('style')).textContent = `
    body { margin:0; font:14px/20px Helvetica; --pane-border-color:#ddd }
    main { height:800px; overflow:auto; overflow-anchor:none }
    .coto-toolbar { display:flex; height:24px }
    .material-symbols { display:inline-block; overflow:hidden; width:20px }
    .image-pan { width:160px; height:80px }
    .media-image,.diagram-preview img { width:80px }
    * { animation:none!important; transition:none!important }`
  let stage=''
  const check = (ok,msg) => { if (!ok) throw Error(stage+' '+msg) }
  const tick = () => new Promise(r=>requestAnimationFrame(r))
  const q = selector => host.querySelector(selector)
  const all = selector => [...host.querySelectorAll(selector)]
  const now = () => performance.now()
  let pending=[],current
  const starts={}
  window.cost = tag => {
    if(!current)return
    const key=tag.slice(1)
    if(tag[0]==='+'){
      starts[key]=now()
      current[key+'Calls']=(current[key+'Calls']||0)+1
    }else if(tag[0]==='-'){
      current[key]=(current[key]||0)+now()-starts[key]
    }else current[tag]=(current[tag]||0)+1
  }
  const observer = new MutationObserver(records => {
    if(current) current.writes += records.length
  })
  if(mode==='runtime-count') observer.observe(host,{subtree:true,childList:true,attributes:true,characterData:true})
  window.runtimeMark = name => {
    if(name==='offer') current = pending.find(x=>x.offer===undefined)
    if(name==='take') current = pending[0]
    if(!current) return
    current[name]=now()
    if(name==='done'||name==='local'){
      const row=pending.shift()
      if(mode==="runtime-count") row.writes+=observer.takeRecords().length
      row.resolve()
      current=undefined
    }
  }
  try {
    for(let i=0;!document.hasFocus() && i<120;i++) await tick()
    const cadence=[]
    for(let i=0;i<10;i++) cadence.push(await tick())
    out.push({mode,n,order,warm,trials,cadence,scale:devicePixelRatio,focus:document.hasFocus()})
    for(const lane of order.split(',')){
      stage=lane
      const port=await openRuntime(host,lane,n)
      const first=q('article'), members=all('article'), original=first?.textContent
      check(all('article').length===n,'count')
      const send=(op,i)=>new Promise(resolve=>{
        const row={lane,op,i,id:out.length,resolve,event:now(),writes:0}
        pending.push(row)
        out.push(row)
        if(lane.startsWith('direct')) current=row
        port.send(op)
      })
      if(!n){
        await Promise.all(['base','local','local','base'].map(send))
        check(host.textContent==='2/2','mixed burst')
      }else{
        const ops=trials<10?['same','select','clear','edit','base','swap','base']:['select','clear','edit','base']
        if(lane.startsWith('runtime')){
          await send('skip',0)
          check(out.at(-1).view===undefined,'skip')
        }
        for(let i=-warm;i<trials;i++) for(const op of ops){
          stage=lane+' '+op+' '+i
          await send(op,i)
          const row=out.at(-1)
          check(first===q('article') && first.classList.contains('selected')===(op==='select') &&
            first.textContent.includes('Edited')===(op==='edit'),'DOM')
          row.dom=now()
          if(i===trials-1){
            const next=all('article')
            check(next.length===n&&members.every((el,j)=>el===next[j]),'membership')
            if(op==='base')check(first.textContent===original,'restore')
          }
          await tick()
          row.frame=now()
        }
      }
      await port.close()
      check(!host.childNodes.length && !pending.length,'cleanup')
      out.push({lane,closed:true,focus:document.hasFocus()})
    }
    document.body.setAttribute('result','events='+JSON.stringify(out))
  } catch(error) {
    document.body.setAttribute('result','failure '+stage+' '+error+' '+JSON.stringify(out))
  } finally {observer.disconnect()}
})()
