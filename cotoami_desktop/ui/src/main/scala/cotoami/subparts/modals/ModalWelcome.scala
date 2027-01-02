package cotoami.subparts.modals

import marubinotto.fui.toCmd
import cats.syntax.all.*

import scala.util.chaining._
import scala.scalajs.js
import marubinotto.react.ReactNode
import org.scalajs.dom
import marubinotto.react.html._

import marubinotto.fui._
import marubinotto.libs.tauri
import marubinotto.Validation
import marubinotto.facade.Nullable
import marubinotto.components.{materialSymbol, ScrollArea}

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.Node
import cotoami.backend.{
  DatabaseInfo,
  DatabaseOpenedJson,
  ErrorJson,
  NodeBackend,
  NodeJson
}
import cotoami.subparts.Modal
import cotoami.subparts.forms.{field, fieldInput}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModalWelcome {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model(
      appUpdate: Option[tauri.updater.Update],
      // New database
      databaseName: String = "",
      baseFolder: String = "",
      folderName: String = "",
      folderNameValidation: Validation.Result =
        Validation.Result.notYetValidated,
      newDatabaseFolder: Option[String] = None,
      // Open an existing database
      databaseFolder: String = "",
      databaseFolderValidation: Validation.Result =
        Validation.Result.notYetValidated,
      // Shared
      processing: Boolean = false,
      error: Option[String] = None
  ) {
    def validateDatabaseName: Validation.Result =
      if (databaseName.isBlank())
        Validation.Result.notYetValidated
      else
        Validation.Result(Node.validateName(databaseName))

    def validateNewFolder: Cmd[AppMsg] =
      if (!baseFolder.isBlank && !folderName.isBlank)
        tauri
          .invokeCommand(
            "validate_new_database_folder",
            js.Dynamic.literal(
              baseFolder = baseFolder,
              folderName = folderName
            )
          )
          .map(Msg.NewFolderValidation(_).into).toCmd
      else
        Cmd.none

    def validateDatabaseFolder: Cmd[AppMsg] =
      if (!databaseFolder.isBlank)
        tauri
          .invokeCommand(
            "validate_database_folder",
            js.Dynamic.literal(
              folder = databaseFolder
            )
          )
          .map(Msg.DatabaseFolderValidation(_).into).toCmd
      else
        Cmd.none

    def readyToCreate: Boolean =
      !processing &&
        validateDatabaseName.validated &&
        folderNameValidation.validated

    def readyToOpen: Boolean =
      !processing && databaseFolderValidation.validated

    def openDatabase: (Model, Cmd[AppMsg]) = openDatabaseIn(databaseFolder)

    def openDatabaseIn(
        folder: String,
        ownerPassword: Option[String] = None
    ): (Model, Cmd[AppMsg]) =
      {
        val passwordSubmitted = ownerPassword.isDefined
        (
          copy(processing = true),
          DatabaseInfo.openDatabase(folder, ownerPassword).toCmd
            .map(Msg.DatabaseOpened(folder, _, passwordSubmitted).into)
        )
      }
  }

  object Model {
    def apply(): (Model, Cmd[AppMsg]) =
      (Model(appUpdate = None), checkAppUpdate)
  }

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.WelcomeMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case class AppUpdateChecked(
        result: Either[Throwable, Option[tauri.updater.Update]]
    ) extends Msg

    // New database
    case class DatabaseNameInput(query: String) extends Msg
    case object SelectBaseFolder extends Msg
    case class BaseFolderSelected(result: Either[Throwable, Option[String]])
        extends Msg
    case class FolderNameInput(query: String) extends Msg
    case class NewFolderValidation(result: Either[ErrorJson, String])
        extends Msg
    case object CreateDatabase extends Msg

    // Open an existing database
    case object SelectDatabaseFolder extends Msg
    case class DatabaseFolderSelected(result: Either[Throwable, Option[String]])
        extends Msg
    case class DatabaseFolderValidation(result: Either[ErrorJson, Null])
        extends Msg
    case object OpenDatabase extends Msg
    case class OpenDatabaseIn(folder: String, password: Option[String] = None)
        extends Msg
    case class DatabaseOpened(
        folder: String,
        result: Either[ErrorJson, DatabaseInfo],
        passwordSubmitted: Boolean = false
    ) extends Msg
  }

  def update(msg: Msg, model: Model)(using
      context: Context
  ): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.AppUpdateChecked(Right(appUpdate)) =>
        (model.copy(appUpdate = appUpdate), Cmd.none)

      case Msg.AppUpdateChecked(Left(e)) => {
        println(s"Tauri update check failed: ${e}")
        (model, Cmd.none)
      }

      case Msg.DatabaseNameInput(value) =>
        (model.copy(databaseName = value), Cmd.none)

      case Msg.SelectBaseFolder =>
        (
          model.copy(folderNameValidation = Validation.Result.notYetValidated),
          tauri
            .selectSingleDirectory(
              context.i18n.text.ModalWelcome_new_selectBaseFolder,
              Some(model.baseFolder)
            )
            .map(Msg.BaseFolderSelected(_).into)
        )

      case Msg.BaseFolderSelected(Right(path)) => {
        model.copy(baseFolder = path.getOrElse(model.baseFolder)).pipe(model =>
          (model, model.validateNewFolder)
        )
      }

      case Msg.BaseFolderSelected(Left(e)) =>
        (
          model.copy(error = Some(e.toString())),
          cotoami.error("Folder selection error.", Some(e.toString()))
        )

      case Msg.FolderNameInput(value) =>
        model.copy(
          folderName = value,
          folderNameValidation = Validation.Result.notYetValidated
        ).pipe(model => (model, model.validateNewFolder))

      case Msg.NewFolderValidation(Right(folder)) =>
        (
          model.copy(
            folderNameValidation = Validation.Result.validated,
            newDatabaseFolder = Some(folder)
          ),
          Cmd.none
        )

      case Msg.NewFolderValidation(Left(error)) =>
        (
          model.copy(
            folderNameValidation =
              Validation.Result(Seq(ErrorJson.toValidationError(error))),
            newDatabaseFolder = None
          ),
          Cmd.none
        )

      case Msg.CreateDatabase =>
        (
          model.copy(processing = true),
          DatabaseInfo.createDatabase(
            model.databaseName,
            model.baseFolder,
            model.folderName
          ).toCmd.map(
            Msg.DatabaseOpened(model.newDatabaseFolder.getOrElse(""), _).into
          )
        )

      case Msg.SelectDatabaseFolder =>
        (
          model.copy(databaseFolderValidation =
            Validation.Result.notYetValidated
          ),
          tauri
            .selectSingleDirectory(
              context.i18n.text.ModalWelcome_open_selectFolder,
              None
            )
            .map(Msg.DatabaseFolderSelected(_).into)
        )

      case Msg.DatabaseFolderSelected(Right(path)) =>
        model.copy(databaseFolder = path.getOrElse(model.databaseFolder)).pipe(
          model => (model, model.validateDatabaseFolder)
        )

      case Msg.DatabaseFolderSelected(Left(e)) =>
        (
          model.copy(error = Some(e.toString())),
          cotoami.error("Folder selection error.", Some(e.toString()))
        )

      case Msg.DatabaseFolderValidation(Right(_)) =>
        (
          model.copy(databaseFolderValidation = Validation.Result.validated),
          Cmd.none
        )

      case Msg.DatabaseFolderValidation(Left(error)) =>
        (
          model.copy(databaseFolderValidation =
            Validation.Result(Seq(ErrorJson.toValidationError(error)))
          ),
          Cmd.none
        )

      case Msg.OpenDatabase => model.openDatabase

      case Msg.OpenDatabaseIn(folder, password) =>
        model.openDatabaseIn(folder, password)

      case Msg.DatabaseOpened(_, Right(info), _) => {
        (
          model,
          Cmd.Batch(
            Browser.send(AppMsg.SetDatabaseInfo(info)),
            Modal.close(classOf[Modal.Welcome])
          )
        )
      }

      case Msg.DatabaseOpened(folder, Left(e), passwordSubmitted) =>
        model.copy(processing = false).pipe { model =>
          if (e.code == "invalid-owner-password") {
            val targetNode = e.params.get("node")
              .map(_.asInstanceOf[NodeJson])

            (
              model,
              targetNode.traverse(NodeBackend.toModel).map { decodedNode =>
                Modal.Msg.OpenModal(
                  Modal.InputPassword(
                    password => Msg.OpenDatabaseIn(folder, Some(password)).into,
                    context.i18n.text.ModalInputOwnerPassword_title,
                    Some(context.i18n.text.ModalInputOwnerPassword_message),
                    decodedNode,
                    error = Option.when(passwordSubmitted)(
                      context.i18n.text.ModalInputOwnerPassword_incorrect
                    )
                  )
                ).into
              }.toCmd
            )
          } else
            (
              model.copy(error = Some(e.default_message)),
              cotoami.error(e.default_message, e)
            )
        }
    }

  private def checkAppUpdate: Cmd.One[AppMsg] =
    tauri.updater.check(js.undefined).toFuture
      .pipe(Cmd.fromFuture)
      .map(_.map(Nullable.toOption(_)))
      .map(Msg.AppUpdateChecked(_).into)

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      model: Model,
      recentDatabases: Seq[DatabaseOpenedJson]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (cotoami.subparts.PanelBuild.dialogs) Modal.shell(spec(model, recentDatabases))
    else Modal.view(
      dialogClasses = "welcome",
      error = model.error
    )(
      img(
        className := "app-icon",
        alt := "Cotoami",
        src := "/images/logo/logomark.svg"
      ),
      context.i18n.text.ModalWelcome_title
    )(
      model.appUpdate.map(sectionAppUpdate),
      div(className := "database")(
        sectionRecent(model, recentDatabases),
        div(className := "create-or-open")(
          sectionNewDatabase(model),
          sectionOpenDatabase(model)
        )
      )
    )

  private def sectionAppUpdate(appUpdate: tauri.updater.Update)(using
      context: Context,
      dispatch: Into[AppMsg] => Unit
  ): ReactNode =
    section(className := "app-update")(
      materialSymbol("info"),
      div(className := "message")(
        span()(
          context.i18n.text.ModalWelcome_update_beforeVersion,
          span(className := "version")(appUpdate.version),
          context.i18n.text.ModalWelcome_update_afterVersion
        )
      ),
      button(
        className := "update contrast outline",
        onClick := (_ =>
          dispatch(Modal.Msg.OpenModal(Modal.AppUpdate(appUpdate)))
        )
      )(context.i18n.text.ModalWelcome_update_updateNow)
    )

  private[subparts] def sectionRecent(
      model: Model,
      databases: Seq[DatabaseOpenedJson]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    Option.when(!databases.isEmpty) {
      section(className := "recent-databases")(
        h2()(context.i18n.text.ModalWelcome_recent),
        if (PanelBuild.dialogs)
          PanelNodes.scroll(PanelNodes.Scroll(recentView(model, databases)))
        else ScrollArea()(
          ul()(
            databases.map(db =>
              li(key := db.folder)(
                button(
                  className := "database default",
                  title := db.name,
                  disabled := model.processing,
                  onClick := (_ => dispatch(Msg.OpenDatabaseIn(db.folder)))
                )(
                  img(
                    className := "node-icon",
                    alt := db.name,
                    src := s"data:image/png;base64,${db.icon}"
                  ),
                  db.name,
                  section(className := "database-path")(db.folder)
                )
              )
            )*
          )
        )
      )
    }

  private def sectionNewDatabase(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "new-database")(
      h2()(context.i18n.text.ModalWelcome_new),
      form()(
        // Name
        fieldInput(
          name = context.i18n.text.ModalWelcome_new_name,
          inputValue = model.databaseName,
          inputErrors = Some(model.validateDatabaseName),
          onInput = input => dispatch(Msg.DatabaseNameInput(input))
        ),
        // Base folder
        field(
          name = context.i18n.text.ModalWelcome_new_baseFolder
        )(
          div(className := "file-select")(
            div(className := "file-path")(model.baseFolder),
            button(
              `type` := "button",
              className := "secondary",
              onClick := (_ => dispatch(Msg.SelectBaseFolder))
            )(materialSymbol("folder"))
          )
        ),
        // Folder name
        fieldInput(
          name = context.i18n.text.ModalWelcome_new_folderName,
          inputValue = model.folderName,
          inputErrors = Some(model.folderNameValidation),
          onInput = input => dispatch(Msg.FolderNameInput(input))
        ),
        // Create button
        div(className := "buttons")(
          button(
            `type` := "submit",
            disabled := !model.readyToCreate,
            onClick := (e => {
              e.preventDefault()
              dispatch(Msg.CreateDatabase)
            })
          )(context.i18n.text.ModalWelcome_new_create)
        )
      )
    )

  private def sectionOpenDatabase(
      model: Model
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "open-database")(
      h2()(context.i18n.text.ModalWelcome_open),
      form()(
        // Database folder
        field(
          name = context.i18n.text.ModalWelcome_open_folder
        )(
          div(className := "file-select")(
            div(className := "file-path")(model.databaseFolder),
            button(
              `type` := "button",
              className := "secondary",
              onClick := (_ => dispatch(Msg.SelectDatabaseFolder))
            )(materialSymbol("folder"))
          ),
          Validation.sectionValidationError(model.databaseFolderValidation)
        ),
        // Open
        div(className := "buttons")(
          button(
            `type` := "submit",
            disabled := !model.readyToOpen,
            onClick := (e => {
              e.preventDefault()
              dispatch(Msg.OpenDatabase)
            })
          )(context.i18n.text.ModalWelcome_open_open)
        )
      )
    )

  private def formsView(m: Model)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode = {
    val t = context.i18n.text

    def errors(result: Validation.Result) =
      result.firstError.map(e =>
        v.section(v.className := "validation-error")(e.defaultMessage)
      )

    def textField(label: String, value: String, result: Validation.Result)(
        change: String => Msg
    ) = PanelNodes.field("", label)(
      v.input(
        v.`type` := "text",
        v.value := value,
        v.ariaInvalid := (if (result.notYetValidated) "" else (!result.validated).toString),
        v.onInput := (e => dispatch(change(e.currentTarget.asInstanceOf[dom.html.Input].value)))
      ),
      errors(result)
    )

    def picker(path: String, select: Msg) =
      v.div(v.className := "file-select")(
        v.div(v.className := "file-path")(path),
        v.button(
          v.`type` := "button",
          v.className := "secondary",
          v.onClick := (_ => dispatch(select))
        )(PanelNodes.icon("folder"))
      )

    def submit(label: String, ready: Boolean, action: Msg) =
      v.div(v.className := "buttons")(
        v.button(
          v.`type` := "submit",
          v.disabled := !ready,
          v.onClick := (e => {
            e.preventDefault()
            if (ready) dispatch(action)
          })
        )(label)
      )

    v.group()(
      v.section(v.className := "new-database")(
        v.h2()(t.ModalWelcome_new),
        v.form()(
          textField(t.ModalWelcome_new_name, m.databaseName, m.validateDatabaseName)(
            Msg.DatabaseNameInput.apply
          ),
          PanelNodes.field("", t.ModalWelcome_new_baseFolder)(
            picker(m.baseFolder, Msg.SelectBaseFolder)
          ),
          textField(t.ModalWelcome_new_folderName, m.folderName, m.folderNameValidation)(
            Msg.FolderNameInput.apply
          ),
          submit(t.ModalWelcome_new_create, m.readyToCreate, Msg.CreateDatabase)
        )
      ),
      v.section(v.className := "open-database")(
        v.h2()(t.ModalWelcome_open),
        v.form()(
          PanelNodes.field("", t.ModalWelcome_open_folder)(
            picker(m.databaseFolder, Msg.SelectDatabaseFolder),
            errors(m.databaseFolderValidation)
          ),
          submit(t.ModalWelcome_open_open, m.readyToOpen, Msg.OpenDatabase)
        )
      )
    )
  }

  private def recentView(model: Model, databases: Seq[DatabaseOpenedJson])(using
      dispatch: Into[AppMsg] => Unit
  ): marubinotto.vdom.VNode =
    v.ul()(
      databases.map { db =>
        v.li(v.key := db.folder)(
          v.button(
            v.className := "database default",
            v.title := db.name,
            v.disabled := model.processing,
            v.onClick := (_ => if (!model.processing) dispatch(Msg.OpenDatabaseIn(db.folder)))
          )(
            v.img(
              v.className := "node-icon",
              v.alt := db.name,
              v.src := s"data:image/png;base64,${db.icon}"
            )(),
            db.name,
            v.section(v.className := "database-path")(db.folder)
          )
        )
      }
    )

  private[subparts] def spec(model: Model, databases: Seq[DatabaseOpenedJson])(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog = {
    val text = context.i18n.text
    Modal.Dialog("welcome", "", text.ModalWelcome_title, v.group()(
      model.appUpdate.map { appUpdate =>
        v.section(v.className := "app-update")(
          PanelNodes.icon("info"),
          v.div(v.className := "message")(
            v.span()(
              text.ModalWelcome_update_beforeVersion,
              v.span(v.className := "version")(appUpdate.version),
              text.ModalWelcome_update_afterVersion
            )
          ),
          v.button(
            v.className := "update contrast outline",
            v.onClick := (_ => dispatch(Modal.Msg.OpenModal(Modal.AppUpdate(appUpdate))))
          )(text.ModalWelcome_update_updateNow)
        )
      },
      v.div(v.className := "database")(
        Option.when(databases.nonEmpty)(
          v.section(v.className := "recent-databases")(
            v.h2()(text.ModalWelcome_recent),
            ScrollArea.view(recentView(model, databases))
          )
        ),
        v.div(v.className := "create-or-open")(formsView(model))
      )
    ), error = model.error, prefix = Some(v.img(v.className := "app-icon",
      v.alt := "Cotoami", v.src := "/images/logo/logomark.svg")()))
  }
}
