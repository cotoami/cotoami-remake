package marubinotto.components

import scala.concurrent.Future
import scala.scalajs.js
import scala.scalajs.js.Dynamic.{literal => jso}
import scala.util.{Failure, Success}
import org.scalajs.dom
import org.scalajs.macrotaskexecutor.MacrotaskExecutor.Implicits._
import marubinotto.libs.mermaid.MermaidRenderer
import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

object MermaidDiagram {
  private enum RenderState {
    case Loading
    case Ready(image: DiagramImage)
    case Failed(message: String)
  }
  import RenderState._

  def apply(source: String, dark: Boolean): ReactNode =
    React.createElement(
      component,
      jso(source = source, dark = dark, key = source)
    )

  private def useDiagram(
      container: DomRef[dom.html.Div],
      source: String,
      dark: Boolean
  ): RenderState = {
    val (visible, setVisible) = useState(false)
    val (state, setState) = useState[RenderState](Loading)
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
            .onComplete {
              case Success(svg) if active => setState(Ready(DiagramImage(svg)))
              case Failure(error) if active =>
                setState(Failed(error.getMessage))
              case _ => ()
            }
        }
        () => { active = false }
      },
      Seq(visible, source, dark)
    )
    state
  }

  private val component = React.component[js.Dynamic] { props =>
    val source = props.source.asInstanceOf[String]
    val container = useDomRef[dom.html.Div]()
    val state = useDiagram(container, source, props.dark.asInstanceOf[Boolean])
    val (showCode, toggle) = useState(false)
    val (expanded, expand) = useState(false)
    val (message, report) = useState("")
    def action(task: => Future[Unit]): Unit = {
      report("")
      Future.delegate(task).failed.foreach(e => report(e.getMessage))
    }
    import DiagramViewer.control
    def sourceCode = pre()(code()(source))
    def switchView = control(if (showCode) "Diagram" else "Source") {
      toggle(!showCode)
    }
    def copySource = control("Copy", "Copy Mermaid source") {
      action(
        dom.window.navigator.clipboard.writeText(source).toFuture.map(_ =>
          report("Copied")
        )
      )
    }

    div(
      className := "mermaid-diagram",
      ref := container,
      onClick := (_.stopPropagation()),
      onDoubleClick := (_.stopPropagation())
    )(
      div(className := "diagram-tools")(
        state match {
          case Loading      => Fragment(switchView, copySource)
          case Failed(_)    => copySource
          case Ready(image) =>
            Fragment(
              switchView,
              copySource,
              control("SVG") { action(image.save("svg")) },
              control("PNG") { action(image.save("png")) },
              control("⛶", "Expand diagram") { expand(true) }
            )
        }
      ),
      Option.when(message.nonEmpty)(small(role := "status")(message)),
      state match {
        case Loading        => if (showCode) sourceCode else small()("Mermaid…")
        case Failed(reason) =>
          Fragment(pre(role := "alert")(reason), sourceCode)
        case Ready(image) =>
          Fragment(
            if (showCode) sourceCode
            else
              button(
                `type` := "button",
                className := "diagram-preview",
                onClick := (_ => expand(true))
              )(img(src := image.url, alt := "Mermaid diagram")()),
            Option.when(expanded)(DiagramViewer(image.url, () => expand(false)))
          )
      }
    )
  }
}
