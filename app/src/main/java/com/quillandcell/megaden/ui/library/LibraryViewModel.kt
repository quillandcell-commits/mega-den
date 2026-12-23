package com.quillandcell.megaden.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quillandcell.megaden.DenApplication
import com.quillandcell.megaden.data.db.FolderWithCount
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.data.db.RomFolderEntity
import com.quillandcell.megaden.data.library.ScanStatus
import com.quillandcell.megaden.settings.ProFeature
import com.quillandcell.megaden.rom.GameSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.quillandcell.megaden.BuildConfig
import com.quillandcell.megaden.family.DenApp
import com.quillandcell.megaden.family.DenFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryFilter { ALL, FAVORITES }

/** Library sort orders (remembered). */
enum class LibrarySort(val label: String) {
    TITLE("A–Z"),
    RECENTLY_PLAYED("Recently played"),
    MOST_PLAYED("Most played"),
    RECENTLY_ADDED("Recently added");

    fun apply(games: List<GameEntity>): List<GameEntity> = when (this) {
        TITLE -> games.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
        RECENTLY_PLAYED -> games.sortedWith(compareByDescending<GameEntity> { it.lastPlayedAt ?: Long.MIN_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
        MOST_PLAYED -> games.sortedWith(compareByDescending<GameEntity> { it.playTimeSeconds }.thenByDescending { it.lastPlayedAt ?: Long.MIN_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
        RECENTLY_ADDED -> games.sortedWith(compareByDescending<GameEntity> { it.addedAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayTitle })
    }
}

/** Grid of cover tiles, or a list with small covers (remembered). */
enum class LibraryView { GRID, LIST }

data class LibraryUiState(
    val loading: Boolean = true,
    val games: List<GameEntity> = emptyList(),
    /** Every game, ignoring the library's search and Favorites filter (home screen pickers). */
    val allGames: List<GameEntity> = emptyList(),
    val recent: List<GameEntity> = emptyList(),
    val totalGames: Int = 0,
    val folders: List<FolderWithCount> = emptyList(),
    val query: String = "",
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.TITLE,
    val view: LibraryView = LibraryView.GRID,
    val scan: ScanStatus = ScanStatus(),
    /** The system tab shown (null = every system). */
    val system: GameSystem? = null,
    /** Systems that have games, with how many, in library order (the tabs). */
    val systems: List<Pair<GameSystem, Int>> = emptyList(),
) {
    val hasFolders get() = folders.isNotEmpty()
    /** Games for more than one console: show the system tabs and badges. */
    val multiSystem get() = systems.size > 1
    /** The "Continue playing" row: only on the plain A–Z view (other sorts already put those first). */
    val showRecent get() = recent.isNotEmpty() && query.isBlank() && filter == LibraryFilter.ALL && sort == LibrarySort.TITLE
}

/** Unidirectional data flow for the library: one immutable [state], intent functions below. */
class LibraryViewModel(private val app: DenApplication) : ViewModel() {
    private val library = app.library

    // ---- Den family: "we found games for a sister app" notes on the home screen ----
    private val _familyFinds = MutableStateFlow(visibleFinds())
    /** Sister apps with games waiting in the player's folders, most games first. */
    val familyFinds: StateFlow<List<Pair<DenApp, Int>>> = _familyFinds.asStateFlow()

    init {
        viewModelScope.launch {
            library.scanStatus.collect { status ->
                val found = status.otherConsoles ?: return@collect // only complete scans count
                app.globalSettings.familyFound = DenFamily.encodeCounts(found)
                _familyFinds.value = visibleFinds()
            }
        }
    }

    fun dismissFamilyFind(app: DenApp) {
        this.app.globalSettings.familyDismissed = this.app.globalSettings.familyDismissed + app.packageName
        _familyFinds.value = visibleFinds()
    }

    private fun visibleFinds(): List<Pair<DenApp, Int>> {
        val settings = app.globalSettings
        return DenFamily.decodeCounts(settings.familyFound)
            .filterKeys { it !in settings.familyDismissed }
            .mapNotNull { (pkg, count) ->
                DenFamily.byPackage(pkg)?.takeIf { it.listed || BuildConfig.DEBUG }?.let { it to count }
            }
            .sortedByDescending { it.second }
    }
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(LibraryFilter.ALL)
    private val sort = MutableStateFlow(runCatching { LibrarySort.valueOf(app.globalSettings.librarySort) }.getOrDefault(LibrarySort.TITLE))
    private val view = MutableStateFlow(runCatching { LibraryView.valueOf(app.globalSettings.libraryView) }.getOrDefault(LibraryView.GRID))

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val systemFilter = MutableStateFlow(GameSystem.entries.firstOrNull { it.name == app.globalSettings.librarySystem })

    private data class Controls(val query: String, val filter: LibraryFilter, val sort: LibrarySort, val view: LibraryView, val system: GameSystem?)
    private val searchAndFilter = combine(query, filter, sort, view, systemFilter) { q, f, so, v, sys -> Controls(q, f, so, v, sys) }

    val state: StateFlow<LibraryUiState> = combine(
        library.games, library.recent, library.folders, library.scanStatus, searchAndFilter,
    ) { games, recent, folders, scan, (q, f, so, v, sys0) ->
        val needle = q.trim()
        val counts = games.groupingBy { GameSystem.of(it.mapMode) }.eachCount()
        val systems = GameSystem.LIBRARY_ORDER.mapNotNull { s -> counts[s]?.let { s to it } }
        // A remembered tab whose games are all gone falls back to every system.
        val sys = sys0?.takeIf { counts.containsKey(it) && systems.size > 1 }
        val shown = so.apply(games)
            .filter { sys == null || GameSystem.of(it.mapMode) == sys }
            .filter { f == LibraryFilter.ALL || it.isFavorite }
            .filter {
                needle.isEmpty() ||
                    it.displayTitle.contains(needle, ignoreCase = true) ||
                    it.fileName.contains(needle, ignoreCase = true) ||
                    (it.headerTitle?.contains(needle, ignoreCase = true) ?: false)
            }
        LibraryUiState(
            loading = false, games = shown, allGames = games,
            recent = if (sys == null) recent else recent.filter { GameSystem.of(it.mapMode) == sys },
            totalGames = games.size,
            folders = folders, query = q, filter = f, sort = so, view = v, scan = scan,
            system = sys, systems = systems,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun setQuery(text: String) { query.value = text }
    fun setFilter(f: LibraryFilter) { filter.value = f }
    fun setSort(s: LibrarySort) { sort.value = s; app.globalSettings.librarySort = s.name }
    fun setView(v: LibraryView) { view.value = v; app.globalSettings.libraryView = v.name }
    /** Library tab: one console's games, or null for all of them (remembered). */
    fun setSystem(s: GameSystem?) { systemFilter.value = s; app.globalSettings.librarySystem = s?.name ?: "ALL" }

    fun addFolder(treeUri: Uri) = viewModelScope.launch {
        runCatching { library.addFolder(treeUri) }
            .onFailure { _message.value = "Couldn't add that folder: ${it.message}" }
    }

    fun removeFolder(folder: RomFolderEntity) = viewModelScope.launch { library.removeFolder(folder) }

    fun rescan() = library.rescanAll()

    fun toggleFavorite(game: GameEntity) = viewModelScope.launch { library.setFavorite(game.id, !game.isFavorite) }

    // ---- battery saves & covers (details sheet / menu) ----

    fun hasBatterySave(game: GameEntity) = app.saveFiles.hasSrm(app.saveNameFor(game))

    suspend fun hasAutoSave(game: GameEntity) = app.saveStates.hasAutoSave(app.saveNameFor(game))

    /** The auto-save's thumbnail: the picture of where the player left off (home screen). */
    suspend fun resumePicture(game: GameEntity): java.io.File? =
        withContext(Dispatchers.IO) { app.saveStates.autoThumbnail(app.saveNameFor(game)) }

    // ---- patches (fan translations / ROM hacks) ----

    fun patchName(game: GameEntity): String? = app.patches.active(game.id)?.name

    fun setPatch(game: GameEntity, source: Uri) = viewModelScope.launch {
        runCatching { app.patches.set(game.id, source) }
            .onSuccess { _message.value = "Patch added: ${game.displayTitle} now plays with ${it.name} (with its own saves)" }
            .onFailure { _message.value = "Couldn't add the patch: ${it.message}" }
        patchVersion.value++
    }

    fun removePatch(game: GameEntity) {
        app.patches.remove(game.id)
        _message.value = "Patch removed: ${game.displayTitle} plays the original again"
        patchVersion.value++
    }

    /** Bumped when a patch changes, so the details sheet re-reads it. */
    val patchVersion = MutableStateFlow(0)

    val canExportSaves: Boolean get() = app.entitlements.has(ProFeature.SAVE_EXPORT)

    fun exportSrm(game: GameEntity, target: Uri) = viewModelScope.launch {
        val name = app.saveNameFor(game)
        runCatching { app.saveFiles.exportSrm(name, target) }
            .onSuccess { _message.value = "Exported $name.srm" }
            .onFailure { _message.value = "Export failed: ${it.message}" }
    }

    fun importSrm(game: GameEntity, source: Uri) = viewModelScope.launch {
        val name = app.saveNameFor(game)
        if (app.session.isRunning(name)) {
            _message.value = "Quit ${game.displayTitle} first, then import its save"
            return@launch
        }
        runCatching { app.saveFiles.importSrm(name, source) }
            .onSuccess { _message.value = "Battery save imported (the old one was kept as .srm.bak)" }
            .onFailure { _message.value = "Import failed: ${it.message}" }
    }

    fun backupAllSaves(target: Uri) = viewModelScope.launch {
        runCatching { app.saveFiles.backupAll(target) }
            .onSuccess { n -> _message.value = "Backed up $n battery save${if (n == 1) "" else "s"}" }
            .onFailure { _message.value = "Backup failed: ${it.message}" }
    }

    // ---- save-sync folder ----

    private val _syncFolder = MutableStateFlow<String?>(null)
    /** Name of the sync folder, or null when saves aren't synced. */
    val syncFolder: StateFlow<String?> = _syncFolder.asStateFlow()

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { _syncFolder.value = app.saveSync.folderName() }
    }

    fun setSyncFolder(tree: Uri) = viewModelScope.launch {
        runCatching { app.saveSync.setFolder(tree) }
            .onSuccess { r ->
                _syncFolder.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.saveSync.folderName() }
                _message.value = "Syncing saves with ${_syncFolder.value ?: "that folder"}: ${summary(r)}"
            }
            .onFailure { _message.value = "Couldn't use that folder: ${it.message}" }
    }

    fun syncNow() = viewModelScope.launch {
        runCatching { app.saveSync.syncAll() }
            .onSuccess { _message.value = "Saves synced: ${summary(it)}" }
            .onFailure { _message.value = "Sync failed: ${it.message}" }
    }

    fun stopSync() {
        app.saveSync.clearFolder()
        _syncFolder.value = null
        _message.value = "Saves are no longer synced (nothing was deleted)"
    }

    private fun summary(r: com.quillandcell.megaden.saves.SaveSync.Result) = when {
        r.pulled == 0 && r.pushed == 0 -> "everything was already up to date"
        else -> "${r.pushed} copied to the folder, ${r.pulled} newer one${if (r.pulled == 1) "" else "s"} taken from it"
    }

    /** "Reset cover": forget the picture the player chose; the automatic one (or a tile) comes back. */
    fun clearCover(game: GameEntity) = viewModelScope.launch { app.saveFiles.clearCover(game.id, game.coverPath) }

    /** "Set cover…": one of the player's own photos or files becomes this game's cover. */
    fun setCustomCover(game: GameEntity, picture: Uri) = viewModelScope.launch {
        val bmp = withContext(Dispatchers.IO) {
            com.quillandcell.megaden.covers.CoverArt.decodeScaled({ app.contentResolver.openInputStream(picture) }, 900)
        }
        if (bmp == null) { _message.value = "That picture couldn't be opened"; return@launch }
        runCatching { app.saveFiles.setCover(game.id, game.saveName, bmp) }
            .onSuccess { _message.value = "Cover set for ${game.displayTitle}" }
            .onFailure { _message.value = "Couldn't set the cover: ${it.message}" }
    }

    // ---- cover art ----
    val coverDownload = app.covers.downloadEnabled
    val coverPromptNeeded = app.covers.promptNeeded
    val coversWorking = app.covers.working
    val coverMessage = app.covers.message
    fun refreshCovers() = app.covers.refresh(userRequested = true)
    fun clearCoverCache() { app.covers.clearCache() }
    fun setCoverDownload(on: Boolean) = app.covers.setDownloadEnabled(on)
    fun answerCoverPrompt(download: Boolean) = app.covers.answerPrompt(download)
    fun dismissCoverMessage() = app.covers.dismissMessage()

    fun consumeScanSummary() = library.clearScanSummary()
    fun dismissMessage() { _message.value = null }
}
