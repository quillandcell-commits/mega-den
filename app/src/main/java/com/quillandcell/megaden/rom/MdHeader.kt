package com.quillandcell.megaden.rom

import java.util.zip.CRC32

/**
 * The internal header every Mega Drive / Genesis cartridge carries at $100-$1FF: console name,
 * domestic (Japanese) and overseas titles, serial, checksum, supported I/O devices, ROM / RAM /
 * battery-SRAM ranges and region codes. Pure Kotlin, no Android: unit-tested on the JVM.
 *
 * [parse] expects plain (de-interleaved) ROM bytes: see [RomNormalizer] for .smd and friends.
 */
data class MdHeader(
    val system: String,
    val domesticTitle: String,
    val overseasTitle: String,
    val serial: String,
    val checksum: Int,
    val computedChecksum: Int,
    /** I/O devices from $190, e.g. "J6" = 3-button pad and 6-button pad. */
    val ioSupport: String,
    val romStart: Long,
    val romEnd: Long,
    /** Battery / save RAM ("RA" at $1B0), or null if the game declares none. */
    val sram: SaveRam?,
    val regions: Set<Region>,
    val romSizeBytes: Int,
    val crc32: Long,
    /** A Mega CD disc's header (see MegaCd), not a cartridge's. */
    val isDisc: Boolean = false,
) {
    data class SaveRam(val start: Long, val end: Long, val battery: Boolean, val oddBytesOnly: Boolean) {
        /** Bytes of save data the game can keep (odd- or even-byte SRAM stores half the range). */
        val sizeBytes: Int get() {
            val span = (end - start + 1).coerceIn(0, 0x200000).toInt()
            return if (oddBytesOnly) (span + 1) / 2 else span
        }
    }

    enum class Region(val label: String, val pal: Boolean) {
        JAPAN("Japan", false), USA("USA", false), EUROPE("Europe", true), ASIA("Asia", false);
    }

    /** What the library shows as the game's region (one word). */
    enum class DisplayRegion(val label: String) { WORLD("World"), USA("USA"), EUROPE("Europe"), JAPAN("Japan"), ASIA("Asia"), UNKNOWN("Unknown") }

    /** Cartridge hardware beyond plain ROM (+ SRAM). */
    enum class CartType(val label: String, val supported: Boolean) {
        STANDARD("Standard", true),
        /** Over 4 MB: needs the Sega mapper (Super Street Fighter II). Emulated. */
        SSF2_MAPPER("Bank-switched (over 4 MB)", true),
        /** Virtua Racing's SVP DSP chip: not emulated by the core. */
        SVP("SVP chip", false),
        /** 32X add-on game: not emulated. */
        SEGA_32X("32-bit add-on", false),
        /** Serial EEPROM saves (NBA Jam and a few sports games): saves stay in save states only. */
        EEPROM("EEPROM saves", true),
        /** A Mega CD disc (.cue / .iso / .chd). Runs with the core's own open-source boot ROM. */
        MEGA_CD("CD", true),
    }

    /** The one feature worth a badge in the library. */
    enum class Feature(val label: String?) {
        NONE(null), SIX_BUTTON("6-button"), MULTITAP("Multiplayer"), MOUSE("Mouse"), LIGHT_GUN("Light gun"),
    }

    /** Overseas (English) title when present, else the domestic one; trimmed, single-spaced. */
    val title: String get() = overseasTitle.ifBlank { domesticTitle }

    val checksumValid: Boolean get() = checksum == computedChecksum

    /** The game reads the 6-button pad's X/Y/Z/Mode (header flag '6'). */
    val supportsSixButton: Boolean get() = '6' in ioSupport

    /** Team Player / 4 Way Play multitap ('4'). */
    val supportsMultitap: Boolean get() = '4' in ioSupport

    val hasBattery: Boolean get() = sram?.battery == true

    val displayRegion: DisplayRegion get() = when {
        Region.USA in regions && Region.JAPAN in regions && Region.EUROPE in regions -> DisplayRegion.WORLD
        Region.USA in regions -> DisplayRegion.USA
        Region.EUROPE in regions -> DisplayRegion.EUROPE
        Region.JAPAN in regions -> DisplayRegion.JAPAN
        Region.ASIA in regions -> DisplayRegion.ASIA
        else -> DisplayRegion.UNKNOWN
    }

    /**
     * The console region "Auto" picks: a 60 Hz region whenever the game allows one (USA first,
     * then Japan), Europe (50 Hz) only for Europe-only games. Unknown -> USA.
     */
    val autoRegion: Region get() = when {
        Region.USA in regions -> Region.USA
        Region.JAPAN in regions -> Region.JAPAN
        Region.ASIA in regions -> Region.JAPAN
        Region.EUROPE in regions -> Region.EUROPE
        else -> Region.USA
    }

    val cartType: CartType get() = when {
        isDisc -> CartType.MEGA_CD
        system.contains("32X") -> CartType.SEGA_32X
        serial.contains("MK-1229") || title.uppercase().contains("VIRTUA RACING") -> CartType.SVP
        romSizeBytes > 4 * 1024 * 1024 -> CartType.SSF2_MAPPER
        sram != null && !sram.battery && sram.start == 0x200001L && sram.end <= 0x200001L + 4 -> CartType.EEPROM
        serial.trim().let { s -> EEPROM_SERIALS.any { s.contains(it) } } -> CartType.EEPROM
        else -> CartType.STANDARD
    }

    val feature: Feature get() = when {
        'L' in ioSupport || 'G' in ioSupport -> Feature.LIGHT_GUN
        'M' in ioSupport -> Feature.MOUSE
        supportsMultitap -> Feature.MULTITAP
        supportsSixButton -> Feature.SIX_BUTTON
        else -> Feature.NONE
    }

    companion object {
        /** "SEGA" (or " SEGA") at $100: a plain Mega Drive cartridge dump. */
        fun hasSegaSignature(data: ByteArray): Boolean {
            if (data.size < 0x105) return false
            val s = String(data, 0x100, 5, Charsets.ISO_8859_1)
            return s.startsWith("SEGA") || s.startsWith(" SEGA")
        }

        const val HEADER_START = 0x100
        const val MIN_ROM_SIZE = 0x200

        /** Serials of cartridges that save to a serial EEPROM (the core keeps those in states only). */
        private val EEPROM_SERIALS = listOf(
            "T-081326", "T-81033", "T-081276", "T-81406", "T-081586", "T-81576", "T-81476",
            "G-4060", "T-120106", "T-120096", "T-50176", "T-50396", "T-50446", "T-50516",
            "T-50286", "MK-12056", "MK-1215", "T-12046", "T-12053",
        )

        private fun u8(rom: ByteArray, i: Int) = rom[i].toInt() and 0xFF
        private fun u16(rom: ByteArray, i: Int) = (u8(rom, i) shl 8) or u8(rom, i + 1)
        private fun u32(rom: ByteArray, i: Int): Long = (u16(rom, i).toLong() shl 16) or u16(rom, i + 2).toLong()

        private fun text(rom: ByteArray, start: Int, length: Int): String {
            val sb = StringBuilder()
            for (i in start until start + length) {
                val c = u8(rom, i)
                sb.append(if (c in 0x20..0x7E) c.toChar() else ' ')
            }
            return sb.toString().trim().replace(Regex(" {2,}"), " ")
        }

        /** Sum of the big-endian words from $200 to the end (what the header checksum covers). */
        fun computeChecksum(rom: ByteArray): Int {
            var sum = 0
            var i = 0x200
            while (i + 1 < rom.size) {
                sum = (sum + u16(rom, i)) and 0xFFFF
                i += 2
            }
            if (i < rom.size) sum = (sum + (u8(rom, i) shl 8)) and 0xFFFF
            return sum
        }

        /** True if [rom] (plain byte order) looks like a Mega Drive program. */
        fun looksLikeMegaDrive(rom: ByteArray): Boolean {
            if (rom.size < MIN_ROM_SIZE) return false
            if (text(rom, HEADER_START, 16).contains("SEGA")) return true
            // A few unlicensed games skip the header: accept a sane stack + reset vector instead.
            val ssp = u32(rom, 0)
            val pc = u32(rom, 4)
            return pc in 0x200L until rom.size.toLong() && pc % 2 == 0L && (ssp == 0L || ssp in 0xFF0000L..0x1000000L)
        }

        /**
         * Region codes at $1F0: old style letters (J, U, E; "JUE" = all three) or new style, one
         * hex digit of flags (bit 0 Japan, 1 Asia, 2 USA, 3 Europe; "F" = all).
         */
        fun parseRegions(field: String): Set<Region> {
            val f = field.trim().uppercase()
            if (f.isEmpty()) return emptySet()
            val letters = f.filter { it.isLetterOrDigit() }.take(3)
            val oldStyle = letters.isNotEmpty() && letters.all { it in "JUE" }
            if (oldStyle) {
                return buildSet {
                    if ('J' in letters) add(Region.JAPAN)
                    if ('U' in letters) add(Region.USA)
                    if ('E' in letters) add(Region.EUROPE)
                }
            }
            val flags = letters.firstOrNull()?.digitToIntOrNull(16) ?: return emptySet()
            return buildSet {
                if (flags and 1 != 0) add(Region.JAPAN)
                if (flags and 2 != 0) add(Region.ASIA)
                if (flags and 4 != 0) add(Region.USA)
                if (flags and 8 != 0) add(Region.EUROPE)
            }
        }

        /** Returns null if [rom] is too small or isn't a Mega Drive program. */
        fun parse(rom: ByteArray): MdHeader? {
            if (!looksLikeMegaDrive(rom)) return null
            val h = HEADER_START
            val sramField = text(rom, h + 0xB0, 2)
            val sram = if (sramField == "RA") {
                val type = u8(rom, h + 0xB2)
                val start = u32(rom, h + 0xB4)
                val end = u32(rom, h + 0xB8)
                if (end >= start && start >= 0x200000 && end < 0x400000) {
                    SaveRam(start, end, battery = type and 0x40 != 0, oddBytesOnly = (type shr 3) and 3 == 3 || (type shr 3) and 3 == 2)
                } else null
            } else null
            val crc = CRC32().apply { update(rom) }.value
            return MdHeader(
                system = text(rom, h, 16),
                domesticTitle = text(rom, h + 0x20, 48),
                overseasTitle = text(rom, h + 0x50, 48),
                serial = text(rom, h + 0x80, 14),
                checksum = u16(rom, h + 0x8E),
                computedChecksum = computeChecksum(rom),
                ioSupport = text(rom, h + 0x90, 16).replace(" ", ""),
                romStart = u32(rom, h + 0xA0),
                romEnd = u32(rom, h + 0xA4),
                sram = sram,
                regions = parseRegions(text(rom, h + 0xF0, 3)),
                romSizeBytes = rom.size,
                crc32 = crc,
            )
        }
    }
}
