// Disposable screening sources. Never change the normal linker inputs.
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs'
import {execFileSync} from 'node:child_process'
const variant=process.argv[2]
const dir='target/renderer-copy'
mkdirSync(dir,{recursive:true})
function replace(source,needle,replacement){
  if(source.split(needle).length!==2) throw Error('Check '+needle)
  return source.replace(needle,replacement)
}
const src='src/main/scala/marubinotto/vdom/'
const current=readFileSync(src+'Root.scala','utf8')
let root=['stable','array','stable-fields'].includes(variant) ? current :
  execFileSync('git',['show','f3941592:./'+src+'Root.scala'],{encoding:'utf8'})
let html=readFileSync(src+'html.scala','utf8')
const reverse=`var i = old.size - 1
      while (i >= 0) {
        patch(old(i), items(i))
        i -= 1
      }
      return old`
const paths={
  base:'',
  single:`if (old.size == 1 && items.size == 1 && old.head.node.key == items.head.key &&
        compatible(old.head.node, items.head)) {
      patch(old.head, items.head)
      return old
    }`,
  plain:`val common = math.min(old.size, items.size)
    if (old.forall(_.node.key.isEmpty) && items.forall(_.key.isEmpty) &&
        (0 until common).forall(i => compatible(old(i).node, items(i)))) {
      if (items.size == old.size) {
        ${reverse.replaceAll('\n','\n  ')}
      }
      old.drop(common).foreach(remove)
      var tail = List.empty[Mounted]
      var anchor = end
      var j = items.size - 1
      while (j >= common) {
        val added = mount(parent, items(j), anchor)
        tail = added :: tail
        anchor = added.first
        j -= 1
      }
      while (j >= 0) {
        patch(old(j), items(j))
        j -= 1
      }
      return old.take(common) ++ tail
    }`,
  stable:''
}
if(variant==='array'){
  root=replace(root,'new Array[Mounted](items.size)',`js.Array[Mounted]()
    var slot = 0
    while (slot < items.size) {
      result.push(null)
      slot += 1
    }`)
  root=replace(root,'result.toVector','Vector.tabulate(items.size)(i => result(i))')
} else if(variant==='fields'||variant==='stable-fields'){
  // Retain the public Field constructor and plain function application.
  html=replace(html,'final class Field[A]', 'class Field[A]')
  html=replace(html,'  val key = Field',`  private final class Draft {
    var attrs = Map.empty[String,String]
    var styles = Map.empty[String,String]
    var events = Map.empty[String,dom.Event => Unit]
    def publish = Fields(attrs = attrs, styles = styles, events = events)
  }
  private trait Write extends (Fields => Fields) {
    def write(d: Draft): Unit
  }
  private def common[A](writeValue: (Draft,A) => Unit)(set: (Fields,A) => Fields) =
    new Field[A](set) {
      override def :=(a: A): Mod = new Write {
        def apply(f: Fields) = set(f,a)
        def write(d: Draft) = writeValue(d,a)
      }
    }
  val key = Field`)
  for(const [name,map,type] of [['attr','attrs','String'],['style','styles','String']]){
    html=replace(html,name+'(name: String) = Field['+type+']',
      name+'(name: String): Field['+type+'] = common['+type+']((d,v) => d.'+map+' = d.'+map+'.updated(name,v))')
  }
  html=replace(html,'handler[E <: dom.Event](name: String) = Field[E => Unit]',
    'handler[E <: dom.Event](name: String): Field[E => Unit] = common[E => Unit]((d,v) => d.events = d.events.updated(name,v.asInstanceOf[dom.Event => Unit]))')
  html=replace(html,'= mods.foldLeft(Fields())((f, m) => m(f))',`= {
    if (mods.size >= 2 && mods.forall(_.isInstanceOf[Write])) {
      val draft = new Draft
      mods.foreach(_.asInstanceOf[Write].write(draft))
      draft.publish
    } else mods.foldLeft(Fields())((f, m) => m(f))
  }`)
} else {
  if(!Object.hasOwn(paths,variant)) throw Error(variant)
  const marker='    val keyed ='
  if(paths[variant]) root=replace(root,marker,'    '+paths[variant]+'\n'+marker)
}
writeFileSync(dir+'/Root.scala',root)
writeFileSync(dir+'/VNode.scala',readFileSync(src+'VNode.scala'))
writeFileSync(dir+'/html.scala',html)
