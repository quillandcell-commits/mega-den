package com.quillandcell.megaden.covers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoverNamesTest {
    private val table = CoverNames.Table.parse(
        sequenceOf(
            "# comment",
            "F9394E97\tSonic The Hedgehog (USA, Europe)",
            "AFE05EEE\tSonic The Hedgehog (Japan, Korea)",
            "12345678\tRevenge of Shinobi, The (USA, Europe)",
            "87654321\tRevenge of Shinobi, The (Japan) (Beta)",
            "0BADF00D\tToeJam & Earl (USA, Europe, Korea)",
        ),
        sequenceOf("# cd", "Sonic CD (USA) (RE125)", "Sonic CD (Europe)", "Sonic CD (Japan)"),
    )

    @Test fun checksumMatchComesFirst() {
        val names = CoverNames.candidates(table, 0xF9394E97L, isCd = false, fileName = "whatever.md", displayTitle = "whatever", headerTitle = null)
        assertEquals("Sonic The Hedgehog (USA, Europe)", names.first())
    }

    @Test fun fallsBackToCleanedFileNameAndPrefersUsaRelease() {
        val names = CoverNames.candidates(table, 0x1L, false, "The Revenge of Shinobi [!].gen", "The Revenge of Shinobi", null)
        assertEquals(listOf("Revenge of Shinobi, The (USA, Europe)"), names)
    }

    @Test fun cdGamesMatchByName() {
        val names = CoverNames.candidates(table, 0x12345678L, true, "sonic cd.chd", "sonic cd", null)
        assertEquals("Sonic CD (USA) (RE125)", names.first()) // CD ids are never used as checksums
        assertFalse(names.any { it.contains("Shinobi") })
    }

    @Test fun ampersandAndPunctuationIgnored() {
        assertEquals(CoverNames.looseKey("ToeJam & Earl (USA)"), CoverNames.looseKey("Toejam and Earl"))
        assertEquals("revengeofshinobi", CoverNames.looseKey("Revenge of Shinobi, The"))
    }

    @Test fun noMatchGivesNothing() {
        assertTrue(CoverNames.candidates(table, 0x1L, false, "My Homebrew.md", "My Homebrew", null).isEmpty())
    }

    @Test fun urlsAreHttpsOnGithubAndOnlyCarryTheName() {
        val url = CoverNames.url("ToeJam & Earl (USA, Europe, Korea)", isCd = false)
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Sega_-_Mega_Drive_-_Genesis/master/Named_Boxarts/ToeJam%20_%20Earl%20%28USA%2C%20Europe%2C%20Korea%29.png",
            url,
        )
        assertTrue(CoverNames.url("Sonic CD (Europe)", isCd = true).startsWith("https://raw.githubusercontent.com/libretro-thumbnails/Sega_-_Mega-CD_-_Sega_CD/"))
    }

    @Test fun localPicturesMatchByName() {
        val games = listOf(1 to "Sonic The Hedgehog (USA, Europe).md", 2 to "Hollow Run.md", 3 to "Brick Den.md")
        val images = listOf(
            Triple("Sonic The Hedgehog (USA, Europe).png", "u1", false),
            Triple("hollow run.JPG", "u2", true),
            Triple("brick den.txt", "u3", false),
        )
        assertEquals(mapOf(1 to "u1", 2 to "u2"), CoverNames.matchLocal(games, images))
    }

    @Test fun bundledTablesParse() {
        val dir = listOf("src/main/assets/covers", "app/src/main/assets/covers").map(::File).first { it.isDirectory }
        val t = CoverNames.Table.parse(File(dir, "md_names.tsv").readLines().asSequence(), File(dir, "mcd_names.tsv").readLines().asSequence())
        assertTrue(t.byCrc.size > 2000)
        assertEquals("Sonic The Hedgehog (USA, Europe)", t.byCrc[0xF9394E97L])
    }
}
