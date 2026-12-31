package cotoami.subparts

import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import cotoami.{Context, Into, Model as AppModel, Msg}
import cotoami.models.{Coto, Id}
import marubinotto.react.{ReactNode, ReactDOMClient, Root}
import marubinotto.components.Markdown
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import scala.concurrent.duration.DurationInt

@js.native
@JSImport("react-dom", "flushSync")
private object FlushMarkdown extends js.Function1[js.Function0[Unit], Unit] {
  def apply(f: js.Function0[Unit]): Unit = js.native
}

@js.native
@JSImport("jsdom", "JSDOM")
private class MarkdownDOM(@scala.annotation.unused markup: String) extends js.Object {
  val window: js.Dynamic = js.native
}

private class OffscreenObserver extends js.Object {
  def observe(element: dom.Element): Unit = ()
  def disconnect(): Unit = ()
}

@js.native
@JSImport("react-dom/server", "renderToStaticMarkup")
private object RenderMarkdown extends js.Function1[js.Any, String] {
  def apply(node: js.Any): String = js.native
}

trait MountedContent extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  protected def mounted(test: (Root, dom.Element, js.Dynamic) => Unit) = {
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val oldObserver = globals.IntersectionObserver
    val win = new MarkdownDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    globals.IntersectionObserver = js.constructorOf[OffscreenObserver]
    val container = dom.document.getElementById("app")
    val root = ReactDOMClient.createRoot(container)
    IO { test(root, container, win); succeed }.guarantee(
      IO(FlushMarkdown(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
        win.close()
        globals.window = oldWindow
        globals.document = oldDocument
        globals.IntersectionObserver = oldObserver
      }
    ).unsafeToFuture()
  }
}

class MarkdownSpec extends MountedContent {
  private given Context = AppModel(
    url = new dom.URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl)
  )

  private def render(source: String): String =
    RenderMarkdown(ReactNode.toJs(PartsCoto.sectionTextContent(Some(source))))

  test("text content preserves block structure, breaks and GFM") {
    val empty = RenderMarkdown(ReactNode.toJs(PartsCoto.sectionTextContent(None)))
    assert(empty == """<section class="text-content"></section>""")
    val html = render("""# Heading
      |
      |a
      |b ~~removed~~ https://example.com
      |
      |3. **three**
      |
      |- [x] done
      |- [ ] todo
      |
      ||x|
      ||:-:|
      ||2|
      |""".stripMargin)
    assert(html.contains("<h1>Heading</h1>"))
    assert(html.contains("<p>a<br/>\nb <del>removed</del>"))
    assert(html.contains("""href="https://example.com""""))
    assert(html.contains("""target="_blank"""") && html.contains("""rel="nofollow""""))
    assert(html.contains("""<ol start="3">"""))
    assert(html.contains("<strong>three</strong>"))
    assert(html.contains("""class="task-list-item""""))
    assert(html.split("""type="checkbox"""").length == 3)
    assert(html.split("""disabled="""").length == 3)
    assert(html.split("""checked="""").length == 2)
    assert(html.contains("""<td style="text-align:center">2</td>"""))
  }

  test("raw markup stays literal and unsafe schemes never reach attributes") {
    val html = render("<script>alert(1)</script>\n\n[**x**](JaVaScRiPt:alert) ![pic](data:x) [y](file:/tmp)")
    assert(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
    assert(html.contains("""<a href=""><strong>x</strong></a>"""))
    assert(html.contains("""alt="pic""""))
    assert(!html.contains("src=") && !html.contains("file:"))
  }

  test("only Mermaid blocks use the diagram viewer") {
    val html = render("""~~~mermaid
      |flowchart LR
      |A --> B
      |~~~
      |
      |~~~scala
      |val x = 1
      |~~~
      |
      |~~~unknown-language
      |x
      |~~~
      |
      |~~~
      |plain
      |~~~
      |
      |`mermaid`
      |""".stripMargin)
    assert(html.contains("mermaid-diagram"))
    assert(html.contains("hljs language-scala") && html.contains("hljs-keyword"))
    assert(html.contains("language-unknown-language\">x\n</code>"))
    assert(html.contains("<pre><code>plain\n</code></pre>"))
    assert(html.contains("<code>mermaid</code>"))
  }

  test("relative references, supported schemes and footnotes survive filtering") {
    import marubinotto.libs.unified.MarkdownParser.safeUrl
    Seq("HTTP://a", "https://a", "irc:x", "ircs:x", "mailto:a@b", "xmpp:a",
      "//host", "/a:b", "?a:b", "#a:b", "a/b:c").foreach(url =>
      assert(safeUrl(url) == url)
    )
    Seq("JaVaScript:x", "file:x", "DATA:x", "vbscript:x", ":x").foreach(url =>
      assert(safeUrl(url).isEmpty)
    )
    val html = render("""[local](./page "Title") ![pic](/photo "Photo") [^1]
      |
      |[^1]: note""".stripMargin)
    assert(html.contains("""href="./page" title="Title""""))
    assert(html.contains("""src="/photo" alt="pic" title="Photo""""))
    assert(html.contains("""href="#user-content-fn-1""""))
    assert(html.contains("""id="user-content-fn-1""""))
    assert(html.contains("""data-footnotes="true""""))
  }

  test("Coto and preview route only unmodified primary clicks") {
    mounted { (root, container, win) =>
      val url = "https://example.com/page"
      val coto = Coto(Id("c"), Id("n"), None, Id("n"),
        Some(s"[**link**]($url) [local](//example.com) [mail](mailto:x@y)"),
        None, None, None, None, false, None, None, "", "")
      var messages = Vector.empty[Into[Msg]]
      given (Into[Msg] => Unit) = msg => messages :+= msg
      var commands = Vector.empty[(String, String)]
      val invoke: js.Function2[String, js.Dynamic, Unit] =
        (command, args) => commands :+= command -> args.url.asInstanceOf[String]
      win.__TAURI_INTERNALS__ = js.Dynamic.literal(invoke = invoke)
      FlushMarkdown(() => root.render(PartsCoto.divContent(coto)))

      var bubbled = false
      // Cancel browser navigation after React has had a chance to handle it.
      dom.document.addEventListener("click", (event: dom.Event) => {
        bubbled = true
        event.preventDefault()
      })
      def click(selector: String, options: js.Dynamic, prevented: Boolean = false): Boolean = {
        bubbled = false
        options.bubbles = true
        options.cancelable = true
        val event = js.Dynamic.newInstance(win.MouseEvent)("click", options)
          .asInstanceOf[dom.Event]
        if (prevented) event.preventDefault()
        container.querySelector(selector).dispatchEvent(event)
        event.defaultPrevented && !bubbled
      }
      Seq("shiftKey", "altKey", "ctrlKey", "metaKey").foreach { modifier =>
        val options = js.Dynamic.literal()
        options.updateDynamic(modifier)(true)
        assert(!click("strong", options))
      }
      assert(!click("strong", js.Dynamic.literal(button = 1)))
      assert(!click("strong", js.Dynamic.literal(), prevented = true))
      assert(!click("a[href^='//']", js.Dynamic.literal()))
      assert(!click("a[href^='mailto']", js.Dynamic.literal()))
      assert(messages.isEmpty && commands.isEmpty)
      assert(click("strong", js.Dynamic.literal()))
      assert(messages == Vector(PaneStock.Msg.OpenBrowser(url)))
      FlushMarkdown(() => root.render(PartsCoto.divContentPreview(coto)))
      assert(click("strong", js.Dynamic.literal()))
      assert(commands == Vector("open_browser_window" -> url))
      assert(messages.size == 1)
    }
  }

  test("identical Mermaid blocks keep independent state across theme changes") {
    mounted { (root, container, _) =>
      val block = "~~~mermaid\nflowchart LR\nA --> B\n~~~"
      def show(source: String, dark: Boolean): Unit =
        FlushMarkdown(() => root.render(Markdown(source, dark, _ => ())))
      val source = s"$block\n\n$block"
      show(source, false)
      val first = container.querySelector(".mermaid-diagram")
      FlushMarkdown(() => first.querySelector("button").asInstanceOf[dom.html.Button].click())
      show(source, true)
      assert(container.querySelector(".mermaid-diagram") == first)
      assert(container.querySelectorAll("pre").length == 1)
      assert(first.querySelector("code").textContent == "flowchart LR\nA --> B")
      show("edited", true)
      assert(container.textContent == "edited")
    }
  }

}
