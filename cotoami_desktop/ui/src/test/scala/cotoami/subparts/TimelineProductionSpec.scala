package cotoami.subparts

import cotoami.{Into, Msg}
import cotoami.models.*
import marubinotto.vdom.Root
import org.scalajs.dom
import scala.scalajs.js

private object TimelineObservers {
  var observing = 0
}
private class TimelineObserver extends js.Object {
  private var count = 0
  def observe(@scala.annotation.unused element: dom.Element): Unit = {
    count += 1
    TimelineObservers.observing += 1
  }
  def disconnect(): Unit = {
    TimelineObservers.observing -= count
    count = 0
  }
}

class TimelineProductionSpec extends MountedContent {
  import TimelineReplay.*

  test("200 posts: isolated edits, selection, pending prepend and filtered page") {
    mounted { (_, host, _) =>
      var shells, bodies = 0
      val view = new TimelineView(_ => fail("unexpected work"), () => shells += 1, () => bodies += 1)
      val send: Into[Msg] => Unit = _ => ()
      val initial = Vector.tabulate(200)(post)
      val m = model(initial)
      val root = Root(host)
      def show(posts: Vector[Coto], selected: Seq[Id[Coto]] = Nil, pending: Seq[WaitingPost] = Nil): Unit = {
        val cs = m.repo.cotos.copy(map = posts.map(c => c.id -> c).toMap, selectedIds = selected)
        root.render(view.posts(posts, pending, pending.nonEmpty, SectionTimeline.Options(), day)(
          using m.copy(repo = m.repo.copy(cotos = cs)), send))
      }
      try {
        show(initial)
        assert((shells, bodies) == (200, 200))
        val original = host.querySelector(".post")
        val button = original.querySelector("button").asInstanceOf[dom.HTMLElement]
        button.focus()
        val edited = initial.updated(88, post(88).copy(content = Some("replacement")))
        show(edited)
        assert((shells, bodies) == (201, 201))
        show(edited, Seq(initial.head.id))
        assert(bodies == 201 && host.querySelectorAll(".selected").length == 1)
        val pending = WaitingPost("0", Some("incoming"), None, None, false,
          m.repo.cotonomas.map.values.head)
        show(edited, pending = Seq(pending))
        assert(host.querySelector(".waiting-post").textContent.contains("incoming"))
        assert(host.querySelector(".more").getAttribute("aria-busy") == "true")
        show(post(200) +: edited)
        assert(host.querySelectorAll(".post")(1) == original && dom.document.activeElement == button)
        assert(host.querySelector(".waiting-post") == null && bodies == 202)
        show(edited.take(20))
        assert(host.querySelectorAll(".post").length == 20 && host.querySelector(".post") == original)
        show(edited)
        assert(bodies == 382)
      } finally root.unmount()
    }
  }

  test("media replacement disconnects observers and invalidates queued dialog actions") {
    mounted { (_, host, window) =>
      val global = js.Dynamic.global.globalThis
      val resize = global.ResizeObserver
      val intersection = global.IntersectionObserver
      val queue = scala.collection.mutable.Queue.empty[marubinotto.vdom.Local.Work]
      val md = new marubinotto.components.VMarkdown(work => queue.enqueue(work))
      val labels = marubinotto.components.ImageViewer.Labels()
      val root = Root(host)
      var opened, closed = 0
      def click(selector: String) =
        host.querySelector(selector).asInstanceOf[dom.HTMLElement].click()
      def show(url: String): Unit = root.render(marubinotto.vdom.html.group()(
        md.viewer.preview(url, labels),
        md("```mermaid\ngraph TD\nA-->B\n```", false, labels, _ => ())))
      try {
        global.ResizeObserver = js.constructorOf[TimelineObserver]
        global.IntersectionObserver = js.constructorOf[TimelineObserver]
        window.HTMLDialogElement.prototype.showModal = (() => opened += 1): js.Function0[Unit]
        window.HTMLDialogElement.prototype.close = (() => closed += 1): js.Function0[Unit]
        show("first")
        assert(TimelineObservers.observing == 1)
        click(".zoomable-image")
        queue.dequeue().run()
        assert(opened == 1 && TimelineObservers.observing == 3)
        click("dialog button:last-child")
        show("replacement")
        assert(closed == 1 && TimelineObservers.observing == 1)
        click(".zoomable-image")
        while (queue.nonEmpty) queue.dequeue().run()
        assert(opened == 2 && host.querySelector("dialog img").getAttribute("src") == "replacement")
        val old = host.querySelector(".zoomable-image").asInstanceOf[dom.HTMLElement]
        root.unmount()
        old.click()
        assert(closed == 2 && TimelineObservers.observing == 0 && queue.isEmpty)
      } finally {
        global.ResizeObserver = resize
        global.IntersectionObserver = intersection
        root.unmount()
      }
    }
  }
}
