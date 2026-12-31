package marubinotto.examples

import marubinotto.vdom.*
import html.*
import org.scalajs.dom
import scala.scalajs.js

/** Only browser ports cross this boundary. Use the same tree under both hosts. */
object InteractionProbe {
  type Input = js.Dynamic
  type Paint = (VNode, String) => Unit
  private val local = Local.Kind[Boolean]()
  private val queue = Driver[String](_ => sys.error("unexpected application delivery"))
  private val port = Controller.Kind[Input, String] { (el, _, emit) =>
    new Controller.Instance[Input] {
      private var browser: js.Dynamic = js.undefined.asInstanceOf[js.Dynamic]
      def mount(p: Input): Unit = {
        browser = p.create(el, emit: js.Function1[String, Unit])
        update(p)
      }
      def update(p: Input): Unit = { browser.update(p); () }
      def dispose(): Unit = { browser.dispose(); () }
    }
  }

  private def view(p: Input): VNode = {
    val bind = port.bind(p)(s => { p.receive(s); () })
    val id = p.id.asInstanceOf[String]
    val identity = Seq(key := id, attr("id") := id)
    def expandable = local(false, queue.local) { (open, submit) =>
      button(onClick := (_ => submit(!_)), style("height") := (if (open) "65px" else "25px"))("local")
    }
    p.kind.asInstanceOf[String] match {
      case "ordinary" => div(identity*)(input(value := "abcd"), textarea(value := "abcd")())
      case "search" => div((identity :+ bind)*)(
        input(key := p.anchor.asInstanceOf[String], attr("aria-label") := id,
          attr("role") := "combobox", attr("aria-controls") := s"$id-list"),
        div(key := p.list.asInstanceOf[String], attr("id") := s"$id-list",
          attr("role") := "listbox", attr("popover") := "manual")())
      case "editor" => div((identity :+ bind)*)(
        textarea(attr("aria-label") := id)(), div(className := "highlight")(),
        div(className := "numbers")(), div(className := "measure")())
      case "map" => div(identity*)(span()(id),
        div(key := p.hostKey.asInstanceOf[String], MapSession.bind(p))())
      case "local" => div(identity*)(expandable)
      case _ =>
        val items = p.items.asInstanceOf[js.Array[String]].toVector.map { name =>
          val color = Option.when(p.color.asInstanceOf[Boolean])(style("color") := "red")
          val mods = Seq(key := name, attr("data-item") := name.take(1)) ++ color
          div(mods*)(
            if (name == "b") expandable
            else if (name == "i") Tag("img")()()
            else if (name == "f") input()
            else span()(name, p.content.asInstanceOf[String]))
        }
        div((identity ++ Option.when(!p.bare.asInstanceOf[Boolean])(bind))*)(items)
    }
  }

  def run(paint: Paint, hide: () => Unit, close: () => Unit): Unit = {
    val render: js.Function2[js.Array[Input], String, Unit] = (inputs, k) =>
      paint(article()(inputs.toVector.map(view)), k)
    val transform: js.Function5[String,Int,Int,Boolean,Boolean,js.Object] =
      (text,a,b,enter,outdent) => {
        val next = Editing.Selection(text,a,b).transform(enter,outdent)
        js.Dynamic.literal(text=next.text,from=next.start,to=next.end)
      }
    js.Dynamic.global.runInteractions(render, hide: js.Function0[Unit],
      close: js.Function0[Unit], (() => queue.drain()): js.Function0[Unit], transform)
    ()
  }

  def main(args: Array[String]): Unit = {
    val host = dom.document.createElement("main")
    dom.document.body.appendChild(host)
    val root = Root(host)
    var last = ""
    run((v, k) => {
      if (k != last) root.render(VNode.Empty)
      last = k
      root.render(v)
    }, () => root.render(VNode.Empty), () => root.unmount())
  }
}
