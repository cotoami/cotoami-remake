package cotoami.subparts.modals

import scala.util.chaining._
import marubinotto.react.{FunctionalComponent, ReactNode, VDomHost}
import marubinotto.vdom.html as v
import marubinotto.react.html._

import marubinotto.fui.Cmd
import marubinotto.components.{toolButton, Flipped, Flipper, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.Coto
import cotoami.repository.Cotos
import cotoami.subparts.{Modal, PanelBuild, PartsCoto}

object ModalSelection {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(enableClear: Boolean = true)

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.SelectionMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object Clear extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cotos, Cmd[AppMsg]) =
    msg match {
      case Msg.Clear =>
        (
          model,
          context.repo.cotos.clearSelection,
          Cmd.Batch(
            Modal.close(classOf[Modal.Selection]),
            Modal.close(classOf[Modal.NewIto])
          )
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[subparts] def spec(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    val cotos = context.repo.cotos
    val text = context.i18n.text
    Modal.Dialog("selection", "check_box", s"${text.ModalSelection_title} (${cotos.selectedIds.size})",
      v.group()(
        ScrollArea.view(lists.selectionView(cotos.selected), className = "selected-cotos"),
        Option.when(model.enableClear)(
          v.div(v.className := "buttons")(clearButton(text.ModalSelection_clear)))
      ), Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.Selection]))))
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val cotos = context.repo.cotos
    val title = s"${context.i18n.text.ModalSelection_title} (${cotos.selectedIds.size})"
    Modal.shell(
      dialogClasses = "selection",
      closeButton = Some((classOf[Modal.Selection], dispatch))
    )(
      if (PanelBuild.selection) heading(title)
      else h1()(Modal.spanTitleIcon("check_box"), title)
    )(
      div(className := "dialog-body")(
        previews(cotos),
        Option.when(model.enableClear)(actions(context.i18n.text.ModalSelection_clear))
      )
    )
  }

  private lazy val heading = FunctionalComponent[String] { title =>
    val view = v.group()(
      v.span(v.className := "title-icon")(
        v.span(v.className := "material-symbols")("check_box")
      ),
      title
    )
    h1(ref := VDomHost.useHost[org.scalajs.dom.html.Element](view))()
  }

  private def clearButton(label: String)(using dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode =
    v.button(
        v.`type` := "button",
        v.className := "cancel contrast outline",
        v.onClick := (_ => dispatch(Msg.Clear.into))
      )(label)

  private def actions(label: String)(using dispatch: Into[AppMsg] => Unit): ReactNode =
    if (PanelBuild.selection) VDomHost("buttons", clearButton(label))
    else
      div(className := "buttons")(
        button(
          `type` := "button",
          className := "cancel contrast outline",
          onClick := (_ => dispatch(Msg.Clear.into))
        )(label)
      )

  private def previews(cotos: Cotos)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    ScrollArea(className = Some("selected-cotos"))(
      cotoami.subparts.ArticleLists.current.map(_.selection(cotos.selected)).getOrElse {
        Flipper(
          element = "section",
          className = "selected-cotos",
          flipKey = cotos.selectedIds.length.toString()
        )(
          cotos.selected.map(coto =>
            Flipped(key = coto.id.uuid, flipId = coto.id.uuid)(
              articleCoto(coto)
            ): ReactNode
          )
        )
      }
    )

  private def articleCoto(coto: Coto)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    article(className := "coto")(
      header()(
        toolButton(
          classes = "deselect",
          symbol = "check_box",
          tip = Some("Deselect"),
          tipPlacement = "right",
          onClick = _ => dispatch(AppMsg.Deselect(coto.id))
        )
      ),
      PartsCoto.divContentPreview(coto)
    )
}
