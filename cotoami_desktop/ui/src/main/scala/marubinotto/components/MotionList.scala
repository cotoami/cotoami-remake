package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import marubinotto.react.{React, ReactNode}
import marubinotto.vdom.{Controller, Root, VNode, html as v}

/** React owns the viewport and empty host. One Root owns all posts inside. */
object MotionList {
  private val motion = new Controller.Kind[Vector[String], Unit]((list, _, _) =>
    new Controller.Instance[Vector[String]] with Controller.LayoutReader {
      private val animator = new ListAnimator
      private var order = Vector.empty[String]
      private var snapshot = Option.empty[(dom.Element, ListAnimator.Layout)]
      private def viewport = Option(list.closest(".scroll-viewport"))
        .filter(_ => list.ownerDocument.contains(list))

      def mount(input: Vector[String]): Unit = order = input
      def beforePatch(): Unit =
        snapshot = viewport.map(port => port -> animator.measure(list, Some(port)))
      def update(input: Vector[String]): Unit = {
        if (input != order) snapshot match {
          case Some((port, layout)) if viewport.contains(port) =>
            animator.play(list, MotionList.layout(layout, order, input), Some(port))
          case _ => animator.cancel()
        }
        snapshot = None
        order = input
      }
      def dispose(): Unit = {
        snapshot = None
        animator.cancel()
      }
    })

  private[components] def layout(before: ListAnimator.Layout, previous: Vector[String],
      next: Vector[String]): ListAnimator.Layout =
    // A pending prefix has order keys but no FLIP targets. The saved
    // row can arrive before that prefix disappears. Place the leading
    // row immediately in its slot in either delivery order.
    (previous.headOption, next.headOption) match {
      case (Some(pending), Some(first)) if !before.contains(pending) &&
          previous.find(before.contains).contains(first) =>
        before - first
      case _ => before
    }

  def posts(tree: VNode, order: Vector[String]): VNode =
    v.div(v.className := "posts motion-list", motion.bind(order)(_ => ()))(tree)

  def section(css: String, tree: VNode, order: Vector[String]): VNode =
    v.section(v.className := css, motion.bind(order)(_ => ()))(tree)

  def apply(tree: VNode, order: Vector[String], key: String = "posts",
      sectionClass: Option[String] = None): ReactNode =
    React.createElement(
      js.constructorOf[MotionHost].asInstanceOf[js.Object],
      js.Dynamic.literal(key = key, sectionClass = sectionClass.asInstanceOf[js.Any], tree = tree.asInstanceOf[js.Any],
        order = order.asInstanceOf[js.Any])
    )
}

private trait MotionProps extends js.Object {
  val sectionClass: Option[String]
  val tree: VNode
  val order: Vector[String]
}

@js.native
@JSImport("react", "Component")
private class MotionComponent(@scala.annotation.unused initial: MotionProps)
    extends js.Object {
  val props: MotionProps = js.native
}

private class MotionHost(initial: MotionProps) extends MotionComponent(initial) {
  private val ref = js.Dynamic.literal(current = null)
  private val animator = new ListAnimator
  private var root: Root = scala.compiletime.uninitialized
  private def list = ref.current.asInstanceOf[dom.Element]
  private def viewport = Option(list.closest(".scroll-viewport"))
    .filter(_ => list.ownerDocument.contains(list))

  def render(): js.Any = ReactNode.toJs(
    React.createElement(if (props.sectionClass.isDefined) "section" else "div",
      js.Dynamic.literal(className = props.sectionClass.getOrElse("posts motion-list"), ref = ref))
  )

  def componentDidMount(): Unit = {
    root = new Root(list)
    root.render(props.tree)
  }

  // Read before React changes preceding siblings, in viewport coordinates.
  def getSnapshotBeforeUpdate(previous: MotionProps): Option[(dom.Element, ListAnimator.Layout)] =
    if (previous.order == props.order) None
    else viewport.map(v => v -> animator.measure(list, Some(v)))

  def componentDidUpdate(
      previous: MotionProps,
      @scala.annotation.unused state: js.Any,
      snapshot: Option[(dom.Element, ListAnimator.Layout)]
  ): Unit = {
    // Timeline local work commits directly through Root.step. Reusing the
    // same immutable tree does not require replaying the parent commit.
    if (previous.tree ne props.tree) root.render(props.tree)
    if (previous.order != props.order) snapshot match {
      case Some((v, before)) if viewport.contains(v) =>
        val layout = MotionList.layout(before, previous.order, props.order)
        animator.play(list, layout, Some(v))
      case _ => animator.cancel()
    }
  }

  def componentWillUnmount(): Unit = {
    try animator.cancel()
    finally if (root != null) root.close()
  }
}
