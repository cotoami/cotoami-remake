package cotoami.subparts

import cotoami.{Context, Into, Msg}
import cotoami.models.*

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
    add: Boolean, adding: Boolean, repost: Boolean,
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

  def same(a: TimelineArticle, b: TimelineArticle): Boolean =
    sameBody(a.body, b.body) && a == b &&
      a.parents.lazyZip(b.parents).forall { (x, y) =>
        (x._1 eq y._1) && (x._2 eq y._2) && identical(x._3, y._3)
      } &&
      a.rooms.lazyZip(b.rooms).forall(_ eq _) &&
      identical(a.author, b.author) && identical(a.remote, b.remote) &&
      a.repeated.forall(x => b.repeated.exists(y =>
        (x.post eq y.post) && identical(x.author, y.author) && identical(x.room, y.room)))

  // Short-lived. Only projected values may reach retained article actions.
  final class Resolver(ctx: Context, dispatch: Into[Msg] => Unit,
      options: SectionTimeline.Options, day: java.time.LocalDate, editing: Boolean, adding: Boolean) {
    private val repo = ctx.repo
    private val nodes = repo.nodes
    private val traversal = options.showItoTraversalParts
    private val focused = repo.cotonomas.focusedId
    private val hidden = focused.orElse(nodes.currentNodeRootCotonomaId)
    private val dark = ctx.uiState.fold(UiState.DefaultTheme == UiState.DarkMode)(_.isDarkMode)
    private lazy val destination = browser(ctx)

    def apply(c: Coto, post: Coto): TimelineArticle = {
      val selected = repo.cotos.isSelecting(c.id)
      val room = repo.cotonomas.asCotonoma(c)
      val repost = repo.canRepost(c.id)
      TimelineArticle(
        TimelineBody(c, dispatch, dark,
          room, room.flatMap(r => nodes.get(r.nodeId)), room.map(_ => destination), ctx.i18n),
        selected, repo.beingDeleted(c.id), nodes.unread(post),
        if (traversal) repo.parentsOf(c.id).iterator.map { case (parent, ito) =>
          (parent, ito, nodes.get(parent.postedById).filterNot(n => nodes.isSelf(n.id)))
        }.toVector else Vector.empty,
        c.postedInIds.filterNot(hidden.contains)
          .flatMap(repo.cotonomas.get).reverse.toVector,
        repo.cotos.anySelected && !selected && repo.canEditItos,
        repo.canPin(c.id), repo.beingPinned(c.id), nodes.canEdit(c),
        editing,
        repo.canEditItos || nodes.canEditItosIn(c.nodeId),
        adding, repost,
        nodes.canPromote(c), nodes.canDelete(c) && !c.isCotonoma,
        repo.itos.anyIto(c.id), Option.when(post.isRepost)(
          Repost(post, nodes.isSelf(post.postedById), nodes.get(post.postedById),
            post.postedInId.filter(_ => focused.isEmpty).flatMap(repo.cotonomas.get), nodes.canEdit(post))
        ),
        c.geolocation.exists(location => ctx.geomap.isFocusing(location)),
        repo.pinned(c.id), nodes.isSelf(c.postedById), nodes.get(c.postedById),
        nodes.get(c.nodeId).filterNot(n => nodes.isSelf(n.id)),
        traversal && repo.itos.anyFrom(c.id), ctx.time, day
      )
    }
  }
}
