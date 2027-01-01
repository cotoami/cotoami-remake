// Build-only adaptation of the dedicated driver. Keep its identifier,
// fresh-session and fixture checks. Exercise the two known regressions.
import {build} from 'vite'
await build({
  build:{outDir:process.argv[2]},
  plugins:[{
    name:'readiness-check',
    enforce:'pre',
    transform(source,id){
      if(!id.endsWith('/src/test/js/webview-checks.js'))return
      const start=source.indexOf('    const tests = batch.startsWith')
      const end=source.indexOf('    for (const [name, test]',start)
      if(start<0||end<start)throw Error('check driver changed')
      const timeline = process.env.COTOAMI_CHECK_TIMELINE
      const checks = timeline === 'repeat'
        ? 'restore, scroll, interrupt, menu, selections: () => selectionSets(20), repostVisits, selectionsPage: () => selectionSets(200), markdown, motion'
        : timeline === '1'
        ? 'restore, scroll, interrupt, menu, compare, second: m => compare(m, 1), repostVisits, comparePage: compare, secondPage: m => compare(m, 1), markdown, motion'
        : process.env.COTOAMI_CHECK_PANELS === '1'
        ? 'footerMessages, footerPath, restore, pinLayouts, interrupt, menu, repostVisits'
        : 'footerMessages, footerPath, restore, confirmed, shortcuts'
      return (source.slice(0,start)+'    const tests = {'+checks+'}\n'+source.slice(end))
        .replace('    return\n  }\n  if (sessionStorage.fixtureRun',
          `    setTimeout(() => document.dispatchEvent(new KeyboardEvent("keydown",
        {code:"KeyY",ctrlKey:true,shiftKey:true})),2000)
    return
  }
  if (sessionStorage.fixtureRun`)
    }
  }]
})
