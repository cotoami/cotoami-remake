package marubinotto.react

import cotoami.{Model, Msg}
import cotoami.subparts.{Modal, SectionFlowInput, SectionGeomap}
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

object ReadOnlyDialogProbe {
  @js.native
  @JSImport("react-dom", "flushSync")
  private object Commit extends js.Function1[js.Function0[Unit], Unit] {
    def apply(f: js.Function0[Unit]): Unit = js.native
  }

  def main(args: Array[String]): Unit = {
    val doc = dom.document
    val opener = doc.createElement("button").asInstanceOf[dom.html.Button]
    val host = doc.createElement("div")
    doc.body.appendChild(opener)
    doc.body.appendChild(host)
    val root = ReactDOMClient.createRoot(host)
    val base = Model(new dom.URL("https://app.cotoami.local/"),
      flowInput = SectionFlowInput.Model(persistDraft = false),
      geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
    val password = Modal.NewPassword("確認", "テスト", None, "fixture-123")
    val stack = Modal.Stack().open(password)
    val close = Modal.Msg.CloseModal(classOf[Modal.NewPassword])
    val covered = stack.open(Modal.Confirm(html.span()("fixture"), close))
    var calls = 0
    var cancels = 0
    def draw(current: Modal.Stack = stack): Unit = {
      val model = base.copy(modalStack = current)
      Commit(() => root.render(Modal(model)(using model, msg => {
        msg.into match {
          case Msg.ModalMsg(event: Modal.Msg.CloseModal[?]) =>
            if (event == close) calls += 1
            else {
              require(event.modalType == classOf[Modal.Confirm])
              cancels += 1
            }
            draw(Modal.update(event, model)(using model)._1.modalStack)
          case _ => throw new IllegalStateException("unexpected dialog action")
        }
      })))
    }
    def field = host.querySelector("input").asInstanceOf[dom.html.Input]
    def check(condition: Boolean, stage: String): Unit = require(condition, stage)
    opener.focus()
    draw()
    check(doc.activeElement == opener, "entry focus")
    val input = field
    input.focus()
    input.setSelectionRange(1, 5)
    draw()
    check(input == field && input.readOnly && field.selectionStart == 1 &&
      field.selectionEnd == 5, "selection")
    val finish: js.Function0[Unit] = () => {
      check(dom.window.innerWidth == 640 && input == field &&
        doc.activeElement == input && calls == 0, "escape and resize")
      val dialog = host.querySelector("dialog").asInstanceOf[dom.HTMLElement]
      check(doc.elementFromPoint(2, 2) == dialog, "outside target")
      dialog.click()
      check(calls == 0 && dialog.isConnected, "outside")
      for (visit <- 1 to 3) {
        def button(selector: String) =
          host.querySelector(selector).asInstanceOf[dom.html.Button]
        val prior = field
        val detached = button(".buttons button")
        prior.focus()
        draw(covered)
        check(field == null && doc.activeElement == doc.body, "covered")
        detached.click()
        val cancel = button("dialog.confirm button.cancel")
        cancel.focus()
        cancel.click()
        cancel.click()
        check(cancels == visit && calls == visit - 1 && field != prior &&
          field.value == password.model.password && doc.activeElement == doc.body, "return")
        val ok = button(".buttons button")
        ok.focus()
        ok.click()
        ok.click()
        check(calls == visit && field == null && doc.activeElement == doc.body, "close")
        if (visit < 3) {
          draw()
          check(field != input && field.value == password.model.password, "reopen")
        }
      }
      root.unmount()
    }
    js.Dynamic.global.globalThis.finishReadOnlyDialog = finish
    doc.body.setAttribute("result", "readonly-ready")
  }
}
