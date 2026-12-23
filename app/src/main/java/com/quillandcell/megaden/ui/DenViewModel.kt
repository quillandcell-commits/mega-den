package com.quillandcell.megaden.ui

import androidx.core.net.toUri
import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quillandcell.megaden.DenApplication
import com.quillandcell.megaden.billing.StoreState
import com.quillandcell.megaden.cheats.CheatCodes
import com.quillandcell.megaden.cheats.CheatFiles
import com.quillandcell.megaden.data.db.CheatEntity
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.saves.SaveSlot
import com.quillandcell.megaden.emu.EmulatorState
import com.quillandcell.megaden.emu.PauseReason
import com.quillandcell.megaden.input.Controller
import com.quillandcell.megaden.input.ControllerMapping
import com.quillandcell.megaden.input.LayoutPair
import com.quillandcell.megaden.input.PadAction
import com.quillandcell.megaden.input.PortDevices
import com.quillandcell.megaden.input.TouchState
import com.quillandcell.megaden.settings.AppPreferences
import com.quillandcell.megaden.settings.DisplaySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.quillandcell.megaden.rom.RomPatcher

/**
 * Emulator side of the UI (playing a game). Unidirectional data flow: the UI renders
 * [emulatorState] / [message] and calls the intent functions; it never touches native code.
 */
class DenViewModel(private val app: DenApplication) : ViewModel() {
    private val session = app.session

    val emulatorState: StateFlow<EmulatorState> = session.state
    val quickMenuRequests: SharedFlow<Unit> = session.quickMenuRequests
    val controllers: StateFlow<List<Controller>> = app.controllers.controllers
    val swapPlayers: StateFlow<Boolean> = app.controllers.swapPlayers
    fun setSwapPlayers(swap: Boolean) = app.controllers.setSwapPlayers(swap)
    val sessionMessages: SharedFlow<String> = session.messages

    // ------------------------------------------------------------------ console BIOS -------

    private val _biosStatus = MutableStateFlow(readBios())
    /** Optional Master System / Game Gear BIOS files the player added (never bundled). */
    val biosStatus: StateFlow<com.quillandcell.megaden.ui.library.BiosStatus> = _biosStatus.asStateFlow()

    private fun readBios() = com.quillandcell.megaden.ui.library.BiosStatus(
        masterSystem = java.io.File(session.systemDir, com.quillandcell.megaden.emu.EightBitOptions.BIOS_SMS).isFile,
        gameGear = java.io.File(session.systemDir, com.quillandcell.megaden.emu.EightBitOptions.BIOS_GG).isFile,
    )

    private fun biosFile(system: com.quillandcell.megaden.rom.GameSystem) = java.io.File(
        session.systemDir,
        if (system == com.quillandcell.megaden.rom.GameSystem.GAME_GEAR) com.quillandcell.megaden.emu.EightBitOptions.BIOS_GG
        else com.quillandcell.megaden.emu.EightBitOptions.BIOS_SMS,
    )

    /** Copies the player's own BIOS dump into app storage (sizes checked: real BIOS dumps are 1 KB-256 KB). */
    fun addBios(system: com.quillandcell.megaden.rom.GameSystem, uri: Uri) = viewModelScope.launch {
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val bytes = app.contentResolver.openInputStream(uri)?.use { com.quillandcell.megaden.saves.SaveFiles.readAtMost(it, 512 * 1024) }
                    ?: error("Couldn't read that file")
                require(bytes.size in 1024..256 * 1024 && bytes.size % 1024 == 0) { "That doesn't look like a ${system.label} BIOS (wrong size)" }
                val out = biosFile(system)
                val tmp = java.io.File(out.path + ".tmp")
                tmp.writeBytes(bytes)
                check(tmp.renameTo(out)) { "Couldn't save it" }
            }
        }
        _biosStatus.value = readBios()
        _message.value = result.fold({ "${system.label} BIOS added" }, { it.message ?: "Couldn't add the BIOS" })
    }

    fun removeBios(system: com.quillandcell.megaden.rom.GameSystem) = viewModelScope.launch {
        withContext(Dispatchers.IO) { biosFile(system).delete() }
        _biosStatus.value = readBios()
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // ------------------------------------------------------------------ Pro ---------------

    val isPro: StateFlow<Boolean> = app.entitlements.isPro
    val store: StateFlow<StoreState> = app.proStore.state
    val sellsPro: Boolean get() = app.proStore.sellsPro

    fun buyPro(activity: Activity) = app.proStore.purchase(activity)
    fun restorePurchases() = app.proStore.refresh(userInitiated = true)
    fun clearStoreMessage() = app.proStore.clearMessage()

    private val _proSheetOpen = MutableStateFlow(false)
    /** The "Mega Den Pro" sheet. Any locked feature opens it; DenApp draws it on top of everything. */
    val proSheetOpen: StateFlow<Boolean> = _proSheetOpen.asStateFlow()
    fun openPro() { if (sellsPro) _proSheetOpen.value = true }
    fun closePro() { _proSheetOpen.value = false; clearStoreMessage() }

    /** Debug builds only (library ⋮ menu): flips Free/Pro without buying, and says what it did. */
    fun debugCyclePro() { _message.value = cycleDebugPro() }

    /** Debug builds: real → pretend Free → pretend Pro → real. */
    fun cycleDebugPro(): String {
        val next = when (app.entitlements.debugOverrideValue) {
            null -> false
            false -> true
            true -> null
        }
        app.entitlements.setDebugOverride(next)
        return when (next) { null -> "Real purchase state"; false -> "Pretending: Free"; true -> "Pretending: Pro" }
    }

    // ------------------------------------------------------------------ launching ---------

    /**
     * Plays a library game. Its battery save is files/saves/<saveName>.srm.
     * [resume]: true = continue from the auto-save, false = power on, null = follow the setting.
     */
    fun playGame(game: GameEntity, resume: Boolean? = null) {
        viewModelScope.launch {
            app.library.markPlayed(game.id)
            val patch = withContext(Dispatchers.IO) { app.patches.active(game.id) }
            val saveName = RomPatcher.patchedSaveName(game.saveName, patch?.name)
            val isDisc = game.mapMode == com.quillandcell.megaden.rom.MdHeader.CartType.MEGA_CD.name
            session.launch(game.displayTitle, game.id, saveName, resume) {
                if (isDisc) {
                    // Mega CD: linked, not copied; patches don't apply to discs.
                    val tracks = app.library.discTracks(game)
                    app.romImporter.prepareDisc(game.documentUri.toUri(), game.fileName, game.saveName, game.displayTitle, tracks)
                } else {
                    app.romImporter.prepareFromUri(game.documentUri.toUri(), game.fileName, saveName, game.displayTitle, patch)
                }
            }
        }
    }

    /** A file picked on its own: added to the library (so it keeps its save), then played. */
    fun openSingleFile(uri: Uri) {
        viewModelScope.launch {
            runCatching { app.library.addSingleFile(uri) }
                .onSuccess { playGame(it) }
                .onFailure { _message.value = it.message ?: "Couldn't open that file" }
        }
    }

    fun bootTestPattern() {
        viewModelScope.launch {
            session.launch("Den Test Pattern", gameId = null, saveName = null) {
                app.romImporter.prepareFromAsset(TEST_PATTERN_ASSET, saveName = "den_test_pattern", title = "Den Test Pattern")
            }
        }
    }

    fun closeGame() = viewModelScope.launch { session.stop() }

    fun reset() = viewModelScope.launch { session.reset() }

    // ------------------------------------------------------------------ pausing -----------

    fun togglePause() = viewModelScope.launch { session.toggleUserPause() }

    /** App went to the background / came back. Backgrounding always pauses (and saves SRAM). */

    /** The Quick Menu / layout editor pauses the game while it's open. */
    fun setMenuOpen(open: Boolean) = viewModelScope.launch { session.setPauseReason(PauseReason.MENU, open) }

    // ------------------------------------------------------------------ save states -------

    suspend fun saveSlots(): List<SaveSlot> = session.listSaveSlots()
    fun saveState(slot: Int?) = viewModelScope.launch { session.saveState(slot) }
    fun loadState(slot: Int) = viewModelScope.launch { session.loadState(slot) }
    suspend fun deleteState(slot: Int) = session.deleteState(slot)
    fun startFresh() = viewModelScope.launch { session.startFresh() }
    fun dismissResumeNotice() = session.dismissResumeNotice()
    fun useCurrentFrameAsCover() = viewModelScope.launch { session.useCurrentFrameAsCover() }

    // ------------------------------------------------------------------ cheats ------------

    fun cheats(gameId: Long) = app.database.cheats().observeForGame(gameId)

    /** Adds or edits a cheat. Returns an error message if the code isn't valid. */
    /** True while an 8-bit (Master System / Game Gear / SG-1000) game runs: its own cheat formats. */
    private val eightBitRunning get() = (session.state.value as? com.quillandcell.megaden.emu.EmulatorState.Running)?.system?.eightBit == true

    suspend fun saveCheat(gameId: Long, existing: CheatEntity?, description: String, code: String): String? {
        val parsed = CheatCodes.parse(code, eightBitRunning)
        if (parsed is CheatCodes.Result.Invalid) return parsed.message
        val format = (parsed as CheatCodes.Result.Valid).format
        val cheat = existing?.copy(description = description.ifBlank { code.trim() }, code = code.trim(), format = format)
            ?: CheatEntity(gameId = gameId, description = description.ifBlank { code.trim() }, code = code.trim(), format = format)
        app.database.cheats().upsert(cheat)
        session.refreshCheats()
        return null
    }

    /** Adds every usable cheat from a RetroArch .cht or Gens / Kega / Genesis Plus GX .pat file. */
    fun importCheats(gameId: Long, source: Uri) = viewModelScope.launch {
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val bytes = app.contentResolver.openInputStream(source)?.use { com.quillandcell.megaden.saves.SaveFiles.readAtMost(it, 1024 * 1024) }
                    ?: error("Couldn't read that file")
                val eight = eightBitRunning
                val parsed = CheatFiles.parse(bytes, eight)
                for (e in parsed.entries) {
                    val format = (CheatCodes.parse(e.code, eight) as CheatCodes.Result.Valid).format
                    app.database.cheats().upsert(
                        CheatEntity(gameId = gameId, description = e.description.take(80), code = e.code, format = format, enabled = e.enabled),
                    )
                }
                parsed
            }
        }
        result.onSuccess { r ->
            session.refreshCheats()
            session.notify(
                when {
                    r.entries.isEmpty() -> "No cheats this app can use were found in that file"
                    r.skipped > 0 -> "Imported ${r.entries.size} cheats (${r.skipped} skipped: codes for other systems or formats)"
                    else -> "Imported ${r.entries.size} cheat${if (r.entries.size == 1) "" else "s"}"
                },
            )
        }.onFailure { session.notify("Couldn't import: ${it.message}") }
    }

    fun setCheatEnabled(cheat: CheatEntity, enabled: Boolean) = viewModelScope.launch {
        app.database.cheats().upsert(cheat.copy(enabled = enabled))
        session.refreshCheats()
    }

    fun deleteCheat(cheat: CheatEntity) = viewModelScope.launch {
        app.database.cheats().delete(cheat)
        session.refreshCheats()
    }

    // ------------------------------------------------------------------ settings ----------

    fun updateDisplay(change: (DisplaySettings) -> DisplaySettings) = viewModelScope.launch { session.updateDisplay(change) }

    fun updateLayouts(layouts: LayoutPair) = viewModelScope.launch { session.updateLayouts(layouts) }

    fun setPerGameSettings(enabled: Boolean) = viewModelScope.launch { session.setPerGameSettings(enabled) }

    fun updatePrefs(change: (AppPreferences) -> AppPreferences) = viewModelScope.launch { session.updatePrefs(change) }
    fun setPictureOrientation(landscape: Boolean) = session.setPictureOrientation(landscape)

    // First-run "how it works" cards.
    private val _welcomeOpen = MutableStateFlow(!app.globalSettings.welcomeSeen)
    val welcomeOpen: StateFlow<Boolean> = _welcomeOpen.asStateFlow()
    fun showWelcome() { _welcomeOpen.value = true }
    fun closeWelcome() {
        app.globalSettings.welcomeSeen = true
        _welcomeOpen.value = false
    }

    // ------------------------------------------------------------------ touch -------------

    private var touchRewind = false

    /** Every touch update from the on-screen controls. */
    // ---- console set-up (pad type, multitap, region) ----
    fun setPortDevices(devices: PortDevices) = viewModelScope.launch { session.setPortDevices(devices) }
    fun setPointer(x: Int, y: Int, down: Boolean, buttons: Int) = session.setPointer(x, y, down, buttons)
    fun addMouseMotion(dx: Int, dy: Int) = session.addMouseMotion(dx, dy)
    fun setMouseButtons(buttons: Int) = session.setMouseButtons(buttons)
    fun afterDelay(ms: Long, block: () -> Unit) = viewModelScope.launch { kotlinx.coroutines.delay(ms); block() }

    fun setTiltMask(mask: Int) = session.setTiltMask(mask)

    fun onTouch(state: TouchState) {
        session.setTouchMask(state.buttons)
        if (state.rewindHeld != touchRewind) {
            touchRewind = state.rewindHeld
            session.setRewinding(state.rewindHeld)
        }
    }

    fun toggleFastForward() = session.toggleFastForward()

    fun rewindSeconds(): Double = session.rewindSeconds()

    // ------------------------------------------------------------------ controllers -------

    fun mappingFor(controller: Controller): ControllerMapping = app.controllers.mappingFor(controller.descriptor)

    /** Waits for the player to press a button on any controller, then binds it to [action]. */
    fun captureBinding(action: PadAction, onDone: () -> Unit) {
        app.controllers.startCapture { controller, keyCode ->
            val updated = app.controllers.mappingFor(controller.descriptor).bind(action, keyCode)
            app.controllers.setMapping(controller.descriptor, updated)
            onDone()
        }
    }

    fun cancelCapture() = app.controllers.cancelCapture()

    /** Key events that arrive in a dialog window (remapping screen). */
    fun tryCapture(event: android.view.KeyEvent): Boolean = app.controllers.tryCapture(event)

    fun resetMapping(controller: Controller) = app.controllers.resetMapping(controller.descriptor)

    /** Clears both our own message and a failed launch. */
    fun dismissMessage() {
        _message.value = null
        session.clearFailure()
    }

    companion object {
        const val TEST_PATTERN_ASSET = "testrom/den_test_pattern.gen"
    }
}
