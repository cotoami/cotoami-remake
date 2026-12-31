package marubinotto.examples

import marubinotto.vdom.*
import html.*
import org.scalajs.dom
import scala.scalajs.js

final class Viewer(q: Driver[String]) {
  private val expansion = Local.Kind[Boolean]()
  var live = 0
  def preview(id: String, color: String, enabled: Boolean): VNode = {
    val source = "data:image/svg+xml," + js.URIUtils.encodeURIComponent(
      s"""<svg xmlns="http://www.w3.org/2000/svg" width="400" height="200"><rect width="400" height="200" fill="$color"/></svg>""")
    previewUrl(id,source,enabled)
  }

  def previewUrl(id: String, source: String, enabled: Boolean,
      label: Option[String] = None, imageClass: String = ""): VNode = {
    val alt = label.getOrElse(id)
    def image = Tag("img")(attr("src") := source,attr("alt") := alt)()
    expansion(false,q.local,Some(id)) { (open,set) =>
      group()(
        Option.when(enabled)(button(className := id,attr("aria-haspopup") := "dialog",
          onClick := (e => { e.stopPropagation(); set(_ => true) }))(Tag("img")(attr("src") := source,attr("alt") := alt,
            className := imageClass, style("width") := "80px")())),
        Option.when(open)(Tag("dialog")(attr("aria-label") := alt,
          modal.bind(id)(_ => set(_ => false)))(
          button(className := "close",onClick := (_ => set(_ => false)))("Close"),
          div(key := source,gesture.bind(())(_ => ()),style("width") := "160px",
            style("height") := "80px")(image,button(className := "zoom")("Zoom")))))
    }
  }

  private val modal = Controller.Kind[String,Unit] { (el,_,send) =>
    new Controller.Instance[String] {
      private val dialog = el.asInstanceOf[dom.HTMLDialogElement]
      private val parent = el.parentNode.asInstanceOf[dom.HTMLElement]
      private var opener = Option.empty[dom.HTMLElement]
      private val cancel: js.Function1[dom.Event,Unit] = e => {
        e.preventDefault()
        send(())
      }
      def mount(id: String): Unit = {
        opener = Option(parent.querySelector("."+id)).map(_.asInstanceOf[dom.HTMLElement])
        el.addEventListener("cancel",cancel)
        el.addEventListener("close",cancel)
        dialog.showModal()
        el.querySelector("button").asInstanceOf[dom.HTMLElement].focus()
      }
      def update(id: String) = ()
      def dispose(): Unit = {
        el.removeEventListener("cancel",cancel)
        el.removeEventListener("close",cancel)
        dialog.close()
        opener.filter(parent.contains(_)).getOrElse(parent).focus()
      }
    }
  }

  private val gesture = Controller.Kind[Unit,Unit] { (box,_,_) =>
    new Controller.Instance[Unit] {
      private val img = box.querySelector("img").asInstanceOf[dom.html.Image]
      private var active = false
      private var zoom = 1.0
      private var x = 0.0
      private var start = Option.empty[Double]
      private def paint(): Unit = if (active && img.naturalWidth > 0 && box.clientWidth > 0) {
        val fit = math.min(box.clientWidth.toDouble / img.naturalWidth,
          box.clientHeight.toDouble / img.naturalHeight)
        img.style.width = img.naturalWidth.toString + "px"
        img.style.transformOrigin = "top left"
        img.style.transform = s"translateX(${x}px) scale(${zoom * fit})"
      }
      private val resize: js.Function0[Unit] = () => paint()
      private val observer = js.Dynamic.newInstance(js.Dynamic.global.window.ResizeObserver)(resize)
      private val load: js.Function1[dom.Event,Unit] = _ => paint()
      private val plus: js.Function1[dom.Event,Unit] = _ => { zoom *= 2; paint() }
      private val down: js.Function1[dom.MouseEvent,Unit] = e => start = Some(e.clientX - x)
      private val move: js.Function1[dom.MouseEvent,Unit] = e =>
        start.foreach(origin => { x = e.clientX - origin; paint() })
      private val up: js.Function1[dom.MouseEvent,Unit] = _ => start = None
      def mount(u: Unit): Unit = {
        active = true
        live += 1
        img.addEventListener("load",load)
        box.querySelector("button").addEventListener("click",plus)
        img.addEventListener("mousedown",down)
        dom.document.addEventListener("mousemove",move)
        dom.document.addEventListener("mouseup",up)
        observer.observe(box)
        paint()
      }
      def update(u: Unit) = ()
      def dispose(): Unit = {
        active = false
        live -= 1
        observer.disconnect()
        img.removeEventListener("load",load)
        box.querySelector("button").removeEventListener("click",plus)
        img.removeEventListener("mousedown",down)
        dom.document.removeEventListener("mousemove",move)
        dom.document.removeEventListener("mouseup",up)
      }
    }
  }
}
