package cotoami.subparts

import cotoami.{Context, Into, Msg}
import cotoami.models.*
import cotoami.subparts.modeless.{ModelessCoto, ModelessEditCoto, ModelessNodeProfile, ModelessSubcoto}
import marubinotto.components.{ImageViewer, VMarkdown}
import marubinotto.vdom.*
import html.*
import scala.scalajs.js

@js.native
@js.annotation.JSGlobal("WeakRef")
private class WeakBatch[A <: AnyRef](@scala.annotation.unused value: A) extends js.Object {
  def deref(): js.UndefOr[A] = js.native
}

/** One set of stable kinds per application. Mounted state belongs to the list root. */
private[cotoami] final class TimelineView(
    enqueue: Local.Work => Unit,
    onShell: () => Unit = () => (),
    onBody: () => Unit = () => (),
    onTools: () => Unit = () => ()
) {
  private val flipId = attr("data-flip-id")
  private[subparts] def editorPreview(source: String)(using context: Context): VNode =
    section(className := "text-content")(
      markdown(source, context.uiState.fold(UiState.DefaultTheme == UiState.DarkMode)(_.isDarkMode),
        context.i18n.text.imageViewer, PartsCoto.openExternal)
    )

  private val markdown = new VMarkdown(enqueue)
  private val disclosure = Local.Kind[Boolean]()
  private[subparts] val content = Memo.Kind[TimelineBody](TimelineArticle.sameBody)(body)
  // Selection toggles New Ito on every other post. Keep the rest of
  // the toolbar and article stable without weakening entity comparisons.
  // Opening an editor disables Edit across the list. Keep Pin before Edit
  // in DOM order and compare just the inputs used by these two controls.
  private final case class LeadingActions(body: TimelineBody, pin: Boolean,
      pinning: Boolean, edit: Boolean, editing: Boolean)
  private val leading = Memo.Kind[LeadingActions]((a, b) =>
    (a.body.coto eq b.body.coto) && a == b)(leadingActions)
  private val tools = Memo.Kind[TimelineArticle](TimelineArticle.same)(stableTools)
  private val details = Memo.Kind[TimelineArticle](TimelineArticle.same)(articleDetails)
  private val articleView = Memo.Kind[TimelineArticle](TimelineArticle.same)(shell)

  // Keep at most one weak lookup. The mounted tree has no back-reference
  // to the lookup, its source collections or the application model.
  private final class Batch(
      val posts: Seq[Coto], repo: cotoami.repository.Root,
      val options: SectionTimeline.Options, val day: java.time.LocalDate,
      val dispatch: Into[Msg] => Unit, val language: I18n, val time: Time,
      val theme: Option[String], val folder: Option[String], val focus: Option[Geolocation],
      val editing: Boolean, val adding: Boolean,
      val inputs: Vector[Option[TimelineArticle]], val rows: Vector[VNode],
      val loading: Boolean, val idleTree: Option[VNode]
  ) {
    val nodes = repo.nodes
    val cotonomas = repo.cotonomas
    val cotos = repo.cotos
    val itos = repo.itos
    val pinning = repo.pinning
    val deleting = repo.deleting
    // Loading a root or room post can change Repost and Pin permissions.
    val scope = repo.currentCotonoma.map(r => (r.nodeId, r.cotoId))
    val hidden = cotonomas.focusedId.orElse(nodes.currentNodeRootCotonomaId)
    val rootPost = repo.currentNodeRoot.map(_._2.id)
    val roomPost = repo.currentCotonomaCoto.map(_.id)

    // Same post reference and shared inputs are checked by the caller.
    // Check the edges, not just previously loaded parents: a missing source
    // can appear without changing the Ito index.
    def unchanged(input: TimelineArticle, current: cotoami.repository.Root): Boolean = {
      val c = input.body.coto
      def samePost(id: Id[Coto]): Boolean =
        TimelineArticle.identical(cotos.get(id), current.cotos.get(id))
      // A refreshed focused room is hidden in the labels. Cotonoma bodies
      // and repost headers can read other room data, so resolve those anew.
      val roomsMatch = (cotonomas eq current.cotonomas) ||
        (!c.isCotonoma && input.repeated.isEmpty && c.postedInIds.forall(id =>
          hidden.contains(id) || TimelineArticle.identical(cotonomas.get(id), current.cotonomas.get(id))))
      roomsMatch && ((cotos.map eq current.cotos.map) ||
        ((input.repeated.isEmpty || samePost(c.id)) &&
          (!options.showItoTraversalParts || !itos.anyTo(c.id) ||
            itos.to(c.id).forall(edge => samePost(edge.sourceCotoId)))))
    }
  }
  private var recent = Option.empty[WeakBatch[Batch]]

  def posts(posts: Seq[Coto], waiting: Seq[WaitingPost], loading: Boolean,
      options: SectionTimeline.Options, day: java.time.LocalDate)(
      using context: Context, dispatch: Into[Msg] => Unit
  ): VNode = {
    val repo = context.repo
    val editing = context.modeless.isOpen(ModelessEditCoto.DialogId)
    val adding = context.modeless.isOpen(ModelessSubcoto.DialogId)
    val theme = context.uiState.map(_.theme)
    val focus = context.geomap.focused
    // Compare immutable branches by identity. Entity equality omits content
    // at equal timestamps. Posting state and the loader are built separately.
    val previous = recent.flatMap(_.deref().toOption).filter { prev =>
      (repo.nodes eq prev.nodes) &&
      (repo.itos eq prev.itos) &&
      (repo.pinning eq prev.pinning) && (repo.deleting eq prev.deleting) &&
      prev.adding == adding &&
      (prev.language eq context.i18n) && prev.time == context.time &&
      prev.theme == theme && prev.folder == context.databaseFolder && prev.focus == focus &&
      prev.day == day && prev.options == options && prev.dispatch == dispatch
    }
    val hit = previous.filter(prev => (prev.cotos eq repo.cotos) && (prev.cotonomas eq repo.cotonomas) &&
      prev.editing == editing && prev.posts.corresponds(posts)(_ eq _))
    // Waiting rows also read context outside the article cache. Only share
    // the complete tree across publications with an empty waiting prefix.
    def tree(rows: Vector[VNode]): VNode = group()(
      waiting.map(p => waitingRow(p, context)), rows,
      div(key := "more", className := "more", ariaBusy := loading.toString)()
    )
    hit match {
      case Some(prev) =>
        prev.idleTree.filter(_ => waiting.isEmpty && prev.loading == loading)
          .getOrElse(tree(prev.rows))
      case None =>
        val compatible = previous.filter { prev =>
          prev.cotonomas.focusedId == repo.cotonomas.focusedId &&
          prev.scope == repo.currentCotonoma.map(r => (r.nodeId, r.cotoId)) &&
          prev.cotos.selectedIds == repo.cotos.selectedIds &&
          prev.rootPost == repo.currentNodeRoot.map(_._2.id) &&
          prev.roomPost == repo.currentCotonomaCoto.map(_.id)
        }
        val prior = compatible.iterator.flatMap(_.posts.iterator)
        val inputs = Vector.newBuilder[Option[TimelineArticle]]
        val resolve = new TimelineArticle.Resolver(context, dispatch, options, day, editing, adding)
        def build(post: Coto, input: Option[TimelineArticle]): VNode = {
          val id = post.id.uuid
          section(key := s"post:$id", className := "post flow-entry", flipId := id)(
            input.map(row => articleView(row, Some(row.body.coto.id.uuid)))
          )
        }
        val built = posts.iterator.zipWithIndex.map { (post, i) =>
          val samePosition = prior.hasNext && (prior.next() eq post)
          compatible match {
            case Some(prev) if samePosition && prev.inputs(i).exists(prev.unchanged(_, repo)) =>
              if (prev.editing == editing) {
                inputs += prev.inputs(i)
                prev.rows(i)
              } else {
                val next = prev.inputs(i).map(_.copy(editing = editing))
                inputs += next
                build(post, next)
              }
            case _ =>
              val next = repo.cotos.getOriginal(post).map(resolve(_, post))
              inputs += next
              build(post, next)
          }
        }.toVector
        val result = tree(built)
        if (js.typeOf(js.Dynamic.global.WeakRef) != "undefined")
          recent = Some(new WeakBatch(new Batch(posts, repo, options, day, dispatch,
            context.i18n, context.time, theme, context.databaseFolder, focus, editing, adding, inputs.result(), built,
            loading, Option.when(waiting.isEmpty)(result))))
        result
    }
  }

  private def waitingRow(post: WaitingPost, ctx: Context): VNode = {
    val label = post.nameAsCotonoma.map { name =>
      section(className := "cotonoma-label")(
        span(className := "cotonoma")(ctx.repo.nodes.get(post.postedIn.nodeId).map(PanelNodes.image(_)), name)
      )
    }
    val browser = TimelineArticle.browser(ctx)
    section(key := s"waiting:${post.postId}", className := "waiting-post flow-entry", ariaBusy := "true")(
      article(className := "coto")(
        post.error.map(e => section(className := "error")(e)),
        div(className := "body")(div(className := "content")(
          label.getOrElse(renderContent(post, false, true, ctx.uiState.getOrElse(UiState()).isDarkMode,
            ctx.i18n.text.imageViewer, browser.open))
        ))
      )
    )
  }

  private def body(input: TimelineBody): VNode = {
    onBody()
    val c = input.coto
    val send = input.dispatch
    val open = input.browser.fold[String => Unit](url => send(PaneStock.Msg.OpenBrowser(url)))(_.open)
    div(className := "content")(
      input.room.map { room =>
        section(className := "cotonoma-label")(
          a(className := "cotonoma", title := room.name,
            onClick := (e => { e.preventDefault(); send(Msg.FocusCotonoma(room)) }))(
            input.icon.map(PanelNodes.image(_)), room.name)
        )
      },
      Option.when(input.room.isEmpty || c.mediaUrl.isDefined || c.content.exists(!_.isBlank))(
        renderContent(c, input.room.isDefined, false, input.dark, input.language.text.imageViewer, open)
      )
    )
  }

  private[subparts] def renderContent(c: CotoContent, room: Boolean, expanded: Boolean,
      dark: Boolean, labels: ImageViewer.Labels, openUrl: String => Unit): VNode = {
    def text = section(className := "text-content")(
      markdown(c.content.getOrElse(""), dark, labels, openUrl)
    )
    section(className := (if (room) "coto-content cotonoma-content" else "coto-content"))(
      c.mediaUrl.map { (url, mime) =>
        section(className := "media-content")(
          Option.when(mime.startsWith("image/"))(markdown.viewer.preview(url, labels))
        )
      },
      c.summary.filter(_ => !room) match {
        case None => text
        case Some(summary) => disclosure(expanded, enqueue) { (open, set) =>
          val toggle = onClick := (e => { e.stopPropagation(); set(!_) })
          div(className := "collapsible-content")(
            section(className := "summary")(
              button(className := "content-toggle default", toggle)(
                PanelNodes.icon(if (open) "keyboard_double_arrow_up" else "keyboard_double_arrow_down")),
              span(className := "summary", toggle)(summary)),
            Option.when(open)(div(className := "details")(text)))
        }
      }
    )
  }

  // Reuse only immutable, row-independent data. Labels and click actions
  // belong to the current render, including when the language changes.
  private final class Tool(name: String, icon: String) {
    private val children = Vector(PanelNodes.icon(icon))
    private val base = Seq(key := name, className := s"default tool $name",
      dataPlacement := "left", onMouseOver := (_.stopPropagation()))
      .foldLeft(VNode.Fields())((fields, mod) => mod(fields))
    private val inactive = (disabled := true)(base)

    def apply(label: String, busy: Boolean = false)(action: => Unit): VNode = {
      val fields = if (busy) inactive else base
      val titled = if (busy && name != "pin-coto") fields else (dataTooltip := label)(fields)
      val click = onClick := (e => { e.stopPropagation(); if (!busy) action })
      VNode.Element("button", click(titled), children)
    }
  }

  private val newItoTool = new Tool("new-ito", Ito.NewIconName)
  private val selectTool = new Tool("select-check-box", "check_box_outline_blank")
  private val deselectTool = new Tool("select-check-box", "check_box")
  private val pinTool = new Tool("pin-coto", "push_pin")
  private val editTool = new Tool("edit-coto", "edit")
  private val addTool = new Tool("add-sub-coto", "add")
  private val repostTool = new Tool("repost-coto", Coto.RepostIconName)
  private val promoteTool = new Tool("promote-to-cotonoma", "drive_folder_upload")
  private val deleteTool = new Tool("delete-coto", "delete")
  private val traverseTool = new Tool("traverse", "arrow_forward")

  private def toolbar(row: TimelineArticle, stable: TimelineArticle): VNode = {
    val c = row.body.coto
    val send = row.body.dispatch
    val labels = row.body.language.text
    section(className := "coto-toolbar")(
      Option.when(row.newIto)(
        newItoTool(labels.Ito)(
          send(Modal.Msg.OpenModal(Modal.NewIto(c.id))))),
      leading(LeadingActions(row.body, row.pin, row.pinning, row.edit, row.editing), Some("leading")),
      tools(stable, Some("actions")),
      if (row.selected) deselectTool(labels.Deselect)(send(Msg.Deselect(c.id)))
      else selectTool(labels.Select)(send(Msg.Select(c.id))))
  }

  private def leadingActions(row: LeadingActions): VNode = {
    val c = row.body.coto
    val send = row.body.dispatch
    val labels = row.body.language.text
    group()(
      Option.when(row.pin)(
        pinTool(labels.Pin, row.pinning)(send(Msg.Pin(c.id)))),
      Option.when(row.edit)(
        editTool(labels.Edit, row.editing)(
          send(ModelessEditCoto.Msg.Open(c))))
    )
  }

  private def stableTools(row: TimelineArticle): VNode = {
    onTools()
    val c = row.body.coto
    val send = row.body.dispatch
    val labels = row.body.language.text
    group()(
      Option.when(row.add)(
        addTool(labels.WriteSubcoto, row.adding)(
          send(ModelessSubcoto.Msg.Open(c.id, None, None)))),
      Option.when(row.repost)(
        repostTool(labels.Repost)(
          send(Modal.Msg.OpenRepost(c.id)))),
      Option.when(row.promote)(
        promoteTool(labels.Promote)(
          send(Modal.Msg.OpenModal(Modal.Promote(c))))),
      Option.when(row.delete)(
        deleteTool(labels.Delete)(
          send(Modal.Msg.OpenModal(Modal.Confirm(
            if (row.self) labels.ConfirmDeleteCoto
            else labels.ConfirmDeleteOthersCoto(row.author),
            cotoami.repository.Root.Msg.DeleteCoto(c.id)))))),
      Option.when(row.traverse)(
        traverseTool(labels.Traverse)(
          send(SectionTraversals.Msg.OpenTraversal(c.id)))))
  }

  private def shell(row: TimelineArticle): VNode = {
    onShell()
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.article()
    val c = row.body.coto
    val send = row.body.dispatch
    val css = marubinotto.optionalClasses(Seq(
      ("coto selectable", true), ("selected", row.selected), ("being-deleted", row.deleting)))
    val stable = if (row.newIto || row.selected || row.editing)
      row.copy(newIto = false, selected = false, editing = false)
    else row
    article(className := css, onDoubleClick := (_ => send(ModelessCoto.Msg.Open(c))))(
      Option.when(row.unread)(span(className := "material-symbols font-fill unread-mark")("brightness_1")),
      Option.when(!c.isRepost)(toolbar(row, stable)),
      details(stable)
    )
  }

  private def articleDetails(row: TimelineArticle): VNode = {
    val c = row.body.coto
    val send = row.body.dispatch
    group()(
      row.repeated.map { repost =>
        section(className := "repost-header")(
          Option.when(!repost.bySelf)(
            address(className := "reposter")(repost.author.map(n => PanelNodes.profile(n)(using send)))
          ),
          span(className := "material-symbols repost-icon")("repeat"),
          repost.room.map(r => a(className := "reposted-in",
            onClick := (e => { e.preventDefault(); send(Msg.FocusCotonoma(r)) }))(r.name)),
          Option.when(repost.editable)(
            button(className := "default tool delete-repost", dataTooltip := "Undo repost",
              dataPlacement := "right", onMouseOver := (_.stopPropagation()),
              onClick := (e => {
                e.stopPropagation()
                send(Modal.Msg.OpenModal(Modal.Confirm("Are you sure you want to undo the repost?",
                  cotoami.repository.Root.Msg.DeleteCoto(repost.post.id))))
              }))(PanelNodes.icon("close"))
          )
        )
      },
      Option.when(row.parents.nonEmpty)(ul(className := "parents")(
        row.parents.map { (parent, ito, author) =>
          li(key := ito.id.uuid)(button(className := "parent default",
            onClick := (_ => send(Msg.FocusCoto(parent.id))))(
            author.map(PanelNodes.image(_, "author")), parent.abbreviate.getOrElse("")))
        })),
      header()(attributes(row), Option.when(!row.self)(
        address(className := "author")(row.author.map(n => PanelNodes.profile(n)(using send)))
      )),
      div(className := "body")(content(row.body)),
      footer()(time(className := "posted-at",
        title := row.time.formatDateTime(c.createdAt), onClick := (_.stopPropagation()))(
        row.time.display(c.createdAt))),
      div(className := "padding-bottom")(
        Option.when(row.details)(div(className := "has-details")(
          button(className := "default tool open-details", dataPlacement := "bottom",
            onMouseOver := (_.stopPropagation()),
            onClick := (e => { e.stopPropagation(); send(Msg.FocusCoto(c.id)) }))(
            PanelNodes.icon("view_headline"))
        )))
    )
  }

  private[subparts] def attributes(row: TimelineArticle): VNode = {
    val send = row.body.dispatch
    val c = row.body.coto
    div(className := "attributes")(
      ul(className := "other-cotonomas")(row.rooms.map { room =>
        li(key := room.id.uuid)(a(className := "also-posted-in",
          onClick := (e => {
            e.preventDefault()
            e.stopPropagation()
            send(Msg.FocusCotonoma(room))
          }))(room.name))
      }),
      c.dateTimeRange.map(range => button(className := "time-range default",
        title := row.time.formatDateTime(range.start), onClick := (_.stopPropagation()))(
        PanelNodes.icon("calendar_month"), span(className := "date")(row.time.formatDate(range.start)))),
      c.geolocation.map { location =>
        button(className := ("geolocation default" + (if (row.focused) " focused" else "")),
          onClick := (e => {
            e.stopPropagation()
            if (row.focused) send(SectionGeomap.Msg.FocusLocation(None))
            else send(PaneStock.Msg.FocusGeolocation(location))
          }))(PanelNodes.icon("location_on"))
      },
      Option.when(row.pinned)(div(className := "pinned", title := "Pinned")(PanelNodes.icon("push_pin"))),
      row.remote.map(n => div(className := "remote-node-icon",
        title := row.body.language.text.Coto_inRemoteNode(n.name),
        onClick := (_ => send(ModelessNodeProfile.Msg.Open(n.id))))(PanelNodes.image(n)))
    )
  }
}
