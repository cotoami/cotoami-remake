package marubinotto.components

import cats.effect.IO
import org.scalajs.dom
import scala.scalajs.js

import marubinotto.fui.Browser
import marubinotto.vdom.{Controller, VNode, html as v}
import marubinotto.react.*
import marubinotto.react.Hooks.*
import marubinotto.react.html.*

object FixedAspectCrop {
  import SquareCrop.*

  case class Labels(move: String = "Move image with arrow keys", zoom: String = "Zoom")

  private case class Props(
      image: String,
      onChange: Area => Unit,
      busy: Boolean,
      labels: Labels
  )
  private case class Drag(id: Double, x: Double, y: Double, start: SquareCrop)

  def apply(
      image: String,
      onChange: Area => Unit,
      busy: Boolean = false,
      labels: Labels = Labels()
  ) =
    component(Props(image, onChange, busy, labels)).withKey(image)

  private lazy val component = FunctionalComponent[Props] { props =>
    val (crop, setCrop) = useState(Option.empty[SquareCrop])
    val drag = useRef(Option.empty[Drag])

    def commit(next: SquareCrop): Unit = {
      setCrop(Some(next))
      props.onChange(next.area)
    }

    def move(e: SyntheticPointerEvent[dom.html.Div], finish: Boolean): Unit =
      drag.current.filter(_.id == e.pointerId).foreach { d =>
        val next = d.start.drag(
          e.clientX - d.x,
          e.clientY - d.y,
          e.currentTarget.getBoundingClientRect().width
        )
        if (finish) {
          drag.current = None
          commit(next)
        } else setCrop(Some(next))
      }

    def cancel(e: SyntheticPointerEvent[dom.html.Div]): Unit =
      drag.current.filter(_.id == e.pointerId).foreach { d =>
        drag.current = None
        setCrop(Some(d.start))
      }

    section(className := "crop")(
      div(
        className := "crop-frame",
        tabIndex := 0,
        role := "group",
        aria - "label" := props.labels.move,
        onPointerDown := (e =>
          if (!props.busy && e.button == 0 && drag.current.isEmpty)
            crop.foreach { current =>
              e.currentTarget.setPointerCapture(e.pointerId)
              drag.current = Some(Drag(e.pointerId, e.clientX, e.clientY, current))
            }
        ),
        onPointerMove := (e => move(e, false)),
        onPointerUp := (e => move(e, true)),
        onPointerCancel := cancel,
        onLostPointerCapture := cancel,
        onKeyDown := (e =>
          if (!props.busy && drag.current.isEmpty)
            crop.foreach { current =>
              movement(e.key, e.shiftKey).foreach { (dx, dy) =>
                e.preventDefault()
                e.stopPropagation()
                commit(current.drag(dx, dy, current.side))
              }
            }
        )
      )(
        img(
          src := props.image,
          alt := "",
          draggable := false,
          style := crop.fold[js.Object](
            js.Dynamic.literal(visibility = "hidden")
          )(preview),
          onLoad := (e => {
            val image = e.currentTarget
            if (image.naturalWidth > 0 && image.naturalHeight > 0)
              commit(centered(image.naturalWidth, image.naturalHeight))
          })
        )()
      ),
      input(
        `type` := "range",
        aria - "label" := props.labels.zoom,
        min := MinZoom.toString,
        max := MaxZoom.toString,
        value := crop.fold(MinZoom)(_.zoom).toString,
        disabled := (props.busy || crop.isEmpty),
        onChange := (e =>
          if (drag.current.isEmpty)
            crop.foreach(c => commit(c.zoomTo(e.currentTarget.value.toInt)))
        )
      )()
    )
  }

  private def movement(key: String, shift: Boolean): Option[(Int, Int)] = {
    val step = if (shift) 10 else 1
    key match {
      case "ArrowLeft"  => Some((-step, 0))
      case "ArrowRight" => Some((step, 0))
      case "ArrowUp"    => Some((0, -step))
      case "ArrowDown"  => Some((0, step))
      case _            => None
    }
  }

  private val framePart = Controller.Part.div()
  private val rangePart = Controller.Part.input()
  private val imagePart = Controller.Part.image()
  private case class Source(blob: dom.Blob, busy: Boolean)

  private val interaction = Controller.Kind[Source, Area] { (_, parts, send) =>
    new Controller.Instance[Source] {
      private val frame = parts(framePart).get
      private val range = parts(rangePart).get
      private val image = parts(imagePart).get
      private var url = Option.empty[String]
      private var source = Option.empty[Source]
      private var crop = Option.empty[SquareCrop]
      private var drag = Option.empty[Drag]

      private def enabled = source.exists(!_.busy)
      private def paint(): Unit = {
        range.disabled = !enabled || crop.isEmpty
        range.value = crop.fold(MinZoom)(_.zoom).toString
        image.style.visibility = if (crop.isEmpty) "hidden" else ""
        crop.foreach { c =>
          js.Dynamic.global.Object.assign(image.style, preview(c))
        }
      }
      private def show(next: SquareCrop, commit: Boolean): Unit = {
        crop = Some(next)
        paint()
        if (commit) send(next.area)
      }

      private val loaded: js.Function1[dom.Event, Unit] = _ =>
        if (image.naturalWidth > 0 && image.naturalHeight > 0)
          show(centered(image.naturalWidth, image.naturalHeight), true)
      private val zoom: js.Function1[dom.Event, Unit] = _ =>
        if (enabled && drag.isEmpty)
          crop.foreach(c => show(c.zoomTo(range.value.toInt), true))
        else paint()
      private val key: js.Function1[dom.KeyboardEvent, Unit] = e =>
        if (enabled && drag.isEmpty)
          for {
            c <- crop
            (dx, dy) <- movement(e.key, e.shiftKey)
          } {
            e.preventDefault()
            e.stopPropagation()
            show(c.drag(dx, dy, c.side), true)
          }
      private val down: js.Function1[dom.PointerEvent, Unit] = e =>
        if (enabled && e.button == 0 && drag.isEmpty)
          crop.foreach { c =>
            frame.setPointerCapture(e.pointerId)
            drag = Some(Drag(e.pointerId, e.clientX, e.clientY, c))
          }
      private val move: js.Function1[dom.PointerEvent, Unit] = e =>
        drag.filter(_.id == e.pointerId).foreach { d =>
          val finish = e.`type` == "pointerup"
          if (finish) drag = None
          show(d.start.drag(e.clientX - d.x, e.clientY - d.y,
            frame.getBoundingClientRect().width), finish)
        }
      private val cancel: js.Function1[dom.PointerEvent, Unit] = e =>
        drag.filter(_.id == e.pointerId).foreach { d =>
          drag = None
          show(d.start, false)
        }

      def mount(input: Source): Unit = {
        image.addEventListener("load", loaded)
        range.addEventListener("input", zoom)
        frame.addEventListener("keydown", key)
        frame.addEventListener("pointerdown", down)
        frame.addEventListener("pointermove", move)
        frame.addEventListener("pointerup", move)
        frame.addEventListener("pointercancel", cancel)
        frame.addEventListener("lostpointercapture", cancel)
        update(input)
      }
      def update(input: Source): Unit = {
        if (!source.exists(_.blob eq input.blob)) {
          drag = None
          crop = None
          url.foreach(dom.URL.revokeObjectURL(_))
          url = Some(dom.URL.createObjectURL(input.blob))
          image.src = url.get
        } else if (input.busy) {
          drag.foreach(d => crop = Some(d.start))
          drag = None
        }
        source = Some(input)
        paint()
      }
      def dispose(): Unit = {
        image.removeEventListener("load", loaded)
        range.removeEventListener("input", zoom)
        frame.removeEventListener("keydown", key)
        frame.removeEventListener("pointerdown", down)
        frame.removeEventListener("pointermove", move)
        frame.removeEventListener("pointerup", move)
        frame.removeEventListener("pointercancel", cancel)
        frame.removeEventListener("lostpointercapture", cancel)
        url.foreach(dom.URL.revokeObjectURL(_))
        url = None
      }
    }
  }

  def view(blob: dom.Blob, onChange: Area => Unit, busy: Boolean, labels: Labels): VNode =
    v.section(v.className := "crop", interaction.bind(Source(blob, busy))(onChange))(
      v.div(framePart.bind, v.className := "crop-frame", v.tabIndex := 0,
        v.role := "group", v.ariaLabel := labels.move)(
        v.img(imagePart.bind, v.alt := "", v.draggable := false)()
      ),
      v.input(rangePart.bind, v.`type` := "range", v.ariaLabel := labels.zoom,
        v.min := MinZoom.toString, v.max := MaxZoom.toString)
    )

  // Use the exact rounded source rectangle passed to drawImage at any frame size.
  private def preview(crop: SquareCrop): js.Object = {
    def percent(pixels: Int) = s"${pixels * 100.0 / crop.side}%"
    js.Dynamic.literal(
      width = percent(crop.width),
      height = percent(crop.height),
      left = percent(-crop.area.x),
      top = percent(-crop.area.y)
    )
  }

  def getCroppedImg(imageUrl: String, crop: Area): IO[dom.Blob] =
    Browser.createImage(imageUrl).flatMap { image =>
      IO {
        val canvas = dom.document.createElement("canvas")
          .asInstanceOf[dom.HTMLCanvasElement]
        val ctx = canvas.getContext("2d")
        if (ctx == null)
          throw new RuntimeException("2D context is not supported.")
        canvas.width = crop.side
        canvas.height = crop.side
        ctx.asInstanceOf[dom.CanvasRenderingContext2D].drawImage(
          image,
          crop.x,
          crop.y,
          crop.side,
          crop.side,
          0,
          0,
          crop.side,
          crop.side
        )
        canvas
      }.flatMap { canvas =>
        IO.async_[dom.Blob] { complete =>
          canvas.asInstanceOf[ToBlob].toBlob { blob =>
            if (blob == null)
              complete(Left(new RuntimeException("Image encoding failed.")))
            else complete(Right(blob))
          }
        }
      }
    }

  // Workaround for `org.scalajs.dom.HTMLCanvasElement` not supporting the `toBlob` method as of v2.8.0.
  // https://javadoc.io/static/org.scala-js/scalajs-dom_sjs1_2.13/2.8.0/org/scalajs/dom/HTMLCanvasElement.html
  @js.native
  trait ToBlob extends js.Object {
    def toBlob(callback: js.Function1[dom.Blob, Unit]): Unit = js.native
  }
}
