package cotoami.subparts

import cotoami.{Into, Msg}
import cotoami.models.*
import cotoami.subparts.modeless.{ModelessEditCoto, ModelessSubcoto}

// Inputs for the test slice only. No Context, Row, repository or deferred
// lookups. In particular the repost dialog payload is resolved up front.
private[subparts] case class BodyInput(coto: Coto, dispatch: Into[Msg] => Unit,
    dark: Boolean, resources: Option[String], folder: Option[String])

private[subparts] case class ArticleInput(
    body: BodyInput, selected: Boolean, deleting: Boolean,
    parents: Seq[(Coto,Ito)], rooms: Seq[Cotonoma], newIto: Boolean,
    pin: Boolean, pinning: Boolean, edit: Boolean, editing: Boolean,
    add: Boolean, adding: Boolean, repost: Boolean, dialog: Option[Modal.Repost],
    promote: Boolean, delete: Boolean, traverse: Boolean, repeated: Boolean,
    focused: Boolean, pinned: Boolean, self: Boolean, author: Option[Node],
    details: Boolean, time: Time, language: I18n, day: java.time.LocalDate)

private[subparts] object ArticleInput {
  // Coto.equals ignores same-timestamp replacements, including changed text.
  def sameBody(a: BodyInput,b: BodyInput): Boolean = (a.coto eq b.coto) && a == b
  // The visible room list excludes the focused room. The click payload
  // includes it, and entity equality ignores same-timestamp replacements.
  private def sameDialog(a: Option[Modal.Repost], b: Option[Modal.Repost]): Boolean =
    (a, b) match {
      case (Some(left), Some(right)) =>
        val x = left.model
        val y = right.model
        (x.coto eq y.coto) && (x.originalCoto eq y.originalCoto) &&
          x.alreadyPostedIn.size == y.alreadyPostedIn.size &&
          x.alreadyPostedIn.lazyZip(y.alreadyPostedIn).forall(_ eq _)
      case (None, None) => true
      case _ => false
    }

  def same(a: ArticleInput,b: ArticleInput): Boolean =
    sameBody(a.body,b.body) && a == b && sameDialog(a.dialog, b.dialog) &&
      a.parents.lazyZip(b.parents).forall((x,y) => (x._1 eq y._1) && (x._2 eq y._2)) &&
      a.rooms.lazyZip(b.rooms).forall((x,y) => x eq y) &&
      a.author.forall(x => b.author.exists(y => x eq y))

  def resolve(row: SectionTimeline.Row): ArticleInput = {
    val ctx = row.context
    val repo = ctx.repo
    val c = row.coto
    val selected = repo.cotos.isSelecting(c.id)
    val traversal = row.options.showItoTraversalParts
    val self = repo.nodes.isSelf(c.postedById)
    ArticleInput(
      BodyInput(c,row.dispatch,ctx.uiState.getOrElse(UiState()).isDarkMode,
        ctx.resourceDir,ctx.databaseFolder), selected, repo.beingDeleted(c.id),
      if (traversal) repo.parentsOf(c.id).toVector else Vector.empty,
      c.postedInIds.filterNot(id => repo.cotonomas.focusedId.contains(id))
        .flatMap(repo.cotonomas.get).reverse.toVector,
      repo.cotos.anySelected && !selected && repo.canEditItos,
      repo.canPin(c.id), repo.beingPinned(c.id), repo.nodes.canEdit(c),
      ctx.modeless.isOpen(ModelessEditCoto.DialogId),
      repo.canEditItos || repo.nodes.canEditItosIn(c.nodeId),
      ctx.modeless.isOpen(ModelessSubcoto.DialogId), repo.canRepost(c.id),
      Modal.Repost(c,repo), repo.nodes.canPromote(c),
      repo.nodes.canDelete(c) && !c.isCotonoma && self,
      repo.itos.anyIto(c.id), row.post.isRepost,
      c.geolocation.exists(location => ctx.geomap.isFocusing(location)),
      repo.pinned(c.id), self, repo.nodes.get(c.postedById),
      traversal && repo.itos.anyFrom(c.id), ctx.time, ctx.i18n, row.day)
  }
}
