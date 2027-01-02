package cotoami.subparts.modeless

import scala.annotation.unused

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import marubinotto.vdom.html as v
import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.fui.{Browser, Cmd}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.subparts.SectionGeomap
import cotoami.subparts.PartsNode

object ModelessGeomap {

  val DialogId = ModelessDialogId.Geomap

  case class Model()

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessGeomapMsg(this)
  }

  object Msg {
    case object Open extends Msg
    case object Focus extends Msg
    case object Close extends Msg
  }

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open  => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close => Some(ModelessDialogOrder.Action.Close)
    }

  def open: Cmd.One[AppMsg] =
    Browser.send(Msg.Open.into)

  def close: Cmd.One[AppMsg] =
    Browser.send(Msg.Close.into)

  def update(msg: Msg, model: Option[Model]): (Option[Model], Cmd[AppMsg]) =
    msg match {
      case Msg.Open  => (Some(Model()), Cmd.none)
      case Msg.Focus => (model, Cmd.none)
      case Msg.Close => (None, Cmd.none)
    }

  def apply(@unused model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    if (PanelBuild.dialogs)
      layer((context.modeless.dialogZIndex(DialogId), panel))
    else ModelessDialogFrame(
      dialogClasses = Seq("modeless-geomap" -> true),
      title = dialogTitle,
      onClose = () => dispatch(Msg.Close),
      onFocus = () => dispatch(Msg.Focus),
      zIndex = context.modeless.dialogZIndex(DialogId),
      initialWidth = "min(960px, calc(100vw - 32px))",
      initialHeight = "min(680px, calc(100vh - 48px))"
    )(
      SectionGeomap(context.geomap)
    )

  private lazy val layer = marubinotto.react.FunctionalComponent[(Int, marubinotto.vdom.VNode)] {
    case (order, view) =>
      div(className := "modeless-dialog-layer", style := scala.scalajs.js.Dynamic.literal(zIndex = order),
        ref := marubinotto.react.VDomHost.useHost[org.scalajs.dom.html.Div](view))()
  }

  private[subparts] def panel(using context: Context, dispatch: Into[AppMsg] => Unit) = {
    val title = focused match {
          case Some((room, node)) => v.group()(
            v.span(v.className := "title-icon")(PanelNodes.image(node)),
            v.span(v.className := "cotonoma-name")(room.name)
          )
          case None => v.span(v.className := "title-icon")(PanelNodes.icon("public"))
        }
    ModelessDialogFrame.measuredPanel("modeless-geomap", title,
      ("min(960px, calc(100vw - 32px))", "min(680px, calc(100vh - 48px))"),
      () => dispatch(Msg.Focus), () => dispatch(Msg.Close))(SectionGeomap.view(context.geomap))
  }

  private def focused(using context: Context) =
    context.repo.cotonomas.focused.flatMap(cotonoma =>
      context.repo.nodes.get(cotonoma.nodeId).map(node => (cotonoma, node))
    )

  private def dialogTitle(using context: Context): ReactNode =
    focused match {
      case Some((cotonoma, node)) =>
        Fragment(
          span(className := "title-icon")(PartsNode.imgNode(node)),
          span(className := "cotonoma-name")(cotonoma.name)
        )
      case None =>
        span(className := "title-icon")(materialSymbol("public"))
    }
}
