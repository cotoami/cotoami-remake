package marubinotto.react

import cotoami.subparts.Modal
import cotoami.subparts.modals.ModalNewPassword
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
    val model = ModalNewPassword.Model("確認", "テスト", None, "fixture-123")
    var calls = 0
    def draw(): Unit = Commit(() => root.render(ModalNewPassword(model)(using msg => {
      require(msg.into == Modal.Msg.CloseModal(classOf[Modal.NewPassword]).into)
      calls += 1
      Commit(() => root.render(ReactNode.empty))
    })))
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
        val ok = host.querySelector(".buttons button").asInstanceOf[dom.html.Button]
        ok.focus()
        ok.click()
        ok.click()
        check(calls == visit && field == null && doc.activeElement == doc.body, "close")
        if (visit < 3) {
          draw()
          check(field != input && field.value == model.password, "reopen")
        }
      }
      root.unmount()
    }
    js.Dynamic.global.globalThis.finishReadOnlyDialog = finish
    doc.body.setAttribute("result", "readonly-ready")
  }
}
