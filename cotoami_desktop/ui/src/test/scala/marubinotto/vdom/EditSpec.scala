package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import scala.scalajs.js
import scala.util.Random
import html.*

class EditSpec extends AnyFunSuite {
  private case class Row(id: Int, revision: Int = 0, alternate: Boolean = false,
      extra: Boolean = false) {
    def view: VNode = group(Some(id.toString))(
      (if (alternate) article else div)(attr("data-rev") := revision.toString)(
        button(onClick := (_ => ()))(id, "/", revision)
      ),
      group()(Option.when(extra)(span()("extra")).toVector)
    )
  }

  test("seed 3017: fresh output, retained nodes and exact listener lifetimes") {
    Environment { (root, host) =>
      // Instrument only this window. Snapshot counts before each fresh mount.
      val proto = js.Dynamic.global.window.HTMLButtonElement.prototype
      var added = 0
      var removed = 0
      def track(name: String, record: () => Unit): Unit = {
        val original = proto.selectDynamic(name)
        val wrapper: js.ThisFunction2[js.Dynamic, String, js.Any, Unit] =
          (self, event, fn) => {
            if (event == "click") record()
            original.call(self, event, fn)
            ()
          }
        proto.updateDynamic(name)(wrapper)
      }
      track("addEventListener", () => added += 1)
      track("removeEventListener", () => removed += 1)

      val random = Random(3017)
      var rows = Vector.empty[Row]
      def nodes = rows.zipWithIndex.map { case (row, i) =>
        row.id -> (row.alternate, host.querySelectorAll("button")(i))
      }.toMap
      for (step <- 0 until 300) withClue(s"step $step: ") {
        val old = nodes
        val i = random.nextInt(rows.size.max(1))
        val j = random.nextInt(rows.size + 1)
        def edit(f: Row => Row) = rows.updated(i, f(rows(i)))
        rows = (if (rows.isEmpty) 0 else random.nextInt(8)) match {
          case 0 | 1 => rows.patch(j, Vector(Row(step)), 0)
          case 2 => rows.patch(i, Nil, 1)
          case 3 => rows.patch(i, Nil, 1).patch(j, Vector(rows(i)), 0)
          case 4 => rows.reverse
          case 5 => edit(r => r.copy(revision = step))
          case 6 => edit(r => r.copy(alternate = !r.alternate))
          case _ => edit(r => r.copy(extra = !r.extra))
        }
        val view = group()(rows.map(_.view))
        val a = added
        val d = removed
        root.render(view)
        val next = nodes
        val kept = old.count { case (id, (tag, node)) =>
          val retain = next.get(id).exists(_._1 == tag)
          assert(host.contains(node) == retain)
          if (retain) assert(next(id)._2 eq node)
          retain
        }
        assert(added - a == rows.size - kept)
        assert(removed - d == old.size - kept)
        val other = dom.document.createElement("main")
        val fresh = Root(other)
        try {
          fresh.render(view)
          assert(host.isEqualNode(other))
        } finally fresh.unmount()
      }
      root.unmount()
      assert(added == removed)
    }
  }
}
