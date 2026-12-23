package com.quillandcell.megaden.emu

import com.quillandcell.megaden.input.ConsoleRegion
import com.quillandcell.megaden.input.EightBitPad
import com.quillandcell.megaden.input.PadBits
import com.quillandcell.megaden.input.PortDevices
import com.quillandcell.megaden.rom.GameSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EightBitOptionsTest {
    private val none = emptySet<String>()

    @Test
    fun systemAndRegion() {
        val sms = EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices.DEFAULT, true, none)
        assertEquals("Master System / Mark III", sms["gearsystem_system"])
        assertEquals("Auto", sms["gearsystem_region"])
        assertEquals("Auto", sms["gearsystem_timing"])
        assertEquals("SG-1000 / Multivision", EightBitOptions.options(GameSystem.SG_1000, PortDevices.DEFAULT, true, none)["gearsystem_system"])
        val eu = EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices(region = ConsoleRegion.EUROPE), true, none)
        assertEquals("Master System Export", eu["gearsystem_region"])
        assertEquals("PAL (50 Hz)", eu["gearsystem_timing"])
        val jp = EightBitOptions.options(GameSystem.GAME_GEAR, PortDevices(region = ConsoleRegion.JAPAN), true, none)
        assertEquals("Game Gear Japan", jp["gearsystem_region"])
        assertEquals("the Game Gear always runs at 60 Hz", "Auto", jp["gearsystem_timing"])
    }

    @Test
    fun fmUnitBiosAndPhaser() {
        assertEquals("Auto", EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices.DEFAULT, true, none)["gearsystem_ym2413"])
        assertEquals("Disabled", EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices(fmOff = true), true, none)["gearsystem_ym2413"])
        val bios = setOf(EightBitOptions.BIOS_SMS)
        assertEquals("Enabled", EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices.DEFAULT, true, bios)["gearsystem_bios_sms"])
        assertEquals("switched off", "Disabled", EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices.DEFAULT, false, bios)["gearsystem_bios_sms"])
        assertEquals("no file", "Disabled", EightBitOptions.options(GameSystem.MASTER_SYSTEM, PortDevices.DEFAULT, true, none)["gearsystem_bios_sms"])
        assertEquals("Disabled", EightBitOptions.options(GameSystem.GAME_GEAR, PortDevices.DEFAULT, true, bios)["gearsystem_bios_gg"])
        assertEquals(260, EightBitOptions.portDevice(GameSystem.MASTER_SYSTEM, PortDevices(lightPhaser = true)))
        assertEquals(1, EightBitOptions.portDevice(GameSystem.GAME_GEAR, PortDevices(lightPhaser = true)))
        assertTrue(EightBitOptions.needsRestart(PortDevices.DEFAULT, PortDevices(fmOff = true)))
        assertFalse(EightBitOptions.needsRestart(PortDevices.DEFAULT, PortDevices(lightPhaser = true)))
    }

    @Test
    fun portDevicesV3RoundTripAndOldSettings() {
        val p = PortDevices(region = ConsoleRegion.JAPAN, fmOff = true, lightPhaser = true)
        assertEquals(p, PortDevices.decode(p.encode()))
        assertEquals(PortDevices(region = ConsoleRegion.USA), PortDevices.decode("v2,AUTO,NONE,USA"))
    }

    @Test
    fun megaDrivePadMappingStillDrivesThe8BitPad() {
        assertEquals(PadBits.B, EightBitPad.translate(PadBits.A))
        assertEquals(PadBits.C, EightBitPad.translate(PadBits.Y))
        assertEquals(PadBits.B or PadBits.C or PadBits.START or PadBits.UP, EightBitPad.translate(PadBits.B or PadBits.C or PadBits.START or PadBits.UP or PadBits.MODE))
    }
}
