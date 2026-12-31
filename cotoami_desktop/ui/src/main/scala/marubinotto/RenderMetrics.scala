package marubinotto

import scala.scalajs.js
import scala.scalajs.js.annotation.JSGlobal

// Installed by the diagnostic Vite entry point before the app starts.
@js.native
@JSGlobal("cotoamiMetrics")
object RenderMetrics extends js.Object {
  def bind(noop: js.Function0[Unit], more: js.Function0[Unit]): Unit = js.native
  def noop(token: js.Any): Unit = js.native
  def article(): Unit = js.native
  def markdown(): Unit = js.native
  def publish(message: js.Any, editor: String, content: String): Unit = js.native
  def update(message: js.Any): Unit = js.native
  def publishedField(field: String): Unit = js.native
  def updated(valid: Boolean, loaded: Int, fetchNumber: Int): Unit = js.native
  def skipped(): Unit = js.native
  def request(): Int = js.native
  def commit(revision: Int): Unit = js.native
  def clicked(message: js.Any, action: String, id: String): Unit = js.native
}
