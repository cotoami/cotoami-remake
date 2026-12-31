package cotoami.subparts

import cotoami.{Into, Model, Msg}
import marubinotto.react.{Bridge, ReactDOMClient}
import marubinotto.react.html.*
import marubinotto.vdom
import marubinotto.vdom.html as v
import org.scalajs.dom
import scala.scalajs.js

object FooterProbe {
  def main(args: Array[String]): Unit = {
    val doc = dom.document
    def container() = {
      val el = doc.createElement("div")
      el.setAttribute("class", "app")
      doc.body.appendChild(el)
      el
    }
    val reference = ReactDOMClient.createRoot(container())
    val bridge = ReactDOMClient.createRoot(container())
    val standalone = container()
    standalone.innerHTML = "<footer><div class='browser-nav'></div></footer>"
    val direct = vdom.Root(standalone.querySelector(".browser-nav"))
    given (Into[Msg] => Unit) = _ => sys.error("unexpected action")
    val show: js.Function1[String,String] = path => {
      val m = Model(url = new dom.URL("https://app.cotoami.local" + path),
        flowInput = SectionFlowInput.Model(persistDraft = false),
        geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl))
      val node = v.div(v.className := "path")(m.path)
      reference.render(AppFooter(m))
      bridge.render(footer(div(className := "browser-nav")(Bridge(node).withKey("path"))))
      direct.render(node)
      m.path
    }
    val close: js.Function0[Unit] = () => {
      reference.unmount()
      bridge.unmount()
      direct.unmount()
    }
    js.Dynamic.global.globalThis.showPath = show
    js.Dynamic.global.globalThis.closePaths = close
  }
}
