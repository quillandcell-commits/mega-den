package com.quillandcell.megaden.input

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Mega Drive pad bits. The numbers are libretro's RETRO_DEVICE_ID_JOYPAD_* bits (and the native
 * PadBit enum), chosen to match how ClownMDEmu reads its pad: libretro Y = A, B = B, A = C,
 * L = X, X = Y, R = Z, Select = Mode. A mask goes straight to NativeBridge.nativeSetButtons().
 */
object PadBits {
    const val B = 1 shl 0       // libretro B
    const val A = 1 shl 1       // libretro Y
    const val MODE = 1 shl 2    // libretro Select
    const val START = 1 shl 3
    const val UP = 1 shl 4
    const val DOWN = 1 shl 5
    const val LEFT = 1 shl 6
    const val RIGHT = 1 shl 7
    const val C = 1 shl 8       // libretro A
    const val Y = 1 shl 9       // libretro X
    const val X = 1 shl 10      // libretro L
    const val Z = 1 shl 11      // libretro R

    const val ALL_FACE = A or B or C or X or Y or Z
}

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    fun inflate(fraction: Float): Box {
        val dx = width * fraction / 2f
        val dy = height * fraction / 2f
        return Box(left - dx, top - dy, right + dx, bottom + dy)
    }
}

/** Where every control is on a screen of a given size, in pixels. */
class TouchGeometry(
    val screenWidth: Float,
    val screenHeight: Float,
    val density: Float,
    val layout: TouchLayout,
    val visible: Set<ControlId> = ControlId.entries.toSet(),
) {
    private val boxes: Map<ControlId, Box> = visible.associateWith { id ->
        val w = id.baseWidthDp * layout.scale * density
        val h = id.baseHeightDp * layout.scale * density
        val p = layout.placement(id)
        // Keep the whole control on screen.
        val cx = (p.x * screenWidth).coerceIn(w / 2f, (screenWidth - w / 2f).coerceAtLeast(w / 2f))
        val cy = (p.y * screenHeight).coerceIn(h / 2f, (screenHeight - h / 2f).coerceAtLeast(h / 2f))
        Box(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    }

    fun box(id: ControlId): Box? = boxes[id]

    /**
     * The control a new touch at (x, y) belongs to. Touch areas are a bit bigger than what's
     * drawn (thumbs are imprecise); if two overlap, the nearest centre wins.
     */
    fun hit(x: Float, y: Float): ControlId? =
        boxes.entries
            .filter { (id, box) -> box.inflate(if (id == ControlId.DPAD || id == ControlId.FACE) 0.25f else 0.35f).contains(x, y) }
            .minByOrNull { (_, box) -> hypot(x - box.centerX, y - box.centerY) }
            ?.key
}

/** The maths for the two big controls. (dx, dy) = touch position relative to the centre. */
object PadMath {
    /** Fraction of the D-pad radius around the centre that presses nothing. */
    const val DPAD_DEAD_ZONE = 0.22f

    /**
     * 8-way D-pad. Without diagonal assist the 8 directions get 45° each. With it, diagonals
     * get 60° and straight directions 30°, so diagonals are easier to hit and hold.
     */
    fun dpad(dx: Float, dy: Float, radius: Float, diagonalAssist: Boolean): Int {
        if (hypot(dx, dy) < radius * DPAD_DEAD_ZONE) return 0
        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() // 0 = right, 90 = down
        if (angle < 0) angle += 360f
        val cardinalHalf = if (diagonalAssist) 15f else 22.5f
        val diagonalHalf = if (diagonalAssist) 30f else 22.5f
        for ((center, mask) in DIRECTIONS) {
            val half = if (center % 90f == 0f) cardinalHalf else diagonalHalf
            var delta = abs(angle - center)
            if (delta > 180f) delta = 360f - delta
            if (delta <= half) return mask
        }
        return 0
    }

    private val DIRECTIONS = listOf(
        0f to PadBits.RIGHT,
        45f to (PadBits.RIGHT or PadBits.DOWN),
        90f to PadBits.DOWN,
        135f to (PadBits.LEFT or PadBits.DOWN),
        180f to PadBits.LEFT,
        225f to (PadBits.LEFT or PadBits.UP),
        270f to PadBits.UP,
        315f to (PadBits.RIGHT or PadBits.UP),
    )

    /** One face button: its pad bit, label and centre as fractions of the face area (w, h). */
    data class FaceButton(val bit: Int, val label: String, val fx: Float, val fy: Float)

    /**
     * The 3-button pad: A, B, C in a row rising to the right, like the original controller.
     * The 6-button pad adds X, Y, Z in a second row above (same slant).
     */
    private val THREE = listOf(
        FaceButton(PadBits.A, "A", -0.32f, 0.10f),
        FaceButton(PadBits.B, "B", 0.00f, 0.00f),
        FaceButton(PadBits.C, "C", 0.32f, -0.10f),
    )
    private val SIX = listOf(
        FaceButton(PadBits.A, "A", -0.32f, 0.24f),
        FaceButton(PadBits.B, "B", 0.00f, 0.14f),
        FaceButton(PadBits.C, "C", 0.32f, 0.04f),
        FaceButton(PadBits.X, "X", -0.32f, -0.10f),
        FaceButton(PadBits.Y, "Y", 0.00f, -0.20f),
        FaceButton(PadBits.Z, "Z", 0.32f, -0.30f),
    )

    /** Master System / Game Gear / SG-1000 pad: buttons 1 and 2 (libretro B and A). */
    private val EIGHT_BIT = listOf(
        FaceButton(PadBits.B, "1", -0.20f, 0.07f),
        FaceButton(PadBits.C, "2", 0.20f, -0.07f),
    )

    fun faceButtons(sixButton: Boolean, eightBit: Boolean = false): List<FaceButton> = when {
        eightBit -> EIGHT_BIT
        sixButton -> SIX
        else -> THREE
    }

    /**
     * Drawn radius of each button, as a fraction of the face area's width. The press radius is
     * larger ([FACE_PRESS_FACTOR]), so the zone between two neighbours presses BOTH: a thumb
     * can roll A -> A+B -> B (or B+C, a jump-and-attack in many games) without lifting.
     */
    const val FACE_BUTTON_RADIUS = 0.135f
    const val FACE_PRESS_FACTOR = 1.30f

    fun face(dx: Float, dy: Float, width: Float, height: Float, sixButton: Boolean, eightBit: Boolean = false): Int {
        val r = width * FACE_BUTTON_RADIUS * FACE_PRESS_FACTOR
        var mask = 0
        for (b in faceButtons(sixButton, eightBit)) {
            if (hypot(dx - b.fx * width, dy - b.fy * height * (width / height)) < r) mask = mask or b.bit
        }
        return mask
    }

    /** Button centres (relative to the face area's centre) for drawing. */
    fun faceButtonCenters(width: Float, height: Float, sixButton: Boolean, eightBit: Boolean = false): List<Pair<FaceButton, Pair<Float, Float>>> =
        faceButtons(sixButton, eightBit).map { it to (it.fx * width to it.fy * height * (width / height)) }
}

data class TouchPoint(val id: Long, val x: Float, val y: Float)

/** What the fingers are doing right now. */
data class TouchState(
    val buttons: Int = 0,
    val rewindHeld: Boolean = false,
    /** Controls that a finger landed on in this update (for haptics and tap actions). */
    val newlyPressed: Set<ControlId> = emptySet(),
    /** Every control currently being touched (for drawing pressed states). */
    val active: Set<ControlId> = emptySet(),
)

/**
 * Turns raw multi-touch pointers into Mega Drive buttons.
 *
 * Each finger belongs to the control it first landed on for as long as it stays down, so a
 * thumb can slide around the D-pad (all 8 directions) or across the face buttons without
 * dropping input, even if it drifts a little outside the drawn control.
 */
class TouchResolver(
    var geometry: TouchGeometry,
    var diagonalAssist: Boolean = true,
    /** 6-button layout (A B C + X Y Z + Mode) or the original 3-button pad. */
    var sixButton: Boolean = false,
    /** The 8-bit consoles' 2-button pad (1, 2). */
    var eightBit: Boolean = false,
) {
    private val owners = HashMap<Long, ControlId>()
    private var lastButtonsByControl = emptyMap<ControlId, Int>()

    /** [pointers] = every finger currently down. Fingers missing from the list were lifted. */
    fun update(pointers: List<TouchPoint>): TouchState {
        val newly = mutableSetOf<ControlId>()
        val ids = pointers.mapTo(HashSet()) { it.id }
        owners.keys.retainAll(ids)
        for (p in pointers) {
            if (p.id !in owners) {
                val hit = geometry.hit(p.x, p.y) ?: continue
                owners[p.id] = hit
                newly += hit
            }
        }

        var buttons = 0
        var rewind = false
        val perControl = HashMap<ControlId, Int>()
        for (p in pointers) {
            val id = owners[p.id] ?: continue
            val box = geometry.box(id) ?: continue
            val bits = when (id) {
                ControlId.DPAD -> PadMath.dpad(p.x - box.centerX, p.y - box.centerY, box.width / 2f, diagonalAssist)
                ControlId.FACE -> PadMath.face(p.x - box.centerX, p.y - box.centerY, box.width, box.height, sixButton, eightBit)
                ControlId.MODE -> PadBits.MODE
                ControlId.START -> PadBits.START
                ControlId.REWIND -> { rewind = true; 0 }
                ControlId.FAST_FORWARD, ControlId.MENU -> 0
            }
            buttons = buttons or bits
            perControl[id] = (perControl[id] ?: 0) or bits
        }
        // A finger sliding onto a new face button / D-pad direction also counts as "newly
        // pressed" (subtle haptic tick when rolling B -> B+C).
        for ((id, bits) in perControl) {
            val before = lastButtonsByControl[id] ?: 0
            if (bits and before.inv() != 0) newly += id
        }
        lastButtonsByControl = perControl
        return TouchState(buttons, rewind, newly, owners.values.toSet())
    }

    /** True if finger [id] belongs to a touch control. */
    fun owns(id: Long): Boolean = id in owners

    /** Fingers lifted (e.g. a menu opened). */
    fun reset() {
        owners.clear()
        lastButtonsByControl = emptyMap()
    }
}

/**
 * Master System / Game Gear / SG-1000 pads have buttons 1 and 2 (Gearsystem: libretro B and A,
 * i.e. PadBits.B and PadBits.C) plus Start/Pause. A controller mapped for the Mega Drive still
 * works: A also presses 1, and X / Y / Z also press 2. Pure, unit-tested.
 */
object EightBitPad {
    fun translate(mask: Int): Int {
        var out = mask and (PadBits.B or PadBits.C or PadBits.START or PadBits.UP or PadBits.DOWN or PadBits.LEFT or PadBits.RIGHT)
        if (mask and PadBits.A != 0) out = out or PadBits.B
        if (mask and (PadBits.X or PadBits.Y or PadBits.Z) != 0) out = out or PadBits.C
        return out
    }
}
