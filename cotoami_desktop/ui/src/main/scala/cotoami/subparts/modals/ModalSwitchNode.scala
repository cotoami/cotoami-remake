package cotoami.subparts.modals

import marubinotto.fui.toCmd

import scala.util.chaining._
import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import marubinotto.components.materialSymbol

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.backend.{ErrorJson, InitialDataset}
import cotoami.subparts.{Modal, PartsNode}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModalSwitchNode {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      current: Node,
      switchingTo: Node,
      switching: Boolean = false,
      switchingError: Option[String] = None
  ) {
    def readyToSwitch: Boolean = !switching
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.SwitchNodeMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object Switch extends Msg
    case class Switched(result: Either[ErrorJson, InitialDataset]) extends Msg
  }

  def update(
      msg: Msg,
      model: Model
  )(using
      context: Context
  ): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.Switch =>
        (
          model.copy(switching = true, switchingError = None),
          InitialDataset.switchSelfNodeTo(
            Option.when(!context.repo.nodes.isLocal(model.switchingTo.id))(
              model.switchingTo.id
            )
          ).toCmd.map(Msg.Switched(_).into)
        )

      case Msg.Switched(Right(dataset)) =>
        (
          model.copy(switching = false, switchingError = None),
          Cmd.Batch(
            Browser.send(AppMsg.SetInitialDataset(dataset)),
            Modal.close(classOf[Modal.SwitchNode]),
            cotoami.info(
              "Switched the self node.",
              dataset.localNode.map(_.name)
            )
          )
        )

      case Msg.Switched(Left(e)) =>
        (
          model.copy(
            switching = false,
            switchingError = Some(e.default_message)
          ),
          cotoami.error("Couldn't switch the self node.", e)
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val modalType = classOf[Modal.SwitchNode]
    Modal.shell(
      dialogClasses = "switch-node",
      closeButton = Some((modalType, dispatch)),
      error = model.switchingError
    )(
      h1()(Modal.spanTitleIcon(Node.SwitchIconName), context.i18n.text.ModalSwitchNode_title)
    )(
      if (PanelBuild.dialogs) candidate(model)
      else div(className := "dialog-body")(
        section(className := "preview")(
          p(context.i18n.text.ModalSwitchNode_message),
          sectionNode(model.current, "current"),
          div(className := "arrow")(materialSymbol("arrow_downward", "arrow")),
          sectionNode(model.switchingTo, "switching-to")
        ),
        div(className := "buttons")(
          button(
            `type` := "button",
            className := "cancel contrast outline",
            onClick := (_ => dispatch(Modal.Msg.CloseModal(modalType)))
          )(context.i18n.text.Cancel),
          button(
            `type` := "button",
            disabled := !model.readyToSwitch,
            aria - "busy" := model.switching.toString(),
            onClick := (_ => dispatch(Msg.Switch))
          )(context.i18n.text.ModalSwitchNode_switch)
        )
      )
    )
  }

  private def candidate(model: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    def preview(node: Node, css: String) =
      v.section(v.className := css)(
        PanelNodes.profile(node),
        Option.when(context.repo.nodes.isLocal(node.id))(v.span(v.className := "is-local")("(local)"))
      )
    marubinotto.react.VDomHost("dialog-body", v.group()(
      v.section(v.className := "preview")(
        v.Tag("p")()(context.i18n.text.ModalSwitchNode_message),
        preview(model.current, "current"),
        v.div(v.className := "arrow")(
          v.span(v.className := "material-symbols arrow")("arrow_downward")
        ),
        preview(model.switchingTo, "switching-to")
      ),
      v.div(v.className := "buttons")(
        v.button(
          v.attr("type") := "button",
          v.className := "cancel contrast outline",
          v.onClick := (_ => dispatch(Modal.Msg.CloseModal(classOf[Modal.SwitchNode])))
        )(context.i18n.text.Cancel),
        v.button(
          v.attr("type") := "button",
          v.disabled := !model.readyToSwitch,
          v.attr("aria-busy") := model.switching.toString,
          v.onClick := (_ => if (model.readyToSwitch) dispatch(Msg.Switch))
        )(context.i18n.text.ModalSwitchNode_switch)
      )
    ))
  }

  private def sectionNode(node: Node, elementClasses: String)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    section(className := elementClasses)(
      PartsNode.spanNode(node),
      Option.when(context.repo.nodes.isLocal(node.id)) {
        span(className := "is-local")("(local)")
      }
    )
}
