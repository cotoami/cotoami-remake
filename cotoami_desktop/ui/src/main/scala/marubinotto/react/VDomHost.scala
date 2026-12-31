package marubinotto.react

import marubinotto.vdom
import org.scalajs.dom
import Hooks.*
import html.*

/** React owns the host element. Only the nested root writes children. */
object VDomHost {
  private case class Props(css: String, view: vdom.VNode)

  def apply(css: String, view: vdom.VNode): ComponentElement =
    component(Props(css, view))

  private val component = FunctionalComponent[Props] { props =>
    div(className := props.css, ref := useHost[dom.html.Div](props.view))()
  }

  lazy val header = FunctionalComponent[vdom.VNode] { view =>
    html.header(ref := useHost[dom.html.Element](view))()
  }

  val footer = FunctionalComponent[vdom.VNode] { view =>
    html.footer(ref := useHost[dom.html.Element](view))()
  }

  /** Attach to a stable, empty React element for the lifetime of the component. */
  def useHost[A <: dom.Element](view: vdom.VNode): DomRef[A] = {
    val host = useDomRef[A]()
    val nested = useRef(Option.empty[vdom.Root])
    useLayoutEffect(() => {
      val root = vdom.Root(host.value.get)
      nested.current = Some(root)
      () => {
        nested.current = None
        root.unmount()
      }
    }, Seq.empty)
    useLayoutEffect(() => nested.current.get.render(view))
    host
  }
}
