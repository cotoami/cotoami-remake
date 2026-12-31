// Copy only validated fixture traces and reports, never compiler logs.
import {mkdirSync,readdirSync,readFileSync,writeFileSync} from 'node:fs'
import {gunzipSync,gzipSync} from 'node:zlib'
import assert from 'node:assert/strict'
const [src,dest]=process.argv.slice(2)
mkdirSync(dest)
function copy(path,sub=''){
  for(const file of readdirSync(path,{withFileTypes:true})){
    const name=file.name, input=path+'/'+name, output=dest+'/'+sub+name
    if(file.isDirectory()){
      if(['raw','sets','experiment','control'].includes(name)){
        mkdirSync(output)
        copy(input,sub+name+'/')
      }
    }else if(/\.(log(\.gz)?|csv|txt)$/.test(name)){
      const bytes=readFileSync(input)
      const text=(name.endsWith('.gz')?gunzipSync(bytes):bytes).toString()
      assert(!/\/Users\/|\/private\/|@example|sqlite|file:\/\//i.test(text),name)
      if(name.includes('.log')){
        assert(text.split('\n').every(l=>!l||l.startsWith('WebKit ')||l.startsWith('events=')))
        JSON.parse(text.split('events=')[1])
      }
      writeFileSync(output+(name.endsWith('.log')?'.gz':''),name.endsWith('.log')?gzipSync(bytes):bytes,{flag:'wx'})
    }
  }
}
copy(src)
