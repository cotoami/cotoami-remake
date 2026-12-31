package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import Controller.*
import html.*

class PartsSpec extends AnyFunSuite {
  private val field = Part.input()

  test("nearest scope across groups, siblings, moves, nested widgets and roots") {
    Environment { (root, host) =>
      var scopes = Map.empty[String,Parts]
      val kind = Kind[String,Unit] { (_, parts, _) =>
        new Instance[String] {
          def mount(id: String) = {
            scopes += id -> parts
            assert(parts(field).get.value == id)
          }
          def update(id: String) = assert(scopes(id) eq parts)
          def dispose() = assert(parts(field).isDefined)
        }
      }
      def widget(id: String, child: VNode = VNode.Empty, version: String = "1") =
        div(key := id, kind.bind(id)(_ => ()))(
          group()(input(key := version,field.bind,value := id)),child)
      val aside = dom.document.createElement("aside")
      dom.document.body.appendChild(aside)
      val other = Root(aside)
      try {
        other.render(widget("x"))
        root.render(div()(widget("a",widget("c")),widget("b")))
        val old = scopes("a")(field).get
        val nested = scopes("c")
        root.render(div()(widget("b"),widget("a",widget("c"))))
        assert(scopes("a")(field).get eq old)
        root.render(div()(widget("a",version="2")))
        assert(nested(field).isEmpty && scopes("b")(field).isEmpty)
        assert(scopes("a")(field).get ne old)
        root.unmount()
        assert(scopes("a")(field).isEmpty && scopes("x")(field).get.value == "x")
        assert(host.textContent == "")
      } finally other.unmount()
    }
  }

  test("wrong tags and duplicate part names fail before mount") {
    for (bad <- Seq(span(field.bind)(),group()(input(field.bind),input(field.bind)))) {
      Environment { (r, _) =>
        val reject = Kind[Unit,Unit]((_,_,_) => fail("unexpected mount"))
        intercept[IllegalArgumentException](r.render(div(reject.bind(())(_ => ()))(bad)))
      }
    }
  }
}
