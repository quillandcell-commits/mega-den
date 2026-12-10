package com.quillandcell.megaden.rom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MegaCdTest {
    private val cart = File("src/main/assets/testrom/den_test_pattern.gen").readBytes()

    /** First sector of a Mega CD data track: "SEGADISCSYSTEM" + a Mega Drive-style header at $100. */
    private fun sector(raw: Boolean): ByteArray {
        val user = ByteArray(0x800)
        "SEGADISCSYSTEM  ".toByteArray().copyInto(user, 0)
        cart.copyInto(user, 0x100, 0x100, 0x200)
        if (!raw) return user
        val out = ByteArray(16 + user.size)
        user.copyInto(out, 16)
        return out
    }

    @Test
    fun recognisesIsoAndRawSectors() {
        assertEquals(0, MegaCd.userDataOffset(sector(raw = false)))
        assertEquals(16, MegaCd.userDataOffset(sector(raw = true)))
        assertNull(MegaCd.userDataOffset(cart))
        assertNull(MegaCd.userDataOffset(ByteArray(4)))
    }

    @Test
    fun readsTheDiscHeader() {
        val h = MegaCd.header(sector(raw = true), discSize = 500_000_000L)!!
        assertEquals("DEN TEST PATTERN", h.title)
        assertEquals(MdHeader.CartType.MEGA_CD, h.cartType)
        assertTrue(h.isDisc)
        assertEquals(500_000_000, h.romSizeBytes)
        assertEquals(MdHeader.DisplayRegion.WORLD, h.displayRegion)
        assertNull(MegaCd.header(cart, 1000))
    }

    @Test
    fun discIdDependsOnContentAndSize() {
        val s = sector(false)
        assertEquals(MegaCd.discId(s, 100), MegaCd.discId(s.copyOf(), 100))
        assertNotEquals(MegaCd.discId(s, 100), MegaCd.discId(s, 101))
    }

    @Test
    fun cueSheetsNameTheirTracks() {
        val cue = """
            FILE "Sonic CD (USA) (Track 01).bin" BINARY
              TRACK 01 MODE1/2352
                INDEX 01 00:00:00
            FILE "audio\Sonic CD (USA) (Track 02).bin" BINARY
              TRACK 02 AUDIO
                INDEX 00 00:00:00
            FILE track03.bin BINARY
              TRACK 03 AUDIO
        """.trimIndent()
        assertEquals(
            listOf("Sonic CD (USA) (Track 01).bin", "Sonic CD (USA) (Track 02).bin", "track03.bin"),
            MegaCd.cueFiles(cue),
        )
        val flat = MegaCd.flattenCue(cue)
        assertTrue(flat.contains("FILE \"Sonic CD (USA) (Track 02).bin\" BINARY"))
        assertTrue(flat.contains("FILE \"track03.bin\" BINARY"))
        assertTrue(flat.contains("TRACK 02 AUDIO"))
        assertFalse(flat.contains("audio\\"))
    }

    @Test
    fun chdFoldersNamedForTheConsole() {
        for (p in listOf("Sega CD/Sonic.chd", "Roms/MegaCD/x.chd", "mega-cd/a.chd", "SCD/b.chd", "games/mcd/c.chd", "Sega_CD/d.chd"))
            assertTrue(p, MegaCd.pathSaysMegaCd(p))
        for (p in listOf("PS1/Crash.chd", "Discs/game.chd", "scdx/e.chd"))
            assertFalse(p, MegaCd.pathSaysMegaCd(p))
    }
}
