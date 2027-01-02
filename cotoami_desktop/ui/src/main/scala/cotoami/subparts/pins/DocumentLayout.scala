package cotoami.subparts.pins

import org.scalajs.dom
import org.scalajs.dom.html
import org.scalajs.dom.HTMLElement

import marubinotto.react._
import marubinotto.react.{ReactNode, DomRef}
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.components.ScrollArea

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Ito, Siblings}
import cotoami.subparts.{PartsIto, PartsNode, SectionPins}

object DocumentLayout {
  case class Props(
      pins: Siblings,
      viewportId: String,
      context: Context,
      dispatch: Into[AppMsg] => Unit
  )

  def apply(
      pins: Siblings,
      viewportId: String,
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ) =
    component(Props(pins, viewportId, context, dispatch))

  final val ActiveTocEntryClass = "active"

  private val observe = new marubinotto.vdom.Controller.Kind[String, Unit]((host, _, _) =>
    new marubinotto.vdom.Controller.Instance[String] {
      private lazy val viewport = host.closest(".body").asInstanceOf[HTMLElement]
      private lazy val toc = host.querySelector(".toc").asInstanceOf[HTMLElement]
      private var pins = Vector.empty[dom.Element]
      private var disposed = false
      private val size = new dom.ResizeObserver((_, _) =>
        if (!disposed) toc.style.height = tocHeight(viewport.offsetHeight))
      private lazy val visible = new dom.IntersectionObserver((entries, _) =>
        entries.foreach { entry =>
          if (!disposed && pins.contains(entry.target)) {
            val link = host.ownerDocument.getElementById(s"toc-${entry.target.id}")
            if (link != null && toc.contains(link)) {
              if (entry.intersectionRatio > 0) link.classList.add(ActiveTocEntryClass)
              else link.classList.remove(ActiveTocEntryClass)
            }
          }
        }, new dom.IntersectionObserverInit { root = viewport })
      def mount(input: String): Unit = {
        toc.style.height = tocHeight(viewport.offsetHeight)
        size.observe(viewport)
        update(input)
      }
      def update(input: String): Unit = {
        val children = host.querySelectorAll("section.pin")
        val next = Vector.tabulate(children.length)(i => children(i).asInstanceOf[dom.Element])
        pins.diff(next).foreach(visible.unobserve)
        next.diff(pins).foreach(visible.observe)
        pins = next
      }
      def dispose(): Unit = {
        disposed = true
        size.disconnect()
        if (pins.nonEmpty) visible.disconnect()
        pins = Vector.empty
      }
    })

  private[subparts] def view(items: Siblings, lists: cotoami.subparts.ArticleLists): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    v.section(v.className := "document-layout", observe.bind(items.fingerprint)(_ => ()))(
      v.div(v.className := "pins-with-toc")(
        lists.pinsView(items, false), v.div(v.className := "toc")(ScrollArea.view(lists.tocView(items)))))
  }

  lazy val component = FunctionalComponent[Props] { props =>
    given Context = props.context
    given (Into[AppMsg] => Unit) = props.dispatch

    val rootRef = useDomRef[html.Element]()
    val tocRef = useDomRef[html.Div]()

    useEffect(
      () => {
        // Viewport element
        val viewport =
          dom.document.getElementById(props.viewportId) match {
            case element: HTMLElement => element
            case _ =>
              throw new IllegalArgumentException(
                s"Invalid viewportId: ${props.viewportId}"
              )
          }

        // Initialize the TOC height
        tocRef.value.orNull.style.height = tocHeight(viewport.offsetHeight)

        // Resize the TOC height according to the viewport size
        val resizeObserver = new dom.ResizeObserver((entries, _) => {
          entries.foreach(entry => {
            if (tocRef.value.orNull != null) {
              tocRef.value.orNull.style.height = tocHeight(entry.contentRect.height)
            }
          })
        })
        resizeObserver.observe(viewport)

        // Highlight TOC entries according to the current viewport position
        val intersectionObserver = new dom.IntersectionObserver(
          (entries, _) =>
            entries.foreach(entry => {
              val id = entry.target.getAttribute("id")
              // Directly modify the class of the corresponding TOC entry element
              // for performance reasons.
              dom.document.getElementById(s"toc-${id}") match {
                case element: HTMLElement => {
                  if (entry.intersectionRatio > 0)
                    element.classList.add(ActiveTocEntryClass)
                  else
                    element.classList.remove(ActiveTocEntryClass)
                }
                case _ => ()
              }
            }),
          new dom.IntersectionObserverInit {
            root = viewport
          }
        )
        rootRef.value.orNull.querySelectorAll("section.pin")
          .foreach(intersectionObserver.observe)

        () => {
          resizeObserver.disconnect()
          intersectionObserver.disconnect()
        }
      },
      Seq(props.pins.fingerprint)
    )

    section(className := "document-layout", ref := rootRef)(
      div(className := "pins-with-toc")(
        sectionPinnedCotos(props.pins)(sectionSubCotos),
        divToc(props.pins, tocRef)
      )
    )
  }

  private def tocHeight(viewportHeight: Double): String =
    s"${viewportHeight - 16}px"

  private def elementIdOfTocEntry(pin: Ito): String =
    s"toc-${elementIdOfPin(pin)}"

  private def divToc(
      pins: Siblings,
      tocRef: DomRef[dom.HTMLDivElement]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    div(className := "toc", ref := tocRef)(
      ScrollArea()(
        cotoami.subparts.ArticleLists.current.map(_.toc(pins)).getOrElse {
          PartsIto.sectionSiblings(pins) { case (ito, coto, _) =>
            div(
              id := elementIdOfTocEntry(ito),
              // This className will be modified directly by DocumentView to highlight
              // entries in the current viewport, so it must not be dynamic with the models.
              className := "toc-entry"
            )(
              button(
                className := "default",
                onClick := (_ => dispatch(SectionPins.Msg.ScrollToPin(ito)))
              )(
                if (coto.isCotonoma)
                  span(className := "cotonoma")(
                    context.repo.nodes.get(coto.nodeId)
                      .map(PartsNode.imgNode(_)),
                    coto.nameAsCotonoma
                  )
                else
                  coto.abbreviate
              )
            )
          }
        }
      )
    )
}
