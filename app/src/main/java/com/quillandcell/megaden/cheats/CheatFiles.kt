package com.quillandcell.megaden.cheats

/**
 * Reads cheat files made for other emulators, so people can bring their collections:
 *
 *  * RetroArch `.cht`:  `cheats = 2` / `cheat0_desc = "..."` / `cheat0_code = "..."` / `cheat0_enable = true`
 *  * Gens / Kega Fusion / Genesis Plus GX / MD.emu `.pat`:  one cheat per line, the code then a
 *    tab (or spaces) and its description, e.g. `ACLA-ATD4<TAB>Infinite lives`. Lines starting
 *    with `#` or `;` are comments.
 *
 * Pure Kotlin, unit-tested. Codes are checked with [CheatCodes]; ones it can't use are skipped.
 */
object CheatFiles {

    data class Entry(val description: String, val code: String, val enabled: Boolean)
    data class Result(val entries: List<Entry>, val skipped: Int)

    private const val MAX_ENTRIES = 500
    /** UTF-8 byte-order mark some Windows editors put at the start of text files. */
    private val BOM = 0xFEFF.toChar().toString()

    fun parse(bytes: ByteArray, eightBit: Boolean = false): Result {
        val text = bytes.toString(Charsets.UTF_8).removePrefix(BOM)
        val raw = when {
            Regex("(?m)^\\s*cheats\\s*=").containsMatchIn(text) -> retroArch(text)
            else -> pat(text, eightBit)
        }
        val ok = raw.take(MAX_ENTRIES).filter { CheatCodes.parse(it.code, eightBit) is CheatCodes.Result.Valid }
        return Result(ok, raw.size - ok.size)
    }

    private fun retroArch(text: String): List<Entry> {
        val values = HashMap<String, String>()
        for (line in text.lineSequence()) {
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            values[line.substring(0, eq).trim().lowercase()] = line.substring(eq + 1).trim().removeSurrounding("\"")
        }
        val count = values["cheats"]?.toIntOrNull() ?: return emptyList()
        return (0 until count.coerceAtMost(MAX_ENTRIES)).mapNotNull { i ->
            val code = values["cheat${i}_code"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Entry(
                description = values["cheat${i}_desc"]?.takeIf { it.isNotBlank() } ?: code,
                code = code,
                enabled = values["cheat${i}_enable"]?.equals("true", ignoreCase = true) == true,
            )
        }
    }

    /** `.pat`: "<code>[<code>...]<tab or spaces><description>". Codes come first on the line. */
    private fun pat(text: String, eightBit: Boolean): List<Entry> = text.lineSequence().mapNotNull { line ->
        val t = line.trim()
        if (t.isEmpty() || t.startsWith("#") || t.startsWith(";")) return@mapNotNull null
        val code = t.substringBefore('\t').trim().substringBefore("  ").trim().let { first ->
            // "CODE Description" with a single space: take the first word if it's a code.
            if (CheatCodes.parse(first, eightBit) is CheatCodes.Result.Valid) first else t.substringBefore(' ')
        }
        if (code.isEmpty()) return@mapNotNull null
        val description = t.removePrefix(code).trim().ifEmpty { code }
        Entry(description, code, enabled = false)
    }.toList()
}
