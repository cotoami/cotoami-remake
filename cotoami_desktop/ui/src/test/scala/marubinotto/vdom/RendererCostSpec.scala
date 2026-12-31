package marubinotto.vdom

import org.scalajs.dom
import org.scalatest.funsuite.AnyFunSuite
import html.*

class RendererCostSpec extends AnyFunSuite {
  test("ordered snapshots survive reuse, nesting, failures and rerender across roots") {
    Environment { (root, host) =>
      val names = Vector("", "01", "1", "猫", "__proto__", "constructor", "toString")
      val mods = names.map(name => attr(name) := name)
      val held = div(mods*)().asInstanceOf[VNode.Element].fields
      assert(held.attrs == names.map(s => s -> s).toMap)
      var snapshot = VNode.Fields()
      val observe: Mod = f => {
        snapshot = f
        div(mods*)("nested")
        f
      }
      var received = 0
      val common = className := "first"
      val old = button(common, disabled := true, observe, disabled := false,
        className := "", style("color") := "red", style("color") := "blue",
        onClick := (_ => received = -1), onClick := (_ => received += 1))()
      assert(snapshot.attrs == Map("class" -> "first", "disabled" -> ""))
      val part = Controller.Part.div()
      intercept[IllegalArgumentException](div(common, part.bind, part.bind)())
      val binding = Controller.Kind[Int,Unit]((_,_,_) => sys.error("unexpected")).bind(1)(_ => ())
      intercept[IllegalArgumentException](div(binding, binding)())
      intercept[RuntimeException](div(common, _ => sys.error("abort"))())
      val next = button(common, className := "last")()
      val other = Root(dom.document.createElement("aside"))
      try {
        other.render(old)
        root.render(old)
        val el = host.firstChild.asInstanceOf[dom.html.Button]
        el.click()
        root.render(next)
        el.click()
        assert(received == 1 && el.className == "last" && el.style.color == "")
        root.render(old)
        el.click()
        assert(received == 2 && el.hasAttribute("class") && el.className == "")
        assert(!el.disabled && el.style.color == "blue")
        assert(snapshot.attrs("class") == "first")
      } finally other.unmount()
    }
  }

  test("mixed ranges follow an independent key and original position model") {
    Environment { (root, host) =>
      var offers = Vector.empty[(Int,String)]
      var live = Vector.empty[String]
      val controller = Controller.Kind[String,Unit] { (_,_,_) =>
        new Controller.Instance[String] {
          def mount(id: String) = live :+= ("+" + id)
          def update(id: String) = live :+= ("=" + id)
          def dispose() = live :+= "-"
        }
      }
      var previous = Map.empty[String,dom.Element]
      val sequences = Vector("a", "ab", "abc", "cab", "bac", "b_c", "b_ca",
        "_bca", "_b", "_", "", "a", "a_", "a__", "a_", "a", "xa", "ax")
      for ((s,step) <- sequences.zipWithIndex) {
        val ids = s.zipWithIndex.map((c,i) => if (c == '_') s"@$i" else c.toString).toVector
        live = Vector.empty
        root.render(div()(ids.map { id =>
          group(Option.unless(id.startsWith("@"))(id))(
            button(controller.bind(id)(_ => ()), onClick := (_ => offers :+= (step,id)))(id),
            if (step % 2 == 0) group()("!", None) else VNode.Empty)
        }))
        val buttons = host.querySelectorAll("button")
        assert(buttons.length == ids.size)
        assert(host.textContent == ids.map(_ + (if (step % 2 == 0) "!" else "")).mkString)
        assert(live == Vector.fill(previous.keySet.diff(ids.toSet).size)("-") ++
          ids.map(id => (if (previous.contains(id)) "=" else "+") + id))
        offers = Vector.empty
        previous = ids.zipWithIndex.map { (id,i) =>
          val el = buttons(i).asInstanceOf[dom.html.Button]
          previous.get(id).foreach(old => assert(old eq el))
          el.click()
          id -> el
        }.toMap
        assert(offers == ids.map(id => (step,id)))
      }
    }
  }
}
