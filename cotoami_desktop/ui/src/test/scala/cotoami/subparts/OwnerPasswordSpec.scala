package cotoami.subparts

import org.scalajs.dom.URL
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalatest.funsuite.AsyncFunSuite
import scala.scalajs.js
import org.scalajs.dom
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

  test("login rejects empty and duplicate submits") {
    val login = ModalInputPassword.Model(_ => Preview.Msg.Cancel.into, "Password")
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

  test("anonymous read requires confirmation and unlocks on failure") {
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
      import modeless.SectionSelfNodeServer as Server
      import cotoami.backend.{LocalServer, ServerConfig, ServerConfigJson}
      given Model = app()
      def render(m: Server.Model, ctx: Model = summon[Model]): Unit =
        FlushSync(() => root.render(Server(m)(using ctx, msg => events = msg.into :: events)))
      def input(css: String) = container.querySelector(css + " input").asInstanceOf[dom.html.Input]
      val config = ServerConfig(js.Dynamic.literal(
        url_scheme = "https", url_host = "example.org", url_port = 8443
      ).asInstanceOf[ServerConfigJson])
      val empty = new Server.Model(local)
      render(empty.copy(loading = true))
      assert(container.querySelector(".self-node-server[aria-busy=true]") != null)
      render(empty.copy(selfNodeServer = Some(LocalServer(None, 0))))
      assert(container.firstChild == null)
      val ready = empty.copy(selfNodeServer = Some(LocalServer(Some(config), 3)), clientCount = 7)
      val enable = Server.Msg.EnableAnonymousRead(true)
      val other = ready.copy(nodeId = parent)
      render(other)
      assert(container.firstChild == null && Server.update(enable, other)._3 == Cmd.none)
      render(ready)
      val url = input(".self-node-server-url")
      assert(url.readOnly && url.value == "https://example.org:8443")
      assert(container.querySelector(".client-nodes-count .nodes").textContent == "7")
      container.querySelector("button.edit").asInstanceOf[dom.html.Button].click()
      events.head match {
        case Msg.ModalMsg(Modal.Msg.OpenModal(_: Modal.Clients, cmd)) => assert(cmd != Cmd.none)
        case _ => fail("Expected client list")
      }
      val toggle = input(".anonymous-read")
      toggle.click()
      assert(!toggle.checked && events.head == Modal.Msg.OpenModal(Modal.Confirm(
        summon[Model].i18n.text.SelfNodeServer_confirmEnableAnonymousRead, enable
      )).into)
      val (busy, _, request) = Server.update(enable, ready)
      assert(request != Cmd.none && Server.update(enable, busy)._3 == Cmd.none)
      render(busy)
      assert(toggle.disabled && container.querySelector(".processing[aria-busy=true]") != null)
      val (failed, _, error) = Server.update(Server.Msg.AnonymousReadEnabled(Left(failure("save"))), busy)
      render(failed)
      assert(error != Cmd.none && !toggle.disabled && !toggle.checked)
      val retry = Server.update(enable, failed)._1
      val saved = LocalNode(local, None, true, None)
      val (done, nodes, _) = Server.update(Server.Msg.AnonymousReadEnabled(Right(saved)), retry)
      assert(nodes.selfSettings.contains(saved) && !done.enablingAnonymousRead)
      render(done, app().copy(repo = Root(nodes = nodes)))
      assert(toggle.checked && container.querySelector(".anonymous-connections").textContent.endsWith("0)"))
      toggle.click()
      assert(toggle.checked && events.head == Server.Msg.EnableAnonymousRead(false).into)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("client reset requires confirmation and locks until completion") {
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
      import modeless.SectionAsClient as ClientSection
      import cotoami.models.{ActiveClient, Client, ClientNode}
      given Model = app()
      def render(m: ClientSection.Model): Unit =
        FlushSync(() => root.render(ClientSection(m)(using summon[Model], msg => events = msg.into :: events)))
      def button = container.querySelector(".reset-password").asInstanceOf[dom.html.Button]
      def input(css: String) = container.querySelector(css + " input").asInstanceOf[dom.html.Input]
      val empty = new ClientSection.Model(parent)
      render(empty.copy(loading = true))
      assert(container.querySelector(".as-client[aria-busy=true]") != null)
      render(empty)
      assert(container.firstChild == null)
      val node = Node(parent, null, "parent", None, 1, "")
      val info = ClientNode(parent, "", None, false, None)
      val client = Client(node, info, None)
      val ready = empty.copy(client = Some(client))
      val reset = ClientSection.Msg.ResetClientPassword(node)
      val blocked = ready.copy(nodeId = local)
      render(blocked)
      assert(button.disabled)
      assert(ClientSection.update(reset, blocked)._2 == Cmd.none)
      assert(ClientSection.update(reset, empty)._2 == Cmd.none)
      assert(ClientSection.update(reset.copy(node = node.copy(id = local)), ready)._2 == Cmd.none)
      render(ready.copy(client = Some(client.copy(active = Some(ActiveClient(parent, "127.0.0.1"))))))
      assert(input(".remote-address").readOnly && input(".remote-address").value == "127.0.0.1")
      render(ready)
      assert(input(".remote-address") == null)
      assert(input(".last-login").readOnly && input(".last-login").value == "-")
      button.click()
      assert(events == List(Modal.Msg.OpenModal(Modal.Confirm(
        summon[Model].i18n.text.AsClient_confirmResetPassword, reset
      )).into))
      val (busy, request) = ClientSection.update(reset, ready)
      assert(request != Cmd.none && ClientSection.update(reset, busy)._2 == Cmd.none)
      render(busy)
      assert(button.disabled && button.getAttribute("aria-busy") == "true")
      val failed = ClientSection.update(ClientSection.Msg.ClientPasswordReset(node, Left(failure("reset"))), busy)._1
      render(failed)
      assert(!button.disabled && container.querySelector(".error").textContent == "failure")
      val retry = ClientSection.update(reset, failed)._1
      render(retry)
      assert(container.querySelector(".error") == null)
      val (done, show) = ClientSection.update(ClientSection.Msg.ClientPasswordReset(node, Right("example")), retry)
      render(done)
      assert(!button.disabled && done == ready && show != Cmd.none)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("child privileges lock during save and allow retry or cancellation") {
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
      import modeless.SectionAsChild as Child
      given Model = app()
      def render(m: Child.Model): Unit =
        FlushSync(() => root.render(Child(m)(using summon[Model], msg => events = msg.into :: events)))
      def button(css: String) = container.querySelector("button." + css).asInstanceOf[dom.html.Button]
      def input(id: String) = container.querySelector("#" + id).asInstanceOf[dom.html.Input]
      val empty = new Child.Model(parent)
      render(empty.copy(loading = true))
      assert(container.querySelector(".as-child[aria-busy=true]") != null)
      render(empty)
      assert(container.firstChild == null)
      val child = cotoami.models.ChildNode(parent, "", false, false, false)
      val original = empty.setChild(child)
      render(original.copy(nodeId = local))
      assert(button("edit") == null)
      render(original)
      assert(input("as-owner").disabled)
      button("edit").click()
      assert(events.head == Child.Msg.Edit.into)
      var editing = Child.update(Child.Msg.Edit, original)._1
      render(editing)
      assert(input("can-post-cotos").checked && input("can-post-cotos").disabled)
      List(
        "as-owner" -> Child.Msg.AsOwnerToggled,
        "can-edit-itos" -> Child.Msg.CanEditItosToggled,
        "can-post-cotonomas" -> Child.Msg.CanPostCotonomasToggled
      ).foreach { case (id, toggle) =>
        input(id).click()
        assert(events.head == toggle.into)
        editing = Child.update(toggle, editing)._1
        render(editing)
        assert(input(id).checked)
      }
      button("save").click()
      assert(events.head == Child.Msg.Save.into)
      val busy = Child.update(Child.Msg.Save, editing)._1
      render(busy)
      assert(input("as-owner").disabled && container.querySelector(".processing") != null)
      assert(Child.update(Child.Msg.Save, busy)._2 == Cmd.none)
      val failed = Child.update(Child.Msg.Saved(Left(failure("save"))), busy)._1
      render(failed)
      assert(container.querySelector(".error").textContent == "failure")
      assert(input("as-owner").checked && !input("as-owner").disabled)
      button("cancel").click()
      assert(events.head == Child.Msg.CancelEditing.into)
      assert(Child.update(Child.Msg.CancelEditing, failed)._1 == original)
      val retry = Child.update(Child.Msg.Save, failed)._1
      val saved = child.copy(asOwner = true)
      val done = Child.update(Child.Msg.Saved(Right(saved)), retry)._1
      render(done)
      assert(done == empty.setChild(saved) && container.querySelector(".error") == null)
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("image size edits validate, retry and commit only for self") {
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
      import modeless.FieldImageMaxSize as Size
      given Model = app()
      def render(m: Size.Model): Unit =
        FlushSync(() => root.render(Size(m)(using summon[Model], msg => events = msg.into :: events)))
      def button(css: String) = container.querySelector("button." + css).asInstanceOf[dom.html.Button]
      render(Size.Model(parent))
      assert(container.firstChild == null)
      val original = Size.Model(local)
      render(original)
      val field = container.querySelector(".image-max-size input").asInstanceOf[dom.html.Input]
      assert(field.readOnly)
      button("edit").click()
      assert(events == List(Size.Msg.Edit.into))
      val editing = Size.update(Size.Msg.Edit, original)._1
      render(editing)
      assert(!field.readOnly && button("save").disabled)
      PasswordInputTest.edit(win, field, "x")
      assert(events.head == Size.Msg.Input("x").into)
      val invalid = Size.update(Size.Msg.Input("x"), editing)._1
      render(invalid)
      assert(field.getAttribute("aria-invalid") == "true" && button("save").disabled)
      assert(Size.update(Size.Msg.Save, invalid)._3 == Cmd.none)
      button("cancel").click()
      assert(events.head == Size.Msg.CancelEditing.into)
      assert(Size.update(Size.Msg.CancelEditing, invalid)._1 == original)
      val ready = editing.copy(input = "640")
      render(ready)
      assert(field.value == "640" && !button("save").disabled)
      button("save").click()
      assert(events.head == Size.Msg.Save.into)
      val busy = Size.update(Size.Msg.Save, ready)._1
      render(busy)
      assert(field.readOnly && container.querySelector(".processing[aria-busy=true]") != null)
      assert(Size.update(Size.Msg.Save, busy)._3 == Cmd.none)
      val retry = Size.update(Size.Msg.Saved(Left(failure("failed"))), busy)._1
      render(retry)
      assert(retry == ready && !button("save").disabled)
      val saved = LocalNode(local, Some(640), false, None)
      val (done, nodes, _) = Size.update(Size.Msg.Saved(Right(saved)), busy)
      render(done)
      assert(nodes.selfSettings.contains(saved) && !done.changed && field.readOnly)
      assert(done.copy(input = "").value == Right(None))
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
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

  test("client registration keeps privileges on failure and locks the result") {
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
      import modals.ModalNewClient as Client
      import cotoami.backend.{ClientAdded, ClientAddedJson}
      import Client.Msg as P
      val context = app()
      var model = Client.Model()
      var events = List.empty[Msg]
      def render(): Unit = FlushSync(() => root.render(
        Client(model)(using context, msg => events = msg.into :: events)
      ))
      def update(msg: Client.Msg): Unit = {
        model = Client.update(msg, model)(using context)._1
        render()
      }
      def find(css: String) = container.querySelector(css)
      render()
      def input(css: String) = find(css).asInstanceOf[dom.html.Input]
      def submit = find(".buttons button").asInstanceOf[dom.html.Button]
      val id = "00000000-0000-0000-0000-000000000001"
      val field = input(".node-id input")
      assert(submit.disabled && !field.readOnly && find(".notice") == null)
      assert(input("#can-post-cotos").disabled && input("#can-post-cotos").checked)
      PasswordInputTest.edit(win, field, "invalid")
      assert(events.head == P.NodeIdInput("invalid").into)
      update(P.NodeIdInput("invalid"))
      assert(field.getAttribute("aria-invalid") == "true" && find(".validation-error") != null)
      update(P.NodeIdInput(id))
      update(P.ClientNodeFetched(id, Left(failure("not-found"))))
      assert(!submit.disabled && find(".validation-error") == null)
      for ((css, msg) <- Seq(
        "#as-owner" -> P.AsOwnerToggled,
        "#can-edit-itos" -> P.CanEditItosToggled,
        "#can-post-cotonomas" -> P.CanPostCotonomasToggled
      )) {
        val before = input(css).checked
        input(css).click()
        assert(events.head == msg.into)
        update(msg)
        assert(input(css).checked != before)
      }
      def register(): Unit = {
        events = Nil
        submit.click()
        assert(events == List(P.Register.into))
        update(P.Register)
        assert(submit.disabled && submit.getAttribute("aria-busy") == "true")
      }
      val privileges = model.childInput
      register()
      val (failed, _, report) = Client.update(
        P.Registered(Left(failure("authentication-failed"))), model
      )(using context)
      model = failed
      render()
      assert(report != Cmd.none && !submit.disabled && field.value == id && model.childInput == privileges)
      register()
      val json = js.Dynamic.literal(password = "generated").asInstanceOf[ClientAddedJson]
      update(P.Registered(Right(ClientAdded(json, Node(Id(id), null, "client", None, 1, "")))))
      assert(find(".notice").textContent.contains(context.i18n.text.ModalNewClient_registered))
      val password = input(".field:not(.node-id):not(.privileges) input")
      assert(password.readOnly && password.value == "generated" && input(".node-id input").readOnly)
      assert(find(".privileges input:enabled") == null && submit.textContent == "OK")
      submit.click()
      assert(events.head == Modal.Msg.CloseModal(classOf[Modal.NewClient]).into)
      succeed
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("server preview validates URL and retains credentials for retry") {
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
      import Preview.Msg as P
      val context = app()
      var model = Preview.Model()
      var events = List.empty[Msg]
      def render(): Unit = FlushSync(() => root.render(
        Preview(model)(using context, msg => events = msg.into :: events)
      ))
      def update(msg: Preview.Msg): Unit = {
        model = Preview.update(msg, model)(using context)._1
        render()
      }
      def find(css: String) = container.querySelector(css)
      render()
      val url = find(".field-node-url input").asInstanceOf[dom.html.Input]
      val password = find(".connect input[type=password]").asInstanceOf[dom.html.Input]
      val submit = find(".connect button[type=submit]").asInstanceOf[dom.html.Button]
      assert(submit.disabled && url.placeholder == "https://example.com")
      assert(find(".validation-error") == null)
      update(P.NodeUrlInput("invalid"))
      assert(submit.disabled && url.getAttribute("aria-invalid") == "true")
      assert(find(".validation-error").textContent == model.validateNodeUrl.firstError.get.defaultMessage)
      val address = " https://example.com "
      PasswordInputTest.edit(win, url, address)
      assert(events.head == P.NodeUrlInput(address).into)
      update(P.NodeUrlInput(address))
      assert(!submit.disabled && url.getAttribute("aria-invalid") == "false")
      PasswordInputTest.edit(win, password, "wrong")
      assert(events.head == P.PasswordInput("wrong").into)
      update(P.PasswordInput("wrong"))
      submit.click()
      assert(events.head == P.Connect.into)
      update(P.Connect)
      assert(url.readOnly && password.readOnly && submit.disabled)
      assert(submit.getAttribute("aria-busy") == "true")
      submit.click()
      assert(events.count(_ == P.Connect.into) == 1)
      update(P.Connected(Left(failure("authentication-failed"))))
      assert(find(".error").textContent == "failure")
      assert(url.value == address && password.value == "wrong")
      assert(!url.readOnly && !password.readOnly && !submit.disabled)
      PasswordInputTest.edit(win, password, " retry ")
      assert(events.head == P.PasswordInput(" retry ").into)
      update(P.PasswordInput(" retry "))
      submit.click()
      assert(events.count(_ == P.Connect.into) == 2)
      update(P.Connect)
      assert(model.password.contains(" retry ") && model.nodeUrl == address.trim)
      assert(model.connecting && find(".error") == null)
      val server = Node(Id("server"), new dom.Blob(js.Array("icon")), "<server>", None, 1, "")
      val json = js.Dynamic.literal(child_privileges = null)
        .asInstanceOf[cotoami.backend.ClientNodeSessionJson]
      try {
        update(P.Connected(Right(ClientNodeSession(json, server, None))))
        assert(find(".connect") == null && find(".node-preview .name").textContent == server.name)
        assert(find(".privileges").textContent == context.i18n.text.ChildPrivileges_readOnly)
        find(".node-preview span.node").asInstanceOf[dom.HTMLElement].click()
        assert(events.head == modeless.ModelessNodeProfile.Msg.Open(server.id).into)
        find(".buttons .cancel").asInstanceOf[dom.html.Button].click()
        assert(events.head == P.Cancel.into)
        update(P.Cancel)
        assert(find(".field-node-url input").asInstanceOf[dom.html.Input].value == address)
      } finally server.revokeIconUrl()
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("welcome starts empty and gates creation and opening independently") {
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
      import ModalWelcome.{Model as Welcome, Msg as W}
      val context = app()
      var events = List.empty[Msg]
      def render(m: Welcome): Unit = FlushSync(() => root.render(
        ModalWelcome(m, Seq.empty)(using context, msg => events = msg.into :: events)
      ))
      def find(css: String) = container.querySelector(css)
      def button(css: String) = find(css).asInstanceOf[dom.html.Button]
      val empty = Welcome(None)
      render(empty)
      assert(find(".recent-databases") == null && find(".app-update") == null)
      val update = js.Dynamic.literal(version = "<2>").asInstanceOf[marubinotto.libs.tauri.updater.Update]
      render(empty.copy(appUpdate = Some(update)))
      assert(find(".app-update .message .version").textContent == "<2>")
      button(".app-update button").click()
      assert(events == List(Modal.Msg.OpenModal(Modal.AppUpdate(update)).into))
      events = Nil
      render(empty)
      val create = button(".new-database button[type=submit]")
      val open = button(".open-database button[type=submit]")
      assert(create.disabled && open.disabled)
      button(".new-database .file-select button").click()
      button(".open-database .file-select button").click()
      assert(events == List(W.SelectDatabaseFolder.into, W.SelectBaseFolder.into))
      val name = find(".new-database input").asInstanceOf[dom.html.Input]
      PasswordInputTest.edit(win, name, "Test")
      assert(events.head == W.DatabaseNameInput("Test").into)
      val valid = marubinotto.Validation.Result.validated
      val ready = empty.copy(databaseName = "Test", baseFolder = "/base",
        folderName = "test", folderNameValidation = valid, databaseFolder = "/existing")
      render(ready)
      assert(!create.disabled && open.disabled && name.getAttribute("aria-invalid") == "false")
      assert(find(".new-database .file-path").textContent == "/base")
      create.click()
      val both = ready.copy(databaseFolderValidation = valid)
      render(both)
      open.click()
      render(both.copy(processing = true))
      assert(create.disabled && open.disabled)
      create.click()
      open.click()
      assert(events.take(3) == List(W.OpenDatabase.into, W.CreateDatabase.into,
        W.DatabaseNameInput("Test").into))
      succeed
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
  }

  test("setup and change forms preserve input through failure, retry and warning") {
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
      for (changing <- Seq(false, true)) {
        var context = app().copy(hasOwnerPassword = changing,
          modalStack = Modal.Stack().open(Modal.SetOwnerPassword(Setup.Model(changing))))
        val t = context.i18n.text
        var events = List.empty[Msg]
        def render(): Unit = FlushSync(() => root.render(
          Setup(context.modalStack.get[Modal.SetOwnerPassword].get.model)(
            using context, msg => events = msg.into :: events
          )
        ))
        def step(msg: Setup.Msg): Unit = {
          assert(events == List(msg.into))
          events = Nil
          context = dispatch(context, msg.into)._1
          render()
        }
        def find(css: String) = container.querySelector(css)
        def button(css: String) = find(css).asInstanceOf[dom.html.Button]
        render()
        assert(container.textContent.contains(t.Owner_reason) == !changing)
        assert(container.textContent.contains(t.Owner_copy) == !changing)
        assert(find("label[for=owner-password]").textContent ==
          (if (changing) t.Owner_newPassword else t.FieldOwnerPassword))
        assert(find("label[for=owner-password-confirm]").textContent ==
          (if (changing) t.Owner_confirmNewPassword else t.Owner_confirm))
        val form = find("form")
        def submit() = form.dispatchEvent(js.Dynamic.newInstance(win.Event)(
          "submit", js.Dynamic.literal(bubbles = true, cancelable = true)
        ).asInstanceOf[dom.Event])
        assert(form.querySelectorAll("button[type=submit]").length == 1)
        assert(form.querySelectorAll("button.toggle-password[type=button]").length == 2)
        val cancel = button("button.cancel[type=button]")
        val ok = button("button[type=submit]")
        assert(ok.disabled && !submit() && events.isEmpty)
        cancel.click()
        assert(events == List(Modal.Msg.CloseModal(classOf[Modal.SetOwnerPassword]).into))
        events = Nil
        val first = find("#owner-password").asInstanceOf[dom.html.Input]
        val second = find("#owner-password-confirm").asInstanceOf[dom.html.Input]
        button(".toggle-password").click()
        step(Setup.Msg.Toggle(false))
        assert(first.getAttribute("type") == "text" && second.getAttribute("type") == "password")
        PasswordInputTest.edit(win, first, " a ")
        step(Setup.Msg.Input(false, " a "))
        PasswordInputTest.edit(win, second, "a")
        step(Setup.Msg.Input(true, "a"))
        assert(find("form .error").textContent == t.Owner_mismatch && ok.disabled)
        def save(): Unit = {
          PasswordInputTest.edit(win, second, " a ")
          step(Setup.Msg.Input(true, " a "))
          assert(find(".error") == null && !ok.disabled && !submit())
          step(Setup.Msg.Submit)
          assert(first.disabled && second.disabled && cancel.disabled && ok.disabled)
          assert(ok.getAttribute("aria-busy") == "true" && !submit() && events.isEmpty)
        }
        save()
        context = dispatch(context, Setup.Msg.Saved(Left(failure("authentication-failed"))).into)._1
        render()
        assert(find(".error").textContent == "failure" && !first.disabled)
        assert(first == find("#owner-password") && first.value == " a ")
        PasswordInputTest.edit(win, second, "b")
        step(Setup.Msg.Input(true, "b"))
        assert(find(".error").textContent == t.Owner_mismatch && !container.textContent.contains("failure"))
        save()
        context = dispatch(context, Setup.Msg.Saved(Right(false)).into)._1
        render()
        assert(find("form") == null && container.textContent.contains(t.Owner_warning))
        assert(container.textContent.contains(t.Owner_reminder) && submit() && events.isEmpty)
        button(".buttons button").click()
        assert(events == List(Setup.Msg.Acknowledge.into))
      }
      succeed
    }.guarantee(IO(FlushSync(() => root.unmount())) *> IO.sleep(20.millis) *> IO {
      globals.window = oldWindow
      globals.document = oldDocument
      win.close()
    }).unsafeToFuture()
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
      val (idle, cmd) = ModalWelcome.update(result, ModalWelcome.Model(None, processing = true))(using context)
      assert(!idle.processing)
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
      assert(editing.msgOnSubmit("a") == ModalWelcome.Msg.OpenDatabaseIn("folder", Some("a")).into)
    }).unsafeToFuture()
  }
}
