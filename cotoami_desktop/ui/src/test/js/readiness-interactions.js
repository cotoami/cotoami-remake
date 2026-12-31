import {field} from './input-ports.js'
import {flip,snapshot} from './layout-ports.js'

const frame=()=>new Promise(resolve=>requestAnimationFrame(resolve))
const check=(condition,label)=>{if(!condition)throw Error(label)}
const add=(parent,css='')=>{
  const el=parent.appendChild(document.createElement('div'))
  el.style.cssText=css
  return el
}

// A pending reveal belongs to a single connected visit. Retain one
// position, including the row-relative offset, not a list of old views.
function reveal(view,room,anchor){
  let active=true,token,remaining=10
  function retry(){
    if(!active||!view.isConnected||room!==anchor.room)return
    const row=[...view.children].find(el=>el.dataset.item===anchor.id)
    if(!row){
      if(--remaining)token=requestAnimationFrame(retry)
      return
    }
    const box=view.getBoundingClientRect(),rect=row.getBoundingClientRect()
    view.scrollTop+=rect.top-box.top-anchor.offset
    view.scrollLeft+=Math.max(0,rect.right-box.right)
    active=false
  }
  retry()
  return ()=>{active=false;cancelAnimationFrame(token)}
}

async function run(){
  const focus=document.body.appendChild(document.createElement('input'))
  focus.focus()
  const create=()=>add(document.body,'height:100px;width:120px;overflow:auto')
  const fill=view=>{
    for(let i=0;i<16;i++)add(view,'height:40px;width:400px').dataset.item=String(i)
  }
  const old=create()
  fill(old)
  old.scrollTop=350
  const anchor={room:'A',id:'9',offset:old.children[9].getBoundingClientRect().top-old.getBoundingClientRect().top}
  old.remove()
  const other=create()
  fill(other)
  reveal(other,'B',anchor)
  check(!other.scrollTop&&!other.scrollLeft,'cross-room')
  const stale=create(),cancel=reveal(stale,'A',anchor)
  cancel()
  fill(stale)
  const next=create()
  reveal(next,'A',anchor)
  await frame()
  fill(next)
  await frame()
  check(next.scrollTop===350&&next.scrollLeft===280&&!stale.scrollTop&&document.activeElement===focus,'reopen')
  const result={top:next.scrollTop,offset:anchor.offset,left:next.scrollLeft}
  const editor=add(document.body)
  editor.innerHTML='<textarea></textarea><div class="highlight"></div><div class="numbers"></div><div></div>'
  const messages=[]
  const port=field(editor,s=>messages.push(JSON.parse(s)))
  const input=editor.firstChild
  const key=()=>input.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',ctrlKey:true}))
  port.update({visit:1,text:'ready',revision:0})
  input.dispatchEvent(new CompositionEvent('compositionstart'))
  input.value='readyに'
  key()
  for(let i=0;i<2;i++)input.dispatchEvent(new CompositionEvent('compositionend'))
  key()
  await new Promise(resolve=>setTimeout(resolve,20))
  check(!messages.some(m=>m.type==='submit'),'confirmation')
  key()
  port.dispose()
  key()
  result.submits=messages.filter(m=>m.type==='submit').length
  check(result.submits===1,'settled shortcut')
  const viewport=add(document.body,'height:50px;overflow:auto')
  const preceding=add(viewport,'height:10px')
  const list=add(viewport)
  const a=add(list,'height:30px'),b=add(list,'height:20px')
  a.dataset.item='a'
  b.dataset.item='b'
  const moves=flip(list,viewport)
  const relative=snapshot(list)
  const before=moves.capture(),top=b.getBoundingClientRect().top
  preceding.style.height='70px'
  a.style.height='70px'
  const final=b.getBoundingClientRect().top
  moves.update({flip:1,before})
  result.viewport=final-top
  result.relative=final-list.getBoundingClientRect().top-relative.get('b').y
  result.corrected=moves.retained.get('b').y-before.get('b').y
  check(result.viewport===100&&result.relative===40&&result.corrected===100,'coordinate frames')
  if(b.animate&&!matchMedia('(prefers-reduced-motion: reduce)').matches)
    check(Math.abs(b.getBoundingClientRect().top-top)<1,'full inversion')
  const inFlight=moves.capture()
  list.prepend(b)
  moves.update({flip:2,before:inFlight})
  const invalid=moves.capture()
  a.remove()
  add(list,'height:20px').dataset.item='a'
  moves.update({flip:3,before:invalid,unsupported:true})
  check(!moves.running.size,'invalidated')
  const scrolled=moves.capture()
  viewport.scrollTop=20
  moves.update({flip:4,before:scrolled})
  check(viewport.scrollTop===20&&!moves.running.size,'scroll only')
  moves.dispose()
  moves.update({flip:5,before:scrolled})
  check(!moves.retained&&!moves.running.size,'late delivery')
  return result
}
run().then(x=>document.body.setAttribute('result','events='+JSON.stringify(x)),
  e=>document.body.setAttribute('result',String(e)))
