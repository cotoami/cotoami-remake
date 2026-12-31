package marubinotto.react

import marubinotto.vdom
import org.scalajs.dom
import Hooks.*
import html.*

private[react] object Bridge {
  def apply(view: vdom.VNode) = component(view)

  private val component = FunctionalComponent[vdom.VNode] { view =>
    val host = useDomRef[dom.html.Div]()
    val nested = useRef(Option.empty[vdom.Root])
    useLayoutEffect(() => {
      val root = vdom.Root(host.value.get)
      nested.current = Some(root)
      () => {
        root.unmount()
        nested.current = None
      }
    }, Seq.empty)
    useLayoutEffect(() => nested.current.get.render(view))
    div(ref := host)()
  }
}
