package com.quillandcell.megaden.input

/** Everything a controller button can do: a Mega Drive button or an app hotkey. */
enum class PadAction(val label: String, val padBit: Int = 0) {
    A("A", PadBits.A), B("B", PadBits.B), C("C", PadBits.C),
    X("X (6-button)", PadBits.X), Y("Y (6-button)", PadBits.Y), Z("Z (6-button)", PadBits.Z),
    START("Start", PadBits.START), MODE("Mode (6-button)", PadBits.MODE),
    UP("D-pad up", PadBits.UP), DOWN("D-pad down", PadBits.DOWN),
    LEFT("D-pad left", PadBits.LEFT), RIGHT("D-pad right", PadBits.RIGHT),
    REWIND("Rewind (hold)"), FAST_FORWARD("Fast-forward (hold)"), MENU("Quick Menu"),
    QUICK_SAVE("Quick save to slot 1 (hold ½ s)"), QUICK_LOAD("Quick load slot 1 (hold ½ s)");

    val isHotkey get() = padBit == 0
}

/**
 * Which controller key does what. Key codes are Android KeyEvent codes (written out as numbers
 * so this stays plain Kotlin and unit-testable). One key does one thing; binding a key that
 * was already used moves it.
 */
data class ControllerMapping(val keys: Map<Int, PadAction>) {

    fun actionFor(keyCode: Int): PadAction? = keys[keyCode]

    fun keysFor(action: PadAction): List<Int> = keys.filterValues { it == action }.keys.sorted()

    /** Binds [keyCode] to [action], replacing the action's previous key(s). */
    fun bind(action: PadAction, keyCode: Int): ControllerMapping {
        val updated = keys.filterValues { it != action }.toMutableMap()
        updated[keyCode] = action
        return ControllerMapping(updated)
    }

    fun encode(): String = keys.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.name}" }

    companion object {
        // Android KeyEvent key codes.
        const val KEYCODE_DPAD_UP = 19
        const val KEYCODE_DPAD_DOWN = 20
        const val KEYCODE_DPAD_LEFT = 21
        const val KEYCODE_DPAD_RIGHT = 22
        const val KEYCODE_BUTTON_A = 96
        const val KEYCODE_BUTTON_B = 97
        const val KEYCODE_BUTTON_X = 99
        const val KEYCODE_BUTTON_Y = 100
        const val KEYCODE_BUTTON_L1 = 102
        const val KEYCODE_BUTTON_R1 = 103
        const val KEYCODE_BUTTON_L2 = 104
        const val KEYCODE_BUTTON_R2 = 105
        const val KEYCODE_BUTTON_THUMBL = 106
        const val KEYCODE_BUTTON_THUMBR = 107
        const val KEYCODE_BUTTON_START = 108
        const val KEYCODE_BUTTON_SELECT = 109
        const val KEYCODE_BUTTON_MODE = 110

        /**
         * Android names buttons by position (Xbox style: A bottom, B right, X left, Y top). The
         * Mega Drive's A B C run left to right, so they go on left / bottom / right (the
         * common emulator default: thumb on B, rolls to A and C), Y on top, X and Z on the
         * shoulders. Works the same on Xbox, PlayStation and 8BitDo pads.
         */
        val DEFAULT = ControllerMapping(
            mapOf(
                KEYCODE_BUTTON_X to PadAction.A,       // left
                KEYCODE_BUTTON_A to PadAction.B,       // bottom
                KEYCODE_BUTTON_B to PadAction.C,       // right
                KEYCODE_BUTTON_Y to PadAction.Y,       // top
                KEYCODE_BUTTON_L1 to PadAction.X,
                KEYCODE_BUTTON_R1 to PadAction.Z,
                KEYCODE_BUTTON_START to PadAction.START,
                KEYCODE_BUTTON_SELECT to PadAction.MODE,
                KEYCODE_DPAD_UP to PadAction.UP,
                KEYCODE_DPAD_DOWN to PadAction.DOWN,
                KEYCODE_DPAD_LEFT to PadAction.LEFT,
                KEYCODE_DPAD_RIGHT to PadAction.RIGHT,
                KEYCODE_BUTTON_L2 to PadAction.REWIND,
                KEYCODE_BUTTON_R2 to PadAction.FAST_FORWARD,
                KEYCODE_BUTTON_MODE to PadAction.MENU,
                // Stick clicks: held for half a second so a stray click never saves or loads.
                // (Clicking both together still opens the Quick Menu.)
                KEYCODE_BUTTON_THUMBR to PadAction.QUICK_SAVE,
                KEYCODE_BUTTON_THUMBL to PadAction.QUICK_LOAD,
            ),
        )

        fun decode(text: String?): ControllerMapping {
            if (text.isNullOrBlank()) return DEFAULT
            val keys = text.split(',').mapNotNull { part ->
                val (code, name) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val action = PadAction.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                code.toIntOrNull()?.let { it to action }
            }.toMap()
            return if (keys.isEmpty()) DEFAULT else ControllerMapping(keys)
        }
    }
}
