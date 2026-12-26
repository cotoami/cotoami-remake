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
  def apply(source: String, dark: Boolean): ReactNode =
    React.createElement(
      component,
      jso(source = source, dark = dark, key = source)
    )

  private def useDiagram(
      container: DomRef[dom.html.Div],
      source: String,
      dark: Boolean
  ) = {
    val (visible, setVisible) = useState(false)
    val (result, setResult) = useState(Option.empty[Try[String]])
    useEffect(
      () => {
        val observer = new dom.IntersectionObserver(
          (entries, observer) => {
            if (entries.exists(_.isIntersecting)) {
              observer.disconnect()
              setVisible(true)
            }
          },
          new dom.IntersectionObserverInit { rootMargin = "250px" }
        )
        container.value.foreach(observer.observe(_))
        () => observer.disconnect()
      },
      Seq.empty
    )
    useEffect(
      () => {
        var active = true
        if (visible) {
          js.dynamicImport(MermaidRenderer).toFuture
            .flatMap(_.render(source, dark))
            .onComplete(outcome => if (active) setResult(Some(outcome)))
        }
        () => { active = false }
      },
      Seq(visible, source, dark)
    )
    result
  }

  private val component = React.component[js.Dynamic] { props =>
    val source = props.source.asInstanceOf[String]
    val container = useDomRef[dom.html.Div]()
    val result = useDiagram(container, source, props.dark.asInstanceOf[Boolean])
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
