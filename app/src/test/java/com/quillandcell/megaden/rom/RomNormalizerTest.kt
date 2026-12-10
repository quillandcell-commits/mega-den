package com.quillandcell.megaden.rom

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class RomNormalizerTest {
    private val plain = File("src/main/assets/testrom/den_test_pattern.gen").readBytes()

    /** The same conversion the Super Magic Drive did (and tools/testrom/make_test_rom.py does). */
    private fun toSmd(rom: ByteArray): ByteArray {
        val out = ByteArray(512 + rom.size)
        out[0] = (rom.size / 16384).toByte(); out[1] = 3; out[8] = 0xAA.toByte(); out[9] = 0xBB.toByte()
        for (blk in 0 until rom.size / 16384) {
            for (i in 0 until 8192) {
                out[512 + blk * 16384 + i] = rom[blk * 16384 + i * 2 + 1]
                out[512 + blk * 16384 + 8192 + i] = rom[blk * 16384 + i * 2]
            }
        }
        return out
    }

    @Test
    fun plainRomIsUntouched() {
        val r = RomNormalizer.normalize(plain, "Game.md")
        assertEquals(RomNormalizer.Layout.PLAIN, r.layout)
        assertArrayEquals(plain, r.bytes)
    }

    @Test
    fun smdIsDeinterleavedWithOrWithoutTheExtension() {
        val smd = toSmd(plain)
        for (name in listOf("Game.smd", "Game.bin")) {
            val r = RomNormalizer.normalize(smd, name)
            assertEquals(name, RomNormalizer.Layout.SMD_INTERLEAVED, r.layout)
            assertArrayEquals(name, plain, r.bytes)
        }
        // And the header parser sees the real game.
        assertEquals("DEN TEST PATTERN", RomPayload("Game.smd", smd).header!!.title)
    }

    @Test
    fun plainRomWithASmdNameIsLeftAlone() {
        val r = RomNormalizer.normalize(plain, "Mislabelled.smd")
        assertEquals(RomNormalizer.Layout.PLAIN, r.layout)
        assertArrayEquals(plain, r.bytes)
    }

    @Test
    fun mgdByteSwappedAndCopierHeaderDumps() {
        val mgd = ByteArray(plain.size).also { out ->
            val half = plain.size / 2
            for (i in 0 until half) { out[i] = plain[i * 2 + 1]; out[half + i] = plain[i * 2] }
        }
        assertEquals(RomNormalizer.Layout.MGD_INTERLEAVED, RomNormalizer.normalize(mgd, "Game.md").layout)
        assertArrayEquals(plain, RomNormalizer.normalize(mgd, "Game.md").bytes)

        val swapped = RomNormalizer.byteSwap(plain)
        assertEquals(RomNormalizer.Layout.BYTE_SWAPPED, RomNormalizer.normalize(swapped, "Game.bin").layout)
        assertArrayEquals(plain, RomNormalizer.normalize(swapped, "Game.bin").bytes)

        val copier = ByteArray(512) + plain
        assertEquals(RomNormalizer.Layout.COPIER_HEADER, RomNormalizer.normalize(copier, "Game.bin").layout)
        assertArrayEquals(plain, RomNormalizer.normalize(copier, "Game.bin").bytes)
    }

    @Test
    fun garbageStaysGarbage() {
        val junk = ByteArray(40000) { (it * 31).toByte() }
        val r = RomNormalizer.normalize(junk, "junk.smd")
        assertEquals(RomNormalizer.Layout.PLAIN, r.layout)
        assertEquals(null, MdHeader.parse(r.bytes))
    }
}
