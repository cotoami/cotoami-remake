package marubinotto.fui

import scala.concurrent.duration.*
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import cats.effect.{Deferred, IO, Resource}
import cats.syntax.all.*
import cats.effect.unsafe.implicits.global
import org.scalajs.dom
import org.scalatest.funsuite.AsyncFunSuite
import marubinotto.react.html.div

@js.native
@JSImport("jsdom", "JSDOM")
class TestDOM(
    @scala.annotation.unused html: String,
    @scala.annotation.unused options: js.Object
) extends js.Object {
  val window: js.Dynamic = js.native
}

class RuntimeSpec extends AsyncFunSuite {
  override implicit def executionContext: scala.concurrent.ExecutionContext =
    org.scalajs.macrotaskexecutor.MacrotaskExecutor

  private def environment = Resource.make(IO {
    val previousWindow = js.Dynamic.global.globalThis.window
    val previousDocument = js.Dynamic.global.globalThis.document
    val env = new TestDOM(
      "<div id='app'></div>",
      js.Dynamic.literal(url = "https://example.test/")
    )
    js.Dynamic.global.globalThis.window = env.window
    js.Dynamic.global.globalThis.document = env.window.document
    (env, previousWindow, previousDocument)
  }) { case (env, previousWindow, previousDocument) =>
    IO.sleep(20.millis) *> IO {
      env.window.close()
      js.Dynamic.global.globalThis.window = previousWindow
      js.Dynamic.global.globalThis.document = previousDocument
    }
  }

  test("fresh equal models render before reconciliation and command execution") {
    environment.use { _ =>
      for {
        done <- Deferred[IO, Unit]
        trace = scala.collection.mutable.ArrayBuffer.empty[String]
        program = Program[List[Int], Unit](
          _ => (List(1), Cmd.none),
          (_, _) => { trace += "view"; div("equal") },
          (_, _) => {
            trace += "update"
            (List(1), Cmd.exec(IO { trace += "effect" } *> done.complete(())))
          },
          _ => { trace += "subs"; Sub.Empty },
          skipUnchanged = true
        )
        _ <- Browser.mount(dom.document.getElementById("app"), program).use { runtime =>
          IO(runtime.dispatch(())) *> done.get.timeout(2.seconds)
        }
      } yield {
        assert(trace.filterNot(_ == "effect").toList == List("view", "subs", "update", "view", "subs"))
        assert(trace.indexOf("effect") > trace.lastIndexOf("view"))
      }
    }.unsafeToFuture()
  }

  for (skip <- Seq(false, true)) {
    test(s"unchanged model preserves commands, subscriptions and dispatch (skip=$skip)") {
      environment.use { _ =>
        for {
          done <- Deferred[IO, Unit]
          model = new Object
          callbacks = scala.collection.mutable.ArrayBuffer.empty[Int => Unit]
          subscriptions = scala.collection.mutable.ArrayBuffer.empty[Object]
          program = Program[Object, Int](
            _ => (model, Cmd.none),
            (_, send) => {
              callbacks += send
              div("mounted")
            },
            (msg, current) => msg match {
              case 0 => (current, Cmd.none)
              case 1 => (current, Cmd.One.pure(2))
              case _ => (new Object, Cmd.exec(done.complete(())))
            },
            current => { subscriptions += current; Sub.Empty },
            skipUnchanged = skip
          )
          result <- Runtime.make(dom.document.getElementById("app"), program).use { runtime =>
            IO { runtime.dispatch(0); runtime.dispatch(1) } *>
              done.get.timeout(2.seconds) *> IO {
                assert(callbacks.size == (if (skip) 3 else 4))
                assert(callbacks.forall(_ eq callbacks.head))
                assert(subscriptions.size == 4 && (subscriptions.last ne model))
              }
          }
        } yield result
      }.unsafeToFuture()
    }
  }

  test(
    "reentrant dispatch is queued and updates are processed without nesting"
  ) {
    environment.use { _ =>
      (for {
        done <- Resource.eval(Deferred[IO, Unit])
        events = scala.collection.mutable.ArrayBuffer.empty[String]
        runtimeRef = new Array[Runtime[Int, Int]](1)
        runtime <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ => (0, Cmd.none),
            (model, _) => div(model.toString),
            (msg, model) => {
              events += s"start-$msg-$model"
              if (msg == 1) runtimeRef(0).dispatch(2)
              events += s"end-$msg"
              (
                model + msg,
                if (msg == 2) Cmd(done.complete(()).as(None)) else Cmd.none
              )
            }
          )
        )
        _ <- Resource.eval(IO {
          runtimeRef(0) = runtime; runtime.dispatch(1)
        })
        _ <- Resource.eval(done.get.timeout(2.seconds))
      } yield assert(
        events.toList == List("start-1-0", "end-1", "start-2-1", "end-2")
      )).use(result => IO.pure(result))
    }.unsafeToFuture()
  }

  test("dispatch from one callback preserves message order") {
    environment.use { _ =>
      for {
        done <- Deferred[IO, List[Int]]
        program = Program[List[Int], Int](
          _ => (Nil, Cmd.none),
          (_, _) => div("mounted"),
          (msg, model) => {
            val next = msg :: model
            (next, if (next.size == 1000) Cmd.exec(done.complete(next.reverse)) else Cmd.none)
          }
        )
        received <- Browser.mount(dom.document.getElementById("app"), program).use { runtime =>
          IO((1 to 1000).foreach(runtime.dispatch)) *> done.get
        }
      } yield assert(received == (1 to 1000).toList)
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("initial view and subscription evaluation precede the initial command") {
    environment.use { _ =>
      (for {
        done <- Resource.eval(Deferred[IO, Unit])
        events = scala.collection.mutable.ArrayBuffer.empty[String]
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ => (7, Cmd(IO { events += "command"; Some(1) })),
            (model, _) => { events += s"view-$model"; div(model.toString) },
            (_, model) => (model + 1, Cmd(done.complete(()).as(None))),
            _ => { events += "subscriptions"; Sub.Empty }
          )
        )
        _ <- Resource.eval(done.get.timeout(2.seconds))
      } yield assert(
        events.take(4).toList == List(
          "view-7",
          "subscriptions",
          "command",
          "view-8"
        )
      )).use(result => IO.pure(result))
    }.unsafeToFuture()
  }

  test(
    "a burst of messages is retained and debounced commands keep only the last value"
  ) {
    environment.use { _ =>
      (for {
        done <- Resource.eval(Deferred[IO, (Int, Int)])
        runtime <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ => (0, Cmd.none),
            (model, _) => div(model.toString),
            (msg, model) =>
              if (msg < 0) (model, Cmd(done.complete((model, msg)).as(None)))
              else
                (model + 1, Browser.send(-msg).debounce("burst", 30.millis))
          )
        )
        _ <- Resource.eval(IO((1 to 100).foreach(runtime.dispatch)))
        count <- Resource.eval(done.get.timeout(3.seconds))
      } yield assert(count == (100, -100))).use(result => IO.pure(result))
    }.unsafeToFuture()
  }

  test("pushUrl and popstate dispatch URL changes") {
    environment.use { env =>
      (for {
        pushed <- Resource.eval(Deferred[IO, String])
        popped <- Resource.eval(Deferred[IO, String])
        runtime <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, String](
            _ => (0, Cmd.none),
            (model, _) => div(model.toString),
            (msg, model) =>
              (
                model + 1,
                Cmd(
                  (if (model == 0) pushed else popped).complete(msg).as(None)
                )
              ),
            onUrlChange = Some(_.pathname)
          )
        )
        _ <- Resource.eval(
          IO(runtime.onPushUrl(new dom.URL("https://example.test/pushed")))
        )
        first <- Resource.eval(pushed.get.timeout(2.seconds))
        _ <- Resource.eval(IO {
          dom.window.history.pushState(null, "", "/popped")
          env._1.window.dispatchEvent(
            js.Dynamic.newInstance(env._1.window.PopStateEvent)("popstate")
          )
        })
        second <- Resource.eval(popped.get.timeout(2.seconds))
      } yield assert(first == "/pushed" && second == "/popped")).use(result =>
        IO.pure(result)
      )
    }.unsafeToFuture()
  }

  test(
    "subscriptions retain identity, cancel on removal, and restart when re-added"
  ) {
    environment.use { _ =>
      (for {
        starts <- Resource.eval(cats.effect.Ref.of[IO, Int](0))
        started <- Resource.eval(cats.effect.std.Queue.unbounded[IO, Int])
        stopped <- Resource.eval(cats.effect.std.Queue.unbounded[IO, Unit])
        updated <- Resource.eval(cats.effect.std.Queue.unbounded[IO, Unit])
        sub = Sub.fromResource[Boolean]("external") { _ =>
          Resource.make(starts.updateAndGet(_ + 1).flatMap(started.offer))(
            _ => stopped.offer(())
          )
        }
        runtime <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Boolean, Boolean](
            _ => (true, Cmd.none),
            (model, _) => div(model.toString),
            (msg, _) => (msg, Cmd(updated.offer(()).as(None))),
            active => if (active) sub else Sub.Empty
          )
        )
        first <- Resource.eval(started.take.timeout(2.seconds))
        _ <- Resource.eval(IO(runtime.dispatch(true)))
        _ <- Resource.eval(updated.take.timeout(2.seconds))
        unchanged <- Resource.eval(starts.get)
        _ <- Resource.eval(IO(runtime.dispatch(false)))
        _ <- Resource.eval(updated.take.timeout(2.seconds))
        _ <- Resource.eval(stopped.take.timeout(2.seconds))
        _ <- Resource.eval(IO(runtime.dispatch(true)))
        _ <- Resource.eval(updated.take.timeout(2.seconds))
        second <- Resource.eval(started.take.timeout(2.seconds))
        _ <- Resource.eval(IO(runtime.dispatch(false)))
        _ <- Resource.eval(stopped.take.timeout(2.seconds))
      } yield assert(first == 1 && unchanged == 1 && second == 2)).use(
        result => IO.pure(result)
      )
    }.unsafeToFuture()
  }

  test("subscription re-addition waits for the previous cleanup to finish") {
    environment.use { _ =>
      for {
        events <- cats.effect.Ref.of[IO, List[String]](Nil)
        starts <- cats.effect.Ref.of[IO, Int](0)
        firstStarted <- Deferred[IO, Unit]
        secondStarted <- Deferred[IO, Unit]
        cleanupStarted <- Deferred[IO, Unit]
        allowCleanup <- Deferred[IO, Unit]
        sub = Sub.fromResource[Boolean]("external") { _ =>
          Resource.make(
            starts.updateAndGet(_ + 1).flatMap { generation =>
              (events.update(_ :+ s"start-$generation") *>
                (if (generation == 1) firstStarted
                 else secondStarted).complete(()))
                .as(generation)
            }
          ) { generation =>
            events.update(_ :+ s"cleanup-start-$generation") *>
              cleanupStarted.complete(()) *> allowCleanup.get *>
              events.update(_ :+ s"cleanup-end-$generation")
          }.void
        }
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Boolean, Boolean](
            _ => (true, Cmd.none),
            (model, _) => div(model.toString),
            (msg, _) => (msg, Cmd.none),
            active => if (active) sub else Sub.Empty
          )
        ).use { runtime =>
          (for {
            _ <- firstStarted.get
            _ <- IO { runtime.dispatch(false); runtime.dispatch(true) }
            _ <- cleanupStarted.get
            before <- events.get
            _ <- IO(assert(before == List("start-1", "cleanup-start-1")))
            _ <- allowCleanup.complete(())
            _ <- secondStarted.get
            after <- events.get
            _ <- IO(
              assert(
                after == List(
                  "start-1",
                  "cleanup-start-1",
                  "cleanup-end-1",
                  "start-2"
                )
              )
            )
          } yield ()).timeout(2.seconds)
            .guarantee(allowCleanup.complete(()).void)
        }
      } yield succeed
    }.unsafeToFuture()
  }

  test("batch commands run independently and both results reach update") {
    environment.use { _ =>
      for {
        slowStarted <- Deferred[IO, Unit]
        allowSlow <- Deferred[IO, Unit]
        fastUpdated <- Deferred[IO, Unit]
        slowUpdated <- Deferred[IO, Unit]
        updates = scala.collection.mutable.ArrayBuffer.empty[String]
        slow = Cmd[String](
          slowStarted.complete(()) *> allowSlow.get.as(Some("slow"))
        )
        fast = Cmd[String](slowStarted.get.as(Some("fast")))
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, String](
            _ => (0, Cmd.Batch(slow, fast)),
            (model, _) => div(model.toString),
            (msg, model) => {
              updates += msg
              val updated = if (msg == "fast") fastUpdated else slowUpdated
              (model + 1, Cmd(updated.complete(()).as(None)))
            }
          )
        ).use { _ =>
          (for {
            _ <- fastUpdated.get
            _ <- IO(assert(updates.toList == List("fast")))
            _ <- allowSlow.complete(())
            _ <- slowUpdated.get
            _ <- IO(assert(updates.toList == List("fast", "slow")))
          } yield ()).timeout(2.seconds)
        }
      } yield succeed
    }.unsafeToFuture()
  }

  test(
    "normal, failed and canceled use await command and subscription cleanup exactly once"
  ) {
    environment.use { _ =>
      List("normal", "failed", "canceled").traverse_ { mode =>
        for {
          commandStarted <- Deferred[IO, Unit]
          subStarted <- Deferred[IO, Unit]
          cleanups <- cats.effect.Ref.of[IO, List[String]](Nil)
          command = Cmd[Unit](
            (commandStarted.complete(()) *> IO.never[Option[Unit]])
              .guarantee(
                IO.sleep(10.millis) *> cleanups.update("command" :: _)
              )
          )
          sub = Sub.fromResource[Unit]("cleanup") { _ =>
            Resource.make(subStarted.complete(()))(_ =>
              IO.sleep(10.millis) *> cleanups.update("sub" :: _)
            ).void
          }
          resource = Runtime.make(
            dom.document.getElementById("app"),
            Program[Int, Unit](
              _ => (0, command),
              (model, _) => div(model.toString),
              (_, model) => (model, Cmd.none),
              _ => sub
            )
          )
          ready = commandStarted.get *> subStarted.get
          _ <- mode match {
            case "normal" => resource.use(_ => ready)
            case "failed" =>
              resource.use(_ =>
                ready *> IO.raiseError[Unit](new Exception("use failed"))
              )
                .attempt.flatMap(result => IO(assert(result.isLeft)))
            case _ =>
              for {
                fiber <- resource.use(_ => ready *> IO.never).start
                _ <- ready
                _ <- fiber.cancel
              } yield ()
          }
          result <- cleanups.get
          _ <- IO {
            assert(result.sorted == List("command", "sub"))
            assert(dom.document.getElementById("app").childNodes.length == 0)
          }
        } yield ()
      }.as(succeed)
    }.timeout(5.seconds).unsafeToFuture()
  }

  test(
    "Batch emits independently and debounce does not cancel an already started command"
  ) {
    environment.use { _ =>
      for {
        started <- Deferred[IO, Unit]
        finish <- Deferred[IO, Unit]
        seen <- cats.effect.std.Queue.unbounded[IO, Int]
        canceled <- cats.effect.Ref.of[IO, Boolean](false)
        slow = (started.complete(()) *> finish.get.as(1))
          .onCancel(canceled.set(true)).toCmd.debounce("search", 1.millis)
        program = Program[Int, Int](
          _ => (0, Cmd.Batch(slow, IO.pure(2).toCmd) ++ Cmd.none),
          (model, _) => div(model.toString),
          (msg, model) =>
            if (msg == 0)
              (model, IO.pure(3).toCmd.debounce("search", 1.millis))
            else (model, Cmd.exec(seen.offer(msg)))
        )
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          program
        ).use { runtime =>
          for {
            _ <- started.get
            immediate <- seen.take
            _ <- IO(runtime.dispatch(0))
            replacement <- seen.take
            _ <- finish.complete(())
            original <- seen.take
            wasCanceled <- canceled.get
          } yield {
            assert(List(immediate, replacement, original) == List(2, 3, 1))
            assert(!wasCanceled)
          }
        }
      } yield succeed
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "debounce keys are independent and non-positive delays run without waiting"
  ) {
    environment.use { _ =>
      for {
        seen <- cats.effect.std.Queue.unbounded[IO, Int]
        program = Program[Int, Int](
          _ =>
            (
              0,
              Cmd.Batch(
                IO.pure(1).toCmd.debounce("a", 50.millis),
                IO.pure(2).toCmd.debounce("a", 50.millis),
                IO.pure(3).toCmd.debounce("b", 50.millis),
                IO.pure(4).toCmd.debounce("zero", Duration.Zero),
                IO.pure(5).toCmd.debounce("negative", (-1).second)
              )
            ),
          (model, _) => div(model.toString),
          (msg, model) => (model, Cmd.exec(seen.offer(msg)))
        )
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          program
        ).use { _ =>
          for {
            values <- List.fill(4)(seen.take).sequence
            _ <- IO.sleep(80.millis)
            extra <- seen.tryTake
          } yield {
            assert(values.sorted == List(2, 3, 4, 5))
            assert(extra.isEmpty)
          }
        }
      } yield succeed
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "release clears pending debounce and ignores retained dispatch callbacks"
  ) {
    environment.use { _ =>
      for {
        executions <- cats.effect.Ref.of[IO, Int](0)
        updates = scala.collection.mutable.ArrayBuffer.empty[Int]
        runtime <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ =>
              (
                0,
                Cmd(executions.update(_ + 1).as(None)).debounce(
                  "pending",
                  100.millis
                )
              ),
            (model, _) => div(model.toString),
            (msg, model) => { updates += msg; (model, Cmd.none) }
          )
        ).use(IO.pure)
        _ <- IO(runtime.dispatch(1))
        _ <- IO.sleep(150.millis)
        count <- executions.get
      } yield assert(count == 0 && updates.isEmpty)
    }.unsafeToFuture()
  }

  test(
    "URL registrations are removed and another independently owned Runtime survives"
  ) {
    environment.use { env =>
      for {
        seen <- cats.effect.std.Queue.unbounded[IO, String]
        conversions = scala.collection.mutable.ArrayBuffer.empty[String]
        other <- IO {
          val element = dom.document.createElement("div")
          dom.document.body.appendChild(element)
          element
        }
        program = (name: String) =>
          Program[Int, String](
            _ => (0, Cmd.none),
            (model, _) => div(model.toString),
            (msg, model) => (model, Cmd(seen.offer(msg).as(None))),
            onUrlChange = Some(url => {
              conversions += name; name + url.pathname
            })
          )
        _ <- Browser.mount(other, program("live")).use { _ =>
          Browser.mount(
            dom.document.getElementById("app"),
            program("closed")
          )
            .use(_ => IO.unit) *>
            Browser.pushUrl("/push") *>
            seen.take.flatMap(msg => IO(assert(msg == "live/push"))) *>
            IO(
              env._1.window.dispatchEvent(
                js.Dynamic.newInstance(env._1.window.PopStateEvent)(
                  "popstate"
                )
              )
            ) *>
            seen.take.flatMap(msg => IO(assert(msg == "live/push")))
        }
        _ <- Browser.pushUrl("/after")
      } yield assert(conversions.toList == List("live", "live"))
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "startup failures unmount the root and unregister popstate before remounting"
  ) {
    environment.use { env =>
      val stages = List("init", "view", "subscriptions")
      stages.traverse_ { stage =>
        val conversions = scala.collection.mutable.ArrayBuffer.empty[String]
        val failure = new Exception(stage)
        val program = Program[Int, Unit](
          _ => if (stage == "init") throw failure else (0, Cmd.none),
          (model, _) =>
            if (stage == "view") throw failure else div(model.toString),
          (_, model) => (model, Cmd.none),
          _ => if (stage == "subscriptions") throw failure else Sub.Empty,
          Some(_ => { conversions += "url"; () })
        )
        for {
          result <- Runtime.make(
            dom.document.getElementById("app"),
            program
          ).use(_ => IO.unit).attempt
          _ <- IO {
            env._1.window.dispatchEvent(
              js.Dynamic.newInstance(env._1.window.PopStateEvent)("popstate")
            )
            assert(result == Left(failure))
            assert(conversions.isEmpty)
            assert(dom.document.getElementById("app").childNodes.length == 0)
          }
          _ <- Runtime.make(
            dom.document.getElementById("app"),
            program.copy[Int, Unit](
              init = _ => (0, Cmd.none),
              view = (_, _) => div("remounted"),
              subscriptions = _ => Sub.Empty
            )
          ).use(_ => IO.unit)
        } yield ()
      }.as(succeed)
    }.unsafeToFuture()
  }

  test(
    "a failing listener finalizer still cancels subscriptions and unmounts React"
  ) {
    environment.use { env =>
      for {
        started <- Deferred[IO, Unit]
        cleaned <- Deferred[IO, Unit]
        original <- IO(env._1.window.removeEventListener)
        result <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Unit](
            _ => (0, Cmd.none),
            (_, _) => div("mounted"),
            (_, model) => (model, Cmd.none),
            _ =>
              Sub.fromResource[Unit]("cleanup")(_ =>
                Resource.make(started.complete(()))(_ =>
                  cleaned.complete(()).void
                ).void
              ),
            Some(_ => ())
          )
        ).use { _ =>
          started.get *> IO.sleep(30.millis) *> IO {
            assert(
              dom.document.getElementById("app").textContent == "mounted"
            )
            env._1.window.removeEventListener = (
                (
                    name: String,
                    listener: js.Any
                ) => {
                  original.call(env._1.window, name, listener)
                  throw new RuntimeException("remove failed")
                }
            ): js.Function2[String, js.Any, Unit]
          }
        }.attempt.guarantee(IO {
          env._1.window.removeEventListener = original
        })
        cleanup <- cleaned.tryGet
      } yield {
        assert(result.isLeft)
        assert(cleanup.contains(()))
        assert(dom.document.getElementById("app").childNodes.length == 0)
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "command and subscription failures report once while other work continues"
  ) {
    environment.use { _ =>
      for {
        errors <- cats.effect.std.Queue.unbounded[IO, RuntimeError]
        started <- cats.effect.Ref.of[IO, Int](0)
        updates <- cats.effect.std.Queue.unbounded[IO, Int]
        commandError = new Exception("command")
        subError = new Exception("subscription")
        _ <- Runtime.make(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ =>
              (
                0,
                Cmd.Batch(
                  Cmd.exec(IO.raiseError[Unit](commandError)),
                  Browser.send(1)
                )
              ),
            (model, _) => div(model.toString),
            (msg, model) => (model + 1, Cmd.exec(updates.offer(msg))),
            _ =>
              Sub.Impl(
                "failed",
                fs2.Stream.eval(
                  started.update(_ + 1) *>
                    IO.raiseError[Int](subError)
                )
              ).combine(Sub.Impl("live", fs2.Stream.emit(2)))
          ),
          errors.offer
        ).use { runtime =>
          for {
            first <- errors.take
            second <- errors.take
            a <- updates.take
            b <- updates.take
            _ <- IO(runtime.dispatch(3))
            c <- updates.take
            count <- started.get
            extra <- errors.tryTake
            _ <- IO {
              assert(
                Set(first, second) == Set(
                  RuntimeError.Command(commandError),
                  RuntimeError.Subscription("failed", subError)
                )
              )
              assert(Set(a, b) == Set(1, 2) && c == 3)
              assert(count == 1 && extra.isEmpty)
            }
          } yield ()
        }
      } yield succeed
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("mount exposes dispatch and fatal failures without interrupting use") {
    environment.use { _ =>
      List("update", "view", "subscriptions").traverse_ { stage =>
        val failure = new Exception(stage)
        val seen = scala.collection.mutable.ArrayBuffer.empty[Int]
        Browser.mount(
          dom.document.getElementById("app"),
          Program[Int, Int](
            _ => (0, Cmd.none),
            (model, _) =>
              if (model == 1 && stage == "view") throw failure
              else div(model.toString),
            (msg, _) => {
              seen += msg
              if (stage == "update") throw failure
              (msg, Cmd.none)
            },
            model =>
              if (model == 1 && stage == "subscriptions") throw failure
              else Sub.Empty
          )
        ).use { runtime =>
          for {
            _ <- IO(runtime.dispatch(1))
            error <- runtime.awaitFailure
            _ <- IO(runtime.dispatch(2))
            again <- runtime.awaitFailure
            _ <- IO.cede
            _ <- IO(
              assert(
                (error eq failure) && (again eq failure) && seen.toList == List(
                  1
                )
              )
            )
          } yield ()
        }
      }.as(succeed)
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "reporter exceptions do not prevent other commands or fatal resource release"
  ) {
    environment.use { _ =>
      List(true, false).traverse_ { synchronous =>
        for {
          attempted <- Deferred[IO, Unit]
          continued <- Deferred[IO, Unit]
          reporterError = new Exception("reporter")
          reporter = (_: RuntimeError) => {
            attempted.complete(()).unsafeRunAndForget()
            if (synchronous) throw reporterError
            else IO.raiseError[Unit](reporterError)
          }
          _ <- Runtime.make(
            dom.document.getElementById("app"),
            Program[Int, Unit](
              _ =>
                (
                  0,
                  Cmd.Batch(
                    Cmd.exec(IO.raiseError[Unit](new Exception("command"))),
                    Cmd.exec(attempted.get *> continued.complete(()))
                  )
                ),
              (_, _) => div("mounted"),
              (_, model) => (model, Cmd.none)
            ),
            reporter
          ).use(_ => continued.get)
          fatal = new Exception("fatal")
          result <- Browser.run(
            dom.document.getElementById("app"),
            Program[Int, Unit](
              _ => (0, Browser.send(())),
              (_, _) => div("mounted"),
              (_, _) => throw fatal
            ),
            reporter
          ).attempt
          _ <- IO {
            assert(result == Left(fatal))
            assert(dom.document.getElementById("app").childNodes.length == 0)
          }
        } yield ()
      }.as(succeed)
    }.timeout(3.seconds).unsafeToFuture()
  }

  test(
    "Browser.run releases work and URL listeners on failure and cancellation"
  ) {
    environment.use { env =>
      List(true, false).traverse_ { fail =>
        for {
          commandStarted <- Deferred[IO, Unit]
          subStarted <- Deferred[IO, Unit]
          trigger <- Deferred[IO, Unit]
          cleaned <- cats.effect.Ref.of[IO, Set[String]](Set.empty)
          reports <- cats.effect.Ref.of[IO, List[RuntimeError]](Nil)
          timerRan <- cats.effect.Ref.of[IO, Boolean](false)
          failure = new Exception("update")
          conversions = scala.collection.mutable.ArrayBuffer.empty[String]
          program = Program[Int, Unit](
            _ =>
              (
                0,
                Cmd.Batch(
                  Cmd.exec(
                    (commandStarted.complete(()) *> IO.never[Unit])
                      .guarantee(cleaned.update(_ + "command"))
                  ),
                  Cmd.exec(timerRan.set(true)).debounce("pending", 1.hour),
                  (commandStarted.get *> subStarted.get *> trigger.get).toCmd
                )
              ),
            (_, _) => div("mounted"),
            (_, _) => throw failure,
            _ =>
              Sub.fromResource[Unit]("live")(_ =>
                Resource.make(subStarted.complete(()))(_ =>
                  cleaned.update(_ + "subscription")
                ).void
              ),
            Some(_ => { conversions += "url"; () })
          )
          fiber <- Browser.run(
            dom.document.getElementById("app"),
            program,
            error => reports.update(_ :+ error)
          ).attempt.start
          _ <- commandStarted.get *> subStarted.get
          _ <- if (fail) trigger.complete(()).void else fiber.cancel
          outcome <- fiber.join
          result <-
            if (fail) outcome match {
              case cats.effect.Outcome.Succeeded(value) => value
              case other =>
                IO.raiseError(new Exception(s"Unexpected outcome: $other"))
            }
            else IO.pure(Right(()): Either[Throwable, Unit])
          releases <- cleaned.get
          errors <- reports.get
          ran <- timerRan.get
          _ <- Browser.pushUrl("/after")
          _ <- IO {
            env._1.window.dispatchEvent(
              js.Dynamic.newInstance(env._1.window.PopStateEvent)("popstate")
            )
            assert(releases == Set("command", "subscription"))
            assert(!ran && conversions.isEmpty)
            assert(dom.document.getElementById("app").childNodes.length == 0)
            assert(
              if (fail)
                result == Left(failure) && errors == List(
                  RuntimeError.UpdateLoop(failure)
                )
              else errors.isEmpty
            )
          }
        } yield ()
      }.as(succeed)
    }.timeout(3.seconds).unsafeToFuture()
  }


  import marubinotto.vdom.{Controller, Local, Memo, VNode, html}

  test("recording root serializes mount, immediate stream and initial effect") {
    environment.use { _ =>
      val events = scala.collection.mutable.ArrayBuffer.empty[String]
      val host = dom.document.getElementById("app")
      val recorder: Renderer[String] = _ => Resource.make(IO {
        events += "acquire"
        (s: String) => { events += s"render$s"; () }
      })(_ => IO { events += "release"; () })
      for {
        done <- Deferred[IO, Unit]
        program = ViewProgram[Int, String, String](
          _ => { events += "init"; (0, IO { events += "effect"; "cmd" }.toCmd) },
          (n, send) => {
            events += s"view$n"
            if (n == 0) send("mount")
            n.toString
          },
          (msg, n) => {
            events += msg
            (n + 1, if (n == 2) Cmd.exec(done.complete(())) else Cmd.none)
          },
          n => {
            events += s"sub$n"
            Sub.Impl("start", fs2.Stream.emit("stream"))
          }
        )
        _ <- Browser.mountWith(host, recorder)(_ => program).use { _ =>
          Browser.mountWith(host, recorder)(_ => program).use(_ => IO.unit).attempt
            .flatMap(result => IO(assert(result.isLeft))) *> done.get
        }
      } yield {
        assert(events.take(5).toList == List("acquire","init","view0","render0","sub0"))
        assert(events.indexOf("effect") < events.indexOf("cmd"))
        assert(events.filter(Set("mount","cmd","stream")).sorted.toList == List("cmd","mount","stream"))
        assert(events.filterNot(Set("effect","mount","cmd","stream")).drop(5).toList ==
          List("view1","render1","sub1","view2","render2","sub2","view3","render3","sub3","release"))
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("layout effects observe React commit independently of render return") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val trace = scala.collection.mutable.ArrayBuffer.empty[String]
      for {
        done <- Deferred[IO, Unit]
        marker = marubinotto.react.FunctionalComponent[Int] { n =>
          marubinotto.react.Hooks.useLayoutEffect(() => {
            trace += host.textContent
            done.complete(()).unsafeRunAndForget()
          })
          div(n.toString)
        }
        program = Program[Int, Unit](_ => (7, Cmd.none), (n, _) => marker(n),
          (_, n) => (n, Cmd.none), _ => { trace += "returned"; Sub.Empty })
        _ <- Browser.mount(host, program).use(_ => done.get)
      } yield assert(trace.toList == List("returned", "7"))
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("controller and handler offers preserve app/local FIFO and current scoped parts") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val trace = scala.collection.mutable.ArrayBuffer.empty[String]
      val part = Controller.Part.div()
      val local = Local.Kind[Int]()
      var submit: Local.Submit[Int] = _ => ()
      val controller = Controller.Kind[Int, Int] { (el, parts, send) =>
        new Controller.Instance[Int] {
          def record(): Unit = {
            require(host.contains(el))
            trace += parts(part).get.textContent
          }
          def mount(n: Int): Unit = { record(); send(1) }
          def update(n: Int): Unit = {
            record()
            if (n == 1) send(2)
          }
          def dispose(): Unit = { trace += "dispose"; send(99) }
        }
      }
      for {
        ready <- Deferred[IO, Unit]
        done <- Deferred[IO, Unit]
        _ <- Browser.mountWith(host, Renderer.vdom) { enqueue =>
          ViewProgram[Int, Int, VNode](
            _ => (0, Cmd.none),
            (n, send) => {
              trace += s"v$n"
              html.button(controller.bind(n)(send), html.onClick := { _ =>
                submit(_ + 1); send(3); submit(_ + 1); submit(identity); send(4)
              })(local(0, enqueue) { (s, next) =>
                submit = next
                html.div(part.bind)(s"$n/$s")
              })
            },
            (msg, _) => (msg, msg match {
              case 2 => Cmd.exec(ready.complete(()))
              case 4 => Cmd.exec(done.complete(()))
              case _ => Cmd.none
            }),
            n => { trace += s"s$n"; Sub.Empty }
          )
        }.use { _ =>
          ready.get *> IO(host.querySelector("button").asInstanceOf[dom.html.Button].click()) *>
            done.get *> IO(assert(host.textContent == "4/2"))
        }
        _ <- IO(submit(_ + 10))
      } yield {
        assert(host.childNodes.length == 0)
        assert(trace.toList == List("v0","0/0","s0","v1","1/0","s1","v2","2/0","s2",
          "2/1","v3","3/1","s3","3/2","v4","4/2","s4","dispose"))
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("React host shares the application FIFO and rejects work from closed visits") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val kind = Local.Kind[Int]()
      var submit: Local.Submit[Int] = _ => ()
      var send: Int => Unit = _ => ()
      var trace = Vector.empty[String]
      var released = 0
      def visible(text: String): IO[Unit] = IO.defer {
        if (host.textContent == text) IO.unit
        else IO.sleep(2.millis) *> visible(text)
      }
      for {
        ready <- Deferred[IO, Unit]
        run = Browser.runWith(host, Renderer.react) { enqueue =>
          Program[Int, Int](
            _ => (0, Cmd.none),
            (model, dispatch) => {
              send = dispatch
              if (model < 0) div("closed")
              else marubinotto.react.VDomHost("slot", kind(0, enqueue) { (n, next) =>
                submit = next
                html.span()(s"$model/$n")
              })
            },
            (msg, _) => { trace :+= s"app$msg"; (msg, Cmd.none) },
            _ => Sub.Impl("live", fs2.Stream.eval(ready.complete(())) >>
              fs2.Stream.never[IO].onFinalize(IO { released += 1 }))
          )
        }
        _ <- run.background.use { _ =>
          ready.get *> visible("0/0") *> IO.defer {
            val first = submit
            IO {
              first(n => { trace :+= "one"; n + 1 })
              send(1)
              first(n => { trace :+= "two"; n + 1 })
            } *> visible("1/2") *> IO {
              assert(trace == Vector("one", "app1", "two"))
              send(-1)
            } *> visible("closed") *> IO(send(2)) *> visible("2/0") *> IO {
              first(n => { trace :+= "stale"; n + 9 })
              submit(_ + 1)
              send(3)
            } *> visible("3/1")
          }
        }
        _ <- IO { submit(_ + 1); send(4) }
      } yield {
        assert(released == 1 && host.childNodes.length == 0)
        assert(trace.takeRight(3) == Vector("app-1", "app2", "app3"))
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("moves, skipped parents, removal and reopen isolate retained submitters across roots") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val other = dom.document.createElement("aside")
      dom.document.body.appendChild(other)
      val kind = Local.Kind[Int]()
      val sends = scala.collection.mutable.Map.empty[(dom.Element,String),Local.Submit[Int]]
      def mount(el: dom.Element, complete: IO[Unit]) =
        Browser.mountWith(el, Renderer.vdom) { enqueue =>
          val memo = Memo.Kind[String](_ == _) { id =>
            kind(0, enqueue) { (n, send) =>
              sends((el,id)) = send
              html.span()(s"$id$n")
            }
          }
          ViewProgram[String, String, VNode](
            _ => ("ab", Cmd.none),
            (order, _) => html.div()(order.toList.map { c =>
              memo(c.toString, Some(c.toString))
            }),
            (msg, order) => if (msg == "!") (order, Cmd.exec(complete)) else (msg, Cmd.none)
          )
        }
      for {
        moved <- Deferred[IO, Unit]
        reopened <- Deferred[IO, Unit]
        alive <- Deferred[IO, Unit]
        _ <- mount(other, alive.complete(()).void).use { second =>
          mount(host, moved.complete(()).flatMap(first =>
            if (first) IO.unit else reopened.complete(()).void)).use { first =>
            val old = sends(host -> "a")
            val span = host.querySelector("span")
            IO {
              first.dispatch("ba"); old(_ + 1); first.dispatch("!")
            } *> moved.get *> IO {
              assert(host.textContent == "b0a1")
              assert(host.querySelectorAll("span")(1) eq span)
              first.dispatch("b"); first.dispatch("ab"); old(_ + 9); first.dispatch("!")
            } *> reopened.get *> IO {
              assert(host.textContent == "a0b0")
              assert(!(host.querySelector("span") eq span))
            }
          } *> IO {
            sends(host -> "a")(_ + 1)
            sends(other -> "b")(_ + 2)
            second.dispatch("!")
          } *> alive.get *> IO(assert(other.textContent == "a0b2"))
        }
      } yield assert(host.textContent == "" && other.textContent == "")
    }.timeout(3.seconds).unsafeToFuture()
  }

  for (phase <- List("acquire","init","view","render","mount","update","patch",
      "local","subscriptions","dispose","release")) {
    test(s"VDOM failure at $phase closes the correct scope without retry") {
      environment.use { _ =>
        val host = dom.document.getElementById("app")
        val error = new Exception(phase)
        var acquired = 0
        var released = 0
        var disposed = 0
        var updates = 0
        var reports = List.empty[RuntimeError]
        def fail(at: String): Unit = if (phase == at) throw error
        val renderer: Renderer[VNode] = el =>
          Resource.make(IO { fail("acquire"); acquired += 1 })(_ =>
            IO { released += 1; fail("release") }
          ).flatMap(_ => Renderer.vdom(el)).map { render =>
            node => { fail("render"); render(node) }
          }
        var retained: Local.Submit[Int] = _ => ()
        val kind = Local.Kind[Int]()
        val controller = Controller.Kind[Int,Unit] { (_, _, send) =>
          new Controller.Instance[Int] {
            def mount(n: Int): Unit = {
              fail("mount")
              if (phase == "local") retained(_ => throw error) else send(())
            }
            def update(n: Int): Unit = fail("patch")
            def dispose(): Unit = { disposed += 1; fail("dispose") }
          }
        }
        def program(enqueue: Local.Work => Unit) = ViewProgram[Int,Unit,VNode](
          _ => { fail("init"); (0, Cmd.none) },
          (n, send) => {
            fail("view")
            html.div(controller.bind(n)(send))(kind(0,enqueue) { (x, submit) =>
              retained = submit
              html.span()(x)
            })
          },
          (_, n) => { updates += 1; fail("update"); (n+1,Cmd.none) },
          n => { if (n > 0) fail("subscriptions"); Sub.Empty }
        )
        val fatal = Set("local","update","patch","subscriptions")(phase)
        val run = if (fatal) Browser.runWith(host,renderer,e => IO { reports ::= e })(program)
          else Browser.mountWith(host,renderer)(program).use(_ => IO.unit)
        for {
          result <- run.attempt
          _ <- IO {
            assert(result == Left(error))
            assert(host.childNodes.length == 0)
            assert(acquired == released)
            assert(released == (if (phase == "acquire") 0 else 1))
            assert(reports == (if (fatal) List(RuntimeError.UpdateLoop(error)) else Nil))
            assert(updates <= 1)
            if (fatal || phase == "mount" || phase == "dispose") assert(disposed == 1)
            retained(_ => sys.error("stale"))
          }
          _ <- Browser.mountWith(host,Renderer.vdom)(_ =>
            ViewProgram[Int,Unit,VNode](_ => (0,Cmd.none), (_,_) => html.div()("ok"),
              (_,n) => (n,Cmd.none))
          ).use(_ => IO(assert(host.textContent == "ok")))
        } yield assert(host.childNodes.length == 0)
      }.timeout(3.seconds).unsafeToFuture()
    }
  }

  test("closing the scope gates callback work and waits for producers before unmount") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val trace = scala.collection.mutable.ArrayBuffer.empty[String]
      var send: Int => Unit = _ => ()
      var submit: Local.Submit[Int] = _ => ()
      val kind = Local.Kind[Int]()
      val renderer: Renderer[VNode] = el =>
        Resource.onFinalize(IO { trace += "closed"; () }).flatMap(_ => Renderer.vdom(el))
      for {
        started <- Deferred[IO, Unit]
        streaming <- Deferred[IO, Unit]
        closing <- Deferred[IO, Unit]
        finish <- Deferred[IO, Unit]
        allocated <- Browser.mountWith(host,renderer) { enqueue =>
          ViewProgram[Int,Int,VNode](
            _ => (0, Cmd.Batch(
              Cmd.exec((started.complete(()) *> IO.never[Unit]).onCancel(
                closing.complete(()) *> finish.get *> IO { trace += "command"; () })),
              Cmd.One.pure(9).debounce("timer",1.hour))),
            (_, dispatch) => {
              send = dispatch
              kind(0, enqueue) { (n, next) =>
                submit = next
                html.span()(n)
              }
            },
            (msg,n) => { trace += s"update$msg"; (n,Cmd.none) },
            _ => Sub.Impl("active",fs2.Stream.eval(streaming.complete(())) >>
              fs2.Stream.never[IO].onFinalize(IO { trace += "stream"; () }))
          )
        }.allocated
        _ <- started.get *> streaming.get
        fiber <- allocated._2.start
        _ <- closing.get
        _ <- IO {
          send(1)
          submit(n => { trace += "local"; n+1 })
          assert(host.textContent == "0")
        }
        _ <- finish.complete(()) *> fiber.joinWithNever
        _ <- IO { send(2); submit(_ + 1) }
      } yield {
        assert(trace.last == "closed")
        assert(trace.sorted.toList == List("closed","command","stream"))
        assert(host.childNodes.length == 0)
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("FIFO starts at admission and delayed dispatcher submissions recheck closure") {
    import cats.effect.std.{Dispatcher, Queue}
    Dispatcher.sequential[IO].use { dispatcher =>
      for {
        queue <- Queue.unbounded[IO, Either[Int,Local.Work]]
        inbox = new Inbox[Int](Some((dispatcher, queue)))
        gate <- Deferred[IO, Unit]
        drained <- Deferred[IO, Unit]
        _ <- IO {
          dispatcher.unsafeRunAndForget(gate.get)
          inbox.dispatch(1)
        }
        _ <- inbox.offer(Left(2))
        first <- queue.take
        _ <- gate.complete(())
        second <- queue.take
        delay <- Deferred[IO, Unit]
        _ <- IO {
          dispatcher.unsafeRunAndForget(delay.get)
          inbox.dispatch(3)
          dispatcher.unsafeRunAndForget(drained.complete(()).void)
          inbox.close()
        }
        _ <- delay.complete(()) *> drained.get
        late <- queue.tryTake
      } yield {
        assert(first == Left(2) && second == Left(1))
        assert(late.isEmpty)
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("shutdown drops queued application and local work behind subscription cleanup") {
    environment.use { env =>
      val host = dom.document.getElementById("app")
      val kind = Local.Kind[Int]()
      var submit: Local.Submit[Int] = _ => ()
      val trace = scala.collection.mutable.ArrayBuffer.empty[String]
      for {
        active <- Deferred[IO, Unit]
        removing <- Deferred[IO, Unit]
        finish <- Deferred[IO, Unit]
        closing <- Deferred[IO, Unit]
        mounted <- Browser.mountWith(host,Renderer.vdom) { enqueue =>
          ViewProgram[Int,Int,VNode](
            _ => (0, Cmd.none),
            (n, _) => kind(0,enqueue) { (x,next) =>
              submit = next
              html.span()(s"$n/$x")
            },
            (msg,_) => { trace += s"app$msg"; (msg,Cmd.none) },
            n => if (n != 0) Sub.Empty else Sub.Impl("block",
              fs2.Stream.bracket(active.complete(()))(_ =>
                removing.complete(()) *> finish.get).flatMap(_ => fs2.Stream.never[IO])),
            onUrlChange = Some(_ => 3)
          )
        }.allocated
        (runtime,release) = mounted
        _ <- active.get *> IO {
          runtime.dispatch(1)
          submit(n => { trace += "local"; n+1 })
          runtime.dispatch(2)
        }
        _ <- removing.get
        _ <- IO(assert(host.textContent == "1/0"))
        // popstate removal follows admission closure and precedes loop cancellation.
        original <- IO(env._1.window.removeEventListener)
        _ <- IO {
          env._1.window.removeEventListener = ((name: String, listener: js.Any) => {
            original.call(env._1.window,name,listener)
            if (name == "popstate") closing.complete(()).unsafeRunAndForget()
          }): js.Function2[String,js.Any,Unit]
        }
        fiber <- release.guarantee(IO {
          env._1.window.removeEventListener = original
        }).start
        _ <- closing.get *> finish.complete(()) *> fiber.joinWithNever
      } yield {
        assert(trace.toList == List("app1"))
        assert(host.textContent == "")
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("fatal update survives throwing reporter and failing renderer cleanup") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      val first = new Exception("update")
      val second = new Exception("cleanup")
      var reports = 0
      val kind = Controller.Kind[Unit,Unit] { (_,_,send) =>
        new Controller.Instance[Unit] {
          def mount(u: Unit) = send(())
          def update(u: Unit) = ()
          def dispose() = throw second
        }
      }
      Browser.runWith(host,Renderer.vdom,_ => { reports += 1; sys.error("report") }) { _ =>
        ViewProgram[Int,Unit,VNode](_ => (0,Cmd.none),
          (_,send) => html.div(kind.bind(())(send))(),
          (_,_) => throw first)
      }.attempt.map { result =>
        assert(result == Left(first) && reports == 1)
        assert(first.getSuppressed.toList == List(second))
        assert(host.childNodes.length == 0)
      }
    }.timeout(3.seconds).unsafeToFuture()
  }

  test("retained owners across three cycles of twenty generations per path") {
    environment.use { _ =>
      val host = dom.document.getElementById("app")
      var live = 0
      var late = 0
      var held = Vector.empty[() => Unit]
      def generation(path: String, id: Int): IO[Unit] = IO.defer {
        var view: Int => Unit = _ => ()
        var local: Local.Submit[Int] = _ => ()
        val owner = Controller.Kind[Int,Unit] { (_,_,_) =>
          new Controller.Instance[Int] {
            def mount(n: Int) = live += 1
            def update(n: Int) = late += 1
            def dispose(): Unit = {
              live -= 1
              if (id % 4 == 0) sys.error("dispose")
            }
          }
        }
        val fatal = id % 4 == 1
        val scope = Browser.mountWith(host,Renderer.vdom) { enqueue =>
          ViewProgram[Int,Int,VNode](_ => (id,Cmd.none),
            (n,send) => {
              view = send
              Local.Kind[Int]()(0,enqueue) { (_,submit) =>
                local = submit
                html.button(owner.bind(n)(_ => ()),html.onClick := (_ => late += 1))(n)
              }
            },
            (msg,n) => if (msg < 0) sys.error("fatal") else { late += 1; (n,Cmd.none) })
        }
        for {
          ready <- Deferred[IO,Unit]
          fiber <- scope.use { handle =>
            IO {
              assert(live == 1 && host.textContent == id.toString)
              held.foreach(_())
              path match {
                case "view" =>
                  val send = view
                  held :+= (() => send(id))
                case "local" =>
                  val send = local
                  held :+= (() => send(x => { late += 1; x+1 }))
                case "node" =>
                  val node = host.querySelector("button").asInstanceOf[dom.HTMLElement]
                  held :+= (() => node.click())
                case "handle" => held :+= (() => handle.dispatch(id))
                case "control" =>
                  val program = handle.program
                  held :+= (() => assert(program.init(new dom.URL("https://example.test/"))._1 == id))
                case _ => ()
              }
            } *> ready.complete(()) *> (if (fatal)
              IO(handle.dispatch(-1)) *> handle.awaitFailure.map(e => assert(e.getMessage == "fatal")).void
            else if (id % 4 == 2) IO.never[Unit] else IO.unit)
          }.attempt.start
          _ <- ready.get
          _ <- if (id % 4 == 2) fiber.cancel else fiber.joinWithNever.map { result =>
            assert(result.left.map(_.getMessage) == (if (id % 4 == 0) Left("dispose") else Right(())))
          }
          _ <- IO {
            held.foreach(_())
            assert(live == 0 && late == 0 && host.childNodes.length == 0)
          }
        } yield ()
      }
      List("none","view","local","node","handle","control").traverse_ { path =>
        (1 to 3).toList.traverse_ { cycle =>
          (1 to 20).toList.traverse_(i => generation(path,cycle*20+i)) *> IO {
            assert(held.size == (if (path == "none") 0 else 20))
            info(s"$path cycle $cycle live=$live held=${held.size} late=$late")
            held = Vector.empty
          }
        }
      }.map(_ => assert(held.isEmpty && live == 0))
    }.timeout(20.seconds).unsafeToFuture()
  }
}
