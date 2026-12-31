package marubinotto.react

import cotoami.models.SystemMessages
import cotoami.subparts.{AppFooter, PartsNode, ViewConnectionStatus, ViewMessages}
import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

object FooterProbe {
  @js.native
  @JSImport("react-dom", "flushSync")
  private object Commit extends js.Function1[js.Function0[Unit], Unit] {
    def apply(f: js.Function0[Unit]): Unit = js.native
  }

  def main(args: Array[String]): Unit = {
    val doc = dom.document
    val app = doc.createElement("div").asInstanceOf[dom.html.Div]
    app.className = "app"
    doc.body.appendChild(app)
    val root = ReactDOMClient.createRoot(app)
    val selection = dom.window.getSelection()

    def measure(path: String, message: Boolean, candidate: Boolean) = {
      val entry = Option.when(message)(SystemMessages.Entry(SystemMessages.Info, "Ready"))
      Commit(() => root.render(AppFooter.render(path, entry, candidate, candidate)(using
        _ => sys.error("unexpected message")
      )))
      val footer = app.querySelector("footer")
      val slot = app.querySelector("footer > div.browser-nav > div.path")
      require(slot.textContent == path && slot.children.length == 0)
      val style = dom.window.getComputedStyle(app.querySelector(".browser-nav"))
      require(style.display == "flex" && style.getPropertyValue("-webkit-user-select") != "none")
      selection.selectAllChildren(slot)
      require(selection.toString == path)
      selection.removeAllRanges()
      val elements = Seq("footer", ".browser-nav", ".path") ++
        Option.when(message)(".message-peek")
      val result = elements.map { selector =>
        val el = app.querySelector(selector)
        val box = el.getBoundingClientRect()
        val css = dom.window.getComputedStyle(el)
        (box.left, box.top, box.width, box.height, el.scrollWidth, el.scrollHeight,
          css.overflowX, css.overflowY)
      }
      Commit(() => root.render(ReactNode.empty))
      if (candidate) require(footer.childNodes.length == 0 && !slot.isConnected)
      result
    }

    for {
      width <- Seq(240, 800)
      path <- Seq("", "/?q=<a>&x=日本#p", "/" + "a" * 512)
      message <- Seq(false, true)
    } {
      app.style.width = s"${width}px"
      val reference = measure(path, message, false)
      require(reference.head._3 == width)
      require(measure(path, message, true) == reference, s"$width ${path.length} $message")
    }
    def status(symbol: Option[String], message: Option[String]): Unit =
      Commit(() => root.render(PartsNode.detailsConnectionStatus(
        ViewConnectionStatus("connecting", symbol, "接続", message)
      )))
    status(None, Some("<wait>"))
    val disclosure = app.querySelector("details")
    val summary = disclosure.querySelector("summary").asInstanceOf[dom.HTMLElement]
    require(summary.querySelector(".busy[aria-busy=true]") != null)
    summary.click()
    require(disclosure.hasAttribute("open"))
    status(Some("link"), None)
    require(disclosure.hasAttribute("open") && summary.isConnected)
    require(summary.querySelector(".material-symbols").textContent == "link")
    require(disclosure.querySelector(".message") == null)
    summary.click()
    require(!disclosure.hasAttribute("open"))
    Commit(() => root.render(ReactNode.empty))

    val before = doc.createElement("input").asInstanceOf[dom.html.Input]
    doc.body.insertBefore(before, app)
    val show: js.Function1[Boolean, Unit] = candidate => {
      var calls = 0
      val history = (1 to 100).foldLeft(SystemMessages())((m, i) => m.info(s"Entry $i"))
      var panel = ViewMessages.Model(messages = history.info("Ready"))
      def draw(): Unit = {
        given (cotoami.Into[cotoami.Msg] => Unit) = msg => {
          require(msg.into == ViewMessages.Msg.Toggle.into)
          calls += 1
          doc.body.setAttribute("calls", calls.toString)
          panel = ViewMessages.update(ViewMessages.Msg.Toggle, panel)._1
          draw()
        }
        Commit(() => root.render(Fragment(
          AppFooter.render("/test", panel.messages.lastEntry, candidate, candidate),
          ViewMessages(panel)
        )))
      }
      draw()
      before.focus()
    }
    js.Dynamic.global.globalThis.showFooter = show
    val finish: js.Function0[Unit] = () => root.unmount()
    js.Dynamic.global.globalThis.closeFooter = finish
    doc.body.setAttribute("result", "footer-keys")
  }
}
