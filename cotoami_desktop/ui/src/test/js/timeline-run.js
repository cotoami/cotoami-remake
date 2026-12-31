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
    .diagram-preview img { width:80px }
    * { animation:none!important; transition:none!important }`
  let articles=0, parses=0, stage=''
  const check = (ok,msg) => { if (!ok) throw Error(stage+' '+msg) }
  const tick = () => new Promise(r=>requestAnimationFrame(r))
  const q = selector => host.querySelector(selector)
  const all = selector => [...host.querySelectorAll(selector)]
  const counts = mode === 'counts'
  const observer = new MutationObserver(()=>{})
  if (counts) {
    window.cotoamiMetrics = {article(){articles++},markdown(){parses++}}
    observer.observe(host,{subtree:true,childList:true,attributes:true,characterData:true})
  }
  try {
    await tick()
    out.push([mode,n,innerWidth,innerHeight,devicePixelRatio,document.hasFocus()])
    for (const lane of order.split(',')) {
      stage=lane+' mount'
      const rich = '~~~mermaid\ngraph TD\nA-->B\n~~~'
      const port = timelineReplay(host,lane,n,mode==='viewer'?rich:'')
      const wait = async (label,ready) => {
        stage=lane+' '+label
        const start=performance.now()
        while (!ready()) {
          check(performance.now()-start<7000,'timeout '+host.innerText.slice(0,100))
          await tick()
          port.drain()
        }
      }
      try {
        port.show('base',true)
        check(all('.posts > section.post.flow-entry > article').length===n,'mount')
        await tick()
        const first=q('article')
        const visible=all('.post').filter(el=>el.getBoundingClientRect().top<800).length
        out.push([lane,'visible',visible])
        if(mode==='viewer'){
          await wait('preview',()=>q('.diagram-preview img')?.naturalWidth)
          const opener=q('.diagram-preview')
          opener.focus()
          opener.click()
          await wait('open',()=>q('dialog img')?.naturalWidth && q('dialog img').style.transform)
          const dialog=q('dialog'), src=q('dialog img').src
          port.show('theme',true)
          await wait('theme',()=>q('dialog img')?.src!==src && q('dialog img')?.naturalWidth && q('dialog img').style.transform)
          check(q('dialog')===dialog && dialog.open,'dialog lifetime')
          const fit=q('dialog img').style.transform
          q('.zoom,dialog button[title="Zoom in"]').click()
          await wait('zoom',()=>q('dialog img').style.transform!==fit)
          q('.close,dialog button[title="Close"]').click()
          await wait('close',()=>!q('dialog'))
          const returned=document.activeElement===opener
          q('.content-toggle').click()
          await wait('toggle',()=>q('.details strong'))
          port.show('prepend',true)
          check(all('article')[1]===first && q('.details strong'),'move')
          out.push([lane,'viewer',fit,returned,port.live()])
          continue
        }
        for(let i=-warm;i<trials;i++){
          for(const op of ['select','clear','same','edit','swap','theme','prepend']){
            if(!['select','clear','same','edit'].includes(op)) port.show('base',true)
            stage=lane+' '+op+' '+i
            articles=parses=0
            observer.takeRecords()
            const start=performance.now()
            const built=port.show(op,true)
            const end=performance.now()
            const mutations=observer.takeRecords().length
            check(first.classList.contains('selected')===(op==='select'),'membership')
            check(all('.new-ito').length===(op==='select'?n-1:0),'other controls')
            check(first.querySelector('.body').textContent.includes(op==='edit'?'Edited':'Post 0'),'content')
            check(all('article')[op==='prepend'?1:0]===first,'identity')
            out.push([lane,op,i,start,built,end,articles,parses,mutations])
          }
          port.show('base',true)
          await tick()
        }
        port.show('select',false)
        await wait('normal',()=>first.classList.contains('selected'))
      } finally {
        port.close()
        check(!host.firstChild && !port.live(),'teardown')
      }
    }
    document.body.setAttribute('result','events='+JSON.stringify(out))
  } catch(e) {
    document.body.setAttribute('result','failure '+stage+' '+e+' '+e.stack+' '+JSON.stringify(out))
  } finally {
    observer.disconnect()
    delete window.cotoamiMetrics
    host.remove()
  }
})()
