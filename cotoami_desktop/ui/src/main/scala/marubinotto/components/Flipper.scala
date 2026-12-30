package marubinotto.components

import org.scalajs.dom
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import marubinotto.react.{React, ReactNode}

object Flipper {
  def apply(
      element: String,
      className: String,
      flipKey: String
  )(children: ReactNode*) =
    React.createElement(
      js.constructorOf[FlipList].asInstanceOf[js.Object],
      js.Dynamic.literal(
        element = element,
        className = className,
        flipKey = flipKey
      ),
      children*
    )
}

object Flipped {
  @js.native
  @JSImport("react", "cloneElement")
  private object Clone extends js.Function2[js.Any, js.Object, js.Any] {
    def apply(child: js.Any, props: js.Object): js.Any = js.native
  }

  def apply(key: String, flipId: String)(child: ReactNode): ReactNode =
    ReactNode.fromJs(
      Clone(
        ReactNode.toJs(child),
        js.Dynamic.literal("key" -> key, "data-flip-id" -> flipId)
      )
    )
}

private trait ListProps extends js.Object {
  val element: String
  val className: String
  val flipKey: String
  val children: js.Any
}

@js.native
@JSImport("react", "Component")
private class ListComponent(@scala.annotation.unused initial: ListProps)
    extends js.Object {
  val props: ListProps = js.native
}

// React calls getSnapshotBeforeUpdate before mutating any of the list's children.
private class FlipList(initial: ListProps) extends ListComponent(initial) {
  private val ref = js.Dynamic.literal(current = null)
  private val animator = new ListAnimator
  private def list = ref.current.asInstanceOf[dom.Element]

  def render(): js.Any = ReactNode.toJs(
    React.createElement(
      props.element,
      js.Dynamic.literal(className = props.className, ref = ref),
      ReactNode.fromJs(props.children)
    )
  )

  def getSnapshotBeforeUpdate(previous: ListProps): Option[ListAnimator.Layout] =
    Option.when(previous.flipKey != props.flipKey)(animator.measure(list))

  def componentDidUpdate(
      @scala.annotation.unused previous: ListProps,
      @scala.annotation.unused state: js.Any,
      snapshot: Option[ListAnimator.Layout]
  ): Unit = snapshot.foreach(animator.play(list, _))

  def componentWillUnmount(): Unit = animator.cancel()
}
