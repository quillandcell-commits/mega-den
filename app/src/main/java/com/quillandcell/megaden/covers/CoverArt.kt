package com.quillandcell.megaden.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import com.quillandcell.megaden.data.db.DenDatabase
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.data.library.DocEntry
import com.quillandcell.megaden.data.library.SafDocumentTree
import com.quillandcell.megaden.rom.MdHeader
import com.quillandcell.megaden.rom.GameSystem
import com.quillandcell.megaden.settings.GlobalSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cover pictures for the library, in this order:
 *  1. The picture the player chose ("Set cover…" or "Use this picture as the game's cover").
 *     That's GameEntity.coverPath; "Reset cover" clears it.
 *  2. Art embedded in the game file: the Mega Drive's cartridge and CD formats carry no
 *     picture data (unlike DS or PSP icons), so there's nothing to read here.
 *  3. A picture the player keeps next to the game file, or in a "covers" folder, with the
 *     same name (.png / .jpg / .jpeg / .webp). Copied into the app's cache.
 *  4. Optional download from the libretro-thumbnails box-art collection, matched by the
 *     cartridge's checksum against libretro-database's No-Intro list (CD games: Redump
 *     names), else by a cleaned-up file name. See CoverNames.
 *  5. Otherwise the library draws a generated tile (CoverTiles.kt).
 *
 * Privacy: downloads are the ONLY network use in the app. The only thing that leaves the phone
 * is a game's name inside an HTTPS image URL on GitHub's servers (raw.githubusercontent.com):
 * no accounts, no IDs, no analytics, a neutral User-Agent, no cookies. Each picture is saved
 * here, so it downloads once and the library works offline afterwards. Background downloads
 * wait for an unmetered connection (Wi-Fi); "Refresh covers" may use any connection.
 */
class CoverArt(
    private val context: Context,
    private val db: DenDatabase,
    private val settings: GlobalSettings,
    private val scope: CoroutineScope,
) {
    private val dir = File(context.filesDir, "covers/auto").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("covers", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _version = MutableStateFlow(0)
    /** Bumped whenever a cover is added or removed, so tiles reload their picture. */
    val version: StateFlow<Int> = _version.asStateFlow()

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun dismissMessage() { _message.value = null }

    private val _downloadEnabled = MutableStateFlow(settings.coverDownload)
    val downloadEnabled: StateFlow<Boolean> = _downloadEnabled.asStateFlow()

    private val _promptNeeded = MutableStateFlow(!settings.coverPromptAnswered)
    /** The one-time "Download cover art for your games?" question hasn't been answered yet. */
    val promptNeeded: StateFlow<Boolean> = _promptNeeded.asStateFlow()

    @Volatile private var table: CoverNames.Table? = null

    private fun table(): CoverNames.Table = table ?: synchronized(this) {
        table ?: runCatching {
            context.assets.open("covers/md_names.tsv").bufferedReader().useLines { cart ->
                context.assets.open("covers/mcd_names.tsv").bufferedReader().useLines { cd ->
                    CoverNames.Table.parse(cart, cd)
                }
            }
        }.getOrDefault(CoverNames.Table.EMPTY).also { table = it }
    }

    private fun isCd(game: GameEntity) = game.mapMode == MdHeader.CartType.MEGA_CD.name
    private fun key(game: GameEntity) = "%08x".format(game.crc32 and 0xFFFFFFFFL) + when (GameSystem.of(game.mapMode)) {
        GameSystem.MEGA_DRIVE -> ""
        GameSystem.MEGA_CD -> "_cd"
        GameSystem.MASTER_SYSTEM -> "_sms"
        GameSystem.GAME_GEAR -> "_gg"
        GameSystem.SG_1000 -> "_sg"
    }

    /** 8-bit name tables, loaded on first use (one per console). */
    private val eightBitTables = java.util.concurrent.ConcurrentHashMap<GameSystem, CoverNames.Table>()

    private fun tableFor(system: GameSystem): CoverNames.Table = when (system) {
        GameSystem.MEGA_DRIVE, GameSystem.MEGA_CD -> table()
        else -> eightBitTables.getOrPut(system) {
            val file = when (system) { GameSystem.GAME_GEAR -> "gg_names.tsv"; GameSystem.SG_1000 -> "sg_names.tsv"; else -> "sms_names.tsv" }
            runCatching {
                context.assets.open("covers/$file").bufferedReader().useLines { lines -> CoverNames.Table.parse(lines, emptySequence()) }
            }.getOrDefault(CoverNames.Table.EMPTY)
        }
    }

    private fun repoFor(game: GameEntity): String = when (GameSystem.of(game.mapMode)) {
        GameSystem.MEGA_DRIVE -> CoverNames.CART_REPO
        GameSystem.MEGA_CD -> CoverNames.CD_REPO
        GameSystem.MASTER_SYSTEM -> CoverNames.SMS_REPO
        GameSystem.GAME_GEAR -> CoverNames.GG_REPO
        GameSystem.SG_1000 -> CoverNames.SG_REPO
    }
    private fun autoFile(game: GameEntity) = File(dir, key(game) + ".jpg")

    /** The picture to show for [game], or null for a generated tile. */
    fun fileFor(game: GameEntity): File? =
        game.coverPath?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
            ?: autoFile(game).takeIf { it.isFile && it.length() > 0 }

    /** True if [game]'s picture is box art (portrait), not the player's own 4:3 screenshot. */
    fun isBoxArt(game: GameEntity): Boolean = game.coverPath == null && autoFile(game).isFile

    // ---------------- settings ----------------

    fun answerPrompt(download: Boolean) {
        settings.coverPromptAnswered = true
        _promptNeeded.value = false
        setDownloadEnabled(download)
        if (download && !unmeteredOk()) _message.value = "Cover art will download the next time you're on Wi-Fi"
    }

    fun setDownloadEnabled(on: Boolean) {
        settings.coverDownload = on
        _downloadEnabled.value = on
        if (on) refresh(userRequested = false)
    }

    /** Deletes every downloaded or copied cover (the player's own chosen pictures stay). */
    fun clearCache() = scope.launch(Dispatchers.IO) {
        mutex.withLock {
            val n = dir.listFiles().orEmpty().count { it.name.endsWith(".jpg") }
            dir.listFiles().orEmpty().forEach { it.delete() }
            prefs.edit { clear() }
            // Pictures that sit next to the games are the player's own: bring those straight
            // back (no network). Downloads return only with Refresh covers or the next scan.
            runCatching { findLocal(db.games().all()) }
            _version.update { it + 1 }
            _message.value = if (n == 0) "The cover cache was already empty" else "Cleared the cover cache. Tap Refresh covers to download again"
        }
    }

    // ---------------- finding covers ----------------

    /**
     * Looks for covers for every game without one: the player's own pictures first, then (if
     * allowed) a download. [userRequested] = the "Refresh covers" button: retries games that
     * found nothing before and may use mobile data.
     */
    fun refresh(userRequested: Boolean) {
        scope.launch(Dispatchers.IO) {
            if (userRequested && mutex.isLocked) { _message.value = "Already looking for covers…"; return@launch }
            mutex.withLock {
                _working.value = true
                try {
                    val games = db.games().all()
                    val local = findLocal(games)
                    var downloaded = 0
                    var offline = false
                    if (settings.coverDownload && settings.coverPromptAnswered) {
                        val ok = if (userRequested) online() else unmeteredOk()
                        if (ok) downloaded = download(games, retryMisses = userRequested) else offline = userRequested
                    }
                    if (userRequested) {
                        _message.value = when {
                            offline -> "No internet connection: covers you already have still work offline"
                            !settings.coverDownload -> if (local > 0) "Found $local cover${if (local == 1) "" else "s"} in your folders (downloads are off)" else "No new covers in your folders (downloads are off in Cover art settings)"
                            local + downloaded == 0 -> "Covers are up to date"
                            else -> "Added ${local + downloaded} cover${if (local + downloaded == 1) "" else "s"}"
                        }
                    }
                } catch (e: Exception) {
                    if (userRequested) _message.value = "Couldn't update covers: ${e.message}"
                } finally {
                    _working.value = false
                }
            }
        }
    }

    /** Step 3: pictures next to the games or in a "covers" folder. @return covers added or changed. */
    private suspend fun findLocal(games: List<GameEntity>): Int {
        var added = 0
        val byFolder = games.filter { it.coverPath == null && it.folderId != null }.groupBy { it.folderId!! }
        if (byFolder.isEmpty()) return 0
        val folders = db.romFolders().all().associateBy { it.id }
        for ((folderId, inFolder) in byFolder) {
            val folder = folders[folderId] ?: continue
            val images = try { listImages(SafDocumentTree(context.contentResolver, folder.treeUri.toUri())) } catch (e: Exception) { continue }
            if (images.isEmpty()) continue
            val matches = CoverNames.matchLocal(inFolder.map { it to it.fileName }, images.map { Triple(it.first.name, it.first.uri, it.second) })
            val byUri = images.associateBy { it.first.uri }
            for ((game, uri) in matches) {
                val entry = byUri[uri]?.first ?: continue
                val stamp = "local:$uri:${entry.lastModified}:${entry.size}"
                val target = autoFile(game)
                if (target.isFile && prefs.getString(key(game), null) == stamp) continue
                val bmp = decodeScaled({ context.contentResolver.openInputStream(Uri.parse(uri)) }) ?: continue
                save(bmp, target)
                prefs.edit { putString(key(game), stamp) }
                added++
                _version.update { it + 1 }
            }
        }
        return added
    }

    /** Image files in a game folder (and its "covers" folders), with "is in a covers folder". */
    private fun listImages(tree: SafDocumentTree): List<Pair<DocEntry, Boolean>> {
        val out = ArrayList<Pair<DocEntry, Boolean>>()
        val stack = ArrayDeque<Triple<String, Int, Boolean>>()
        stack.addLast(Triple(tree.rootUri, 0, false))
        var visited = 0
        while (stack.isNotEmpty() && visited < 400) {
            val (dirUri, depth, inCovers) = stack.removeLast()
            visited++
            for (child in tree.listChildren(dirUri)) {
                if (child.isDirectory) {
                    if (depth < 6 && !child.name.startsWith(".")) stack.addLast(Triple(child.uri, depth + 1, inCovers || child.name.equals("covers", ignoreCase = true)))
                } else if (CoverNames.isImage(child.name) && child.size in 1..(20L shl 20)) {
                    out += child to inCovers
                }
            }
        }
        return out
    }

    /** Step 4: libretro-thumbnails. @return covers downloaded. */
    private fun download(games: List<GameEntity>, retryMisses: Boolean): Int {
        val misses = prefs.getStringSet("misses", emptySet())!!.toMutableSet()
        var got = 0
        for (game in games) {
            if (!settings.coverDownload) break // switched off mid-run
            if (game.coverPath != null || autoFile(game).isFile) continue
            if (!retryMisses && key(game) in misses) continue
            val names = CoverNames.candidates(tableFor(GameSystem.of(game.mapMode)), game.crc32, isCd(game), game.fileName, game.displayTitle, game.headerTitle)
            var found = false
            try {
                for (name in names) {
                    val bmp = fetch(CoverNames.url(name, repoFor(game))) ?: continue
                    save(bmp, autoFile(game))
                    prefs.edit { putString(key(game), "online") }
                    found = true
                    got++
                    _version.update { it + 1 }
                    break
                }
            } catch (e: IOException) {
                break // offline or server trouble: stop quietly, try again next time
            }
            if (found) misses -= key(game) else misses += key(game)
        }
        prefs.edit { putStringSet("misses", misses) }
        return got
    }

    /** @return the picture, or null if there's none under that name. Throws IOException when offline. */
    private fun fetch(address: String): Bitmap? {
        val url = URL(address)
        require(url.protocol == "https" && url.host == "raw.githubusercontent.com") // never anything else
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", "MegaDen") // no device model or Android version
        }
        try {
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { readAtMost(it, MAX_BYTES) } ?: return null
            return decodeScaled({ bytes.inputStream() })
        } finally {
            conn.disconnect()
        }
    }

    private fun save(bmp: Bitmap, target: File) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bmp.recycle()
        target.delete()
        tmp.renameTo(target)
    }

    /** Online and allowed to use data in the background (unmetered, e.g. Wi-Fi). */
    private fun unmeteredOk(): Boolean {
        val caps = caps() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun online(): Boolean = caps() != null

    private fun caps(): NetworkCapabilities? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return null) ?: return null
        return caps.takeIf { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
    }

    companion object {
        private const val MAX_BYTES = 4 * 1024 * 1024
        private const val MAX_PX = 640

        /** Decodes at roughly [MAX_PX] on the long side (covers can be huge camera photos). */
        fun decodeScaled(open: () -> InputStream?, maxPx: Int = MAX_PX): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.getOrNull()

        private fun readAtMost(input: InputStream, max: Int): ByteArray? {
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                buf.write(chunk, 0, n)
                if (buf.size() > max) return null
            }
            return buf.toByteArray()
        }
    }
}
