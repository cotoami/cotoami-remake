package cotoami.subparts

import scala.util.chaining._

import org.scalajs.dom
import org.scalajs.dom.HTMLElement

import cats.effect.IO

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.vdom.html as v
import marubinotto.optionalClasses
import marubinotto.fui.Cmd
import marubinotto.components.{toolButton, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma, Id, Ito, Siblings, UiState}
import cotoami.subparts.modeless.ModelessCoto
import cotoami.subparts.pins._

object SectionPins {

  sealed trait Layout {
    def name: String
    def displaysCotonomaContent: Boolean
  }

  object Layout {
    case object Document extends Layout {
      override def name = toString()
      override def displaysCotonomaContent: Boolean = true
    }

    case object Columns extends Layout {
      override def name = toString()
      override def displaysCotonomaContent: Boolean = false
    }

    case class Masonry(columnWidth: Int = 300) extends Layout {
      override def name = "Masonry"
      override def toString(): String = s"$name:$columnWidth"
      override def displaysCotonomaContent: Boolean = true
    }

    val variantNames =
      Seq(Document.toString, Columns.toString, classOf[Masonry].getSimpleName)

    def fromString(s: String): Option[Layout] = s match {
      case "Document"                    => Some(Document)
      case "Columns"                     => Some(Columns)
      case "Masonry"                     => Some(Masonry())
      case m if m.startsWith("Masonry:") =>
        m.stripPrefix("Masonry:").toIntOption.map(Masonry(_))
      case _ => None
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.SectionPinsMsg(this)
  }

  object Msg {
    case class SwitchLayout(cotonoma: Id[Cotonoma], layout: Layout) extends Msg
    case class SetMasonryColumnWidth(cotonoma: Id[Cotonoma], columnWidth: Int)
        extends Msg
    case class ScrollToPin(pin: Ito) extends Msg
  }

  def update(msg: Msg)(using
      context: Context
  ): (Option[UiState], Cmd[AppMsg]) = {
    val default = (context.uiState, Cmd.none)
    msg match {
      case Msg.SwitchLayout(cotonoma, layout) =>
        context.uiState
          .map(_.setPinsLayout(cotonoma, layout).pipe { state =>
            default.copy(_1 = Some(state), _2 = state.save)
          })
          .getOrElse(default)

      case Msg.SetMasonryColumnWidth(cotonoma, columnWidth) =>
        context.uiState
          .map(_.setPinsLayout(cotonoma, Layout.Masonry(columnWidth)).pipe {
            state => default.copy(_1 = Some(state), _2 = state.save)
          })
          .getOrElse(default)

      case Msg.ScrollToPin(pin) =>
        default.copy(
          _2 = Cmd(
            IO {
              dom.document.getElementById(elementIdOfPin(pin)) match {
                case element: HTMLElement =>
                  element.scrollIntoView(true)
                case _ => ()
              }
              None
            }
          )
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  final val PinsBodyId = "pins-body"

  private[subparts] def view(ui: UiState, lists: ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Option[marubinotto.vdom.VNode] = for {
    items <- context.repo.pins
    (room, coto) <- context.repo.currentCotonomaPair
  } yield {
    val layout = ui.pinsLayout(room.id).getOrElse(Layout.Document)
    val (focused, pinned) = context.repo.superCotonomasOfStock
    def parents(css: String, rooms: Seq[Cotonoma]) = v.ul(v.className := css)(
      rooms.map(r => v.li(v.key := r.id.uuid)(PanelNodes.link(r))))
    val text = context.i18n.text
    val choices = Seq(
      (Layout.Document, "view_agenda", text.SectionPins_layout_document),
      (Layout.Columns, "view_column", text.SectionPins_layout_columns),
      (Layout.Masonry(), "browse", text.SectionPins_layout_masonry))
    v.section(v.className := ("pins header-and-body fill" +
      (if (context.repo.cotos.isSelecting(coto.id)) " selected" else "")))(
      v.header()(lists.toolbar(coto), v.section(v.className := "title")(
        v.span(v.className := "current-cotonoma-name",
          v.onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(coto))))(
          context.repo.nodes.get(room.nodeId).map(PanelNodes.image(_)), room.name)),
        v.section(v.className := "layout-switch")(choices.map { (choice, icon, tip) =>
          val selected = choice.name == layout.name
          PanelNodes.tool(layoutClasses(choice, selected), icon, tip, selected)(
            dispatch(Msg.SwitchLayout(room.id, choice)))
        })),
      v.div(v.id := PinsBodyId, v.className := s"body ${layout.name.toLowerCase()}-layout")(
        ScrollArea.view(v.group()(
          Option.when(layout.displaysCotonomaContent)(v.group()(
            Option.when(focused.nonEmpty || pinned.nonEmpty)(
              v.section(v.className := "super-cotonomas")(parents("of-focused", focused), parents("of-pinned", pinned))),
            lists.roomDescription(coto).map(body => v.div(v.className := "cotonoma-content",
              v.onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(coto))))(body)))),
          layout match {
            case Layout.Document => DocumentLayout.view(items, lists)
            case Layout.Columns => lists.pinsView(items, true)
            case Layout.Masonry(width) =>
              v.section(v.className := "pinned-cotos siblings masonry-layout")(
                v.div(v.className := "column-width-slider")(
                  v.input(v.`type` := "range", v.min := MasonryLayout.MinColumnWidth.toString,
                    v.max := MasonryLayout.MaxColumnWidth.toString, v.value := width.toString,
                    v.onInput := (e => e.currentTarget.asInstanceOf[dom.html.Input].value.toIntOption.foreach(
                      n => dispatch(Msg.SetMasonryColumnWidth(room.id, n)))))),
                v.div(v.className := "pinned-sibling-groups")(items.groupsInOrder.map { group =>
                  v.section(v.key := group.nodeId.uuid,
                    v.className := (if (group.isMain) "sibling-group" else "sibling-group in-other-nodes"))(
                    context.repo.nodes.get(group.nodeId).filter(_ => !group.isMain).map(node =>
                      v.div(v.className := "ito-node")(PanelNodes.profile(node))),
                    marubinotto.components.Masonry.view(width, group.eachWithOrderContext.map {
                      (edge, child, order) => edge.id.uuid -> lists.pinned(edge, child, order, false)
                    }.toVector))
                }))
          }), viewportClass = "scrollable-pins")))
  }

  def apply(
      uiState: UiState
  )(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): Option[ReactNode] = {
    (context.repo.pins, context.repo.currentCotonomaPair) match {
      case (Some(pins), Some(cotonoma)) =>
        Some(sectionPins(pins, uiState, cotonoma))
      case _ => None
    }
  }

  private def sectionPins(
      pins: Siblings,
      uiState: UiState,
      currentCotonoma: (Cotonoma, Coto)
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val (cotonoma, cotonomaCoto) = currentCotonoma
    val layout = uiState.pinsLayout(cotonoma.id).getOrElse(Layout.Document)
    section(
      className := optionalClasses(
        Seq(
          ("pins", true),
          ("header-and-body", true),
          ("fill", true),
          ("selected", context.repo.cotos.isSelecting(cotonomaCoto.id))
        )
      )
    )(
      header(cotonoma, cotonomaCoto, layout),
      div(
        className := s"body ${layout.name.toLowerCase()}-layout",
        id := PinsBodyId
      )(
        ScrollArea(scrollableClassName = Some("scrollable-pins"))(
          Option.when(layout.displaysCotonomaContent) {
            Fragment(
              sectionSuperCotonomas(),
              sectionCotonomaContent(cotonomaCoto)
            )
          },
          layout match {
            case Layout.Document =>
              DocumentLayout(
                pins = pins,
                viewportId = PinsBodyId,
                context = context,
                dispatch = dispatch
              )

            case Layout.Columns =>
              sectionPinnedCotos(pins) { subCotos =>
                ScrollArea(className = Some("scrollable-sub-cotos"))(
                  cotoami.subparts.pins.sectionSubCotos(subCotos)
                )
              }

            case Layout.Masonry(columnWidth) =>
              MasonryLayout(pins, cotonoma.id, columnWidth)
          }
        )
      )
    )
  }

  private def header(
      cotonoma: Cotonoma,
      cotonomaCoto: Coto,
      layout: Layout
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    marubinotto.react.html.header()(
      ToolbarCoto(cotonomaCoto),
      section(className := "title")(
        span(
          className := "current-cotonoma-name",
          onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(cotonomaCoto)))
        )(
          context.repo.nodes.get(cotonoma.nodeId).map(PartsNode.imgNode(_)),
          cotonoma.name
        )
      ),
      layoutSwitch(cotonoma, layout)
    )

  private[subparts] def layoutSwitch(cotonoma: Cotonoma, layout: Layout)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val text = context.i18n.text
    val choices = Seq(
      (Layout.Document, "view_agenda", text.SectionPins_layout_document),
      (Layout.Columns, "view_column", text.SectionPins_layout_columns),
      (Layout.Masonry(), "browse", text.SectionPins_layout_masonry)
    )
    if (PanelBuild.navigation) {
      val buttons = choices.map { case (choice, symbol, tip) =>
        val selected = choice.name == layout.name
        PanelNodes.tool(layoutClasses(choice, selected), symbol, tip, selected)(
          dispatch(Msg.SwitchLayout(cotonoma.id, choice))
        )
      }
      PanelNodes.sectionHost(("layout-switch", v.group()(buttons)))
    } else
      section(className := "layout-switch")(
        choices.map { case (choice, symbol, tip) =>
          buttonLayout(cotonoma.id, choice, layout, symbol, tip)
        }*
      )
  }

  private def layoutClasses(layout: Layout, selected: Boolean) =
    optionalClasses(Seq((s"layout-${layout.name.toLowerCase()}", true), ("selected", selected)))

  private[subparts] def sectionSuperCotonomas()(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val (ofFocused, ofPinned) = context.repo.superCotonomasOfStock
    Option.when(!ofFocused.isEmpty || !ofPinned.isEmpty) {
      if (PanelBuild.navigation) {
        def list(css: String, rooms: Seq[Cotonoma]) =
          v.ul(v.className := css)(
            rooms.map(room => v.li(v.key := room.id.uuid)(PanelNodes.link(room)))
          )
        PanelNodes.sectionHost(("super-cotonomas", v.group()(
          list("of-focused", ofFocused), list("of-pinned", ofPinned)
        )))
      } else section(className := "super-cotonomas")(
        ul(className := "of-focused")(
          ofFocused.map(liSuperCotonoma)*
        ),
        ul(className := "of-pinned")(
          ofPinned.map(liSuperCotonoma)*
        )
      )
    }
  }

  private def liSuperCotonoma(
      cotonoma: Cotonoma
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    li(key := cotonoma.id.uuid)(
      a(
        className := "cotonoma",
        title := cotonoma.name,
        onClick := (e => {
          e.preventDefault()
          dispatch(AppMsg.FocusCotonoma(cotonoma))
        })
      )(
        PartsCotonoma.cotonomaLabel(cotonoma)
      )
    )

  private def sectionCotonomaContent(
      cotonomaCoto: Coto
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    PartsCoto.sectionCotonomaContent(cotonomaCoto).map(
      div(
        className := "cotonoma-content",
        onDoubleClick := (_ => dispatch(ModelessCoto.Msg.Open(cotonomaCoto)))
      )(_)
    )

  private def buttonLayout(
      cotonomaId: Id[Cotonoma],
      layout: Layout,
      currentLayout: Layout,
      symbol: String,
      tip: String
  )(using dispatch: Into[AppMsg] => Unit): ReactNode = {
    val selected = layout.name == currentLayout.name
    toolButton(
      symbol = symbol,
      tip = Some(tip),
      classes = layoutClasses(layout, selected),
      disabled = selected,
      onClick = _ => dispatch(Msg.SwitchLayout(cotonomaId, layout))
    )
  }
}
