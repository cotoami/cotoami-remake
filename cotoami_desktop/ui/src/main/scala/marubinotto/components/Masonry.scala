package marubinotto.components

import scala.scalajs.js
import org.scalajs.dom
import org.scalajs.dom.html

import marubinotto.react._
import marubinotto.react.ReactNode
import marubinotto.react.Hooks._
import marubinotto.react.html._

object Masonry {
  case class RenderProps(
      index: Int,
      width: Double,
      data: scala.Any
  )

  case class Props(
      items: js.Array[scala.Any],
      itemKey: js.Function2[js.Any, Int, String] = (_, index) =>
        index.toString(),
      render: RenderProps => ReactNode,
      columnWidth: Int = 240,
      columnGutter: Option[Int] = Some(0),
      rowGutter: Option[Int] = None,
      className: Option[String] = None
  )

  def apply(
      items: js.Array[scala.Any],
      itemKey: js.Function2[js.Any, Int, String] = (_, index) =>
        index.toString(),
      render: RenderProps => ReactNode,
      columnWidth: Int = 240,
      columnGutter: Option[Int] = Some(0),
      rowGutter: Option[Int] = None,
      className: Option[String] = None
  ) =
    component(
      Props(
        items,
        itemKey,
        render,
        columnWidth,
        columnGutter,
        rowGutter,
        className
      )
    )

  private case class ItemLayout(
      top: Double,
      left: Double,
      height: Double
  )

  private case class LayoutState(
      columnCount: Int,
      itemWidth: Double,
      height: Double,
      items: Vector[ItemLayout],
      ready: Boolean
  )

  private val EmptyLayout =
    LayoutState(1, 0, 0, Vector.empty, ready = false)

  private val measure = new marubinotto.vdom.Controller.Kind[Int, Unit]((root, _, _) =>
    new marubinotto.vdom.Controller.Instance[Int] {
      private var width = 0
      private var items = Vector.empty[dom.HTMLElement]
      private var disposed = false
      private val observer = new dom.ResizeObserver((_, _) => layout())
      private def layout(): Unit = if (!disposed && root.clientWidth > 0) {
        val available = root.clientWidth.toDouble
        val itemWidth = calculateLayout(available, width, 16, 20, Vector.empty).itemWidth
        items.foreach(_.style.width = s"${itemWidth}px")
        val result = calculateLayout(available, width, 16, 20, items.map(_.offsetHeight.toDouble))
        root.style.height = s"${result.height}px"
        items.zip(result.items).foreach { (el, position) =>
          el.style.left = s"${position.left}px"
          el.style.top = s"${position.top}px"
          el.style.opacity = "1"
        }
      }
      def mount(input: Int): Unit = {
        observer.observe(root)
        update(input)
      }
      def update(input: Int): Unit = {
        width = input
        val children = root.querySelectorAll(":scope > .masonry-item")
        val next = Vector.tabulate(children.length)(i => children(i).asInstanceOf[dom.HTMLElement])
        items.diff(next).foreach(observer.unobserve)
        next.diff(items).foreach(observer.observe)
        items = next
        layout()
      }
      def dispose(): Unit = {
        disposed = true
        observer.disconnect()
        items = Vector.empty
      }
    })

  def view(width: Int, items: Seq[(String, marubinotto.vdom.VNode)]): marubinotto.vdom.VNode = {
    import marubinotto.vdom.html as v
    v.div(v.className := "masonry", v.style("position") := "relative", v.style("width") := "100%",
      measure.bind(width)(_ => ()))(
      items.zipWithIndex.map { case ((key, child), index) =>
        v.div(v.key := key, v.className := "masonry-item", v.attr("data-index") := index.toString,
          v.style("position") := "absolute")(child)
      })
  }

  lazy val component = FunctionalComponent[Props] { props =>
    val rootRef = useDomRef[html.Div]()
    val (containerWidth, setContainerWidth) = useState(0.0)
    val (measurementVersion, setMeasurementVersion) = useState(0)
    val (layout, setLayout) = useState(EmptyLayout)

    val keysSignature =
      props.items.zipWithIndex
        .map((item, index) => props.itemKey(item.asInstanceOf[js.Any], index))
        .mkString("|")

    useEffect(
      () => {
        val root = rootRef.value.orNull
        if (root == null) () => ()
        else {
          val updateWidth = () => {
            val width = root.clientWidth.toDouble
            setContainerWidth.update(current =>
              if ((current - width).abs < 0.5) current else width
            )
          }

          updateWidth()

          val observer = new dom.ResizeObserver((_, _) => updateWidth())
          observer.observe(root)
          () => observer.disconnect()
        }
      },
      Seq.empty
    )

    useEffect(
      () => {
        val root = rootRef.value.orNull
        if (root == null) () => ()
        else {
          val refreshLayout = () =>
            setMeasurementVersion.update(current => current + 1)

          refreshLayout()

          val observer = new dom.ResizeObserver((_, _) => refreshLayout())
          root.querySelectorAll(".masonry-item")
            .foreach(observer.observe)

          () => observer.disconnect()
        }
      },
      Seq(
        props.items.length,
        containerWidth,
        props.columnWidth,
        props.columnGutter.getOrElse(0),
        props.rowGutter.getOrElse(0),
        keysSignature
      )
    )

    useEffect(
      () => {
        val root = rootRef.value.orNull
        if (root == null || containerWidth <= 0) ()
        else {
          val heights = Array.fill(props.items.length)(0.0)
          root.querySelectorAll(".masonry-item")
            .foreach(node => {
              val element = node.asInstanceOf[html.Div]
              Option(element.getAttribute("data-index"))
                .flatMap(_.toIntOption)
                .foreach(index => {
                  if (index >= 0 && index < heights.length)
                    heights(index) = element.offsetHeight.toDouble
                })
            })

          setLayout(
            calculateLayout(
              containerWidth = containerWidth,
              preferredColumnWidth = props.columnWidth.toDouble,
              columnGutter = props.columnGutter.getOrElse(0).toDouble,
              rowGutter = props.rowGutter.getOrElse(0).toDouble,
              itemHeights = heights.toVector
            )
          )
        }
      },
      Seq(
        containerWidth,
        measurementVersion,
        props.items.length,
        props.columnWidth,
        props.columnGutter.getOrElse(0),
        props.rowGutter.getOrElse(0),
        keysSignature
      )
    )

    val itemWidth =
      if (layout.itemWidth > 0) layout.itemWidth
      else containerWidth.max(0)

    div(
      className := s"masonry ${props.className.getOrElse("")}".trim,
      ref := rootRef,
      style := js.Dynamic.literal(
        position = "relative",
        width = "100%",
        height = s"${layout.height}px"
      )
    )(
      props.items.zipWithIndex.map { case (item, index) =>
        val itemLayout =
          layout.items.lift(index).getOrElse(ItemLayout(0, 0, 0))
        div(
          key := props.itemKey(item.asInstanceOf[js.Any], index),
          className := "masonry-item",
          data - "index" := index.toString,
          style := js.Dynamic.literal(
            position = "absolute",
            width = s"${itemWidth}px",
            top = s"${itemLayout.top}px",
            left = s"${itemLayout.left}px",
            opacity = if (layout.ready) 1 else 0
          )
        )(
          props.render(RenderProps(index, itemWidth, item))
        )
      }.toSeq*
    )
  }

  private def calculateLayout(
      containerWidth: Double,
      preferredColumnWidth: Double,
      columnGutter: Double,
      rowGutter: Double,
      itemHeights: Vector[Double]
  ): LayoutState = {
    val safeColumnWidth = preferredColumnWidth.max(1)
    val columnCount =
      (((containerWidth + columnGutter) / (safeColumnWidth + columnGutter)).floor
        .toInt)
        .max(1)
    val computedItemWidth =
      ((containerWidth - ((columnCount - 1) * columnGutter)) / columnCount)
        .max(0)

    val columnHeights = Array.fill(columnCount)(0.0)
    val itemLayouts = itemHeights.map { height =>
      val columnIndex = shortestColumnIndex(columnHeights)
      val top = columnHeights(columnIndex)
      val left = columnIndex * (computedItemWidth + columnGutter)
      columnHeights(columnIndex) += height + rowGutter
      ItemLayout(top, left, height)
    }

    val totalHeight =
      if (itemLayouts.isEmpty) 0.0
      else columnHeights.max - rowGutter

    LayoutState(
      columnCount = columnCount,
      itemWidth = computedItemWidth,
      height = totalHeight.max(0),
      items = itemLayouts,
      ready = itemLayouts.length == itemHeights.length
    )
  }

  private def shortestColumnIndex(columnHeights: Array[Double]): Int =
    columnHeights.indices.minBy(columnHeights)
}
