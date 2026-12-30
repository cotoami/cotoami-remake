package marubinotto.libs.unified

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import marubinotto.libs.lowlight

object MarkdownParser {
  @js.native
  @JSImport("remark-rehype", JSImport.Default)
  private object RemarkRehype extends js.Object

  @js.native
  trait Node extends js.Object {
    val `type`: String = js.native
    val value: String = js.native
    val tagName: String = js.native
    val children: js.Array[Node] = js.native
    val properties: Properties = js.native
  }

  @js.native
  trait Properties extends js.Object {
    val className: js.UndefOr[js.Array[String]] = js.native
    val href: String = js.native
    val target: js.UndefOr[String] = js.native
    val rel: js.UndefOr[js.Array[String]] = js.native
    val title: js.UndefOr[String] = js.native
    val src: String = js.native
    val alt: String = js.native
    val start: js.UndefOr[Int] = js.native
    val checked: Boolean = js.native
    val align: js.UndefOr[String] = js.native
    val id: js.UndefOr[String] = js.native
    val dataFootnotes: js.UndefOr[Boolean] = js.native
  }

  private lazy val processor = Remark.remark()
    .use(remarkPlugins.Breaks)
    .use(remarkPlugins.RemarkGfm)
    // Retain raw nodes so the view can display their source as literal text.
    .use(RemarkRehype, js.Dynamic.literal(allowDangerousHtml = true))
    .use(rehypePlugins.ExternalLinks, js.Dynamic.literal(target = "_blank"))
    .use(
      rehypePlugins.Highlight,
      js.Dynamic.literal(
        languages = lowlight.all,
        detect = false,
        plainText = js.Array("mermaid")
      )
    )

  def parse(source: String): Node =
    processor.runSync(processor.parse(source)).asInstanceOf[Node]

  // Match react-markdown 9's defaultUrlTransform for both links and images.
  private val allowedScheme = "(?i)https?|ircs?|mailto|xmpp".r

  def safeUrl(value: String): String = {
    val delimiter = value.indexWhere(c => c == ':' || c == '/' || c == '?' || c == '#')
    if (delimiter < 0 || value(delimiter) != ':' ||
        allowedScheme.matches(value.substring(0, delimiter))) value
    else ""
  }
}
