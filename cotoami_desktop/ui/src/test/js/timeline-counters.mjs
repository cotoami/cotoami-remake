// Only used by the disposable readiness-check build. Fail closed if the
// fullLinkJS output changes. No production source or linker settings change.
export function profileTimeline(source, id, census = false) {
  const classes = {
    'cotoami.-Model.js': 'Model',
    'cotoami.repository.-Root.js': 'Repository',
    'cotoami.subparts.-Timeline-Article.js': 'Article',
    'cotoami.subparts.-Timeline-Body.js': 'Body'
  }
  const name = id.split('/').pop()
  if (!id.includes('cotoami-opt/')) return
  // Count emitted constructor calls, including super calls. This does not
  // assign byte sizes to objects or cover inlined allocations.
  let counted
  if (census) {
    counted = source.replace(/^function (\$c_[\w$]+)\([^\n]*\) \{$/gm, (line, cls) => {
      const family = cls.startsWith("$c_Lcotoami_") ? "app" :
        cls.startsWith("$c_Lmarubinotto_") ? "ui" : "library"
      return line + '\n globalThis.timelineTrace?.constructed?.("' + family + '", "' + cls + '");'
    })
    source = counted
  }
  if (Object.hasOwn(classes, name)) {
    const start = /^function \$c_Lcotoami_\w+\([^\n]*\) \{$/gm
    if (source.match(start)?.length !== 1) throw Error("constructor changed " + name)
    return source.replace(start, '$&\n globalThis.timelineTrace?.allocate("' + classes[name] + '", this);')
  }
  if (name !== 'cotoami.subparts.-Timeline-View.js') return counted
  const signature = '(function(posts, waiting, loading, options, day, context, dispatch) {'
  const at = source.indexOf(signature)
  const end = source.indexOf('\n});', at)
  if (at < 0 || end < 0) throw Error("posts method changed")
  // Time the complete input pass. This includes group and row descriptors.
  return source.slice(0, at + signature.length) +
    '\n const beforePosts = performance.now();try {' +
    source.slice(at + signature.length, end) +
    '} finally {globalThis.timelineTrace?.pass(performance.now()-beforePosts)}' + source.slice(end)
}
