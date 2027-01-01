package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.concurrent.duration.DurationInt
import scala.scalajs.js
import marubinotto.react.ReactDOMClient
import cotoami.{Into, Msg}
import cotoami.models.{Id, Node}
import modals.ModalInputPassword as Login

class InputPasswordSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  test("password input, submit guards, retry and teardown") {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    val container = dom.document.getElementById("app")
    val root = ReactDOMClient.createRoot(container)
    val node = Node(Id("n"), new dom.Blob(js.Array("icon")), "<node>", None, 1, "")
    IO {
      var events = List.empty[Msg]
      def send(msg: Into[Msg]): Unit = events = msg.into :: events
      def render(m: Login.Model): Unit =
        FlushSync(() => root.render(Login(m)(using send)))
      def find(css: String) = container.querySelector(css)
      def event(name: String) = js.Dynamic.newInstance(win.Event)(
        name, js.Dynamic.literal(bubbles = true, cancelable = true)
      ).asInstanceOf[dom.Event]
      val empty = Login.Model(_ => modals.ModalIncorporate.Msg.Cancel.into, "Password")
      render(empty)
      assert(find(".target-node") == null && find(".message") == null)
      val failed = empty.copy(targetNode = Some(node), message = Some("<retry>"), error = Some("failed"))
      render(failed)
      assert(find(".target-node .name").textContent == "<node>")
      assert(find(".message").textContent == "<retry>" && find(".error").textContent == "failed")
      find(".node").asInstanceOf[dom.html.Element].click()
      assert(events == List(modeless.ModelessNodeProfile.Msg.Open(node.id).into))
      events = Nil
      val form = find(".dialog-body > form")
      assert(form.querySelectorAll("button[type=submit]").length == 1)
      assert(form.querySelector("button.cancel[type=button]") != null)
      val ok = find("button[type=submit]").asInstanceOf[dom.html.Button]
      val field = find("input[type=password]").asInstanceOf[dom.html.Input]
      assert(ok.disabled && !form.dispatchEvent(event("submit")) && events.isEmpty)
      PasswordInputTest.edit(win, field, " a ")
      val input = Login.Msg.PasswordInput(" a ")
      assert(events == List(input.into))
      val ready = Login.update(input, failed)._1
      render(ready)
      assert(find(".error") == null && find("input") == field && field.value == " a ")
      assert(!ok.disabled && !form.dispatchEvent(event("submit")))
      render(Login.update(Login.Msg.Submit, ready)._1)
      assert(ok.disabled && ok.getAttribute("aria-busy") == "true")
      assert(!form.dispatchEvent(event("submit")))
      val cancel = find("button.cancel").asInstanceOf[dom.html.Button]
      cancel.click()
      assert(events == List(Modal.Msg.CloseModal(classOf[Modal.InputPassword]).into,
        Login.Msg.Submit.into, input.into))
      events = Nil
      FlushSync(() => root.render(marubinotto.react.html.div()()))
      cancel.click()
      field.dispatchEvent(event("input"))
      assert(form.dispatchEvent(event("submit")) && events.isEmpty)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      node.revokeIconUrl()
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }
}


private object PasswordInputTest {
  def edit(win: js.Dynamic, field: dom.html.Input, value: String): Unit = {
    // React loads before jsdom and listens for propertychange.
    val element = field.asInstanceOf[js.Dynamic]
    element.attachEvent = ((_: String, listener: js.Dynamic) => {
      element.propertyListener = listener
    }): js.Function2[String, js.Dynamic, Unit]
    element.detachEvent = (() => ()): js.Function0[Unit]
    field.focus()
    js.Dynamic.global.Object.getOwnPropertyDescriptor(
      win.HTMLInputElement.prototype, "value"
    ).set.call(field, value)
    field.dispatchEvent(js.Dynamic.newInstance(win.Event)("input", js.Dynamic.literal(bubbles = true)).asInstanceOf[dom.Event])
    if (!js.isUndefined(element.propertyListener))
      element.propertyListener(js.Dynamic.literal(propertyName = "value", target = field))
  }
}
