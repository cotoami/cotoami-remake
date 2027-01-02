package cotoami.subparts.modals

import cats.effect.IO
import scala.util.chaining._
import scala.scalajs.js
import org.scalajs.dom

import marubinotto.react._
import marubinotto.react.ReactNode
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.fui.{toCmd, Browser, Cmd}
import marubinotto.components.FixedAspectCrop
import marubinotto.components.SquareCrop.Area

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.repository.Nodes
import cotoami.backend.{ErrorJson, NodeBackend}
import cotoami.subparts.{InputFile, Modal}
import marubinotto.vdom.html as v

object ModalNodeIcon {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      sourceImage: Option[dom.Blob] = None,
      area: Option[Area] = None,
      saving: Boolean = false,
      error: Option[String] = None
  ) {
    def readyToSave: Boolean =
      sourceImage.isDefined && area.isDefined && !saving
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.NodeIconMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class ImageInput(image: dom.Blob) extends Msg
    case class CropChanged(area: Area) extends Msg
    case class CropFailed(reason: String) extends Msg
    case object Save extends Msg
    case class Saved(result: Either[ErrorJson, Node]) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Nodes, Cmd[AppMsg]) = {
    val default = (model, context.repo.nodes, Cmd.none)
    msg match {
      case Msg.ImageInput(image) =>
        default.copy(_1 =
          model.copy(sourceImage = Some(image), area = None)
        )

      case Msg.CropChanged(area) =>
        default.copy(_1 = model.copy(area = Some(area)))

      case Msg.Save =>
        (model.sourceImage, model.area) match {
          case (Some(blob), Some(area)) if !model.saving =>
            val save = withImageUrl(blob)(url => FixedAspectCrop.getCroppedImg(url, area))
              .flatMap(Browser.encodeAsBase64(_, true))
              .attempt.flatMap {
                case Right(Right(base64)) =>
                  NodeBackend.setLocalNodeIcon(base64).map(Msg.Saved(_).into)
                case Right(Left(e)) =>
                  IO.pure(Msg.CropFailed(js.JSON.stringify(e)).into)
                case Left(t) =>
                  IO.pure(Msg.CropFailed(t.toString).into)
              }
            default.copy(_1 = model.copy(saving = true), _3 = save.toCmd)
          case _ => default
        }

      case Msg.CropFailed(reason) =>
        default.copy(
          _1 = model.copy(saving = false),
          _3 = cotoami.error("Icon cropping error.", Some(reason))
        )

      case Msg.Saved(Right(node)) =>
        default.copy(
          _1 = model.copy(saving = false),
          _2 = context.repo.nodes.put(node),
          _3 = Modal.close(classOf[Modal.NodeIcon])
        )

      case Msg.Saved(Left(e)) =>
        default.copy(
          _1 = model.copy(saving = false, error = Some(e.default_message)),
          _3 = cotoami.error("Icon saving error.", e)
        )
    }
  }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  private[cotoami] def withImageUrl[A](blob: dom.Blob)(use: String => IO[A]): IO[A] =
    IO(dom.URL.createObjectURL(blob)).bracket(use)(url => IO(dom.URL.revokeObjectURL(url)))

  def apply(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (cotoami.subparts.PanelBuild.dialogs) Modal.shell(spec(model))
    else Modal.view(
      dialogClasses = "image",
      closeButton = Some((classOf[Modal.NodeIcon], dispatch)),
      error = model.error
    )(
      context.i18n.text.ModalNodeIcon_title
    )(
      model.sourceImage.map(image => divPreview(image, model))
        .getOrElse(
          InputFile(
            message = {
              val (drop, select) = context.i18n.text.ModalNodeIcon_inputImage
              Fragment(drop, br(), select)
            },
            onSelect = file => dispatch(Msg.ImageInput(file))
          )
        )
    )

  private def divPreview(
      blob: dom.Blob,
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "preview")(
      sectionCrop(
        CropProps(blob, model.saving, context.i18n.text.iconCrop, dispatch)
      ),
      div(className := "buttons")(
        button(
          `type` := "button",
          className := "cancel contrast outline",
          onClick := (_ =>
            dispatch(Modal.Msg.CloseModal(classOf[Modal.NodeIcon]))
          )
        )("Cancel"),
        button(
          `type` := "button",
          disabled := !model.readyToSave,
          aria - "busy" := model.saving.toString(),
          onClick := (_ => dispatch(Msg.Save))
        )("OK")
      )
    )

  private case class CropProps(
      blob: dom.Blob,
      saving: Boolean,
      labels: FixedAspectCrop.Labels,
      dispatch: Into[AppMsg] => Unit
  )

  private lazy val sectionCrop = FunctionalComponent[CropProps] { props =>
    val (url, setUrl) = useState(Option.empty[String])
    useLayoutEffect(() => {
      val preview = dom.URL.createObjectURL(props.blob)
      setUrl(Some(preview))
      () => dom.URL.revokeObjectURL(preview)
    }, Seq(props.blob))
    url.map(image => FixedAspectCrop(
      image,
      area => props.dispatch(Msg.CropChanged(area)),
      props.saving,
      props.labels
    ))
  }

  private[subparts] def spec(model: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    val text = context.i18n.text
    val content = model.sourceImage match {
      case None =>
        val (drop, select) = text.ModalNodeIcon_inputImage
        InputFile.view(
          v.group()(drop, v.br()(), select),
          file => dispatch(Msg.ImageInput(file))
        )
      case Some(blob) =>
        v.div(v.className := "preview")(
          FixedAspectCrop.view(blob, area => dispatch(Msg.CropChanged(area)),
            model.saving, text.iconCrop),
          v.div(v.className := "buttons")(
            v.button(
              v.`type` := "button",
              v.className := "cancel contrast outline",
              v.onClick := (_ => dispatch(Modal.Msg.CloseModal(classOf[Modal.NodeIcon])))
            )("Cancel"),
            v.button(
              v.`type` := "button",
              v.disabled := !model.readyToSave,
              v.ariaBusy := model.saving.toString,
              v.onClick := (_ => if (model.readyToSave) dispatch(Msg.Save))
            )("OK")
          )
        )
    }
    Modal.Dialog("image", "", text.ModalNodeIcon_title, content,
      Some(() => dispatch(Modal.Msg.CloseModal(classOf[Modal.NodeIcon]))), model.error)
  }
}
