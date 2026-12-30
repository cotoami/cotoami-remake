package marubinotto

import scala.scalajs.js
import scala.scalajs.js.annotation.JSGlobal

// Installed by the diagnostic Vite entry point before the app starts.
@js.native
@JSGlobal("cotoamiMetrics")
object RenderMetrics extends js.Object {
  def article(): Unit = js.native
  def markdown(): Unit = js.native
  def publish(message: js.Any, editor: String, content: String): Unit = js.native
  def update(message: js.Any): Unit = js.native
  def updated(valid: Boolean, loaded: Int): Unit = js.native
  def request(): Int = js.native
  def commit(revision: Int): Unit = js.native
  def clicked(message: js.Any, action: String, id: String): Unit = js.native
}
