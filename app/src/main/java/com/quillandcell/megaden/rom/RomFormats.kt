package com.quillandcell.megaden.rom

/** File types the app opens. Everything is Bring-Your-Own-File: nothing is ever bundled. */
object RomFormats {
    /**
     * Mega Drive / Genesis cartridge dumps (.smd and .md interleaved copier dumps are converted
     * by [RomNormalizer]; .68k and .sgd are rarer names for the same plain data), plus the 8-bit
     * cartridges: .sms Master System, .gg Game Gear, .sg / .sc / .mv SG-1000 family ([EightBit]).
     * A .bin or .rom can be either: its header decides (a .rom without a Sega header is not listed).
     */
    val ROM_EXTENSIONS = setOf("md", "gen", "bin", "smd", "68k", "sgd", "rom") + EightBit.EXTENSIONS.keys
    val ARCHIVE_EXTENSIONS = setOf("zip", "7z")

    /** RAR archives aren't opened (see docs/DECISIONS.md): the library explains instead. */
    val UNSUPPORTED_ARCHIVES = setOf("rar")

    /** Largest real game: Super Street Fighter II, 5 MB (+ .smd header); 10 MB leaves headroom for hacks. */
    const val MAX_ROM_BYTES = 10 * 1024 * 1024

    /** A .7z is read into memory to be opened (it needs random access); one game per archive is the norm. */
    const val MAX_7Z_BYTES = 64 * 1024 * 1024

    /** Memory the 7z decoder may use (its dictionary). 7-Zip's "Ultra" setting needs 64 MB. */
    const val MAX_7Z_DECODER_KB = 192 * 1024

    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()
    fun isRom(name: String) = extensionOf(name) in ROM_EXTENSIONS
    /** Listed by the scanner. .rar is listed too, so the player is told why it can't be opened. */
    fun isSupported(name: String) = extensionOf(name).let { it in ROM_EXTENSIONS || it in ARCHIVE_EXTENSIONS || it in UNSUPPORTED_ARCHIVES }
    fun isUnsupportedArchive(name: String) = extensionOf(name) in UNSUPPORTED_ARCHIVES
}
