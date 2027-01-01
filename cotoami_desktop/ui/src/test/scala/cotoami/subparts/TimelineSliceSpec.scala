package cotoami.subparts

import cotoami.{Into, Msg}
import cotoami.models.*
import cotoami.subparts.modeless.{ModelessEditCoto, ModelessSubcoto}
import marubinotto.{react, vdom}
import org.scalajs.dom

class TimelineSliceSpec extends MountedContent {
  import TimelineReplay.*

  for (lane <- Seq("production", "react", "host", "direct", "host-row", "direct-row", "host-body", "direct-body",
      "react-project", "host-inner", "direct-inner", "host-outer", "direct-outer",
      "host-nested", "direct-nested", "host-project", "direct-project")) {
    test(s"$lane: real repository delivery, focus, controls and content") {
      mounted { (root, host, _) =>
        val slice = TimelineSlice(lane.split("-").last)
        val production = new TimelineView(slice.queue.local)
        val direct = Option.when(lane.startsWith("direct"))(vdom.Root(host))
        val location = Geolocation(10, 20)
        val a = post(1).copy(geolocation = Some(location))
        val b = post(2)
        val rich = post(3).copy(content = Some(
          """<script>alert(1)</script>
            |
            |[bad](javascript:bad)
            |
            |- [x] task
            |
            || A | B |
            ||---|---|
            || a | b |
            |
            |~~~js
            |const a = 1
            |~~~""".stripMargin))
        val posts = Vector(a, b, rich)
        val m = model(posts)
        val r = m.repo
        var offered = Vector.empty[Msg]
        val send: Into[Msg] => Unit = msg => offered :+= msg.into
        val base = Frame(m, posts.map(_.id), send)
        def show(f: Frame): Unit = direct match {
          case Some(d) => d.render(slice(f))
          case None if lane == "production" =>
            Sync(() => root.render(marubinotto.components.MotionList(
              production.posts(f.ids.map(f.model.repo.cotos.map), Nil, false, f.options, f.today)(
                using f.model, f.send), f.ids.map(_.uuid), "posts")))
          case None => Sync(() => root.render(if (lane.startsWith("host")) react.Bridge(slice(f)) else f.render(lane == "react-project")))
        }
        def q(s: String) = host.querySelector(s).asInstanceOf[dom.HTMLElement]
        def count(s: String) = host.querySelectorAll(s).length
        def select(ids: Id[Coto]*) = show(base.copy(model = m.copy(
          repo = r.copy(cotos = r.cotos.copy(selectedIds = ids)))))
        try {
          show(base)
          assert(count(".posts > .post > article") == 3)
          assert(q("script") == null && host.textContent.contains("<script>"))
          assert(q("table td").textContent == "a" && q(".hljs-keyword") != null)
          assert(q("input").asInstanceOf[dom.html.Input].checked && q("input[disabled]") != null)
          assert(!q("[data-flip-id='3'] a").getAttribute("href").startsWith("javascript:"))
          val first = q("article")
          val button = q(".select-check-box")
          button.focus()
          show(base.copy(model = m.copy(hasOwnerPassword = true)))
          assert(dom.document.activeElement == button)
          button.click()
          select(a.id)
          assert(first.classList.contains("selected") && count(".new-ito") == 2)
          q(".select-check-box").click()
          assert(offered == Vector(Msg.Select(a.id), Msg.Deselect(a.id)))
          select(a.id, b.id)
          assert(count(".selected") == 2 && count(".new-ito") == 1)
          select(b.id)
          assert(!first.classList.contains("selected") && count(".new-ito") == 2)
          select()
          assert(count(".selected") == 0 && count(".new-ito") == 0)
          show(base.copy(model = m.copy(repo = r.copy(nodes = r.nodes.copy(selfSettings = None)))))
          assert(q(".edit-coto") == null)
          show(base.copy(model = m.copy(repo = r.copy(
            deleting = r.deleting + a.id, pinning = r.pinning + a.id),
            geomap = m.geomap.copy(focusedLocation = Some(location)),
            modeless = m.modeless.copy(editCoto = Some(ModelessEditCoto.Model(a)._1),
              subcoto = Some(ModelessSubcoto.Model(a.id, Nil, None))))))
          assert(q(".being-deleted .pin-coto:disabled") != null && q(".geolocation.focused") != null)
          assert(q(".edit-coto:disabled") != null && q(".add-sub-coto:disabled") != null)
          val edited = a.copy(content = Some("Revised"))
          val updated = r.cotos.copy(map = (r.cotos.map - a.id).updated(a.id, edited))
          show(base.copy(model = m.copy(repo = r.copy(cotos = updated))))
          assert(first == q("article") && first.textContent.contains("Revised"))
          q(".edit-coto").click()
          offered.last match {
            case Msg.ModelessEditCotoMsg(ModelessEditCoto.Msg.Open(value)) => assert(value eq edited)
            case _ => fail("wrong edit")
          }
          val author = Node(Id("remote"), new dom.Blob(scala.scalajs.js.Array("icon"), new dom.BlobPropertyBag {}), "Ada", None, 1, date)
          val renamed = author.copy(name = "Grace", version = 2)
          val remote = a.copy(postedById = author.id)
          val authored = r.cotos.copy(map = (r.cotos.map - a.id).updated(a.id, remote))
          try {
            for (node <- Seq(author, renamed)) {
              val nodes = r.nodes.copy(map = r.nodes.map.updated(node.id, node))
              show(base.copy(model = m.copy(repo = r.copy(nodes = nodes, cotos = authored))))
              assert(q("address.author .name").textContent == node.name)
              assert(q("address.author img").getAttribute("alt") == node.name)
            }
          } finally {
            author.revokeIconUrl()
            renamed.revokeIconUrl()
          }
          val edge = Ito(Id("e"), a.nodeId, a.nodeId, a.id, b.id, None, None, 0, date, date)
          val pin = edge.copy(sourceCotoId = Id("root"))
          show(base.copy(model = m.copy(repo = r.copy(itos = r.itos.put(pin)))))
          assert(q("[data-flip-id='2'] .pinned") != null)
          val room = Cotonoma(Id("other"), a.nodeId, Id("elsewhere"), "Other", date, date)
          val associated = a.copy(postedInId = Some(room.id))
          def inRoom(label: String): Unit = {
            val rooms = r.cotonomas.copy(map = r.cotonomas.map.updated(room.id, room.copy(name = label)))
            val items = r.cotos.copy(map = (r.cotos.map - a.id).updated(a.id, associated))
            show(base.copy(model = m.copy(repo = r.copy(cotos = items, cotonomas = rooms))))
            assert(q(".also-posted-in").textContent == label)
          }
          inRoom("Other")
          inRoom("Renamed")
          // The focused room is omitted from visible labels but belongs
          // to the repost payload. Replace only its reference and name.
          val current = r.cotonomas.focused.get
          val here = a.copy(postedInId = Some(current.id))
          val items = r.cotos.copy(map = (r.cotos.map - a.id).updated(a.id, here))
          for (room <- Seq(current, current.copy(name = "Renamed here"))) {
            val rooms = r.cotonomas.copy(map = Map(room.id -> room))
            show(base.copy(model = m.copy(repo = r.copy(cotos = items, cotonomas = rooms))))
            assert(q(".also-posted-in") == null && q("article") == first)
            val previous = offered.size
            q(".repost-coto").click()
            assert(offered.size == previous + 1)
            offered.last match {
              case Msg.ModalMsg(action: Modal.Msg.OpenRepost) if lane == "production" =>
                val latest = m.copy(repo = r.copy(cotos = items, cotonomas = rooms))
                val dialog = Modal.update(action, latest)(using latest)._1.modalStack.get[Modal.Repost].get.model
                assert(dialog.originalCoto eq here)
                assert(dialog.alreadyPostedIn.head eq room)
              case Msg.ModalMsg(Modal.Msg.OpenModal(Modal.Repost(dialog), _)) =>
                assert(dialog.originalCoto eq here)
                assert(dialog.alreadyPostedIn.head eq room)
              case _ => fail("wrong repost payload")
            }
          }
          val linked = r.copy(itos = r.itos.put(edge))
          show(base.copy(model = m.copy(repo = linked)))
          assert(q(".parent").textContent.contains("Post"))
          show(base.copy(model = m.copy(repo = linked.copy(cotos = updated))))
          assert(q(".parent").textContent.trim == "Revised")
          q(".parent").click()
          assert(offered.last == Msg.FocusCoto(a.id))
          show(base.copy(model = m.copy(repo = linked), options = SectionTimeline.Options(false)))
          assert(q(".parent") == null)
          show(base.copy(model = m.copy(i18n = I18n.fromBcp47("ja"),
            resourceDir = Some("fixture")), today = day.plusDays(1)))
          assert(q(".select-check-box").getAttribute("data-tooltip") == "選択")
          show(base)
          val saved = offered
          var latest = Vector.empty[Msg]
          show(base.copy(send = msg => latest :+= msg.into))
          q(".body a").click()
          q(".select-check-box").click()
          assert(saved == offered && latest == Vector(
            Msg.PaneStockMsg(PaneStock.Msg.OpenBrowser("https://example.org/1")), Msg.Select(a.id)))
        } finally {
          direct.foreach(_.unmount())
          slice.queue.stop()
        }
      }
    }

    test(s"$lane: unresolved reposts, independent disclosure and dead visits") {
      mounted { (root, host, _) =>
        val slice = TimelineSlice(lane.split("-").last)
        val production = new TimelineView(slice.queue.local)
        val direct = Option.when(lane.startsWith("direct"))(vdom.Root(host))
        val a = post(1).copy(summary = Some("Folded"))
        val posts = Vector(post(2), post(3)).map(_.copy(repostOfId = Some(a.id)))
        val unresolved = model(posts)
        val ready = model(posts :+ a)
        val frame = Frame(ready, posts.map(_.id), _ => ())
        def show(f: Frame, key: String = "list"): Unit = direct match {
          case Some(d) => d.render(slice(f))
          case None if lane == "production" =>
            Sync(() => root.render(marubinotto.components.MotionList(
              production.posts(f.ids.map(f.model.repo.cotos.map), Nil, false, f.options, f.today)(
                using f.model, f.send), f.ids.map(_.uuid), key)))
          case None => Sync(() => root.render(if (lane.startsWith("host")) react.Bridge(slice(f)).withKey(key) else f.render(lane == "react-project")))
        }
        def q(s: String) = host.querySelector(s).asInstanceOf[dom.HTMLElement]
        def toggle(): Unit = Sync(() => q(".content-toggle").click())
        try {
          show(frame.copy(model = unresolved))
          val first = q(".post")
          assert(first != null && q("article") == null)
          show(frame)
          assert(q(".post") == first && q("strong") == null)
          toggle()
          slice.queue.drain()
          assert(first.querySelector("strong") != null && host.querySelectorAll("strong").length == 1)
          show(frame.copy(ids = frame.ids.reverse :+ a.id))
          assert(host.querySelectorAll(".post")(1) == first && first.querySelector("strong") != null)
          show(frame.copy(ids = Vector.empty))
          assert(slice.retained == 0)
          show(frame)
          assert(q("strong") == null && q(".post") != first)
          toggle()
          show(frame.copy(ids = Vector.empty))
          assert(slice.retained == 0)
          show(frame)
          slice.queue.drain()
          show(frame)
          assert(q("strong") == null)
          if (lane.startsWith("host") || lane == "production") {
            val old = q(".post")
            slice.reset()
            show(frame, "other")
            assert(old != q(".post"))
          }
        } finally {
          direct.foreach(_.unmount())
          slice.queue.stop()
        }
      }
    }
  }

  for (seed <- Seq(701, 811, 997)) test(s"seed $seed: independent roots agree after each repository and local delivery") {
    mounted { (_, host, _) =>
      val random = new scala.util.Random(seed)
      val posts = Vector.tabulate(5)(i => post(i).copy(summary = Option.when(i == 0)("Fold")))
      val m = model(posts)
      val lanes = Vector("eager", "row", "body", "inner", "outer", "nested", "project").map { variant =>
        val el = dom.document.createElement("div")
        host.appendChild(el)
        (el, vdom.Root(el), TimelineSlice(variant))
      }
      var delivered = Vector.empty[Int]
      var generation = -1
      def destination(id: Int): Into[Msg] => Unit = _ => delivered :+= id
      var frame = Frame(m, posts.map(_.id), destination(generation))
      def compare(): Unit = {
        val output = lanes.map(_._1.innerHTML.replace("<!--[-->", "").replace("<!--]-->", ""))
        assert(output.distinct.length == 1)
      }
      try {
        for (step <- 0 until 60) {
          val repo = frame.model.repo
          val items = repo.cotos
          val id = posts(random.nextInt(posts.length)).id
          val next = random.nextInt(6) match {
            case 0 => frame.copy(ids = random.shuffle(frame.ids))
            case 1 => frame.copy(model = frame.model.copy(repo = repo.copy(
              cotos = items.copy(selectedIds = Vector(id)))))
            case 2 =>
              val edited = items.map(id).copy(content = Some(s"**$step**"))
              frame.copy(model = frame.model.copy(repo = repo.copy(
                cotos = items.copy(map = (items.map - id).updated(id, edited)))))
            case 3 => frame.copy(model = frame.model.copy(repo = repo.copy(
              cotos = items.put(post(100 + step)))))
            case 4 =>
              generation = step
              frame.copy(send = destination(step))
            case _ => frame
          }
          frame = next
          lanes.foreach { (_, root, slice) => root.render(slice(frame)) }
          compare()
          delivered = Vector.empty
          lanes.foreach { (el, _, _) =>
            el.querySelector(".select-check-box").asInstanceOf[dom.HTMLElement].click()
          }
          assert(delivered == Vector.fill(lanes.size)(generation))
          if (step % 7 == 0) {
            lanes.foreach { (el, _, slice) =>
              el.querySelector(".content-toggle").asInstanceOf[dom.HTMLElement].click()
              slice.queue.drain()
            }
            compare()
          }
        }
      } finally lanes.foreach { (el, root, slice) =>
        root.unmount()
        slice.queue.stop()
        el.remove()
      }
    }
  }

  test("projection retains each independent invalidation and drops unrelated records") {
    mounted { (_, _, _) =>
      val c = post(0)
      val m = model(Vector(c))
      val r = m.repo
      val base = Frame(m, Vector(c.id), _ => ())
      def project(f: Frame) = TimelineProjection.project(f.rows.head._2.get)
      val first = project(base)
      def equal(f: Frame) = TimelineProjection.equal(first, project(f))
      assert(equal(base.copy(model = m.copy(repo = r.copy(cotos = r.cotos.put(post(1)))))))
      assert(!equal(base.copy(today = day.plusDays(1))))
      assert(!equal(base.copy(model = m.copy(time = m.time.setZoneOffsetInSeconds(3600)))))
      assert(!equal(base.copy(model = m.copy(resourceDir = Some("fixture")))))
      assert(!equal(base.copy(model = m.copy(databaseFolder = Some("fixture")))))
      assert(!equal(base.copy(model = m.copy(repo = r.copy(deleting = r.deleting + c.id)))))
      assert(!equal(base.copy(model = m.copy(repo = r.copy(pinning = r.pinning + c.id)))))
      assert(!equal(base.copy(model = m.copy(modeless =
        m.modeless.copy(editCoto = Some(ModelessEditCoto.Model(c)._1))))))
      assert(!equal(base.copy(model = m.copy(modeless =
        m.modeless.copy(subcoto = Some(ModelessSubcoto.Model(c.id, Nil, None)))))))
    }
  }

  for (reuse <- Seq(false, true)) test(s"queued and late diagrams across theme and visit, reuse=$reuse") {
    mounted { (_, host, _) =>
      import scala.concurrent.Promise
      val pending = scala.collection.mutable.Queue.empty[Promise[String]]
      val queue = marubinotto.examples.Driver[String](s => fail(s))
      val md = TimelineMarkdown(queue, (_, _) => {
        val promise = Promise[String]()
        pending.enqueue(promise)
        promise.future
      })
      val root = vdom.Root(host)
      def build(dark: Boolean) = vdom.html.div()(
        md("~~~mermaid\ngraph TD\nA-->B\n~~~", dark, _ => ()))
      val memo = vdom.Memo.Kind[Boolean](_ == _)(build)
      def show(dark: Boolean): Unit = {
        root.render(if (reuse) memo(dark) else build(dark))
        if (reuse) root.render(memo(dark))
      }
      try {
        show(false)
        pending.dequeue().success("queued")
        show(true)
        queue.drain()
        assert(host.querySelector("img") == null)
        val late = pending.dequeue()
        show(false)
        pending.dequeue().success("latest")
        late.success("stale")
        queue.drain()
        assert(host.querySelector("img").getAttribute("src").endsWith("latest"))
        show(true)
        val dead = pending.dequeue()
        root.render(vdom.VNode.Empty)
        show(true)
        dead.success("dead")
        queue.drain()
        assert(host.querySelector("img") == null)
        pending.dequeue().failure(new Exception("invalid"))
        queue.drain()
        assert(host.querySelector("[role=alert]").textContent == "invalid")
      } finally {
        root.unmount()
        queue.stop()
      }
    }
  }
}
