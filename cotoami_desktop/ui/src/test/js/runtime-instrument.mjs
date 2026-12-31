// As in timeline-profile, fail if a hook is missing or ambiguous.
import {mkdirSync, readFileSync, writeFileSync} from 'node:fs'
let source=readFileSync('src/main/scala/marubinotto/fui/Runtime.scala','utf8')
function replace(needle, next) {
  if(source.split(needle).length!==2) throw Error('Check runtime hook '+needle)
  source=source.replace(needle,next)
}
replace('_._2.offer(item)', 'pair => { js.Dynamic.global.runtimeMark("offer"); pair._2.offer(item) }')
replace('queue.take.flatMap { item =>','queue.take.flatMap { item =>\n      js.Dynamic.global.runtimeMark("take")')
replace('work.run()', 'work.run()\n            js.Dynamic.global.runtimeMark("local")')
const run='def run(cmd: Cmd[Msg]): IO[Unit] = IO.defer {'
replace(run,run+'\n    js.Dynamic.global.runtimeMark("schedule")')
mkdirSync('target/runtime',{recursive:true})
writeFileSync('target/runtime/Runtime.scala',source)
if(process.env.LOAD_TRACE){
  replace('private type Item[A]',`private object Trace {
  val ids = MutableMap.empty[Local.Work,String]
  def mark[A](stage: String, item: Either[A,Local.Work]): Unit = {
    val id = item.fold(_.toString, work => ids(work))
    js.Dynamic.global.runtimeMark(stage,id)
  }
}

private type Item[A]`)
  replace('work => submit(Right(work))',`work => {
    Trace.ids(work) = js.Dynamic.global.localId().toString
    submit(Right(work))
  }`)
  replace('js.Dynamic.global.runtimeMark("offer"); pair._2.offer(item)',
    'Trace.mark("offer",item); pair._2.offer(item).map(_ => Trace.mark("accepted",item))')
  replace('js.Dynamic.global.runtimeMark("take")','Trace.mark("take",item)')
  replace('def close(): Unit = destination = None',
    'def close(): Unit = { if (active) js.Dynamic.global.runtimeMark("closed"); Trace.ids.clear(); destination = None }')
  writeFileSync('target/runtime/Runtime.scala',source)
}
