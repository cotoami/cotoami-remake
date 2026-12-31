// Disposable source copies only. Time disjoint top-level passes and nested
// intervals within reconcile. Count traversal in a separate run.
import {readFileSync,writeFileSync} from 'node:fs'
const dir='target/runtime/'
const mark='scala.scalajs.js.Dynamic.global.cost'
for(const [file,hooks] of Object.entries({
  'main/scala/marubinotto/vdom/Root':[
    ['current = reconcile(host, current, Vector(node), null)', 'reconcile'],
    ['current.foreach(resolve(_, None))','parts',true],
    ['current.foreach(finish)','finish'],
    ['memo.build()','deferred'],
    ['m.node.asInstanceOf[Memo.Boundary[?]].accepts(memo)','predicate'],
    ['live.update(binding)','notify',false,true],
    ['live.mount(binding)','notify',false,true],
    ['m.first.nodeValue = s','text',false,true],
    ['parent.insertBefore(cursor, before)','move',false,true],
    ['val keyed =','scratch',false,true],
    ['val el = doc.createElement(tag)','create',false,true],
    ['n.parentNode.removeChild(n)','drop',false,true],
    ['if (old.isEmpty && items.isEmpty)','match',false,true],
    ['node match {\n      case memo: Memo.Boundary[?] =>\n        // Compare','patch',false,true],
  ],
  'test/scala/cotoami/subparts/TimelineSlice':[
    ['if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.article()','row',false,true],
    ['def body(row: SectionTimeline.Row): VNode = {','body',false,true]
  ]
})){
  let s=readFileSync('src/'+file+'.scala','utf8')
  for(const [needle,name,many,count] of hooks){
    if(!s.includes(needle)||(!many&&s.split(needle).length!==2))throw Error(name)
    const hit=mark+'("'+name+'")'
    const indent=s.slice(s.lastIndexOf('\n',s.indexOf(needle))+1,s.indexOf(needle))
    const code=count?(name==='body'?needle+'\n    '+hit:
      ['scratch','create','match','patch','row'].includes(name)?hit+'\n'+indent+needle:
      'counted("'+name+'")('+needle+')'):
      'timed("'+name+'")('+needle+')'
    s=s.replaceAll(needle,code)
  }
  if(file.endsWith('/Root')){
    s=s.replace('private val doc =',`private inline def counted[A](name: String)(inline f: A): A = {
    ${mark}(name)
    f
  }
  private inline def timed[A](inline name: String)(inline f: A): A = {
    ${mark}("+" + name)
    val result = f
    ${mark}("-" + name)
    result
  }
  private val doc =`)
    s=s.replace('timed("reconcile")(current = reconcile(host, current, Vector(node), null))',
      'current = timed("reconcile")(reconcile(host, current, Vector(node), null))')
    s=s.replace('accepts(memo))) return','accepts(memo))) { '+mark+'("hit"); return }')
  }
  writeFileSync(dir+file.split('/').at(-1)+'.scala',s)
}
