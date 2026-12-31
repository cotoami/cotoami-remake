package marubinotto.react

import marubinotto.examples.WidgetProbe
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

object BridgeProbe {
  @js.native
  @JSImport("react-dom", "flushSync")
  private object Sync extends js.Function1[js.Function0[Unit], Unit] {
    def apply(f: js.Function0[Unit]): Unit = js.native
  }

  def main(args: Array[String]): Unit = {
    val host = dom.document.createElement("main")
    dom.document.body.appendChild(host)
    val root = ReactDOMClient.createRoot(host)
    WidgetProbe.run(host, v => Sync(() => root.render(Bridge(v))),
      () => Sync(() => root.unmount()),"bridge")
  }
}
