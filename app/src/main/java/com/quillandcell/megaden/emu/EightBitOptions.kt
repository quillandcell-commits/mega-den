package com.quillandcell.megaden.emu

import com.quillandcell.megaden.input.ConsoleRegion
import com.quillandcell.megaden.input.PortDevices
import com.quillandcell.megaden.rom.GameSystem

/**
 * Gearsystem core options for one 8-bit game (pure, unit-tested). Values must match the
 * option lists in third_party/gearsystem-libretro/platforms/libretro/libretro_core_options.h.
 */
object EightBitOptions {
    /** libretro device ids for port 1. */
    const val DEVICE_PAD = 1                      // RETRO_DEVICE_JOYPAD ("Joypad Auto")
    const val DEVICE_LIGHT_PHASER = (1 shl 8) or 4  // RETRO_DEVICE_SUBCLASS(RETRO_DEVICE_LIGHTGUN, 0)

    const val BIOS_SMS = "bios.sms"
    const val BIOS_GG = "bios.gg"

    fun options(system: GameSystem, ports: PortDevices, useBios: Boolean, biosFiles: Set<String>): Map<String, String> = buildMap {
        put("gearsystem_system", when (system) {
            GameSystem.MASTER_SYSTEM -> "Master System / Mark III"
            GameSystem.SG_1000 -> "SG-1000 / Multivision"
            else -> "Auto"   // Game Gear: Auto keeps "SMS mode" Game Gear games working
        })
        put("gearsystem_region", when {
            system == GameSystem.SG_1000 || ports.region == ConsoleRegion.AUTO -> "Auto"
            system == GameSystem.GAME_GEAR -> if (ports.region == ConsoleRegion.JAPAN) "Game Gear Japan" else "Game Gear Export"
            else -> if (ports.region == ConsoleRegion.JAPAN) "Master System Japan" else "Master System Export"
        })
        // 50 / 60 Hz. The Game Gear's own screen always runs at 60 Hz.
        put("gearsystem_timing", when {
            system == GameSystem.GAME_GEAR -> "Auto"
            ports.region == ConsoleRegion.EUROPE -> "PAL (50 Hz)"
            ports.region == ConsoleRegion.USA || ports.region == ConsoleRegion.JAPAN -> "NTSC (60 Hz)"
            else -> "Auto"
        })
        put("gearsystem_ym2413", if (ports.fmOff) "Disabled" else "Auto")
        put("gearsystem_bios_sms", if (useBios && system == GameSystem.MASTER_SYSTEM && BIOS_SMS in biosFiles) "Enabled" else "Disabled")
        put("gearsystem_bios_gg", if (useBios && system == GameSystem.GAME_GEAR && BIOS_GG in biosFiles) "Enabled" else "Disabled")
        // Touch: aim where the finger is; the game draws its own crosshair if it has one.
        put("gearsystem_lightgun_input", "Touchscreen")
        put("gearsystem_lightgun_crosshair", "Disabled")
        // The app crops the blank left column itself (same setting as for Mega Drive games).
        put("gearsystem_hide_left_bar", "No")
        put("gearsystem_overscan", "Disabled")
        put("gearsystem_aspect_ratio", "1:1 PAR")
        put("gearsystem_up_down_allowed", "Disabled")
    }

    fun portDevice(system: GameSystem, ports: PortDevices): Int =
        if (system == GameSystem.MASTER_SYSTEM && ports.lightPhaser) DEVICE_LIGHT_PHASER else DEVICE_PAD

    /** Changing these needs the console powered off and on (the game restarts). */
    fun needsRestart(old: PortDevices, new: PortDevices): Boolean =
        old.region != new.region || old.fmOff != new.fmOff
}
