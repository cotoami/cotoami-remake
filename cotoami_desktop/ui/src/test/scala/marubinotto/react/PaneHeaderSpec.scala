package marubinotto.react

import cotoami.{Model, Msg}
import cotoami.models.{Coto, I18n, Id, UiState}
import cotoami.subparts.{PaneFlow, PaneSearch, SectionFlowInput, SectionGeomap}
import org.scalajs.dom
import scala.scalajs.js

class PaneHeaderSpec extends ReactMount {
  private def panes(check: (Root, dom.Element, Model) => Unit) =
    mounted { (root, host) =>
      val g = js.Dynamic.global.globalThis
      val resize = g.ResizeObserver
      val mutation = g.MutationObserver
      g.ResizeObserver = js.constructorOf[RestoreObserver]
      g.MutationObserver = g.window.MutationObserver
      g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
      try check(root, host, Model(new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(persistDraft = false),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)))
      finally {
        Flush(() => root.render(ReactNode.empty))
        g.ResizeObserver = resize
        g.MutationObserver = mutation
      }
    }

  test("navigation and dialog controls dispatch once through the latest visit") {
    panes { (root, host, base) =>
      // React loaded before jsdom selects the legacy input event shim.
      val prototype = js.Dynamic.global.globalThis.window.HTMLInputElement.prototype
      prototype.attachEvent = (() => ()): js.Function0[Unit]
      prototype.detachEvent = (() => ()): js.Function0[Unit]
      cotoami.subparts.NavigationChecks.run(base, host, view => Flush(() => root.render(view)))
    }
  }

  test("recent rooms retain keyed links and scroll position but release old pagination callbacks") {
    panes { (root, host, base) =>
      import cotoami.models.{Cotonoma, Node, PaginatedIds}
      import cotoami.subparts.{NavCotonomas, SectionNodeTools}
      val node = Node(Id("n"), new dom.Blob(js.Array("fixture")), "N", None, 1, "")
      val a = Cotonoma(Id("a"), node.id, Id("ca"), "A", "", "")
      val b = Cotonoma(Id("b"), node.id, Id("cb"), "B", "", "")
      var calls = Vector.empty[(Int, Msg)]
      def show(visit: Int, rooms: Seq[Cotonoma]): Unit = {
        val order = rooms.map(_.id)
        val repo = base.repo.copy(cotonomas = base.repo.cotonomas.putAll(rooms).copy(
          recentIds = PaginatedIds(ids = order.toSet, order = order)
        ))
        Flush(() => root.render(
          NavCotonomas(NavCotonomas.Model(), SectionNodeTools.Model())(node)(
            using base.copy(repo = repo), msg => calls :+= (visit, msg.into)
          )
        ))
      }
      def viewport = host.querySelector(".scroll-viewport").asInstanceOf[dom.HTMLElement]
      def scroll(area: dom.HTMLElement): Unit = {
        area.scrollTop = 0 // jsdom has zero scrollHeight and clientHeight
        area.dispatchEvent(js.Dynamic.newInstance(js.Dynamic.global.globalThis.window.Event)(
          "scroll").asInstanceOf[dom.Event])
      }
      show(1, Seq(a, b))
      val area = viewport
      area.scrollTop = 73
      val first = host.querySelector(".recent a").asInstanceOf[dom.HTMLElement]
      show(2, Seq(b, a.copy(name = "renamed")))
      assert((viewport eq area) && area.scrollTop == 73)
      assert((host.querySelector(".recent li:last-child a") eq first) && first.textContent == "renamed")
      first.click()
      scroll(area)
      assert(calls == Vector(2 -> Msg.FocusCotonoma(a.copy(name = "renamed")),
        2 -> NavCotonomas.Msg.FetchMoreRecent.into))
      Flush(() => root.render(ReactNode.empty))
      first.click()
      scroll(area)
      show(3, Seq(b))
      scroll(viewport)
      assert((viewport ne area) && calls.size == 3 &&
        calls.last == (3 -> NavCotonomas.Msg.FetchMoreRecent.into))
    }
  }

  test("focused navigation keeps focus, suppresses hover and routes Back separately from Close") {
    panes { (root, host, base) =>
      var backs, bubbles, overs = 0
      var calls = Vector.empty[(Int, Msg)]
      val window = js.Dynamic.global.globalThis.window
      window.history.back = (() => backs += 1): js.Function0[Unit]
      def show(id: String, visit: Int, lang: String): Unit = {
        val date = "2026-01-01T00:00:00"
        val post = Coto(Id(id), Id("n"), None, Id("n"), Some(id),
          None, None, None, None, false, None, None, date, date)
        val model = base.copy(i18n = I18n.fromBcp47(lang),
          repo = base.repo.copy(cotos = base.repo.cotos.put(post).focus(post.id)))
        Flush(() => root.render(html.div(
          html.onClick := (_ => bubbles += 1),
          html.onMouseOver := (_ => overs += 1)
        )(PaneFlow(model, UiState())(using model, msg => calls :+= (visit, msg.into)))))
      }
      def button(css: String) = host.querySelector(s".focused-coto > header > button.default.tool.$css")
        .asInstanceOf[dom.html.Button]
      def viewport = host.querySelector(".coto-details .scroll-viewport")
      show("one", 1, "en")
      val back = button("back")
      val close = button("close")
      val area = viewport
      assert(back.textContent == "arrow_back" && close.textContent == "close")
      assert(back.getAttribute("data-tooltip") == "Back" && back.getAttribute("data-placement") == "right")
      assert(!close.hasAttribute("data-tooltip") && close.getAttribute("data-placement") == "bottom")
      back.focus()
      back.click()
      assert(backs == 1 && calls.isEmpty)
      show("two", 2, "ja")
      assert((viewport ne area) && (button("close") eq close))
      assert((dom.document.activeElement eq back) && back.getAttribute("data-tooltip") == "戻る")
      for (target <- Seq(back, close))
        target.firstElementChild.dispatchEvent(js.Dynamic.newInstance(window.MouseEvent)(
          "mouseover", js.Dynamic.literal(bubbles = true)).asInstanceOf[dom.Event])
      close.click()
      assert(overs == 0 && bubbles == 2 && calls == Vector(2 -> Msg.UnfocusCoto))
      Flush(() => root.render(ReactNode.empty))
      back.click()
      close.click()
      assert(backs == 1 && calls.size == 1)
      show("two", 3, "ja")
      assert(button("back") ne back)
      button("close").click()
      assert(calls.last == (3 -> Msg.UnfocusCoto) && calls.size == 2)
    }
  }

  test("search heading shows only the executed query and leaves the results viewport mounted") {
    panes { (root, host, base) =>
      var calls = Vector.empty[Msg]
      def show(query: Option[String], loading: Boolean): Unit =
        Flush(() => root.render(PaneSearch(PaneSearch.Model(
          queryInput = "pending", executedQuery = query, imeActive = true, loading = loading
        ))(using base, msg => calls :+= msg.into)))
      def label = host.querySelector(".search > header > .title > .query")
      def viewport = host.querySelector(".search .scroll-viewport").asInstanceOf[dom.HTMLElement]
      show(None, true)
      val first = label
      val area = viewport
      assert(first.textContent == "" && host.querySelector(".title .material-symbols").textContent == "search")
      area.focus()
      val literal = "<img>日本" + "長" * 300
      show(Some(literal), false)
      assert((label eq first) && label.textContent == literal && label.children.length == 0)
      assert((viewport eq area) && (dom.document.activeElement eq area))
      assert(host.querySelector(".more").getAttribute("aria-busy") == "false")
      show(None, true)
      assert(label.textContent == "" && calls.isEmpty)
      Flush(() => root.render(ReactNode.empty))
      show(Some("again"), false)
      assert((label ne first) && label.textContent == "again")
    }
  }
}
