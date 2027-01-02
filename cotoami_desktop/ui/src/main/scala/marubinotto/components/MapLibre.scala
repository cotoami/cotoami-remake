package marubinotto.components

import scala.collection.immutable.TreeMap
import scala.collection.mutable.{Map => MutableMap}
import scala.scalajs.js
import scala.scalajs.js.timers.{clearTimeout, setTimeout, SetTimeoutHandle}

import org.scalajs.dom
import org.scalajs.dom.document.createElement

import marubinotto.react._
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.Action
import marubinotto.libs.geomap.maplibre
import marubinotto.libs.geomap.maplibre._
import marubinotto.libs.geomap.pmtiles

object MapLibre {

  // Enable to load PMTiles files.
  //
  // addProtocol works best if it is only called once in the lifecycle of your application.
  // https://docs.protomaps.com/pmtiles/maplibre
  val protocol = new pmtiles.Protocol()
  maplibre.addProtocol("pmtiles", protocol.tile)

  case class Props(
      id: String,
      disableRotation: Boolean = true,

      // style
      style: () => js.Object, // generate only when it's needed

      // Center/Zoom
      center: LngLat,
      zoom: Double,
      detectZoomClass: Option[Double => Option[String]] = None,

      // Markers
      focusedLocation: Option[LngLat] = None,
      markerDefs: TreeMap[String, MarkerDef] = TreeMap.empty,
      focusedMarkerId: Option[String] = None,

      // GeoBounds
      bounds: Option[LngLatBounds] = None,
      paddingToBounds: Double = 30,

      // Triggers to invoke effects
      // Changing the following values will trigger an effect.
      createMap: Action[Unit] = Action.default,
      applyCenterZoom: Action[Unit] = Action.default,
      fitBounds: Action[Unit] = Action.default,
      closePopups: Action[Unit] = Action.default,
      refreshMarkers: Action[Unit] = Action.default,
      updateMarker: Action[String] = Action.default,

      // Event handlers (which will be registered during map or marker initialization)
      onInit: Option[LngLatBounds => Unit] = None,
      onClick: Option[MapMouseEvent => Unit] = None,
      onZoomChanged: Option[Double => Unit] = None,
      onCenterMoved: Option[LngLat => Unit] = None,
      onBoundsChanged: Option[LngLatBounds => Unit] = None,
      onMarkerClick: Option[String => Unit] = None,
      onFocusedLocationClick: Option[() => Unit] = None
  ) {
    def markerToUpdate: Option[MarkerDef] =
      updateMarker.parameter.flatMap(markerDefs.get)
  }

  private val kind = marubinotto.vdom.Controller.Kind[Props, Unit] {
    (host, _, _) => new Session(host)
  }

  def view(props: Props): marubinotto.vdom.VNode = {
    import marubinotto.vdom.{html => v}
    v.div(v.className := "geomap-container")(
      v.section(
        v.id := props.id, v.className := "geomap",
        v.key := s"${props.id}:${props.createMap.triggered}",
        kind.bind(props)(_ => ())
      )()
    )
  }

  lazy val component = FunctionalComponent[Props] { props =>
    val host = useDomRef[dom.HTMLElement]()
    val session = useRef(Option.empty[Session])
    useLayoutEffect(() => {
      val current = new Session(host.value.get)
      session.current = Some(current)
      current.mount(props)
      () => {
        session.current = None
        current.dispose()
      }
    }, Seq(props.id, props.createMap.triggered))
    useLayoutEffect(() => session.current.foreach(_.update(props)))
    div(className := "geomap-container")(
      section(id := props.id, className := "geomap", ref := host)()
    )
  }

  // The map owns the section's children. Both renderers share the same lifetime.
  private final class Session(host: dom.HTMLElement)
      extends marubinotto.vdom.Controller.Instance[Props] {
    private var props: Props = scala.compiletime.uninitialized
    private var pending = Option.empty[SetTimeoutHandle]
    private var active = Option.empty[ExtendedMap]
    private var bounds = ""
    private var zoomClass = Option.empty[String]
    private var pendingFit = false
    private var disposed = false

    def mount(input: Props): Unit = {
      props = input
      pending = Some(setTimeout(10) {
        pending = None
        if (!disposed) initialize()
      })
    }

    private def reportBounds(e: MapLibreEvent): Unit = if (!disposed) {
      val next = e.target.getBounds()
      if (bounds != next.toString) {
        bounds = next.toString
        props.onBoundsChanged.foreach(_(next))
      }
    }
    private val click: js.Function1[MapMouseEvent, Unit] =
      e => if (!disposed) props.onClick.foreach(_(e))
    private val zoomEnd: js.Function1[MapLibreEvent, Unit] = e => if (!disposed) {
      props.onZoomChanged.foreach(_(e.target.getZoom()))
      reportBounds(e)
    }
    private val moveEnd: js.Function1[MapLibreEvent, Unit] = e => if (!disposed) {
      props.onCenterMoved.foreach(_(e.target.getCenter()))
      reportBounds(e)
    }
    private val zoomChanged: js.Function1[MapLibreEvent, Unit] =
      e => if (!disposed) classify(e.target.getZoom())

    private def classify(level: Double): Unit = {
      val next = props.detectZoomClass.flatMap(_(level))
      if (zoomClass != next) {
        zoomClass.foreach(c => host.parentElement.classList.remove(c))
        next.foreach(c => host.parentElement.classList.add(c))
        zoomClass = next
      }
    }

    private def initialize(): Unit = {
      val map = new ExtendedMap(new MapOptions {
        override val container = host
        override val zoom = props.zoom
        override val center = props.center
        override val style = props.style()
      }, Some(id => props.onMarkerClick.foreach(_(id))),
        Some(() => props.onFocusedLocationClick.foreach(_())))
      active = Some(map)
      try {
        if (disposed) release(map)
        else {
          map.addControl(new NavigationControl(new NavigationControlOptions {
            override val showCompass = !props.disableRotation
          }))
          if (props.disableRotation) map.disableRotation()
          props.focusedLocation.foreach(map.focusLocation)
          map.addOrRemoveMarkers(props.markerDefs.values)
          map.focusOrUnfocusMarker(props.focusedMarkerId)
          map.on("click", click)
          map.on("zoomend", zoomEnd)
          map.on("moveend", moveEnd)
          map.on("zoom", zoomChanged)
          classify(map.getZoom())
          val initial = map.getBounds()
          bounds = initial.toString
          props.onInit.foreach(_(initial))
          if (!disposed && pendingFit) fit(map)
        }
      } catch {
        case error: Throwable =>
          dispose()
          throw error
      }
    }

    private def fit(map: ExtendedMap): Unit =
      props.bounds.foreach(b => map.fitBounds(b, new FitBoundsOptions {
        override val padding = props.paddingToBounds
        override val maxZoom = 18
      }))

    def update(input: Props): Unit = if (!disposed) {
      val old = props
      props = input
      val camera = old.applyCenterZoom.triggered != input.applyCenterZoom.triggered
      val fitRequested = old.fitBounds.triggered != input.fitBounds.triggered
      if (active.isEmpty && (camera || fitRequested)) pendingFit = fitRequested
      active.foreach { map =>
        if (old.focusedLocation.toString != input.focusedLocation.toString)
          map.focusOrUnfocusLocation(input.focusedLocation)
        if (camera) map.flyTo(new FlyToOptions {
          override val center = input.center
          override val zoom = input.zoom
        })
        if (fitRequested) fit(map)
        val refresh = old.refreshMarkers.triggered != input.refreshMarkers.triggered
        val changed = old.markerDefs.keySet != input.markerDefs.keySet
        val replace = old.updateMarker.triggered != input.updateMarker.triggered
        if (refresh) map.refreshMarkers(input.markerDefs.values)
        else if (changed) map.addOrRemoveMarkers(input.markerDefs.values)
        if (old.closePopups.triggered != input.closePopups.triggered) {
          map.clearAllPopupOpenTimers()
          map.closeAllPopups()
        }
        if (replace) input.markerToUpdate.foreach(map.putMarker)
        if (refresh || changed || replace || old.focusedMarkerId != input.focusedMarkerId)
          map.focusOrUnfocusMarker(input.focusedMarkerId)
      }
    }

    private def release(map: ExtendedMap): Unit = {
      active = None
      try {
        map.off("click", click)
        map.off("zoomend", zoomEnd)
        map.off("moveend", moveEnd)
        map.off("zoom", zoomChanged)
        map.clearMarkers()
        map.unfocusLocation()
      } finally map.remove()
    }

    def dispose(): Unit = {
      disposed = true
      pending.foreach(clearTimeout)
      pending = None
      zoomClass.foreach(c => Option(host.parentElement).foreach(_.classList.remove(c)))
      zoomClass = None
      active.foreach(release)
    }
  }

  private val FocusedLocationMarkerClassName = "focused-location-marker"
  private val FocusedMarkerClassName = "focused-marker"

  class ExtendedMap(
      options: MapOptions,
      onMarkerClick: Option[String => Unit] = None,
      onFocusedLocationClick: Option[() => Unit] = None
  ) extends Map(options) {
    private val PopupOpenDelayMs = 200

    var focusedLocationMarker: Option[Marker] = None
    val markers: MutableMap[String, Marker] = MutableMap.empty
    val openPopups: MutableMap[String, Popup] = MutableMap.empty
    val popupOpenTimers: MutableMap[String, SetTimeoutHandle] = MutableMap.empty
    var focusedMarkerId: Option[String] = None

    def disableRotation(): Unit = {
      dragRotate.disable()
      keyboard.disable()
      touchZoomRotate.disableRotation()
    }

    def focusLocation(lngLat: LngLat): Unit = {
      unfocusLocation()
      val marker = new Marker()
        .setLngLat(lngLat)
        .addTo(this)
      marker.addClassName(FocusedLocationMarkerClassName)
      marker.getElement().addEventListener(
        "click",
        (e: dom.MouseEvent) => {
          e.stopPropagation()
          if (focusedLocationMarker.contains(marker)) onFocusedLocationClick.foreach(_())
        }
      )
      focusedLocationMarker = Some(marker)
    }

    def unfocusLocation(): Unit = {
      val previous = focusedLocationMarker
      focusedLocationMarker = None
      previous.foreach(_.remove())
    }

    def focusOrUnfocusLocation(lngLat: Option[LngLat]): Unit =
      lngLat match {
        case Some(lngLat) => focusLocation(lngLat)
        case None         => unfocusLocation()
      }

    def putMarker(markerDef: MarkerDef): Unit = {
      removeMarker(markerDef.id)
      val marker = markerDef.createMarker(this, onMarkerClick)
      markers.put(markerDef.id, marker)
    }

    def clearMarkers(): Unit = {
      clearAllPopupOpenTimers()
      closeAllPopups()
      markers.values.foreach(_.remove())
      markers.clear()
    }

    def removeMarker(id: String): Unit =
      cancelPopupOpen(id)
      closePopup(id)
      markers.remove(id).foreach(_.remove())

    def focusMarker(id: String): Unit = {
      unfocusMarker()
      markers.get(id).foreach { marker =>
        marker.addClassName(FocusedMarkerClassName)
        focusedMarkerId = Some(id)
      }
    }

    def unfocusMarker(): Unit = {
      focusedMarkerId.foreach(
        markers.get(_).foreach(_.removeClassName(FocusedMarkerClassName))
      )
      focusedMarkerId = None
    }

    def focusOrUnfocusMarker(id: Option[String]): Unit =
      id match {
        case Some(id) => focusMarker(id)
        case None     => unfocusMarker()
      }

    def addOrRemoveMarkers(markerDefs: Iterable[MarkerDef]): Unit = {
      val defMap = markerDefs.map(d => d.id -> d).toMap

      // Add
      val toAdd = defMap.keySet.diff(markers.keySet)
      toAdd.flatMap(defMap.get).foreach(putMarker)

      // Remove
      val toRemove = markers.keySet.diff(defMap.keySet)
      toRemove.foreach(removeMarker)
    }

    def refreshMarkers(markerDefs: Iterable[MarkerDef]): Unit = {
      clearMarkers()
      markerDefs.foreach(putMarker)
    }

    def openPopup(id: String, popup: Popup): Unit = {
      closePopup(id)
      openPopups.put(id, popup)
    }

    def schedulePopupOpen(id: String, popup: Popup)(open: => Unit): Unit = {
      cancelPopupOpen(id)
      popupOpenTimers.put(
        id,
        setTimeout(PopupOpenDelayMs) {
          popupOpenTimers.remove(id)
          openPopup(id, popup)
          open
        }
      )
    }

    def cancelPopupOpen(id: String): Unit =
      popupOpenTimers.remove(id).foreach(clearTimeout)

    def clearAllPopupOpenTimers(): Unit = {
      popupOpenTimers.values.foreach(clearTimeout)
      popupOpenTimers.clear()
    }

    def closePopup(id: String): Unit =
      openPopups.remove(id).foreach(_.remove())

    def closeAllPopups(): Unit = {
      openPopups.values.foreach(_.remove())
      openPopups.clear()
    }
  }

  case class MarkerDef(
      id: String,
      lngLat: (Double, Double),
      markerElement: dom.Element,
      popupHtml: Option[String]
  ) {
    def createMarker(
        map: ExtendedMap,
        onClick: Option[String => Unit] = None
    ): Marker = {
      val jsLngLat = js.Tuple2.fromScalaTuple2(lngLat)

      // Create a fresh root element that holds the event listeners,
      // which will be registered below.
      val markerRootElement =
        createElement("div").asInstanceOf[dom.HTMLDivElement]
      markerRootElement.setAttribute("class", "marker-root")
      markerRootElement.append(markerElement)

      val marker = new Marker(new MarkerOptions() {
        override val element = markerRootElement
      }).setLngLat(jsLngLat).addTo(map)

      marker.getElement().addEventListener(
        "click",
        (e: dom.MouseEvent) => {
          e.stopPropagation()
          if (map.markers.get(id).contains(marker)) onClick.foreach(_(id))
        }
      )

      popupHtml.foreach { html =>
        val popup = new Popup(new PopupOptions() {
          override val closeButton = false
          override val closeOnClick = false
        })
        marker.getElement().addEventListener(
          "mouseenter",
          (_: dom.MouseEvent) => {
            if (map.markers.get(id).contains(marker)) map.schedulePopupOpen(id, popup) {
              popup.setLngLat(jsLngLat).setHTML(html).addTo(map)
            }
          }
        )
        marker.getElement().addEventListener(
          "mouseleave",
          (_: dom.MouseEvent) => {
            if (map.markers.get(id).contains(marker)) {
              map.cancelPopupOpen(id)
              map.closePopup(id)
            }
          }
        )
      }

      marker
    }
  }
}
