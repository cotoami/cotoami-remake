package marubinotto.vdom

import marubinotto.libs.mermaid.MermaidRenderer
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits.*
import scala.scalajs.js
import scala.util.{Failure,Success}
import marubinotto.examples.{Driver,Viewer}

object MermaidProbe {
  def main(args: Array[String]): Unit = {
    val body = dom.document.body
    val host = dom.document.createElement("main")
    body.appendChild(host)
    val root = Root(host)
    val source = "graph TD\nA-->B"
    val light = MermaidRenderer.render(source,false)
    require(light eq MermaidRenderer.render(source,false))
    val invalid = MermaidRenderer.render("graph TD\nA[",false)
    val dark = MermaidRenderer.render(source,true)
    val blocked = MermaidRenderer.render("---\ntheme: dark\n---",false)
    val q = Driver[String](_ => sys.error("unexpected application event"))
    val viewer = Viewer(q)
    def preview(svg: String): Unit = root.render(viewer.previewUrl("diagram",
      "data:image/svg+xml," + js.URIUtils.encodeURIComponent(svg),true))
    def dialog = host.querySelector("dialog")
    val run = for {
      svg <- light
      _ = preview(svg)
      _ = host.querySelector("button").asInstanceOf[dom.HTMLElement].click()
      _ = q.drain()
      opened = dialog
      _ = require(opened != null)
      _ <- invalid.failed
      night <- dark
      _ <- blocked.failed
    } yield {
      require(svg.contains("<svg") && svg != night && !night.contains("<script"))
      require(body.querySelector("[aria-hidden=true]") == null)
      preview(night)
      require(dialog == opened && viewer.live == 1)
      val image = dialog.querySelector("img").asInstanceOf[dom.html.Image]
      def loaded(): Unit = if (image.complete && image.style.transform.nonEmpty) {
        require(image.naturalWidth > 0)
        root.unmount()
        require(host.firstChild == null && viewer.live == 0)
        body.setAttribute("result","events=mermaid cache=ok failure=ok theme=ok preview=ok")
      } else dom.window.setTimeout(() => loaded(),20)
      loaded()
    }
    run.onComplete {
      case Failure(e) => body.setAttribute("result","failure " + e.toString)
      case Success(_) => ()
    }
  }
}
