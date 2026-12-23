package com.quillandcell.megaden.rom

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EightBitTest {
    /** A 32 KB cartridge with a TMR SEGA header whose region nibble is [region]. */
    private fun cart(region: Int, size: Int = 0x8000): ByteArray = ByteArray(size).also { d ->
        "TMR SEGA".toByteArray().copyInto(d, 0x7FF0)
        d[0x7FFF] = ((region shl 4) or 0x0C).toByte()
    }

    @Test
    fun systemsByExtension() {
        val blank = ByteArray(0x8000)
        assertEquals(GameSystem.MASTER_SYSTEM, EightBit.detect("Game (USA).sms", blank))
        assertEquals(GameSystem.GAME_GEAR, EightBit.detect("Game (World).GG", blank))
        assertEquals(GameSystem.SG_1000, EightBit.detect("Game (Japan).sg", blank))
        assertEquals(GameSystem.SG_1000, EightBit.detect("Game (Japan).sc", blank))
        assertEquals(GameSystem.SG_1000, EightBit.detect("Othello.mv", blank))
        assertNull(EightBit.detect("Game.md", blank))
        assertNull(EightBit.detect("Game.gen", cart(4)))
    }

    @Test
    fun gameGearHeaderInASmsFileIsGameGear() {
        assertEquals(GameSystem.GAME_GEAR, EightBit.detect("misnamed.sms", cart(7)))
        assertEquals(GameSystem.MASTER_SYSTEM, EightBit.detect("fine.sms", cart(4)))
    }

    @Test
    fun binFilesNeedATmrSegaHeader() {
        assertEquals(GameSystem.MASTER_SYSTEM, EightBit.detect("game.bin", cart(4)))
        assertEquals(GameSystem.MASTER_SYSTEM, EightBit.detect("game.bin", cart(3)))
        assertEquals(GameSystem.GAME_GEAR, EightBit.detect("game.bin", cart(6)))
        assertNull("no header: a Mega Drive dump", EightBit.detect("game.bin", ByteArray(0x8000)))
        // A Mega Drive ROM ("SEGA" at $100) stays a Mega Drive game even with odd bytes later.
        val md = cart(4).also { "SEGA MEGA DRIVE ".toByteArray().copyInto(it, 0x100) }
        assertNull(EightBit.detect("game.bin", md))
        // Small 16 KB and 8 KB carts keep the header lower down.
        val small = ByteArray(0x4000).also { "TMR SEGA".toByteArray().copyInto(it, 0x3FF0); it[0x3FFF] = 0x4B }
        assertEquals(GameSystem.MASTER_SYSTEM, EightBit.detect("small.bin", small))
    }

    @Test
    fun romFilesAreListedOnlyWithASegaHeader() {
        assertTrue(RomFormats.isRom("game.rom"))
        assertEquals(GameSystem.MASTER_SYSTEM, RomPayload("game.rom", cart(4)).eightBit)
        assertTrue(RomPayload("game.rom", cart(4)).isGame)
        assertFalse("a .rom for another console", RomPayload("msx.rom", ByteArray(0x8000)).isGame)
        // A copier header in front (512 bytes) still finds the TMR SEGA header, and is stripped.
        val withCopier = ByteArray(512) + cart(4)
        assertEquals(GameSystem.MASTER_SYSTEM, RomPayload("game.rom", withCopier).eightBit)
        assertEquals(0x8000, RomPayload("game.rom", withCopier).bytes.size)
    }

    @Test
    fun regionsAndCopierHeaders() {
        assertEquals(MdHeader.DisplayRegion.JAPAN, EightBit.displayRegion(cart(3)))
        assertEquals(MdHeader.DisplayRegion.WORLD, EightBit.displayRegion(cart(4)))
        assertEquals(MdHeader.DisplayRegion.UNKNOWN, EightBit.displayRegion(ByteArray(0x2000)))
        val withHeader = ByteArray(512) + cart(4)
        assertArrayEquals(cart(4), EightBit.stripCopierHeader(withHeader))
        assertEquals(0x8000, EightBit.stripCopierHeader(cart(4)).size)
    }

    @Test
    fun payloadKeepsEightBitBytesUntouched() {
        val data = cart(4)
        val p = RomPayload("Lantern Hop.sms", data)
        assertEquals(GameSystem.MASTER_SYSTEM, p.system)
        assertNull(p.header)
        assertTrue(p.isGame)
        assertArrayEquals(data, p.bytes)
        assertEquals(EightBit.crc32(data), p.crc32)
        assertFalse("a .bin without any header is not a game", RomPayload("x.bin", ByteArray(0x8000)).isGame)
    }

    @Test
    fun eightBitGamesInsideZips() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("readme.txt")); z.write("hi".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("Pocket Lantern.gg")); z.write(cart(7)); z.closeEntry()
        }
        val p = RomReader.read(out.toByteArray().inputStream(), "Pocket Lantern.zip")!!
        assertEquals("Pocket Lantern.gg", p.romName)
        assertEquals(GameSystem.GAME_GEAR, p.system)
    }

    @Test
    fun systemsRoundTripThroughTheLibraryColumn() {
        for (s in GameSystem.entries) assertEquals(s, GameSystem.of(s.mapMode ?: MdHeader.CartType.STANDARD.name))
        assertEquals(GameSystem.MEGA_DRIVE, GameSystem.of(null))
        assertEquals(GameSystem.MEGA_DRIVE, GameSystem.of(MdHeader.CartType.SSF2_MAPPER.name))
        assertTrue(GameSystem.GAME_GEAR.eightBit)
        assertFalse(GameSystem.MEGA_CD.eightBit)
    }

    /** The homebrew test games built by tools/homebrew8 (src/test/resources/homebrew8). */
    @Test
    fun homebrewTestGamesAreRecognised() {
        val dir = File(javaClass.classLoader!!.getResource("homebrew8/lantern_hop.sms")!!.toURI()).parentFile
        val expect = mapOf(
            "lantern_hop.sms" to GameSystem.MASTER_SYSTEM,
            "lantern_hop.bin" to GameSystem.MASTER_SYSTEM,
            "target_den.sms" to GameSystem.MASTER_SYSTEM,
            "pocket_lantern.gg" to GameSystem.GAME_GEAR,
            "brick_garden.sg" to GameSystem.SG_1000,
            "brick_garden.sc" to GameSystem.SG_1000,
            "brick_garden.mv" to GameSystem.SG_1000,
        )
        for ((name, sys) in expect) {
            val p = RomPayload(name, File(dir, name).readBytes())
            assertEquals(name, sys, p.system)
            assertTrue(name, p.isGame)
        }
    }
}
