package cotoami.subparts

import cotoami.{Into, Msg}
import marubinotto.components.MotionList
import marubinotto.react.ReactDOMClient
import marubinotto.vdom.Local
import org.scalajs.dom
import scala.scalajs.js

/** Linked separately. Keep both the renderer and delayed work alive across GC. */
object TimelineHeapProbe {
  import TimelineReplay.*
  private val pending = scala.collection.mutable.Queue.empty[Local.Work]
  private val view = new TimelineView(work => pending.enqueue(work))
  private val send: Into[Msg] => Unit = _ => ()
  private val global = js.Dynamic.global.globalThis

  private def visit(control: Boolean = false, allocation: Boolean = false): Unit = {
    val host = dom.document.createElement("div")
    dom.document.body.appendChild(host)
    val root = ReactDOMClient.createRoot(host)
    val base = Vector.tabulate(200)(post).updated(0, post(0).copy(summary = Some("fold")))
    for (i <- 1 to 20) {
      val edited = post(1).copy(content = Some(s"edit $i"))
      val posts = base.updated(1, edited)
      val initial = model(posts :+ post(999))
      val graph = scala.collection.immutable.HashSet(post(1000 + i).id)
      val m = initial.copy(repo = initial.repo.copy(graphLoaded = graph))
      global.watch("graph", graph.asInstanceOf[js.Any])
      global.watch("model", m.asInstanceOf[js.Any])
      global.watch("repository", m.repo.asInstanceOf[js.Any])
      global.watch("unrelated", m.repo.cotos.map(cotoami.models.Id("999")).asInstanceOf[js.Any])
      global.watch("edit", edited.asInstanceOf[js.Any])
      Sync(() => root.render(
        if (control) Frame(m, posts.map(_.id), send).control
        else MotionList(
          view.posts(posts, Nil, false, SectionTimeline.Options(), day)(using m, send),
          posts.map(_.id.uuid)
        )
      ))
    }
    global.watch("host", host)
    global.watch("row", host.getElementsByClassName("post")(0))
    if (!allocation) host.getElementsByClassName("content-toggle")(0).asInstanceOf[dom.HTMLElement].click()
    global.releaseVisit = (() => {
      Sync(() => root.unmount())
      host.remove()
    }): js.Function0[Unit]
  }

  def main(args: Array[String]): Unit = {
    global.visit = (() => visit()): js.Function0[Unit]
    global.allocationVisit = ((control: Boolean) => visit(control, true)): js.Function1[Boolean, Unit]
    global.drain = (() => pending.dequeueAll(_ => true).map(_.run()).size): js.Function0[Int]
  }
}
