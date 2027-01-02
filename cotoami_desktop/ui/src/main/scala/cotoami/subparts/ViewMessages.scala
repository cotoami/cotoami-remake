package cotoami.subparts

import org.scalajs.dom.html

import marubinotto.react._
import marubinotto.react.ReactNode
import marubinotto.react.Hooks._
import marubinotto.react.html._

import marubinotto.vdom.html as v
import marubinotto.fui.Cmd
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Into, Msg => AppMsg}
import cotoami.models.SystemMessages

object ViewMessages {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      open: Boolean = false,
      messages: SystemMessages = SystemMessages()
  )

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg = AppMsg.ViewMessagesMsg(this)
  }

  object Msg {
    case object Toggle extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.Toggle =>
        (model.copy(open = !model.open), Cmd.none)
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(model: Model)(using
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    Option.when(model.open) {
      if (PanelBuild.messages)
        PanelNodes.sectionHost(("system-messages", content(model)))
      else section(className := "system-messages")(
        header(className := "tools")(
          button(
            className := "close default",
            onClick := (_ => dispatch(Msg.Toggle.into))
          )(materialSymbol("close"))
        ),
        ContentArea(entries = model.messages.entries)
      )
    }

  private[subparts] def content(model: Model)(using dispatch: Into[AppMsg] => Unit) =
    v.group()(
      v.header(v.className := "tools")(
        v.button(v.className := "close default", v.onClick := (_ => dispatch(Msg.Toggle)))(
          PanelNodes.icon("close"))
      ),
      v.section(v.className := "entries")(ContentArea.view(model.messages.entries))
    )

  object ContentArea {
    case class Props(
        entries: Seq[SystemMessages.Entry]
    )

    def apply(entries: Seq[SystemMessages.Entry]) =
      component(Props(entries))

    // Multiple notifications can share a millisecond. Keep distinct timestamps
    // stable when the bounded queue drops its oldest entry.
    private def keyed(entries: Seq[SystemMessages.Entry]) = {
      val counts = scala.collection.mutable.Map.empty[String, Int]
      entries.map { entry =>
        val time = entry.timestamp.getTime().toString
        val index = counts.getOrElse(time, 0)
        counts(time) = index + 1
        (s"$time-$index", entry)
      }
    }

    def view(entries: Seq[SystemMessages.Entry]) = {
      val rows = keyed(entries).map { (id, entry) =>
        v.section(v.key := id, v.className := s"entry ${entry.category.name}")(
          v.section(v.className := "category")(
            v.span(v.className := "material-symbols")(entry.category.icon)
          ),
          v.div(v.className := "content")(
            v.section(v.className := "message")(entry.message),
            v.section(v.className := "details")(entry.details.getOrElse(""))
          )
        )
      }
      ScrollArea.view(v.group()(rows, v.div(v.key := "bottom")()), follow = true)
    }

    lazy val component = FunctionalComponent[Props] { props =>
      val bottomRef = useDomRef[html.Div]()

      useEffect(() => {
        bottomRef.value.orNull.scrollIntoView(false)
      })

      section(className := "entries")(
        ScrollArea()(
          (
            keyed(props.entries).map((id, entry) =>
              section(
                className := s"entry ${entry.category.name}",
                key := id
              )(
                section(className := "category")(
                  materialSymbol(entry.category.icon)
                ),
                div(className := "content")(
                  section(className := "message")(entry.message),
                  section(className := "details")(entry.details)
                )
              )
            ) :+ div(key := "bottom", ref := bottomRef)()
          )*
        )
      )
    }
  }
}
