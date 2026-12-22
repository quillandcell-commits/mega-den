package com.quillandcell.megaden

import android.app.Application
import com.quillandcell.megaden.billing.ProStore
import com.quillandcell.megaden.billing.ProStoreFactory
import com.quillandcell.megaden.covers.CoverArt
import com.quillandcell.megaden.data.db.DenDatabase
import com.quillandcell.megaden.data.library.LibraryRepository
import com.quillandcell.megaden.emu.EmulatorSession
import com.quillandcell.megaden.input.ControllerManager
import com.quillandcell.megaden.data.db.GameEntity
import com.quillandcell.megaden.rom.PatchStore
import com.quillandcell.megaden.rom.RomPatcher
import com.quillandcell.megaden.rom.RomImporter
import com.quillandcell.megaden.saves.SaveFiles
import com.quillandcell.megaden.saves.SaveSync
import com.quillandcell.megaden.saves.SaveStateStore
import com.quillandcell.megaden.settings.Entitlements
import com.quillandcell.megaden.settings.GlobalSettings
import com.quillandcell.megaden.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Tiny manual dependency container: no DI framework needed at this size. */
class DenApplication : Application() {
    /** Lives as long as the process: library scans and saves must not die with a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: DenDatabase by lazy { DenDatabase.create(this) }
    val library: LibraryRepository by lazy { LibraryRepository(this, database, appScope) }
    val romImporter: RomImporter by lazy { RomImporter(this) }
    val patches: PatchStore by lazy { PatchStore(this) }

    /** The save name a library game plays under: its own, or a separate one while it's patched. */
    fun saveNameFor(game: GameEntity): String =
        RomPatcher.patchedSaveName(game.saveName, patches.active(game.id)?.name)
    val globalSettings: GlobalSettings by lazy { GlobalSettings(this) }
    val settings: SettingsRepository by lazy { SettingsRepository(globalSettings, database.gameSettings()) }
    /** Free vs Pro. The paid edition is always Pro; the freemium one asks Google Play. */
    val entitlements: Entitlements by lazy { Entitlements(this, BuildConfig.PAID_UPFRONT, allowDebugOverride = BuildConfig.DEBUG) }
    val proStore: ProStore by lazy { ProStoreFactory.create(this, entitlements) }
    /** Library covers: the player's own pictures, optional box-art downloads (the app's only network use). */
    val covers: CoverArt by lazy { CoverArt(this, database, globalSettings, appScope) }
    val controllers: ControllerManager by lazy { ControllerManager(this, globalSettings) }
    val saveStates: SaveStateStore by lazy { SaveStateStore(this) }
    val saveFiles: SaveFiles by lazy { SaveFiles(this, database.games()) }
    val saveSync: SaveSync by lazy { SaveSync(this, globalSettings) { saveFiles.saveDir } }
    val session: EmulatorSession by lazy {
        EmulatorSession(this, settings, entitlements, saveStates, saveFiles, database.cheats(), saveSync) { gameId, seconds ->
            library.addPlayTime(gameId, seconds)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // No game can be running in a fresh process: drop any leftover temporary ROM copy
        // (off the main thread; RomImporter serialises it with a launch's own copy).
        appScope.launch(Dispatchers.IO) { romImporter.clearRunDir() }
        // Pick up games added, renamed or deleted while the app was closed (fast: unchanged
        // files aren't re-read).
        library.rescanAll()
        // Covers for new games once each scan finishes (local pictures; downloads only on Wi-Fi).
        appScope.launch {
            library.scanStatus.map { it.running }.distinctUntilChanged().collect { running ->
                if (!running) covers.refresh(userRequested = false)
            }
        }
        // Restore a Pro purchase (or notice a refund) and follow changes in a running game.
        proStore.start()
        appScope.launch { entitlements.isPro.drop(1).collect { session.onEntitlementsChanged() } }
    }
}
