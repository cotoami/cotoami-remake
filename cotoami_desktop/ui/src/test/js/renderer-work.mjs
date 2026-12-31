import {readFileSync} from 'node:fs'
import {deepStrictEqual,strictEqual} from 'node:assert'
import {gunzipSync} from 'node:zlib'

function read(file){
  const bytes=readFileSync(file)
  const line=(file.endsWith('.gz')?gunzipSync(bytes):bytes).toString()
    .split('\n').find(s=>s.startsWith('events='))
  if(!line) throw Error('Failed run: '+file)
  const [meta,...rows]=JSON.parse(line.slice(7))
  strictEqual(meta[0],'profile')
  strictEqual(meta[1],200)
  strictEqual(meta[5],true)
  return rows.filter(row=>row[1]!=='visible')
}
const rows=read(process.argv[2])
const work=op=>rows.find(([lane,name])=>lane==='direct-nested' && name===op)[9]
strictEqual(work('same').patch,401)
strictEqual(work('same').scratch??0,0,'equal submission should need no matching scratch')
strictEqual(work('select').scratch,199)
strictEqual(work('edit').scratch,1)
strictEqual(work('reverse').move,199)

if(process.argv[3]){
  // Scratch counters describe only calls that reach the general algorithm.
  function observable([lane,op,,,,,articles,parses,mutations,counts]){
    const entries=Object.entries(counts).filter(([k])=>
      !['keyed','positional','candidate','scratch'].includes(k) &&
      !k.startsWith('list:') && !k.startsWith('prefix:'))
    return [lane,op,articles,parses,mutations,Object.fromEntries(entries)]
  }
  strictEqual(rows.length,180)
  deepStrictEqual(rows.map(observable),read(process.argv[3]).map(observable))
}
