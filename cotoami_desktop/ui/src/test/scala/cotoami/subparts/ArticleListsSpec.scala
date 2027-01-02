package cotoami.subparts

import cotoami.{Context, Into, Main, Msg}
import cotoami.models.*
import marubinotto.react.html.div
import org.scalajs.dom
import scala.scalajs.js

class ArticleListsSpec extends MountedContent {
  import TimelineReplay.*

  test("search preserves keyed content, switches to empty and releases observers") {
    mounted { (root, host, win) =>
      win.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
      val global = js.Dynamic.global.globalThis
      val resize = global.ResizeObserver
      val htmlElement = global.HTMLElement
      global.HTMLElement = win.HTMLElement
      val mutation = global.MutationObserver
      global.ResizeObserver = js.constructorOf[TimelineObserver]
      global.MutationObserver = win.MutationObserver
      try {
        val rows = Vector(post(1), post(2))
        given Context = model(rows)
        var messages = Vector.empty[Msg]
        given (Into[Msg] => Unit) = Main.AppDispatch(msg => messages :+= msg,
          Some(new TimelineView(_.run())))
        def show(items: Seq[Coto]): Unit =
          FlushMarkdown(() => root.render(PaneSearch(PaneSearch.Model(
            cotoIds = PaginatedIds(order = items.map(_.id)), loading = items.isEmpty))))
        show(rows)
        def first = host.querySelector(".flow-entry")
        val original = first
        assert(original.textContent.contains("Post 1"))
        first.querySelector(".select-check-box").asInstanceOf[dom.html.Button].click()
        assert(messages.last == Msg.Select(rows.head.id))
        val viewport = host.querySelector(".scroll-viewport")
        def scroll(): Unit = viewport.dispatchEvent(js.Dynamic.newInstance(win.Event)("scroll").asInstanceOf[dom.Event])
        scroll()
        assert(messages.last == PaneSearch.Msg.FetchMore.into)
        show(rows.reverse)
        assert(host.querySelector(".scroll-viewport") == viewport)
        assert(first.textContent.contains("Post 2"))
        if (PanelBuild.lists) assert(host.querySelectorAll(".flow-entry")(1) == original)
        show(Nil)
        assert(first == null && host.querySelector(".more").getAttribute("aria-busy") == "true")
        FlushMarkdown(() => root.render(div()()))
        assert(TimelineObservers.observing == 0)
        val count = messages.size
        scroll()
        assert(messages.size == count)
        val a = rows.head
        val b = rows.last
        val traversal = SectionTraversals.Traversal(a.id, Seq(b.id, Id("missing"), a.id))
        FlushMarkdown(() => root.render(div()(SectionTraversals(SectionTraversals.Model(Seq(traversal))))))
        assert(host.querySelector("#traversal-0-start").textContent.contains("Post 1"))
        assert(host.querySelector("#traversal-0-step-0").textContent.contains("Post 2"))
        assert(host.querySelectorAll(".traversal-step").length == 1)
        val edge = Ito(Id("pin"), a.nodeId, a.nodeId, a.id, b.id, None, None, 1, date, date)
        val siblings = Siblings(a, a.nodeId,
          Map(a.nodeId -> SiblingGroup(a, a.nodeId, Seq(edge -> b))))
        FlushMarkdown(() => root.render(pins.DocumentLayout(siblings, "app", summon[Context],
          summon[Into[Msg] => Unit])))
        assert(host.querySelector("#pin-pin .pinned-coto").textContent.contains("Post 2"))
        host.querySelector("#toc-pin-pin button").asInstanceOf[dom.html.Button].click()
        assert(messages.last == SectionPins.Msg.ScrollToPin(edge).into)
        FlushMarkdown(() => root.render(pins.MasonryLayout(siblings, Id("room"), 300)))
        assert(host.querySelector(".masonry-item .pinned-coto").textContent.contains("Post 2"))
        assert(TimelineObservers.observing > 0)
        FlushMarkdown(() => root.render(div()()))
        assert(TimelineObservers.observing == 0)
      } finally {
        global.ResizeObserver = resize
        global.HTMLElement = htmlElement
        global.MutationObserver = mutation
      }
    }
  }

  test("pinned children hide traversed articles and selection uses the current row") {
    mounted { (root, host, _) =>
      val a = post(1)
      val b = post(2)
      val edge = Ito(Id("edge"), a.nodeId, a.nodeId, a.id, b.id, Some("description"),
        None, 1, date, date)
      val siblings = Siblings(a, a.nodeId,
        Map(a.nodeId -> SiblingGroup(a, a.nodeId, Seq(edge -> b))))
      given Context = model(Seq(a, b))
      var messages = Vector.empty[Msg]
      val view = new TimelineView(_.run())
      given (Into[Msg] => Unit) = Main.AppDispatch(msg => messages :+= msg, Some(view))
      FlushMarkdown(() => root.render(pins.sectionSubCotos(siblings)))
      assert(host.querySelector(".sub-coto article").textContent.contains("Post 2"))
      assert(host.querySelector(".description").textContent == "description")
      val lists = new ArticleLists(view)
      val traversal = SectionTraversals.Traversal(a.id, Seq(b.id))
      FlushMarkdown(() => root.render(lists.children(siblings, Some((traversal, 0, None)))))
      assert(host.querySelector(".traversed") != null && host.querySelector("article") == null)
      FlushMarkdown(() => root.render(lists.selection(Seq(a, b))))
      val first = host.querySelector("article")
      FlushMarkdown(() => root.render(lists.selection(Seq(b, a))))
      assert(host.querySelectorAll("article")(1) == first)
      host.querySelector(".deselect").asInstanceOf[dom.html.Button].click()
      assert(messages.last == Msg.Deselect(b.id))
    }
  }
}
