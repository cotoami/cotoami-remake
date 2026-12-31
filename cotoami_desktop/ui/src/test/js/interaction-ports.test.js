import assert from 'node:assert/strict'
import test from 'node:test'
import {JSDOM} from 'jsdom'
import {field} from './input-ports.js'
import {masonry,flip} from './layout-ports.js'

function fixture(t) {
  const {window} = new JSDOM('<main></main>')
  const timers = new Map(), observers = new Set()
  let sequence = 0
  function schedule(f) {
    timers.set(++sequence,f)
    return sequence
  }
  class Observer {
    constructor(callback) { this.callback = callback }
    observe() { observers.add(this) }
    unobserve() {}
    disconnect() { observers.delete(this) }
  }
  const overrides = {
    window, document:window.document, AbortController:window.AbortController,
    innerHeight:300, matchMedia:()=>({matches:false}), ResizeObserver:Observer,
    requestAnimationFrame:schedule, cancelAnimationFrame:id=>timers.delete(id),
    setTimeout:schedule, clearTimeout:id=>timers.delete(id)
  }
  const cleanup = []
  t.after(() => {
    try { cleanup.forEach(f => f()) }
    finally { window.close() }
  })
  for (const [name,value] of Object.entries(overrides)) {
    const old = Object.getOwnPropertyDescriptor(globalThis,name)
    t.after(() => {
      if (old) Object.defineProperty(globalThis,name,old)
      else delete globalThis[name]
    })
    Object.defineProperty(globalThis,name,{configurable:true,value})
  }
  return {cleanup,host:document.querySelector('main'),timers,observers}
}

test('capture and resize callbacks, IME fences and replaced anchors', t => {
  const {cleanup,host,timers,observers} = fixture(t)
  host.innerHTML = '<input><div role="listbox" id="options"></div>'
  const messages = []
  const adapter = field(host,s=>messages.push(JSON.parse(s)))
  cleanup.push(adapter.dispose)
  const p = {visit:1,text:'A',revision:0,result:{visit:1,revision:0},options:['first','second']}
  adapter.update(p)
  const old = host.firstChild
  const stale = [...observers][0].callback
  let reads = 0
  old.getBoundingClientRect = () => ({left:++reads,width:20,bottom:80})
  const fire = (target,type) => target.dispatchEvent(new window.Event(type))
  const open = el => el.dispatchEvent(new window.KeyboardEvent('keydown',{key:'ArrowDown'}))
  open(old)
  assert.equal(reads,1)
  fire(old,'scroll')
  assert.equal(reads,2)
  fire(old,'compositionstart')
  old.value = '仮'
  fire(old,'compositionend')
  assert.equal(timers.size,1)
  adapter.update({...p,visit:2,result:{visit:2,revision:0}})
  assert.equal(old.value,'A')
  assert.equal(timers.size,0)
  const current = document.createElement('input')
  current.getBoundingClientRect = old.getBoundingClientRect
  old.replaceWith(current)
  adapter.update({...p,visit:2,result:{visit:2,revision:0}})
  open(current)
  const before = reads
  stale()
  fire(old,'input')
  fire(current,'scroll')
  assert.equal(reads,before+1)
  assert.deepEqual(messages,[])
  fire(current,'compositionstart')
  fire(current,'compositionend')
  adapter.dispose()
  fire(current,'scroll')
  assert.equal(reads,before+1)
  assert.equal(observers.size+timers.size,0)
})

test('fake geometry proves batched reads, stable repeats and stale resize cancellation', t => {
  const {cleanup,host,timers,observers} = fixture(t)
  host.innerHTML = '<div></div><div></div><div></div>'
  let width = 0
  host.getBoundingClientRect = () => ({width})
  const grid = masonry(host)
  cleanup.push(grid.dispose)
  const items = [...host.children]
  items.forEach((el,i) => {
    el.getBoundingClientRect = () => {
      assert.ok(items.every(n=>n.style.width==='101px'))
      return {height:[30,20,40][i]}
    }
  })
  grid.update({gutter:10})
  assert.equal(grid.stats.writes,0)
  width = 212
  grid.update({gutter:10})
  assert.equal(host.style.height,'66px')
  assert.equal(items[2].style.left,'111px')
  assert.equal(items[2].style.top,'26px')
  const count = grid.stats.writes
  grid.update({gutter:10})
  assert.equal(grid.stats.writes,count)
  grid.notify()
  assert.equal(timers.size,1)
  const late = [...timers.values()][0]
  grid.dispose()
  late()
  assert.equal(host.style.height,'')
  assert.equal(observers.size+timers.size,0)
})

test('FLIP uses a fresh viewport snapshot and drops motion on invalidation', t => {
  const {host,cleanup} = fixture(t)
  const list = host.appendChild(document.createElement('section'))
  const row = list.appendChild(document.createElement('div'))
  row.dataset.item = 'stable'
  let top = 100
  row.getBoundingClientRect = () => ({left:0,top:top-host.scrollTop})
  const starts = []
  let cancelled = 0
  row.animate = frames => {
    starts.push(frames[0].transform)
    return {cancel(){cancelled++}}
  }
  const moves = flip(list,host)
  cleanup.push(moves.dispose)
  const before = moves.capture()
  top += 100
  host.scrollTop = 25
  moves.update({flip:1,before})
  assert.deepEqual(starts,['translate(0px,-100px)'])
  moves.update({flip:1,reduced:true})
  assert.equal(cancelled,1)
  top += 10
  moves.update({flip:2})
  assert.equal(starts.length,1)
  const late = moves.capture()
  moves.dispose()
  top += 30
  moves.update({flip:3,before:late})
  assert.equal(starts.length,1)
  assert.equal(moves.retained,undefined)
})
