import {spawn} from 'node:child_process'
import {readFileSync} from 'node:fs'
// Speak the local Playwright WebKit inspector protocol over a private pipe.
// One disposable browser with an empty page, no listening ports or user data.
const variant = process.argv[3]
if (!['timeline','react'].includes(variant)) throw Error('expected timeline or react')
const memory = []
const child = spawn(process.argv[2], ['--inspector-pipe', '--headless', '--no-startup-window'], {
  stdio: ['ignore', 'ignore', 'inherit', 'pipe', 'pipe']
})
let next = 0, buffer = ''
const pending = new Map(), collections = []
let proxy, target, ready
const created = new Promise(resolve => { ready = resolve })

function message(method, params, pageProxyId) {
  const id = ++next
  const response = new Promise((resolve, reject) => pending.set(id, {resolve, reject}))
  return {response, wire: JSON.stringify({id, method, params, pageProxyId})}
}

function request(method, params = {}, pageProxyId) {
  const {response, wire} = message(method, params, pageProxyId)
  child.stdio[3].write(wire + '\0')
  return response
}

async function page(method, params = {}) {
  const inner = message(method, params)
  const envelope = request('Target.sendMessageToTarget', {
    targetId: target, message: inner.wire
  }, proxy)
  return (await Promise.all([envelope, inner.response]))[1]
}

function receive(msg) {
  if (msg.method === 'Memory.trackingUpdate') memory.push(msg.params.event)
  else if (msg.method === 'Target.targetCreated') {
    proxy = msg.pageProxyId
    target = msg.params.targetInfo.targetId
    ready()
  } else if (msg.method === 'Target.dispatchMessageFromTarget') {
    receive(JSON.parse(msg.params.message))
  } else if (msg.method === 'Heap.garbageCollected') {
    collections.push(msg.params.collection)
  } else if (pending.has(msg.id)) {
    const p = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) p.reject(Error(msg.error.message))
    else p.resolve(msg.result)
  }
}

child.stdio[4].setEncoding('utf8').on('data', part => {
  const messages = (buffer + part).split('\0')
  buffer = messages.pop()
  for (const s of messages) receive(JSON.parse(s))
})

async function evaluate(expression) {
  const {result,wasThrown}=await page('Runtime.evaluate',{expression,returnByValue:true})
  if(wasThrown)throw Error(result.description)
  return result.value
}
const timeout = setTimeout(() => {
  child.stdio[3].end()
  throw Error('WebKit inspector timed out')
}, 90000)
try {
  await request('Playwright.enable')
  const context=await request('Playwright.createContext')
  await request('Playwright.createPage',context)
  await created
  const engine = await evaluate('navigator.userAgent')
  for(const domain of ['Inspector','Page','Runtime','Timeline','Heap','Memory']) await page(domain+'.enable')
  await page('Inspector.initialized')
  await page('Timeline.start',{maxCallStackDepth:0})
  await page('Memory.startTracking')
  await evaluate("globalThis.watch=()=>{};"+readFileSync("target/timeline-heap/browser.js","utf8")+";void 0")
  const cycle = `allocationVisit(${variant === 'react'});
    if(document.querySelectorAll('.post').length !== 200 ||
       !document.querySelectorAll('.post')[1].textContent.includes('edit 20'))
      throw Error('unexpected article');
    releaseVisit(); delete globalThis.releaseVisit; drain()`
  for (let i=0;i<3;i++) await evaluate(cycle)
  await page('Heap.gc')
  await new Promise(resolve=>setTimeout(resolve,500))
  collections.length = memory.length = 0
  for(let i=0;i<20;i++) {
    if (await evaluate(cycle) !== 0) throw Error('pending local work')
  }
  await new Promise(resolve=>setTimeout(resolve,500))
  if (!memory.length || !collections.length || collections.some(c=>!(c.endTime > c.startTime)))
    throw Error('missing inspector clock')
  console.log(JSON.stringify({variant,engine,collections,memory}))
} finally {
  await request('Playwright.close')
  clearTimeout(timeout)
}
