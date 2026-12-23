package com.quillandcell.megaden.ui.emulator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.quillandcell.megaden.emu.AspectMode
import com.quillandcell.megaden.rom.GameSystem
import com.quillandcell.megaden.emu.EmulatorState
import com.quillandcell.megaden.emu.ShaderMode
import com.quillandcell.megaden.input.Controller
import com.quillandcell.megaden.input.PadBits
import com.quillandcell.megaden.input.ConsoleRegion
import com.quillandcell.megaden.input.Multitap
import com.quillandcell.megaden.input.PadType
import com.quillandcell.megaden.settings.PicturePlacement
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Things the Quick Menu can ask for. */
class QuickMenuActions(
    val onResume: () -> Unit,
    val onReset: () -> Unit,
    val onQuit: () -> Unit,
    val onEditLayout: () -> Unit,
    val onControllerSetup: () -> Unit,
    val onSaveStates: () -> Unit,
    val onCheats: () -> Unit,
    val onUseFrameAsCover: () -> Unit,
    /** A locked Pro feature was tapped: show what Pro includes. */
    val onUpgrade: () -> Unit,
)

/**
 * Quick Menu (corner ☰ button, Back, or Home / L3+R3 / Mode(Select)+Start on a controller).
 * The game is paused while it's open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickMenu(
    state: EmulatorState.Running,
    controllers: List<Controller>,
    vm: com.quillandcell.megaden.ui.DenViewModel,
    actions: QuickMenuActions,
    /** Which way the phone is held: picture size/position are kept separately for each. */
    landscape: Boolean,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val d = state.display
    val p = state.prefs

    ModalBottomSheet(onDismissRequest = actions.onResume, sheetState = sheetState) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(state.title, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = actions.onResume) { Text("Resume") }
                FilledTonalButton(onClick = actions.onReset) { Text("Reset") }
                OutlinedButton(onClick = actions.onQuit) { Text("Quit game") }
            }

            // ------------------------------------------------------------ saves & cheats
            if (state.saveName != null) {
                Section("Saves")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = actions.onSaveStates) { Text("Save states") }
                    if (state.gameId != null) {
                        FilledTonalButton(onClick = if (state.canUseCheats) actions.onCheats else actions.onUpgrade) {
                            Text(if (state.canUseCheats) "Cheats" else "Cheats (Pro)")
                        }
                    }
                }
                if (state.gameId != null) {
                    OutlinedButton(onClick = actions.onUseFrameAsCover) { Text("Use this picture as the game's cover") }
                }
                SettingSwitch(
                    "Auto-save when leaving",
                    "Keeps your exact spot (auto-save slot) whenever you quit or switch apps",
                    p.autoSave,
                ) { on -> vm.updatePrefs { it.copy(autoSave = on) } }
                SettingSwitch(
                    "Auto-resume",
                    "Start games from the auto-save instead of the title screen",
                    p.autoResume,
                ) { on -> vm.updatePrefs { it.copy(autoResume = on) } }
            }

            // ------------------------------------------------------------ play
            Section("Play")
            if (!state.canFastForward || !state.canRewind) {
                OutlinedButton(onClick = actions.onUpgrade) { Text("Rewind & fast-forward (Pro)") }
            }
            if (state.canFastForward) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fast-forward speed", modifier = Modifier.weight(1f))
                    listOf(2, 4).forEach { speed ->
                        FilterChip(
                            selected = p.fastForwardSpeed == speed,
                            onClick = { vm.updatePrefs { it.copy(fastForwardSpeed = speed) } },
                            label = { Text("${speed}x") },
                        )
                    }
                }
            }
            if (state.canRewind) {
                SettingSwitch(
                    "Rewind",
                    "Hold ⏪ (or L2) to go back in time. Your in-game saves are never rewound.",
                    p.rewindEnabled,
                ) { on -> vm.updatePrefs { it.copy(rewindEnabled = on) } }
            }

            // ------------------------------------------------------------ picture
            Section("Picture")
            ShaderMode.entries.forEach { mode ->
                val locked = mode in setOf(ShaderMode.CRT_SCANLINES, ShaderMode.LCD_GRID) && !state.canUseShaderPack
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(
                            selected = d.shader == mode,
                            onClick = { if (locked) actions.onUpgrade() else vm.updateDisplay { it.copy(shader = mode) } },
                        )
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = d.shader == mode, onClick = null, enabled = !locked)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(mode.label + if (locked) "  (Pro)" else "", style = MaterialTheme.typography.bodyLarge)
                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AspectMode.entries.forEach { mode ->
                    FilterChip(selected = d.aspect == mode, onClick = { vm.updateDisplay { it.copy(aspect = mode) } }, label = { Text(aspectLabel(mode, state.system)) })
                }
            }
            if (state.system == GameSystem.GAME_GEAR) {
                Text(
                    "The Game Gear shows 160 x 144 pixels. Handheld screen keeps the shape of its LCD (pixels a little wider than tall); " +
                        "Square pixels is the sharpest. Try LCD grid with Integer scaling for the real handheld look.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SettingSwitch(
                    "LCD ghosting",
                    "Leaves a faint trail like the Game Gear's slow screen. Some games use it for see-through effects.",
                    p.lcdGhosting,
                ) { on -> vm.updatePrefs { it.copy(lcdGhosting = on) } }
            }
            if (d.aspect == AspectMode.STRETCH) {
                Text(
                    "Fills the whole screen in landscape. Pixels get stretched, so circles look a little wide.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingSwitch(
                "Integer scaling",
                if (d.aspect == AspectMode.STRETCH) "Not used with Stretch to fill" else "Every console pixel the same size (may leave black borders)",
                d.integerScale,
            ) { on ->
                vm.updateDisplay { it.copy(integerScale = on) }
            }
            val placement = p.picture(landscape)
            val where = if (landscape) "landscape" else "portrait"
            Text("Picture size ($where): ${placement.sizePercent}%", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = placement.sizePercent.toFloat(),
                onValueChange = { v ->
                    val size = (v / 5f).roundToInt() * 5
                    vm.updatePrefs { it.withPicture(landscape, it.picture(landscape).copy(sizePercent = size.coerceIn(50, 100))) }
                },
                valueRange = 50f..100f,
                steps = 9,
            )
            Text("Picture position ($where)", style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Top", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = placement.position,
                    onValueChange = { v -> vm.updatePrefs { it.withPicture(landscape, it.picture(landscape).copy(position = v)) } },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text("Bottom", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Moves the picture up or down when it doesn't fill the screen. Handy with clip-on controllers and foldables.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val defaults = if (landscape) PicturePlacement.LANDSCAPE_DEFAULT else PicturePlacement.PORTRAIT_DEFAULT
            if (placement != defaults) {
                TextButton(onClick = { vm.updatePrefs { it.withPicture(landscape, defaults) } }) { Text("Reset size and position") }
            }
            if (state.system != GameSystem.GAME_GEAR && state.system != GameSystem.SG_1000) {
                SettingSwitch("Hide left border", "Many games blank an 8-pixel strip at the left edge; this crops it", d.cropOverscan) { on ->
                    vm.updateDisplay { it.copy(cropOverscan = on) }
                }
            }

            // ------------------------------------------------------------ sound
            Section("Sound")
            Text("Game volume: ${p.volume}%", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = p.volume.toFloat(),
                onValueChange = { v -> vm.updatePrefs { it.copy(volume = v.roundToInt().coerceIn(0, 100)) } },
                valueRange = 0f..100f,
            )
            SettingSwitch(
                "Bluetooth headphones",
                "Buffers a little more sound so wireless audio doesn't crackle or skip. Adds a few hundredths of a second of delay.",
                p.bluetoothAudio,
            ) { on -> vm.updatePrefs { it.copy(bluetoothAudio = on) } }

            // ------------------------------------------------------------ controls
            Section("Controls")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = actions.onEditLayout) { Text("Edit touch layout") }
                FilledTonalButton(onClick = actions.onControllerSetup) { Text("Controller buttons") }
            }
            SettingSwitch(
                "Touch controls with a controller",
                if (controllers.isEmpty()) "No controller connected" else "Connected: ${controllers.joinToString { it.name }}",
                p.touchWithController,
            ) { on -> vm.updatePrefs { it.copy(touchWithController = on) } }
            SettingSwitch(
                "Tilt to steer",
                "Tilt the phone to press the D-pad. Hold it the way you like when you turn this on or open a game: that's level.",
                p.tiltDpad,
            ) { on -> vm.updatePrefs { it.copy(tiltDpad = on) } }
            SettingSwitch("Diagonal assist", "Makes D-pad diagonals easier to hit", p.diagonalAssist) { on ->
                vm.updatePrefs { it.copy(diagonalAssist = on) }
            }
            Text("Turbo (auto-fire while held)", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (if (state.system.eightBit) TURBO_BUTTONS_8BIT else TURBO_BUTTONS).forEach { (label, bit) ->
                    val on = p.turboButtons and bit != 0
                    FilterChip(
                        selected = on,
                        onClick = { vm.updatePrefs { it.copy(turboButtons = it.turboButtons xor bit) } },
                        label = { Text(label) },
                    )
                }
            }
            Text("Touch control style", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TouchTheme.entries.forEach { t ->
                    FilterChip(
                        selected = TouchTheme.of(p.touchTheme) == t,
                        onClick = { vm.updatePrefs { it.copy(touchTheme = t.name) } },
                        label = { Text(t.label) },
                    )
                }
            }
            val pads = controllers.distinctBy { it.descriptor }
            if (pads.size >= 2 && state.ports.players >= 2) {
                val swap by vm.swapPlayers.collectAsStateWithLifecycle()
                val (p1, p2) = if (swap) pads[1] to pads[0] else pads[0] to pads[1]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Player 1: ${p1.name}", style = MaterialTheme.typography.bodyLarge)
                        Text("Player 2: ${p2.name}", style = MaterialTheme.typography.bodyLarge)
                    }
                    OutlinedButton(onClick = { vm.setSwapPlayers(!swap) }) { Text("Swap") }
                }
            }
            if (controllers.isNotEmpty()) {
                Text(
                    "Controller (default buttons): hold R3 (right stick click) ½ s to quick save to slot 1, hold L3 to load it. " +
                        "L2 rewinds, R2 fast-forwards. Change any of these under Controller buttons.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingSwitch("Vibration", "A light tick when you press a touch button", p.haptics) { on ->
                vm.updatePrefs { it.copy(haptics = on) }
            }

            // ------------------------------------------------------------ this game's console
            if (state.saveName != null && state.system.eightBit) {
                EightBitConsoleSection(state, vm)
            } else if (state.saveName != null) {
                Section("Console (this game)")
                val sixLabel = if (state.sixButton) "6-button pad" else "3-button pad"
                val headerSix = state.header?.supportsSixButton == true
                Text(
                    "Auto picks the 6-button pad for games that support it" +
                        (if (headerSix) " (this one does)" else " (this one doesn't say it does)") +
                        ", and the region from the cartridge. Plugged in now: $sixLabel, ${state.region.label} " +
                        "${if (state.region.pal) "50 Hz" else "60 Hz"} console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OptionRow("Controller", PadType.entries, state.ports.pad, { it.label }) { v -> vm.setPortDevices(state.ports.copy(pad = v)) }
                OptionRow("Region", ConsoleRegion.entries, state.ports.region, { it.label }) { v -> vm.setPortDevices(state.ports.copy(region = v)) }
                Text(
                    "Changing the region restarts the game. Europe runs at 50 Hz, like a PAL console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OptionRow("Multiplayer adapter", Multitap.entries, state.ports.multitap, { it.label }) { v -> vm.setPortDevices(state.ports.copy(multitap = v)) }
                Text(
                    "For 3-4 player games: Team Player for most games, 4 Way Play for the EA sports games. " +
                        "Connect a controller per player.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ------------------------------------------------------------ advanced
            Section("Advanced")
            SettingSwitch(
                "Run-ahead (1 frame)",
                "Cuts one frame of input lag. Uses about twice the battery and CPU.",
                d.runAhead,
            ) { on -> vm.updateDisplay { it.copy(runAhead = on) } }
            if (!state.system.eightBit) {
            SettingSwitch(
                "Console sound filter",
                "The console's own soft low-pass filter, like the real hardware. Turn off for crisper, brighter sound.",
                p.consoleSoundFilter,
            ) { on -> vm.updatePrefs { it.copy(consoleSoundFilter = on) } }
            Text(
                if (p.widescreenTiles == 0) "Widescreen hack: off" else "Widescreen hack: ${p.widescreenTiles * 16} extra pixels",
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = p.widescreenTiles.toFloat(),
                onValueChange = { v -> vm.updatePrefs { it.copy(widescreenTiles = v.roundToInt().coerceIn(0, 6)) } },
                valueRange = 0f..6f,
                steps = 5,
            )
            Text(
                "Experimental: shows more of the level at the sides in some games; others show garbage at the edges. " +
                    "Applies to every Mega Drive game.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
            if (state.gameId != null) {
                SettingSwitch(
                    "Custom settings for this game",
                    "Picture, emulation and touch layout above apply to ${state.title} only (otherwise: every ${state.system.label} game)",
                    state.settings.perGame,
                ) { on -> vm.setPerGameSettings(on) }
            }
        }
    }
}

@Composable
private fun <T> OptionRow(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { d -> FilterChip(selected = d == selected, onClick = { onPick(d) }, label = { Text(name(d)) }) }
    }
}

private val TURBO_BUTTONS = listOf(
    "A" to PadBits.A, "B" to PadBits.B, "C" to PadBits.C, "X" to PadBits.X, "Y" to PadBits.Y, "Z" to PadBits.Z,
)

/** Master System / Game Gear / SG-1000 pad: 1 = PadBits.B, 2 = PadBits.C (see EightBitPad). */
private val TURBO_BUTTONS_8BIT = listOf("1" to PadBits.B, "2" to PadBits.C)

/** Aspect chip names: the 4:3 choice is the TV for home consoles, the LCD for the Game Gear. */
private fun aspectLabel(mode: AspectMode, system: GameSystem): String = when {
    system == GameSystem.GAME_GEAR && mode == AspectMode.CRT_4_3 -> "Handheld screen"
    else -> mode.label
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 6.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}


/** Master System / Game Gear / SG-1000: region, FM sound unit, Light Phaser, BIOS. */
@Composable
private fun EightBitConsoleSection(state: EmulatorState.Running, vm: com.quillandcell.megaden.ui.DenViewModel) {
    val sys = state.system
    Section("Console (this game): ${sys.label}")
    if (sys != GameSystem.SG_1000) {
        OptionRow("Region", ConsoleRegion.entries, state.ports.region, { it.label }) { v -> vm.setPortDevices(state.ports.copy(region = v)) }
        Text(
            if (sys == GameSystem.GAME_GEAR) "Auto follows the cartridge. Japan or export changes the game's language in some titles; the game restarts."
            else "Auto follows the cartridge. Japan, USA (60 Hz) or Europe (50 Hz, like a PAL console); changing it restarts the game.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (sys == GameSystem.MASTER_SYSTEM) {
        SettingSwitch(
            "FM sound unit",
            "Japanese consoles could add an FM sound chip; games that support it play richer music. Turn off for the plain sound. Restarts the game.",
            !state.ports.fmOff,
        ) { on -> vm.setPortDevices(state.ports.copy(fmOff = !on)) }
        SettingSwitch(
            "Light Phaser",
            "For light-gun games: tap the picture to aim and shoot. The touch D-pad and buttons still work for player 2 style controls.",
            state.ports.lightPhaser,
        ) { on -> vm.setPortDevices(state.ports.copy(lightPhaser = on)) }
    }
    if (sys != GameSystem.SG_1000) {
        val bios by vm.biosStatus.collectAsStateWithLifecycle()
        val have = if (sys == GameSystem.GAME_GEAR) bios.gameGear else bios.masterSystem
        SettingSwitch(
            "Start with the console BIOS",
            if (have) "Shows the console's own boot screen first (uses the BIOS file you added). Applies the next time a game starts."
            else "No ${sys.label} BIOS added. It's optional: games run without it. Add your own in Settings > Console BIOS.",
            state.prefs.useBios && have,
        ) { on -> vm.updatePrefs { it.copy(useBios = on) } }
    }
}
