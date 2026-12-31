import {field} from './input-ports.js'

const fire = (el,type) => el.dispatchEvent(new Event(type,{bubbles:true}))
const key = (el,key,options) => !el.dispatchEvent(new KeyboardEvent('keydown',
  {key,bubbles:true,cancelable:true,...options}))
const edit = (el,text) => { el.value = text; fire(el,'input') }
const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

// Count actual JS writes only on this fixture's nodes.
export function watch(el) {
  const value = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el),'value')
  const writes = watchRange(el)
  Object.defineProperty(el,'value',{configurable:true,get:value.get,set(v) {
    writes.push(v)
    value.set.call(el,v)
  }})
  return writes
}

function watchRange(el) {
  const range = el.setSelectionRange
  const writes = []
  el.setSelectionRange = function(a,b) { writes.push([a,b]); range.call(this,a,b) }
  return writes
}

export async function inputs({transform,render,drain,check,stage,frame,byId}) {
  const style = document.createElement('style')
  style.textContent = `
    [role=listbox] {position:fixed;inset:auto;margin:0;padding:0;border:none;max-height:66px;overflow:auto}
    [role=option]{height:22px}
    #body {position:relative;width:180px;height:98px}
    #body>* {box-sizing:border-box;position:absolute;inset:0;width:100%;height:100%;
      margin:0;border:0;padding:0;white-space:pre-wrap;overflow-wrap:break-word;
      font:15px/1.55 monospace;resize:none}
    #body>div {overflow:hidden;pointer-events:none}
    #body>.measure {visibility:hidden;height:auto}
    #body>.numbers {left:-40px;width:40px}
    #body>textarea {overflow:auto;color:transparent;caret-color:black}
    article {margin-left:50px}
  `
  document.head.append(style)
  const dialog = document.createElement('dialog')
  const main = document.querySelector('main')
  document.body.append(dialog)
  dialog.append(main)
  dialog.style.cssText = 'inset:0;margin:0;width:700px;height:500px;padding:0;overflow:auto'
  dialog.showModal()
  const fifo = [], requests = [], choices = [], due = [], saved = []
  let timer, changes = 0, submissions = 0
  function model(id,kind='search') {
    const p = {id,kind,visit:1,text:'',revision:0,anchor:'anchor',list:'list',options:[],
      create(el,send) { return p.port = field(el,send,transform) },
      receive(data) { fifo.push([p,JSON.parse(data)]) }}
    return p
  }
  const a = model('a'), b = model('b'), editor = model('body','editor')
  const local = {id:'local',kind:'local'}
  let nodes = [local,a,b,editor]
  const paint = () => render(nodes,'one')
  function deliver() {
    const [p,m] = fifo.shift()
    if (p.visit !== m.visit || m.revision < p.revision) return
    if (m.type === 'choice') {
      const valid = m.text === null || (p.result?.visit === m.visit &&
        p.result.revision === m.revision && p.options.includes(m.text) && m.text !== 'disabled')
      if (p.port.active && p.port.revision === m.revision && valid) choices.push(m.text)
    } else if (['edit','transform'].includes(m.type)) {
      if (m.type === 'transform' && !p.port.valid(m.text)) return
      p.text = m.text
      p.revision = m.revision + Number(m.type === 'transform')
      if (p === editor) {
        changes++
        p.dirty = true
        clearTimeout(timer)
        const token = [p.visit,p.revision]
        timer = setTimeout(() => due.push(token),300)
      } else requests.push([p,p.visit,p.revision])
    } else if (p === editor) {
      clearTimeout(timer)
      publish([p.visit,p.revision])
      if (m.type === 'submit') submissions++
    }
    paint()
  }
  function publish([visit,revision]) {
    if (editor.visit === visit && editor.revision === revision && editor.dirty) {
      saved.push(editor.text)
      editor.dirty = false
    }
  }
  function finish([p,visit,revision], options) {
    if (visit === p.visit && revision === p.revision) {
      p.options = options ?? []
      p.result = {visit,revision}
      paint()
    }
  }
  const flush = () => { while (fifo.length) deliver() }
  try {
    paint()
    const x = byId('a').firstChild, y = byId('b').firstChild, t = byId('body').firstChild
    let clicks = 0, shortcuts = 0
    document.querySelector('article').onclick = () => clicks++
    document.querySelector('article').onkeydown = () => shortcuts++
    x.click()
    check(!clicks,'row click')
    for (const [el,p] of [[x,a],[t,editor]]) {
      stage(p.id)
      el.focus()
      flush()
      edit(el,'A')
      edit(el,'A😀B')
      el.setSelectionRange(1,3)
      const writes = watch(el)
      nodes = nodes.slice().reverse()
      paint()
      byId('local').querySelector('button').click()
      drain()
      deliver()
      check(p.text === 'A' && el.value === 'A😀B','old acknowledgement')
      deliver()
      paint()
      stage('ackWrites='+writes.length)
      check(!writes.length && document.activeElement === el && el.selectionStart === 1 &&
        el.selectionEnd === 3,'caret or transient write '+writes)
      edit(el,'pending')
      p.visit++
      p.revision = 0
      paint()
      flush()
      check(writes.join('|') === 'pending|A😀B','reset '+writes)
      for (const before of [true,false]) {
        const original = el.value
        fire(el,'compositionstart')
        edit(el,'仮')
        el.setSelectionRange(0,1)
        const n = writes.length
        paint()
        const k = shortcuts
        check(!key(el,'ArrowDown') && !key(el,'Enter',{metaKey:true}) &&
          !key(el,'Enter',{ctrlKey:true}) && shortcuts === k && !fifo.length &&
          n === writes.length && document.activeElement === el &&
          el.selectionStart===0 && el.selectionEnd===1,'preedit')
        const confirmed = original + '日本語'
        if (before) edit(el,confirmed)
        fire(el,'compositionend')
        if (!before) edit(el,confirmed)
        check(!key(el,'Enter') && shortcuts === k,'end fence')
        for (let i=0;i<10 && p.port.guarded;i++) await delay(5)
        check(!p.port.guarded && fifo.length===1,'guard release')
        deliver()
        check(p.text===confirmed,'final input')
      }
      fire(el,'compositionstart')
      edit(el,'仮')
      edit(el,p.text)
      fire(el,'compositionend')
      fire(el,'compositionstart')
      edit(el,'仮')
      el.blur()
      check(el.value === p.text && !p.port.guarded && fifo.length === 1,'cancel and blur')
      flush()
    }
    stage('menu')
    const count = shortcuts
    const legacy = new KeyboardEvent('keydown',{key:'Enter',bubbles:true,cancelable:true})
    Object.defineProperty(legacy,'keyCode',{value:229})
    check(x.dispatchEvent(legacy) && !key(x,'Enter',{isComposing:true}) &&
      count === shortcuts,'native shortcuts')
    x.focus()
    const options = ['one','disabled','two','3','4','5','6','7','new']
    for (const s of ['A','B','A']) { edit(x,s); flush() }
    const [first,second,current] = requests.slice(-3)
    finish(first,['stale'])
    finish(current,options)
    finish(second,null)
    finish(first,['stale'])
    b.result = {visit:b.visit,revision:b.revision}
    b.options = []
    paint()
    key(y,'ArrowDown')
    check(!y.hasAttribute('aria-activedescendant'),'empty')
    const active = () => byId(x.getAttribute('aria-activedescendant'))
    for (const [k,v] of [['ArrowDown','one'],['ArrowUp','new'],['ArrowDown','one'],
      ['ArrowDown','two'],['End','new'],['PageUp','3'],['PageDown','new'],['Home','one']]) {
      check(key(x,k) && active()?.textContent === v && document.activeElement === x &&
        x.getAttribute('aria-expanded') === 'true' && x.getAttribute('aria-label') === 'a' &&
        active().parentNode === byId(x.getAttribute('aria-controls')),'active '+k)
    }
    const disabled = byId('a-list').children[1]
    disabled.dispatchEvent(new MouseEvent('mousedown',{bubbles:true,cancelable:true}))
    check(!fifo.length && disabled.getAttribute('aria-disabled')==='true','disabled pointer')
    a.options = options.slice().reverse()
    paint()
    check(active().textContent === 'one' && active().parentNode.scrollTop > 0,'reveal')
    a.selected = 'one'
    paint()
    check(!key(x,'Tab'),'selected Tab')
    const old = active()
    check(new Set(Array.from(document.querySelectorAll('[id]'),el=>el.id)).size ===
      document.querySelectorAll('[id]').length,'unique ids')
    edit(x,'B')
    old.dispatchEvent(new MouseEvent('mousedown'))
    key(x,'Enter')
    key(x,'Tab')
    check(fifo.length === 1 && x.getAttribute('aria-expanded') === 'false','stale choices')
    flush()
    finish(requests.at(-1),options)
    key(x,'ArrowDown')
    key(x,'End')
    key(x,'Tab')
    flush()
    check(choices.join() === 'new','new name')
    key(x,'ArrowDown')
    const popup = () => byId('a-list')
    const rect = el => el.getBoundingClientRect()
    const aligned = () => Math.abs(rect(popup()).top-rect(x).bottom) < 1
    check(aligned(),'below')
    stage('popover='+popup().matches(':popover-open'))
    byId('local').querySelector('button').click()
    drain()
    check(!aligned(),'expected stale sibling placement')
    a.port.place()
    check(aligned(),'invalidate')
    const article = document.querySelector('article')
    article.style.cssText = 'height:160px;overflow:auto'
    article.scrollTop = 14
    await frame()
    await frame()
    check(article.scrollTop===14 && aligned(),'ancestor scroll')
    article.style.cssText = ''
    byId('a').style.cssText = 'position:fixed;top:550px'
    a.list = 'replacement'
    paint()
    check(Math.abs(rect(popup()).bottom-rect(x).top)<1,'above')
    document.body.setAttribute('result','resize')
    for (let i=0;i<90 && (!aligned() || innerHeight===600 || document.body.hasAttribute('result'));i++)
      await frame()
    check(innerHeight===740 && aligned(),'viewport resize '+innerHeight)
    stage('dialog='+innerHeight)
    key(x,'Enter')
    edit(x,'too late')
    flush()
    check(choices.length === 1,'stale queued choice')
    finish(requests.at(-1),options)
    key(x,'ArrowDown')
    key(x,'Escape')
    flush()
    check(x.value === '','escape')
    key(x,'Delete')
    flush()
    check(choices.at(-1) === null,'clear')
    finish(requests.at(-1),options)
    key(x,'ArrowDown')
    check(x.getAttribute('aria-expanded') === 'true','open before anchor replacement')
    a.anchor = 'next'
    paint()
    edit(x,'dead')
    check(!fifo.length,'old anchor')
    const replacement = byId('a').firstChild
    replacement.focus()
    key(replacement,'ArrowDown')
    activeFor(replacement).dispatchEvent(new MouseEvent('mousedown',{bubbles:true,cancelable:true}))
    flush()
    check(choices.at(-1)==='one' && document.activeElement===replacement,'pointer')
    function activeFor(el) { return byId(el.getAttribute('aria-activedescendant')) }
    key(replacement,'ArrowDown')
    key(replacement,'End')
    check(key(replacement,'Enter'),'Enter selection')
    flush()
    check(choices.at(-1)==='new','current Enter')
    stage('markdown')
    t.focus()
    edit(t,'- 日本😀')
    flush()
    const caretWrites = watchRange(t)
    key(t,'Enter')
    check(!caretWrites.length,'premature selection')
    flush()
    check(caretWrites.length===1,'selection writes')
    check(t.value.endsWith('\n- ') && t.selectionStart === t.value.length,'list')
    t.setSelectionRange(2,6)
    key(t,'Tab')
    flush()
    check(t.selectionStart === 4 && t.selectionEnd === 8,'indent')
    key(t,'Tab',{shiftKey:true})
    flush()
    check(t.selectionStart === 2 && t.selectionEnd === 6,'outdent')
    key(t,'Tab')
    t.setSelectionRange(0,0)
    flush()
    check(t.selectionStart === 0,'user selection')
    key(t,'Tab')
    edit(t,'later')
    flush()
    check(t.value === 'later','superseded')
    key(t,'Tab')
    t.blur()
    flush()
    check(t.value === 'later','pending blur')
    t.focus()
    key(t,'Tab')
    editor.visit++
    editor.revision = 0
    paint()
    flush()
    check(t.value === 'later','pending reset')
    const counts = [changes,due.length,saved.length]
    edit(t,'pause')
    flush()
    for (let i=0;i<60 && due.length===counts[1];i++) await delay(10)
    check(due.length>counts[1],'300ms command timeout')
    edit(t,'latest')
    flush()
    publish(due.at(-1))
    check(saved.length === counts[2],'obsolete publication')
    t.blur()
    flush()
    t.focus()
    key(t,'Enter',{ctrlKey:true})
    flush()
    check(saved.at(-1) === 'latest' && submissions === 1,'submit')
    check(changes-counts[0]===2 && due.length-counts[1]===1 && saved.length-counts[2]===1,'debounce counts')
    stage('debounce='+[changes-counts[0],due.length-counts[1],saved.length-counts[2],submissions].join('/'))
    key(t,'Enter',{metaKey:true})
    flush()
    check(submissions===2,'Cmd submit')
    const surface = t.parentNode
    const [,highlight,numbers] = surface.children
    edit(t,('- 文字😀'+'word '.repeat(12)+'\n\n').repeat(8))
    flush()
    surface.hidden = true
    paint()
    check(!surface.clientWidth,'hidden')
    await frame()
    surface.hidden = false
    for (const width of [180,360]) {
      surface.style.width = width+'px'
      await frame()
      await frame()
      let error = 0
      for (const fraction of [0,.5,1]) {
        t.scrollTop = fraction*(t.scrollHeight-t.clientHeight)
        fire(t,'scroll')
        for (let i=0;i<numbers.children.length;i++)
          error = Math.max(error,Math.abs(rect(numbers.children[i]).top-rect(highlight.children[i]).top))
      }
      stage(width+'px='+[t.scrollHeight,highlight.scrollHeight,numbers.scrollHeight,error].join('/'))
      check(error <= 1 && Math.abs(t.scrollHeight-highlight.scrollHeight)<=1,'gutter or extent')
    }
    highlight.style.height = '73px'
    t.scrollTop = (t.scrollHeight-t.clientHeight)/2
    fire(t,'scroll')
    const expected = t.scrollTop/(t.scrollHeight-t.clientHeight)*(highlight.scrollHeight-highlight.clientHeight)
    check(Math.abs(highlight.scrollTop-expected)<1,'scaled scroll')
    stage('ratioError='+Math.abs(highlight.scrollTop-expected).toFixed(2))
    t.wrap = 'off'
    t.style.whiteSpace = highlight.style.whiteSpace = 'pre'
    t.scrollLeft = 30
    fire(t,'scroll')
    check(t.scrollLeft > 0 && t.scrollLeft === highlight.scrollLeft,'horizontal')
    edit(t,'')
    flush()
    check(!numbers.scrollTop && !highlight.scrollTop,'zero range')
    key(t,'Tab')
    fire(t,'compositionstart')
    fire(t,'compositionend')
    check(editor.port.guarded,'pending fence')
    const oldPort = editor.port
    nodes = [local]
    paint()
    a.visit++
    finish(requests.at(-1),['obsolete'])
    check(!a.options.includes('obsolete'),'removed search')
    check(!oldPort.active && !oldPort.guarded && !a.port.active && !b.port.active &&
      !document.querySelector('.measure'),'disposed')
    editor.visit++
    editor.revision = 0
    editor.text = 'new visit'
    nodes = [editor]
    paint()
    flush()
    check(byId('body').firstChild.value === 'new visit' && !editor.port.guarded,'reopen')
  } finally {
    clearTimeout(timer)
    dialog.close()
    document.body.append(main)
    dialog.remove()
    style.remove()
  }
}
