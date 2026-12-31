package marubinotto.react

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import marubinotto.vdom
import marubinotto.vdom.html as v
import org.scalajs.dom
import scala.concurrent.duration.*
import scala.scalajs.js

class FooterReadinessSpec extends ReactMount {
  for ((pathVDom, fullFooter) <- Seq((false, false), (true, false), (true, true)))
    test(s"footer routes and actions (path=$pathVDom, full=$fullFooter)") {
      mounted { (root, host) =>
        import cotoami.models.SystemMessages
        import cotoami.subparts.{AppFooter, ViewMessages}
        var calls = Vector.empty[Int]
        var bubbles = 0
        def show(path: String, messages: SystemMessages, visit: Int): Unit =
          Flush(() => root.render(html.div(html.onClick := (_ => bubbles += 1))(
            AppFooter.render(path, messages.lastEntry, pathVDom, fullFooter)(using msg => {
              assert(msg.into == ViewMessages.Msg.Toggle.into)
              calls :+= visit
            })
          )))
        def slot = host.querySelector("footer > .browser-nav > div.path")
        def button = host.querySelector(".message-peek > button.open-messages-view.default")
          .asInstanceOf[dom.HTMLButtonElement]
        val empty = SystemMessages()
        show("", empty, 0)
        val initial = slot
        assert(initial.textContent == "" && button == null)
        val info = empty.info("<info>")
        show("/a", info, 1)
        val first = button
        assert(first.parentElement.classList.contains("info"))
        assert(first.textContent.endsWith("<info>"))
        first.focus()
        first.click()
        val path = "/b?q=<img>&" + "長" * 500 + "#hash"
        show(path, info.error("failure"), 2)
        assert((slot eq initial) && slot.textContent == path && slot.children.length == 0)
        assert((button eq first) && (dom.document.activeElement eq first))
        assert(first.parentElement.classList.contains("error"))
        assert(first.querySelector(".material-symbols").textContent == "error")
        first.click()
        slot.asInstanceOf[dom.HTMLElement].click()
        assert(calls == Vector(1, 2) && bubbles == 3)
        show("/b", empty, 3)
        first.click()
        assert(button == null && calls == Vector(1, 2) && bubbles == 3)
        show("/b#again", info, 4)
        assert(button ne first)
        button.click()
        val last = button
        Flush(() => root.render(ReactNode.empty))
        last.click()
        assert(calls == Vector(1, 2, 4) && bubbles == 4)
      }
    }

  test("ordinary React commits, bridge and independent path agree across visits") {
    val g = js.Dynamic.global.globalThis
    val oldWindow = g.window
    val oldDocument = g.document
    val env = new TestDOM("<main></main><aside></aside>")
    g.window = env.window
    g.document = env.window.document
    val host = dom.document.querySelector("main")
    val other = dom.document.querySelector("aside")
    val react = ReactDOMClient.createRoot(host)
    val direct = vdom.Root(other)
    var oldPath: Option[dom.Element] = None
    var oldHost: Option[dom.Element] = None
    var calls = Vector.empty[Int]

    def visit(i: Int): IO[Unit] = {
      val path = if (i % 4 < 2) "/?q=<a>&x=日本#p" else "/new"
      val removed = i % 4 == 3
      val leaf = v.div(v.className := "path")(path)
      val reference = html.div(html.className := "path")(path).withKey("ref")
      val bridge = Bridge(leaf).withKey("bridge")
      val pair = if (i % 2 == 0) Seq(reference, bridge) else Seq(bridge, reference)
      val children = if (removed) Seq.empty else pair
      IO {
        direct.render(if (removed) vdom.VNode.Empty else leaf)
        react.render(html.div(html.onClick := (_ => calls :+= i))(
          (html.span()(i.toString) +: children)*))
      } *> IO.defer {
        def committed: IO[Unit] = IO(Option(host.querySelector("span")).exists(
          _.textContent == i.toString)).flatMap {
          case true => IO.unit
          case false => IO.sleep(2.millis) *> IO.defer(committed)
        }
        committed.timeout(2.seconds)
      } *> IO {
        val paths = host.querySelectorAll(".path")
        if (removed) {
          assert(paths.length == 0 && other.textContent == "")
          assert(oldHost.get.childNodes.length == 0)
          oldPath.get.asInstanceOf[dom.HTMLElement].click()
          assert(calls.isEmpty)
          oldPath = None
        } else {
          assert(paths.length == 2)
          val nested = paths(if (i % 2 == 0) 1 else 0).asInstanceOf[dom.HTMLElement]
          assert(nested.textContent == path && nested.tabIndex == -1)
          assert(paths(0).asInstanceOf[dom.Element].outerHTML == other.innerHTML)
          assert(paths(1).asInstanceOf[dom.Element].outerHTML == other.innerHTML)
          oldPath.foreach(el => assert(el eq nested))
          oldPath = Some(nested)
          oldHost = Some(nested.parentElement)
          nested.click()
          assert(calls == Vector(i))
          calls = Vector.empty
        }
      }
    }
    (0 until 12).foldLeft(IO.unit)((io,i) => io *> IO.defer(visit(i)))
      .guarantee(IO { react.unmount(); direct.unmount() } *> IO.sleep(20.millis) *> IO {
        env.window.close()
        g.window = oldWindow
        g.document = oldDocument
      }).as(succeed).unsafeToFuture()
  }

  test("production host balances StrictMode setup, update and remount") {
    mounted { (root, container) =>
      def show(value: String): Unit = Flush(() => root.render(
        ReactNode.fromJs(RawReact.createElement(RawReact.StrictMode, null,
          ReactNode.toJs(VDomHost("path", vdom.VNode.Text(value)))))
      ))
      show("first")
      val slot = container.firstElementChild
      show("second")
      assert(container.firstElementChild eq slot)
      assert(slot.childNodes.length == 1 && slot.textContent == "second")
      Flush(() => root.render(ReactNode.empty))
      assert(slot.childNodes.length == 0)
      show("again")
      assert(container.textContent == "again")
    }
  }

  for (phase <- Seq("mount", "update", "dispose")) test(s"host reuse after $phase failure") {
    mounted { (react, host) =>
      import vdom.Controller
      var live = 0
      var late: Unit => Unit = _ => ()
      val kind = Controller.Kind[String, Unit] { (_, _, send) =>
        late = send
        new Controller.Instance[String] {
          def fail(at: String): Unit = if (phase == at) sys.error(at)
          def mount(s: String): Unit = { live += 1; fail("mount") }
          def update(s: String): Unit = fail("update")
          def dispose(): Unit = { live -= 1; fail("dispose") }
        }
      }
      def show(s: String): Unit = Act(() => react.render(VDomHost("path", v.div(v.className := "path",
        kind.bind(s)(_ => fail("stale")))(s))))
      val globals = js.Dynamic.global.globalThis
      val previous = globals.IS_REACT_ACT_ENVIRONMENT
      globals.IS_REACT_ACT_ENVIRONMENT = true
      val error = try intercept[Throwable] {
        show("a")
        show("b")
        Act(() => react.render(ReactNode.empty))
      } finally globals.IS_REACT_ACT_ENVIRONMENT = previous
      assert(error.toString.contains(phase))
      late(())
      assert(live == 0 && host.childNodes.length == 0)
      Flush(() => react.render(VDomHost("path", vdom.VNode.Text("again"))))
      assert(host.textContent == "again")
    }
  }
}
