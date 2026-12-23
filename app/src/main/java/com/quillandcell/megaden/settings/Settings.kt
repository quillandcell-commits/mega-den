package com.quillandcell.megaden.settings

import android.content.Context
import androidx.core.content.edit
import com.quillandcell.megaden.data.db.GameSettingsDao
import com.quillandcell.megaden.data.db.GameSettingsEntity
import com.quillandcell.megaden.emu.AspectMode
import com.quillandcell.megaden.emu.ShaderMode
import com.quillandcell.megaden.input.LayoutPair
import com.quillandcell.megaden.input.PortDevices
import com.quillandcell.megaden.rom.GameSystem

/**
 * Picture / emulation settings that can be set globally or per game.
 * Per-game values live in the game_settings table; global ones in SharedPreferences.
 */
data class DisplaySettings(
    val aspect: AspectMode = AspectMode.CRT_4_3,
    val integerScale: Boolean = false,
    val shader: ShaderMode = ShaderMode.SHARP_BILINEAR,
    /** Hide the 8-pixel column at the left edge that many games leave blank (scroll masking). */
    val cropOverscan: Boolean = false,
    /** 1 frame of run-ahead: lower input lag, about twice the CPU. Off by default. */
    val runAhead: Boolean = false,
)

/** Global-only preferences (not per game). */
data class AppPreferences(
    val rewindEnabled: Boolean = true,
    /** Speed used by the fast-forward button / R2: 2 or 4. */
    val fastForwardSpeed: Int = 4,
    val haptics: Boolean = true,
    val diagonalAssist: Boolean = true,
    /** Keep showing touch controls even while a controller is connected. */
    val touchWithController: Boolean = false,
    /** Save state slot 0 whenever the game is left or sent to the background. */
    val autoSave: Boolean = true,
    /** Start games from that auto-save instead of from power-on. */
    val autoResume: Boolean = false,
    /** (Kept for settings compatibility with the Den family; Mega Den has no shoulder buttons.) */
    val toggleShoulders: Boolean = false,
    /** Pad buttons (PadBits) that auto-fire while held, from touch or a controller. */
    val turboButtons: Int = 0,
    /** The console's own audio low-pass filter: softer, like the real hardware. Off = crisper. */
    val consoleSoundFilter: Boolean = true,
    /** Widescreen hack: extra 16-pixel columns each side (0 = off). Experimental: some games glitch. */
    val widescreenTiles: Int = 0,
    /** Tilt the phone to press the D-pad (touch controls only). */
    val tiltDpad: Boolean = false,
    /** Colour style of the touch controls (TouchTheme name). */
    val touchTheme: String = "LAVENDER",
    val pictureLandscape: PicturePlacement = PicturePlacement.LANDSCAPE_DEFAULT,
    val picturePortrait: PicturePlacement = PicturePlacement.PORTRAIT_DEFAULT,
    /** Game volume, 0-100 %. */
    val volume: Int = 100,
    /** Extra audio buffering for Bluetooth headphones (a little more delay, no crackle). */
    val bluetoothAudio: Boolean = false,
    /** Game Gear: LCD ghosting (the slow screen's faint trail; some games use it for see-through effects). */
    val lcdGhosting: Boolean = false,
    /** Boot 8-bit games through the console BIOS the player added (Master System / Game Gear), if any. */
    val useBios: Boolean = true,
) {
    fun picture(landscape: Boolean): PicturePlacement = if (landscape) pictureLandscape else picturePortrait
    fun withPicture(landscape: Boolean, p: PicturePlacement): AppPreferences =
        if (landscape) copy(pictureLandscape = p) else copy(picturePortrait = p)
}

/** Everything the emulator screen needs for one game, already resolved. */
data class GameSettings(
    val display: DisplaySettings,
    val layouts: LayoutPair,
    /** True if this game has its own settings (otherwise it follows the global defaults). */
    val perGame: Boolean,
)

/** SharedPreferences-backed global settings. */
class GlobalSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Mega Drive / Mega CD picture settings (the 8-bit systems have their own: [displayFor]). */
    var display: DisplaySettings
        get() = displayFor(GameSystem.MEGA_DRIVE)
        set(v) = setDisplayFor(GameSystem.MEGA_DRIVE, v)

    /** Picture settings per system family (Mega Drive, Master System + SG-1000, Game Gear). */
    fun displayFor(system: GameSystem): DisplaySettings {
        val k = system.settingsKey
        return DisplaySettings(
            aspect = enumOf(prefs.getString("aspect$k", null), AspectMode.CRT_4_3),
            integerScale = prefs.getBoolean("integer_scale$k", false),
            shader = enumOf(prefs.getString("shader$k", null), if (system == GameSystem.GAME_GEAR) ShaderMode.PIXEL else ShaderMode.SHARP_BILINEAR),
            cropOverscan = prefs.getBoolean("crop_overscan$k", false),
            runAhead = prefs.getBoolean("run_ahead$k", false),
        )
    }

    fun setDisplayFor(system: GameSystem, v: DisplaySettings) {
        val k = system.settingsKey
        prefs.edit {
            putString("aspect$k", v.aspect.name)
            putBoolean("integer_scale$k", v.integerScale)
            putString("shader$k", v.shader.name)
            putBoolean("crop_overscan$k", v.cropOverscan)
            putBoolean("run_ahead$k", v.runAhead)
        }
    }

    var app: AppPreferences
        get() = AppPreferences(
            rewindEnabled = prefs.getBoolean("rewind", true),
            fastForwardSpeed = prefs.getInt("ff_speed", 4).let { if (it == 2) 2 else 4 },
            haptics = prefs.getBoolean("haptics", true),
            diagonalAssist = prefs.getBoolean("diagonal_assist", true),
            touchWithController = prefs.getBoolean("touch_with_controller", false),
            autoSave = prefs.getBoolean("auto_save", true),
            autoResume = prefs.getBoolean("auto_resume", false),
            toggleShoulders = prefs.getBoolean("toggle_shoulders", false),
            turboButtons = prefs.getInt("turbo_buttons", 0),
            touchTheme = prefs.getString("touch_theme", null) ?: "LAVENDER",
            pictureLandscape = PicturePlacement.decode(prefs.getString("picture_landscape", null), PicturePlacement.LANDSCAPE_DEFAULT),
            picturePortrait = PicturePlacement.decode(prefs.getString("picture_portrait", null), PicturePlacement.PORTRAIT_DEFAULT),
            volume = prefs.getInt("volume", 100).coerceIn(0, 100),
            bluetoothAudio = prefs.getBoolean("bluetooth_audio", false),
            consoleSoundFilter = prefs.getBoolean("console_sound_filter", true),
            widescreenTiles = prefs.getInt("widescreen_tiles", 0).coerceIn(0, 12),
            tiltDpad = prefs.getBoolean("tilt_dpad", false),
            lcdGhosting = prefs.getBoolean("lcd_ghosting", false),
            useBios = prefs.getBoolean("use_bios", true),
        )
        set(v) = prefs.edit {
            putBoolean("rewind", v.rewindEnabled)
            putInt("ff_speed", v.fastForwardSpeed)
            putBoolean("haptics", v.haptics)
            putBoolean("diagonal_assist", v.diagonalAssist)
            putBoolean("touch_with_controller", v.touchWithController)
            putBoolean("auto_save", v.autoSave)
            putBoolean("auto_resume", v.autoResume)
            putBoolean("toggle_shoulders", v.toggleShoulders)
            putInt("turbo_buttons", v.turboButtons)
            putString("touch_theme", v.touchTheme)
            putString("picture_landscape", v.pictureLandscape.encode())
            putString("picture_portrait", v.picturePortrait.encode())
            putInt("volume", v.volume)
            putBoolean("bluetooth_audio", v.bluetoothAudio)
            putBoolean("console_sound_filter", v.consoleSoundFilter)
            putInt("widescreen_tiles", v.widescreenTiles)
            putBoolean("tilt_dpad", v.tiltDpad)
            putBoolean("lcd_ghosting", v.lcdGhosting)
            putBoolean("use_bios", v.useBios)
        }

    /** Library: "GRID" (cover tiles) or "LIST". */
    var libraryView: String
        get() = prefs.getString("library_view", "GRID") ?: "GRID"
        set(v) = prefs.edit { putString("library_view", v) }

    /** Library sort order (LibrarySort name). */
    var librarySort: String
        get() = prefs.getString("library_sort", "TITLE") ?: "TITLE"
        set(v) = prefs.edit { putString("library_sort", v) }

    /** Download cover art from libretro-thumbnails (only game names are sent). On by default. */
    var coverDownload: Boolean
        get() = prefs.getBoolean("cover_download", true)
        set(v) = prefs.edit { putBoolean("cover_download", v) }

    /** The one-time "Download cover art for your games?" question was answered. */
    var coverPromptAnswered: Boolean
        get() = prefs.getBoolean("cover_prompt_answered", false)
        set(v) = prefs.edit { putBoolean("cover_prompt_answered", v) }

    /** The first-run "how it works" cards have been seen (or skipped). */
    var welcomeSeen: Boolean
        get() = prefs.getBoolean("welcome_seen", false)
        set(v) = prefs.edit { putBoolean("welcome_seen", v) }

    /** Den family: files for sister apps found by the last full scan ("pkg=n;..."). */
    var familyFound: String
        get() = prefs.getString("family_found", "") ?: ""
        set(v) = prefs.edit { putString("family_found", v) }

    /** Den family: "found games for X" notes the player closed. */
    var familyDismissed: Set<String>
        get() = prefs.getStringSet("family_dismissed", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit { putStringSet("family_dismissed", v) }

    var layouts: LayoutPair
        get() = layoutsFor(GameSystem.MEGA_DRIVE)
        set(v) = setLayoutsFor(GameSystem.MEGA_DRIVE, v)

    /** Touch layouts per system family: the 8-bit pads have 2 buttons, so their own positions. */
    fun layoutsFor(system: GameSystem): LayoutPair = LayoutPair.decode(prefs.getString("touch_layout${system.settingsKey}", null))
    fun setLayoutsFor(system: GameSystem, v: LayoutPair) = prefs.edit { putString("touch_layout${system.settingsKey}", v.encode()) }

    /** Library: which system's games are shown (GameSystem name), or "ALL". */
    var librarySystem: String
        get() = prefs.getString("library_system", "ALL") ?: "ALL"
        set(v) = prefs.edit { putString("library_system", v) }

    /** Per-controller button mappings, keyed by InputDevice.descriptor. */
    fun controllerMapping(descriptor: String): String? = prefs.getString("pad_$descriptor", null)
    fun setControllerMapping(descriptor: String, encoded: String?) =
        prefs.edit { if (encoded == null) remove("pad_$descriptor") else putString("pad_$descriptor", encoded) }

    /** Folder (SAF tree URI) that battery saves are mirrored to, or null. */
    var syncFolder: String?
        get() = prefs.getString("sync_folder", null)
        set(v) = prefs.edit { if (v == null) remove("sync_folder") else putString("sync_folder", v) }

    /** Pad type, multitap and console region for one game (keyed by its save name). */
    fun portDevices(saveName: String): PortDevices = PortDevices.decode(prefs.getString("ports_$saveName", null))
    fun setPortDevices(saveName: String, devices: PortDevices) =
        prefs.edit { if (devices == PortDevices.DEFAULT) remove("ports_$saveName") else putString("ports_$saveName", devices.encode()) }

    private inline fun <reified T : Enum<T>> enumOf(name: String?, default: T): T =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
}

/** Resolves and stores settings: per-game override when present, otherwise global. */
class SettingsRepository(val global: GlobalSettings, private val gameSettings: GameSettingsDao) {

    suspend fun forGame(gameId: Long?, system: GameSystem = GameSystem.MEGA_DRIVE): GameSettings {
        val global = global.displayFor(system)
        val globalLayouts = this.global.layoutsFor(system)
        val row = gameId?.let { gameSettings.get(it) }
        if (row == null) return GameSettings(global, globalLayouts, perGame = false)
        return GameSettings(
            display = DisplaySettings(
                aspect = row.aspectMode?.let { n -> AspectMode.entries.firstOrNull { it.name == n } } ?: global.aspect,
                integerScale = row.integerScale ?: global.integerScale,
                shader = row.shader?.let { n -> ShaderMode.entries.firstOrNull { it.name == n } } ?: global.shader,
                cropOverscan = row.cropOverscan ?: global.cropOverscan,
                runAhead = row.runAhead ?: global.runAhead,
            ),
            layouts = row.controllerLayout?.let { LayoutPair.decode(it) } ?: globalLayouts,
            perGame = true,
        )
    }

    /** Saves to the game's own settings if it has them, otherwise to its system's defaults. */
    suspend fun save(gameId: Long?, settings: GameSettings, system: GameSystem = GameSystem.MEGA_DRIVE) {
        if (gameId != null && settings.perGame) {
            gameSettings.upsert(settings.toEntity(gameId))
        } else {
            global.setDisplayFor(system, settings.display)
            global.setLayoutsFor(system, settings.layouts)
        }
    }

    /** Turns "custom settings for this game" on (copying the current values) or off. */
    suspend fun setPerGame(gameId: Long, enabled: Boolean, current: GameSettings, system: GameSystem = GameSystem.MEGA_DRIVE): GameSettings =
        if (enabled) {
            val s = current.copy(perGame = true)
            gameSettings.upsert(s.toEntity(gameId))
            s
        } else {
            gameSettings.delete(gameId)
            GameSettings(global.displayFor(system), global.layoutsFor(system), perGame = false)
        }

    private fun GameSettings.toEntity(gameId: Long) = GameSettingsEntity(
        gameId = gameId,
        aspectMode = display.aspect.name,
        integerScale = display.integerScale,
        shader = display.shader.name,
        controllerLayout = layouts.encode(),
        cropOverscan = display.cropOverscan,
        runAhead = display.runAhead,
    )
}
