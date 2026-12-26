package marubinotto.libs.mermaid

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import org.scalajs.dom

@js.native
@JSImport("mermaid", JSImport.Default)
private object Mermaid extends js.Object {
  def initialize(config: js.Object): Unit = js.native
  def render(
      id: String,
      source: String,
      container: dom.Element
  ): js.Promise[RenderResult] = js.native
}

@js.native
private trait RenderResult extends js.Object {
  val svg: String = js.native
}
