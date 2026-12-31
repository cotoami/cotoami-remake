package cotoami.subparts

import cotoami.Model
import marubinotto.vdom
import scala.scalajs.js

class TimelineRetentionSpec extends MountedContent {
  import TimelineReplay.*

  // Lower bound only. Scala.js object fields expose inputs, but JS closure
  // environments, native DOM references and the GC heap are opaque.
  private def models(root: vdom.Root): Int = {
    val seen = js.Dynamic.newInstance(js.Dynamic.global.WeakSet)()
    var count = 0
    def visit(value: js.Any): Unit = {
      if (value != null && js.typeOf(value) == "object" &&
          !seen.has(value).asInstanceOf[Boolean]) {
        seen.add(value)
        val obj = value.asInstanceOf[js.Dynamic]
        if (value.asInstanceOf[Any].isInstanceOf[Model]) count += 1
        else js.Object.keys(obj.asInstanceOf[js.Object]).foreach(key => visit(obj.selectDynamic(key)))
      }
    }
    visit(root.asInstanceOf[js.Any])
    count
  }

  for (lane <- Seq("inner", "outer", "nested", "project")) {
    test(s"$lane model generations after sequential edits and teardown") {
      mounted { (_, host, _) =>
        val posts = Vector.tabulate(20)(post)
        var frame = Frame(model(posts), posts.map(_.id), _ => ())
        val root = vdom.Root(host)
        val slice = TimelineSlice(lane)
        root.render(slice(frame))
        for (cycle <- 1 to 3) {
          posts.foreach { p =>
            val m = frame.model
            val c = m.repo.cotos
            val revised = p.copy(content = Some(s"edit $cycle"))
            val next = c.copy(map = (c.map - p.id).updated(p.id, revised))
            frame = frame.copy(model = m.copy(repo = m.repo.copy(cotos = next)))
            root.render(slice(frame))
          }
          val count = models(root)
          info(s"$lane cycle $cycle: $count")
          assert(count == (lane match {
            case "project" => 0
            case "outer" => 1
            case _ => posts.size
          }))
        }
        root.unmount()
        slice.queue.stop()
        assert(models(root) == 0)
      }
    }
  }
}
