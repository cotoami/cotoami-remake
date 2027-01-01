package cotoami

import scala.scalajs.js
import marubinotto.RenderMetrics
import marubinotto.fui.Program
import marubinotto.react.{Fragment, FunctionalComponent, Hooks, ReactNode}
import cotoami.subparts.{Modal, SectionFlowInput, SectionTimeline}
import cotoami.subparts.EditorCoto.{CotoForm, CotonomaForm}
import cotoami.subparts.modeless.ModelessNewCoto

/** Correlate an event with its queued message and the model React commits. */
private object MeasuredProgram {
  private val marker = FunctionalComponent[Int] { revision =>
    Hooks.useLayoutEffect(() => RenderMetrics.commit(revision))
    ReactNode.empty
  }

  private def draft(msg: Msg): Option[(String, String)] = msg match {
    case Msg.FlowInputMsg(SectionFlowInput.Msg.CotoFormMsg(
          CotoForm.Msg.ContentInput(text)
        )) => Some(("flow", text))
    case Msg.ModelessNewCotoMsg(ModelessNewCoto.Msg.CotoFormMsg(
          CotoForm.Msg.ContentInput(text)
        )) => Some(("new", text))
    case _ => None
  }

  private def observe(msg: Msg): Unit = {
    val token = msg.asInstanceOf[js.Any]
    msg match {
      case Msg.FlowInputMsg(SectionFlowInput.Msg.CotoFormMsg(
            CotoForm.Msg.SummaryInput(_)
          )) => RenderMetrics.publishedField("summary")
      case Msg.FlowInputMsg(SectionFlowInput.Msg.CotonomaFormMsg(
            CotonomaForm.Msg.CotonomaNameInput(_)
          )) => RenderMetrics.publishedField("name")
      case Msg.Select(id) => RenderMetrics.clicked(token, "select", id.uuid)
      case Msg.Deselect(id) => RenderMetrics.clicked(token, "deselect", id.uuid)
      case Msg.ModalMsg(Modal.Msg.OpenRepost(id)) =>
        RenderMetrics.clicked(token, "open", id.uuid)
      case Msg.ModalMsg(Modal.Msg.OpenModal(Modal.Repost(form), _)) =>
        RenderMetrics.clicked(token, "open", form.coto.id.uuid)
      case Msg.ModalMsg(Modal.Msg.CloseModal(t)) if t == classOf[Modal.Repost] =>
        RenderMetrics.clicked(token, "close", "")
      case _ =>
        draft(msg).foreach { case (editor, text) =>
          RenderMetrics.publish(token, editor, text)
        }
    }
  }

  private def matches(msg: Msg, model: Model): Boolean = msg match {
    case Msg.Select(id)   => model.repo.cotos.isSelecting(id)
    case Msg.Deselect(id) => !model.repo.cotos.isSelecting(id)
    case Msg.ModalMsg(Modal.Msg.OpenRepost(id)) =>
      model.modalStack.get[Modal.Repost].exists(_.model.coto.id == id)
    case Msg.ModalMsg(Modal.Msg.OpenModal(Modal.Repost(form), _)) =>
      model.modalStack.get[Modal.Repost].exists(_.model.coto.id == form.coto.id)
    case Msg.ModalMsg(Modal.Msg.CloseModal(t)) if t == classOf[Modal.Repost] =>
      !model.modalStack.opened[Modal.Repost]
    case _ =>
      draft(msg).forall {
        case ("new", text) =>
          model.modeless.newCoto.exists(_.cotoForm.contentInput == text)
        case (_, text) =>
          model.flowInput.form match {
            case f: CotoForm.Model => f.contentInput == text
            case _                 => false
          }
      }
  }

  private case class ObservedDispatch(send: Msg => Unit) extends (Msg => Unit) {
    def apply(msg: Msg): Unit = {
      observe(msg)
      send(msg)
    }
  }

  def apply(program: Program[Model, Msg]): Program[Model, Msg] =
    program.copy(
      update = (msg: Msg, model: Model) => {
        RenderMetrics.update(msg.asInstanceOf[js.Any])
        val change = program.update(msg, model)
        val valid = msg match {
          case Msg.AppWindowShown(Right(_)) => change._1 eq model
          case _                            => matches(msg, change._1)
        }
        val timeline = change._1.timeline
        RenderMetrics.updated(valid, timeline.cotoIds.order.size, timeline.fetchNumber)
        if (program.skipUnchanged && (change._1 eq model) && change._2 == marubinotto.fui.Cmd.none)
          RenderMetrics.skipped()
        change
      },
      view = (model: Model, dispatch: Msg => Unit) => {
        RenderMetrics.bind(
          () => {
            val msg = Msg.AppWindowShown(Right(()))
            RenderMetrics.noop(msg.asInstanceOf[js.Any])
            dispatch(msg)
          },
          () => dispatch(Msg.SectionTimelineMsg(SectionTimeline.Msg.FetchMore))
        )
        val tree = program.view(model, ObservedDispatch(dispatch))
        Fragment(tree, marker(RenderMetrics.request()))
      }
    )
}
