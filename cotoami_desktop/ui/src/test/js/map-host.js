import {Map as GeoMap, Popup, setWorkerUrl} from 'maplibre-gl'
import worker from '../../../target/interaction-worker.txt'

document.body.innerHTML = '<style>.geomap{width:320px;height:180px;position:relative}</style><div id="app"></div>'
const url = URL.createObjectURL(new Blob([worker], {type:'text/javascript'}))
setWorkerUrl(url)
let ready = 0, removed = 0, clicks = 0, popups = 0
window.mapReady = () => ready++
window.mapClicked = () => clicks++
const remove = GeoMap.prototype.remove, add = Popup.prototype.addTo
GeoMap.prototype.remove = function() { removed++; return remove.call(this) }
Popup.prototype.addTo = function(map) { popups++; return add.call(this,map) }
const wait = ms => new Promise(resolve => setTimeout(resolve,ms))
const check = (ok,what) => { if (!ok) throw Error(what) }
async function until(test) {
  for (let i=0;i<150;i++) {
    if (test()) return
    await wait(15)
  }
  throw Error('timeout '+[ready,removed,clicks,popups])
}
async function run() {
  await import('../../../target/map-probe/main.js')
  for (const virtual of [false,true]) {
    for (const version of [1,2]) {
      const count = ready + 1
      window.showMap(virtual,version)
      await until(() => ready === count)
      const marker = document.querySelector('.low .marker-root.focused-marker')
      check(marker && document.querySelectorAll('canvas').length === 1,'marker/canvas')
      marker.click()
      marker.dispatchEvent(new MouseEvent('mouseenter'))
      if (version === 1) await wait(260)
      else {
        window.hideMap()
        await until(() => removed === count)
        marker.click()
        marker.dispatchEvent(new MouseEvent('mouseenter'))
        await wait(260)
        check(!document.querySelector('canvas') && clicks === count && popups === count/2,'late events')
      }
    }
  }
  return 'events='+JSON.stringify({ready,removed,clicks,popups})
}
run().catch(String).then(result => {
  URL.revokeObjectURL(url)
  document.body.setAttribute('result',result)
})
