// Only the disposable cost WebView gets patched prototypes. Time writes
// individually, including detached construction, excluding style/layout reads.
;(()=>{
  const wrap=fn=>function(...args){
    window.cost?.('+domWrite')
    try{return Reflect.apply(fn,this,args)}
    finally{window.cost?.('-domWrite')}
  }
  for(const [proto,names] of [
    [Node.prototype,['insertBefore','removeChild']],
    [Element.prototype,['setAttribute','removeAttribute']],
    [CSSStyleDeclaration.prototype,['setProperty','removeProperty']],
    [Document.prototype,['createElement','createTextNode','createComment']]
  ])for(const name of names)proto[name]=wrap(proto[name])
  for(const [proto,name] of [[Node.prototype,'nodeValue'],[HTMLInputElement.prototype,'checked'],[HTMLInputElement.prototype,'value']]){
    const d=Object.getOwnPropertyDescriptor(proto,name)
    Object.defineProperty(proto,name,{...d,set:wrap(d.set)})
  }
})()
