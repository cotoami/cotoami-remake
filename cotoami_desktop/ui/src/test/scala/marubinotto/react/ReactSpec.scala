package marubinotto.react

import org.scalatest.funsuite.AsyncFunSuite
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import html.*

@js.native
@JSImport("react-dom", "flushSync")
private object Flush extends js.Function1[js.Function0[Unit], Unit] {
  def apply(f: js.Function0[Unit]): Unit = js.native
}
@js.native
@JSImport("react", "act")
private object Act extends js.Object {
  def apply(f: js.Function0[Unit]): js.Any = js.native
}
@js.native
@JSImport("jsdom", "JSDOM")
private class TestDOM(@scala.annotation.unused markup: String)
    extends js.Object {
  val window: js.Dynamic = js.native
}
import cats.effect.{IO, Resource}
import cats.effect.unsafe.implicits.global
import scala.concurrent.duration.DurationInt

class ReactSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  private def mounted(test: (Root, dom.Element) => Unit) = {
    Resource.make(IO {
      val globals = js.Dynamic.global.globalThis
      val previousWindow = globals.window
      val previousDocument = globals.document
      val env = new TestDOM("<div id='app'></div>")
      globals.window = env.window
      globals.document = env.window.document
      val container = dom.document.getElementById("app")
      (
        ReactDOMClient.createRoot(container),
        container,
        env,
        previousWindow,
        previousDocument
      )
    }) { case (root, _, env, previousWindow, previousDocument) =>
      IO(Flush(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
        env.window.close()
        val globals = js.Dynamic.global.globalThis
        globals.window = previousWindow
        globals.document = previousDocument
      }
    }.use { case (root, container, _, _, _) =>
      IO { test(root, container); succeed }
    }.unsafeToFuture()
  }
  test("FLIP measures keyed moves across commits and cancels interrupted motion") {
    mounted { (root, container) =>
      import marubinotto.components.{Flipped, Flipper}
      val window = dom.window.asInstanceOf[js.Dynamic]
      var reduced = false
      window.matchMedia = ((_: String) =>
        js.Dynamic.literal(matches = reduced)): js.Function1[String, js.Object]

      var moves = Map.empty[String, String]
      var cancelled = 0
      var offset = 0
      var reads = 0
      val bounds: js.ThisFunction0[dom.Element, js.Object] = item => {
        reads += 1
        val row = item.getAttribute("data-flip-id")
        // Simulate a scroll between commits and a partially completed move.
        val scroll = container.textContent.length * 100
        val top =
          if (row == null) 0 else container.textContent.indexOf(row) * 20
        js.Dynamic.literal(
          left = 0,
          top = top - scroll + (if (row == "a") offset else 0)
        )
      }
      val animate: js.ThisFunction2[dom.Element, js.Dynamic, js.Any, js.Object] =
        (item, frames, _) => {
          val first = frames.selectDynamic("0")
          moves += item.textContent -> first.transform.asInstanceOf[String]
          val cancel: js.Function0[Unit] = () => {
            cancelled += 1
            offset = 0
          }
          js.Dynamic.literal(cancel = cancel)
        }
      window.Element.prototype.getBoundingClientRect = bounds
      window.Element.prototype.animate = animate

      def show(key: String, ids: String*): Unit = {
        moves = Map.empty
        Flush(() => root.render(
          Flipper("section", "items", key)(
            ids.map(id => Flipped(id, id)(div(id)))*
          )
        ))
      }
      show("1", "a")
      show("1", "a", "b")
      assert(reads == 0)
      show("2", "c", "a", "b")
      assert(moves == Map(
        "a" -> "translate(0px, -20px)",
        "b" -> "translate(0px, -20px)"
      ))
      offset = -5
      show("3", "a", "b")
      assert(cancelled == 2)
      assert(moves("a") == "translate(0px, 15px)")
      show("4", "b", "a")
      assert(moves("b") == "translate(0px, 20px)")
      reduced = true
      show("5", "a", "b")
      assert(moves.isEmpty && cancelled == 6)
      reduced = false
      show("6", "b", "a")
      Flush(() => root.render(div("done")))
      assert(cancelled == 8)
    }
  }

  test("file picker accepts one image via change or drop and clears drag state") {
    mounted { (root, container) =>
      var selected = Vector.empty[dom.Blob]
      Flush(() =>
        root.render(
          cotoami.subparts.InputFile("Image", file => selected :+= file)
        )
      )
      val picker = container.querySelector("input").asInstanceOf[dom.html.Input]
      val area = container.querySelector("section")
      val window = dom.window.asInstanceOf[js.Dynamic]
      def file(mime: String) = js.Dynamic.newInstance(window.File)(
        js.Array("data"),
        "sample",
        js.Dynamic.literal(`type` = mime)
      ).asInstanceOf[dom.File]
      val image = file("image/png")
      val text = file("text/plain")
      def send(name: String, files: dom.File*): Unit = {
        val event = js.Dynamic.newInstance(window.Event)(
          name,
          js.Dynamic.literal(bubbles = true, cancelable = true)
        )
        event.dataTransfer = js.Dynamic.literal(
          types = js.Array("Files"),
          files = js.Array(files*)
        )
        val globals = js.Dynamic.global.globalThis
        val previous = globals.IS_REACT_ACT_ENVIRONMENT
        globals.IS_REACT_ACT_ENVIRONMENT = true
        try {
          Act(() => {
            picker.dispatchEvent(event.asInstanceOf[dom.Event])
            ()
          })
        } finally globals.IS_REACT_ACT_ENVIRONMENT = previous
        if (name == "drop") assert(event.defaultPrevented.asInstanceOf[Boolean])
      }
      send("dragenter")
      assert(area.classList.contains("drag-active"))
      send("dragleave")
      assert(!area.classList.contains("drag-active"))
      send("dragenter")
      send("drop", text)
      assert(!area.classList.contains("drag-active"))
      send("drop", image, image)
      send("drop")
      assert(selected.isEmpty)
      send("drop", image)
      assert(selected == Vector(image))

      val files = js.Array(text)
      js.Dynamic.global.Object.defineProperty(
        picker,
        "files",
        js.Dynamic.literal(value = files)
      )
      send("change")
      assert(selected == Vector(image))
      files(0) = image
      send("change")
      assert(selected == Vector(image, image))
    }
  }
  test(
    "children normalize strings, numbers, Options and sequences; builders are reusable"
  ) {
    mounted { (root, container) =>
      val reusable = div(className := "shared")("base")
      Flush(() =>
        root.render(
          div(
            reusable,
            reusable.withKey("second"),
            Option("optional"),
            Seq("a", "b"),
            3,
            false,
            Option.empty[String]
          )
        )
      )
      assert(container.textContent == "basebaseoptionalab3")
      assert(container.querySelectorAll(".shared").length == 2)
      Flush(() => root.render(reusable))
      assert(container.textContent == "base")
    }
  }
  test("optional attributes and event currentTarget retain their meaning") {
    mounted { (root, container) =>
      var target: dom.EventTarget = null
      var current: dom.HTMLButtonElement = null
      Flush(() =>
        root.render(
          button(
            disabled := false,
            title := Option.empty[String],
            onClick := (e => {
              target = e.target
              current = e.currentTarget
            })
          )(span("click"))
        )
      )
      val child = container.querySelector("span")
      val event = js.Dynamic.newInstance(
        dom.window.asInstanceOf[js.Dynamic].MouseEvent
      )("click", js.Dynamic.literal(bubbles = true)).asInstanceOf[dom.Event]
      child.dispatchEvent(event)
      assert(target eq child)
      assert(current eq container.firstElementChild)
      assert(!current.hasAttribute("title"))
    }
  }
  test("pointer and wheel handlers expose typed targets and event data") {
    mounted { (root, container) =>
      var pointer: Option[(dom.HTMLDivElement, Double, Double)] = None
      var delta = 0.0
      Flush(() =>
        root.render(
          div(
            onPointerDown := (e => {
              pointer = Some((e.currentTarget, e.pointerId, e.clientX))
            }),
            onWheel := (e => delta = e.deltaY)
          )(img(draggable := false))
        )
      )
      val image = container.querySelector("img")
      val window = dom.window.asInstanceOf[js.Dynamic]
      image.dispatchEvent(
        js.Dynamic.newInstance(window.PointerEvent)(
          "pointerdown",
          js.Dynamic.literal(bubbles = true, pointerId = 7, clientX = 42)
        ).asInstanceOf[dom.Event]
      )
      image.dispatchEvent(
        js.Dynamic.newInstance(window.WheelEvent)(
          "wheel",
          js.Dynamic.literal(bubbles = true, deltaY = -12)
        ).asInstanceOf[dom.Event]
      )
      assert(pointer.contains((container.firstElementChild, 7.0, 42.0)))
      assert(delta == -12)
      assert(image.getAttribute("draggable") == "false")
    }
  }
  test("state values, updater functions, context, refs and cleanup") {
    mounted { (root, container) =>
      val context = React.createContext("default")
      var change: SetStateHookCallback[Int] = null
      var mountedRef: DomRef[dom.HTMLDivElement] = null
      var mounts = 0
      var cleanups = 0
      val component = FunctionalComponent[Unit] { _ =>
        val (state, set) = Hooks.useState(1)
        change = set
        mountedRef = Hooks.useDomRef[dom.HTMLDivElement]()
        val label = Hooks.useContext(context)
        Hooks.useLayoutEffect(
          () => {
            mounts += 1
            () => { cleanups += 1 }
          },
          Seq.empty
        )
        div(ref := mountedRef)(s"$label:$state")
      }
      Flush(() => root.render(context.Provider("provided")(component(()))))
      assert(container.textContent == "provided:1")
      assert(mountedRef.value.contains(container.firstElementChild))
      val initialSetter = change
      Flush(() => change.update(_ + 1))
      assert(change eq initialSetter)
      assert(container.textContent == "provided:2")
      Flush(() => change(9))
      assert(container.textContent == "provided:9")
      assert(mounts == 1)
      Flush(() => root.render(ReactNode.empty))
      assert(cleanups == 1)
      assert(mountedRef.value.isEmpty)
    }
  }
  test("DOM ref identity keeps effect dependencies stable across updates") {
    mounted { (root, container) =>
      var current: DomRef[dom.HTMLDivElement] = null
      var setups = 0
      var cleanups = 0
      val component = FunctionalComponent[Int] { value =>
        current = Hooks.useDomRef[dom.HTMLDivElement]()
        Hooks.useLayoutEffect(
          () => { setups += 1; () => { cleanups += 1 } },
          Seq(current)
        )
        div(ref := current)(value)
      }
      Flush(() => root.render(component(1)))
      val initial = current
      Flush(() => root.render(component(2)))
      assert(current eq initial)
      assert(current.value.contains(container.firstElementChild))
      assert(setups == 1)
      assert(cleanups == 0)
      Flush(() => root.render(ReactNode.empty))
      assert(initial.value.isEmpty)
      assert(cleanups == 1)
      Flush(() => root.render(component(3)))
      assert(!(current eq initial))
      assert(setups == 2)
    }
  }
  test("stable callback refs survive updates and changed callbacks detach") {
    mounted { (root, _) =>
      val events = scala.collection.mutable.ArrayBuffer.empty[String]
      def callback(label: String): (dom.HTMLDivElement | Null) => Unit =
        node => {
          events += s"$label:${if (node == null) "detach" else "attach"}"; ()
        }
      val first = callback("first")
      val second = callback("second")
      val component = FunctionalComponent[(dom.HTMLDivElement | Null) => Unit] {
        cb => div(ref := cb)
      }
      Flush(() => root.render(component(first)))
      Flush(() => root.render(component(first)))
      assert(events.toSeq == Seq("first:attach"))
      Flush(() => root.render(component(second)))
      assert(
        events.toSeq == Seq("first:attach", "first:detach", "second:attach")
      )
      Flush(() => root.render(ReactNode.empty))
      assert(events.last == "second:detach")
    }
  }
  test("stable cleanup refs only clean up on replacement or unmount") {
    mounted { (root, _) =>
      val events = scala.collection.mutable.ArrayBuffer.empty[String]
      def callback(label: String): dom.HTMLDivElement => (() => Unit) =
        _ => {
          events += s"$label:attach"
          () => { events += s"$label:cleanup"; () }
        }
      val first = callback("first")
      val second = callback("second")
      val component = FunctionalComponent[dom.HTMLDivElement => (() => Unit)] {
        cb => div(ref.cleanup(cb))
      }
      Flush(() => root.render(component(first)))
      Flush(() => root.render(component(first)))
      assert(events.toSeq == Seq("first:attach"))
      Flush(() => root.render(component(second)))
      assert(
        events.toSeq == Seq("first:attach", "first:cleanup", "second:attach")
      )
      Flush(() => root.render(ReactNode.empty))
      assert(events.last == "second:cleanup")
    }
  }
  test("function-valued state is stored without invoking it") {
    mounted { (root, _) =>
      var calls = 0
      var set: SetStateHookCallback[() => Int] = null
      var current: () => Int = null
      val component = FunctionalComponent[Unit] { _ =>
        val (value, setter) = Hooks.useState[() => Int](() => { calls += 1; 7 })
        current = value
        set = setter
        div("function")
      }
      Flush(() => root.render(component(())))
      assert(calls == 0)
      Flush(() => set(() => { calls += 1; 8 }))
      assert(calls == 0)
      assert(current() == 8)
      assert(calls == 1)
    }
  }
  test("React 19 calls callback ref cleanup") {
    mounted { (root, _) =>
      var attached = 0
      var cleaned = 0
      Flush(() =>
        root.render(div(ref.cleanup[dom.HTMLDivElement] { _ =>
          attached += 1
          () => { cleaned += 1 }
        }))
      )
      assert(attached == 1)
      Flush(() => root.render(ReactNode.empty))
      assert(cleaned == 1)
    }
  }
  test("effect dependencies and callback identity follow React semantics") {
    mounted { (root, _) =>
      var every = 0
      var once = 0
      var changed = 0
      var cleaned = 0
      var lastCallback: js.Function0[Int] = null
      val callbacks =
        scala.collection.mutable.ArrayBuffer.empty[js.Function0[Int]]
      val component = FunctionalComponent[Int] { value =>
        Hooks.useEffect(() => { every += 1; () })
        Hooks.useEffect(() => { once += 1; () }, Seq.empty)
        Hooks.useEffect(
          () => { changed += 1; () => { cleaned += 1 } },
          Seq(value)
        )
        lastCallback =
          Hooks.useCallback[js.Function0[Int]](() => value, Seq(value))
        callbacks += lastCallback
        div(value)
      }
      Flush(() => root.render(component(1)))
      Flush(() => root.render(component(1)))
      assert(every == 2)
      assert(once == 1)
      assert(changed == 1)
      assert(callbacks(0) eq callbacks(1))
      Flush(() => root.render(component(2)))
      assert(changed == 2)
      assert(cleaned == 1)
      assert(!(callbacks(1) eq callbacks(2)))
      assert(lastCallback() == 2)
      Flush(() => root.render(ReactNode.empty))
      assert(cleaned == 2)
    }
  }
  test("StrictMode balances effect setup and teardown") {
    mounted { (root, _) =>
      var active = 0
      val component = FunctionalComponent[Unit] { _ =>
        Hooks.useLayoutEffect(
          () => { active += 1; () => { active -= 1 } },
          Seq.empty
        )
        div("strict")
      }
      Flush(() =>
        root.render(
          ReactNode.fromJs(
            RawReact.createElement(
              RawReact.StrictMode,
              null,
              ReactNode.toJs(component(()))
            )
          )
        )
      )
      assert(active == 1)
      Flush(() => root.render(ReactNode.empty))
      assert(active == 0)
    }
  }
  test("attributes and events reject incompatible types") {
    assertDoesNotCompile(
      """import marubinotto.react.html.*; input(disabled := "yes")"""
    )
    assertDoesNotCompile(
      """import marubinotto.react.*; import html.*; button(onClick := ((e: SyntheticKeyboardEvent[org.scalajs.dom.HTMLButtonElement]) => ()))"""
    )
    assertDoesNotCompile(
      """import marubinotto.react.*; import html.*; div(onClick := ((e: SyntheticMouseEvent[org.scalajs.dom.HTMLInputElement]) => ()))"""
    )
    assertDoesNotCompile("""import marubinotto.react.html.*; div(new Object)""")
  }
}
