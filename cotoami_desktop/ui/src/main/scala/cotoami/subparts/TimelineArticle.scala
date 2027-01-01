package cotoami.subparts

import cotoami.{Context, Into, Msg}
import cotoami.models.*
import cotoami.subparts.modeless.{ModelessEditCoto, ModelessSubcoto}

// Retain only the entities and actions that built this occurrence. Entity
// equality alone misses replacements at the same timestamp or node version.
private[subparts] final case class TimelineBody(
    coto: Coto, dispatch: Into[Msg] => Unit, dark: Boolean,
    room: Option[Cotonoma], icon: Option[Node], browser: Option[TimelineArticle.Browser],
    language: I18n
)

private[subparts] final case class TimelineArticle(
    body: TimelineBody, selected: Boolean, deleting: Boolean, unread: Boolean,
    parents: Vector[(Coto, Ito, Option[Node])], rooms: Vector[Cotonoma],
    newIto: Boolean, pin: Boolean, pinning: Boolean, edit: Boolean, editing: Boolean,
    add: Boolean, adding: Boolean, repost: Boolean, dialog: Option[Modal.Repost],
    promote: Boolean, delete: Boolean, traverse: Boolean, repeated: Option[TimelineArticle.Repost],
    focused: Boolean, pinned: Boolean, self: Boolean, author: Option[Node], remote: Option[Node],
    details: Boolean, time: Time, day: java.time.LocalDate
)

private[subparts] object TimelineArticle {
  case class Repost(post: Coto, bySelf: Boolean, author: Option[Node],
      room: Option[Cotonoma], editable: Boolean)
  case class Browser(locale: String, folder: Option[String], node: Option[String],
      room: Option[String], theme: Option[String]) {
    def open(url: String): Unit =
      cotoami.browser.openUrlInBrowser(url, Some(locale), folder, node, room, theme)
  }

  def browser(ctx: Context): Browser =
    Browser(ctx.i18n.locale.toLanguageTag(), ctx.databaseFolder,
      ctx.repo.nodes.focusedId.map(_.uuid), ctx.repo.cotonomas.focusedId.map(_.uuid),
      ctx.uiState.map(_.theme))

  private def identical[A <: AnyRef](a: Option[A], b: Option[A]): Boolean =
    a.size == b.size && a.forall(x => b.exists(_ eq x))

  def sameBody(a: TimelineBody, b: TimelineBody): Boolean =
    (a.coto eq b.coto) && a == b && identical(a.room, b.room) && identical(a.icon, b.icon)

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

  def same(a: TimelineArticle, b: TimelineArticle): Boolean =
    sameBody(a.body, b.body) && a == b && sameDialog(a.dialog, b.dialog) &&
      a.parents.lazyZip(b.parents).forall { (x, y) =>
        (x._1 eq y._1) && (x._2 eq y._2) && identical(x._3, y._3)
      } &&
      a.rooms.lazyZip(b.rooms).forall(_ eq _) &&
      identical(a.author, b.author) && identical(a.remote, b.remote) &&
      a.repeated.forall(x => b.repeated.exists(y =>
        (x.post eq y.post) && identical(x.author, y.author) && identical(x.room, y.room)))

  def resolve(row: SectionTimeline.Row): TimelineArticle = {
    val ctx = row.context
    val repo = ctx.repo
    val nodes = repo.nodes
    val c = row.coto
    val post = row.post
    val selected = repo.cotos.isSelecting(c.id)
    val traversal = row.options.showItoTraversalParts
    val room = repo.cotonomas.asCotonoma(c)
    val focused = repo.cotonomas.focusedId
    val repost = repo.canRepost(c.id)
    TimelineArticle(
      TimelineBody(c, row.dispatch, ctx.uiState.fold(UiState.DefaultTheme == UiState.DarkMode)(_.isDarkMode),
        room, room.flatMap(r => nodes.get(r.nodeId)), room.map(_ => browser(ctx)), ctx.i18n),
      selected, repo.beingDeleted(c.id), nodes.unread(post),
      if (traversal) repo.parentsOf(c.id).iterator.map { case (parent, ito) =>
        (parent, ito, nodes.get(parent.postedById).filterNot(n => nodes.isSelf(n.id)))
      }.toVector else Vector.empty,
      c.postedInIds.filterNot(id => focused.fold(nodes.isCurrentNodeRoot(id))(_ == id))
        .flatMap(repo.cotonomas.get).reverse.toVector,
      repo.cotos.anySelected && !selected && repo.canEditItos,
      repo.canPin(c.id), repo.beingPinned(c.id), nodes.canEdit(c),
      ctx.modeless.isOpen(ModelessEditCoto.DialogId),
      repo.canEditItos || nodes.canEditItosIn(c.nodeId),
      ctx.modeless.isOpen(ModelessSubcoto.DialogId), repost,
      if (repost) Modal.Repost(c, repo) else None,
      nodes.canPromote(c), nodes.canDelete(c) && !c.isCotonoma,
      repo.itos.anyIto(c.id), Option.when(post.isRepost)(
        Repost(post, nodes.isSelf(post.postedById), nodes.get(post.postedById),
          post.postedInId.filter(_ => focused.isEmpty).flatMap(repo.cotonomas.get), nodes.canEdit(post))
      ),
      c.geolocation.exists(location => ctx.geomap.isFocusing(location)),
      repo.pinned(c.id), nodes.isSelf(c.postedById), nodes.get(c.postedById),
      nodes.get(c.nodeId).filterNot(n => nodes.isSelf(n.id)),
      traversal && repo.itos.anyFrom(c.id), ctx.time, row.day
    )
  }
}
