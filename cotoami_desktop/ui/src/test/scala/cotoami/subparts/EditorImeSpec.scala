package cotoami.subparts

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.concurrent.duration.DurationInt
import scala.scalajs.js

import marubinotto.react.ReactDOMClient

private class EditorResizeObserver extends js.Object {
  def observe(element: js.Any): Unit = ()
  def disconnect(): Unit = ()
}

class EditorImeSpec extends AsyncFunSuite {
  import EditorCoto.CotoForm.*

  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  test("a pre-edit survives a parent render without publication and blur flushes the latest draft") {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val oldObserver = globals.ResizeObserver
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    globals.ResizeObserver = js.constructorOf[EditorResizeObserver]
    val container = dom.document.getElementById("app")
    val root = ReactDOMClient.createRoot(container)
    var model = Model()
    var published = Vector.empty[String]
    var submitted = 0
    def render(): Unit = FlushSync(() => root.render(LocalDraftTextInputs(
      model, "summary", "content", Some(() => submitted += 1), None, None, false,
      {
        case Msg.ContentInput(value) =>
          published :+= value
          model = model.copy(contentInput = value)
        case _ => ()
      }
    )))
    def field = container.querySelector("textarea").asInstanceOf[dom.html.TextArea]
    def dispatch(event: js.Dynamic): Unit = FlushSync(() => {
      field.dispatchEvent(event.asInstanceOf[dom.Event])
      ()
    })
    def key(code: Int, composing: Boolean): Unit =
      dispatch(js.Dynamic.newInstance(win.KeyboardEvent)("keydown", js.Dynamic.literal(
        bubbles = true, key = if (code == 13) "Enter" else "Process",
        keyCode = code, isComposing = composing
      )))
    def input(text: String): Unit = {
      val setter = js.Dynamic.global.Object.getOwnPropertyDescriptor(
        win.HTMLTextAreaElement.prototype, "value"
      ).set
      setter.call(field, text)
      dispatch(js.Dynamic.newInstance(win.Event)("input", js.Dynamic.literal(bubbles = true)))
      val listener = field.asInstanceOf[js.Dynamic].propertyListener
      if (!js.isUndefined(listener)) FlushSync(() => {
        listener(js.Dynamic.literal(propertyName = "value", target = field))
        ()
      })
    }
    (for {
      original <- IO {
        render()
        val element = field.asInstanceOf[js.Dynamic]
        element.attachEvent = ((_: String, listener: js.Dynamic) => {
          element.propertyListener = listener
        }): js.Function2[String, js.Dynamic, Unit]
        element.detachEvent = (() => ()): js.Function0[Unit]
        field.focus()
        // React DOM loads before jsdom and uses its keyCode 229 fallback.
        key(229, true)
        dispatch(js.Dynamic.newInstance(win.CompositionEvent)("compositionstart", js.Dynamic.literal(bubbles = true)))
        input("AにほんごB")
        field.setSelectionRange(5, 5)
        render()
        field
      }
      _ <- IO.sleep(400.millis)
      _ <- IO {
        assert(original == field && dom.document.activeElement == original)
        assert(field.value == "AにほんごB" && field.selectionStart == 5)
        assert(container.querySelector(".measure-layer").textContent.contains("にほんご"))
        assert(published.isEmpty)
        key(13, true)
        assert(submitted == 0 && published.isEmpty)
        input("A日本語B")
        // React was imported without a DOM, so its compositionend fallback
        // is unavailable. Test the independent blur path here. The WebView
        // suite exercises compositionend without moving focus.
        FlushSync(() => field.blur())
        render()
      }
      _ <- IO.sleep(400.millis)
    } yield {
      assert(submitted == 0)
      assert(field.value == "A日本語B")
      assert(published == Vector("A日本語B"))
    }).guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      win.close()
      globals.window = oldWindow
      globals.document = oldDocument
      globals.ResizeObserver = oldObserver
    }).unsafeToFuture()
  }
}
