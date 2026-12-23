package com.quillandcell.megaden.data.library

import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.family.DenFamily
import com.quillandcell.megaden.family.ThisDen
import com.quillandcell.megaden.rom.MdHeader
import com.quillandcell.megaden.rom.MegaCd
import com.quillandcell.megaden.rom.RomFormats
import com.quillandcell.megaden.rom.RomPayload
import com.quillandcell.megaden.rom.EightBit
import com.quillandcell.megaden.rom.RomReader
import com.quillandcell.megaden.rom.SaveNames
import java.io.IOException
import java.io.InputStream

/** One file or folder inside a user-granted folder. */
data class DocEntry(
    val uri: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
)

/** A folder tree the scanner can walk. On Android: SafDocumentTree. In tests: a fake. */
interface DocumentTree {
    val rootUri: String

    /** @throws IOException if the folder can't be listed (permission lost, SD card removed ...) */
    fun listChildren(dirUri: String): List<DocEntry>

    fun open(fileUri: String): InputStream
}

/** What the scanner needs from the database. Blocking calls: always run off the main thread. */
interface LibraryStore {
    fun gamesInFolder(folderId: Long): List<GameEntity>
    /** CRC of the game that already uses [saveName], or null if nobody does. */
    fun crcOwningSaveName(saveName: String): Long?
    /** A game the user opened on its own (no folder) with this CRC, if any. */
    fun singleFileGameWithCrc(crc32: Long): GameEntity?
    fun upsert(game: GameEntity): Long
    fun delete(ids: List<Long>)
    fun markScanned(folderId: Long, time: Long)
}

data class ScanResult(
    val found: Int = 0,
    val added: Int = 0,
    val updated: Int = 0,
    val moved: Int = 0,
    /** Games first opened as single files, now found in this folder (no duplicate entry). */
    val adopted: Int = 0,
    val removed: Int = 0,
    val notGames: Int = 0,
    /** False if part of the tree couldn't be listed; then nothing was removed. */
    val complete: Boolean = true,
    val unreadable: List<String> = emptyList(),
    /** Files for the other Den apps (package -> count), e.g. .gba files: Cartridge Den. */
    val otherConsoles: Map<String, Int> = emptyMap(),
)

/**
 * Finds Mega Drive / Genesis games (.md, .gen, .bin, .smd), Mega CD discs and 8-bit Master System /
 * Game Gear / SG-1000 games (.sms, .gg, .sg, .sc, .mv), also inside .zip / .7z, in a folder tree and
 * keeps the library in step with it.
 *
 *  * Fast rescans: files whose size and date haven't changed are not opened again.
 *  * Renamed / moved files keep their library entry (favorite, play time, save) by CRC match.
 *  * Removed files leave the library, but only after a complete listing: if the SD card is
 *    out or permission was lost, nothing is deleted.
 */
class LibraryScanner(
    private val store: LibraryStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val MAX_DEPTH = 8
        const val MAX_FILES = 20_000
        private const val DISC_PROBE = 64 * 1024

        /** "Streets of Rage 2 (USA) [!].md" -> "Streets of Rage 2". Falls back to the full name. */
        fun displayTitleOf(fileName: String): String {
            val stem = fileName.substringBeforeLast('.')
            val cleaned = stem.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").replace('_', ' ').trim()
            return cleaned.ifEmpty { stem }
        }
    }

    /** @throws IOException if the folder itself can't be listed (nothing is changed then). */
    fun scanFolder(folderId: Long, tree: DocumentTree, onProgress: (Int) -> Unit = {}): ScanResult {
        val otherConsoles = mutableMapOf<String, Int>()
        val walked = walk(tree, otherConsoles)
        val files = walked.files
        val complete = walked.complete
        val existing = store.gamesInFolder(folderId)
        val byUri = existing.associateBy { it.documentUri }
        val walkedUris = files.mapTo(HashSet()) { it.uri }
        // Library entries whose file wasn't found: maybe renamed/moved (matched by CRC below).
        val orphans = existing.filter { it.documentUri !in walkedUris }.toMutableList()
        val noLongerGames = mutableListOf<Long>()
        val unreadable = mutableListOf<String>()
        var added = 0
        var updated = 0
        var moved = 0
        var adopted = 0
        var notGames = 0

        files.forEachIndexed { index, file ->
            onProgress(index + 1)
            val old = byUri[file.uri]
            if (old != null && old.fileSize == file.size && old.fileLastModified == file.lastModified) return@forEachIndexed
            // .bin is also the disc-image extension (hundreds of MB), and .rom is used by many other
            // systems: never read an oversized one.
            if (RomFormats.extensionOf(file.name) in setOf("bin", "rom") && file.size > RomFormats.MAX_ROM_BYTES) {
                notGames++
                if (old != null) noLongerGames += old.id
                return@forEachIndexed
            }

            val ident: Identified = try {
                if (MegaCd.isDisc(file.name)) {
                    val dir = walked.parentOf[file.uri] ?: tree.rootUri
                    val disc = identifyDisc(file, tree, walked.pathOf[dir].orEmpty(), walked.childrenOf[dir].orEmpty())
                    if (disc == null) {
                        // Not a Mega CD disc: probably one for the 32-bit disc app.
                        countSibling(file.name, otherConsoles)
                        notGames++
                        if (old != null) noLongerGames += old.id
                        return@forEachIndexed
                    }
                    disc
                } else {
                    val payload = tree.open(file.uri).use { RomReader.read(it, file.name) }
                    if (payload == null || !payload.isGame) {
                        notGames++
                        if (old != null) noLongerGames += old.id
                        return@forEachIndexed
                    }
                    Identified.Cartridge(payload)
                }
            } catch (e: IOException) {
                unreadable += file.name
                return@forEachIndexed
            }

            when {
                old != null -> {
                    store.upsert(ident.refresh(old, file))
                    updated++
                }
                else -> {
                    val movedFrom = orphans.firstOrNull { it.crc32 == ident.crc32 }
                    if (movedFrom != null) {
                        orphans.remove(movedFrom)
                        store.upsert(ident.refresh(movedFrom, file).copy(documentUri = file.uri))
                        moved++
                    } else {
                        val single = store.singleFileGameWithCrc(ident.crc32)
                        if (single != null) {
                            // Opened on its own earlier: move it into this folder, keeping its
                            // favorite, play time and save, instead of listing it twice.
                            store.upsert(ident.refresh(single, file).copy(folderId = folderId, documentUri = file.uri))
                            adopted++
                        } else {
                            store.upsert(ident.create(folderId, file))
                            added++
                        }
                    }
                }
            }
        }

        val toRemove = if (complete) orphans.map { it.id } + noLongerGames else emptyList()
        if (toRemove.isNotEmpty()) store.delete(toRemove)
        store.markScanned(folderId, clock())
        return ScanResult(
            found = files.size, added = added, updated = updated, moved = moved, adopted = adopted,
            removed = toRemove.size, notGames = notGames, complete = complete, unreadable = unreadable,
            otherConsoles = otherConsoles,
        )
    }

    /** Builds the library entry for a game opened on its own (no folder). Null if not a game. */
    fun identifySingleFile(file: DocEntry, open: () -> InputStream): GameEntity? {
        if (MegaCd.isDisc(file.name)) {
            // A .cue on its own can't reach its .bin tracks: those need the folder added.
            if (RomFormats.extensionOf(file.name) == "cue") return null
            val probe = open().use { readUpTo(it, DISC_PROBE) }
            val disc = discFromProbe(probe, file.size, isChd = RomFormats.extensionOf(file.name) == "chd") ?: return null
            return disc.create(null, file)
        }
        val payload = open().use { RomReader.read(it, file.name) } ?: return null
        if (!payload.isGame) return null
        return newGame(folderId = null, file = file, payload = payload)
    }

    // ---------------------------------------------------------------- identification -------

    /** What a scanned file turned out to be. */
    private sealed interface Identified {
        val crc32: Long

        /** A Mega Drive cartridge or an 8-bit (Master System / Game Gear / SG-1000) one. */
        class Cartridge(val payload: RomPayload) : Identified {
            override val crc32 get() = payload.crc32
        }

        class Disc(val header: MdHeader?, override val crc32: Long, val size: Long) : Identified
    }

    private fun Identified.create(folderId: Long?, file: DocEntry): GameEntity = when (this) {
        is Identified.Cartridge -> newGame(folderId, file, payload)
        is Identified.Disc -> GameEntity(
            folderId = folderId,
            documentUri = file.uri,
            fileName = file.name,
            displayTitle = displayTitleOf(file.name),
            headerTitle = header?.title?.ifBlank { null },
            region = (header?.displayRegion ?: MdHeader.DisplayRegion.UNKNOWN).name,
            mapMode = MdHeader.CartType.MEGA_CD.name,
            chip = (header?.feature ?: MdHeader.Feature.NONE).name,
            romSizeBytes = size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            sramSizeBytes = 0,
            crc32 = crc32,
            saveName = SaveNames.choose(file.name, crc32) { store.crcOwningSaveName(it) },
            fileSize = file.size,
            fileLastModified = file.lastModified,
            addedAt = clock(),
        )
    }

    private fun Identified.refresh(game: GameEntity, file: DocEntry): GameEntity = when (this) {
        is Identified.Cartridge -> game.withFileInfo(file, payload)
        is Identified.Disc -> game.copy(
            fileName = file.name,
            displayTitle = displayTitleOf(file.name),
            headerTitle = header?.title?.ifBlank { null },
            region = (header?.displayRegion ?: MdHeader.DisplayRegion.UNKNOWN).name,
            mapMode = MdHeader.CartType.MEGA_CD.name,
            chip = (header?.feature ?: MdHeader.Feature.NONE).name,
            romSizeBytes = size.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            sramSizeBytes = 0,
            crc32 = crc32,
            fileSize = file.size,
            fileLastModified = file.lastModified,
        )
    }

    /**
     * A Mega CD disc, or null. .iso: the first sector says so. .cue: the first track it names
     * (looked up next to it) says so. .chd: compressed, so only by folder name (MegaCd.pathSaysMegaCd).
     */
    private fun identifyDisc(file: DocEntry, tree: DocumentTree, dirPath: String, siblings: List<DocEntry>): Identified.Disc? =
        when (RomFormats.extensionOf(file.name)) {
            "iso" -> discFromProbe(tree.open(file.uri).use { readUpTo(it, DISC_PROBE) }, file.size, isChd = false)
            "chd" -> if (!MegaCd.pathSaysMegaCd("$dirPath/${file.name}")) null
                     else discFromProbe(tree.open(file.uri).use { readUpTo(it, DISC_PROBE) }, file.size, isChd = true)
            "cue" -> {
                val cue = tree.open(file.uri).use { readUpTo(it, 64 * 1024) }.toString(Charsets.UTF_8)
                val tracks = MegaCd.cueFiles(cue).map { name -> siblings.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                val first = tracks.firstOrNull()
                if (first == null || tracks.any { it == null }) null
                else discFromProbe(tree.open(first.uri).use { readUpTo(it, DISC_PROBE) }, tracks.sumOf { it!!.size }, isChd = false)
            }
            else -> null
        }

    private fun discFromProbe(probe: ByteArray, size: Long, isChd: Boolean): Identified.Disc? {
        if (isChd) {
            if (probe.size < 8 || String(probe, 0, 8, Charsets.ISO_8859_1) != "MComprHD") return null
            return Identified.Disc(header = null, crc32 = MegaCd.discId(probe, size), size = size)
        }
        val header = MegaCd.header(probe, size) ?: return null
        return Identified.Disc(header, header.crc32, size)
    }

    private fun readUpTo(input: InputStream, limit: Int): ByteArray {
        val out = ByteArray(limit)
        var n = 0
        while (n < limit) {
            val r = input.read(out, n, limit - n)
            if (r < 0) break
            n += r
        }
        return out.copyOf(n)
    }

    /** Counts a file another Den app plays (by extension only: nothing is opened). */
    private fun countSibling(name: String, into: MutableMap<String, Int>) {
        DenFamily.siblingFor(name, ThisDen.PACKAGE)?.let { into.merge(it.packageName, 1, Int::plus) }
    }

    /** A folder walk: the candidate files, plus where each sits (to resolve .cue tracks). */
    private class WalkResult(
        val files: List<DocEntry>,
        val complete: Boolean,
        /** file uri -> folder uri */
        val parentOf: Map<String, String>,
        /** folder uri -> every file in it (any type) */
        val childrenOf: Map<String, List<DocEntry>>,
        /** folder uri -> its path from the picked folder ("Sega CD/RPGs") */
        val pathOf: Map<String, String>,
    )

    private fun walk(tree: DocumentTree, otherConsoles: MutableMap<String, Int>): WalkResult {
        val files = mutableListOf<DocEntry>()
        val parentOf = HashMap<String, String>()
        val childrenOf = HashMap<String, List<DocEntry>>()
        val pathOf = HashMap<String, String>()
        var complete = true
        // (folder uri, depth, path)
        val stack = ArrayDeque<Triple<String, Int, String>>()
        fun take(dir: String, depth: Int, path: String, children: List<DocEntry>) {
            pathOf[dir] = path
            childrenOf[dir] = children.filter { !it.isDirectory }
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth < MAX_DEPTH) stack.addLast(Triple(child.uri, depth + 1, if (path.isEmpty()) child.name else "$path/${child.name}"))
                } else if (RomFormats.isSupported(child.name) || MegaCd.isDisc(child.name)) {
                    files += child
                    parentOf[child.uri] = dir
                } else {
                    countSibling(child.name, otherConsoles)
                }
            }
        }
        take(tree.rootUri, 0, "", tree.listChildren(tree.rootUri)) // root failure propagates: abort the scan
        while (stack.isNotEmpty() && files.size < MAX_FILES) {
            val (dir, depth, path) = stack.removeLast()
            val children = try {
                tree.listChildren(dir)
            } catch (e: IOException) {
                complete = false
                continue
            }
            take(dir, depth, path, children)
        }
        if (files.size >= MAX_FILES) complete = false
        return WalkResult(files.take(MAX_FILES), complete, parentOf, childrenOf, pathOf)
    }

    private fun newGame(folderId: Long?, file: DocEntry, payload: RomPayload): GameEntity {
        val crc = payload.crc32
        return GameEntity(
            folderId = folderId,
            documentUri = file.uri,
            fileName = file.name,
            displayTitle = displayTitleOf(file.name),
            headerTitle = payload.header?.title?.ifBlank { null },
            region = regionOf(payload),
            mapMode = mapModeOf(payload),
            chip = (payload.header?.feature ?: MdHeader.Feature.NONE).name,
            romSizeBytes = payload.bytes.size,
            sramSizeBytes = payload.header?.sram?.sizeBytes ?: 0,
            crc32 = crc,
            saveName = SaveNames.choose(file.name, crc) { store.crcOwningSaveName(it) },
            fileSize = file.size,
            fileLastModified = file.lastModified,
            addedAt = clock(),
        )
    }

    /** Refreshes file-derived fields, keeping id, favorite, play time and the save name. */
    private fun GameEntity.withFileInfo(file: DocEntry, payload: RomPayload): GameEntity = copy(
        fileName = file.name,
        displayTitle = displayTitleOf(file.name),
        headerTitle = payload.header?.title?.ifBlank { null },
        region = regionOf(payload),
        mapMode = mapModeOf(payload),
        chip = (payload.header?.feature ?: MdHeader.Feature.NONE).name,
        romSizeBytes = payload.bytes.size,
        sramSizeBytes = payload.header?.sram?.sizeBytes ?: 0,
        crc32 = payload.crc32,
        fileSize = file.size,
        fileLastModified = file.lastModified,
    )

    /** Mega Drive: the cartridge type. 8-bit: the system (see GameSystem.mapMode). */
    private fun mapModeOf(payload: RomPayload): String =
        payload.eightBit?.mapMode ?: payload.header!!.cartType.name

    private fun regionOf(payload: RomPayload): String =
        (payload.header?.displayRegion ?: if (payload.eightBit != null) EightBit.displayRegion(payload.bytes) else MdHeader.DisplayRegion.UNKNOWN).name
}
