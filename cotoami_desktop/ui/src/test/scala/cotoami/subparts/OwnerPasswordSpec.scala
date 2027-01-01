package cotoami.subparts

import org.scalajs.dom.URL
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalatest.funsuite.AsyncFunSuite
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import marubinotto.react.ReactNode
import cotoami.backend.ErrorJson
import cotoami.subparts.modeless.FieldOwnerPassword
import cotoami.Msg
import cotoami.subparts.modals.{ModalInputPassword, ModalWelcome}
import marubinotto.fui.Cmd
import cotoami.Model
import cotoami.backend.ClientNodeSession
import cotoami.models.{Id, LocalNode, Node}
import cotoami.repository.{Nodes, Root}
import cotoami.subparts.modals.{ModalIncorporate as Preview, ModalSetOwnerPassword as Setup}

@js.native
@JSImport("react-dom/server", "renderToStaticMarkup")
private object RenderOwnerPassword extends js.Function1[js.Any, String] {
  def apply(node: js.Any): String = js.native
}

class OwnerPasswordSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  private def failure(code: String) =
    js.Dynamic.literal(code = code, default_message = "failure").asInstanceOf[ErrorJson]

  private def emitted(cmd: Cmd[Msg]): IO[Msg] = cmd match {
    case one: Cmd.One[Msg] => one.io.map(_.get)
    case _ => IO.raiseError(new Exception("Expected one continuation"))
  }

  private def dispatch(model: Model, msg: Msg) = msg match {
    case Msg.ModalMsg(event) => Modal.update(event, model)(using model)
    case _ => fail("Expected a modal message")
  }

  private val local = Id[Node]("local")
  private val parent = Id[Node]("parent")

  private def app(active: Id[Node] = local) = Model(
    url = new URL("https://app.cotoami.local/"),
    flowInput = SectionFlowInput.Model(),
    geomap = SectionGeomap.Model(SectionGeomap.DefaultRemotePmtilesUrl),
    repo = Root(nodes = Nodes(
      localId = Some(local),
      selfSettings = Some(LocalNode(active, None, false, None))
    ))
  )

  test("password dialogs have one submit button and keep auxiliary actions separate") {
    val context = app()
    val login = ModalInputPassword.Model(_ => Preview.Msg.Cancel.into, "Password")
    val input = ModalInputPassword(login)(using _ => ())
    // VDomHost mounts in a layout effect. InputPasswordSpec checks the live form.
    val dialogs = Option.unless(PanelBuild.dialogs)(input).toSeq ++ Seq(false, true).map { changing =>
      Setup(Setup.Model(changing = changing))(using context, _ => ())
    }
    dialogs.foreach { dialog =>
      val html = RenderOwnerPassword(ReactNode.toJs(dialog))
      val form = html.substring(html.indexOf("<form"), html.indexOf("</form>"))
      assert(form.contains("<input"))
      assert("""type="submit"""".r.findAllIn(form).length == 1)
      assert(form.contains("""type="button" class="cancel"""))
      assert(!form.contains("toggle-password") ||
        form.contains("""type="button" class="default toggle-password"""))
    }
    assert(ModalInputPassword.update(ModalInputPassword.Msg.Submit, login)._2 == Cmd.none)
    val busy = login.copy(passwordInput = "pw", submitting = true)
    assert(ModalInputPassword.update(ModalInputPassword.Msg.Submit, busy)._2 == Cmd.none)
  }

  test("setup and change require a nonempty exact match and reject duplicate submits") {
    for (changing <- Seq(false, true)) {
      val empty = Setup.Model(changing = changing)
      assert(!empty.valid)
      val input = empty.copy(password = " a ", confirmation = "a")
      assert(!input.valid)
      val valid = input.copy(confirmation = " a ")
      assert(valid.valid)
      val saving = valid.copy(saving = true)
      assert(!saving.valid)
      assert(Setup.update(Setup.Msg.Submit, saving, app())._2 == Cmd.none)
    }
    succeed
  }

  test("only confirmed authenticated local registration needs setup") {
    val session = ClientNodeSession(null, Node(Id("server"), null, "server", None, 1, ""), None)
    val preview = Preview.Model(passwordInput = "pw", previewAs = Some(local), nodeSession = Some(session))
    def submit(m: Preview.Model, context: Model) =
      Preview.update(Preview.Msg.Incorporate, m)(using context)._1
    assert(!submit(preview, app()).incorporating)
    assert(submit(preview, app().copy(hasOwnerPassword = true)).incorporating)
    assert(submit(preview.copy(passwordInput = ""), app()).incorporating)
    assert(submit(preview.copy(previewAs = Some(parent)), app(parent)).incorporating)
    assert(submit(preview, app(parent)).nodeSession.isEmpty)
    assert(!submit(preview.cancel, app()).incorporating)
  }

  test("storage failure updates local status and waits for acknowledgment before resuming") {
    val saving = Setup.Model(resume = Some(Preview.Msg.Incorporate.into), saving = true)
    val model = app().copy(modalStack = Modal.Stack().open(Modal.SetOwnerPassword(saving)))
    val (updated, cmd) = Setup.update(Setup.Msg.Saved(Right(false)), saving, model)
    assert(updated.hasOwnerPassword && cmd == Cmd.none)
    val warning = updated.modalStack.get[Modal.SetOwnerPassword].get.model
    assert(warning.warning && warning.password.isEmpty)
    val (closed, resume) = Setup.update(Setup.Msg.Acknowledge, warning, updated)
    assert(closed.modalStack.top.isEmpty && resume != Cmd.none)
    assert(Setup.update(Setup.Msg.Acknowledge, warning, app(parent))._2 == Cmd.none)
  }

  test("preview failure, success and abandonment never start setup") {
    val connecting = Preview.Model(previewAs = Some(local), connecting = true, passwordInput = "pw")
    val (failed, _, onError) = Preview.update(
      Preview.Msg.Connected(Left(failure("authentication-failed"))), connecting
    )(using app())
    assert(failed.nodeSession.isEmpty && onError == Cmd.none)
    val session = ClientNodeSession(null, Node(Id("server"), null, "server", None, 1, ""), None)
    val (ready, _, onSuccess) = Preview.update(Preview.Msg.Connected(Right(session)), connecting)(using app())
    assert(ready.nodeSession.isDefined && onSuccess == Cmd.none)
    val (cancelled, _, onCancel) = Preview.update(Preview.Msg.Cancel, ready)(using app())
    assert(cancelled.nodeSession.isEmpty && onCancel == Cmd.none)
  }

  test("only a configured local profile offers Change") {
    import org.scalajs.dom
    import scala.concurrent.duration.DurationInt
    val globals = js.Dynamic.global.globalThis
    val oldWindow = globals.window
    val oldDocument = globals.document
    val win = new TestDOM("<div id='app'></div>").window
    globals.window = win
    globals.document = win.document
    val container = dom.document.getElementById("app")
    val root = marubinotto.react.ReactDOMClient.createRoot(container)
    IO {
      var events = List.empty[Msg]
      def profile(context: Model, node: Id[Node]): Unit =
        FlushSync(() => root.render(FieldOwnerPassword(FieldOwnerPassword.Model(node))(
          using context, msg => events = msg.into :: events
        )))
      val configured = app().copy(hasOwnerPassword = true)
      val remote = app(parent).copy(hasOwnerPassword = true)
      for ((context, node) <- Seq((app(), local), (remote, parent),
          (remote, local), (configured, parent))) {
        profile(context, node)
        assert(container.firstChild == null)
      }
      def button = container.querySelector(
        ".field.owner-password > section.field-content > button.contrast.outline"
      ).asInstanceOf[dom.html.Button]
      profile(configured, local)
      val change = button
      assert(container.querySelector(".field-name").textContent == configured.i18n.text.FieldOwnerPassword)
      assert(change.getAttribute("type") == "button")
      assert(change.textContent == configured.i18n.text.Owner_change)
      profile(configured, local)
      assert(button == change)
      change.click()
      val open = Modal.Msg.OpenModal(Modal.SetOwnerPassword(Setup.Model(changing = true))).into
      assert(events == List(open))
      profile(remote, local)
      assert(container.firstChild == null)
      change.click()
      profile(configured, local)
      button.click()
      assert(events == List(open, open))
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("only initial setup explains the password and changing it uses new password labels") {
    val context = app().copy(hasOwnerPassword = true)
    val text = context.i18n.text
    def dialog(changing: Boolean) = RenderOwnerPassword(
      ReactNode.toJs(Setup(Setup.Model(changing = changing))(using context, _ => ()))
    )
    val initial = dialog(false)
    val change = dialog(true)
    assert(initial.contains(text.Owner_reason) && initial.contains(text.Owner_copy))
    assert(!change.contains(text.Owner_reason) && !change.contains(text.Owner_copy))
    assert(change.contains(text.Owner_newPassword))
    assert(change.contains(text.Owner_confirmNewPassword))
  }

  test("cancelling a profile change preserves the configured password status") {
    val base = app().copy(hasOwnerPassword = true)
    val dialog = Modal.SetOwnerPassword(Setup.Model(changing = true, password = "pw"))
    val model = base.copy(modalStack = base.modalStack.open(dialog))
    val (closed, cmd) = dispatch(model, Modal.Msg.CloseModal(classOf[Modal.SetOwnerPassword]).into)
    assert(closed == base && cmd == Cmd.none)
  }

  test("registration resumes exactly once after saving, never on cancel or error") {
    val session = ClientNodeSession(null, Node(Id("server"), null, "server", None, 1, ""), None)
    val preview = Preview.Model(passwordInput = "pw", previewAs = Some(local), nodeSession = Some(session))
    val initial = app().copy(modalStack = Modal.Stack().open(Modal.Incorporate(preview)))
    val (waiting, prompt) = dispatch(initial, Preview.Msg.Incorporate.into)
    assert(waiting == initial)
    (for {
      open <- emitted(prompt)
      prompted = dispatch(waiting, open)._1
      _ = assert(prompted.modalStack.top.exists(_.isInstanceOf[Modal.SetOwnerPassword]))
      cancelled = dispatch(prompted, Modal.Msg.CloseModal(classOf[Modal.SetOwnerPassword]).into)
      _ = assert(cancelled == (initial, Cmd.none))
      input = dispatch(prompted, Setup.Msg.Input(false, "chosen").into)._1
      confirmed = dispatch(input, Setup.Msg.Input(true, "chosen").into)._1
      saving = dispatch(confirmed, Setup.Msg.Submit.into)._1
      failed = dispatch(saving, Setup.Msg.Saved(Left(failure("db"))).into)
      _ = assert(!failed._1.hasOwnerPassword && failed._2 == Cmd.none)
      _ = assert(failed._1.modalStack.get[Modal.SetOwnerPassword].get.model.error.isDefined)
      success = Setup.Msg.Saved(Right(true)).into
      saved = dispatch(saving, success)
      _ = assert(saved._1.hasOwnerPassword && dispatch(saved._1, success)._2 == Cmd.none)
      resume <- emitted(saved._2)
      switched = dispatch(saved._1.copy(repo = app(parent).repo), resume)
      _ = assert(switched._2 == Cmd.none && switched._1.modalStack.get[Modal.Incorporate].get.model.nodeSession.isEmpty)
      submitted = dispatch(saved._1, resume)
      _ = assert(submitted._1.modalStack.get[Modal.Incorporate].get.model.incorporating)
    } yield assert(submitted._2 != Cmd.none && dispatch(submitted._1, resume)._2 == Cmd.none)).unsafeToFuture()
  }

  test("missing parent password shows guidance distinct from authentication failure") {
    val context = app(parent).copy(hasOwnerPassword = true)
    val model = Preview.Model(previewAs = Some(parent), incorporating = true)
    def message(code: String) =
      Preview.update(Preview.Msg.Incorporated(Left(failure(code))), model)(using context)._1.error
    assert(message("missing-owner-password").contains(context.i18n.text.Owner_parent))
    assert(message("authentication-failed") != message("missing-owner-password"))
  }

  test("only rejected manual passwords show an error, cleared on editing") {
    val context = app()
    val error = js.Dynamic.literal(
      code = "invalid-owner-password",
      params = js.Dictionary.empty[js.Object]
    ).asInstanceOf[ErrorJson]
    def prompt(submitted: Boolean) = {
      val result = ModalWelcome.Msg.DatabaseOpened("folder", Left(error), submitted)
      val (_, cmd) = ModalWelcome.update(result, ModalWelcome.Model(None))(using context)
      emitted(cmd).map { msg =>
        dispatch(context, msg)._1.modalStack.get[Modal.InputPassword].get.model
      }
    }
    (for {
      first <- prompt(false)
      retry <- prompt(true)
    } yield {
      assert(first.error.isEmpty)
      assert(retry.passwordInput.isEmpty)
      assert(retry.error.contains(context.i18n.text.ModalInputOwnerPassword_incorrect))
      val (editing, _) = ModalInputPassword.update(ModalInputPassword.Msg.PasswordInput("a"), retry)
      assert(editing.error.isEmpty)
    }).unsafeToFuture()
  }
}
