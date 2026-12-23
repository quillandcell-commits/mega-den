package com.quillandcell.megaden.input

import kotlin.math.roundToInt

/** Touch -> Super Scope / mouse maths (pure, unit-tested). */
object AimMath {
    private const val POINTER_MAX = 0x7FFF

    /**
     * Super Scope aim for a touch at fraction ([u], [v]) of the picture (0..1). The core maps
     * pointer units to a 256 x 224 picture; with overscan shown the picture has [lines] = 239
     * lines, the extra ones split above and below, so take them out first.
     */
    fun scopePoint(u: Float, v: Float, lines: Int): Pair<Int, Int> {
        val x = u.coerceIn(0f, 1f)
        val y = ((v * lines - (lines - 224) / 2f) / 224f).coerceIn(0f, 1f)
        return toPointer(x) to toPointer(y)
    }

    /**
     * Light Phaser aim (Gearsystem, touchscreen mode): pointer units span the whole picture the
     * core draws (256 wide). If the app hides the blank 8-pixel left column, the shown picture
     * starts at pixel 8, so shift the aim back.
     */
    fun phaserPoint(u: Float, v: Float, cropLeft: Boolean, coreWidth: Int = 256): Pair<Int, Int> {
        val x = if (cropLeft) (8f + u.coerceIn(0f, 1f) * (coreWidth - 8)) / coreWidth else u.coerceIn(0f, 1f)
        return toPointer(x) to toPointer(v.coerceIn(0f, 1f))
    }

    private fun toPointer(f: Float): Int = (f * (2 * POINTER_MAX) - POINTER_MAX).roundToInt().coerceIn(-POINTER_MAX, POINTER_MAX)
}

/**
 * Turns finger movement (screen pixels) into SNES mouse counts: sliding across the whole
 * picture moves the mouse [countsAcrossPicture] counts. Keeps fractions so slow drags still move.
 */
class MouseTracker(private val countsAcrossPicture: Float = 256f) {
    private var restX = 0f
    private var restY = 0f

    fun move(dxPx: Float, dyPx: Float, pictureWidthPx: Float): Pair<Int, Int> {
        if (pictureWidthPx <= 0f) return 0 to 0
        val scale = countsAcrossPicture / pictureWidthPx
        restX += dxPx * scale
        restY += dyPx * scale
        val ix = restX.toInt()
        val iy = restY.toInt()
        restX -= ix
        restY -= iy
        return ix to iy
    }

    fun reset() { restX = 0f; restY = 0f }
}
