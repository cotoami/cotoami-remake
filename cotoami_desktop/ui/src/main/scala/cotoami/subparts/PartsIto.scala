package cotoami.subparts

import marubinotto.react.ReactNode
import marubinotto.react.html._

import marubinotto.optionalClasses
import marubinotto.Validation
import marubinotto.components.{toolButton, Flipped, Flipper}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Ito, OrderContext, SiblingGroup, Siblings}

object PartsIto {

  def buttonPin(
      ito: Ito
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val canEditPin = context.repo.nodes.canEdit(ito)
    div(
      className := optionalClasses(
        Seq(
          ("ito-container", true),
          ("with-description", ito.description.isDefined)
        )
      )
    )(
      div(
        className := optionalClasses(
          Seq(
            ("pin", true),
            ("ito", true),
            ("editable", canEditPin)
          )
        )
      )(
        toolButton(
          classes = "edit-pin",
          symbol = "push_pin",
          tip = Option.when(canEditPin)(context.i18n.text.Ito_editPin),
          tipPlacement = "right",
          disabled = !canEditPin,
          onClick = e => {
            e.stopPropagation()
            dispatch(Modal.Msg.OpenModal(Modal.EditIto(ito)))
          }
        ),
        ito.description.map(phrase =>
          section(
            className := "description",
            onClick := (e => {
              e.stopPropagation()
              if (canEditPin)
                dispatch(Modal.Msg.OpenModal(Modal.EditIto(ito)))
            })
          )(phrase)
        )
      )
    )
  }

  def buttonSubcotoIto(
      ito: Ito
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode = {
    val canEditIto = context.repo.nodes.canEdit(ito)
    div(
      className := optionalClasses(
        Seq(
          ("ito-container", true),
          ("with-description", ito.description.isDefined)
        )
      )
    )(
      div(
        className := optionalClasses(
          Seq(
            ("subcoto-ito", true),
            ("ito", true),
            ("editable", canEditIto)
          )
        )
      )(
        toolButton(
          classes = "edit-ito",
          symbol = "subdirectory_arrow_right",
          tip = Option.when(canEditIto)(context.i18n.text.Ito_editIto),
          tipPlacement = "right",
          disabled = !canEditIto,
          onClick = e => {
            e.stopPropagation()
            dispatch(Modal.Msg.OpenModal(Modal.EditIto(ito)))
          }
        ),
        ito.description.map(phrase =>
          section(
            className := "description",
            onClick := (e => {
              e.stopPropagation()
              if (canEditIto)
                dispatch(Modal.Msg.OpenModal(Modal.EditIto(ito)))
            })
          )(phrase)
        )
      )
    )
  }

  def sectionDescription(
      description: String,
      validation: Validation.Result,
      onChange: String => Unit,
      showInput: Boolean = true
  )(using context: Context): ReactNode = {
    import marubinotto.vdom.html as v
    PanelNodes.sectionHost(("ito", v.group()(
      v.div(v.className := "ito-icon")(PanelNodes.icon("arrow_downward")),
      Option.when(showInput) {
        v.div(v.className := "description")(
          v.input(
            v.className := "description",
            v.`type` := "text",
            v.placeholder := context.i18n.text.Ito_description_placeholder,
            v.value := description,
            v.ariaInvalid := (if (validation.notYetValidated) "" else validation.failed.toString),
            v.onInput := (e => onChange(e.currentTarget.asInstanceOf[org.scalajs.dom.html.Input].value))
          ),
          validation.firstError.map(e =>
            v.section(v.className := "validation-error")(e.defaultMessage)
          )
        )
      }
    )))
  }

  def inputDescription(
      description: String,
      validation: Validation.Result,
      onChange: String => Unit
  )(using context: Context): ReactNode =
    div(className := "description")(
      input(
        className := "description",
        `type` := "text",
        placeholder := context.i18n.text.Ito_description_placeholder,
        value := description,
        Validation.ariaInvalid(validation),
        marubinotto.react.html.onChange := (e => onChange(e.currentTarget.value))
      ),
      Validation.sectionValidationError(validation)
    )

  def sectionSiblings(siblings: Siblings, classes: String = "")(
      renderSibling: (Ito, Coto, OrderContext) => ReactNode
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := s"siblings ${classes}")(
      siblings.groupsInOrder.map(sectionSiblingGroup(_, renderSibling))*
    )

  def sectionSiblingGroup(
      group: SiblingGroup,
      renderSibling: (Ito, Coto, OrderContext) => ReactNode
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(
      className := optionalClasses(
        Seq(
          ("sibling-group", true),
          ("in-other-nodes", !group.isMain)
        )
      )
    )(
      Option.when(!group.isMain) {
        context.repo.nodes.get(group.nodeId).map { node =>
          div(className := "ito-node")(PartsNode.spanNode(node))
        }
      },
      Flipper(
        element = "section",
        className = "siblings-in-group",
        flipKey = group.fingerprint
      )(
        group.eachWithOrderContext.map { case (ito, coto, order) =>
          Flipped(key = ito.id.uuid, flipId = ito.id.uuid)(
            renderSibling(ito, coto, order)
          )
        }
      )
    )
}
