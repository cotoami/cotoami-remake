package marubinotto.rendering

import scala.concurrent.Future
import scala.scalajs.js
import org.scalajs.dom
import org.scalatest.Assertion
import org.scalatest.funsuite.AsyncFunSuite
import TimelineFixture.*

trait MountedTimeline {
  def container: dom.Element
  def render(model: Model, dispatch: Msg => Unit): Unit
  def unmount(): Unit
}

trait TimelineScenarios extends AsyncFunSuite {
  protected def withTimeline(run: MountedTimeline => Unit): Future[Assertion]

  private class Scenario(view: MountedTimeline) {
    private var model = initial
    private var emitted = Vector.empty[Msg]
    private def render(): Unit = view.render(model, msg => emitted :+= msg)
    render()

    def send(msg: Msg): Unit = {
      model = update(model, msg)
      render()
    }

    def expect(msg: Msg): Unit = {
      assert(emitted == Vector(msg))
      emitted = Vector.empty
      send(msg)
    }

    def assertSilent(): Unit = assert(emitted.isEmpty)
    def row(id: String): dom.Element =
      view.container.querySelector(s"[data-post='$id']")
    def field: dom.html.Input =
      view.container.querySelector("input").asInstanceOf[dom.html.Input]
    def clear: dom.HTMLElement =
      view.container.querySelector(".clear").asInstanceOf[dom.HTMLElement]
    def select(id: String): Unit =
      row(id).querySelector("button").asInstanceOf[dom.HTMLElement].click()
    def texts: Vector[String] = {
      val nodes = view.container.querySelectorAll("article button")
      Vector.tabulate(nodes.length)(i => nodes(i).textContent)
    }
  }

  test("keyed posts retain their nodes through insertion, edit, move and removal") {
    withTimeline { view =>
      val s = new Scenario(view)
      val original = Vector("a", "b", "c").map(id => id -> s.row(id))
      def check(expected: String*): Unit = {
        assert(s.texts == expected)
        original.foreach { case (id, node) => assert(s.row(id) eq node) }
      }
      check("First", "Second", "Third")
      s.send(Msg.Prepend(Post("d", "New")))
      check("New", "First", "Second", "Third")
      s.send(Msg.Edit("b", "Edited"))
      check("New", "First", "Edited", "Third")
      s.send(Msg.MoveToFront("c"))
      check("Third", "New", "First", "Edited")
      s.send(Msg.Remove("d"))
      check("Third", "First", "Edited")
      assert(s.row("d") == null)
      s.assertSilent()
    }
  }

  test("selection follows a moved post and emits one message per click") {
    withTimeline { view =>
      val s = new Scenario(view)
      def selected = view.container.querySelectorAll(".selected")
      assert(selected.length == 0)
      s.select("b")
      s.expect(Msg.Select("b"))
      assert(s.row("b").textContent == "SecondSelected")
      s.send(Msg.MoveToFront("b"))
      assert(s.row("b").contains(selected(0)))
      s.select("c")
      s.expect(Msg.Select("c"))
      assert(selected.length == 1)
      assert(s.row("c").contains(selected(0)))
      s.send(Msg.Remove("c"))
      assert(selected.length == 0)
      s.assertSilent()
    }
  }

  test("a post update preserves the focused draft and range until a keyed reset") {
    withTimeline { view =>
      val s = new Scenario(view)
      val input = s.field
      assert(s.clear == null)
      input.focus()
      input.value = "日本語検索"
      val event = js.Dynamic.newInstance(dom.window.asInstanceOf[js.Dynamic].Event)(
        "input", js.Dynamic.literal(bubbles = true)
      )
      input.dispatchEvent(event.asInstanceOf[dom.Event])
      s.expect(Msg.QueryInput("日本語検索"))
      input.setSelectionRange(1, 3)
      s.send(Msg.Prepend(Post("d", "New")))
      assert(s.field eq input)
      assert(dom.document.activeElement eq input)
      assert(input.value == "日本語検索")
      assert(input.selectionStart == 1 && input.selectionEnd == 3)
      s.clear.click()
      s.expect(Msg.ClearQuery)
      assert(!(s.field eq input))
      assert(s.field.value == "")
      assert(s.clear == null)
      s.assertSilent()
    }
  }

  test("a retained button uses the latest dispatch and stops emitting on unmount") {
    withTimeline { view =>
      var messages = Vector.empty[Msg]
      var previous = Vector.empty[Msg]
      view.render(initial, msg => previous :+= msg)
      def button = view.container.querySelector("article button")
        .asInstanceOf[dom.HTMLElement]
      val retained = button
      view.render(initial, msg => messages :+= msg)
      assert(button eq retained)
      retained.click()
      assert(messages == Vector(Msg.Select("a")))
      assert(previous.isEmpty)
      view.unmount()
      assert(view.container.firstChild == null)
      retained.click()
      assert(messages == Vector(Msg.Select("a")))
    }
  }
}
