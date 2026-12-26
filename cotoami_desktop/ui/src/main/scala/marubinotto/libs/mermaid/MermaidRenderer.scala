package marubinotto.libs.mermaid

import scala.collection.mutable
import scala.concurrent.Future
import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits._
import marubinotto.libs.DOMPurify

object MermaidRenderer {
  private val limit = 50000
  private val directive = """%%\s*\{""".r

  private[marubinotto] def validate(source: String): Unit = {
    require(source.length <= limit, "Mermaid limit: 50,000 characters")
    require(
      !source.trim.startsWith("---") && directive.findFirstIn(source).isEmpty,
      "Mermaid configuration overrides disabled"
    )
  }

  // Mermaid's theme and configuration are global. Serialize initialization
  // and rendering, including work requested by other Coto views.
  private var queue = Future.successful(())
  private val cache =
    mutable.LinkedHashMap.empty[(String, Boolean), Future[String]]
  private var sequence = 0

  def render(source: String, dark: Boolean): Future[String] = {
    val key = (source, dark)
    cache.getOrElse(
      key, {
        val result = queue.flatMap { _ =>
          validate(source)
          draw(source, dark)
        }
        cache(key) = result
        if (cache.size > 24) cache.remove(cache.head._1)
        queue = result.transform { outcome =>
          if (outcome.isFailure && cache.get(key).contains(result))
            cache.remove(key)
          scala.util.Success(())
        }
        result
      }
    )
  }

  private def draw(source: String, dark: Boolean): Future[String] = {
    Mermaid.initialize(
      jso(
        startOnLoad = false,
        securityLevel = "strict",
        htmlLabels = false,
        theme = if (dark) "dark" else "default",
        maxEdges = 500,
        maxTextSize = limit,
        suppressErrorRendering = true
      )
    )
    sequence += 1
    val host = dom.document.createElement("div")
    host.setAttribute(
      "style",
      "position:fixed;left:-10000px;width:1200px;visibility:hidden"
    )
    host.setAttribute("aria-hidden", "true")
    dom.document.body.appendChild(host)
    Future.delegate(
      Mermaid.render(s"cotoami-diagram-$sequence", source, host).toFuture
    )
      .map(result => sanitize(result.svg, dark))
      .andThen { case _ => host.remove() }
  }

  private val externalCss = """(?i)@import|url\(\s*['"]?(?!['"]?#)""".r

  private def sanitize(raw: String, dark: Boolean): String = {
    val clean = DOMPurify.sanitize(
      raw,
      jso(
        USE_PROFILES = jso(svg = true, svgFilters = true),
        FORBID_TAGS =
          js.Array("foreignObject", "image", "use", "a", "animate", "set"),
        FORBID_ATTR = js.Array("href", "xlink:href")
      )
    )
    val doc =
      new dom.DOMParser().parseFromString(clean, dom.MIMEType.`image/svg+xml`)
    val svg = doc.documentElement
    require(svg.localName == "svg", "Invalid Mermaid SVG")
    svg.querySelectorAll("style, [style]").foreach { element =>
      val css =
        if (element.localName == "style") element.textContent
        else element.getAttribute("style")
      require(externalCss.findFirstIn(css).isEmpty, "External CSS disabled")
    }
    val root = svg.asInstanceOf[dom.SVGSVGElement]
    val box = root.viewBox.baseVal
    require(box.width > 0 && box.height > 0, "Invalid diagram dimensions")
    root.style.maxWidth = "none"
    root.style.background = if (dark) "#20242b" else "#fff"
    root.setAttribute("width", math.ceil(box.width).toInt.toString)
    root.setAttribute("height", math.ceil(box.height).toInt.toString)
    new dom.XMLSerializer().serializeToString(root)
  }
}
