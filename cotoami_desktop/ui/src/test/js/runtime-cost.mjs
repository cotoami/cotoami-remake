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
    ['if (n.parentNode != null) n.parentNode.removeChild(n)','drop',false,true],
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
    const code=count?(name==='body'?needle+'\n    '+hit:
      ['scratch','create','match','patch','row'].includes(name)?hit+'\n    '+needle:
      '{ '+hit+'; '+needle+' }'):
      '{ '+mark+'("+'+name+'"); val measured = '+needle+'; '+mark+'("-'+name+'"); measured }'
    s=s.replaceAll(needle,code)
  }
  s=s.replaceAll('\n      { scala.scalajs','\n      ;{ scala.scalajs').replaceAll('\n            { scala.scalajs','\n            ;{ scala.scalajs').replaceAll('\n    { scala.scalajs','\n    ;{ scala.scalajs')
  s=s.replace('val measured = current = reconcile(host, current, Vector(node), null);','current = reconcile(host, current, Vector(node), null); val measured = ();')
  writeFileSync(dir+file.split('/').at(-1)+'.scala',s)
}
