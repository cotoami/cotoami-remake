package cotoami.subparts

import scala.scalajs.js
import org.scalajs.dom

import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.vdom.{Controller, VNode, html as v}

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

  lazy val component = FunctionalComponent[Props] { props =>
    val (dragging, setDragging) = useState(false)

    useEffect(() => guardDocument(dom.document), Seq.empty)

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
              select(picker.files, props.onSelect)
              picker.value = "" // Allow selecting the same file again.
            }),
            onDragEnter := (e => setDragging(hasFiles(e.nativeEvent))),
            onDragOver := (e => e.preventDefault()),
            onDragLeave := (() => setDragging(false)),
            onDrop := (e => {
              e.preventDefault()
              setDragging(false)
              select(e.nativeEvent.dataTransfer.files, props.onSelect)
            })
          )
        )
      )
    )
  }

  private def select(files: dom.FileList, send: dom.Blob => Unit): Unit =
    if (files.length == 1 && files(0).`type`.startsWith("image/"))
      send(files(0))

  // Prevent a missed file drop from navigating the WebView away from the app.
  private def guardDocument(doc: dom.Document): () => Unit = {
    val prevent: js.Function1[dom.DragEvent, Unit] = event =>
      if (hasFiles(event)) event.preventDefault()
    doc.addEventListener("dragover", prevent)
    doc.addEventListener("drop", prevent)
    () => {
      doc.removeEventListener("dragover", prevent)
      doc.removeEventListener("drop", prevent)
    }
  }

  private val fileInput = Controller.Part.input()
  private val drag = Controller.Kind[Unit, dom.Blob] { (area, parts, send) =>
    new Controller.Instance[Unit] {
      private val picker = parts(fileInput).get
      private val enter: js.Function1[dom.DragEvent, Unit] = event =>
        area.classList.toggle("drag-active", hasFiles(event))
      private val clear: js.Function1[dom.DragEvent, Unit] = _ =>
        area.classList.remove("drag-active")
      private val drop: js.Function1[dom.DragEvent, Unit] = event => {
        event.preventDefault()
        clear(event)
        select(event.dataTransfer.files, send)
      }
      private var release: () => Unit = () => ()

      def mount(input: Unit): Unit = {
        release = guardDocument(area.ownerDocument)
        picker.addEventListener("dragenter", enter)
        picker.addEventListener("dragleave", clear)
        picker.addEventListener("drop", drop)
      }
      def update(input: Unit): Unit = ()
      def dispose(): Unit = {
        release()
        picker.removeEventListener("dragenter", enter)
        picker.removeEventListener("dragleave", clear)
        picker.removeEventListener("drop", drop)
        area.classList.remove("drag-active")
      }
    }
  }

  def view(message: VNode, onSelect: dom.Blob => Unit): VNode =
    v.section(v.className := "input-file", drag.bind(())(onSelect))(
      v.p()(v.label()(
        message,
        v.input(
          fileInput.bind,
          v.`type` := "file",
          v.accept := "image/*",
          v.onChange := (event => {
            val picker = event.currentTarget.asInstanceOf[dom.html.Input]
            select(picker.files, onSelect)
            picker.value = ""
          }),
          v.onDragOver := (_.preventDefault())
        )
      ))
    )
}
