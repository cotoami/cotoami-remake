package cotoami.subparts

import org.scalajs.dom.URL
import org.scalatest.funsuite.AnyFunSuite
import marubinotto.fui.Cmd
import cotoami.Model
import cotoami.backend.ClientNodeSession
import cotoami.models.{Id, LocalNode, Node}
import cotoami.repository.{Nodes, Root}
import cotoami.subparts.modals.{ModalIncorporate as Preview, ModalSetOwnerPassword as Setup}

class OwnerPasswordSpec extends AnyFunSuite {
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
}
