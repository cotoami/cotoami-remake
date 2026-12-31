package marubinotto.vdom

import org.scalajs.dom
import scala.scalajs.js
import html.*

/** Isolated full link. Phase markers are inserted into a target copy of Root. */
object WalkProbe {
  def main(args: Array[String]): Unit = {
    val run: js.Function3[Int, Int, Int, Unit] = (size, stride, index) => {
      val host = dom.document.createElement("main")
      dom.document.body.appendChild(host)
      val root = Root(host)
      var live = 0
      var updates = 0
      val controller = Controller.Kind[Int, Unit] { (_, _, _) =>
        new Controller.Instance[Int] {
          def mount(input: Int): Unit = live += 1
          def update(input: Int): Unit = updates += 1
          def dispose(): Unit = live -= 1
        }
      }
      val local = Local.Kind[Int]()
      var pending = Option.empty[Local.Work]
      var increment = () => ()
      val row = Memo.Kind[Int](_ == _) { i =>
        val fields = if (stride > 0 && i % stride == 0)
          Seq(controller.bind(i)(_ => ())) else Seq.empty
        article(fields*)(
          Vector.fill(24)(span()("text")),
          local(0, w => pending = Some(w)) { (n, change) =>
            if (i == index) increment = () => change(_ + 1)
            div()(n)
          })
      }
      def submit() = root.render(div()(Vector.tabulate(size)(i => row(i, Some(i.toString)))))
      def mark(s: String) = js.Dynamic.global.walkMark(s)
      mark("mount")
      submit()
      val mounted = live
      require(mounted == (if (stride == 0) 0 else (size + stride - 1) / stride))
      for (_ <- 0 until 110) {
        mark("equal")
        submit()
        mark("local")
        increment()
        pending.get.run()
        pending = None
        mark("layout")
        host.getBoundingClientRect()
      }
      mark("dispose")
      root.unmount()
      mark("done")
      require(live == 0 && updates == 110 * (mounted + (if (stride > 0 && index % stride == 0) 1 else 0)))
      host.remove()
    }
    js.Dynamic.global.globalThis.walkRun = run
  }
}
