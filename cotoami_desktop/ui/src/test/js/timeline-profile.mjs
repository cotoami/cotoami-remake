// Counter build only. Fail on a stale insertion point rather than report zeros.
import {mkdirSync,readFileSync,writeFileSync} from 'node:fs'
const dir='target/timeline-profile'
mkdirSync(dir,{recursive:true})
function instrument(path, hooks){
  let source=readFileSync('src/'+path+'.scala','utf8')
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
