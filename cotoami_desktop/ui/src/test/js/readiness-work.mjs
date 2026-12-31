import {readFileSync,writeFileSync} from 'node:fs'
const file='target/readiness-src/TimelineSlice.scala'
let s=readFileSync(file,'utf8')
for(const [needle,key] of [
  ['frame.rows','resolve'],['ArticleInput.resolve(row)','input'],
  ['TimelineProjection.project(row)','project'],['_.sameContent(_)','bodyEqual'],
  ['_.reusable(_)','rowEqual'],['TimelineProjection.equal','projectEqual'],
  ['(ArticleInput.sameBody)','explicitBodyEqual'],['(ArticleInput.same)','explicitEqual']
]){
  if(!s.includes(needle)) throw Error(needle)
  const expr=key.endsWith('Equal')?'(a,b) => timed("'+key+'")('+
    (needle.startsWith('(ArticleInput')?'('+needle+'(a,b))':needle==='TimelineProjection.equal'?needle+'(a,b)':needle==='_ == _'?'a == b':needle.replace('_','a').replace('_','b'))+')':
    'timed("'+key+'")('+needle+')'
  s=s.replaceAll(needle,needle.startsWith('(ArticleInput')?'('+expr+')':expr)
}
for(const [fn,key] of [['view','shell'],['shell','shell'],['body','body'],['compactBody','body']]){
  const start=s.indexOf('private def '+fn+'(')
  if(start<0)throw Error(fn)
  const i=s.indexOf('= {', start)
  s=s.slice(0,i)+'= timed("'+key+'") '+s.slice(i+2)
}
s=s.replace('  val queue =',`  private inline def timed[A](inline name: String)(inline f: A): A = {
    scala.scalajs.js.Dynamic.global.cost("+" + name)
    val result = f
    scala.scalajs.js.Dynamic.global.cost("-" + name)
    result
  }
  val queue =`)
writeFileSync(file,s)
