package marubinotto.components

import marubinotto.react.ReactDOMClient
import marubinotto.libs.geomap.maplibre.LngLat
import org.scalajs.dom
import scala.scalajs.js
import scala.collection.immutable.TreeMap

object MapProbe {
  def main(args: Array[String]): Unit = {
    val window = js.Dynamic.global.window
    val root = ReactDOMClient.createRoot(dom.document.getElementById("app"))
    window.showMap = ((virtual: Boolean, version: Int) => {
      val marker = MapLibre.MarkerDef("m", (0.0, 0.0),
        dom.document.createElement("span"), Some("test"))
      val props = MapLibre.Props(
        id = "map",
        style = () => js.Dynamic.literal(version = 8, sources = js.Dynamic.literal(), layers = js.Array()),
        center = new LngLat(0, 0), zoom = 4,
        detectZoomClass = Some(_ => Some("low")),
        focusedLocation = Some(new LngLat(1, 1)),
        markerDefs = TreeMap("m" -> marker),
        focusedMarkerId = Some("m"),
        createMap = marubinotto.Action[Unit](version),
        onInit = Some(_ => window.mapReady()),
        onMarkerClick = Some(_ => window.mapClicked())
      )
      root.render(
        if (virtual) marubinotto.react.VDomHost("geomap-shell", MapLibre.view(props))
        else MapLibre.component(props)
      )
    }): js.Function2[Boolean, Int, Unit]
    window.hideMap = (() => root.render(marubinotto.react.html.div()())): js.Function0[Unit]
  }
}
