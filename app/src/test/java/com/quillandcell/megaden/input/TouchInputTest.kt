package com.quillandcell.megaden.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TouchInputTest {

    // ---------------------------------------------------------------- D-pad ------------------
    private fun dpadAt(angleDeg: Double, assist: Boolean, distance: Float = 60f): Int {
        val rad = Math.toRadians(angleDeg)
        return PadMath.dpad((cos(rad) * distance).toFloat(), (sin(rad) * distance).toFloat(), 75f, assist)
    }

    @Test
    fun dpadEightWays() {
        assertEquals(PadBits.RIGHT, dpadAt(0.0, false))
        assertEquals(PadBits.DOWN, dpadAt(90.0, false))
        assertEquals(PadBits.LEFT, dpadAt(180.0, false))
        assertEquals(PadBits.UP, dpadAt(270.0, false))
        assertEquals(PadBits.RIGHT or PadBits.DOWN, dpadAt(45.0, false))
        assertEquals(PadBits.LEFT or PadBits.UP, dpadAt(225.0, false))
        assertEquals(PadBits.RIGHT or PadBits.UP, dpadAt(-45.0, false))
    }

    @Test
    fun dpadDeadZoneInTheMiddle() {
        assertEquals(0, PadMath.dpad(5f, 5f, 75f, diagonalAssist = true))
    }

    @Test
    fun diagonalAssistWidensDiagonals() {
        // 20 degrees below "right": plain right without assist, down-right with assist.
        assertEquals(PadBits.RIGHT, dpadAt(20.0, assist = false))
        assertEquals(PadBits.RIGHT or PadBits.DOWN, dpadAt(20.0, assist = true))
        // Straight directions still work with assist.
        assertEquals(PadBits.RIGHT, dpadAt(10.0, assist = true))
        assertEquals(PadBits.UP, dpadAt(270.0 + 12, assist = true))
    }

    // ---------------------------------------------------------------- face buttons -----------
    private val w = 200f
    private val h = 150f

    /** Centre of [bit] relative to the face area's centre. */
    private fun at(bit: Int, six: Boolean): Pair<Float, Float> =
        PadMath.faceButtonCenters(w, h, six).first { it.first.bit == bit }.second

    @Test
    fun threeButtonPadEachButtonOnItsOwn() {
        for (bit in listOf(PadBits.A, PadBits.B, PadBits.C)) {
            val (x, y) = at(bit, six = false)
            assertEquals(bit, PadMath.face(x, y, w, h, sixButton = false))
        }
        assertEquals("far corner presses nothing", 0, PadMath.face(-w / 2, -h / 2, w, h, sixButton = false))
        assertEquals("3-button pad has no X/Y/Z", 3, PadMath.faceButtons(false).size)
    }

    @Test
    fun sixButtonPadHasBothRows() {
        assertEquals(6, PadMath.faceButtons(true).size)
        for (bit in listOf(PadBits.A, PadBits.B, PadBits.C, PadBits.X, PadBits.Y, PadBits.Z)) {
            val (x, y) = at(bit, six = true)
            assertEquals(bit, PadMath.face(x, y, w, h, sixButton = true))
        }
    }

    @Test
    fun rollZonesPressNeighboursTogetherButNeverAAndC() {
        val (ax, ay) = at(PadBits.A, false)
        val (bx, by) = at(PadBits.B, false)
        val (cx, cy) = at(PadBits.C, false)
        assertEquals(PadBits.A or PadBits.B, PadMath.face((ax + bx) / 2, (ay + by) / 2, w, h, false))
        assertEquals(PadBits.B or PadBits.C, PadMath.face((bx + cx) / 2, (by + cy) / 2, w, h, false))
        for (x in -100..100 step 4) for (y in -75..75 step 4) {
            val m = PadMath.face(x.toFloat(), y.toFloat(), w, h, false)
            assertFalse("one thumb can't press A and C", m and PadBits.A != 0 && m and PadBits.C != 0)
        }
    }

    // ---------------------------------------------------------------- resolver ----------------
    private fun geometry(layout: TouchLayout = TouchLayout.LANDSCAPE_DEFAULT) =
        TouchGeometry(2400f, 1080f, density = 2.75f, layout = layout)

    @Test
    fun thumbRollsFromBToBPlusCToC() {
        val g = geometry()
        val face = g.box(ControlId.FACE)!!
        val r = TouchResolver(g)
        fun pos(bit: Int) = PadMath.faceButtonCenters(face.width, face.height, false).first { it.first.bit == bit }.second
        val (bx, by) = pos(PadBits.B)
        val (cx, cy) = pos(PadBits.C)
        val s1 = r.update(listOf(TouchPoint(1, face.centerX + bx, face.centerY + by)))
        assertEquals(PadBits.B, s1.buttons)
        assertTrue(ControlId.FACE in s1.newlyPressed)
        val s2 = r.update(listOf(TouchPoint(1, face.centerX + (bx + cx) / 2, face.centerY + (by + cy) / 2)))
        assertEquals(PadBits.B or PadBits.C, s2.buttons)
        assertTrue("rolling onto C should tick", ControlId.FACE in s2.newlyPressed)
        val s3 = r.update(listOf(TouchPoint(1, face.centerX + cx, face.centerY + cy)))
        assertEquals(PadBits.C, s3.buttons)
        assertEquals(0, r.update(emptyList()).buttons)
    }

    @Test
    fun sixButtonResolverAndModeButton() {
        val g = geometry()
        val face = g.box(ControlId.FACE)!!
        val mode = g.box(ControlId.MODE)!!
        val r = TouchResolver(g, sixButton = true)
        val (zx, zy) = PadMath.faceButtonCenters(face.width, face.height, true).first { it.first.bit == PadBits.Z }.second
        val s = r.update(listOf(TouchPoint(1, face.centerX + zx, face.centerY + zy), TouchPoint(2, mode.centerX, mode.centerY)))
        assertEquals(PadBits.Z or PadBits.MODE, s.buttons)
        // The same spot on the 3-button pad is not a button.
        r.sixButton = false
        r.reset()
        assertEquals(0, r.update(listOf(TouchPoint(3, face.centerX + zx, face.centerY + zy))).buttons and PadBits.Z)
    }

    @Test
    fun padBitsMatchHowTheCoreReadsThePad() {
        // ClownMDEmu: libretro Y = A, B = B, A = C, L = X, X = Y, R = Z, Select = Mode.
        assertEquals(1 shl 1, PadBits.A)
        assertEquals(1 shl 0, PadBits.B)
        assertEquals(1 shl 8, PadBits.C)
        assertEquals(1 shl 10, PadBits.X)
        assertEquals(1 shl 9, PadBits.Y)
        assertEquals(1 shl 11, PadBits.Z)
        assertEquals(1 shl 2, PadBits.MODE)
        assertEquals(1 shl 3, PadBits.START)
    }

    @Test
    fun twoThumbsAndOwnershipSurviveDrifting() {
        val g = geometry()
        val dpad = g.box(ControlId.DPAD)!!
        val face = g.box(ControlId.FACE)!!
        val r = TouchResolver(g)
        val (bx, by) = PadMath.faceButtonCenters(face.width, face.height, false).first { it.first.bit == PadBits.B }.second
        r.update(listOf(TouchPoint(1, dpad.centerX + dpad.width * 0.4f, dpad.centerY)))
        val both = r.update(
            listOf(
                // Left thumb drifted well outside the drawn D-pad but still means "right".
                TouchPoint(1, dpad.right + dpad.width * 0.3f, dpad.centerY),
                TouchPoint(2, face.centerX + bx, face.centerY + by),
            ),
        )
        assertEquals(PadBits.RIGHT or PadBits.B, both.buttons)
    }

    @Test
    fun rewindHoldAndTapButtons() {
        val g = geometry()
        val rw = g.box(ControlId.REWIND)!!
        val menu = g.box(ControlId.MENU)!!
        val r = TouchResolver(g)
        val s = r.update(listOf(TouchPoint(7, rw.centerX, rw.centerY), TouchPoint(8, menu.centerX, menu.centerY)))
        assertTrue(s.rewindHeld)
        assertTrue(ControlId.MENU in s.newlyPressed)
        assertFalse(r.update(emptyList()).rewindHeld)
    }

    @Test
    fun emptyScreenAreasDoNothing() {
        val g = geometry()
        assertNull(g.hit(1200f, 540f)) // middle of the picture
        assertEquals(0, TouchResolver(g).update(listOf(TouchPoint(1, 1200f, 540f))).buttons)
    }

    @Test
    fun controlsStayOnScreenAtMaxScale() {
        val layout = TouchLayout.LANDSCAPE_DEFAULT.copy(scale = TouchLayout.MAX_SCALE)
        val g = TouchGeometry(1600f, 720f, 2f, layout)
        for (id in ControlId.entries) {
            val b = g.box(id)!!
            assertTrue("$id off screen", b.left >= -0.01f && b.top >= -0.01f && b.right <= 1600.01f && b.bottom <= 720.01f)
        }
    }

    // ---------------------------------------------------------------- layout storage ---------
    @Test
    fun layoutRoundTripAndBadDataFallsBack() {
        val edited = TouchLayout.PORTRAIT_DEFAULT.moved(ControlId.DPAD, Placement(0.3f, 0.8f)).copy(scale = 1.2f, opacity = 0.4f)
        val pair = LayoutPair(edited, TouchLayout.LANDSCAPE_DEFAULT)
        val back = LayoutPair.decode(pair.encode())
        assertEquals(pair, back)
        assertEquals(LayoutPair.DEFAULT, LayoutPair.decode("garbage"))
        assertEquals(LayoutPair.DEFAULT, LayoutPair.decode(null))
        assertEquals(Placement(1f, 0f), TouchLayout.PORTRAIT_DEFAULT.moved(ControlId.START, Placement(5f, -2f)).placement(ControlId.START))
    }

    // ---------------------------------------------------------------- controller mapping -----
    @Test
    fun controllerMappingDefaultsAndRebinding() {
        val m = ControllerMapping.DEFAULT
        // A B C on left / bottom / right, Y on top, X and Z on the shoulders, Select = Mode.
        assertEquals(PadAction.A, m.actionFor(ControllerMapping.KEYCODE_BUTTON_X))
        assertEquals(PadAction.B, m.actionFor(ControllerMapping.KEYCODE_BUTTON_A))
        assertEquals(PadAction.C, m.actionFor(ControllerMapping.KEYCODE_BUTTON_B))
        assertEquals(PadAction.Y, m.actionFor(ControllerMapping.KEYCODE_BUTTON_Y))
        assertEquals(PadAction.X, m.actionFor(ControllerMapping.KEYCODE_BUTTON_L1))
        assertEquals(PadAction.Z, m.actionFor(ControllerMapping.KEYCODE_BUTTON_R1))
        assertEquals(PadAction.MODE, m.actionFor(ControllerMapping.KEYCODE_BUTTON_SELECT))
        assertEquals(PadAction.REWIND, m.actionFor(ControllerMapping.KEYCODE_BUTTON_L2))
        assertEquals(PadAction.FAST_FORWARD, m.actionFor(ControllerMapping.KEYCODE_BUTTON_R2))
        assertEquals(PadAction.QUICK_SAVE, m.actionFor(ControllerMapping.KEYCODE_BUTTON_THUMBR))
        assertEquals(PadAction.QUICK_LOAD, m.actionFor(ControllerMapping.KEYCODE_BUTTON_THUMBL))
        assertEquals(m, ControllerMapping.decode(m.encode()))

        // Put "A" on the bottom button instead: B loses that key, A loses its old one.
        val swapped = m.bind(PadAction.A, ControllerMapping.KEYCODE_BUTTON_A)
        assertEquals(PadAction.A, swapped.actionFor(ControllerMapping.KEYCODE_BUTTON_A))
        assertNull(swapped.actionFor(ControllerMapping.KEYCODE_BUTTON_X))
        assertEquals(emptyList<Int>(), swapped.keysFor(PadAction.B))

        assertEquals(swapped, ControllerMapping.decode(swapped.encode()))
        assertEquals(ControllerMapping.DEFAULT, ControllerMapping.decode("nonsense"))
    }
}
