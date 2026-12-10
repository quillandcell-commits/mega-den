package com.quillandcell.megaden.emu

// (Pad buttons are com.quillandcell.megaden.input.PadBits.)

/** Aspect ratio choices understood by the native renderer (picture_rect.h, same order). */
enum class AspectMode(val nativeValue: Int, val label: String) {
    /** Square pixels: 320x224 shown as 10:7 (sharpest; what the console's pixels really are). */
    PIXEL_PERFECT_8_7(0, "Square pixels (1:1)"),
    /** The 4:3 shape of the TV the console was made for (default). */
    CRT_4_3(1, "4:3 TV"),
    /** Fills the whole screen in landscape (pixels get stretched); full width at 4:3 in portrait. */
    STRETCH(2, "Stretch to fill"),
}

/** Picture filters understood by the native renderer (gl_renderer.cpp, same order). */
enum class ShaderMode(val nativeValue: Int, val label: String, val description: String) {
    PIXEL(0, "Crisp pixels", "Sharp nearest-neighbour pixels, exactly as the console drew them"),
    SHARP_BILINEAR(1, "Sharp bilinear", "Crisp pixels with smooth edges at any screen size"),
    CRT_SCANLINES(2, "CRT scanlines", "Subtle dark lines between rows, like a 90s TV"),
    LCD_GRID(3, "LCD grid", "Each pixel as a little cell, like a handheld screen"),
}
