package cotoami.subparts.modeless

import marubinotto.react.{Fragment, ReactNode}
import marubinotto.react.html._

import marubinotto.components.materialSymbol
import marubinotto.vdom.html as v
import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.fui.{Browser, Cmd}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Coto, Cotonoma, Id, Node}
import cotoami.subparts.SectionCotoDetails

object ModelessCoto {

  case class Model(instanceId: String, cotoId: Id[Coto], coto: Coto)

  object Model {
    def apply(coto: Coto): Model =
      Model(coto.id.uuid, coto.id, coto)
  }

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ModelessCotoMsg(this)
  }

  object Msg {
    case class Open(coto: Coto) extends Msg
    case class Show(instanceId: String, coto: Coto) extends Msg
    case class Focus(instanceId: String) extends Msg
    case class Close(instanceId: String) extends Msg
  }

  def dialogId(instanceId: String): ModelessDialogId =
    ModelessDialogId.CotoDetails(instanceId)

  def dialogOrderAction(msg: Msg): Option[ModelessDialogOrder.Action] =
    msg match {
      case Msg.Open(_)    => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Show(_, _) => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Focus(_)   => Some(ModelessDialogOrder.Action.Focus)
      case Msg.Close(_)   => Some(ModelessDialogOrder.Action.Close)
    }

  def open(coto: Coto): Cmd.One[AppMsg] =
    Browser.send(Msg.Open(coto).into)

  def update(
      msg: Msg,
      dialogs: Seq[Model]
  )(using
      context: Context
  ): (Seq[Model], Option[ModelessDialogId], Cmd[AppMsg]) = {
    val default = (dialogs, Option.empty[ModelessDialogId], Cmd.none)

    msg match {
      case Msg.Open(coto) =>
        dialogs.find(_.cotoId == coto.id) match {
          case Some(existing) =>
            (dialogs, Some(dialogId(existing.instanceId)), Cmd.none)
          case None =>
            val opened = Model(coto)
            (
              dialogs :+ opened,
              Some(dialogId(opened.instanceId)),
              context.repo.lazyFetchGraphFrom(coto.id)
            )
        }

      case Msg.Show(instanceId, coto) =>
        (
          dialogs.map { model =>
            if (model.instanceId == instanceId)
              model.copy(cotoId = coto.id, coto = coto)
            else
              model
          },
          Some(dialogId(instanceId)),
          Cmd.none
        )

      case Msg.Focus(instanceId) =>
        default.copy(_2 = Some(dialogId(instanceId)))

      case Msg.Close(instanceId) =>
        (
          dialogs.filterNot(_.instanceId == instanceId),
          Some(dialogId(instanceId)),
          Cmd.none
        )
    }
  }

  private[subparts] def view(model: Model, lists: cotoami.subparts.ArticleLists)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val coto = context.repo.cotos.get(model.cotoId).getOrElse(model.coto)
    val (icon, label) = titleParts(coto)
    ModelessDialogFrame.layer("modeless-coto", ModelessDialogFrame.title(icon, label),
      ModelessDialogFrame.ArticleWidth, dialogId(model.instanceId), () => dispatch(Msg.Focus(model.instanceId)),
      () => dispatch(Msg.Close(model.instanceId)), None, "auto")(
      lists.details(coto, c => Msg.Show(model.instanceId, c)))
  }

  def apply(model: Model)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode = {
    val coto = context.repo.cotos.get(model.cotoId).getOrElse(model.coto)
    val id = dialogId(model.instanceId)
    val (icon, label) = titleParts(coto)
    if (PanelBuild.dialogs) {
      val candidate = cotoami.subparts.ArticleLists.current.map { lists =>
        marubinotto.react.VDomHost("modeless-host", view(model, lists)).withKey(model.instanceId)
      }
      if (candidate.nonEmpty) return candidate.get
    }
    ModelessDialogFrame(
      dialogClasses = Seq("modeless-coto" -> true),
      title = Fragment(span(className := "title-icon")(materialSymbol(icon)), label),
      titleView = Option.when(PanelBuild.dialogs)(
        v.group()(v.span(v.className := "title-icon")(PanelNodes.icon(icon)), label)
      ),
      onClose = () => dispatch(Msg.Close(model.instanceId)),
      onFocus = () => dispatch(Msg.Focus(model.instanceId)),
      zIndex = context.modeless.dialogZIndex(id),
      initialWidth =
        "min(calc(var(--max-article-width) + (var(--block-spacing-horizontal) * 2)), calc(100vw - 32px))",
      initialHeight = "auto"
    )(
      SectionCotoDetails(
        coto,
        onNavigate = coto => Msg.Show(model.instanceId, coto)
      )
    )
  }

  private def titleParts(coto: Coto)(using context: Context): (String, String) =
    if (!coto.isCotonoma) (Coto.IconName, context.i18n.text.Coto)
    else if (context.repo.isNodeRoot(coto.id)) (Node.IconName, context.i18n.text.Node_root)
    else (Cotonoma.IconName, context.i18n.text.Cotonoma)
}
