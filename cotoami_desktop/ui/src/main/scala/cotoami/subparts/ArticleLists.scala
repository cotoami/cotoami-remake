package cotoami.subparts

import cotoami.{Context, Into, Msg}
import cotoami.models.*
import cotoami.subparts.modeless.{ModelessCoto, ModelessEditCoto, ModelessSubcoto}
import marubinotto.components.MotionList
import marubinotto.react.{FunctionalComponent, ReactNode, VDomHost}
import marubinotto.vdom.{VNode, html as v}
import org.scalajs.dom

private[subparts] object ArticleLists {
  def current(using context: Context, dispatch: Into[Msg] => Unit): Option[ArticleLists] =
    dispatch match {
      case cotoami.Main.AppDispatch(_, Some(view)) if PanelBuild.lists =>
        Some(new ArticleLists(view))
      case _ => None
    }

  // Keep the article itself as the direct child of each FLIP target.
  case class Article(css: String, open: () => Unit, children: VNode)
  val host = FunctionalComponent[Article] { props =>
    import marubinotto.react.html.*
    article(className := props.css, onDoubleClick := (_ => props.open()),
      ref := VDomHost.useHost[dom.HTMLElement](props.children))()
  }
}

private[subparts] final class ArticleLists(view: TimelineView)(
    using context: Context, dispatch: Into[Msg] => Unit
) {
  import v.*
  private val repo = context.repo
  private lazy val resolve = new TimelineArticle.Resolver(context, dispatch,
    SectionTimeline.Options(), java.time.LocalDate.now(context.time.zone),
    context.modeless.isOpen(ModelessEditCoto.DialogId),
    context.modeless.isOpen(ModelessSubcoto.DialogId))

  private def css(row: TimelineArticle, extra: String) =
    marubinotto.optionalClasses(Seq("coto selectable" -> true,
      "selected" -> row.selected, "being-deleted" -> row.deleting, extra -> extra.nonEmpty))

  private def toolbar(c: Coto) = {
    val controls = ToolbarCoto.controls(c)
    Option.when(controls.nonEmpty)(section(className := "coto-toolbar")(controls.map(_.view)))
  }

  private def author(row: TimelineArticle) = Option.when(!row.self)(
    address(className := "author")(row.author.map(PanelNodes.profile)))

  private def parents(row: TimelineArticle, search: Boolean, exclude: Option[Ito] = None) = {
    val links = row.parents.filterNot(x => exclude.exists(_.id == x._2.id))
    Option.when(links.nonEmpty)(ul(className := "parents")(links.map { (parent, edge, node) =>
      li(key := edge.id.uuid)(button(className := "parent default", onClick := (_ =>
        if (search) dispatch(ModelessCoto.Msg.Open(parent))
        else dispatch(SectionTraversals.Msg.OpenTraversal(parent.id))
      ))(node.filter(_ => search).map(PanelNodes.image(_, "author")), parent.abbreviate.getOrElse("")))
    }))
  }

  def search(model: PaneSearch.Model): VNode =
    marubinotto.components.ScrollArea.view(group()(
      model.cotos(repo).map { c =>
        val row = resolve(c, c)
        section(key := c.id.uuid, className := "coto flow-entry")(
          article(className := css(row, ""), onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(c))))(
            toolbar(c), parents(row, true), header()(view.attributes(row), author(row)),
            div(className := "body")(view.content(row.body)),
            footer()(time(className := "posted-at", title := row.time.formatDateTime(c.createdAt),
              onClick := (_.stopPropagation()))(row.time.display(c.createdAt))),
            Option.when(row.details)(div(className := "has-details")(
              DetailTool("view_headline", "open-details", action = () => dispatch(ModelessCoto.Msg.Open(c))).view))
          )
        )
      },
      div(key := "more", className := "more", ariaBusy := model.loading.toString)()
    ), Some(() => dispatch(PaneSearch.Msg.FetchMore)))

  def preview(c: Coto): VNode = {
    val input = resolve(c, c).body
    val browser = TimelineArticle.browser(context)
    div(className := "content")(
      input.room.map(room => section(className := "cotonoma-label")(
        span(className := "cotonoma")(input.icon.map(PanelNodes.image(_)), room.name))),
      Option.when(input.room.isEmpty || c.mediaUrl.isDefined || c.content.exists(!_.isBlank))(
        view.renderContent(c, input.room.isDefined, false, input.dark,
          input.language.text.imageViewer, browser.open))
    )
  }

  def editorPreview(source: String): VNode = view.editorPreview(source)

  def embedded(c: Coto, withAuthor: Boolean = true): VNode =
    article(className := "coto embedded")(
      Option.when(withAuthor)(header()(author(resolve(c, c)))),
      div(className := "body")(marubinotto.components.ScrollArea.view(preview(c)))
    )

  def roomDescription(c: Coto): Option[VNode] =
    Option.when(c.mediaUrl.isDefined || c.content.exists(!_.isBlank)) {
      val input = resolve(c, c).body
      view.renderContent(c, true, false, input.dark, input.language.text.imageViewer,
        TimelineArticle.browser(context).open)
    }

  def selection(cotos: Seq[Coto]): ReactNode =
    MotionList(selectionRows(cotos), cotos.map(_.id.uuid).toVector, sectionClass = Some("selected-cotos"))

  def selectionView(cotos: Seq[Coto]): VNode =
    MotionList.section("selected-cotos", selectionRows(cotos), cotos.map(_.id.uuid).toVector)

  private def selectionRows(cotos: Seq[Coto]): VNode =
    group()(cotos.map { c =>
      article(key := c.id.uuid, attr("data-flip-id") := c.id.uuid, className := "coto")(
        header()(DetailTool("check_box", "deselect", Some("Deselect"), "right",
          action = () => dispatch(Msg.Deselect(c.id))).view), preview(c))
    })

  private def edgeButton(edge: Ito, pin: Boolean): VNode = {
    val editable = repo.nodes.canEdit(edge)
    val labels = context.i18n.text
    def edit(): Unit = if (editable) dispatch(Modal.Msg.OpenModal(Modal.EditIto(edge)))
    val tool = DetailTool(if (pin) "push_pin" else "subdirectory_arrow_right",
      if (pin) "edit-pin" else "edit-ito",
      Option.when(editable)(if (pin) labels.Ito_editPin else labels.Ito_editIto),
      "right", !editable, () => edit())
    div(className := ("ito-container" + (if (edge.description.isDefined) " with-description" else "")))(
      div(className := ((if (pin) "pin" else "subcoto-ito") + " ito" + (if (editable) " editable" else "")))(
        tool.view, edge.description.map(text => section(className := "description",
          onClick := (e => { e.stopPropagation(); edit() }))(text))))
  }

  private def reorder(edge: Ito, order: OrderContext) =
    Option.when(repo.nodes.canEditItosIn(edge.nodeId)) {
      val busy = repo.reordering.contains(edge.sourceCotoId)
      section(className := "reorder-toolbar")(
        ToolbarReorder.controls(edge, order, busy).map(_.view),
        Option.when(busy)(span(className := "reordering", ariaBusy := "true")()))
    }

  def graph(c: Coto, extra: String, pin: Option[(Ito, OrderContext)]): ReactNode = {
    val row = resolve(c, c)
    ArticleLists.host(ArticleLists.Article(css(row, extra), () => dispatch(ModelessCoto.Msg.Open(c)),
      group()(pin.map(pair => edgeButton(pair._1, true)), toolbar(c),
        pin.map((edge, order) => group()(reorder(edge, order), parents(row, false, Some(edge)))),
        Option.when(pin.isEmpty)(header()(author(row))),
        div(className := "body")(view.content(row.body)), footer()(view.attributes(row)))))
  }

  def children(siblings: Siblings,
      traversal: Option[(SectionTraversals.Traversal, Int, Option[Int])]): ReactNode = {
    siblingRows(siblings, "sub-cotos") { (edge, c, order) =>
      val traversed = traversal.exists((t, _, step) => t.traversed(step, c.id))
      div(key := edge.id.uuid, attr("data-flip-id") := edge.id.uuid,
        className := (if (traversed) "sub-coto traversed" else "sub-coto"))(
        Option.when(!traversed) {
          val row = resolve(c, c)
          article(className := css(row, "sub-coto"),
            onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(c))))(
            toolbar(c), reorder(edge, order), edgeButton(edge, false), parents(row, false, Some(edge)),
            div(className := "body")(view.content(row.body), Option.when(row.details)(
              traversal match {
                case Some((_, index, step)) => div(className := "traverse")(
                  DetailTool("arrow_downward", "traverse", action = () =>
                    dispatch(SectionTraversals.Msg.Step(index, step.fold(0)(_ + 1), c.id))).view)
                case None => div(className := "has-itos")(
                  DetailTool("arrow_forward", "open-traversal", action = () =>
                    dispatch(SectionTraversals.Msg.OpenTraversal(c.id))).view)
              })),
            footer()(view.attributes(row)))
        })
    }
  }

  def toc(siblings: Siblings): ReactNode =
    siblingRows(siblings, "") { (edge, c, _) =>
      div(key := edge.id.uuid, attr("data-flip-id") := edge.id.uuid,
        id := s"toc-${pins.elementIdOfPin(edge)}", className := "toc-entry")(
        button(className := "default", onClick := (_ => dispatch(SectionPins.Msg.ScrollToPin(edge))))(
          if (c.isCotonoma) span(className := "cotonoma")(
            repo.nodes.get(c.nodeId).map(PanelNodes.image(_)), c.nameAsCotonoma.getOrElse(""))
          else c.abbreviate.getOrElse("")))
    }

  private def siblingRows(siblings: Siblings, css: String)(
      render: (Ito, Coto, OrderContext) => VNode
  ): ReactNode = {
    import marubinotto.react.html as r
    r.section(r.className := s"siblings $css")(
      siblings.groupsInOrder.map { siblingsGroup =>
        val items = siblingsGroup.eachWithOrderContext.toVector
        r.section(r.key := siblingsGroup.nodeId.uuid,
          r.className := (if (siblingsGroup.isMain) "sibling-group" else "sibling-group in-other-nodes"))(
          Option.when(!siblingsGroup.isMain)(repo.nodes.get(siblingsGroup.nodeId).map(n =>
            r.div(r.className := "ito-node")(PartsNode.spanNode(n)))),
          MotionList(group()(items.map(render.tupled)), items.map(_._1.id.uuid), sectionClass = Some("siblings-in-group"))
        )
      }*
    )
  }
}
