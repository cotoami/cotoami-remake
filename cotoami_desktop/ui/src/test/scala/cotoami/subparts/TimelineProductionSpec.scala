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

  test("reuse unchanged positions and invalidate changed inputs or destination") {
    mounted { (_, _, _) =>
      val view = new TimelineView(_ => ())
      val posts = Vector(post(1), post(2))
      val m = model(posts)
      val send: Into[Msg] => Unit = _ => ()
      def draw(ctx: cotoami.Model = m, items: Seq[Coto] = posts,
          loading: Boolean = false, handler: Into[Msg] => Unit = send) =
        view.posts(items, Nil, loading, SectionTimeline.Options(), day)(using ctx, handler)
          .asInstanceOf[marubinotto.vdom.VNode.Group].children
      def tree(loading: Boolean = false, waiting: Seq[WaitingPost] = Nil) =
        view.posts(posts, waiting, loading, SectionTimeline.Options(), day)(using m, send)
      val idle = tree()
      assert(idle eq tree())
      assert(idle ne tree(true))
      val pending = WaitingPost("0", Some("incoming"), None, None, false,
        m.repo.cotonomas.map.values.head)
      assert(idle ne tree(waiting = Seq(pending)))
      assert(tree(waiting = Seq(pending)) ne tree(waiting = Seq(pending)))
      val first = draw()
      val busy = draw(m.copy(hasOwnerPassword = true), posts.toList, true)
      assert(first.head eq busy.head)
      assert(first.last != busy.last)
      def invalidates(next: => Vector[marubinotto.vdom.VNode]): Unit = {
        val original = draw()
        assert(!(original.head eq next.head))
      }
      val revised = draw(items = posts.updated(1, posts.last.copy(content = Some("same date"))))
      assert(first.head eq revised.head)
      assert(!(first(1) eq revised(1)))
      invalidates(draw(items = posts.reverse))
      assert(draw().head eq draw(items = posts.take(1)).head)
      invalidates(draw(m.copy(databaseFolder = Some("new"))))
      invalidates(draw(m.copy(i18n = I18n.fromBcp47("ja"))))
      invalidates(draw(m.copy(repo = m.repo.copy(deleting = m.repo.deleting + posts.head.id))))
      invalidates(draw(handler = _ => fail("different destination")))
    }
  }

  test("re-resolve only changed posts, their reposts and incoming parent references") {
    mounted { (_, _, _) =>
      val view = new TimelineView(_ => ())
      val parent = post(5)
      val child = post(6)
      val repost = post(7).copy(repostOfId = Some(parent.id))
      val all = Vector.tabulate(200)(post).updated(5, parent).updated(6, child).updated(7, repost)
      val m = model(all)
      val edge = Ito(Id("e"), parent.nodeId, parent.nodeId, parent.id, child.id, None, None, 0, date, date)
      val r = m.repo.copy(itos = m.repo.itos.put(edge))
      val send: Into[Msg] => Unit = _ => ()
      def draw(items: Vector[Coto], value: Option[Coto]) = {
        val rest = r.cotos.map - parent.id
        val cs = r.cotos.copy(map = value.fold(rest)(c => rest.updated(c.id, c)))
        view.posts(items, Nil, false, SectionTimeline.Options(), day)(
          using m.copy(repo = r.copy(cotos = cs)), send)
          .asInstanceOf[marubinotto.vdom.VNode.Group].children.take(200)
      }
      def changed(a: Vector[marubinotto.vdom.VNode], b: Vector[marubinotto.vdom.VNode]) =
        a.indices.filter(i => !(a(i) eq b(i)))
      val before = draw(all, Some(parent))
      val edited = parent.copy(content = Some("same timestamp"))
      val updated = all.updated(5, edited)
      val after = draw(updated, Some(edited))
      assert(changed(before, after) == Seq(5, 6, 7))
      val missing = draw(updated, None)
      assert(changed(after, missing) == Seq(6, 7))
      assert(changed(missing, draw(updated, Some(edited))) == Seq(6, 7))
    }
  }

  test("recheck permissions when the root post loads or disappears") {
    mounted { (_, _, _) =>
      val root = post(1).copy(id = Id("root"))
      val repo = model(Vector(root)).repo
      val node = Node(root.nodeId, new dom.Blob(js.Array("icon")), "self", Some(Id("room")), 1, date)
      val missing = repo.copy(nodes = repo.nodes.copy(map = Map(node.id -> node)),
        cotos = repo.cotos.copy(map = Map.empty))
      assert(missing.canRepost(root.id))
      val loaded = missing.copy(cotos = repo.cotos)
      assert(!loaded.canRepost(root.id) && !loaded.canPin(root.id))
      assert(loaded.copy(cotos = missing.cotos).canRepost(root.id))
      val view = new TimelineView(_ => ())
      val m = model(Vector(root))
      val send: Into[Msg] => Unit = _ => ()
      def draw(r: cotoami.repository.Root) =
        view.posts(Vector(root), Nil, false, SectionTimeline.Options(), day)(
          using m.copy(repo = r), send).asInstanceOf[marubinotto.vdom.VNode.Group].children.head
      val before = draw(missing)
      val current = draw(loaded)
      assert(!(before eq current) && !(current eq draw(missing)))
    }
  }

  test("refresh hidden rooms without hiding changes to visible labels") {
    mounted { (_, _, _) =>
      val other = Cotonoma(Id("other"), Id("n"), Id("outside"), "Outside", date, date)
      val posts = Vector(post(1).copy(postedInId = Some(Id("room"))),
        post(2).copy(postedInId = Some(other.id)))
      val view = new TimelineView(_ => ())
      val m = model(posts)
      val focused = m.repo.cotonomas.focused.get
      val send: Into[Msg] => Unit = _ => ()
      def draw(here: Cotonoma, there: Cotonoma) = {
        val rooms = m.repo.cotonomas.copy(map = Map(here.id -> here, there.id -> there))
        view.posts(posts, Nil, false, SectionTimeline.Options(), day)(
          using m.copy(repo = m.repo.copy(cotonomas = rooms)), send)
          .asInstanceOf[marubinotto.vdom.VNode.Group].children
      }
      val before = draw(focused, other)
      val refreshed = draw(focused.copy(name = "Hidden"), other.copy(name = "Changed"))
      assert(before.head eq refreshed.head)
      assert(!(before(1) eq refreshed(1)))
    }
  }

  test("200 posts: isolated edits, selection, pending prepend and filtered page") {
    mounted { (_, host, _) =>
      var shells, bodies, tools = 0
      val view = new TimelineView(_ => fail("unexpected work"), () => shells += 1, () => bodies += 1, () => tools += 1)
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
        val actions = tools
        show(edited, Seq(initial.head.id))
        assert(host.querySelectorAll(".new-ito").length == 199)
        assert(tools == actions && actions > 0)
        assert(dom.document.activeElement == button)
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

  test("shared tool descriptions keep independent DOM, labels and current row actions") {
    mounted { (_, host, _) =>
      val view = new TimelineView(_ => fail("unexpected work"))
      val posts = Vector(post(1), post(2))
      val m = model(posts)
      val root = Root(host)
      var offered = Vector.empty[Msg]
      def show(ctx: cotoami.Model, send: Into[Msg] => Unit): Unit =
        root.render(view.posts(posts, Nil, false, SectionTimeline.Options(), day)(using ctx, send))
      def button(i: Int) = host.querySelectorAll(".select-check-box")(i).asInstanceOf[dom.HTMLButtonElement]
      try {
        show(m, msg => offered :+= msg.into)
        val first = button(0)
        val second = button(1)
        assert(first.firstChild != second.firstChild)
        assert(first.getAttribute("data-tooltip") == m.i18n.text.Select)
        second.click()
        assert(offered == Vector(Msg.Select(posts(1).id)))
        val ja = I18n.fromBcp47("ja")
        val selected = m.repo.cotos.copy(selectedIds = Seq(posts.head.id))
        var latest = Vector.empty[Msg]
        show(m.copy(i18n = ja, repo = m.repo.copy(cotos = selected)), msg => latest :+= msg.into)
        assert(button(0) == first && button(1) == second)
        assert(first.getAttribute("data-tooltip") == ja.text.Deselect)
        assert(second.getAttribute("data-tooltip") == ja.text.Select)
        assert(first.textContent == "check_box" && second.textContent == "check_box_outline_blank")
        first.click()
        second.click()
        assert(latest == Vector(Msg.Deselect(posts.head.id), Msg.Select(posts(1).id)))
        assert(offered.size == 1)
      } finally root.unmount()
    }
  }

  test("editor visibility changes only dependent controls across 200 rows") {
    mounted { (_, host, _) =>
      import modeless.ModelessEditCoto
      var bodies, tools = 0
      val view = new TimelineView(_ => fail("unexpected work"),
        onBody = () => bodies += 1, onTools = () => tools += 1)
      val posts = Vector.tabulate(200)(post)
      val m = model(posts)
      val root = Root(host)
      var offered = List.empty[Msg]
      val send: Into[Msg] => Unit = msg => offered = msg.into :: offered
      def show(rows: Vector[Coto], editing: Boolean): Unit = {
        val cs = m.repo.cotos.copy(map = rows.map(c => c.id -> c).toMap)
        val dialogs = m.modeless.copy(editCoto = Option.when(editing)(ModelessEditCoto.Model(rows.head)._1))
        root.render(view.posts(rows, Nil, false, SectionTimeline.Options(), day)(
          using m.copy(repo = m.repo.copy(cotos = cs), modeless = dialogs), send))
      }
      try {
        show(posts, false)
        val edit = host.querySelector(".edit-coto").asInstanceOf[dom.HTMLButtonElement]
        val select = host.querySelector(".select-check-box").asInstanceOf[dom.HTMLElement]
        select.focus()
        assert(tools == 200 && bodies == 200 && !edit.disabled)
        show(posts, true)
        assert(host.querySelectorAll(".edit-coto:disabled").length == 200)
        assert(edit.disabled && !edit.hasAttribute("data-tooltip"))
        assert(tools == 200 && bodies == 200)
        val revised = posts.head.copy(content = Some("saved revision"))
        show(posts.updated(0, revised), false)
        assert(tools == 201 && bodies == 201)
        assert(dom.document.activeElement == select && host.querySelector(".edit-coto") == edit)
        assert(!edit.disabled && edit.hasAttribute("data-tooltip"))
        edit.click()
        offered.head match {
          case Msg.ModelessEditCotoMsg(ModelessEditCoto.Msg.Open(value)) => assert(value eq revised)
          case other => fail(other.toString)
        }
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

  test("prepend with refreshed room: reuse 200 shells and resolve the current repost target") {
    mounted { (_, host, _) =>
      var shells, bodies = 0
      val view = new TimelineView(_ => fail("unexpected work"), () => shells += 1, () => bodies += 1)
      val posts = Vector.tabulate(201)(i => post(i).copy(postedInId = Some(Id("room"))))
      val initial = model(posts)
      val room = initial.repo.cotonomas.focused.get
      var current = initial
      var deliveries = 0
      val send: Into[Msg] => Unit = msg => {
        deliveries += 1
        current = cotoami.Main.update(msg.into, current)._1
      }
      val root = Root(host)
      def show(items: Seq[Coto]): Unit =
        root.render(view.posts(items, Nil, false, SectionTimeline.Options(), day)(using current, send))
      def replace(next: Cotonoma): Unit = {
        val r = current.repo
        current = current.copy(repo = r.copy(cotonomas = r.cotonomas.copy(map = Map(next.id -> next))))
      }
      try {
        show(posts.tail)
        val trigger = host.querySelector(".repost-coto").asInstanceOf[dom.HTMLElement]
        replace(room.copy())
        show(posts)
        assert((shells, bodies) == (201, 201))
        val renamed = room.copy(name = "latest")
        replace(renamed)
        show(posts)
        assert((shells, bodies) == (201, 201))
        trigger.click()
        val dialog = current.modalStack.get[Modal.Repost].get.model
        assert(deliveries == 1 && (dialog.coto eq posts(1)) && (dialog.alreadyPostedIn.head eq renamed))
      } finally root.unmount()
    }
  }

  test("queued repost rechecks deletion, root permission and same-ID edits at delivery") {
    mounted { (_, _, _) =>
      val original = post(1)
      val action = Modal.Msg.OpenRepost(original.id)
      val removed = model(Nil)
      assert(Modal.update(action, removed)(using removed)._1 eq removed)
      val latest = original.copy(content = Some("replacement"))
      val ready = model(Seq(latest))
      val opened = Modal.update(action, ready)(using ready)._1
      assert(opened.modalStack.get[Modal.Repost].get.model.coto eq latest)
      val r = ready.repo
      val room = r.cotonomas.focused.get.copy(cotoId = original.id)
      val node = Node(original.nodeId, new dom.Blob(js.Array("icon")), "self", Some(room.id), 1, date)
      val restricted = ready.copy(repo = r.copy(
        nodes = r.nodes.copy(map = Map(node.id -> node)),
        cotonomas = r.cotonomas.copy(map = Map(room.id -> room))))
      assert(!restricted.repo.canRepost(original.id))
      assert(Modal.update(action, restricted)(using restricted)._1 eq restricted)
    }
  }
}
