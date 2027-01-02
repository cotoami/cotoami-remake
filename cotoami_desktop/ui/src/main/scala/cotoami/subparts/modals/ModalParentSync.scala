package cotoami.subparts.modals

import scala.util.chaining._
import scala.annotation.unused
import marubinotto.react.ReactNode
import marubinotto.react.html
import marubinotto.react.html._

import marubinotto.fui.{Browser, Cmd}
import marubinotto.facade.Nullable

import cotoami.{Context, Into, Msg => AppMsg}
import cotoami.models.{Id, Node, ParentSync}
import cotoami.subparts.{Modal, PartsNode}

import cotoami.subparts.{PanelBuild, PanelNodes}
import marubinotto.vdom.html as v

object ModalParentSync {

  /////////////////////////////////////////////////////////////////////////////
  // Model
  /////////////////////////////////////////////////////////////////////////////

  case class Model()

  /////////////////////////////////////////////////////////////////////////////
  // Update
  /////////////////////////////////////////////////////////////////////////////

  sealed trait Msg extends Into[AppMsg] {
    override def into: AppMsg =
      Modal.Msg.ParentSyncMsg(this).pipe(AppMsg.ModalMsg.apply)
  }

  object Msg {
    case object Close extends Msg
  }

  def update(msg: Msg, model: Model): (Model, Cmd[AppMsg]) =
    msg match {
      case Msg.Close =>
        (
          model,
          Cmd.Batch(
            Modal.close(classOf[Modal.ParentSync]),
            Browser.send(AppMsg.ReloadRepository)
          )
        )
    }

  /////////////////////////////////////////////////////////////////////////////
  // View
  /////////////////////////////////////////////////////////////////////////////

  def apply(
      @unused _model: Model,
      parentSync: ParentSync
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    if (PanelBuild.dialogs)
      Modal.shell(spec(parentSync))
    else Modal.shell[Modal.ParentSync]("parent-sync", None)(
      h1()(Modal.spanTitleIcon("sync"), "Syncing with Remote Nodes")
    )(
      div(className := "dialog-body")(
        Option.when(parentSync.syncing.nonEmpty)(sectionSyncing(parentSync)),
        Option.when(parentSync.synced.nonEmpty)(sectionSynced(parentSync))
      )
    )

  private[subparts] def spec(parentSync: ParentSync)(using
      context: Context, dispatch: Into[AppMsg] => Unit
  ): Modal.Dialog =
    Modal.Dialog("parent-sync", "sync", "Syncing with Remote Nodes", candidate(parentSync))

  private def candidate(sync: ParentSync)(using context: Context, dispatch: Into[AppMsg] => Unit): marubinotto.vdom.VNode = {
    def node(id: Id[Node]) = context.repo.nodes.get(id).map(PanelNodes.profile).getOrElse(
      v.span(v.className := "node not-found")(s"Node not found: $id")
    )
    val busy = sync.syncing.nonEmpty
    v.group()(
      Option.when(busy)(
        v.section(v.className := "syncing")(
          v.h2()("Syncing"),
          v.ul()(sync.syncing.map { item =>
            val current = item.progress.toString
            val total = item.total.toString
            v.li(v.key := item.nodeId.uuid)(
              v.section(v.className := "parent-node")(
                node(item.nodeId), v.span(v.className := "progress")(s"$current/$total")
              ),
              v.div(v.className := "progress-bar")(
                v.progress(v.valueAttr := current, v.max := total)()
              )
            )
          })
        )
      ),
      Option.when(sync.synced.nonEmpty)(
        v.section(v.className := "synced")(
          v.h2()("Synced"),
          // end() prepends and a parent may finish more than once.
          v.ul()(sync.synced.zipWithIndex.map { case (done, index) =>
            v.li(v.key := s"${done.nodeId.uuid}:${sync.synced.size - index}")(
              v.section(v.className := "parent-node")(
                node(done.nodeId),
                done.range.map { case (start, end) =>
                  v.span(v.className := "result")(
                    v.span(v.className := "range")(s"$start to $end"),
                    v.span(v.className := "changes")(s"(${end - start + 1} changes)")
                  )
                },
                done.error.map(error => v.span(v.className := "error")(error))
              )
            )
          }),
          v.div(v.className := "buttons")(
            v.button(
              v.`type` := "button", v.disabled := busy,
              v.onClick := (_ => if (!busy) dispatch(Msg.Close))
            )("OK")
          )
        )
      )
    )
  }

  private def sectionSyncing(
      parentSync: ParentSync
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "syncing")(
      h2()("Syncing"),
      ul()(
        parentSync.syncing.map(progress => {
          val current = progress.progress.toString()
          val total = progress.total.toString()
          li(key := progress.nodeId.uuid)(
            section(className := "parent-node")(
              spanNode(progress.nodeId),
              span(className := "progress")(s"${current}/${total}")
            ),
            div(className := "progress-bar")(
              html.progress(value := current, max := total)
            )
          )
        })
      )
    )

  private def sectionSynced(
      parentSync: ParentSync
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    section(className := "synced")(
      h2()("Synced"),
      ul()(
        parentSync.synced.map(done => {
          li(key := done.nodeId.uuid)(
            section(className := "parent-node")(
              spanNode(done.nodeId),
              done.range.map(range =>
                span(className := "result")(
                  span(className := "range")(s"${range._1} to ${range._2}"),
                  span(className := "changes")(
                    s"(${range._2 - range._1 + 1} changes)"
                  )
                )
              ),
              Nullable.toOption(done.error).map(error =>
                span(className := "error")(error)
              )
            )
          )
        })
      ),
      div(className := "buttons")(
        button(
          `type` := "button",
          disabled := !parentSync.syncing.isEmpty,
          onClick := (_ => dispatch(Msg.Close))
        )("OK")
      )
    )

  private def spanNode(
      id: Id[Node]
  )(using context: Context, dispatch: Into[AppMsg] => Unit): ReactNode =
    context.repo.nodes.get(id).map(PartsNode.spanNode)
      .getOrElse(
        span(className := "node not-found")(
          s"Node not found: ${id}"
        )
      )
}
