package cotoami.subparts

import marubinotto.fui.toCmd
import scala.util.chaining._

import marubinotto.react.{FunctionalComponent, ReactNode}
import cotoami.subparts.modeless.{ModelessEditCoto, ModelessSubcoto}
import marubinotto.react.html._
import com.softwaremill.quicklens._

import marubinotto.fui._
import marubinotto.components.{
  materialSymbol,
  materialSymbolFilled,
  toolButton,
  Flipped,
  Flipper,
  ScrollArea
}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{
  Coto,
  Cotonoma,
  Id,
  Node,
  PaginatedIds,
  Scope,
  WaitingPost,
  WaitingPosts
}
import cotoami.repository._
import cotoami.backend.{ErrorJson, NodeBackend, PaginatedCotos}

object SectionTimeline {
  val LatestScrollTopThreshold = 48

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      cotoIds: PaginatedIds[Coto] = PaginatedIds(),
      // Coto/Cotonoma inputs waiting to be posted
      waitingPosts: WaitingPosts = WaitingPosts(),
      // Filter criteria for cotos in this timeline
      onlyCotonomas: Boolean = false,
      queryInput: String = "",
      queryInputKey: Int = 0,
      // To avoid rendering old results unintentionally
      fetchNumber: Int = 0,
      // To restore the scroll position when back to timeline
      scrollPos: Option[(Id[Cotonoma], Double)] = None,
      // State
      atLatest: Boolean = true,
      newPostsAvailable: Boolean = false,
      scrollToLatestKey: Int = 0,
      imeActive: Boolean = false,
      loading: Boolean = false,
      markingAsRead: Boolean = false
  ) {
    def onFocusChange(using context: Context): (Model, Cmd.One[AppMsg]) =
      copy(
        cotoIds = PaginatedIds(),
        waitingPosts = WaitingPosts(),
        onlyCotonomas = false,
        queryInput = "",
        queryInputKey = queryInputKey + 1,
        fetchNumber = 0,
        atLatest = true,
        newPostsAvailable = false,
        loading = false,
        imeActive = false
      ).fetchFirst

    def cotos(using context: Context): Seq[Coto] = {
      val repo = context.repo
      val rootCotoId = repo.currentNodeRootCotonoma.map(_.cotoId)
      cotoIds.order.filter(Some(_) != rootCotoId).map(repo.cotos.get).flatten
    }

    def appendPage(cotos: PaginatedCotos, fetchNumber: Int): Model =
      this
        .modify(_.cotoIds).using(_.appendPage(cotos.page))
        .modify(_.fetchNumber).setTo(fetchNumber)
        .modify(_.loading).setTo(false)

    def saveScrollPos(key: Id[Cotonoma], pos: Double): Model =
      copy(scrollPos = Some((key, pos)))

    def getScrollPos(key: Id[Cotonoma]): Option[Double] =
      scrollPos.flatMap(pos => Option.when(pos._1 == key)(pos._2))

    def post(cotoId: Id[Coto]): Model =
      if (queryInput.isEmpty)
        copy(
          cotoIds = cotoIds.prependId(cotoId),
          newPostsAvailable = !atLatest,
          scrollToLatestKey =
            if (atLatest) scrollToLatestKey + 1 else scrollToLatestKey
        )
      else
        this

    def onScroll(scrollTop: Double): Model = {
      val atLatest = scrollTop <= LatestScrollTopThreshold
      copy(
        atLatest = atLatest,
        newPostsAvailable = if (atLatest) false else newPostsAvailable
      )
    }

    def jumpToLatest: Model =
      copy(
        atLatest = true,
        newPostsAvailable = false,
        scrollToLatestKey = scrollToLatestKey + 1
      )

    def fetchFirst(using context: Context): (Model, Cmd.One[AppMsg]) =
      fetching(resetLatestState = true).pipe { model =>
        (
          model,
          fetchInFocus(
            context.repo,
            onlyCotonomas,
            Some(queryInput),
            0,
            model.fetchNumber
          )
        )
      }

    def fetchMore(using context: Context): (Model, Cmd[AppMsg]) =
      if (loading)
        (this, Cmd.none)
      else
        cotoIds.nextPageIndex.map(i =>
          fetching().pipe { nextModel =>
            (
              nextModel,
              fetchInFocus(
                context.repo,
                onlyCotonomas,
                Some(queryInput),
                i,
                nextModel.fetchNumber
              )
            )
          }
        ).getOrElse((this, Cmd.none)) // no more

    private def fetching(resetLatestState: Boolean = false): Model =
      copy(
        fetchNumber = fetchNumber + 1,
        atLatest = if (resetLatestState) true else atLatest,
        newPostsAvailable =
          if (resetLatestState) false else newPostsAvailable,
        loading = true
      )

    def inputQuery(
        query: String
    )(using context: Context): (Model, Cmd[AppMsg]) =
      if (imeActive)
        (copy(queryInput = query), Cmd.none)
      else
        copy(queryInput = query).fetchFirst

    def readyToMarkAsRead(using context: Context): Boolean =
      context.repo.nodes.anyUnreadPostsInFocus && !markingAsRead
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.SectionTimelineMsg(this)
  }

  object Msg {
    case class SetOnlyCotonomas(onlyCotonomas: Boolean) extends Msg
    case class QueryInput(query: String) extends Msg
    case object ClearQuery extends Msg
    case object ImeCompositionStart extends Msg
    case class ImeCompositionEnd(query: String) extends Msg
    case object FetchMore extends Msg
    case class Fetched(number: Int, result: Either[ErrorJson, PaginatedCotos])
        extends Msg
    case class ScrollAreaUnmounted(cotonomaId: Id[Cotonoma], scrollPos: Double)
        extends Msg
    case class ScrollTopChanged(scrollTop: Double) extends Msg
    case object JumpToLatest extends Msg
    case object MarkAsRead extends Msg
    case class MarkedAsRead(
        nodeId: Option[Id[Node]],
        result: Either[ErrorJson, String]
    ) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Root, Cmd[AppMsg]) = {
    val default = (model, context.repo, Cmd.none)
    msg match {
      case Msg.SetOnlyCotonomas(onlyCotonomas) =>
        model
          .modify(_.cotoIds).setTo(PaginatedIds())
          .modify(_.onlyCotonomas).setTo(onlyCotonomas)
          .fetchFirst
          .pipe { case (model, cmd) =>
            default.copy(_1 = model, _3 = cmd)
          }

      case Msg.QueryInput(query) =>
        model.inputQuery(query).pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.ClearQuery =>
        model
          .inputQuery("")
          .pipe { case (nextModel, cmd) =>
            default.copy(_1 = nextModel, _3 = cmd)
          }
          .pipe { case (next, repo, cmd) =>
            (next.modify(_.queryInputKey).using(_ + 1), repo, cmd)
          }

      case Msg.ImeCompositionStart =>
        default.copy(_1 = model.copy(imeActive = true))

      case Msg.ImeCompositionEnd(query) =>
        model
          .copy(imeActive = false)
          .inputQuery(query)
          .pipe { case (model, cmd) =>
            default.copy(_1 = model, _3 = cmd)
          }

      case Msg.FetchMore =>
        model.fetchMore.pipe { case (model, cmd) =>
          default.copy(_1 = model, _3 = cmd)
        }

      case Msg.Fetched(number, Right(cotos)) =>
        if (number == model.fetchNumber)
          default.copy(
            _1 = model.appendPage(cotos, number),
            _2 = context.repo.importFrom(cotos)
          )
        else
          default

      case Msg.Fetched(_, Left(e)) =>
        default.copy(
          _1 = model.copy(loading = false),
          _3 = cotoami.error("Couldn't fetch timeline cotos.", e)
        )

      case Msg.ScrollAreaUnmounted(cotonomaId, scrollPos) =>
        default.copy(_1 = model.saveScrollPos(cotonomaId, scrollPos))

      case Msg.ScrollTopChanged(scrollTop) =>
        default.copy(_1 = model.onScroll(scrollTop))

      case Msg.JumpToLatest =>
        default.copy(_1 = model.jumpToLatest)

      case Msg.MarkAsRead => {
        val focusedNodeId = context.repo.nodes.focusedId
        default.copy(
          _1 = model.copy(markingAsRead = true),
          _3 = NodeBackend.markAsRead(focusedNodeId).toCmd
            .map(Msg.MarkedAsRead(focusedNodeId, _).into)
        )
      }

      case Msg.MarkedAsRead(nodeId, Right(utcIso)) => {
        val repo = context.repo.modify(_.nodes).using { nodes =>
          nodeId.map(nodes.markAsRead(_, utcIso))
            .getOrElse(nodes.markAllAsRead(utcIso))
        }
        default.copy(
          _1 = model.copy(markingAsRead = false),
          _2 = repo,
          _3 = repo.updateUnreadBadge
        )
      }

      case Msg.MarkedAsRead(nodeId, Left(e)) =>
        default.copy(
          _1 = model.copy(markingAsRead = false),
          _3 = cotoami.error("Couldn't mark as read.", e)
        )
    }
  }

  private def fetchInFocus(
      repo: Root,
      onlyCotonomas: Boolean,
      query: Option[String],
      pageIndex: Double,
      fetchNumber: Int
  ): Cmd.One[AppMsg] =
    fetch(
      repo.nodes.focusedId,
      repo.cotonomas.focusedId,
      onlyCotonomas,
      query,
      pageIndex,
      fetchNumber
    )

  private def fetch(
      nodeId: Option[Id[Node]],
      cotonomaId: Option[Id[Cotonoma]],
      onlyCotonomas: Boolean,
      query: Option[String],
      pageIndex: Double,
      fetchNumber: Int
  ): Cmd.One[AppMsg] =
    (query match {
      case Some(query) if !query.isBlank() =>
        PaginatedCotos.search(
          query,
          toScope(nodeId, cotonomaId),
          onlyCotonomas,
          pageIndex
        ).toCmd
      case _ =>
        PaginatedCotos.fetchRecent(
          toScope(nodeId, cotonomaId),
          onlyCotonomas,
          pageIndex
        ).toCmd
    }).map(Msg.Fetched(fetchNumber, _).into)

  private def toScope(
      nodeId: Option[Id[Node]],
      cotonomaId: Option[Id[Cotonoma]]
  ): Scope =
    cotonomaId
      .map(Scope.ByCotonoma(_))
      .orElse(nodeId.map(Scope.ByNode(_)))
      .getOrElse(Scope.All)

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  case class Options(
      showItoTraversalParts: Boolean = true
  )

  private[cotoami] def view(model: Model, timeline: TimelineView, options: Options = Options())(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Option[marubinotto.vdom.VNode] = {
    import marubinotto.vdom.html as v
    val cotos = model.cotos
    val waiting = model.waitingPosts.posts
    context.repo.currentCotonomaId.filter(_ =>
      !model.queryInput.isBlank || cotos.nonEmpty || waiting.nonEmpty
    ).map { room =>
      val order = waiting.map(p => s"waiting:${p.postId}").toVector ++ cotos.map(_.id.uuid)
      val posts = timeline.posts(cotos, waiting, model.loading, options, java.time.LocalDate.now(context.time.zone))
      val position = ScrollArea.Position(model.getScrollPos(room),
        Option.when(model.scrollToLatestKey > 0)(model.scrollToLatestKey),
        y => dispatch(Msg.ScrollTopChanged(y)), y => dispatch(Msg.ScrollAreaUnmounted(room, y)))
      def query(event: org.scalajs.dom.Event): String =
        event.currentTarget.asInstanceOf[org.scalajs.dom.html.Input].value
      v.section(v.className := "timeline header-and-body")(
        v.header(v.className := "tools")(
          Option.when(context.repo.cotonomas.focusedId.isEmpty && context.repo.nodes.anyOthersPostsInFocus)(
            v.button(v.className := "mark-as-read contrast outline", v.disabled := !model.readyToMarkAsRead,
              v.ariaBusy := model.markingAsRead.toString, v.onClick := (_ => dispatch(Msg.MarkAsRead)))(
              context.i18n.text.MarkAllAsRead)),
          v.div(v.className := "search")(
            v.input(v.`type` := "search", v.name := "query", v.key := model.queryInputKey.toString,
              v.valueAttr := model.queryInput,
              v.onInput := (e => dispatch(Msg.QueryInput(query(e)))),
              v.onCompositionStart := (_ => dispatch(Msg.ImeCompositionStart)),
              v.onCompositionEnd := (e => dispatch(Msg.ImeCompositionEnd(query(e))))),
            Option.when(!model.queryInput.isBlank)(
              v.button(v.className := "clear default", v.onClick := (_ => dispatch(Msg.ClearQuery)))(
                PanelNodes.icon("close"))))),
        v.div(v.className := "coto-flow body")(
          v.group(Some(room.uuid))(ScrollArea.view(marubinotto.components.MotionList.posts(posts, order),
            fetch = Some(() => dispatch(Msg.FetchMore)), position = Some(position))),
          Option.when(model.newPostsAvailable)(
            v.button(v.className := "new-message-indicator default", v.`type` := "button",
              v.ariaLabel := "Jump to latest message", v.onClick := (_ => dispatch(Msg.JumpToLatest)))(
              PanelNodes.icon("arrow_upward")))))
    }
  }

  def apply(
      model: Model,
      options: Options = Options()
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] = {
    val cotos = model.cotos
    context.repo.currentCotonomaId.flatMap(cotonomaId =>
      Option.when(
        !model.queryInput.isBlank || !cotos.isEmpty || !model.waitingPosts.isEmpty
      )(
        sectionTimeline(model, cotos, cotonomaId, options)
      )
    )
  }

  private def sectionTimeline(
      model: Model,
      cotos: Seq[Coto],
      currentCotonomaId: Id[Cotonoma],
      options: Options
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val day = java.time.LocalDate.now(context.time.zone)
    section(className := "timeline header-and-body")(
      headerTools(model),
      div(className := "coto-flow body")(
        ScrollArea(
          setScrollTop = model.getScrollPos(currentCotonomaId),
          scrollToTopWhen = Option.when(model.scrollToLatestKey > 0)(
            model.scrollToLatestKey.toString()
          ),
          onScrollToBottom = Some(() => dispatch(Msg.FetchMore)),
          onScrollTopChange =
            Some(scrollTop => dispatch(Msg.ScrollTopChanged(scrollTop))),
          onUnmounted = Some(scrollTop =>
            dispatch(
              Msg.ScrollAreaUnmounted(currentCotonomaId, scrollTop)
            )
          )
        )(
          dispatch match {
            case cotoami.Main.AppDispatch(_, Some(view)) if PanelBuild.timeline =>
              val waiting = model.waitingPosts.posts
              marubinotto.components.MotionList(
                view.posts(cotos, waiting, model.loading, options, day),
                waiting.map(p => s"waiting:${p.postId}").toVector ++ cotos.map(_.id.uuid)
              )
            case _ =>
              Flipper(
                element = "div",
                className = "posts",
                flipKey = cotos.length.toString()
              )(
                (model.waitingPosts.posts.map(sectionWaitingPost) ++
                  cotos.map { coto =>
                    Flipped(key = coto.id.uuid, flipId = coto.id.uuid)(
                      sectionPost(coto, options, day)
                    ): ReactNode
                  } :+
                  div(
                    className := "more",
                    aria - "busy" := model.loading.toString()
                  )())*
              )
          }
        ).withKey(currentCotonomaId.uuid),
        Option.when(model.newPostsAvailable) {
          button(
            className := "new-message-indicator default",
            `type` := "button",
            aria - "label" := "Jump to latest message",
            onClick := (_ => dispatch(Msg.JumpToLatest))
          )(
            materialSymbol("arrow_upward")
          )
        }
      )
    )
  }

  private def headerTools(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    header(className := "tools")(
      Option.when(
        context.repo.cotonomas.focusedId.isEmpty &&
          context.repo.nodes.anyOthersPostsInFocus
      )(
        button(
          className := "mark-as-read contrast outline",
          disabled := !model.readyToMarkAsRead,
          aria - "busy" := model.markingAsRead.toString(),
          onClick := (_ => dispatch(Msg.MarkAsRead))
        )(context.i18n.text.MarkAllAsRead)
      ),
      div(className := "search")(
        input(
          `type` := "search",
          name := "query",
          key := model.queryInputKey.toString(),
          defaultValue := model.queryInput,
          onChange := (e => dispatch(Msg.QueryInput(e.currentTarget.value))),
          onCompositionStart := (_ => dispatch(Msg.ImeCompositionStart)),
          onCompositionEnd := (e =>
            dispatch(Msg.ImeCompositionEnd(e.currentTarget.value))
          )
        ),
        Option.when(!model.queryInput.isBlank) {
          button(
            className := "clear default",
            onClick := (_ => dispatch(Msg.ClearQuery))
          )(materialSymbol("close"))
        }
      )
    )

  private def sectionWaitingPost(
      post: WaitingPost
  )(using context: Context): ReactNode =
    section(
      className := "waiting-post flow-entry",
      key := post.postId,
      aria - "busy" := "true"
    )(
      article(className := "coto")(
        post.error.map(section(className := "error")(_)),
        div(className := "body")(
          PartsCoto.divWaitingPostContent(post)
        )
      )
    )

  // Compare immutable repository branches by identity. In particular, a
  // parent can change without changing the post or its original.
  private[subparts] case class Row(
      coto: Coto,
      post: Coto,
      options: Options,
      day: java.time.LocalDate,
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ) {
    def sameContent(next: Row): Boolean = {
      val other = next.context
      (coto eq next.coto) && dispatch == next.dispatch &&
        (context.repo.cotonomas eq other.repo.cotonomas) &&
        (context.repo.nodes eq other.repo.nodes) &&
        context.i18n == other.i18n &&
        context.uiState.map(_.theme) == other.uiState.map(_.theme) &&
        context.databaseFolder == other.databaseFolder &&
        context.resourceDir == other.resourceDir
    }

    def reusable(next: Row): Boolean = {
      val other = next.context
      val a = context.repo
      val b = other.repo
      sameContent(next) && (post eq next.post) && options == next.options &&
        day == next.day && context.time == other.time &&
        context.geomap.focused == other.geomap.focused &&
        (a.cotos.map eq b.cotos.map) && (a.itos eq b.itos) &&
        a.cotos.isSelecting(coto.id) == b.cotos.isSelecting(coto.id) &&
        a.cotos.anySelected == b.cotos.anySelected &&
        a.beingDeleted(coto.id) == b.beingDeleted(coto.id) &&
        a.beingPinned(coto.id) == b.beingPinned(coto.id) &&
        context.modeless.isOpen(ModelessEditCoto.DialogId) ==
          other.modeless.isOpen(ModelessEditCoto.DialogId) &&
        context.modeless.isOpen(ModelessSubcoto.DialogId) ==
          other.modeless.isOpen(ModelessSubcoto.DialogId)
    }
  }

  // Selection can change every toolbar without changing any Markdown.
  private lazy val content = FunctionalComponent.memo[Row](_.sameContent(_)) { row =>
    PartsCoto.divContent(row.coto)(using row.context, row.dispatch)
  }

  private[subparts] lazy val articleRow = FunctionalComponent.memo[Row](_.reusable(_)) { row =>
    articleCoto(row)(using row.context, row.dispatch)
  }

  private def sectionPost(
      post: Coto,
      options: Options,
      day: java.time.LocalDate
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    section(className := "post flow-entry")(
      context.repo.cotos.getOriginal(post)
        .map(coto => articleRow(Row(coto, post, options, day, context, dispatch)))
    )
  }

  private def articleCoto(row: Row)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val Row(coto, post, options, _, _, _) = row
    val repo = context.repo
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.article()
    PartsCoto.article(coto, dispatch)(
      Option.when(repo.nodes.unread(post))(
        materialSymbolFilled("brightness_1", "unread-mark")
      ),
      ToolbarCoto(coto),
      sectionRepostHeader(post),
      Option.when(options.showItoTraversalParts) {
        PartsCoto.ulParents(
          repo.parentsOf(coto.id),
          coto => AppMsg.FocusCoto(coto.id),
          true
        )
      }.flatten,
      header()(
        PartsCoto.divAttributes(coto),
        PartsCoto.addressRemoteAuthor(coto)
      ),
      div(className := "body")(
        content(row)
      ),
      PartsCoto.articleFooter(coto),
      div(className := "padding-bottom")(
        Option.when(options.showItoTraversalParts) {
          PartsCoto.divOpenDetailsButton(
            coto,
            coto => AppMsg.FocusCoto(coto.id)
          )
        }.flatten
      )
    )
  }

  private def sectionRepostHeader(coto: Coto)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] =
    Option.when(coto.repostOfId.isDefined) {
      val repo = context.repo
      section(className := "repost-header")(
        Option.when(!repo.nodes.isSelf(coto.postedById)) {
          reposter(coto, repo.nodes)
        },
        materialSymbol("repeat", "repost-icon"),
        // Display the cotonomas to which the coto has been reposted
        // when the current location is a node home (no cotonoma is focused).
        Option.when(repo.cotonomas.focusedId.isEmpty) {
          repostedIn(coto, repo.cotonomas)
        },
        Option.when(context.repo.nodes.canEdit(coto)) {
          toolButton(
            classes = "delete-repost",
            tip = Some("Undo repost"),
            tipPlacement = "right",
            symbol = "close",
            onClick = e => {
              e.stopPropagation()
              dispatch(
                Modal.Msg.OpenModal(
                  Modal.Confirm(
                    "Are you sure you want to undo the repost?",
                    Root.Msg.DeleteCoto(coto.id)
                  )
                )
              )
            }
          )
        }
      )
    }

  private def repostedIn(
      coto: Coto,
      cotonomas: Cotonomas
  )(using dispatch: Into[AppMsg] => Unit): Option[ReactNode] =
    coto.postedInId.flatMap(cotonomas.get).map(cotonoma =>
      a(
        className := "reposted-in",
        onClick := (e => {
          e.preventDefault()
          dispatch(AppMsg.FocusCotonoma(cotonoma))
        })
      )(cotonoma.name)
    )

  private def reposter(coto: Coto, nodes: Nodes)(using
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    address(className := "reposter")(
      nodes.get(coto.postedById).map(PartsNode.spanNode)
    )
}
