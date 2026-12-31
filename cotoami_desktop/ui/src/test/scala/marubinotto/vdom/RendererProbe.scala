package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import html.*

object RendererProbe {
  def main(args: Array[String]): Unit = {
    val host = dom.document.createElement("main")
    dom.document.body.appendChild(host)
    val root = Root(host)
    val part = Controller.Part.input()
    def tree(i: Int, mismatch: Int) = div()(Vector.tabulate(200) { j =>
      val id = if (j == mismatch && i % 2 == 1) "other" else j.toString
      group(Some(id))(span(className := "x")(i + j), None, button()("ok"))
    })
    var sink = Vector.empty[VNode]
    val run: js.Function2[String, Int, Double] = (mode, n) => {
      val mismatch = mode.toIntOption.getOrElse(-1)
      val a = tree(0, mismatch)
      val b = tree(1, mismatch)
      val mounts = mode == "mount" || mode == "dispose"
      val patch = mode == "patch" || mode == "update" || mismatch >= 0
      if (patch || mode == "dispose") root.render(a)
      val start = dom.window.performance.now()
      if (mode == "mount") root.render(a)
      else if (mode == "dispose") root.unmount()
      else if (patch) {
        var i = 1
        while (i <= n) {
          root.render(if (mode == "update") tree(i % 2, -1) else if (i % 2 == 0) a else b)
          i += 1
        }
      } else if (mode != "empty") {
        sink = Vector.tabulate(n) { i =>
          val s = i.toString
          mode match {
            case "tag" => input()
            case "class" => input(className := s)
            case "attrs" => input(className := s, attr("title") := s, style("color") := s)
            case "events" => input(className := s, onClick := (_ => host.id = s),
              onChange := (_ => host.id = s), onInput := (_ => host.id = s))
            case "part" => input(className := s, part.bind)
            case "children" => div()(i, s, None, Vector(VNode.Empty))
          }
        }
      }
      val elapsed = dom.window.performance.now() - start
      if (patch || mode == "mount") require(host.textContent.startsWith("0ok1ok"))
      if (!mounts && !patch && mode != "empty") {
        require(sink.size == n)
        js.Dynamic.global.globalThis.rendererSink = sink.asInstanceOf[js.Any]
      }
      root.unmount()
      require(host.firstChild == null)
      elapsed
    }
    js.Dynamic.global.globalThis.rendererRun = run
  }
}
