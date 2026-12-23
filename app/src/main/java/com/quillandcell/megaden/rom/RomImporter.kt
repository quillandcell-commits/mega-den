package com.quillandcell.megaden.rom

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.ParcelFileDescriptor
import android.system.Os
import java.io.File
import java.io.IOException

/** A game copied to app storage, ready for the core (which needs a real file path). */
data class ImportedRom(
    val file: File,
    val displayName: String,
    val header: MdHeader?,
    val system: GameSystem = if (header?.isDisc == true) GameSystem.MEGA_CD else GameSystem.MEGA_DRIVE,
)

/**
 * Prepares the single "active" ROM copy the core runs from.
 *
 * The core needs a real file path, so the game the user picked (a SAF document, maybe inside a
 * .zip / .7z, maybe a .smd that gets converted) is copied to `cache/run/<saveName>.md` (.sms,
 * .gg or .sg for the 8-bit systems). Only ONE copy ever exists: the folder is
 * emptied before each launch and at app start, so it never grows. The file name is the game's
 * stable save name, which is what makes its battery save `files/saves/<saveName>.srm`.
 */
class RomImporter(private val context: Context) {

    private val runDir: File get() = File(context.cacheDir, "run").apply { mkdirs() }

    /** The startup clean-up runs in the background, so it and a launch must not interleave. */
    private val lock = Any()

    /** Open file descriptors behind a Mega CD disc's links (kept open while it plays). */
    private val discFds = mutableListOf<ParcelFileDescriptor>()

    private fun closeDiscFds() {
        discFds.forEach { runCatching { it.close() } }
        discFds.clear()
    }

    /** Deletes every temporary ROM copy (and disc link). Call only while no game is running. */
    fun clearRunDir() = synchronized(lock) {
        closeDiscFds()
        runDir.listFiles()?.forEach { it.deleteRecursively() }
        Unit
    }

    /**
     * Prepares a Mega CD disc without copying hundreds of MB: each file (the .iso / .chd, or the
     * .cue's track files) is opened through Android's file picker grant and linked into
     * cache/run/disc/ as a symlink to /proc/self/fd/N, which the core opens like a normal file.
     * A .cue is copied (it's tiny) with its FILE lines reduced to plain names.
     *
     * [tracks]: (name, uri) for each file a .cue names (see LibraryRepository.discTracks).
     */
    suspend fun prepareDisc(uri: Uri, fileName: String, saveName: String, title: String, tracks: List<Pair<String, Uri>>): ImportedRom =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                closeDiscFds()
                runDir.listFiles()?.forEach { it.deleteRecursively() }
                val dir = File(runDir, "disc").apply { mkdirs() }
                val resolver = context.contentResolver
                fun link(name: String, target: Uri): File {
                    val pfd = try {
                        resolver.openFileDescriptor(target, "r")
                    } catch (e: SecurityException) {
                        throw IOException("The app no longer has access to $name. Add its folder again.", e)
                    } ?: throw IOException("Couldn't open $name")
                    discFds += pfd
                    val f = File(dir, name.replace('/', '_'))
                    try {
                        Os.symlink("/proc/self/fd/${pfd.fd}", f.path)
                    } catch (e: Exception) {
                        throw IOException("Couldn't prepare $name for the emulator (${e.message})", e)
                    }
                    return f
                }
                val ext = RomFormats.extensionOf(fileName)
                val main: File
                val probeUri: Uri
                var size = 0L
                if (ext == "cue") {
                    if (tracks.isEmpty()) throw IOException("$fileName doesn't name any track files")
                    for ((name, u) in tracks) {
                        link(name, u)
                        size += runCatching { resolver.openFileDescriptor(u, "r")?.use { it.statSize } ?: 0L }.getOrDefault(0L)
                    }
                    val cue = resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IOException("Couldn't open $fileName")
                    main = File(dir, "$saveName.cue").apply { writeText(MegaCd.flattenCue(cue)) }
                    probeUri = tracks.first().second
                } else {
                    main = link("$saveName.$ext", uri)
                    size = discFds.last().statSize
                    probeUri = uri
                }
                val probe = resolver.openInputStream(probeUri)?.use { input ->
                    val buf = ByteArray(MegaCd.PROBE_BYTES)
                    var n = 0
                    while (n < buf.size) { val r = input.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                    buf.copyOf(n)
                } ?: ByteArray(0)
                ImportedRom(main, title, MegaCd.header(probe, size), GameSystem.MEGA_CD)
            }
        }

    /** [patch]: a .ips / .bps / .ups applied in memory (the user's file is never changed). */
    suspend fun prepareFromUri(uri: Uri, fileName: String, saveName: String, title: String, patch: File? = null): ImportedRom =
        withContext(Dispatchers.IO) {
            var payload = try {
                context.contentResolver.openInputStream(uri)?.use { RomReader.read(it, fileName) }
            } catch (e: SecurityException) {
                throw IOException("The app no longer has access to $fileName. Add its folder again.", e)
            } ?: throw IOException("$fileName isn't a supported game (or can't be opened)")
            if (patch != null) {
                val patched = RomPatcher.apply(payload.bytes, patch.readBytes(), patch.name)
                payload = RomPayload(payload.romName, patched)
            }
            writeRunCopy(payload, saveName, title)
        }

    /** Our own homebrew test ROM, bundled in assets (the only ROM the app ships). */
    suspend fun prepareFromAsset(assetPath: String, saveName: String, title: String): ImportedRom =
        withContext(Dispatchers.IO) {
            val payload = context.assets.open(assetPath).use { RomReader.read(it, assetPath.substringAfterLast('/')) }
                ?: throw IOException("Missing $assetPath")
            writeRunCopy(payload, saveName, title)
        }

    private fun writeRunCopy(payload: RomPayload, saveName: String, title: String): ImportedRom = synchronized(lock) {
        runDir.listFiles()?.forEach { it.deleteRecursively() }
        // The extension tells Gearsystem which 8-bit system it is (.sms / .gg / .sg).
        val out = File(runDir, "$saveName.${payload.system.runExtension}")
        out.writeBytes(payload.bytes)
        ImportedRom(out, title, payload.header, payload.system)
    }
}
