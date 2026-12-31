package cotoami.subparts

import org.scalajs.dom
import cotoami.{Into, Main, Model, Msg}
import cotoami.models.{Coto, Id, I18n, LocalNode, UiState}
import cotoami.subparts.modals.{ModalNewIto, ModalSelection}
import marubinotto.fui.Cmd

class TimelineRowSpec extends MountedContent {
  private val initial = Model(
    url = new dom.URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )

  test("real article preserves focus and updates repository, labels, content and dispatch") {
    mounted { (root, host, _) =>
      val date = "2026-01-01T00:00:00"
      val post = Coto(Id("c"), Id("n"), None, Id("n"), Some("First"),
        None, None, None, None, false, None, None, date, date)
      var messages = Vector.empty[Msg]
      val send: Into[Msg] => Unit = m => messages :+= m.into
      val row = SectionTimeline.Row(post, post, SectionTimeline.Options(),
        java.time.LocalDate.now(initial.time.zone), initial, send)
      def show(r: SectionTimeline.Row): Unit =
        FlushMarkdown(() => root.render(SectionTimeline.articleRow(r)))
      show(row)
      val article = host.querySelector("article")
      def select = host.querySelector(".select-check-box").asInstanceOf[dom.html.Button]
      val button = select
      button.focus()
      val unrelated = row.copy(context = initial.copy(hasOwnerPassword = true))
      assert(row.reusable(unrelated))
      show(unrelated)
      assert(dom.document.activeElement == button)
      assert(host.querySelector(".edit-coto") == null)
      val repo = initial.repo
      val local = LocalNode(post.nodeId, None, false, None)
      val changed = initial.copy(repo = repo.copy(
        nodes = repo.nodes.copy(selfSettings = Some(local)),
        cotos = repo.cotos.select(post.id)))
      show(row.copy(context = changed))
      assert(article.classList.contains("selected"))
      assert(host.querySelector(".edit-coto") != null)
      select.click()
      assert(messages == Vector(Msg.Deselect(post.id)))
      val translated = initial.copy(i18n = I18n.fromBcp47("ja"))
      show(row)
      assert(select.getAttribute("data-tooltip") == "Select")
      show(row.copy(context = translated))
      assert(select.getAttribute("data-tooltip") == "選択")
      assert(!row.sameContent(row.copy(context = initial.copy(uiState = Some(UiState())))))
      val edited = post.copy(content = Some("Edited"))
      var latest = false
      val revised = row.copy(coto = edited, post = edited, context = translated)
      show(revised)
      assert(article.textContent.contains("Edited"))
      show(revised.copy(dispatch = _ => latest = true))
      assert(host.querySelector("article") == article && article.textContent.contains("Edited"))
      assert(!article.classList.contains("selected"))
      select.click()
      assert(latest && messages.size == 1)

      def list(ids: String*): Unit = FlushMarkdown(() => root.render(
        marubinotto.react.html.div()(ids.map { id =>
          val coto = post.copy(id = Id(id), content = Some(id))
          SectionTimeline.articleRow(row.copy(coto = coto, post = coto)).withKey(id)
        }*)
      ))
      list("first", "second")
      val first = host.querySelector("article")
      list("second", "first")
      assert(host.querySelectorAll("article")(1) == first)
      list("new", "second", "first")
      assert(host.querySelectorAll("article")(2) == first)
      list("first")
      assert(host.querySelectorAll("article").length == 1 && host.querySelector("article") == first)
    }
  }

  test("last deselection closes only open selection dialogs") {
    import scala.concurrent.Future
    val id = Id[Coto]("c")
    val selected = Main.update(Msg.Select(id), initial)._1
    def close(stack: Modal.Stack) =
      Main.update(Msg.Deselect(id), selected.copy(modalStack = stack))._2
    val one = Modal.Stack().open(Modal.Selection(ModalSelection.Model()))
    val both = one.open(Modal.NewIto(ModalNewIto.Model(id)))
    assert(close(Modal.Stack()) == Cmd.none)
    assert(close(one).isInstanceOf[Cmd.One[?]])
    assert(close(both).asInstanceOf[Cmd.Batch[Msg]].cmds.size == 2)
    Future.successful(succeed)
  }
}
