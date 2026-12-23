package com.quillandcell.megaden.rom

import java.util.zip.CRC32

/**
 * The consoles Mega Den plays. Two emulator cores: ClownMDEmu (16-bit Mega Drive / Genesis and
 * Mega CD) and Gearsystem (8-bit Master System, Game Gear and SG-1000 / SC-3000).
 *
 * Stored in the library's `map_mode` column: Mega Drive games keep their cartridge type there
 * (MdHeader.CartType), so no database migration was needed for the 8-bit systems.
 */
enum class GameSystem(
    /** Full name in the library and menus. */
    val label: String,
    /** Badge on covers and in the list. */
    val short: String,
    /** Value in GameEntity.mapMode (null = a Mega Drive cartridge type is stored instead). */
    val mapMode: String?,
    /** Core library file. */
    val coreLibrary: String,
    /** Extension of the temporary copy the core runs (Gearsystem picks the system by it). */
    val runExtension: String,
) {
    MEGA_DRIVE("Mega Drive / Genesis", "MD", null, CORE_16BIT, "md"),
    MEGA_CD("Mega CD / Sega CD", "CD", MdHeader.CartType.MEGA_CD.name, CORE_16BIT, "cue"),
    MASTER_SYSTEM("Master System", "SMS", "MASTER_SYSTEM", CORE_8BIT, "sms"),
    GAME_GEAR("Game Gear", "GG", "GAME_GEAR", CORE_8BIT, "gg"),
    SG_1000("SG-1000", "SG", "SG_1000", CORE_8BIT, "sg");

    val eightBit: Boolean get() = coreLibrary == CORE_8BIT

    /** Layout/display settings family: the 8-bit home consoles share one, Game Gear has its own. */
    val settingsKey: String get() = when (this) {
        MEGA_DRIVE, MEGA_CD -> ""
        MASTER_SYSTEM, SG_1000 -> "_sms"
        GAME_GEAR -> "_gg"
    }

    /** Game Gear: Start. Master System and SG-1000: the console's Pause button. */
    val startLabel: String get() = when (this) {
        MASTER_SYSTEM, SG_1000 -> "PAUSE"
        else -> "START"
    }

    companion object {
        /** From GameEntity.mapMode. */
        fun of(mapMode: String?): GameSystem =
            entries.firstOrNull { it.mapMode != null && it.mapMode == mapMode } ?: MEGA_DRIVE

        /** The systems in the order the library shows them. */
        val LIBRARY_ORDER = listOf(MEGA_DRIVE, MEGA_CD, MASTER_SYSTEM, GAME_GEAR, SG_1000)
    }
}

const val CORE_16BIT = "libclownmdemu_libretro.so"
const val CORE_8BIT = "libgearsystem_libretro.so"

/**
 * 8-bit Sega cartridges: which system a file is for, from its name and its "TMR SEGA" header.
 * Pure Kotlin (no Android), unit-tested on the JVM.
 */
object EightBit {
    /** Extensions that are always 8-bit (.sc = SC-3000, .mv = Othello Multivision). */
    val EXTENSIONS = mapOf(
        "sms" to GameSystem.MASTER_SYSTEM,
        "gg" to GameSystem.GAME_GEAR,
        "sg" to GameSystem.SG_1000,
        "sc" to GameSystem.SG_1000,
        "mv" to GameSystem.SG_1000,
    )

    /** Largest 8-bit cartridge (Korean multi-carts reach 4 MB). */
    const val MAX_BYTES = 4 * 1024 * 1024

    private val HEADER_OFFSETS = intArrayOf(0x7FF0, 0x3FF0, 0x1FF0)
    private val TMR_SEGA = "TMR SEGA".toByteArray(Charsets.ISO_8859_1)

    /** Offset of the "TMR SEGA" header, or -1. */
    fun headerOffset(data: ByteArray): Int {
        for (o in HEADER_OFFSETS) {
            if (data.size >= o + 16 && TMR_SEGA.indices.all { data[o + it] == TMR_SEGA[it] }) return o
        }
        return -1
    }

    /** Region nibble of the header (3 SMS Japan, 4 SMS export, 5-7 Game Gear), or -1. */
    fun regionCode(data: ByteArray): Int {
        val o = headerOffset(data)
        return if (o < 0) -1 else (data[o + 15].toInt() shr 4) and 0x0F
    }

    /**
     * Which 8-bit system [data] (named [name]) is for, or null if it isn't an 8-bit game.
     * .sms / .gg / .sg / .sc / .mv by name (a Game Gear header in a .sms file wins: GG games
     * are sometimes misnamed). A .bin only counts with a TMR SEGA header (otherwise it's a
     * Mega Drive dump, which has "SEGA" at $100 instead).
     */
    fun detect(name: String, data: ByteArray): GameSystem? {
        val byName = EXTENSIONS[RomFormats.extensionOf(name)]
        val region = regionCode(data)
        return when {
            byName == GameSystem.MASTER_SYSTEM && region in 5..7 -> GameSystem.GAME_GEAR
            byName != null -> byName
            RomFormats.extensionOf(name) in setOf("bin", "rom") && !MdHeader.hasSegaSignature(data) -> when (region) {
                3, 4 -> GameSystem.MASTER_SYSTEM
                5, 6, 7 -> GameSystem.GAME_GEAR
                else -> null
            }
            else -> null
        }
    }

    /** Library region for an 8-bit game (from the header; SG-1000 games have none). */
    fun displayRegion(data: ByteArray): MdHeader.DisplayRegion = when (regionCode(data)) {
        3, 5 -> MdHeader.DisplayRegion.JAPAN
        4, 6 -> MdHeader.DisplayRegion.WORLD
        7 -> MdHeader.DisplayRegion.WORLD
        else -> MdHeader.DisplayRegion.UNKNOWN
    }

    /** Some dumps carry a 512-byte copier header in front: drop it (sizes are 8 KB multiples). */
    fun stripCopierHeader(data: ByteArray): ByteArray =
        if (data.size > 512 && data.size % 0x2000 == 512) data.copyOfRange(512, data.size) else data

    fun crc32(data: ByteArray): Long = CRC32().apply { update(data) }.value
}
