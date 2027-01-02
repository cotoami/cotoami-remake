package cotoami.subparts

import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.scalajs.js

import marubinotto.react.ReactDOMClient
import cotoami.{Context, Model as AppModel}
import cotoami.browser.CotonomaSelect
import cotoami.models.{Coto, Cotonoma, Id}
import cotoami.subparts.modals.ModalRepost
import SelectCotonoma.*
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import scala.concurrent.duration.DurationInt

class SelectCotonomaSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  private given Context = AppModel(
    url = new dom.URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )
  private val room = Cotonoma(Id("room"), Id("node"), Id("coto"), "Room", "", "")

  test("navigation wraps, clamps page jumps and reconciles changed results") {
    val keys = Seq("a", "b", "c")
    val menu = Menu(true)
    assert(menu.move(keys, "ArrowUp").active(keys).contains("c"))
    assert(menu.move(keys, "PageDown").move(keys, "ArrowDown").active(keys).contains("a"))
    assert(menu.move(keys, "End").active(Seq("b")).contains("b"))
    assert(menu.move(Seq.empty, "ArrowUp").active(Seq.empty).isEmpty)
    assert(Menu().active(keys).isEmpty)
    assert(new NewCotonoma("Room", Id("a")).key != new NewCotonoma("Room", Id("b")).key)
  }

  test("browser ignores earlier searches for the same text and results after clearing") {
    import CotonomaSelect.*
    def input(m: Model, text: String) = update(Msg.QueryInput(text), m)._1
    val a = input(Model(), "a")
    val b = input(a, "b")
    val latest = input(b, "a")
    def result(m: Model) = Msg.CotonomasFetched(m.pending.get, Right(js.Array(room)))
    assert(update(result(a), latest)._1 == latest)
    val failure = js.Dynamic.literal(code = "offline", default_message = "offline",
      params = js.Dynamic.literal()).asInstanceOf[cotoami.backend.ErrorJson]
    def failed(m: Model) = Msg.CotonomasFetched(m.pending.get, Left(failure))
    assert(update(failed(a), latest)._1 == latest)
    val stopped = update(failed(latest), latest)._1
    assert(stopped.pending.isEmpty && stopped.options.isEmpty && stopped.query == "a")
    val done = update(result(latest), latest)._1
    assert(done.pending.isEmpty && done.options.size == 1)
    assert(update(result(b), done)._1 == done)
    val cleared = input(latest, "")
    assert(update(result(latest), cleared)._1 == cleared)
  }

  test("repost tracks loading, rejects stale results and disables posted destinations") {
    import ModalRepost.*
    val coto = Coto(Id("c"), Id("n"), None, Id("n"), None, None, None,
      None, None, false, None, None, "", "")
    def input(m: Model, text: String) = update(Msg.CotonomaQueryInput(text), m)._1
    val first = input(Model(coto, coto, Seq(room)), "a")
    val latest = input(input(first, "b"), "a")
    def result(m: Model) = Msg.CotonomasFetched(m.pending.get, Right(js.Array(room)))
    assert(update(result(first), latest)._1 == latest)
    val done = update(result(latest), latest)._1
    assert(done.pending.isEmpty && done.options.last.isDisabled)
    val cleared = input(latest, "")
    assert(cleared.pending.isEmpty && update(result(latest), cleared)._1 == cleared)
  }

  test("combobox handles IME, disabled rows, selection, dismissal and clearing") {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    val container = dom.document.getElementById("app")
    val root = ReactDOMClient.createRoot(container)
    IO {
      val disabled = new ExistingCotonoma(room, true)
      val enabled = new NewCotonoma("Room", Id("other"))
      var selection = Option.empty[CotonomaOption]
      var changes = 0
      var query = ""
      def render(): Unit = FlushSync(() => root.render(SelectCotonoma(
        options = Seq(disabled, enabled),
        value = selection,
        placeholder = "Choose",
        onChange = option => { selection = option; changes += 1 },
        query = query,
        onQuery = Some(text => query = text),
        isClearable = true
      )))
      render()
      val field = container.querySelector("input").asInstanceOf[dom.html.Input]
      // React DOM is imported before jsdom and installs its legacy input shim.
      val input = field.asInstanceOf[js.Dynamic]
      input.attachEvent = (() => ()): js.Function0[Unit]
      input.detachEvent = (() => ()): js.Function0[Unit]
      field.focus()
      def key(name: String, ime: Boolean = false): Unit = FlushSync(() => {
        field.dispatchEvent(js.Dynamic.newInstance(win.KeyboardEvent)(
          "keydown", js.Dynamic.literal(key = name, bubbles = true, isComposing = ime)
        ).asInstanceOf[dom.Event])
        ()
      })
      key("ArrowDown")
      val active = dom.document.getElementById(field.getAttribute("aria-activedescendant"))
      assert(active.getAttribute("aria-disabled") == "false")
      key("Enter", true)
      FlushSync(() => container.querySelector("[aria-disabled=true]")
        .asInstanceOf[dom.HTMLElement].click())
      assert(changes == 0)
      key("Enter")
      assert(selection.contains(enabled))
      render()
      key("ArrowDown")
      key("Escape")
      assert(changes == 1 && field.getAttribute("aria-expanded") == "false")
      key("Backspace")
      assert(changes == 2 && selection.isEmpty)
      render()
      field.value = "abc"
      FlushSync(() => {
        field.dispatchEvent(js.Dynamic.newInstance(win.Event)(
          "input", js.Dynamic.literal(bubbles = true)
        ).asInstanceOf[dom.Event])
        ()
      })
      assert(query == "abc")
      render()
      key("Escape")
      assert(query.isEmpty)
      FlushSync(() => root.render(SelectCotonoma(
        options = Seq(disabled),
        value = Some(disabled),
        placeholder = "Post to",
        openAbove = true,
        onChange = _ => changes += 1
      )))
      assert(field.readOnly)
      assert(container.querySelector(".select-clear") == null)
      key("ArrowUp")
      assert(!field.hasAttribute("aria-activedescendant"))
      key("Enter")
      key("Delete")
      assert(changes == 2)
      FlushSync(() => field.blur())
      assert(container.querySelector("[role=listbox]") == null)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      win.close()
      globals.window = oldWindow
      globals.document = oldDocument
    }).unsafeToFuture()
  }
}
