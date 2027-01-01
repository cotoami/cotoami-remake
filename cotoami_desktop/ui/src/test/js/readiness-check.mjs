// Build-only adaptation of the dedicated driver. Keep its identifier,
// fresh-session and fixture checks. Exercise the two known regressions.
import {build} from 'vite'
import {profileTimeline} from './timeline-counters.mjs'
const mode = process.env.COTOAMI_CHECK_TIMELINE
const cycles = mode === 'inspect-cycles'
const inspectEdit = cycles || mode === 'inspect-edit'
const breakdown = mode === 'breakdown'
const exits = mode === 'exits'
const plain = exits || mode === 'plain80' || breakdown
const retain = mode === 'retain'
const soak = mode === 'soak' || mode === 'soak80'
const lifetime = mode === 'lifetime'
const census = lifetime || mode === 'memory' || retain || soak
const instrument = mode === 'profile' || census
const display = mode === 'display'
const session = JSON.stringify({
  cycles, exits, breakdown, lifetime, inspectEdit, plain, profile: instrument, repeat: display && process.env.COTOAMI_DISPLAY_REPEAT === '1',
  census, retain, soakPairs: exits ? 10 : plain ? 40 : soak ? (mode === 'soak80' ? 40 : 20) : 0
})
await build({
  build:{outDir:process.argv[2]},
  plugins:[{
    name:'readiness-check',
    enforce:'pre',
    transform(source,id){
      if(!id.endsWith('/src/test/js/webview-checks.js'))
        return instrument ? profileTimeline(source, id, census, lifetime) : undefined
      if (instrument || display || plain || inspectEdit)
        source = "import {exercise} from './timeline-session.js'\n" + source
      const start=source.indexOf('    const tests = batch.startsWith')
      const end=source.indexOf('    for (const [name, test]',start)
      if(start<0||end<start)throw Error('check driver changed')
      const checks = instrument || display || plain || inspectEdit
        ? 'session: () => exercise({folder, articles, find, wait, until, input, require}, ' + session + ')'
        : mode === 'editor' ? 'cancelDraft, confirmed, shortcuts'
        : mode === 'commits' ? 'selectionCommits'
        : mode === 'inspect' ? 'inspectSelection'
        : mode === 'repeat'
        ? 'restore, scroll, interrupt, menu, selections: () => selectionSets(20), repostVisits, selectionsPage: () => selectionSets(200), markdown, motion'
        : mode === '1'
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
