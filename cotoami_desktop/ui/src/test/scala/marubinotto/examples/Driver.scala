package marubinotto.examples

import marubinotto.vdom.Local
import scala.collection.mutable.Queue

/** Single-threaded fixture. Only the test owner advances the loop. */
final class Driver[M](application: M => Unit) {
  private val pending = Queue.empty[Either[M,Local.Work]]
  private var draining = false
  private var stopped = false
  var trace = Vector.empty[String]
  def dispatch(m: M): Unit = if (!stopped) {
    trace :+= s"+$m"
    pending.enqueue(Left(m))
  }
  def local(w: Local.Work): Unit = if (!stopped) {
    trace :+= "+local"
    pending.enqueue(Right(w))
  }
  def stop(): Unit = { stopped = true; pending.clear() }
  def drain(): Unit = {
    require(!draining)
    draining = true
    try while (pending.nonEmpty) pending.dequeue() match {
      case Left(m) => trace :+= s"-$m"; application(m)
      case Right(w) => trace :+= "-local"; w.run()
    } catch {
      case e: Throwable => stop(); throw e
    } finally draining = false
  }
}
