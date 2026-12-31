// Extend only disposable copies of the slice and historical suites.
import {readFileSync, writeFileSync, mkdirSync} from 'node:fs'
const dir = 'target/readiness-src/'
mkdirSync(dir, {recursive:true})
const read = name => readFileSync('src/test/scala/cotoami/subparts/'+name+'.scala','utf8')
function replace(s, a, b) {
  if(s.split(a).length!==2) throw Error('expected one '+a)
  return s.replace(a,b)
}
const slice = read('TimelineSlice')
let view = slice.slice(slice.indexOf('  private def view('))
view = view.slice(0,view.indexOf('    val c =')) +
  `    val c = row.body.coto
    val send = row.body.dispatch
    val selected = row.selected
    val labels = row.language.text
    val parents = row.parents
    val rooms = row.rooms
` + view.slice(view.indexOf('    def tool'))
view = view.slice(0,view.indexOf('    val parents = if')) + view.slice(view.indexOf('    article('))
for(const [a,b] of Object.entries({
  'view(row: SectionTimeline.Row':'shell(row: ArticleInput',
  'body(row: SectionTimeline.Row':'compactBody(row: BodyInput',
  'repo.beingDeleted(c.id)':'row.deleting',
  'repo.cotos.anySelected && !selected && repo.canEditItos':'row.newIto',
  'repo.canPin(c.id)':'row.pin','repo.beingPinned(c.id)':'row.pinning',
  'repo.nodes.canEdit(c)':'row.edit','ctx.modeless.isOpen(ModelessEditCoto.DialogId)':'row.editing',
  'repo.canEditItos || repo.nodes.canEditItosIn(c.nodeId)':'row.add',
  'ctx.modeless.isOpen(ModelessSubcoto.DialogId)':'row.adding',
  'repo.canRepost(c.id)':'row.repost','Modal.Repost(c, repo)':'row.dialog',
  'repo.nodes.canPromote(c)':'row.promote',
  'repo.nodes.canDelete(c) && !c.isCotonoma && repo.nodes.isSelf(c.postedById)':'row.delete',
  'repo.itos.anyIto(c.id)':'row.traverse','row.post.isRepost':'row.repeated',
  'ctx.geomap.isFocusing(location)':'row.focused','repo.pinned(c.id)':'row.pinned',
  'repo.nodes.isSelf(c.postedById)':'row.self','repo.nodes.get(c.postedById)':'row.author',
  'row.options.showItoTraversalParts && repo.itos.anyFrom(c.id)':'row.details',
  'val ctx = row.context':'','ctx.uiState.getOrElse(UiState()).isDarkMode':'row.dark'
})) view = replace(view,a,b)
view = view.replaceAll('ctx.time','row.time')
let output = replace(slice,'case "inner" =>',`case "explicit" => compact(ArticleInput.resolve(row))
            case "inner" =>`).trimEnd().slice(0,-1) + `
  private val compactContent = Memo.Kind[BodyInput](ArticleInput.sameBody)(compactBody)
  private val compact = Memo.Kind[ArticleInput](ArticleInput.same)(a => shell(a,compactContent(a.body)))
` + view
writeFileSync(dir+'TimelineSlice.scala',output)
let suite = replace(read('TimelineSliceSpec'),'"direct-project"', '"direct-project","direct-explicit","host-explicit"')
writeFileSync(dir+'TimelineSliceSpec.scala',replace(suite,'"nested", "project"', '"nested", "project","explicit"'))
let gen = replace(read('GenerationSpec'),'"nested", "project"', '"nested", "project","explicit"')
writeFileSync(dir+'GenerationSpec.scala', replace(gen,'lane == "project"', 'lane == "project" || lane == "explicit"'))
