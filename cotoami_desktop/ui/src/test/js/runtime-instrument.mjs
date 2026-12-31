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
const run='private def run(cmd: Cmd[Msg]): IO[Unit] = IO.defer {'
replace(run,run+'\n    js.Dynamic.global.runtimeMark("schedule")')
mkdirSync('target/runtime',{recursive:true})
writeFileSync('target/runtime/Runtime.scala',source)
