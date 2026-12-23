package com.quillandcell.megaden.cheats

import com.quillandcell.megaden.data.db.CheatFormat

/**
 * Checks, decodes and normalises Mega Drive / Genesis cheat codes before they go to the core.
 * Pure Kotlin, unit-tested (the Game Genie decoding matches ClownMDEmu's own, bit for bit).
 *
 * Accepted (case-insensitive, one or more per cheat, separated by + , spaces or new lines):
 *   Game Genie                 ACLA-ATD4      (letters A-Z without I O Q U, digits 0-9)
 *   Pro Action Replay          FFFE10:0063    (address:value, value 1-4 hex digits)
 *                              FFFE100063     (10 hex digits, no colon)
 *   Pro Action Replay (device) 0FA81 4E714    (the 5+5 digit form printed in the AR manuals)
 *
 * A code patches ROM (addresses below $400000) or work RAM ($E00000-$FFFFFF; a value below
 * $100 changes one byte). Odd ROM addresses can't be patched (the console reads words).
 */
object CheatCodes {

    /** A decoded code: what the console will see. */
    data class Decoded(val address: Long, val value: Int) {
        val isRam: Boolean get() = address >= 0xE00000
        val isByteSized: Boolean get() = value < 0x100
    }

    sealed interface Result {
        data class Valid(val codes: List<String>, val format: CheatFormat) : Result
        data class Invalid(val message: String) : Result
    }

    private const val GG_ALPHABET = "ABCDEFGHJKLMNPRSTVWXYZ0123456789"
    private val HEX = Regex("^[0-9A-F]+$")
    /** The Action Replay's own two-group form, joined before splitting on spaces. */
    private val AR_PAIR = Regex("(?i)(?<![0-9A-Z:])([0-9A-F]{5})\\s+([0-9A-F]{5})(?![0-9A-Z])")

    /** [eightBit]: Master System / Game Gear / SG-1000 codes ([parse8]) instead of Mega Drive ones. */
    fun parse(input: String, eightBit: Boolean = false): Result {
        if (eightBit) return parse8(input)
        val joined = AR_PAIR.replace(input) { m ->
            val first = m.groupValues[1].toLong(16)
            val second = m.groupValues[2].toLong(16)
            "%06X:%04X".format((first shl 4) or (second shr 16), second and 0xFFFF)
        }
        val tokens = joined.uppercase().split(Regex("[+,\\s]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return Result.Invalid("Enter at least one code")
        val codes = mutableListOf<String>()
        val formats = mutableSetOf<CheatFormat>()
        for (token in tokens) {
            val (code, format) = normalise(token)
                ?: return Result.Invalid("“$token” isn't a Game Genie (XXXX-XXXX) or Pro Action Replay (AAAAAA:VVVV) code")
            val d = decode(code)!!
            if (!d.isRam && d.address >= 0x400000) return Result.Invalid("“$token” points outside the cartridge and work RAM")
            if (d.address % 2 != 0L && !(d.isRam && d.isByteSized)) {
                return Result.Invalid("“$token” patches an odd address, which only works for one-byte RAM codes")
            }
            codes += code
            formats += format
        }
        return Result.Valid(codes, formats.singleOrNull() ?: CheatFormat.RAW)
    }

    /** Canonical form the core accepts ("ACLA-ATD4" / "FFFE10:0063"), or null if not a code. */
    fun normalise(token: String): Pair<String, CheatFormat>? {
        val t = token.uppercase()
        // Game Genie: 4 + 4 characters, dash optional
        val gg = if (t.length == 9 && t[4] == '-') t.removeRange(4, 5) else t
        if (gg.length == 8 && gg.all { it in GG_ALPHABET } && !HEX.matches(gg)) {
            return "${gg.substring(0, 4)}-${gg.substring(4)}" to CheatFormat.GAME_GENIE
        }
        if (t.length == 9 && t[4] == '-' && gg.all { it in GG_ALPHABET }) {
            return "${gg.substring(0, 4)}-${gg.substring(4)}" to CheatFormat.GAME_GENIE
        }
        // Pro Action Replay: AAAAAA:V..VVVV
        val colon = t.indexOf(':')
        if (colon == 6 && t.length in 8..11) {
            val a = t.substring(0, 6)
            val v = t.substring(7)
            if (HEX.matches(a) && HEX.matches(v)) return "%s:%04X".format(a, v.toInt(16)) to CheatFormat.PRO_ACTION_REPLAY
        }
        // Pro Action Replay without the colon: AAAAAAVVVV
        if (t.length == 10 && HEX.matches(t)) return "${t.substring(0, 6)}:${t.substring(6)}" to CheatFormat.PRO_ACTION_REPLAY
        return null
    }

    /** Decodes a canonical code (as [normalise] returns it). */
    fun decode(code: String): Decoded? {
        val t = code.uppercase()
        if (t.length == 11 && t[6] == ':') {
            return Decoded(t.substring(0, 6).toLong(16), t.substring(7).toInt(16))
        }
        val chars = t.replace("-", "")
        if (chars.length != 8) return null
        var combiner = 0L
        var bits = 0
        val bytes = IntArray(5)
        var n = 0
        for (c in chars) {
            val v = GG_ALPHABET.indexOf(c)
            if (v < 0) return null
            combiner = (combiner shl 5) or v.toLong()
            bits += 5
            if (bits >= 8) {
                bits -= 8
                bytes[n++] = ((combiner shr bits) and 0xFF).toInt()
            }
        }
        val address = (bytes[2].toLong() shl 16) or (bytes[1].toLong() shl 8) or bytes[4].toLong()
        val value = ((bytes[3] and 7) shl 13) or ((bytes[3] and 0xF8) shl 5) or bytes[0]
        return Decoded(address, value)
    }

    // ------------------------------------------------------------------ 8-bit -------------

    /**
     * Master System / Game Gear / SG-1000 codes, in the forms Gearsystem reads:
     *   Game Genie          00A-12B   or   00A-12B-E6E   (hex; the long form only patches when
     *                                                     the ROM byte matches)
     *   Pro Action Replay   00C0-0010                     (00 + RAM address + value)
     */
    fun parse8(input: String): Result {
        val tokens = input.uppercase().split(Regex("[+,\\s]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return Result.Invalid("Enter at least one code")
        val codes = mutableListOf<String>()
        val formats = mutableSetOf<CheatFormat>()
        for (token in tokens) {
            val (code, format) = normalise8(token)
                ?: return Result.Invalid("“$token” isn't a Game Genie (XXX-XXX) or Pro Action Replay (00XX-XXXX) code")
            codes += code
            formats += format
        }
        return Result.Valid(codes, formats.singleOrNull() ?: CheatFormat.RAW)
    }

    /** Canonical 8-bit form ("00A-12B", "00A-12B-E6E", "00C0-0010"), or null. */
    fun normalise8(token: String): Pair<String, CheatFormat>? {
        val t = token.uppercase()
        val hex = t.replace("-", "")
        if (!HEX.matches(hex)) return null
        // Pro Action Replay: 8 digits, "00" first, dash after the 4th
        if (hex.length == 8 && hex.startsWith("00") && (t.length == 8 || (t.length == 9 && t[4] == '-'))) {
            return "${hex.substring(0, 4)}-${hex.substring(4)}" to CheatFormat.PRO_ACTION_REPLAY
        }
        // Game Genie: 6 or 9 digits in groups of 3
        val gg3 = t.length == 7 && t[3] == '-' || t.length == 6
        val gg9 = t.length == 11 && t[3] == '-' && t[7] == '-' || t.length == 9 && '-' !in t
        if (hex.length == 6 && gg3) return "${hex.substring(0, 3)}-${hex.substring(3)}" to CheatFormat.GAME_GENIE
        if (hex.length == 9 && gg9) return "${hex.substring(0, 3)}-${hex.substring(3, 6)}-${hex.substring(6)}" to CheatFormat.GAME_GENIE
        return null
    }
}
