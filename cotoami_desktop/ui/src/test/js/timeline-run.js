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
  let articles=0, parses=0, stage=''
  const check = (ok,msg) => { if (!ok) throw Error(stage+' '+msg) }
  const tick = () => new Promise(r=>requestAnimationFrame(r))
  const q = selector => host.querySelector(selector)
  const all = selector => [...host.querySelectorAll(selector)]
  let work={}
  const counts = mode === 'counts' || mode === 'profile'
  if(mode.startsWith('profile')) window.timelineCount=k=>work[k]=(work[k]||0)+1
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
      const port = timelineReplay(host,lane,n,(mode==='viewer'||mode==='profile-viewer')?rich:mode==='layout'?'layout':'')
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
        if(mode==='normal'){
          for(let i=-warm;i<trials;i++){
            for(const op of ['select','clear','append','base']){
              const start=performance.now()
              const built=port.show(op,false)
              const returned=performance.now()
              await wait(op,()=>first.classList.contains('selected')===(op==='select') &&
                all('article').length===(op==='append'?n+20:n))
              out.push([lane,op,i,start,built,returned,performance.now()])
              await tick()
            }
          }
          continue
        }
        if(mode==='layout'){
          const media=all('.media-image')
          await wait('decode',()=>media.length===2 && media.every(image=>image.complete))
          check(media[0].naturalWidth>0 && media[0].naturalWidth*3===media[0].naturalHeight*10 && !media[1].naturalWidth,'decode or failure '+media.map(i=>[i.naturalWidth,i.naturalHeight,i.src]))
          check(media[0].alt==='Image content','alt')
          q('.zoomable-image').click()
          await wait('image open',()=>q('dialog img')?.naturalWidth && q('dialog img').style.transform)
          const initial=q('dialog img').style.transform
          q('.zoom,dialog button[title="Zoom in"]').click()
          await wait('image zoom',()=>q('dialog img').style.transform!==initial)
          q('.close,dialog button[title="Close"]').click()
          await wait('image close',()=>!q('dialog'))
          const target=all('.post')[3]
          const top=()=>target.getBoundingClientRect().top-q('.posts').getBoundingClientRect().top
          const before=top()
          q('.content-toggle').click()
          await wait('wrapped text',()=>q('.details'))
          const growth=top()-before
          check(growth>0,'growth')
          const opener=q('.content-toggle')
          opener.focus()
          host.scrollTop=91
          await wait('scroll',()=>host.scrollTop===91)
          const firstRead=top()
          port.show('prepend',true)
          const displacement=top()-firstRead
          const offset=host.scrollTop
          check(displacement>0 && all('.post')[4]===target,'prepend')
          port.show('base',true)
          port.show('prepend',true)
          port.show('base',true)
          const saved=top()
          port.show('reverse',true)
          const focused=document.activeElement===opener
          check(all('.post')[n-4]===target && target.dataset.flipId==='3','reverse')
          check(q('.details') && q('.content-toggle')===opener,'local lifetime')
          port.show('base',true)
          check(top()===saved,'final position')
          q('.body a').click()
          check(port.offered()===1,'link')
          port.show('empty',true)
          port.show('base',true)
          check(!q('.details') && q('article')!==first,'new visit')
          out.push([lane,'layout',growth,displacement,offset,focused,port.live()])
          continue
        }
        if(mode==='viewer'||mode==='profile-viewer'){
          await wait('preview',()=>q('.diagram-preview img')?.naturalWidth)
          if(mode==='profile-viewer'){
            work={}
            port.show('same',true)
            out.push([lane,'equal',{...work}])
            work={}
            q('.content-toggle').click()
            await wait('local',()=>q('.details'))
            out.push([lane,'local',{...work}])
            continue
          }
          const opener=q('.diagram-preview')
          opener.focus()
          opener.click()
          await wait('open',()=>q('dialog img')?.naturalWidth && q('dialog img').style.transform)
          const dialog=q('dialog'), src=q('dialog img').src
          port.show('theme',true)
          await wait('theme',()=>q('dialog img')?.src!==src && q('dialog img')?.naturalWidth && q('dialog img').style.transform)
          check(q('dialog')===dialog && dialog.open,'dialog lifetime')
          const fit=q('dialog img').style.transform
          check(dialog.contains(document.activeElement),'focus inside')
          check(dialog.getAttribute('aria-label')==='Mermaid diagram','label')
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
        const extra = ['unrelated','append','remove','reverse','locale','permission']
        const ops = ['select','clear','same','edit','swap','theme','prepend']
        if(mode==='profile'){ ops.splice(1,0,'add','second'); ops.push(...extra) }
        if(mode==='extended') ops.splice(0,ops.length,'select','add','second','clear',...extra)
        for(let i=-warm;i<trials;i++){
          for(const op of ops){
            if(!['select','add','second','clear','same','edit'].includes(op)) port.show('base',true)
            stage=lane+' '+op+' '+i
            work={}
            articles=parses=0
            observer.takeRecords()
            const start=performance.now()
            const built=port.show(op,true)
            const end=performance.now()
            const mutations=observer.takeRecords().length
            const selected = op==='add'?2:['select','second'].includes(op)?1:0
            check(first.classList.contains('selected')===['select','add'].includes(op),'membership')
            check(all('article.selected').length===selected,'count')
            check(all('.new-ito').length===(selected?n-selected:0),'other controls')
            check(first.querySelector('.body').textContent.includes(op==='edit'?'Edited':'Post 0'),'content')
            check(all('article')[op==='prepend'?1:op==='reverse'?n-1:0]===first,'identity')
            if(op==='permission') check(!q('.edit-coto'),'privileges')
            if(op==='locale') check(q('.select-check-box').dataset.tooltip==='選択','locale')
            if(op==='append'||op==='remove') check(all('article').length===n+(op==='append'?20:-1),'length')
            out.push([lane,op,i,start,built,end,articles,parses,mutations,...(mode==='profile'?[{...work}]:[])])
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
    delete window.timelineCount
    delete window.cotoamiMetrics
    host.remove()
  }
})()
