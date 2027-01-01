package marubinotto.components

import marubinotto.vdom.*
import html.*
import marubinotto.libs.{tauri, unified}
import marubinotto.libs.mermaid.MermaidRenderer
import unified.MarkdownParser.{Node, parse, safeUrl}
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits.*
import scala.concurrent.Future
import scala.scalajs.js
import scala.util.{Failure, Success}

final class VMarkdown(enqueue: Local.Work => Unit) {
  val viewer = new VImageViewer(enqueue)
  private case class Diagram(
      result: Option[Either[String, DiagramImage]] = None,
      code: Boolean = false, expanded: Boolean = false, message: String = ""
  )
  private type Request = (String, Boolean)
  private val state = Local.Kind[Diagram]()
  private val render = Controller.Kind[Request, Diagram => Diagram] { (el, _, send) =>
    new Controller.Instance[Request] {
      private var current = Option.empty[Request]
      private var generation = 0
      private var visible = false
      private val observer = new dom.IntersectionObserver((entries, observer) => {
        if (!visible && entries.exists(_.isIntersecting)) {
          observer.disconnect()
          visible = true
          current.foreach(draw)
        }
      }, new dom.IntersectionObserverInit { rootMargin = "250px" })
      def mount(r: Request): Unit = {
        current = Some(r)
        observer.observe(el)
      }
      def update(r: Request): Unit = if (!current.contains(r)) {
        current = Some(r)
        if (visible) draw(r)
      }
      def dispose(): Unit = {
        generation += 1
        current = None
        observer.disconnect()
      }
      private def draw(r: Request): Unit = {
        generation += 1
        val token = generation
        js.dynamicImport(MermaidRenderer).toFuture.flatMap(_.render(r._1, r._2)).onComplete { result =>
          if (token == generation) {
            val image = result match {
              case Success(svg) => Right(DiagramImage(svg))
              case Failure(e) => Left(e.getMessage)
            }
            send(old => if (generation == token) old.copy(result = Some(image)) else old)
          }
        }
      }
    }
  }

  private def diagram(source: String, dark: Boolean, id: String, labels: ImageViewer.Labels) =
    state(Diagram(), enqueue, Some(id + ":" + source)) { (s, set) =>
      def control(label: String, hint: String = "")(action: => Unit) = {
        val title = if (hint.isEmpty) label else hint
        button(attr("type") := "button", attr("title") := title, attr("aria-label") := title,
          onClick := (_ => action))(label)
      }
      def action(task: => Future[Unit]): Unit = {
        set(_.copy(message = ""))
        Future.delegate(task).failed.foreach(e => set(_.copy(message = e.getMessage)))
      }
      def expand(): Unit = set(_.copy(expanded = true))
      def code = Tag("pre")()(Tag("code")()(source))
      val ready = s.result.flatMap(_.toOption)
      div(className := "mermaid-diagram", onClick := (_.stopPropagation()),
        onDoubleClick := (_.stopPropagation()), render.bind((source, dark))(set))(
        div(className := "image-tools")(
          Option.when(!s.result.exists(_.isLeft))(
            control(if (s.code) "Diagram" else "Source")(set(old => old.copy(code = !old.code)))),
          control("Copy", "Copy Mermaid source")(action(
            dom.window.navigator.clipboard.writeText(source).toFuture.map(_ => set(_.copy(message = "Copied")))
          )),
          ready.map(image => group()(
            control("SVG")(action(image.save("svg"))),
            control("PNG")(action(image.save("png"))),
            control("⛶", "Expand diagram")(expand())
          ))
        ),
        Option.when(s.message.nonEmpty)(Tag("small")(attr("role") := "status")(s.message)),
        s.result match {
          case Some(Left(error)) => group()(Tag("pre")(attr("role") := "alert")(error), code)
          case _ if s.code => code
          case None => Tag("small")()("Mermaid…")
          case Some(Right(image)) =>
            button(attr("type") := "button", className := "diagram-preview", onClick := (_ => expand()))(
              Tag("img")(attr("src") := image.url, attr("alt") := "Mermaid diagram")())
        },
        ready.filter(_ => s.expanded).map(image =>
          viewer.dialog(image.url, "Mermaid diagram", labels, () => set(_.copy(expanded = false))))
      )
    }

  def apply(source: String, dark: Boolean, labels: ImageViewer.Labels, open: String => Unit): Vector[VNode] = {
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.markdown()
    def children(parent: Node): Vector[VNode] = {
      val table = parent.`type` == "element" && Markdown.tableContainers(parent.tagName)
      parent.children.iterator.zipWithIndex.collect {
        case (n, i) if !(table && n.`type` == "text" && n.value.isBlank) =>
          n.`type` match {
            case "text" | "raw" => VNode.Text(n.value)
            case "element" if Markdown.tags(n.tagName) =>
              val tag = n.tagName
              val id = s"$tag-$i"
              if (tag == "pre" && n.children.headOption.exists(c =>
                  c.`type` == "element" && c.tagName == "code" &&
                  c.properties.className.exists(_.contains("language-mermaid"))))
                diagram(n.children.head.children.map(_.value).mkString.stripSuffix("\n"), dark, id, labels)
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
