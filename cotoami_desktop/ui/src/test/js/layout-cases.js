import {masonry,flip} from './layout-ports.js'

export async function layouts({render,hide,drain,check,stage,frame,byId}) {
  const style = document.createElement('style')
  style.textContent = `
    #grid,#other {position:relative;width:0;line-height:20px}
    #other {width:100px}
    #grid>div,#other>div {position:absolute;overflow-wrap:anywhere}
    #grid img {display:block}
    #moves {width:300px;line-height:20px;overflow-wrap:anywhere}
    #moves>div {min-height:20px}
    #moves img {display:block}
    #other:has(> div:nth-child(2)) + #moves {max-width:90px}
  `
  document.head.append(style)
  const errors = []
  const error = e => errors.push(e.message)
  window.addEventListener('error',error)
  const widget = (id,make,items=[]) => {
    const p = {kind:id,id,items,content:'',color:true,bare:false,gutter:10,
      create(el) { return p.port = make(el) }}
    return p
  }
  const grid = widget('grid',masonry)
  const other = widget('other',masonry,['a'])
  const moves = widget('moves',el=>flip(el,el.parentElement),['a','b','f'])
  const local = {kind:'local',id:'outside'}
  const paint = () => render([local,grid,other,moves],'one')
  try {
    stage('grid')
    paint()
    const g = byId('grid'), m = byId('moves')
    const {stats,notify} = grid.port
    let frames = 0
    async function settle() {
      let quiet = 0
      for (let i=0;i<12;i++) {
        const before = JSON.stringify(stats)
        await frame()
        frames++
        check(!errors.length,errors.join())
        quiet = before === JSON.stringify(stats) ? quiet+1 : 0
        if (quiet === 3) return
      }
      throw Error('layout loop '+JSON.stringify(stats))
    }
    function verify(expected,height) {
      const r = g.getBoundingClientRect()
      check(Math.abs(r.height-height)<.1,'extent '+r.height+' vs '+height)
      const actual = Array.from(g.children,el => el.getBoundingClientRect())
      actual.forEach(({x,y,width},i) => {
        const [left,top,w] = expected[i]
        check(Math.max(Math.abs(x-r.x-left),Math.abs(y-r.y-top),Math.abs(width-w))<.1,
          'position '+i+' '+[x-r.x,y-r.y,width]+' vs '+expected[i])
      })
    }
    g.style.width = '209.75px'
    await settle()
    verify([],0)
    grid.items = ['a','c','b']
    paint()
    verify([[0,0,209.75],[0,26,209.75],[0,52,209.75]],77)
    const first = g.firstChild
    g.style.width = '210.5px'
    await settle()
    verify([[0,0,100.25],[110.25,0,100.25],[0,26,100.25]],51)
    grid.color = false
    grid.content = '!'
    paint()
    check(!first.style.color && first.style.width === '100.25px','style ownership')
    g.querySelector('button').click()
    drain()
    verify([[0,0,100.25],[110.25,0,100.25],[0,26,100.25]],91)
    grid.items = ['i','c','a','b']
    grid.gutter = 8
    paint()
    check(g.children[2] === first,'keyed reorder')
    const img = g.querySelector('img')
    img.src = 'data:image/svg+xml,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="60" height="44"><rect width="60" height="44"/></svg>')
    await img.decode()
    await settle()
    verify([[0,0,101.25],[109.25,0,101.25],[109.25,26,101.25],[0,50,101.25]],115)
    grid.items = ['a','b']
    paint()
    await settle()
    verify([[0,0,101.25],[109.25,0,101.25]],65)
    const writes = stats.writes
    paint()
    await settle()
    check(writes === stats.writes && stats.notifications>0,'repeat')
    stage('frames='+frames+' '+JSON.stringify(stats))
    grid.bare = true
    paint()
    const before = JSON.stringify(stats)
    notify()
    check(before === JSON.stringify(stats) && !first.style.width && !g.style.height &&
      byId('other').style.height === '20px','release')
    stage('flip')
    const input = m.querySelector('input')
    input.value = 'abcd'
    input.focus()
    input.setSelectionRange(1,3)
    const pos = () => moves.port.capture().get('f').y
    const stale = () => pos()-moves.port.retained.get('f').y
    const animate = !matchMedia('(prefers-reduced-motion: reduce)').matches && !!m.animate
    function change(items) {
      const before = moves.port.capture()
      moves.before = before
      moves.items = items
      moves.flip = (moves.flip ?? 0)+1
      try { paint() } finally { moves.before = undefined }
      if (animate && !moves.reduced && !moves.unsupported)
        check(Math.abs(pos()-before.get('f').y)<1,'first position '+pos())
    }
    const initial = pos()
    m.querySelector('button').click()
    drain()
    stage('localDelta='+(pos()-initial))
    check(pos()-initial === 40,'local expansion')
    byId('outside').querySelector('button').click()
    drain()
    check(pos()-initial === 80,'preceding sibling expansion')
    change(['x','a','b','f'])
    const running = moves.port.running
    if (animate) {
      check(running.size === 3,'retained animations')
      await Promise.all([...running].map(a=>a.ready))
      for (const a of running) a.currentTime = 100
      stage('flight='+stale().toFixed(2))
      check(stale()<0 && stale()>-20,'displacement')
    }
    change(['z','x','a','b','f'])
    change(['b','a','f','x'])
    change(['b','a2','f'])
    check(![...running].some(a=>a.effect.target.dataset.item==='a'),'same id replacement')
    check(document.activeElement === input && input.selectionStart===1 && input.selectionEnd===3,'flip focus')
    await Promise.all([...running].map(a=>a.finished))
    await frame()
    check(!running.size,'finish')
    moves.content = 'word '.repeat(20)
    paint()
    const wide = pos()
    m.style.width = '130px'
    stage('wrapDelta='+(pos()-wide))
    check(pos()>wide && !running.size,'same key wrap')
    // An earlier sibling changes this list's wrapping before its own patch.
    other.items = ['a','c']
    const pre = pos()
    change(moves.items)
    const siblingDelta = moves.port.retained.get('f').y-pre
    check(siblingDelta>0,'earlier sibling')
    stage('siblingDelta='+siblingDelta)
    moves.reduced = true
    change(['i',...moves.items])
    const image = m.querySelector('img')
    image.src = img.src
    await image.decode()
    stage('imageDelta='+stale())
    check(stale()>0,'intrinsic image size')
    const article = m.parentNode
    article.style.cssText = 'height:90px;overflow:auto'
    const relative = pos()
    article.scrollTop = 50
    check(article.scrollTop && pos() === relative,'scroll')
    moves.reduced = true
    change(['z','b','a2','f'])
    check(!running.size,'reduced')
    moves.reduced = false
    moves.unsupported = true
    change(['b','a2','f'])
    check(!running.size,'unsupported')
    moves.unsupported = false
    change(['z','b','a2','f'])
    await frame()
    check(!errors.length,errors.join())
    hide()
    check(!running.size,'cancel on removal')
  } finally {
    window.removeEventListener('error',error)
    style.remove()
  }
}
