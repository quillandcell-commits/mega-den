package com.quillandcell.megaden.rom

import java.util.zip.CRC32

/**
 * Mega CD (Sega CD) disc helpers. Pure Kotlin, unit-tested.
 *
 * ClownMDEmu emulates the Mega CD with its own open-source boot ROM (github.com/Clownacy/
 * clownmdemu-mcd-boot), so no console BIOS is needed. Discs are .cue (+ .bin tracks), .iso or
 * .chd. The first sector of a Mega CD data track starts with "SEGADISCSYSTEM" and carries a
 * Mega Drive-style header at user-data offset $100 (titles, serial, region), which [header] reads.
 */
object MegaCd {
    val DISC_EXTENSIONS = setOf("cue", "chd", "iso")
    private const val SIGNATURE = "SEGADISCSYSTEM"

    /** Bytes to read from the start of a data track to identify a disc. */
    const val PROBE_BYTES = 0x10 + 0x200

    fun isDisc(name: String) = RomFormats.extensionOf(name) in DISC_EXTENSIONS

    /**
     * Offset of the user data in [firstBytes] if it's a Mega CD data track: 0 for 2048-byte
     * sectors (.iso / MODE1/2048), 16 for raw 2352-byte sectors (MODE1/2352 .bin). Null otherwise.
     */
    fun userDataOffset(firstBytes: ByteArray): Int? {
        for (offset in intArrayOf(0, 16)) {
            if (firstBytes.size >= offset + SIGNATURE.length &&
                String(firstBytes, offset, SIGNATURE.length, Charsets.ISO_8859_1) == SIGNATURE
            ) return offset
        }
        return null
    }

    /** The disc's game header (title, serial, region...), or null if not a Mega CD data track. */
    fun header(firstBytes: ByteArray, discSize: Long): MdHeader? {
        val offset = userDataOffset(firstBytes) ?: return null
        if (firstBytes.size < offset + 0x200) return null
        val sector = firstBytes.copyOfRange(offset, offset + 0x200)
        val parsed = MdHeader.parse(sector) ?: return null
        return parsed.copy(isDisc = true, romSizeBytes = discSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), crc32 = discId(firstBytes, discSize))
    }

    /** A stable id for a disc without reading hundreds of MB: CRC of the first sector + size. */
    fun discId(firstBytes: ByteArray, discSize: Long): Long =
        CRC32().apply {
            update(firstBytes)
            for (i in 0 until 8) update(((discSize shr (8 * i)) and 0xFF).toInt())
        }.value

    /** The track files a .cue sheet names (FILE "Game (Track 01).bin" BINARY), in order. */
    fun cueFiles(cue: String): List<String> =
        cue.lineSequence().mapNotNull { line ->
            val t = line.trim()
            if (!t.uppercase().startsWith("FILE ")) return@mapNotNull null
            val rest = t.substring(5).trim()
            val name = if (rest.startsWith("\"")) rest.substring(1).substringBefore('"') else rest.substringBeforeLast(' ')
            name.replace('\\', '/').substringAfterLast('/').trim().takeIf { it.isNotEmpty() }
        }.distinct().toList()

    /** The .cue with every FILE path reduced to its plain name (tracks are linked side by side). */
    fun flattenCue(cue: String): String =
        cue.lineSequence().joinToString("\n") { line ->
            val t = line.trim()
            if (!t.uppercase().startsWith("FILE ")) return@joinToString line
            val rest = t.substring(5).trim()
            val (name, type) = if (rest.startsWith("\"")) {
                rest.substring(1).substringBefore('"') to rest.substring(1).substringAfter('"').trim()
            } else {
                rest.substringBeforeLast(' ') to rest.substringAfterLast(' ')
            }
            "FILE \"${name.replace('\\', '/').substringAfterLast('/')}\" $type"
        }

    /**
     * .chd files can't be identified without decompressing them, so in a folder scan a .chd counts
     * as a Mega CD disc only when its folder path says so ("Sega CD", "Mega CD", "SegaCD", "MCD",
     * "SCD"...). Other .chd files belong to the 32-bit disc app (Disc Den). A .chd opened on its
     * own is always treated as Mega CD.
     */
    fun pathSaysMegaCd(path: String): Boolean {
        val p = path.lowercase().replace('_', ' ').replace('-', ' ')
        if (Regex("(sega|mega) ?cd").containsMatchIn(p)) return true
        return p.split('/', '\\', ' ', '(', ')', '[', ']').any { it == "scd" || it == "mcd" || it == "segacd" || it == "megacd" }
    }
}
