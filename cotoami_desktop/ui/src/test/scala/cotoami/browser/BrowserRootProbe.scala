package cotoami.browser

import cats.effect.unsafe.implicits.global
import org.scalajs.dom

/** Link the candidate alone, without Main's desktop window routing. */
object BrowserRootProbe {
  def main(args: Array[String]): Unit =
    App.runCandidate(dom.document.getElementById("app")).unsafeRunAndForget()
}
