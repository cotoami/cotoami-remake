package marubinotto.react

import cotoami.{Model, Msg}
import cotoami.models.{Id, Node}
import cotoami.subparts.{Modal, SectionFlowInput, SectionGeomap}
import cotoami.subparts.modeless.ModelessNodeProfile
import org.scalajs.dom
import scala.scalajs.js

class ReadOnlyDialogSpec extends ReactMount {
  test("read-only dialog preserves selection, delivers current actions and releases stacked visits") {
    mounted { (root, host) =>
      // React loaded before jsdom selects its legacy input event shim.
      val prototype = js.Dynamic.global.globalThis.window.HTMLInputElement.prototype
      prototype.attachEvent = (() => ()): js.Function0[Unit]
      prototype.detachEvent = (() => ()): js.Function0[Unit]
      val base = Model(new dom.URL("https://app.cotoami.local/"),
        flowInput = SectionFlowInput.Model(persistDraft = false),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
      val node = Node(Id("fixture"), new dom.Blob(js.Array("icon")), "<node>", None, 1, "")
      val close = Modal.Msg.CloseModal(classOf[Modal.NewPassword])
      val profile = ModelessNodeProfile.Msg.Open(node.id)
      val dialog = Modal.NewPassword("確認", "<message>", Some(node), "fixture-123")
      val stack = Modal.Stack().open(dialog)
      var calls = Vector.empty[(Int, Msg)]
      def show(s: Modal.Stack, visit: Int): Unit = {
        val model = base.copy(modalStack = s)
        Flush(() => root.render(Modal(model)(using model, msg => calls :+= (visit, msg.into))))
      }
      def element(selector: String) = host.querySelector(selector).asInstanceOf[dom.HTMLElement]
      def field = element(".dialog-body > .password > input").asInstanceOf[dom.html.Input]
      def ok = element(".buttons > button[type=button]")
      try {
        show(stack, 1)
        val input = field
        val first = ok
        val principal = element(".principal-node .node")
        assert(element("dialog.new-password[open] > article > header h1").textContent == "key確認")
        assert(principal.querySelector("img").getAttribute("alt") == "<node>")
        assert(input.readOnly && input.value == "fixture-123")
        assert(element("section.message").textContent == "<message>")
        input.focus()
        input.setSelectionRange(1, 5)
        show(stack, 2)
        assert((field eq input) && (dom.document.activeElement eq input))
        assert(field.selectionStart == 1 && field.selectionEnd == 5)
        principal.click()
        first.click()
        assert(calls == Vector(2 -> profile.into, 2 -> close.into))
        val covered = stack.open(Modal.Confirm(html.span()("fixture"), close))
        show(covered, 3)
        assert(field == null && element("dialog.confirm") != null)
        first.click()
        principal.click()
        assert(calls.size == 2)
        show(covered.close(classOf[Modal.Confirm]), 4)
        assert((field ne input) && field.value == "fixture-123")
        val next = dialog.copy(model = dialog.model.copy(principalNode = None, password = "replacement"))
        show(stack.open(next), 5)
        assert(element(".principal-node") == null && field.value == "replacement")
        element("header button.close").click()
        assert(calls.last == (5 -> close.into) && calls.size == 3)
        val last = ok
        show(Modal.Stack(), 6)
        last.click()
        assert(element("dialog") == null && calls.size == 3)
      } finally node.revokeIconUrl()
    }
  }
}
