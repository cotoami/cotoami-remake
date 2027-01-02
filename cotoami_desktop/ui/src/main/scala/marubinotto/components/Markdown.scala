package marubinotto.components

import scala.scalajs.js
import marubinotto.libs.tauri
import marubinotto.libs.unified.MarkdownParser
import MarkdownParser.{Node, safeUrl}
import marubinotto.react.*

object Markdown {
  private case class Props(source: String, dark: Boolean, openUrl: String => Unit)

  def apply(source: String, dark: Boolean, openUrl: String => Unit): ReactNode =
    component(Props(source, dark, openUrl))

  // Defer parsing until the content is actually mounted, including folded Cotos.
  private lazy val component = FunctionalComponent[Props] { props =>
    if (marubinotto.RenderMetricsBuild.installed) marubinotto.RenderMetrics.markdown()
    Fragment(children(MarkdownParser.parse(props.source), props)*)
  }

  private[components] val tags = Set(
    "p", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "hr", "br",
    "strong", "em", "del", "a", "img", "ul", "ol", "li", "input",
    "pre", "code", "span", "table", "thead", "tbody", "tr", "th", "td",
    "section", "sup"
  )
  private[components] val tableContainers = Set("table", "thead", "tbody", "tr")

  private def children(parent: Node, props: Props): Seq[ReactNode] = {
    // HAST inserts formatting newlines that are invalid children of table rows.
    val inTable = parent.`type` == "element" && tableContainers(parent.tagName)
    parent.children.iterator.zipWithIndex.collect {
      case (node, index) if !(inTable && node.`type` == "text" && node.value.isBlank) =>
        render(node, index, props)
    }.toVector
  }

  private def render(node: Node, index: Int, props: Props): ReactNode =
    node.`type` match {
      case "text" | "raw" => node.value
      case "element" if tags(node.tagName) =>
        val tag = node.tagName
        val key = s"$tag-$index"
        if (tag == "pre" && node.children.headOption.exists(isMermaid)) {
          val source = node.children.head.children.map(_.value).mkString.stripSuffix("\n")
          MermaidDiagram(source, props.dark, key)
        } else {
          val attrs = attributes(node, props.openUrl)
          attrs("key") = key
          React.createElement(tag, attrs, children(node, props)*)
        }
      case _ => ReactNode.empty
    }

  private def isMermaid(node: Node): Boolean =
    node.`type` == "element" && node.tagName == "code" &&
      node.properties.className.exists(_.contains("language-mermaid"))

  // Only forward properties emitted by the configured Markdown plugins.
  private def attributes(node: Node, openUrl: String => Unit): js.Dictionary[js.Any] = {
    val p = node.properties
    val attrs = js.Dictionary.empty[js.Any]
    p.className.foreach(names => attrs("className") = names.mkString(" "))
    node.tagName match {
      case "a" =>
        val href = safeUrl(p.href)
        attrs("href") = href
        p.title.foreach(attrs("title") = _)
        p.target.foreach(attrs("target") = _)
        p.rel.foreach(values => attrs("rel") = values.mkString(" "))
        attrs("onClick") = linkClick(href, openUrl)
      case "img" =>
        val src = safeUrl(p.src)
        if (src.nonEmpty) attrs("src") = src
        attrs("alt") = p.alt
        p.title.foreach(attrs("title") = _)
      case "input" =>
        attrs("type") = "checkbox"
        attrs("disabled") = true
        attrs("checked") = p.checked
      case "ol" => p.start.foreach(attrs("start") = _)
      case "td" | "th" =>
        p.align.foreach(align => attrs("style") = js.Dynamic.literal(textAlign = align))
      case "h2" | "li" => p.id.foreach(attrs("id") = _)
      case "section" => p.dataFootnotes.foreach(attrs("data-footnotes") = _)
      case _ => ()
    }
    attrs
  }

  private def linkClick(
      href: String,
      openUrl: String => Unit
  ): js.Function1[SyntheticMouseEvent[org.scalajs.dom.Element], Unit] =
    e => {
      if (!e.defaultPrevented && e.button == 0 && !e.metaKey && !e.ctrlKey &&
          !e.shiftKey && !e.altKey && tauri.isSupportedBrowserUrl(href)) {
        e.preventDefault()
        e.stopPropagation()
        openUrl(href)
      }
    }
}
