package marubinotto.components

import marubinotto.react.*
import marubinotto.react.html.*
import org.scalatest.funsuite.AnyFunSuite
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport

@js.native
@JSImport("react-dom/server", "renderToStaticMarkup")
private object RenderInterop extends js.Function1[js.Any, String] {
  def apply(node: js.Any): String = js.native
}
class ReactInteropSpec extends AnyFunSuite {
  private def markup(node: ReactNode): String = RenderInterop(
    ReactNode.toJs(node)
  )
  test(
    "zoomable images preserve the original image and open the dialog on demand"
  ) {
    val rendered = markup(
      ImageViewer.zoomable("blob:photo", "Photo", "media-image")
    )
    assert(rendered.contains("""aria-haspopup="dialog""""))
    assert(rendered.contains("""class="media-image""""))
    assert(rendered.contains("""src="blob:photo""""))
    assert(rendered.contains("""alt="Photo""""))
    assert(!rendered.contains("<dialog"))
  }

  test("Mermaid rejects configuration overrides and oversized sources") {
    import marubinotto.libs.mermaid.MermaidRenderer.validate
    validate("flowchart LR\nA --- B")
    Seq(
      "  ---\nconfig: {}\n---\nflowchart LR",
      "flowchart LR\n%%{init: {}}%%",
      "x" * 50001
    ).foreach(source => intercept[IllegalArgumentException](validate(source)))
  }

  test("Flipper preserves keyed children without extra wrappers") {
    val rendered = markup(
      Flipper("div", "flip-test", "first")(
        Flipped("one", "one")(div("content"))
      )
    )
    assert(rendered.contains("data-flip-id=\"one\""))
    assert(rendered.contains("content"))
  }
  test("image picker renders a labeled single file input") {
    val rendered = markup(
      cotoami.subparts.InputFile(
        "Drop image",
        _ => ()
      )
    )
    assert(rendered.contains("type=\"file\""))
    assert(rendered.contains("accept=\"image/*\""))
    assert(rendered.contains("Drop image"))
    assert(rendered.contains("<label"))
    assert(!rendered.contains("multiple"))
  }

  test("ScrollArea keeps the public id and class on the native viewport") {
    val rendered = markup(
      ScrollArea(
        scrollableElementId = Some("scroll-node"),
        scrollableClassName = Some("custom"),
        autoHide = false
      )(div("scroll content"))
    )
    assert(rendered.contains("""id="scroll-node" class="scroll-viewport custom" tabindex="0""""))
    assert(rendered.contains("scroll content"))
    assert(rendered.contains("scroll-track vertical"))
    assert(rendered.contains("scroll-track horizontal"))
    assert(!rendered.contains("auto-hide"))
  }
}
