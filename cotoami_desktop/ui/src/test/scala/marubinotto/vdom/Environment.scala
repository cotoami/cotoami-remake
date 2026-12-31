package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

@js.native
@JSImport("jsdom", "JSDOM")
private class TestDOM(@scala.annotation.unused markup: String) extends js.Object {
  val window: js.Dynamic = js.native
}

private object Environment {
  def apply[A](run: (Root, dom.Element) => A): A = {
    val env = new TestDOM("<main>old</main>")
    val globals = js.Dynamic.global.globalThis
    val obj = js.Dynamic.global.Object
    val previous = List("window", "document").map(k =>
      k -> obj.getOwnPropertyDescriptor(globals, k))
    try {
      globals.window = env.window
      globals.document = env.window.document
      val host = dom.document.querySelector("main")
      val root = Root(host)
      try run(root, host)
      finally root.unmount()
    } finally {
      previous.foreach { case (k, descriptor) =>
        if (js.isUndefined(descriptor)) js.Dynamic.global.Reflect.deleteProperty(globals, k)
        else obj.defineProperty(globals, k, descriptor)
      }
      env.window.close()
    }
  }
}
