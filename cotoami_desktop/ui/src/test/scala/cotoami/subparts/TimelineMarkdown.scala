package cotoami.subparts

import marubinotto.vdom.*
import html.*
import marubinotto.examples.{Driver, Viewer}
import marubinotto.libs.{tauri, unified}
import marubinotto.libs.mermaid.MermaidRenderer
import unified.MarkdownParser.{Node, parse, safeUrl}
import org.scalajs.dom
import scala.concurrent.ExecutionContext
import scala.scalajs.js
import scala.util.{Failure, Success}

private[subparts] final class TimelineMarkdown(queue: Driver[String],
    draw: (String, Boolean) => scala.concurrent.Future[String] = MermaidRenderer.render) {
  val viewer = Viewer(queue)
  private val tags = Set(
    "p", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "hr", "br",
    "strong", "em", "del", "a", "img", "ul", "ol", "li", "input",
    "pre", "code", "span", "table", "thead", "tbody", "tr", "th", "td",
    "section", "sup")
  private val tables = Set("table", "thead", "tbody", "tr")

  // Keep the previous preview mounted during a theme change.
  private type Request = (String, Boolean)
  private type Result = Either[String, String]
  private val state = Local.Kind[Option[Result]]()
  private val render = Controller.Kind[Request, () => Option[Result]] { (_, _, send) =>
    new Controller.Instance[Request] {
      private var current = Option.empty[Request]
      private var generation = 0
      def mount(r: Request): Unit = update(r)
      def dispose(): Unit = generation += 1
      def update(r: Request): Unit = if (!current.contains(r)) {
        current = Some(r)
        generation += 1
        val token = generation
        draw(r._1, r._2).onComplete {
          case Success(svg) if token == generation =>
            send(() => Option.when(token == generation)(Right("data:image/svg+xml," + js.URIUtils.encodeURIComponent(svg))))
          case Failure(e) if token == generation => send(() => Option.when(token == generation)(Left(e.getMessage)))
          case _ => ()
        }(using ExecutionContext.parasitic)
      }
    }
  }

  private def diagram(source: String, dark: Boolean, id: String) =
    state(None, queue.local, Some(id + ":" + source)) { (result, set) =>
      div(className := "mermaid-diagram",
        render.bind((source, dark))(receive => set(old => receive().orElse(old))))(
        result match {
          case None => span()("Mermaid…")
          case Some(Left(error)) => Tag("pre")(attr("role") := "alert")(error)
          case Some(Right(url)) => viewer.previewUrl("diagram-preview", url, true, Some("Mermaid diagram"))
        })
    }

  def apply(source: String, dark: Boolean, open: String => Unit): Vector[VNode] = {
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.markdown()
    def children(parent: Node): Vector[VNode] = {
      val table = parent.`type` == "element" && tables(parent.tagName)
      parent.children.iterator.zipWithIndex.collect {
        case (n, i) if !(table && n.`type` == "text" && n.value.isBlank) =>
          n.`type` match {
            case "text" | "raw" => VNode.Text(n.value)
            case "element" if tags(n.tagName) =>
              val tag = n.tagName
              val id = s"$tag-$i"
              if (tag == "pre" && n.children.headOption.exists(c =>
                  c.`type` == "element" && c.tagName == "code" &&
                  c.properties.className.exists(_.contains("language-mermaid"))))
                diagram(n.children.head.children.map(_.value).mkString.stripSuffix("\n"), dark, id)
              else {
                val p = n.properties
                val mods = Vector.newBuilder[Mod]
                mods += (key := id)
                p.className.foreach(v => mods += (className := v.mkString(" ")))
                tag match {
                  case "a" =>
                    val url = safeUrl(p.href)
                    mods += (attr("href") := url)
                    p.target.foreach(v => mods += (attr("target") := v))
                    p.rel.foreach(v => mods += (attr("rel") := v.mkString(" ")))
                    p.title.foreach(v => mods += (attr("title") := v))
                    mods += (onClick := { event =>
                      val e = event.asInstanceOf[dom.MouseEvent]
                      if (!e.defaultPrevented && e.button == 0 && !e.metaKey &&
                          !e.ctrlKey && !e.shiftKey && !e.altKey && tauri.isSupportedBrowserUrl(url)) {
                        e.preventDefault()
                        e.stopPropagation()
                        open(url)
                      }
                    })
                  case "img" =>
                    val url = safeUrl(p.src)
                    if (url.nonEmpty) mods += (attr("src") := url)
                    mods += (attr("alt") := p.alt)
                    p.title.foreach(v => mods += (attr("title") := v))
                  case "input" =>
                    mods += (attr("type") := "checkbox") += (disabled := true) += (checked := p.checked)
                  case "ol" => p.start.foreach(v => mods += (attr("start") := v.toString))
                  case "td" | "th" => p.align.foreach(v => mods += (style("text-align") := v))
                  case "h2" | "li" => p.id.foreach(v => mods += (attr("id") := v))
                  case "section" => p.dataFootnotes.foreach(_ => mods += (attr("data-footnotes") := ""))
                  case _ => ()
                }
                Tag(tag)(mods.result()*)(children(n))
              }
            case _ => VNode.Empty
          }
      }.toVector
    }
    children(parse(source))
  }
}
