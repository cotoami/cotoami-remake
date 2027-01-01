import {getAllWebviews} from '@tauri-apps/api/webview'
import {getCurrentWindow, LogicalSize} from '@tauri-apps/api/window'
import {emit} from '@tauri-apps/api/event'
import {getIdentifier} from '@tauri-apps/api/app'

const desktop = !!window.__TAURI_INTERNALS__
const label = 'browser-content-main-embedded'
const wait = ms => new Promise(resolve => setTimeout(resolve, ms))
const find = s => document.querySelector(s)
const check = (ok, message) => { if (!ok) throw Error(message) }
const results = {}
window.shellLog = []
const calls = [], listeners = new Map()
let rejectClose = false
let url = '', delayed, next = 0
if (!desktop) {
  document.body.innerHTML = '<div id="app"></div>'
  window.__TAURI_INTERNALS__ = {
    metadata: {currentWindow:{label:'main'},currentWebview:{label:'main'}},
    transformCallback: fn => fn,
    async invoke(cmd, args) {
      calls.push([cmd,args])
      if (cmd === 'browser_close' && rejectClose) {
        rejectClose = false
        throw Error('transient close failure')
      }
      if (delayed?.cmd === cmd) await delayed.promise
      if (cmd === 'plugin:event|listen') {
        listeners.set(++next,args)
        return next
      }
      if (cmd === 'plugin:event|unlisten') return check(listeners.delete(args.eventId),'double unlisten')
      if (cmd.endsWith('scale_factor')) return 1
      if (cmd.endsWith('inner_size')) return {width:innerWidth,height:innerHeight+7}
      if (cmd === 'browser_navigate') url = args.url
      if (cmd === 'browser_go_back') url = page('one')
      if (cmd === 'browser_go_forward') url = page('two')
      if (cmd === 'browser_attach') url = ''
      return {url,is_loading:false,can_go_back:true,can_go_forward:true}
    }
  }
}
const page = path => 'http://127.0.0.1:38176/'+path
const count = cmd => calls.filter(([name]) => name === cmd).length
const child = async () => (await getAllWebviews()).find(v => v.label === label)
async function bounds(name) {
  await wait(450)
  const slot = find('.browser-webview-slot').getBoundingClientRect()
  let actual, inset = 7
  if (desktop) {
    const w = getCurrentWindow(), scale = await w.scaleFactor(), view = await child()
    inset = Math.max(0,(await w.innerSize()).height/scale-innerHeight)
    const pos = await view.position(), size = await view.size()
    actual = [pos.x,pos.y,size.width,size.height].map(x => x/scale)
  } else {
    const b = calls.filter(([c])=>c==='browser_resize').at(-1)?.[1]
    actual = [b.x,b.y,b.width,b.height]
  }
  const expected = [slot.left,slot.top+inset,slot.width,slot.height]
  results[name] = {expected,actual}
  check(slot.width>0 && slot.height>0 && expected.every((v,i)=>Math.abs(v-actual[i])<2),name)
}
function fire(event, payload) {
  for (const l of listeners.values()) if(l.event===event)
    l.handler({payload:{content_label:label,url,...payload}})
}
async function race(cmd) {
  let release
  delayed = {cmd,promise:new Promise(resolve=>release=resolve)}
  const before = count('browser_close')
  shellRender(false,false,240,false)
  await wait(200)
  shellRemove()
  await wait(100)
  delayed = null
  const states = shellLog.length
  release()
  await wait(300)
  results[cmd] = [count('browser_close')-before,shellLog.length-states,listeners.size]
}
async function run() {
  if (desktop) {
    check(await getIdentifier()==='app.cotoami.webviewchecks','identifier')
    await getCurrentWindow().show()
    await getCurrentWindow().setFocus()
  }
  await import('../../../target/shell-probe/main.js')
  results.candidate = shellCandidate
  const host = find('#app')
  host.className = ''
  host.style.cssText = 'height:100vh;width:100vw'
  shellRender(false,false,240,false)
  await bounds('initial')
  if (desktop) await getCurrentWindow().setSize(new LogicalSize(1050,700))
  else host.style.width = '85vw'
  await bounds('resize')
  const field = find('input.browser-address-input')
  function edit(value) {
    const field = find(".browser-address-input")
    field.focus()
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(field,value)
    field.dispatchEvent(new InputEvent('input',{bubbles:true}))
  }
  edit('draft')
  if (!desktop) fire('browser-state',{url:page('changed'),is_loading:false,can_go_back:false,can_go_forward:false})
  await wait(150)
  check(field===document.activeElement && field.value==='draft','focus')
  field.blur()
  await wait(100)
  check(field.value!=='draft','blur')
  for (const name of ['one','two']) {
    edit(page(name))
    await wait(60)
    const go = find('.go')
    check(!go.dispatchEvent(new MouseEvent('mousedown',{bubbles:true,cancelable:true})), 'go focus')
    check(document.activeElement === field,'edit focus')
    go.click()
    if (desktop) {
      const action = name==='one' ? 'clip' : 'post'
      for(let i=0; i<60 && !shellLog.includes(action); i++) await wait(100)
      results[action] = shellLog.includes(action)
      results.scroll = shellLog.includes('scroll')
      check(results[action] && results.scroll,action+' or scroll')
    }
    await wait(750)
    field.blur()
    await wait(150)
    check(field.value===page(name),name)
  }
  for (const [i,name] of ['one','two','two'].entries()) {
    find('.browser-actions').children[i].click()
    await wait(850)
    results['history'+i] = field.value
    if (field.value!==page(name)) results.events = shellLog.slice(-20)
    check(field.value===page(name),'history'+i)
  }
  if (!desktop) {
    fire('browser-scroll-state',{x:1,y:2})
    fire('browser-selection-state',{has_selection:true,rect:{x:1,y:2,width:4,height:5}})
    for (const action of ['clip','post']) fire('browser-selection-capture',
      {action,has_selection:true,selected_text:'text',selected_html:'text'})
    check(['scroll','clip','post'].every(x=>shellLog.includes(x)),'events')
    check(listeners.size===4,'listeners')
  }
  find('.browser-trail-tool button').click()
  await bounds('trail')
  find('.visit').click()
  if (!desktop) { await wait(150); fire('browser-state',{is_loading:false,can_go_back:true,can_go_forward:false}) }
  await wait(850)
  check(field.value===page('one'),'trail navigation')
  if (!desktop) check(count('browser_restore_scroll')===1,'scroll restore')
  shellRender(false,false,240,true)
  await bounds('folded')
  shellRender(false,true,240,true)
  await bounds('timeline')
  shellRender(false,true,300,true)
  await bounds('width')
  find('.browser-downloads-button').click()
  await bounds('downloads')
  find('.hide').click()
  await bounds('normal')
  shellRender(true,true,300,true)
  await wait(450)
  check(desktop ? !await child() : count('browser_close')===1,'hide')
  shellRender(false,true,300,true)
  await bounds('show')
  find('.close-browser').click()
  await wait(450)
  check(desktop ? !await child() : count('browser_close')===2 && !listeners.size,'close')
  shellRender(false,false,240,false)
  await bounds('reopen')
  window.dispatchEvent(new Event('pagehide'))
  window.dispatchEvent(new Event('beforeunload'))
  shellRemove()
  await wait(350)
  check(desktop ? !await child() : count('browser_close')===3 && !listeners.size,'unload')
  if (!desktop) for(const cmd of ['plugin:event|listen','browser_attach','browser_resize']) await race(cmd)
  if (!desktop) {
    for (const cmd of ['plugin:event|listen','browser_attach','browser_resize']) {
      check(String(results[cmd]) === (cmd==='plugin:event|listen'?'0,0,0':'1,0,0'),cmd)
    }
    {
      let release
      delayed = {cmd:'plugin:event|listen',promise:new Promise(resolve=>release=resolve)}
      const opens = count('browser_attach'), closes = count('browser_close')
      shellRender(false,false,240,false)
      await wait(200)
      shellRender(true,false,240,false)
      await wait(120)
      delayed = null
      release()
      await wait(250)
      check(listeners.size===4 && count('browser_attach')===opens,'hidden while subscribing')
      shellRender(false,false,240,false)
      await wait(250)
      check(count('browser_attach')===opens+1,'show after subscription')
      shellRemove()
      await wait(200)
      check(count('browser_close')===closes+1 && !listeners.size,'subscription cleanup')
      results.hideDuringListen = true
    }
    for (const cmd of ['browser_attach','browser_close']) {
      let release
      delayed = {cmd,promise:new Promise(resolve=>release=resolve)}
      const opens = count('browser_attach'), closes = count('browser_close')
      shellRender(false,false,240,false)
      await wait(200)
      shellRender(true,false,240,false)
      await wait(120)
      shellRemove()
      await wait(100)
      shellRender(false,false,240,false)
      await wait(200)
      check(count('browser_attach')===opens+1,'reopened too soon')
      delayed = null
      release()
      await wait(350)
      check(count('browser_attach')===opens+2 && count('browser_close')===closes+1,'reopen')
      shellRemove()
      await wait(200)
      check(count('browser_close')===closes+2 && !listeners.size,'reopen cleanup')
      results['reopen_'+cmd] = true
    }
  }
  if (!desktop) {
    const opens = count('browser_attach'), closes = count('browser_close')
    const render = () => shellRender(false,false,240,false)
    render()
    await wait(250)
    const stale = [...listeners.values()]
    const events = shellLog.length
    rejectClose = true
    shellRemove()
    await wait(250)
    for (const {handler} of stale) handler({payload:{
      content_label:label,url,has_selection:true,selected_text:'late',selected_html:'late'
    }})
    check(!rejectClose && count('browser_close')===closes+2 && !listeners.size &&
      shellLog.length===events,'retry and stale callbacks')
    results.closeRetry = true
    render()
    await wait(250)
    window.downloadsRequest = 1
    render()
    await wait(200)
    check(find('.browser-downloads-button.active') && find('.hide'),'open request')
    window.detachRequest = 1
    render()
    await wait(250)
    check(count('browser_close')===closes+3,'explicit detach')
    window.attachRequest = 1
    render()
    await wait(250)
    check(count('browser_attach')===opens+3,'explicit attach')
    edit('fixture search')
    await wait(100)
    find('.go').click()
    await wait(200)
    check(url==='https://duckduckgo.com/?q=fixture%20search','search')
    const n = count('browser_navigate')
    edit('javascript:void(0)')
    await wait(100)
    find('.go').click()
    await wait(200)
    check(count('browser_navigate')===n,'invalid scheme')
    shellRemove()
    await wait(200)
    check(count('browser_close')===closes+4 && !listeners.size,'explicit cleanup')
    results.requests = true
  }
  results.ok = true
}
run().catch(e=>results.error=String(e)+' '+e.stack?.slice(0,120)).finally(async()=>{
  if(desktop) await emit('render-metrics',{batch:'shell',results})
  else document.body.setAttribute('result',(results.ok?'bridge ':'')+JSON.stringify(results))
})
