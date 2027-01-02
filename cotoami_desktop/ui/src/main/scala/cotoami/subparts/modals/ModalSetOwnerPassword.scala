package cotoami.subparts.modals

import marubinotto.components.materialSymbol
import marubinotto.fui.{Browser, Cmd, toCmd}
import marubinotto.react.ReactNode
import marubinotto.react.html._
import cotoami.{Context, Into, Model => AppModel, Msg => AppMsg}
import cotoami.backend.{DatabaseInfo, ErrorJson}
import cotoami.subparts.{Modal, PanelBuild, PanelNodes}
import marubinotto.vdom.html as v
import org.scalajs.dom

object ModalSetOwnerPassword {
  case class Model(
      changing: Boolean = false,
      resume: Option[AppMsg] = None,
      password: String = "",
      confirmation: String = "",
      show: Boolean = false,
      showConfirmation: Boolean = false,
      saving: Boolean = false,
      warning: Boolean = false,
      error: Option[String] = None
  ) {
    override def toString: String = "Owner password dialog"
    def busy: Boolean = saving || warning
    def valid: Boolean = !busy && password.nonEmpty && password == confirmation
  }

  sealed trait Msg extends Into[AppMsg] {
    def into: AppMsg = AppMsg.ModalMsg(Modal.Msg.SetOwnerPasswordMsg(this))
  }
  object Msg {
    case class Input(confirm: Boolean, value: String) extends Msg {
      override def toString: String = "Owner password input"
    }
    case class Toggle(confirm: Boolean) extends Msg
    case object Submit extends Msg
    case class Saved(result: Either[ErrorJson, Boolean]) extends Msg
    case object Acknowledge extends Msg
  }

  private val kind = classOf[Modal.SetOwnerPassword]

  def update(msg: Msg, m: Model, app: AppModel): (AppModel, Cmd[AppMsg]) = {
    val local = app.repo.nodes.selfId.exists(app.repo.nodes.isLocal)
    def change(next: Model, cmd: Cmd[AppMsg] = Cmd.none) =
      (app.copy(modalStack = app.modalStack.update(Modal.SetOwnerPassword(next)),
        hasOwnerPassword = app.hasOwnerPassword || next.warning), cmd)
    def finish = (
      app.copy(hasOwnerPassword = true, modalStack = app.modalStack.close(kind)),
      m.resume.filter(_ => local).map(msg => Browser.send(msg)).getOrElse(Cmd.none)
    )
    msg match {
      case Msg.Saved(Right(true)) if m.saving => finish
      case Msg.Saved(Right(false)) if m.saving =>
        change(Model(resume = m.resume, warning = true))
      case Msg.Saved(Left(e)) if m.saving =>
        change(m.copy(saving = false, error = Some(e.default_message)))
      case Msg.Acknowledge if m.warning => finish
      case Msg.Input(confirm, value) if !m.busy =>
        change(if (confirm) m.copy(confirmation = value, error = None)
               else m.copy(password = value, error = None))
      case Msg.Toggle(confirm) if !m.busy =>
        change(if (confirm) m.copy(showConfirmation = !m.showConfirmation)
               else m.copy(show = !m.show))
      case Msg.Submit if m.valid && local =>
        change(m.copy(saving = true), DatabaseInfo.setOwnerPassword(m.password, m.changing)
          .toCmd.map(Msg.Saved(_).into))
      case Msg.Submit if !local =>
        change(m.copy(error = Some(app.i18n.text.Owner_switched)))
      case _ => (app, Cmd.none)
    }
  }

  def apply(m: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    if (PanelBuild.dialogs) Modal.shell(spec(m))
    else reactDialog(m)
  }

  private[subparts] def spec(m: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog =
    {
      val t = context.i18n.text
      Modal.Dialog(if (m.warning) "input-password" else "input-password set-owner-password", "",
        if (m.warning) t.FieldOwnerPassword else if (m.changing) t.Owner_changeTitle else t.Owner_title,
        candidate(m), Option.when(!m.busy)(() => dispatch(Modal.Msg.CloseModal(kind))),
        if (m.warning) None else m.error, Some("owner-password"))
    }

  private def reactDialog(m: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val t = context.i18n.text
    def passwordField(name: String, confirm: Boolean, visible: Boolean, content: String) = {
      val fieldId = if (confirm) "owner-password-confirm" else "owner-password"
      val action = if (visible) t.Owner_hide else t.Owner_show
      div()(
        label(htmlFor := fieldId)(name),
        div(className := "password-row")(
          input(
            id := fieldId,
            `type` := (if (visible) "text" else "password"),
            disabled := m.saving,
            value := content,
            onChange := (e => dispatch(Msg.Input(confirm, e.currentTarget.value)))
          ),
          button(
            `type` := "button",
            className := "default toggle-password",
            title := action,
            aria - "label" := s"$name $action",
            disabled := m.saving,
            onClick := (_ => dispatch(Msg.Toggle(confirm)))
          )(materialSymbol(if (visible) "visibility_off" else "visibility"))
        )
      )
    }

    if (m.warning)
      Modal.view[Modal.SetOwnerPassword]("input-password")(
        t.FieldOwnerPassword
      )(
        p()(t.Owner_warning),
        p()(t.Owner_reminder),
        div(className := "buttons")(
          button(onClick := (_ => dispatch(Msg.Acknowledge)))(t.OK)
        )
      )
    else Modal.view(
      dialogClasses = "input-password set-owner-password",
      closeButton = Option.when(!m.saving)((kind, dispatch)),
      error = m.error
    )(if (m.changing) t.Owner_changeTitle else t.Owner_title)(
      Option.when(!m.changing)(p()(t.Owner_reason)),
      Option.when(!m.changing)(p()(t.Owner_copy)),
      form(
        onSubmit := (e => {
          e.preventDefault()
          if (m.valid) dispatch(Msg.Submit)
        })
      )(
        passwordField(
          if (m.changing) t.Owner_newPassword else t.FieldOwnerPassword,
          false,
          m.show,
          m.password
        ),
        passwordField(
          if (m.changing) t.Owner_confirmNewPassword else t.Owner_confirm,
          true,
          m.showConfirmation,
          m.confirmation
        ),
        Option.when(m.confirmation.nonEmpty && m.password != m.confirmation)(
          section(className := "error")(t.Owner_mismatch)
        ),
        div(className := "buttons")(
          button(
            `type` := "button",
            className := "cancel contrast outline",
            disabled := m.saving,
            onClick := (_ => dispatch(Modal.Msg.CloseModal(kind)))
          )(t.Cancel),
          button(
            `type` := "submit",
            disabled := !m.valid,
            aria - "busy" := m.saving.toString
          )(if (m.changing) t.Owner_change else t.Owner_continue)
        )
      )
    )
  }

  private def candidate(m: Model)(using context: Context, dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode = {
    val t = context.i18n.text
    def passwordField(name: String, confirm: Boolean, visible: Boolean, content: String) = {
      val fieldId = if (confirm) "owner-password-confirm" else "owner-password"
      val action = if (visible) t.Owner_hide else t.Owner_show
      v.div()(
        v.label(v.htmlFor := fieldId)(name),
        v.div(v.className := "password-row")(
          v.input(
            v.id := fieldId,
            v.`type` := (if (visible) "text" else "password"),
            v.disabled := m.saving,
            v.value := content,
            v.onInput := (e =>
              dispatch(Msg.Input(confirm, e.currentTarget.asInstanceOf[dom.html.Input].value))
            )
          ),
          v.button(
            v.`type` := "button",
            v.className := "default toggle-password",
            v.title := action,
            v.ariaLabel := s"$name $action",
            v.disabled := m.saving,
            v.onClick := (_ => dispatch(Msg.Toggle(confirm)))
          )(PanelNodes.icon(if (visible) "visibility_off" else "visibility"))
        )
      )
    }

    if (m.warning)
      v.group()(
        v.p()(t.Owner_warning),
        v.p()(t.Owner_reminder),
        v.div(v.className := "buttons")(
          v.button(v.onClick := (_ => dispatch(Msg.Acknowledge)))(t.OK)
        )
      )
    else v.group()(
      Option.when(!m.changing)(v.p()(t.Owner_reason)),
      Option.when(!m.changing)(v.p()(t.Owner_copy)),
      v.form(
        v.onSubmit := (e => {
          e.preventDefault()
          if (m.valid) dispatch(Msg.Submit)
        })
      )(
        passwordField(
          if (m.changing) t.Owner_newPassword else t.FieldOwnerPassword,
          false,
          m.show,
          m.password
        ),
        passwordField(
          if (m.changing) t.Owner_confirmNewPassword else t.Owner_confirm,
          true,
          m.showConfirmation,
          m.confirmation
        ),
        Option.when(m.confirmation.nonEmpty && m.password != m.confirmation)(
          v.section(v.className := "error")(t.Owner_mismatch)
        ),
        v.div(v.className := "buttons")(
          v.button(
            v.`type` := "button",
            v.className := "cancel contrast outline",
            v.disabled := m.saving,
            v.onClick := (_ => dispatch(Modal.Msg.CloseModal(kind)))
          )(t.Cancel),
          v.button(
            v.`type` := "submit",
            v.disabled := !m.valid,
            v.ariaBusy := m.saving.toString
          )(if (m.changing) t.Owner_change else t.Owner_continue)
        )
      )
    )
  }
}
