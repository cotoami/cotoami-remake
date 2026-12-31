package marubinotto.examples

import marubinotto.vdom.*
import html.*
import org.scalajs.dom

/** Controllable visibility, drawing and clipboard/file ports for both hosts. */
final class Presentation(q: Driver[String]) {
  private val disclosureKind = Local.Kind[Boolean]()
  def disclosure(opened: Boolean, label: String)(selectRow: () => Unit)(details: => VNode) =
    article(onClick := (_ => selectRow()))(
      disclosureKind(opened,q.local) { (open,set) =>
        val shortcut: Mod = fields => fields.copy(events = fields.events.updated("keydown", e => {
          if (e.asInstanceOf[dom.KeyboardEvent].key == "ArrowRight" && !open) {
            e.preventDefault()
            e.stopPropagation()
            set(_ => true)
          }
        }))
        div()(
          button(attr("aria-expanded") := open.toString,shortcut,
            onClick := (e => { e.stopPropagation(); set(!_) }))(
            span()(label),span(attr("aria-hidden") := "true")(if (open) "-" else "+")),
          Option.when(open)(details))
      })

  type Result = Either[String,String]
  type Request = (String,Boolean)
  final class Job(val request: Request) {
    var listeners = Vector.empty[Result => Unit]
    def complete(r: Result): Unit = {
      if (pending.get(request).contains(this)) pending.remove(request)
      listeners.foreach(_(r))
    }
  }
  private val pending = scala.collection.mutable.Map.empty[Request,Job]
  var jobs = Vector.empty[Job]
  var visible = Vector.empty[() => Unit]
  var active = 0
  private val visibility = Controller.Kind[Unit,Unit] { (_,_,send) =>
    new Controller.Instance[Unit] {
      def mount(u: Unit) = { active += 1; visible :+= (() => send(())) }
      def update(u: Unit) = ()
      def dispose() = active -= 1
    }
  }
  private val drawing = Controller.Kind[Request,Result] { (_,_,send) =>
    new Controller.Instance[Request] {
      def mount(r: Request): Unit = {
        val job = pending.getOrElseUpdate(r, {
          val job = new Job(r)
          jobs :+= job
          job
        })
        job.listeners :+= send
      }
      def update(r: Request) = ()
      def dispose() = ()
    }
  }
  private case class Choices(visible: Boolean = false, code: Boolean = false,
      expanded: Boolean = false, attempt: Int = 0)
  private val choices = Local.Kind[Choices]()
  private val result = Local.Kind[Option[Result]]()

  def diagram(source: String, dark: Boolean, feedback: String = ""): VNode =
    choices(Choices(),q.local) { (ui,set) =>
      def action(id: String)(run: => Unit) =
        button(className := id,onClick := (e => { e.stopPropagation(); run }))(id)
      div(attr("data-diagram") := source)(
        if (!ui.visible) span(visibility.bind(())(_ => set(_.copy(visible=true))))("waiting")
        else group()(
          action("source")(set(s => s.copy(code = !s.code))),
          action("expand")(set(s => s.copy(expanded = !s.expanded))),
          action("copy")(q.dispatch("copy "+source)),
          action("save")(q.dispatch("save "+source)),
          span(attr("role") := "status")(feedback),
          result(None,q.local,Some(s"$dark/${ui.attempt}/$source")) { (answer,submit) =>
            div(drawing.bind(source -> dark)(r => submit(_ => Some(r))))(
              if (ui.code) span()(source)
              else answer match {
                case None => span()("loading")
                case Some(Left(error)) => div()(error,action("retry")(set(s =>
                  s.copy(attempt = s.attempt + 1))))
                case Some(Right(image)) => span()(image)
              })
          }),
        Option.when(ui.expanded)(div(className := "expanded")(source)))
    }
}
