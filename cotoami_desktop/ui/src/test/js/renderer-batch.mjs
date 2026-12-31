// Replace only the warm sampling loop, keeping the original fixture and CSS.
import {readFileSync,writeFileSync} from 'node:fs'
const source=readFileSync('src/test/js/timeline-run.js','utf8')
const start=source.indexOf("        const ops = ['select'")
const end=source.indexOf("        port.show('select',false)",start)
if(start<0||end<=start) throw Error('Stale warm loop')
writeFileSync('target/renderer-batch.js',source.slice(0,start)+`
        for(const op of ['select','edit','same','swap','theme']){
          for(let i=-warm;i<trials;i++){
            const start=performance.now()
            for(let j=0;j<10;j++){
              port.show(op,true)
              port.show(op==='select'?'clear':'base',true)
            }
            const end=performance.now()
            check(q('article')===first && !q('article.selected') &&
              first.querySelector('.body').textContent.includes('Post 0'),'batch reset')
            out.push([lane,op,i,start,start,end])
            await tick()
          }
        }
`+source.slice(end))
