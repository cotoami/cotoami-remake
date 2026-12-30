package marubinotto.components

import org.scalatest.funsuite.AnyFunSuite
import ScrollArea.Geometry

class ScrollAreaSpec extends AnyFunSuite {
  test("thumb position and drag use the same scale on inset tracks") {
    val bar = Geometry(200, 1000, 196)
    assert(bar.thumbSize == 39.2)
    assert(bar.thumbOffset(400) == 78.4)
    assert(bar.scrollOffset(78.4) == 400)
  }

  test("a minimum thumb still reaches both ends and clamps overscroll") {
    val bar = Geometry(100, 10000, 100)
    assert(bar.thumbSize == 24)
    assert(bar.thumbOffset(-10) == 0)
    assert(bar.thumbOffset(10000) == 76)
    assert(bar.scrollOffset(-1) == 0)
    assert(bar.scrollOffset(80) == 9900)
    assert(Geometry(20, 1000, 16).scrollOffset(8) == 980)
  }

  test("empty, fitting and hidden viewports have no thumb travel") {
    for (bar <- Seq(Geometry(0, 0, 0), Geometry(100, 90, 96), Geometry(0, 200, 0))) {
      assert(bar.thumbOffset(20) == 0)
      assert(bar.scrollOffset(20) == 0)
    }
  }
}
