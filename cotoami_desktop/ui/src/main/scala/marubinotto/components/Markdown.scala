package marubinotto.components

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

import marubinotto.react._
import marubinotto.react.ReactNode

object Markdown extends ExternalComponent {
  val Pre = React.component[js.Dynamic] { props =>
    val code = props.node.children.asInstanceOf[js.Array[js.Dynamic]].headOption
    code.filter { node =>
      node.tagName.asInstanceOf[String] == "code" && node.properties.className
        .asInstanceOf[js.UndefOr[js.Array[String]]].exists(
          _.contains("language-mermaid")
        )
    } match {
      case Some(node) =>
        val source = node.children.asInstanceOf[js.Array[js.Dynamic]]
          .map(_.value.asInstanceOf[String]).mkString.stripSuffix("\n")
        MermaidDiagram(source)
      case None =>
        val attrs = js.Object.assign(
          js.Dynamic.literal(),
          props.asInstanceOf[js.Object]
        ).asInstanceOf[js.Dictionary[js.Any]]
        attrs.remove("node")
        React.createElement("pre", attrs)
    }
  }

  case class Props(
      remarkPlugins: Seq[js.Object | js.Tuple2[js.Object, js.Object]],
      rehypePlugins: Seq[js.Object | js.Tuple2[js.Object, js.Object]],
      components: js.UndefOr[js.Object] = js.undefined
  ) derives PropsEncoder

  def apply(
      remarkPlugins: Seq[js.Object | js.Tuple2[js.Object, js.Object]],
      rehypePlugins: Seq[js.Object | js.Tuple2[js.Object, js.Object]],
      components: js.UndefOr[js.Object] = js.undefined
  )(children: ReactNode*) =
    super.apply(Props(remarkPlugins, rehypePlugins, components))(children*)

  override val component = ReactMarkdown
}

@js.native
@JSImport("react-markdown", JSImport.Default)
object ReactMarkdown extends js.Object
