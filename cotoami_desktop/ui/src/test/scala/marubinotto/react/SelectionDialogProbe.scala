package marubinotto.react

import cotoami.{Model, Msg}
import cotoami.models.{Coto, Id}
import cotoami.subparts.{Modal, SectionFlowInput, SectionGeomap}
import cotoami.subparts.modals.ModalSelection
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

object SelectionDialogProbe {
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
    val date = "2026-01-01T00:00:00"
    val all = (1 to 20).foldLeft(base.repo.cotos) { (repo, i) =>
      val post = Coto(Id(i.toString), Id("n"), None, Id("n"), Some(s"**Row $i**"),
        None, None, None, None, false, None, None, date, date)
      repo.put(post).select(post.id)
    }
    var calls = Vector.empty[Msg]
    def draw(clear: Boolean, removeFirst: Boolean = false): Unit = {
      val cotos = if (removeFirst) all.deselect(Id("1")) else all
      val context = base.copy(repo = base.repo.copy(cotos = cotos))
      Commit(() => root.render(ModalSelection(ModalSelection.Model(clear))(
        using context, msg => calls :+= msg.into
      )))
    }
    def el(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
    def clear = el(".buttons button")
    def close = el("header button.close")
    opener.focus()
    draw(true)
    require(doc.activeElement == opener, "entry")
    val viewport = el(".scroll-viewport")
    val action = clear
    action.focus()
    val finish: js.Function0[Unit] = () => {
      require(dom.window.innerWidth == 640 && doc.activeElement == action, "resize focus")
      require(viewport.scrollHeight > viewport.clientHeight && viewport.clientHeight > 0, "overflow")
      val dialog = el("dialog.selection")
      require(doc.elementFromPoint(2, 2) == dialog, "backdrop")
      dialog.click()
      require(calls.isEmpty && dialog.isConnected, "outside and Escape")
      viewport.scrollTop = 64
      require(viewport.scrollTop == 64, "scroll")
      val first = el("button.deselect")
      val second = el("[data-flip-id='2']")
      first.click()
      draw(true, true)
      first.click()
      require(el("h1").textContent.endsWith("(19)") && el(".coto") == second, "keyed row")
      require(el(".scroll-viewport") == viewport && viewport.scrollTop == 64 &&
        doc.activeElement == action, "retention")
      action.click()
      draw(false, true)
      action.click()
      require(clear == null, "clear hidden")
      close.click()
      require(calls == Vector(Msg.Deselect(Id("1")), ModalSelection.Msg.Clear.into,
        Modal.Msg.CloseModal(classOf[Modal.Selection]).into), "delivery")
      for (_ <- 1 to 3) {
        draw(true)
        val old = clear
        old.focus()
        Commit(() => root.render(ReactNode.empty))
        old.click()
        require(doc.activeElement == doc.body && calls.size == 3, "teardown")
      }
      root.unmount()
    }
    js.Dynamic.global.globalThis.finishSelectionDialog = finish
    doc.body.setAttribute("result", "selection-ready")
  }
}
