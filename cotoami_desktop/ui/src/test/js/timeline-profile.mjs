// Counter build only. Fail on a stale insertion point rather than report zeros.
import {mkdirSync,readFileSync,writeFileSync} from 'node:fs'
const dir='target/timeline-profile'
mkdirSync(dir,{recursive:true})
function instrument(path, hooks){
  let source=readFileSync(path.endsWith('/Root') && process.argv[2] ? process.argv[2] : 'src/'+path+'.scala','utf8')
  for(const [name,needle] of Object.entries(hooks)){
    if(source.split(needle).length!==2) throw Error('Check '+path+' '+name)
    const indent=source.split(needle)[1].match(/^\n( *)/)[1]
    source=source.replace(needle,needle+'\n'+indent+'scala.scalajs.js.Dynamic.global.timelineCount("'+name+'")')
  }
  writeFileSync(dir+'/'+path.split('/').pop()+'.scala',source)
}
instrument('main/scala/marubinotto/vdom/Root',{
  candidate:'items.indices.foreach { i =>',
  render:'def render(node: VNode): Unit = commit {',
  patch:'def patch(m: Mounted, node: VNode): Unit = {',
  mount:'def mount(parent: dom.Node, node: VNode, before: dom.Node): Mounted = {',
  resolve:'def resolve(m: Mounted, outer: Option[Controller.Parts]): Unit = {',
  finish:'def finish(m: Mounted): Unit = {',
  ancestor:'def refresh(m: Mounted): Boolean = {'
})
instrument('main/scala/cotoami/subparts/SectionTimeline',{
  rowCheck:'def reusable(next: Row): Boolean = {',
  contentCheck:'def sameContent(next: Row): Boolean = {',
  reactBody:'FunctionalComponent.memo[Row](_.sameContent(_)) { row =>'
})
instrument('test/scala/cotoami/subparts/TimelineSlice',{
  resolved:'resolved.map { row =>',
  body:'def body(row: SectionTimeline.Row): VNode = {',
  lookup:'(build: => VNode): VNode = {'
})

// Count source operations only in the disposable profile sources.
function expand(file, edits) {
  let source=readFileSync(file,'utf8')
  for(const [needle,replacement] of edits){
    if(source.split(needle).length!==2) throw Error('Stale hook '+needle)
    source=source.replace(needle,replacement)
  }
  writeFileSync(dir+'/'+file.split('/').pop(),source)
}
const count='scala.scalajs.js.Dynamic.global.timelineCount'
expand(dir+'/Root.scala',[
  ['val keyed =',`var matchedPrefix = 0
    while (matchedPrefix < old.size && matchedPrefix < items.size &&
        old(matchedPrefix).node.key == items(matchedPrefix).key && compatible(old(matchedPrefix).node, items(matchedPrefix)))
      matchedPrefix += 1
    val stable = matchedPrefix == old.size && matchedPrefix == items.size
    val plain = old.forall(_.node.key.isEmpty) && items.forall(_.key.isEmpty)
    ${count}("scratch")
    ${count}("prefix:" + matchedPrefix)
    ${count}("list:" + old.size + "/" + items.size + "/" + stable + "/" + plain)
    val keyed =`],
  ['keep(j) = true',`${count}(if (node.key.isDefined) "keyed" else "positional")
        keep(j) = true`],
  ['val stop = m.last.nextSibling',`${count}("move")
          val stop = m.last.nextSibling`],
  ['if (next.controller.isDefined)',`${count}("fields:" + next.attrs.size + "/" + next.styles.size + "/" + next.events.size)
    if (next.controller.isDefined)`],
  ['el.setAttribute(name, v)',`{ ${count}("attribute"); el.setAttribute(name, v) }`],
  ['b.callback = callback',`{ ${count}("refresh"); b.callback = callback }`],
  ['el.addEventListener(name, b.listener)',`{ ${count}("listen"); el.addEventListener(name, b.listener) }`],
  ['control.value = v',`{ ${count}("value"); control.value = v }`],
  ['control.checked = v',`{ ${count}("checked"); control.checked = v }`]
])
expand('src/main/scala/marubinotto/vdom/VNode.scala',[
  ['mods.foldLeft(Fields())((f, m) => m(f))',`{
    ${count}("mods:" + mods.size)
    mods.foldLeft(Fields())((f, m) => m(f))
  }`],
  ['case scalar => out',`case scalar => ${count}("scalar"); out`],
  ['out.result()',`${count}("children:" + items.size)
    out.result()`]
])
