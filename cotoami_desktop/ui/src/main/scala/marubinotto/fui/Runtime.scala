package marubinotto.fui

import scala.collection.mutable.Map as MutableMap
import scala.scalajs.js
import org.scalajs.dom
import org.scalajs.dom.{Element, Event, URL}

import cats.effect.{Deferred, FiberIO, IO, Ref, Resource}
import cats.effect.std.{Dispatcher, Mutex, Queue, Supervisor}
import cats.syntax.all.*
import marubinotto.react.ReactNode
import marubinotto.vdom.Local

type Runtime[M, A] = RuntimeOf[M, A, ReactNode]

private type Item[A] = Either[A, Local.Work]

// Retained callbacks capture only this gate. Disconnect both the dispatcher
// and the queue (which may contain arbitrary application closures) on close.
private final class Inbox[A](
    private var destination: Option[(Dispatcher[IO], Queue[IO, Item[A]])]
) {
  def active: Boolean = destination.isDefined
  def close(): Unit = destination = None
  def offer(item: Item[A]): IO[Unit] =
    IO.defer(destination.fold(IO.unit)(_._2.offer(item)))

  private def submit(item: Item[A]): Unit =
    destination.foreach(_._1.unsafeRunAndForget(offer(item)))

  val dispatch: A => Unit = msg => submit(Left(msg))
  val enqueue: Local.Work => Unit = work => submit(Right(work))
}

final class RuntimeOf[Model, Msg, View] private (
    val program: ProgramOf[Model, Msg, View],
    inbox: Inbox[Msg],
    failure: Deferred[IO, Throwable],
    onError: RuntimeError => IO[Unit]
) {
  private def active = inbox.active

  /** Observe the first fatal loop error. The owner remains responsible for
    * release.
    */
  def awaitFailure: IO[Throwable] = failure.get

  private[fui] def awaitTermination: IO[Unit] =
    awaitFailure.flatMap(error =>
      report(RuntimeError.UpdateLoop(error)) *> IO.raiseError[Unit](error)
    )

  private def report(error: RuntimeError): IO[Unit] =
    IO.defer(onError(error)).handleErrorWith { reportingError =>
      (RuntimeError.log(error) *> IO(
        dom.console.error(
          "Scalafui error handler failed",
          reportingError.toString
        )
      )).handleErrorWith(_ => IO.unit)
    }

  def dispatch(msg: Msg): Unit = inbox.dispatch(msg)

  def onPushUrl(url: URL): Unit =
    if (active) program.onUrlChange.foreach(f => dispatch(f(url)))

  // The public handle has no back reference to this resource-owned session.
  private final class Session(
      render: View => Unit,
      queue: Queue[IO, Item[Msg]],
      supervisor: Supervisor[IO],
      debounceLock: Mutex[IO],
      private var state: Model
  ) {
    private val subs: MutableMap[String, FiberIO[Unit]] = MutableMap()
    private val debounceTimers: MutableMap[String, (Object, FiberIO[Unit])] =
      MutableMap()

    def messageLoop: IO[Unit] =
      processNextMessage.foreverM.void.handleErrorWith { error =>
        IO.uncancelable(_ => stopAccepting *> failure.complete(error).void)
      }

    private def offer(msg: Msg): IO[Unit] = inbox.offer(Left(msg))

    def commit(change: (Model, Cmd[Msg])): IO[Unit] = IO.defer {
      val (model, cmd) = change
      if (!active) IO.unit
      else {
        state = model
        render(program.view(model, inbox.dispatch))
        run(cmd) *> updateSubs(model)
      }
    }

    def run(cmd: Cmd[Msg]): IO[Unit] = IO.defer {
      if (!active) IO.unit
      else
        cmd match {
          case cmd @ Cmd.One(_, Some(debounce)) => runDebounced(cmd, debounce)
          case cmd: Cmd.One[Msg] => runOne(cmd)
          case Cmd.Batch(cmds*)  => cmds.toList.traverse_(run)
        }
    }

    private def runDebounced(
        cmd: Cmd.One[Msg],
        debounce: Cmd.Debounce
    ): IO[Unit] = IO.uncancelable { _ =>
      val Cmd.Debounce(key, delay) = debounce
      debounceLock.lock.surround {
        for {
          previous <- IO(debounceTimers.remove(key))
          token = new Object()
          fiber <- supervisor.supervise(
            IO.sleep(delay) *>
              fireDebounced(cmd, key, token)
          )
          _ <- IO(debounceTimers.update(key, (token, fiber)))
        } yield previous
      }.flatMap(_.traverse_(_._2.cancel))
    }

    private def fireDebounced(
        cmd: Cmd.One[Msg],
        key: String,
        token: Object
    ): IO[Unit] = debounceLock.lock.surround(IO.uncancelable { _ =>
      IO(debounceTimers.get(key).exists(_._1 eq token)).flatMap {
        case true  => IO(debounceTimers.remove(key)) *> runOne(cmd)
        case false => IO.unit
      }
    })

    private def runOne(cmd: Cmd.One[Msg]): IO[Unit] = IO.defer {
      if (active)
        supervisor.supervise(
          cmd.io.flatMap(_.traverse_(offer))
            .handleErrorWith(error => report(RuntimeError.Command(error)))
        ).void
      else IO.unit
    }

    private def updateSubs(model: Model): IO[Unit] = IO.defer {
      val nextSubs = Sub.toMap(program.subscriptions(model))
      val keysToAdd = nextSubs.keySet.diff(subs.keySet).toList
      val keysToRemove = subs.keySet.diff(nextSubs.keySet).toList
      keysToRemove.traverse_(key =>
        IO(subs.remove(key)).flatMap(_.traverse_(_.cancel))
      ) *>
        keysToAdd.traverse_(key =>
          supervisor.supervise(
            nextSubs(key).evalMap(offer).compile.drain
              .handleErrorWith(error =>
                report(RuntimeError.Subscription(key, error))
              )
          )
            .flatMap(fiber => IO { subs.update(key, fiber) })
        )
    }

    private def processNextMessage: IO[Unit] =
      queue.take.flatMap { item =>
        IO.defer {
          if (!active) IO.unit
          else item match {
            case Right(work) =>
              work.run()
              IO.unit
            case Left(msg) =>
              val change = program.update(msg, state)
              if (program.skipUnchanged &&
                  (change._1.asInstanceOf[AnyRef] eq state.asInstanceOf[AnyRef]) &&
                  change._2 == Cmd.none)
                updateSubs(state)
              else commit(change)
          }
        } *> IO.cede
      }

    def stopAccepting: IO[Unit] = IO(inbox.close())

    def clearTimers: IO[Unit] =
      debounceLock.lock.surround(IO {
        val pending = debounceTimers.values.toList
        debounceTimers.clear()
        pending
      }).flatMap(_.traverse_(_._2.cancel))

    def urlListener: Resource[IO, Unit] = program.onUrlChange match {
      case None => Resource.unit[IO]
      case Some(_) =>
        Resource.make(IO {
          val listener: js.Function1[Event, Unit] =
            (_: Event) => if (active) onPushUrl(new URL(dom.window.location.href))
          dom.window.addEventListener("popstate", listener)
          listener
        })(listener =>
          IO(dom.window.removeEventListener("popstate", listener))
        ).void
    }
  }
}

object Runtime {
  def make[Model, Msg](
      container: Element,
      program: Program[Model, Msg],
      onError: RuntimeError => IO[Unit] = RuntimeError.log
  ): Resource[IO, Runtime[Model, Msg]] =
    RuntimeOf.acquire(container, Renderer.react, _ => program, onError)
}

object RuntimeOf {
  private[fui] def acquire[Model, Msg, View](
      container: Element,
      renderer: Renderer[View],
      create: (Local.Work => Unit) => ProgramOf[Model, Msg, View],
      onError: RuntimeError => IO[Unit]
  ): Resource[IO, RuntimeOf[Model, Msg, View]] =
    for {
      render <- Renderer.exclusive(container, renderer)
      dispatcher <- Dispatcher.sequential[IO]
      supervisor <- Supervisor[IO](await = false)
      debounceLock <- Resource.eval(Mutex[IO])
      queue <- Resource.eval(Queue.unbounded[IO, Item[Msg]])
      inbox <- Resource.make(IO(new Inbox(Some((dispatcher, queue)))))(i => IO(i.close()))
      program <- Resource.eval(IO(create(inbox.enqueue)))
      failure <- Resource.eval(Deferred[IO, Throwable])
      init <- Resource.eval(IO(program.init(new URL(dom.window.location.href))))
      handle = new RuntimeOf(program, inbox, failure, onError)
      runtime = new handle.Session(render, queue, supervisor, debounceLock, init._1)
      // Finalizers run in reverse acquisition order: close inputs, stop work, unmount.
      loop <- Resource.make(Ref.of[IO, Option[FiberIO[Unit]]](None))(ref =>
        ref.get.flatMap(_.traverse_(_.cancel))
      )
      _ <- Resource.onFinalize(runtime.clearTimers)
      _ <- runtime.urlListener
      _ <- Resource.onFinalize(runtime.stopAccepting)
      _ <- Resource.eval(runtime.commit((init._1, Cmd.none)))
      _ <- Resource.eval(IO.uncancelable { _ =>
        runtime.messageLoop.start.flatMap(fiber => loop.set(Some(fiber)))
      })
      _ <- Resource.eval(runtime.run(init._2))
    } yield handle
}
