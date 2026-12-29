package cotoami.subparts

import scala.scalajs.js
import org.scalajs.dom

import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object InputFile {
  case class Props(message: ReactNode, onSelect: dom.Blob => Unit)

  def apply(message: ReactNode, onSelect: dom.Blob => Unit) =
    component(Props(message, onSelect))

  private val accept = new Attr[String]("accept")
  private type Drag[T] = SyntheticEvent[T, dom.DragEvent]
  private val onDragEnter = new EventAttr[Drag]("onDragEnter")
  private val onDragLeave = new EventAttr[Drag]("onDragLeave")
  private val onDragOver = new EventAttr[Drag]("onDragOver")
  private val onDrop = new EventAttr[Drag]("onDrop")

  private def hasFiles(event: dom.DragEvent): Boolean = {
    val types = event.dataTransfer.types
    (0 until types.length).exists(i => types(i) == "Files")
  }

  val component = FunctionalComponent[Props] { props =>
    val (dragging, setDragging) = useState(false)

    def select(files: dom.FileList): Unit =
      if (files.length == 1 && files(0).`type`.startsWith("image/"))
        props.onSelect(files(0))

    // Prevent a missed file drop from navigating the WebView away from the app.
    useEffect(
      () => {
        val prevent: js.Function1[dom.DragEvent, Unit] = event =>
          if (hasFiles(event)) event.preventDefault()
        dom.document.addEventListener("dragover", prevent)
        dom.document.addEventListener("drop", prevent)
        () => {
          dom.document.removeEventListener("dragover", prevent)
          dom.document.removeEventListener("drop", prevent)
        }
      },
      Seq.empty
    )

    section(
      className := (if (dragging) "input-file drag-active" else "input-file")
    )(
      p()(
        label()(
          props.message,
          input(
            `type` := "file",
            accept := "image/*",
            onChange := (e => {
              val picker = e.currentTarget
              select(picker.files)
              picker.value = "" // Allow selecting the same file again.
            }),
            onDragEnter := (e => setDragging(hasFiles(e.nativeEvent))),
            onDragOver := (e => e.preventDefault()),
            onDragLeave := (() => setDragging(false)),
            onDrop := (e => {
              e.preventDefault()
              setDragging(false)
              select(e.nativeEvent.dataTransfer.files)
            })
          )
        )
      )
    )
  }
}
