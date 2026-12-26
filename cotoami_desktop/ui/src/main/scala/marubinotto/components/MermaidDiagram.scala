package marubinotto.components

import scala.concurrent.Future
import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}
import scala.util.Try
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits._
import marubinotto.libs.mermaid.MermaidRenderer
import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object MermaidDiagram {
  def apply(source: String): ReactNode =
    React.createElement(component, jso(source = source, key = source))

  private def useDiagram(container: DomRef[dom.html.Div], source: String) = {
    val (result, setResult) = useState(Option.empty[Try[String]])
    useEffect(
      () => {
        var version = 0
        val root = dom.document.documentElement
        def render(): Unit = {
          version += 1
          val current = version
          val dark = root.getAttribute("data-theme") == "dark"
          js.dynamicImport(MermaidRenderer).toFuture
            .flatMap(_.render(source, dark))
            .onComplete(outcome =>
              if (current == version) setResult(Some(outcome))
            )
        }
        val theme = new dom.MutationObserver((_, _) => render())
        val observer = new dom.IntersectionObserver(
          (entries, observer) => {
            if (entries.exists(_.isIntersecting)) {
              observer.disconnect()
              theme.observe(
                root,
                new dom.MutationObserverInit {
                  attributes = true
                  attributeFilter = js.Array("data-theme")
                }
              )
              render()
            }
          },
          new dom.IntersectionObserverInit { rootMargin = "250px" }
        )
        container.value.foreach(observer.observe(_))
        () => {
          version += 1
          theme.disconnect()
          observer.disconnect()
        }
      },
      Seq(source)
    )
    result
  }

  private val component = React.component[js.Dynamic] { props =>
    val source = props.source.asInstanceOf[String]
    val container = useDomRef[dom.html.Div]()
    val result = useDiagram(container, source)
    val (showCode, toggle) = useState(false)
    val (expanded, expand) = useState(false)
    val (message, report) = useState("")
    val image = result.flatMap(_.toOption).map(DiagramImage(_))
    val error = result.flatMap(_.failed.toOption)
    def action(task: => Future[Unit]): Unit = {
      report("")
      Future.delegate(task).failed.foreach(e => report(e.getMessage))
    }
    import DiagramViewer.control
    div(
      className := "mermaid-diagram",
      ref := container,
      onClick := (_.stopPropagation()),
      onDoubleClick := (_.stopPropagation())
    )(
      div(className := "diagram-tools")(
        Option.when(error.isEmpty)(
          control(if (showCode) "Diagram" else "Source") { toggle(!showCode) }
        ),
        control("Copy", "Copy Mermaid source") {
          action(
            dom.window.navigator.clipboard.writeText(source).toFuture.map(_ =>
              report("Copied")
            )
          )
        },
        image.map(i => control("SVG") { action(i.save("svg")) }),
        image.map(i => control("PNG") { action(i.save("png")) }),
        image.map(_ => control("⛶", "Expand diagram") { expand(true) })
      ),
      Option.when(message.nonEmpty)(small(role := "status")(message)),
      error.map(e => pre(role := "alert")(e.getMessage)),
      if (showCode || error.nonEmpty) pre()(code()(source))
      else
        image match {
          case Some(i) =>
            button(
              `type` := "button",
              className := "diagram-preview",
              onClick := (_ => expand(true))
            )(
              img(src := i.url, alt := "Mermaid diagram")()
            )
          case None => small()("Mermaid…")
        },
      image.filter(_ => expanded).map(i =>
        DiagramViewer(i.url, () => expand(false))
      )
    )
  }
}
