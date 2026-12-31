package marubinotto.examples

import marubinotto.vdom.Controller.*
import marubinotto.vdom.html.*
import org.scalajs.dom

object Widgets {
  def messages(text: String, request: Int) =
    div(style("height") := "60px", style("overflow") := "auto")(
      div(style("min-height") := "200px")(text),
      div(key := "bottom", bottom.bind(request)(_ => ()))())

  private val bottom = Kind[Int,Unit] { (marker, _, _) =>
    new Instance[Int] {
      private var last = Option.empty[Int]
      def mount(id: Int) = update(id)
      def update(id: Int): Unit = if (!last.contains(id)) {
        marker.scrollIntoView(false)
        last = Some(id)
      }
      def dispose() = ()
    }
  }
}
