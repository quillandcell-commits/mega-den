package com.quillandcell.megaden.input

import com.quillandcell.megaden.rom.MdHeader

/** A connected game controller. [descriptor] is stable across reconnects (mappings use it). */
data class Controller(val deviceId: Int, val descriptor: String, val name: String)

/** Which pad is plugged in. A handful of older games misread the 6-button pad. */
enum class PadType(val label: String) {
    AUTO("Auto"), THREE("3-button"), SIX("6-button");
}

/** Multiplayer adapters. [coreValue] is ClownMDEmu's clownmdemu_input_protocol option. */
enum class Multitap(val label: String, val coreValue: String, val players: Int) {
    NONE("Off", "standard", 2),
    TEAM_PLAYER("Team Player", "sega", 4),
    EA_4WAY("EA 4 Way Play", "ea", 4),
}

/** The console's region. Games check it (language, 50 / 60 Hz, some refuse to run). */
enum class ConsoleRegion(val label: String) {
    AUTO("Auto"), USA("USA"), EUROPE("Europe"), JAPAN("Japan");

    /** What actually runs for a game with [header] (Auto follows the cartridge header). */
    fun resolve(header: MdHeader?): MdHeader.Region = when (this) {
        USA -> MdHeader.Region.USA
        EUROPE -> MdHeader.Region.EUROPE
        JAPAN -> MdHeader.Region.JAPAN
        AUTO -> header?.autoRegion ?: MdHeader.Region.USA
    }
}

/**
 * The console set-up for one game: pad type, multitap, region, and for Master System games the
 * FM sound unit and a Light Phaser. Stored per game (keyed by its save name) in GlobalSettings;
 * most games keep the all-Auto default.
 */
data class PortDevices(
    val pad: PadType = PadType.AUTO,
    val multitap: Multitap = Multitap.NONE,
    val region: ConsoleRegion = ConsoleRegion.AUTO,
    /** Master System: unplug the FM sound unit (a few Japanese games sound better without it). */
    val fmOff: Boolean = false,
    /** Master System: a Light Phaser in port 1 (tap the picture to shoot). */
    val lightPhaser: Boolean = false,
) {
    /** How many controller players the game can have (2, or 4 with a multitap). */
    val players: Int get() = multitap.players

    /** The 6-button pad is used if chosen, or on Auto when the header lists it ('6'). */
    fun sixButton(header: MdHeader?): Boolean = when (pad) {
        PadType.SIX -> true
        PadType.THREE -> false
        PadType.AUTO -> header?.supportsSixButton == true
    }

    fun encode(): String = "v3,${pad.name},${multitap.name},${region.name},${if (fmOff) 1 else 0},${if (lightPhaser) 1 else 0}"

    companion object {
        val DEFAULT = PortDevices()

        fun decode(text: String?): PortDevices {
            val parts = text?.split(',') ?: return DEFAULT
            val ok = (parts.size == 4 && parts[0] == "v2") || (parts.size == 6 && parts[0] == "v3")
            if (!ok) return DEFAULT
            return PortDevices(
                pad = PadType.entries.firstOrNull { it.name == parts[1] } ?: PadType.AUTO,
                multitap = Multitap.entries.firstOrNull { it.name == parts[2] } ?: Multitap.NONE,
                region = ConsoleRegion.entries.firstOrNull { it.name == parts[3] } ?: ConsoleRegion.AUTO,
                fmOff = parts.getOrNull(4) == "1",
                lightPhaser = parts.getOrNull(5) == "1",
            )
        }
    }
}

/**
 * Player (0 = player 1 ... 3 = player 4) for the controller [deviceId]. Controllers are
 * players in connection order; those beyond [players] also play as player 1. One physical pad
 * that Android lists twice (same descriptor) counts once. [swap] swaps players 1 and 2.
 */
fun playerPort(controllers: List<Controller>, deviceId: Int, swap: Boolean, players: Int = 2): Int {
    val pads = controllers.map { it.descriptor }.distinct()
    val descriptor = controllers.firstOrNull { it.deviceId == deviceId }?.descriptor ?: return 0
    val index = pads.indexOf(descriptor)
    if (index < 0 || index >= players) return 0
    if (swap && players >= 2 && pads.size >= 2 && index <= 1) return 1 - index
    return index
}
