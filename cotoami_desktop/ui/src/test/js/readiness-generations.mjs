// Add an unrelated changing repository set without changing the row predicates.
// Run after readiness-copy, in a separate test process.
import {readFileSync,writeFileSync} from 'node:fs'
const path='target/readiness-src/GenerationSpec.scala'
const original=readFileSync(path,'utf8')
const source=original.replace('f = f.copy(model = f.model.copy(repo = r.copy(cotos = next)))',
  `val unrelated = scala.collection.immutable.HashSet(post(100 + history.size).id)
            f = f.copy(model = f.model.copy(repo = r.copy(cotos = next, graphLoaded = unrelated)))`)
  .replace('next.map, sentinel)', 'next.map, sentinel, unrelated)')
  .replace('Vector.fill(3)(n)', 'Vector(n,n,n,if (lane == "explicit") 0 else if (lane == "outer") 1 else 20)')
  .replace('Vector.fill(3)(20', 'Vector.fill(4)(20')
  .replace('Vector(0,0,0)', 'Vector(0,0,0,0)')
  .replace('model/map/sentinel','model/map/sentinel/graphLoaded')
if(!source.includes('graphLoaded = unrelated'))throw Error('generation hook')
writeFileSync(path,source)
