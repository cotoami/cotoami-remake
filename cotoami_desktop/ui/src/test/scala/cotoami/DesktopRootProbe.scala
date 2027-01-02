package cotoami

import cats.effect.unsafe.implicits.global
import org.scalajs.dom

/** Link the desktop candidate without the browser window entry. */
object DesktopRootProbe {
  def main(args: Array[String]): Unit =
    Main.runCandidate(dom.document.getElementById("app")).unsafeRunAndForget()
}
