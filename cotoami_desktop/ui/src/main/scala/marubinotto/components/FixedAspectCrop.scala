package marubinotto.components

import cats.effect.IO
import org.scalajs.dom
import scala.scalajs.js

import marubinotto.fui.Browser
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

  private val component = FunctionalComponent[Props] { props =>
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
              val step = if (e.shiftKey) 10 else 1
              val delta = e.key match {
                case "ArrowLeft"  => Some((-step, 0))
                case "ArrowRight" => Some((step, 0))
                case "ArrowUp"    => Some((0, -step))
                case "ArrowDown"  => Some((0, step))
                case _            => None
              }
              delta.foreach { (dx, dy) =>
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
