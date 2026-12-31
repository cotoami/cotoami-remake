import {maps} from './map-cases.js'
import {layouts} from './layout-cases.js'
import {inputs} from './input-cases.js'
const check = (ok, detail) => { if (!ok) throw Error(detail) }
const log = []
const stage = name => log.push(name)
const result = text => document.body.setAttribute('result', text)
const frame = () => new Promise(resolve => requestAnimationFrame(resolve))
const byId = id => document.getElementById(id)

async function run(render, hide, drain) {
  stage(innerWidth + 'x' + innerHeight)
  const ordinary = {kind:'ordinary', id:'ordinary'}
  render([ordinary], 'one')
  for (const field of byId('ordinary').children) {
    field.value = '仮'
    render([ordinary], 'one')
    check(field.value === 'abcd', 'controlled resync')
    stage(field.localName + '=' + field.value)
  }
  await inputs({render,drain,check,stage,frame,byId})
  await layouts({render,hide,drain,check,stage,frame,byId})
  await maps({render,hide,check,stage,byId})
}

globalThis.runInteractions = (render, hide, close, drain) => {
  const timeout = setTimeout(() => result('timeout ' + log.join(' ')), 11000)
  run(render, hide, drain).finally(() => {
    clearTimeout(timeout)
    close()
  }).then(() => result('interactions ' + log.join(' ')),
    e => result('failed ' + log.join(' ') + ' ' + e + ' ' + e.stack))
}
