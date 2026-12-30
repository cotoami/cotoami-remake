package cotoami.subparts

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

@js.native
@JSImport("react-dom", "flushSync")
private object FlushSync extends js.Function1[js.Function0[Unit], Unit] {
  def apply(f: js.Function0[Unit]): Unit = js.native
}

@js.native
@JSImport("jsdom", "JSDOM")
private class TestDOM(@scala.annotation.unused markup: String) extends js.Object {
  val window: js.Dynamic = js.native
}
