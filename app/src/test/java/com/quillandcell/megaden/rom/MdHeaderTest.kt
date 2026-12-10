package com.quillandcell.megaden.rom

import com.quillandcell.megaden.input.ConsoleRegion
import com.quillandcell.megaden.input.PadType
import com.quillandcell.megaden.input.PortDevices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MdHeaderTest {

    /** A synthetic cartridge with a standard header (fields padded with spaces, like real ROMs). */
    private fun fakeRom(
        size: Int = 0x20000,
        system: String = "SEGA GENESIS",
        domestic: String = "DOMESTIC NAME",
        overseas: String = "OVERSEAS NAME",
        serial: String = "GM 00001009-00",
        io: String = "J",
        sram: ByteArray? = null,
        region: String = "U",
        fixChecksum: Boolean = true,
    ): ByteArray {
        val rom = ByteArray(size)
        fun put(at: Int, text: String, len: Int) = text.padEnd(len).toByteArray(Charsets.US_ASCII).copyInto(rom, at, 0, len)
        fun putLong(at: Int, v: Long) { for (i in 0..3) rom[at + i] = (v shr (24 - 8 * i)).toByte() }
        putLong(0, 0x00FFFE00); putLong(4, 0x200)
        put(0x100, system, 16); put(0x110, "(C)SEGA 1991.JUN", 16)
        put(0x120, domestic, 48); put(0x150, overseas, 48)
        put(0x180, serial, 14); put(0x190, io, 16)
        putLong(0x1A0, 0); putLong(0x1A4, size - 1L)
        putLong(0x1A8, 0xFF0000); putLong(0x1AC, 0xFFFFFF)
        if (sram != null) sram.copyInto(rom, 0x1B0) else put(0x1B0, "", 12)
        put(0x1F0, region, 16)
        for (i in 0x200 until size) rom[i] = (i * 7).toByte()
        if (fixChecksum) {
            val sum = MdHeader.computeChecksum(rom)
            rom[0x18E] = (sum shr 8).toByte(); rom[0x18F] = sum.toByte()
        }
        return rom
    }

    private fun sramField(type: Int, start: Long, end: Long) = ByteArray(12).also { b ->
        b[0] = 'R'.code.toByte(); b[1] = 'A'.code.toByte(); b[2] = type.toByte(); b[3] = 0x20
        for (i in 0..3) { b[4 + i] = (start shr (24 - 8 * i)).toByte(); b[8 + i] = (end shr (24 - 8 * i)).toByte() }
    }

    @Test
    fun parsesTitlesSerialChecksumAndIo() {
        val h = MdHeader.parse(fakeRom(io = "J6"))!!
        assertEquals("SEGA GENESIS", h.system)
        assertEquals("DOMESTIC NAME", h.domesticTitle)
        assertEquals("OVERSEAS NAME", h.title)
        assertEquals("GM 00001009-00", h.serial)
        assertTrue(h.checksumValid)
        assertTrue(h.supportsSixButton)
        assertEquals(MdHeader.Feature.SIX_BUTTON, h.feature)
        assertEquals(0x1FFFFL, h.romEnd)
        assertEquals(MdHeader.CartType.STANDARD, h.cartType)
    }

    @Test
    fun badChecksumIsReportedNotRejected() {
        val rom = fakeRom(fixChecksum = false)
        val h = MdHeader.parse(rom)!!
        assertFalse(h.checksumValid)
        assertEquals(MdHeader.computeChecksum(rom), h.computedChecksum)
    }

    @Test
    fun domesticTitleIsUsedWhenOverseasIsBlank() {
        assertEquals("ONLY JAPANESE", MdHeader.parse(fakeRom(domestic = "ONLY  JAPANESE", overseas = ""))!!.title)
    }

    @Test
    fun oldStyleRegionLetters() {
        assertEquals(setOf(MdHeader.Region.USA), MdHeader.parse(fakeRom(region = "U"))!!.regions)
        assertEquals(setOf(MdHeader.Region.JAPAN), MdHeader.parse(fakeRom(region = "J"))!!.regions)
        assertEquals(setOf(MdHeader.Region.EUROPE), MdHeader.parse(fakeRom(region = "E"))!!.regions)
        val world = MdHeader.parse(fakeRom(region = "JUE"))!!
        assertEquals(MdHeader.DisplayRegion.WORLD, world.displayRegion)
        assertEquals("a world game runs as USA (60 Hz)", MdHeader.Region.USA, world.autoRegion)
    }

    @Test
    fun newStyleRegionHexFlags() {
        assertEquals(setOf(MdHeader.Region.JAPAN), MdHeader.parseRegions("1"))
        assertEquals(setOf(MdHeader.Region.USA), MdHeader.parseRegions("4"))
        assertEquals(setOf(MdHeader.Region.EUROPE), MdHeader.parseRegions("8"))
        assertEquals(setOf(MdHeader.Region.USA, MdHeader.Region.EUROPE), MdHeader.parseRegions("C"))
        assertEquals(MdHeader.Region.entries.toSet(), MdHeader.parseRegions("F"))
        assertEquals(emptySet<MdHeader.Region>(), MdHeader.parseRegions("   "))
    }

    @Test
    fun autoRegionPrefers60HzAndOnlyPicksEuropeForEuropeOnlyGames() {
        assertEquals(MdHeader.Region.EUROPE, MdHeader.parse(fakeRom(region = "E"))!!.autoRegion)
        assertEquals(MdHeader.Region.JAPAN, MdHeader.parse(fakeRom(region = "JE"))!!.autoRegion)
        assertEquals(MdHeader.Region.USA, MdHeader.parse(fakeRom(region = "UE"))!!.autoRegion)
        assertTrue(MdHeader.Region.EUROPE.pal)
        assertFalse(MdHeader.Region.JAPAN.pal)
        // The console setup resolves Auto from the header, or uses the player's choice.
        val eu = MdHeader.parse(fakeRom(region = "E"))
        assertEquals(MdHeader.Region.EUROPE, ConsoleRegion.AUTO.resolve(eu))
        assertEquals(MdHeader.Region.JAPAN, ConsoleRegion.JAPAN.resolve(eu))
        assertEquals(MdHeader.Region.USA, ConsoleRegion.AUTO.resolve(null))
    }

    @Test
    fun sixButtonPadFollowsTheHeaderOnAuto() {
        val six = MdHeader.parse(fakeRom(io = "J6"))
        val three = MdHeader.parse(fakeRom(io = "J"))
        assertTrue(PortDevices().sixButton(six))
        assertFalse(PortDevices().sixButton(three))
        assertTrue(PortDevices(pad = PadType.SIX).sixButton(three))
        assertFalse(PortDevices(pad = PadType.THREE).sixButton(six))
    }

    @Test
    fun batterySramRanges() {
        val odd = MdHeader.parse(fakeRom(sram = sramField(0xF8, 0x200001, 0x203FFF)))!!
        assertNotNull(odd.sram)
        assertTrue(odd.hasBattery)
        assertTrue(odd.sram!!.oddBytesOnly)
        assertEquals(8 * 1024, odd.sram!!.sizeBytes)
        val word = MdHeader.parse(fakeRom(sram = sramField(0xE0, 0x200000, 0x20FFFF)))!!
        assertFalse(word.sram!!.oddBytesOnly)
        assertEquals(64 * 1024, word.sram!!.sizeBytes)
        assertNull(MdHeader.parse(fakeRom())!!.sram)
        // Nonsense ranges are ignored rather than trusted.
        assertNull(MdHeader.parse(fakeRom(sram = sramField(0xF8, 0x300000, 0x100000)))!!.sram)
    }

    @Test
    fun specialCartridgesAreFlagged() {
        assertEquals(MdHeader.CartType.SSF2_MAPPER, MdHeader.parse(fakeRom(size = 5 * 1024 * 1024))!!.cartType)
        assertEquals(MdHeader.CartType.SVP, MdHeader.parse(fakeRom(overseas = "VIRTUA RACING", serial = "MK 00001229-00"))!!.cartType)
        assertFalse(MdHeader.CartType.SVP.supported)
        assertEquals(MdHeader.CartType.SEGA_32X, MdHeader.parse(fakeRom(system = "SEGA 32X"))!!.cartType)
        assertEquals(MdHeader.CartType.EEPROM, MdHeader.parse(fakeRom(serial = "T-081326 -00"))!!.cartType)
        assertEquals(MdHeader.Feature.MULTITAP, MdHeader.parse(fakeRom(io = "J4"))!!.feature)
        assertEquals(MdHeader.Feature.MOUSE, MdHeader.parse(fakeRom(io = "JM"))!!.feature)
    }

    @Test
    fun notAGame() {
        assertNull(MdHeader.parse(ByteArray(0x100)))
        assertNull(MdHeader.parse(ByteArray(0x8000)))  // zeros: no SEGA, no sane vectors
        assertNull(MdHeader.parse("just some text that is not a rom at all".repeat(40).toByteArray()))
    }

    @Test
    fun ourHomebrewTestRomParses() {
        val rom = File("src/main/assets/testrom/den_test_pattern.gen").readBytes()
        val h = MdHeader.parse(rom)!!
        assertEquals("DEN TEST PATTERN", h.title)
        assertTrue(h.checksumValid)
        assertTrue(h.supportsSixButton)
        assertTrue(h.hasBattery)
        assertEquals(MdHeader.DisplayRegion.WORLD, h.displayRegion)
    }
}
