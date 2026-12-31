import {field} from './input-ports.js'

const fire = (el,type) => el.dispatchEvent(new Event(type,{bubbles:true}))
const key = (el,key,options) => !el.dispatchEvent(new KeyboardEvent('keydown',
  {key,bubbles:true,cancelable:true,...options}))
const edit = (el,text) => { el.value = text; fire(el,'input') }
const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

// Count actual JS writes only on this fixture's nodes.
function watch(el) {
  const value = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el),'value')
  const range = el.setSelectionRange
  const writes = []
  Object.defineProperty(el,'value',{configurable:true,get:value.get,set(v) {
    writes.push(v)
    value.set.call(el,v)
  }})
  el.setSelectionRange = function(a,b) { writes.push([a,b]); range.call(this,a,b) }
  return writes
}

export async function inputs({render,drain,check,stage,frame,byId}) {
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
  const fifo = [], requests = [], choices = [], due = [], saved = []
  let timer, changes = 0, submissions = 0
  function model(id,kind='search') {
    const p = {id,kind,visit:1,text:'',revision:0,anchor:'anchor',list:'list',options:[],
      create(el,send) { return p.port = field(el,send) },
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
      if (m.text === null || p.result === m.revision) choices.push(m.text)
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
      p.result = revision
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
        const n = writes.length
        paint()
        const k = shortcuts
        check(!key(el,'ArrowDown') && !key(el,'Enter',{metaKey:true}) &&
          !key(el,'Enter',{ctrlKey:true}) && shortcuts === k && !fifo.length &&
          n === writes.length,'preedit')
        el.value = original + '日本語'
        if (before) fire(el,'input')
        fire(el,'compositionend')
        if (!before) fire(el,'input')
        check(!key(el,'Enter') && shortcuts === k && fifo.length === 1,'end fence')
        deliver()
        await delay(10)
        check(!p.port.guarded,'guard release')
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
    x.focus()
    const options = ['one','disabled','two','3','4','5','6','7','new']
    for (const s of ['A','B','A']) { edit(x,s); flush() }
    const [first,second,current] = requests.slice(-3)
    finish(first,['stale'])
    finish(current,options)
    finish(second,null)
    finish(first,['stale'])
    b.result = b.revision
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
    a.options = options.slice().reverse()
    paint()
    check(active().textContent === 'one' && active().parentNode.scrollTop > 0,'reveal')
    a.selected = 'one'
    paint()
    check(!key(x,'Tab'),'selected Tab')
    const old = active()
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
    check(aligned(),'ancestor scroll')
    article.style.cssText = ''
    byId('a').style.cssText = 'position:fixed;top:550px'
    a.list = 'replacement'
    paint()
    check(Math.abs(rect(popup()).bottom-rect(x).top)<1,'above')
    key(x,'Escape')
    flush()
    check(x.value === '','escape')
    key(x,'Delete')
    flush()
    check(choices.at(-1) === null,'clear')
    a.anchor = 'next'
    paint()
    edit(x,'dead')
    check(!fifo.length,'old anchor')
    stage('markdown')
    t.focus()
    edit(t,'- 日本😀')
    flush()
    key(t,'Enter')
    flush()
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
    const counts = [changes,due.length,saved.length]
    await delay(320)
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
    stage('debounce='+[changes-counts[0]+1,due.length-counts[1],saved.length-counts[2],submissions].join('/'))
    const surface = t.parentNode
    const [,highlight,numbers] = surface.children
    edit(t,('- 文字😀'+'word '.repeat(12)+'\n\n').repeat(8))
    flush()
    surface.hidden = true
    paint()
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
      check(error <= 1,'gutter')
    }
    t.wrap = 'off'
    t.style.whiteSpace = highlight.style.whiteSpace = 'pre'
    t.scrollLeft = 30
    fire(t,'scroll')
    check(t.scrollLeft > 0 && t.scrollLeft === highlight.scrollLeft,'horizontal')
    edit(t,'')
    flush()
    check(!numbers.scrollTop && !highlight.scrollTop,'zero range')
  } finally {
    clearTimeout(timer)
    style.remove()
  }
}
