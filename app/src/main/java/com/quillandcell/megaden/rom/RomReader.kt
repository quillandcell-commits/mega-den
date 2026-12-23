package com.quillandcell.megaden.rom

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * A cartridge game (Mega Drive, or 8-bit Master System / Game Gear / SG-1000) read from a file the user owns: the ROM as plain bytes (copier dumps already
 * converted by [RomNormalizer]) and the name of the ROM inside.
 */
class RomPayload(val romName: String, rawBytes: ByteArray) {
    /** Master System / Game Gear / SG-1000, or null for a Mega Drive cartridge. */
    val eightBit: GameSystem? = EightBit.detect(romName, rawBytes)
        // A .bin / .rom dump with a 512-byte copier header keeps its "TMR SEGA" header 512 bytes later.
        ?: EightBit.stripCopierHeader(rawBytes).let { if (it.size != rawBytes.size) EightBit.detect(romName, it) else null }
    private val normalized =
        if (eightBit != null) RomNormalizer.Result(EightBit.stripCopierHeader(rawBytes), RomNormalizer.Layout.PLAIN)
        else RomNormalizer.normalize(rawBytes, romName)
    val bytes: ByteArray get() = normalized.bytes
    val layout: RomNormalizer.Layout get() = normalized.layout
    /** Mega Drive header (null for 8-bit games, which have no such header). */
    val header: MdHeader? by lazy { if (eightBit != null) null else MdHeader.parse(bytes) }
    val system: GameSystem get() = eightBit ?: GameSystem.MEGA_DRIVE
    /** CRC32 of the game data (8-bit games: computed here; Mega Drive: from the header parse). */
    val crc32: Long by lazy { header?.crc32 ?: EightBit.crc32(bytes) }
    /** True if this is a game the app can play. */
    val isGame: Boolean get() = eightBit != null || header != null
}

/**
 * Reads a .md / .gen / .bin / .smd file, or the first one inside a .zip or .7z, from any stream.
 * Pure JVM (no Android), shared by the library scanner and the game launcher.
 */
object RomReader {

    /**
     * @param fileName the file's own name (decides plain ROM vs .zip)
     * @return null if the file holds no ROM (e.g. a .zip of something else)
     * @throws IOException on read errors, .rar archives, or files too large to be a game
     */
    fun read(input: InputStream, fileName: String): RomPayload? =
        when (RomFormats.extensionOf(fileName)) {
            "zip" -> firstRomInZip(input)
            "7z" -> firstRomIn7z(input)
            in RomFormats.ROM_EXTENSIONS -> RomPayload(fileName, readLimited(input))
            in RomFormats.UNSUPPORTED_ARCHIVES -> throw IOException("RAR archives can't be opened: extract the game or re-pack it as .zip or .7z")
            else -> null
        }

    private fun firstRomIn7z(input: InputStream): RomPayload? {
        val archive = readLimited(input, RomFormats.MAX_7Z_BYTES, "That .7z is too large (one game per archive, please)")
        try {
            SevenZFile.builder()
                .setSeekableByteChannel(SeekableInMemoryByteChannel(archive))
                .setMaxMemoryLimitKiB(RomFormats.MAX_7Z_DECODER_KB)
                .get()
                .use { sz ->
                    for (entry in sz.entries) {
                        val entryName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                        if (entry.isDirectory || entryName.startsWith(".") || !RomFormats.isRom(entryName)) continue
                        if (entry.size > RomFormats.MAX_ROM_BYTES) throw IOException("File is too large to be a cartridge game")
                        return RomPayload(entryName, sz.getInputStream(entry).use { readLimited(it) })
                    }
                    return null
                }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) { // damaged archive, unsupported method, too much memory needed...
            throw IOException("Couldn't open that .7z (${e.message ?: e.javaClass.simpleName})", e)
        } catch (e: OutOfMemoryError) {
            throw IOException("That .7z needs too much memory to open; re-pack it as .zip", e)
        }
    }

    private fun firstRomInZip(input: InputStream): RomPayload? {
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: return null
                val entryName = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && !entryName.startsWith(".") && RomFormats.isRom(entryName)) {
                    return RomPayload(entryName, readLimited(zip))
                }
            }
        }
    }

    /** Reads at most [limit] bytes so a malformed or hostile file can't exhaust memory. */
    fun readLimited(
        input: InputStream,
        limit: Int = RomFormats.MAX_ROM_BYTES,
        tooLarge: String = "File is too large to be a cartridge game",
    ): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException(tooLarge)
            buffer.write(chunk, 0, n)
        }
        return buffer.toByteArray()
    }
}

/**
 * Battery-save (.srm) file names.
 *
 * The host names the save after the file the core runs, so the app runs every game as
 * `cache/run/<saveName>.md` and the save lands in `files/saves/<saveName>.srm`.
 *
 *  * Readable and portable: the user's own file name ("Sonic The Hedgehog 3 (USA)"), which is what
 *    RetroArch and PC emulators use too, so exported saves just work.
 *  * Stable: chosen once when a game is added and stored in the database; renaming or moving
 *    the file later never changes it.
 *  * Collision-safe: if a *different* game (different CRC) already owns that name, a short CRC
 *    tag is added: "Game [1A2B3C4D]". Two copies of the *same* game share one save.
 */
object SaveNames {
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\x00-\\x1F]")

    fun baseName(fileName: String): String =
        fileName.substringBeforeLast('.')
            .replace(ILLEGAL, "_")
            .trim().trim('.')
            .take(100)
            .ifEmpty { "game" }

    fun withCrcTag(base: String, crc32: Long): String = "$base [%08X]".format(crc32 and 0xFFFFFFFFL)

    /** [ownerCrcOf] returns the CRC of the game already using a name, or null if it's free. */
    fun choose(fileName: String, crc32: Long, ownerCrcOf: (String) -> Long?): String {
        val base = baseName(fileName)
        val owner = ownerCrcOf(base)
        if (owner == null || owner == crc32) return base
        val tagged = withCrcTag(base, crc32)
        val taggedOwner = ownerCrcOf(tagged)
        check(taggedOwner == null || taggedOwner == crc32) { "CRC collision on $tagged" }
        return tagged
    }
}
