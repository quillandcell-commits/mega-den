package com.quillandcell.megaden.input

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerPortTest {
    private val pad1 = Controller(deviceId = 5, descriptor = "aaa", name = "8BitDo")
    private val pad1Twin = Controller(deviceId = 6, descriptor = "aaa", name = "8BitDo") // same pad listed twice
    private val pad2 = Controller(deviceId = 9, descriptor = "bbb", name = "Xbox")
    private val pad3 = Controller(deviceId = 12, descriptor = "ccc", name = "DualSense")

    @Test
    fun oneControllerIsAlwaysPlayerOne() {
        assertEquals(0, playerPort(listOf(pad1), 5, swap = false))
        assertEquals(0, playerPort(listOf(pad1), 5, swap = true))
        assertEquals("a pad Android lists twice is still one player", 0, playerPort(listOf(pad1, pad1Twin), 6, swap = false))
    }

    @Test
    fun secondControllerIsPlayerTwoAndSwapWorks() {
        val both = listOf(pad1, pad1Twin, pad2)
        assertEquals(0, playerPort(both, 5, swap = false))
        assertEquals(0, playerPort(both, 6, swap = false))
        assertEquals(1, playerPort(both, 9, swap = false))
        assertEquals(1, playerPort(both, 5, swap = true))
        assertEquals(0, playerPort(both, 9, swap = true))
    }

    @Test
    fun extraControllersAndUnknownDevicesPlayAsPlayerOne() {
        val three = listOf(pad1, pad2, pad3)
        assertEquals(0, playerPort(three, 12, swap = false))
        assertEquals(0, playerPort(three, 999, swap = false))
    }

    @Test
    fun multitapGivesUpToFourPlayers() {
        val pads = (1..6).map { Controller(deviceId = it, descriptor = "d$it", name = "Pad $it") }
        assertEquals((0..3).toList() + 0 + 0, pads.map { playerPort(pads, it.deviceId, swap = false, players = 4) })
        assertEquals(1, playerPort(pads, 1, swap = true, players = 4))
        assertEquals(2, playerPort(pads, 3, swap = true, players = 4))
    }

    @Test
    fun consoleSetupRoundTripsAndFallsBackSafely() {
        val setup = PortDevices(PadType.THREE, Multitap.TEAM_PLAYER, ConsoleRegion.JAPAN)
        assertEquals(setup, PortDevices.decode(setup.encode()))
        assertEquals(4, setup.players)
        assertEquals(2, PortDevices.DEFAULT.players)
        assertEquals(4, PortDevices(multitap = Multitap.EA_4WAY).players)
        assertEquals(PortDevices.DEFAULT, PortDevices.decode("GAMEPAD,MULTITAP"))   // old 16-Bit Den format
        assertEquals(PortDevices.DEFAULT, PortDevices.decode("junk"))
        assertEquals(PortDevices.DEFAULT, PortDevices.decode(null))
        assertEquals(PortDevices(region = ConsoleRegion.USA), PortDevices.decode("v2,NOPE,NOPE,USA"))
    }

    @Test
    fun coreOptionValuesForTheMultitaps() {
        assertEquals("standard", Multitap.NONE.coreValue)
        assertEquals("sega", Multitap.TEAM_PLAYER.coreValue)
        assertEquals("ea", Multitap.EA_4WAY.coreValue)
    }
}
