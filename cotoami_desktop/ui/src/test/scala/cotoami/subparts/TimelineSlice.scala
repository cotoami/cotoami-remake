package cotoami.subparts

import cotoami.Msg
import cotoami.models.{Coto, Ito, UiState}
import cotoami.subparts.modeless.{ModelessEditCoto, ModelessSubcoto, ModelessNodeProfile}
import marubinotto.examples.Driver
import marubinotto.vdom.*
import html.*

private[subparts] final class TimelineSlice(experiment: String = "eager") {
  val queue = Driver[String](s => sys.error(s))
  val markdown = TimelineMarkdown(queue)
  private val disclosure = Local.Kind[Boolean]()

  private val mountedBody = Memo.Kind[SectionTimeline.Row](_.sameContent(_))(body)
  private val mountedArticle = Memo.Kind[SectionTimeline.Row](_.reusable(_)) { row =>
    view(row, if (experiment == "nested") mountedBody(row) else body(row))
  }
  private val projected = Memo.Kind[SectionTimeline.Row](TimelineProjection.equal) { row =>
    view(row, mountedBody(row))
  }

  // Test-only construction experiment. A slice belongs to one synchronous
  // root lifetime. Never publish this cache across speculative React renders.
  private case class Entry(row: SectionTimeline.Row, node: VNode)
  private var previous = Map.empty[String, Entry]
  def retained: Int = previous.size
  def reset(): Unit = previous = Map.empty

  def apply(frame: TimelineReplay.Frame): VNode = {
    val next = Map.newBuilder[String, Entry]
    val result = div(className := "posts")(frame.rows.map { (id, resolved) =>
      section(key := id, className := "post flow-entry", attr("data-flip-id") := id)(
        resolved.map { row =>
          def reuse(equal: (SectionTimeline.Row, SectionTimeline.Row) => Boolean)
              (build: => VNode): VNode = {
            val entry = previous.get(id).filter(e => equal(e.row, row))
              .getOrElse(Entry(row, build))
            next += id -> entry
            entry.node
          }
          experiment match {
            case "inner" => view(row, mountedBody(row))
            case "outer" | "nested" => mountedArticle(row)
            case "project" => projected(TimelineProjection.project(row))
            case "row" => reuse(_.reusable(_))(view(row, body(row)))
            case "body" => view(row, reuse(_.sameContent(_))(body(row)))
            case _ => view(row, body(row))
          }
        })
    })
    previous = next.result()
    result
  }

  private def view(row: SectionTimeline.Row, content: => VNode): VNode = {
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.article()
    val c = row.coto
    val ctx = row.context
    val repo = ctx.repo
    val send = row.dispatch
    val selected = repo.cotos.isSelecting(c.id)
    val labels = ctx.i18n.text
    def tool(name: String, label: String, icon: String, busy: Boolean = false)
        (action: => Unit) =
      button(key := name, className := s"default tool $name", disabled := busy,
        attr("data-placement") := "left",
        (if (busy) identity[VNode.Fields] else attr("data-tooltip") := label),
        onClick := (e => { e.stopPropagation(); action }))(
        span(className := "material-symbols ")(icon))

    val classes = "coto selectable" + (if (selected) " selected" else "") +
      (if (repo.beingDeleted(c.id)) " being-deleted" else "")
    val parents = if (row.options.showItoTraversalParts) repo.parentsOf(c.id) else Seq.empty
    val rooms = c.postedInIds.filterNot(id => repo.cotonomas.focusedId.contains(id))
      .flatMap(repo.cotonomas.get).reverse
    article(className := classes)(
      section(className := "coto-toolbar")(
        Option.when(repo.cotos.anySelected && !selected && repo.canEditItos)(
          tool("new-ito", labels.Ito, Ito.NewIconName)(
            send(Modal.Msg.OpenModal(Modal.NewIto(c.id))))),
        Option.when(repo.canPin(c.id))(
          tool("pin-coto", labels.Pin, "push_pin", repo.beingPinned(c.id))(send(Msg.Pin(c.id)))),
        Option.when(repo.nodes.canEdit(c))(
          tool("edit-coto", labels.Edit, "edit", ctx.modeless.isOpen(ModelessEditCoto.DialogId))(
            send(ModelessEditCoto.Msg.Open(c)))),
        Option.when(repo.canEditItos || repo.nodes.canEditItosIn(c.nodeId))(
          tool("add-sub-coto", labels.WriteSubcoto, "add", ctx.modeless.isOpen(ModelessSubcoto.DialogId))(
            send(ModelessSubcoto.Msg.Open(c.id, None, None)))),
        Option.when(repo.canRepost(c.id))(
          tool("repost-coto", labels.Repost, Coto.RepostIconName)(
            Modal.Repost(c, repo).foreach(m => send(Modal.Msg.OpenModal(m))))),
        Option.when(repo.nodes.canPromote(c))(
          tool("promote-to-cotonoma", labels.Promote, "drive_folder_upload")(
            send(Modal.Msg.OpenModal(Modal.Promote(c))))),
        Option.when(repo.nodes.canDelete(c) && !c.isCotonoma && repo.nodes.isSelf(c.postedById))(
          tool("delete-coto", labels.Delete, "delete")(
            send(Modal.Msg.OpenModal(Modal.Confirm(labels.ConfirmDeleteCoto,
              cotoami.repository.Root.Msg.DeleteCoto(c.id)))))),
        Option.when(repo.itos.anyIto(c.id))(
          tool("traverse", labels.Traverse, "arrow_forward")(
            send(SectionTraversals.Msg.OpenTraversal(c.id)))),
        if (selected) tool("select-check-box", labels.Deselect, "check_box")(send(Msg.Deselect(c.id)))
        else tool("select-check-box", labels.Select, "check_box_outline_blank")(send(Msg.Select(c.id)))),
      Option.when(row.post.isRepost)(section(className := "repost-header")("repeat")),
      Option.when(parents.nonEmpty)(Tag("ul")(className := "parents")(
        parents.map { (parent, ito) =>
          Tag("li")(key := ito.id.uuid)(button(className := "parent default",
            onClick := (_ => send(Msg.FocusCoto(parent.id))))(parent.abbreviate.getOrElse("")))
        })),
      Tag("header")()(div(className := "attributes")(
        Tag("ul")(className := "other-cotonomas")(rooms.toVector.map { room =>
          Tag("li")(key := room.id.uuid)(Tag("a")(className := "also-posted-in",
            onClick := (e => {
              e.preventDefault()
              e.stopPropagation()
              send(Msg.FocusCotonoma(room))
            }))(room.name))
        }),
        c.geolocation.map { location =>
          val focused = ctx.geomap.isFocusing(location)
          button(className := ("geolocation default" + (if (focused) " focused" else "")),
            onClick := (e => {
              e.stopPropagation()
              if (focused) send(SectionGeomap.Msg.FocusLocation(None))
              else send(PaneStock.Msg.FocusGeolocation(location))
            }))(span(className := "material-symbols ")("location_on"))
        },
        Option.when(repo.pinned(c.id))(div(className := "pinned")("push_pin"))),
        Option.when(!repo.nodes.isSelf(c.postedById))(Tag("address")(className := "author")(
          repo.nodes.get(c.postedById).map { node =>
            span(className := "node", onClick := (_ => send(ModelessNodeProfile.Msg.Open(node.id))))(
              Tag("img")(className := "node-icon ", attr("alt") := node.name, attr("src") := node.iconUrl)(),
              span(className := "name")(node.name))
          }))),
      div(className := "body")(div(className := "content")(
        section(className := "coto-content")(
          c.mediaUrl.collect { case (url, mime) if mime.startsWith("image/") =>
            section(className := "media-content", key := url)(
              markdown.viewer.previewUrl("zoomable-image", url, true, Some("Image content"), "media-image"))
          }, content))),
      Tag("footer")()(Tag("time")(className := "posted-at",
        attr("title") := ctx.time.formatDateTime(c.createdAt), onClick := (_.stopPropagation()))(
        ctx.time.display(c.createdAt))),
      div(className := "padding-bottom")(
        Option.when(row.options.showItoTraversalParts && repo.itos.anyFrom(c.id))(
          div(className := "has-details")(
            tool("open-details", "", "view_headline")(send(Msg.FocusCoto(c.id)))))))
  }

  private def body(row: SectionTimeline.Row): VNode = {
    val c = row.coto
    val ctx = row.context
    val send = row.dispatch
    val dark = ctx.uiState.getOrElse(UiState()).isDarkMode
    def text = section(className := "text-content")(
      markdown(c.content.getOrElse(""), dark,
        url => send(PaneStock.Msg.OpenBrowser(url))))
    c.summary match {
      case None => text
      case Some(summary) => disclosure(false, queue.local) { (open, set) =>
        val toggle = onClick := (e => { e.stopPropagation(); set(!_) })
        div(className := "collapsible-content")(
          section(className := "summary")(
            button(className := "content-toggle default", toggle)(
              span(className := "material-symbols ")(
                if (open) "keyboard_double_arrow_up" else "keyboard_double_arrow_down")),
            span(className := "summary", toggle)(summary)),
          Option.when(open)(div(className := "details")(text)))
      }
    }
  }
}
