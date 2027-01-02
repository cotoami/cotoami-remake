package cotoami.subparts

import org.scalajs.dom
import cotoami.{Main, Model, Msg}
import cotoami.models.{Coto, Id, I18n}
import marubinotto.react.html.div

class DetailContentSpec extends MountedContent {
  private val initial = Model(
    url = new dom.URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )

  test("detail occurrences keep separate disclosure and current toolbar callbacks") {
    mounted { (root, host, _) =>
      val date = "2026-01-01T00:00:00"
      val post = Coto(Id("c"), Id("n"), None, Id("n"), Some("**First**"),
        Some("summary"), None, None, None, false, None, None, date, date)
      var messages = Vector.empty[Msg]
      val view = new TimelineView(_.run())
      def show(m: Model, c: Coto): Unit = {
        given cotoami.Context = m
        given (cotoami.Into[Msg] => Unit) = Main.AppDispatch(msg => messages :+= msg, Some(view))
        FlushMarkdown(() => root.render(div()(
          ToolbarCoto(c, detail = true),
          PartsCoto.detailContent(c, true),
          PartsCoto.detailContent(c, false)
        )))
      }
      show(initial, post)
      assert(host.querySelectorAll("strong").length == 1)
      val toggle = host.querySelectorAll(".content-toggle")(1).asInstanceOf[dom.html.Button]
      FlushMarkdown(() => toggle.click())
      assert(host.querySelectorAll("strong").length == 2)
      val changed = post.copy(id = Id("other"))
      show(initial.copy(i18n = I18n.fromBcp47("ja")), changed)
      val select = host.querySelector(".select-check-box").asInstanceOf[dom.html.Button]
      assert(select.getAttribute("data-tooltip") == "選択")
      select.click()
      assert(messages == Vector(Msg.Select(changed.id)))
    }
  }

  test("header search preserves live composition and replaces the input on clear") {
    mounted { (root, host, win) =>
      var messages = Vector.empty[Msg]
      def show(search: PaneSearch.Model): Unit = {
        val model = initial.copy(search = search)
        FlushMarkdown(() => root.render(AppHeader(model)(using model, m => messages :+= m.into)))
      }
      show(initial.search)
      def query = host.querySelector("input").asInstanceOf[dom.html.Input]
      val field = query
      def fire(name: String): Unit = {
        import scala.scalajs.js
        field.dispatchEvent(js.Dynamic.newInstance(win.Event)(name,
          js.Dynamic.literal(bubbles = true)).asInstanceOf[dom.Event])
      }
      fire("compositionstart")
      field.value = "日本"
      fire("input")
      show(initial.search.copy(queryInput = "日"))
      assert(query == field && field.value == "日本")
      fire("compositionend")
      host.querySelector(".clear").asInstanceOf[dom.html.Button].click()
      if (PanelBuild.dialogs) {
        import PaneSearch.Msg.*
        assert(messages == Vector(ImeCompositionStart.into, QueryInput("日本").into,
          ImeCompositionEnd("日本").into, ClearQuery.into))
      }
      show(initial.search.copy(queryInputKey = 1))
      assert(query != field && query.value.isEmpty)
    }
  }

  test("detail reorder and Ito description obey permissions and busy state") {
    mounted { (root, host, _) =>
      import cotoami.models.{Ito, LocalNode, Node, OrderContext}
      val id = Id[Node]("self")
      val ito = Ito(Id("ito"), id, id, Id("parent"), Id("child"), Some("edit me"),
        None, 1, "2026-01-01T00:00:00", "2026-01-01T00:00:00")
      val order = OrderContext(1, 7, 1, None, Some(4))
      var messages = Vector.empty[Msg]
      def show(m: Model): Unit = {
        given cotoami.Context = m
        given (cotoami.Into[Msg] => Unit) = msg => messages :+= msg.into
        FlushMarkdown(() => root.render(div()(
          ToolbarReorder(ito, order, detail = true),
          PartsIto.buttonSubcotoIto(ito, detail = true)
        )))
      }
      def button(css: String) = host.querySelector(css).asInstanceOf[dom.html.Button]
      show(initial)
      assert(button(".move-down") == null && button(".edit-ito").disabled)
      val repo = initial.repo.copy(nodes = initial.repo.nodes.copy(
        selfSettings = Some(LocalNode(id, None, false, None))))
      show(initial.copy(repo = repo))
      assert(button(".move-up").disabled)
      button(".move-down").click()
      assert(messages == Vector(cotoami.repository.Root.Msg.ChangeOrder(ito, 5).into))
      button(".description").click()
      assert(messages.last == Modal.Msg.OpenModal(Modal.EditIto(ito)).into)
      show(initial.copy(repo = repo.copy(reordering = repo.reordering + ito.sourceCotoId)))
      assert(button(".move-down").disabled && host.querySelector(".reordering") != null)
    }
  }
}
