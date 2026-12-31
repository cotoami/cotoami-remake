import {maps} from './map-cases.js'
import {layouts} from './layout-cases.js'
import {inputs,watch} from './input-cases.js'
const check = (ok, detail) => { if (!ok) throw Error(detail) }
const log = []
const stage = name => log.push(name)
const result = text => {
  if (!document.body.hasAttribute('result')) document.body.setAttribute('result', text)
}
const frame = () => new Promise(resolve => requestAnimationFrame(resolve))
const byId = id => document.getElementById(id)

async function run(render, hide, drain, transform) {
  stage(innerWidth + 'x' + innerHeight)
  const ordinary = {kind:'ordinary', id:'ordinary'}
  render([ordinary], 'one')
  for (const field of byId('ordinary').children) {
    field.value = '仮'
    const writes = watch(field)
    render([ordinary], 'one')
    check(field.value === 'abcd' && writes.join()==='abcd', 'controlled resync')
    stage(field.localName + '=' + field.value)
  }
  await inputs({transform,render,drain,check,stage,frame,byId})
  await layouts({render,hide,drain,check,stage,frame,byId})
  await maps({render,hide,check,stage,byId})
}

globalThis.runInteractions = (render, hide, close, drain, transform) => {
  const timeout = setTimeout(() => result('timeout ' + log.join(' ')), 11000)
  run(render, hide, drain, transform).finally(() => {
    clearTimeout(timeout)
    delete globalThis.runInteractions
    close()
  }).then(() => result('interactions ' + log.join(' ')),
    e => result('failed ' + log.join(' ') + ' ' + e + ' ' + e.stack))
}
