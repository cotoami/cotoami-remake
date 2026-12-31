package marubinotto.react

import cats.syntax.all.*
import cats.effect.unsafe.implicits.global
import cotoami.{Model, Msg}
import cotoami.models.{Coto, I18n, Id}
import cotoami.subparts.{Modal, SectionFlowInput, SectionGeomap}
import cotoami.subparts.modals.ModalSelection
import marubinotto.fui.Cmd
import org.scalajs.dom
import scala.scalajs.js

class SelectionDialogSpec extends ReactMount {
  private def initial = Model(new dom.URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(persistDraft = false),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))

  test("selection count, keyed previews, localized actions and closed visits") {
    mounted { (root, host) =>
      val g = js.Dynamic.global.globalThis
      val resize = g.ResizeObserver
      val mutation = g.MutationObserver
      g.ResizeObserver = js.constructorOf[RestoreObserver]
      g.MutationObserver = g.window.MutationObserver
      g.window.cancelAnimationFrame = ((_: Int) => ()): js.Function1[Int, Unit]
      val base = initial
      val date = "2026-01-01T00:00:00"
      def post(id: String) = Coto(Id(id), Id("n"), None, Id("n"), Some(s"**$id**"),
        None, None, None, None, false, None, None, date, date)
      val a = post("first")
      val b = post("second")
      val both = base.repo.cotos.put(a).put(b).select(a.id).select(b.id)
      val stack = Modal.Stack().open(Modal.Selection())
      val close = Modal.Msg.CloseModal(classOf[Modal.Selection])
      var calls = Vector.empty[(Int, Msg)]
      def show(model: Model, visit: Int): Unit =
        Flush(() => root.render(Modal(model)(using model, msg => calls :+= (visit, msg.into))))
      def el(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
      def clear = el(".dialog-body > .buttons > button.cancel.contrast.outline")
      def exit = el("dialog.selection > article > header > button.close.default")
      def title = el("dialog.selection > article > header > h1").textContent
      val opened = base.copy(modalStack = stack, repo = base.repo.copy(cotos = both))
      try {
        show(opened, 1)
        val viewport = el(".scroll-viewport")
        val second = el("[data-flip-id=second] button.deselect")
        val first = el("[data-flip-id=first] button.deselect")
        val cancel = clear
        val x = exit
        assert(title == "check_boxSelected Cotos (2)" && clear.textContent == "Clear Selection")
        assert(el(".coto strong").textContent == "first")
        first.click()
        assert(calls == Vector(1 -> Msg.Deselect(a.id)))
        cancel.focus()
        val changed = opened.copy(i18n = I18n.fromBcp47("ja"),
          repo = base.repo.copy(cotos = both.deselect(a.id).select(Id("unloaded"))))
        show(changed, 2)
        assert(title == "check_box選択中のコト (2)" && clear.textContent == "全ての選択を解除")
        assert((dom.document.activeElement eq cancel) && (clear eq cancel))
        assert((el(".scroll-viewport") eq viewport) && (el("button.deselect") eq second))
        first.click()
        second.click()
        cancel.click()
        assert(calls.tail == Vector(2 -> Msg.Deselect(b.id), 2 -> ModalSelection.Msg.Clear.into))
        val nested = Modal.Stack().open(Modal.NewIto(a.id)).open(Modal.Selection(false))
        show(changed.copy(modalStack = nested, repo = base.repo.copy(cotos = both.deselect(a.id))), 3)
        assert(title.endsWith("(1)") && clear == null && (exit eq x))
        cancel.click()
        x.click()
        assert(calls.size == 4 && calls.last == (3 -> close.into))
        x.focus()
        show(opened.copy(modalStack = stack.open(Modal.Confirm(html.span()("test"), close))), 4)
        assert((el("dialog.confirm header button.close") eq x) && (dom.document.activeElement eq x))
        x.click()
        second.click()
        assert(calls.size == 5 && exit == null)
        assert(calls.last == (4 -> Modal.Msg.CloseModal(classOf[Modal.Confirm]).into))
        show(base.copy(modalStack = stack), 5)
        assert(title.endsWith("(0)") && (exit eq x) && (clear ne cancel))
        val last = clear
        show(base, 6)
        last.click()
        x.click()
        assert(calls.size == 5 && el("dialog") == null)
      } finally {
        Flush(() => root.render(ReactNode.empty))
        g.ResizeObserver = resize
        g.MutationObserver = mutation
      }
    }
  }

  test("clear empties selection and issues both existing close commands") {
    val base = initial
    val id = Id[Coto]("first")
    val model = base.copy(modalStack = Modal.Stack().open(Modal.NewIto(id)).open(Modal.Selection()),
      repo = base.repo.copy(cotos = base.repo.cotos.select(id)))
    val (next, cmd) = Modal.update(Modal.Msg.SelectionMsg(ModalSelection.Msg.Clear), model)(using model)
    assert(next.repo.cotos.selectedIds.isEmpty)
    cmd.asInstanceOf[Cmd.Batch[Msg]].cmds.toList.traverse(_.io).map { messages =>
      assert(messages == List(Some(Modal.Msg.CloseModal(classOf[Modal.Selection]).into),
        Some(Modal.Msg.CloseModal(classOf[Modal.NewIto]).into)))
    }.unsafeToFuture()
  }
}
