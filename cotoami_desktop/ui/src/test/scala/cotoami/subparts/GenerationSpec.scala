package cotoami.subparts

import cotoami.{Into, Msg}
import marubinotto.vdom
import scala.scalajs.js

class GenerationSpec extends MountedContent {
  import TimelineReplay.*

  // Compare identities without rooting the tracked generations in the walker.
  private def reachable(owner: Any): Any => Boolean = {
    val seen = js.Dynamic.newInstance(js.Dynamic.global.WeakSet)()
    def visit(x: js.Any): Unit =
      if (x != null && Set("object", "function")(js.typeOf(x)) &&
          !seen.has(x).asInstanceOf[Boolean]) {
        seen.add(x)
        if (js.typeOf(x) == "object") {
          val o = x.asInstanceOf[js.Dynamic]
          js.Object.keys(o.asInstanceOf[js.Object]).foreach(k => visit(o.selectDynamic(k)))
        }
      }
    visit(owner.asInstanceOf[js.Any])
    x => seen.has(x.asInstanceOf[js.Any]).asInstanceOf[Boolean]
  }

  for (lane <- Seq("inner", "outer", "nested", "project")) {
    test(s"$lane distinct inputs under edit and unrelated churn") {
      mounted { (_, host, _) =>
        val posts = Vector.tabulate(20)(post)
        val root = vdom.Root(host)
        val slice = TimelineSlice(lane)
        val send: Into[Msg] => Unit = _ => ()
        var f = Frame(model(posts), posts.map(_.id), send)
        val history = scala.collection.mutable.ArrayBuffer.empty[Vector[Any]]
        def counts(owner: Any) = {
          val found = reachable(owner)
          history.transpose.map(_.count(found)).toVector
        }
        root.render(slice(f))
        for (cycle <- 1 to 3) {
          posts.foreach { p =>
            val r = f.model.repo
            val sentinel = post(99).copy(content = Some(history.size.toString), updatedAtUtcIso = s"$date.${100+history.size}")
            val next = r.cotos.put(sentinel).put(p.copy(content = Some(s"edit $cycle"), updatedAtUtcIso = s"$date.$cycle"))
            f = f.copy(model = f.model.copy(repo = r.copy(cotos = next)))
            history += Vector(f.model, next.map, sentinel)
            root.render(slice(f))
          }
          val n = if (lane == "project") 0 else if (lane == "outer") 1 else 20
          info(s"$lane $cycle model/map/sentinel ${counts(root)}")
          assert(counts(root) == Vector.fill(3)(n))
          assert(counts(history) == Vector.fill(3)(20 * cycle))
        }
        val replacement: Into[Msg] => Unit = m => sys.error(m.toString)
        root.render(slice(f.copy(send = replacement)))
        val observed = reachable(root)
        assert(observed(replacement) && !observed(send))
        root.unmount()
        slice.queue.stop()
        assert(counts(root) == Vector(0,0,0) && slice.markdown.viewer.live == 0)
        assert(!reachable(root)(replacement))
      }
    }
  }

  test("the article projection drops graph work and unrelated busy flags") {
    mounted { (_, _, _) =>
      import scala.collection.immutable.HashSet
      val c = post(1)
      val other = post(2)
      val m = model(Vector(c,other))
      val busy = HashSet(c.id, other.id)
      val r = m.repo.copy(graphLoaded = busy, graphLoading = busy,
        reordering = busy, deleting = busy, pinning = busy)
      val row = Frame(m.copy(repo = r), Vector(c.id), _ => ()).rows.head._2.get
      val projected = TimelineProjection.project(row).context.repo
      assert(projected.graphLoaded.isEmpty && projected.graphLoading.isEmpty)
      assert(projected.reordering.isEmpty && projected.cotos.map.keySet == Set(c.id))
      assert(projected.deleting == Set(c.id) && projected.pinning == Set(c.id))
    }
  }

  test("200 rows isolate the map identity miss from actual body changes") {
    mounted { (_, _, _) =>
      val posts = Vector.tabulate(200)(post)
      val m = model(posts)
      val f = Frame(m, posts.map(_.id), _ => ())
      val r = m.repo
      val next = r.cotos.put(posts.head.copy(content = Some("Edited"), updatedAtUtcIso = date + ".1"))
      val before = f.rows.map(_._2.get)
      val after = f.copy(model = m.copy(repo = r.copy(cotos = next))).rows.map(_._2.get)
      val pairs = before.zip(after)
      assert(pairs.count((a,b) => a.reusable(b)) == 0)
      assert(pairs.count((a,b) => a.sameContent(b)) == 199)
      assert(pairs.count((a,b) => a.copy(context = b.context).reusable(b)) == 199)
      assert(before.map(ArticleInput.resolve).zip(after.map(ArticleInput.resolve))
        .count((a,b) => ArticleInput.same(a,b)) == 199)
      val projected = after.map(TimelineProjection.project)
      assert(projected.map(_.context.repo.cotos.map.size).sum == 200)
      assert(before.map(TimelineProjection.project).zip(projected)
        .count((a,b) => TimelineProjection.equal(a,b)) == 199)
    }
  }
}
