import {Map as GeographicMap, getWorkerUrl, setWorkerUrl} from 'maplibre-gl'
import worker from '../../../target/interaction-worker.txt'

// Track resources independently of the session's current attempt.
function factory(check) {
  const live = {maps:0,markers:0,popups:0,listeners:0,timers:0}
  const attempts = []
  function create(node,success,fail) {
    const log = []
    let markers = 0, popup = false, timer, listening = false
    function close() {
      if (timer) { clearTimeout(timer); timer = undefined; live.timers-- }
      if (popup) { live.popups--; popup = false }
    }
    const attempt = {node,log,fail,create() {
      live.maps++
      node.append(document.createElement('canvas'))
      success({
        listen(ready,failed,event) {
          Object.assign(attempt,{ready,failed,event})
          listening = true
          live.listeners++
        },
        perform(op,value) {
          log.push(op+'='+value)
          if (op === 'markers') {
            live.markers -= markers
            markers = value ? value.split(',').length : 0
            live.markers += markers
          }
          if (op === 'focus' && value) {
            close()
            live.popups++
            popup = true
            live.timers++
            timer = setTimeout(close,1000)
          }
          if (op === 'close') close()
        },
        remove() {
          check(!log.includes('remove'),'double remove')
          log.push('remove')
          close()
          live.maps--
          live.markers -= markers
          if (listening) live.listeners--
          node.replaceChildren()
        }
      })
    }}
    attempts.push(attempt)
  }
  return {live,attempts,create}
}

async function library({render,hide,stage,check},props) {
  const gl = document.createElement('canvas').getContext('webgl2')
  stage('webgl2='+!!gl)
  if (!gl) return
  const url = URL.createObjectURL(new Blob([worker],{type:'text/javascript'}))
  const previous = getWorkerUrl()
  setWorkerUrl(url)
  let removed = 0
  try {
    await new Promise((resolve,reject) => {
      globalThis.createProbeMap = (node,created) => {
        node.style.cssText = 'position:relative;width:320px;height:180px'
        const map = new GeographicMap({container:node,style:{version:8,sources:{},layers:[]},
          attributionControl:false,interactive:false})
        created({
          listen(ready,fail) {
            map.once('load',ready)
            map.on('error',e => { fail(); reject(e.error) })
          },
          perform(op,value) {
            if (op === 'camera') {
              const [lng,lat,zoom] = value.split(',').map(Number)
              map.jumpTo({center:[lng,lat],zoom})
              resolve(map)
            }
          },
          remove() { map.remove(); removed++ }
        })
      }
      render([props],'real')
    }).then(map => {
      check(map.getZoom()===4 && map.getCanvas().clientWidth===320,'real camera')
      stage('maplibre=loaded')
    })
  } finally {
    hide()
    setWorkerUrl(previous)
    URL.revokeObjectURL(url)
  }
  check(removed===1,'library cleanup')
}

export async function maps(ctx) {
  const {render,hide,stage,check,byId} = ctx
  const {live,attempts,create} = factory(check)
  const offered = []
  const initial = {kind:'map',id:'map',hostKey:'one',generation:1,camera:'A',bounds:'B',
    markers:'m',focus:'m',cameraId:0,fit:0,refresh:0,markerId:0,close:0,
    receive:s=>offered.push('old:'+s)}
  let p = initial
  const paint = (changes={},key='one') => {
    p = {...p,...changes}
    render([p],key)
    return attempts.at(-1)
  }
  function empty() {
    check(Object.values(live).every(n=>n===0) &&
      attempts.every(a=>!a.node.isConnected && !a.node.childElementCount),'leak '+JSON.stringify(live))
  }
  stage('maps')
  try {
    globalThis.createProbeMap = create
    const late = paint()
    const current = paint({generation:2})
    current.create()
    paint({camera:'C',markers:'n,o',focus:'o',cameraId:1,fit:1,markerId:1})
    current.ready()
    check(current.log.join() === 'fit=B,markers=n,o,focus=o','latest '+current.log)
    late.create()
    late.fail()
    check(late.log.join()==='remove' && byId('map').contains(current.node),'late removal')
    paint({receive:s=>offered.push('new:'+s)})
    current.event('click')
    paint({camera:'manual'})
    check(current.log.length===3,'pan overwritten')
    paint({cameraId:2,markerId:2,close:1})
    check(current.log.slice(3).join()==='camera=manual,update=n,o,close=','commands')
    paint({refresh:1})
    check(current.log.at(-1)==='markers=n,o','refresh')
    const setup = paint({hostKey:'two',close:0,fit:0})
    setup.create()
    const failed = paint({generation:3})
    setup.ready()
    failed.fail()
    check(paint()===failed,'implicit retry')
    const retry = paint({generation:4})
    retry.create()
    retry.failed()
    const visible = paint({generation:5})
    visible.create()
    visible.ready()
    check(live.timers===1,'popup')
    const replaced = paint({},'changed')
    visible.event('dead')
    hide()
    replaced.create()
    check(offered.join()==='new:click,new:failed,new:failed','offers '+offered)
    empty()
    render([initial,{...initial,id:'second'}],'changed')
    for (const a of attempts.slice(-2)) { a.create(); a.ready() }
    check(live.maps===2 && live.markers===2 && live.popups===2,'two maps')
    hide()
    hide()
    empty()
    stage('attempts='+attempts.length+' '+JSON.stringify(live))
    await library(ctx,{...initial,camera:'139,35,4'})
  } finally {
    hide()
    delete globalThis.createProbeMap
  }
}
