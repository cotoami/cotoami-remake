package cotoami.subparts

import scala.scalajs.js
import org.scalajs.dom
import marubinotto.react.ReactDOMClient
import marubinotto.react.html.*
import EditorCoto.*

object EditorProbe {
  def main(args: Array[String]): Unit = {
    val win = js.Dynamic.global.window
    val root = ReactDOMClient.createRoot(dom.document.getElementById("app"))
    win.candidate = PanelBuild.editor
    def log(s: String): Unit = { win.events.push(s); () }
    val render: js.Function2[String, Boolean, Unit] = (mode, fresh) => {
      if (fresh) {
        text = CotoForm.Model()
        name = CotonomaForm.Model()
      }
      val blur = Some(() => log("blur"))
      val submit = Some(() => log("post"))
      root.render(mode match {
        case "text" =>
          CotoForm.LocalDraftTextInputs(
            text,
            "summary",
            "",
            submit,
            None,
            blur,
            true,
            {
              case CotoForm.Msg.SummaryInput(s) => log("summary " + s)
              case CotoForm.Msg.ContentInput(s) => log("body " + s)
              case _                            => ()
            }
          )
        case "name" =>
          CotonomaForm.LocalDraftNameInput(
            name,
            "name",
            None,
            blur,
            submit,
            {
              case CotonomaForm.Msg.CotonomaNameInput(s) => log("name " + s)
              case _                                     => ()
            }
          )
        case _ => div()
      })
    }
    win.draw = render
    val acknowledge: js.Function2[String, String, Unit] = (field, value) => {
      field match {
        case "name"    => name = name.copy(nameInput = value)
        case "summary" => text = text.copy(summaryInput = value)
        case "body"    => text = text.copy(contentInput = value)
      }
      render(if (field == "name") "name" else "text", false)
    }
    win.acknowledge = acknowledge
  }
  private var text = CotoForm.Model()
  private var name = CotonomaForm.Model()
}
