package marubinotto.components

import org.scalatest.funsuite.AnyFunSuite

class SquareCropSpec extends AnyFunSuite {
  import SquareCrop.*

  test("center the largest square in portrait and landscape images") {
    assert(centered(901, 600).area == Area(151, 0, 600))
    assert(centered(600, 901).area == Area(0, 151, 600))
    assert(centered(1, 1).zoomTo(300).area == Area(0, 0, 1))
  }

  test("zoom around the selection center and clamp at both limits") {
    val initial = centered(900, 600)
    val zoomed = initial.zoomTo(Int.MaxValue)
    assert(zoomed.zoom == 300)
    assert(zoomed.area == Area(350, 200, 200))
    assert(zoomed.zoomTo(Int.MinValue) == initial)
    assert(zoomed.drag(-500, 500, 100).zoomTo(100).area == Area(300, 0, 600))
  }

  test("drag stops at each source edge even at maximum zoom") {
    val crop = centered(600, 900).zoomTo(300)
    assert(crop.drag(1000, 1000, 200).area == Area(0, 0, 200))
    assert(crop.drag(-1000, -1000, 200).area == Area(400, 700, 200))
    assert(crop.drag(0, 0, 0) == crop)
  }

  test("equivalent movements before and after resizing select the same pixels") {
    val crop = centered(900, 600).zoomTo(200)
    assert(crop.drag(100, -50, 500).area == Area(240, 180, 300))
    assert(crop.drag(100, -50, 500) == crop.drag(50, -25, 250))
  }
}
