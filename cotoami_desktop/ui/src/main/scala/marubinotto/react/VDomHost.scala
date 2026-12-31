package marubinotto.react

import marubinotto.vdom
import org.scalajs.dom
import Hooks.*
import html.*

/** React owns the div and its class. Only the nested root writes children. */
object VDomHost {
  private case class Props(css: String, view: vdom.VNode)

  def apply(css: String, view: vdom.VNode): ComponentElement =
    component(Props(css, view))

  private val component = FunctionalComponent[Props] { props =>
    val host = useDomRef[dom.html.Div]()
    val nested = useRef(Option.empty[vdom.Root])
    useLayoutEffect(() => {
      val root = vdom.Root(host.value.get)
      nested.current = Some(root)
      () => {
        nested.current = None
        root.unmount()
      }
    }, Seq.empty)
    useLayoutEffect(() => nested.current.get.render(props.view))
    div(className := props.css, ref := host)()
  }
}
