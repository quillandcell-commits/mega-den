package com.quillandcell.megaden.family

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DenFamilyTest {
    private val self = ThisDen.PACKAGE

    @Test
    fun neverListsItselfAndHidesUnlistedAppsInRelease() {
        assertTrue(DenFamily.siblingsOf(self, showUnlisted = true).none { it.packageName == self })
        assertEquals(DenFamily.apps.size - 1, DenFamily.siblingsOf(self, showUnlisted = true).size)
        assertEquals(DenFamily.apps.filter { it.listed && it.packageName != self }, DenFamily.siblingsOf(self))
    }

    @Test
    fun cartridgeDenIsLiveAndShownInRelease() {
        assertTrue(DenFamily.siblingsOf(self).any { it.packageName == "com.quillandcell.cartridgeden" })
        assertTrue(com.quillandcell.megaden.den.DenFamily.APPS.first { it.key == "cartden" }.listed)
        assertTrue(DenFamily.siblingsOf(self).any { it.packageName == "com.quillandcell.dsden" })
        assertTrue(com.quillandcell.megaden.den.DenFamily.APPS.first { it.key == "dsden" }.listed)
    }

    @Test
    fun wholeDenFamilyIsShownInRelease() {
        assertEquals(8, DenFamily.apps.size)
        assertEquals(8, com.quillandcell.megaden.den.DenFamily.APPS.size)
        val shown = DenFamily.siblingsOf(self).map { it.packageName }.toSet()
        for (pkg in listOf("com.quillandcell.cartridgeden", "com.quillandcell.dsden", "com.quillandcell.eightbitden", "com.quillandcell.bitden",
                "com.quillandcell.den64", "com.quillandcell.discden", "com.quillandcell.portableden")) {
            assertTrue("$pkg should be shown", pkg in shown)
        }
        assertTrue(com.quillandcell.megaden.den.DenFamily.APPS.all { it.listed })
    }

    @Test
    fun familyIsConsistent() {
        assertTrue("this app must be in the family", DenFamily.byPackage(self) != null)
        assertEquals(DenFamily.apps.size, DenFamily.apps.map { it.packageName }.toSet().size)
        val allExt = DenFamily.apps.flatMap { it.extensions }
        assertEquals("an extension may belong to one app only", allExt.size, allExt.toSet().size)
        assertTrue(allExt.none { it in setOf("zip", "7z", "bin", "iso", "rar") })
        // Trademark rule: no console brand names in what the family shows.
        val shown = DenFamily.apps.joinToString(" ") { "${it.name} ${it.badge} ${it.tagline}" }.lowercase()
        listOf("nintendo", "snes", "playstation", "sony", "game boy", "nes ", "sega", "genesis", "mega drive", "megadrive").forEach {
            assertFalse("\"$it\" must not appear: $shown", it in shown)
        }
    }

    @Test
    fun findsTheSisterAppForAFile() {
        assertEquals("com.quillandcell.cartridgeden", DenFamily.siblingFor("Quest (USA).GBA", self)?.packageName)
        assertEquals("com.quillandcell.discden", DenFamily.siblingFor("Disc 1.cue", self)?.packageName)
        assertEquals("com.quillandcell.den64", DenFamily.siblingFor("kart.z64", self)?.packageName)
        assertEquals("com.quillandcell.bitden", DenFamily.siblingFor("Chrono.sfc", self)?.packageName)
        assertEquals("com.quillandcell.eightbitden", DenFamily.siblingFor("Quest.nes", self)?.packageName)
        assertEquals("com.quillandcell.portableden", DenFamily.siblingFor("Quest.cso", self)?.packageName)
        assertNull("shared with disc systems", DenFamily.siblingFor("Quest.iso", self))
        assertNull(DenFamily.siblingFor("Sonic.md", self)) // our own files
        assertNull(DenFamily.siblingFor("Streets.GEN", self))
        assertNull(DenFamily.siblingFor("Disc.bin", self)) // ambiguous: never counted
        assertNull(DenFamily.siblingFor("game.zip", self))
        assertNull(DenFamily.siblingFor("README", self))
    }

    @Test
    fun countsRoundTripAndSkipJunk() {
        val counts = mapOf("com.quillandcell.dsden" to 3, "com.quillandcell.cartridgeden" to 14)
        assertEquals(counts, DenFamily.decodeCounts(DenFamily.encodeCounts(counts)))
        assertEquals(emptyMap<String, Int>(), DenFamily.decodeCounts(null))
        assertEquals(mapOf("a" to 2), DenFamily.decodeCounts("a=2;b=x;=4;c=0;;d"))
    }

    @Test
    fun storeLinksNameTheTargetAndTheSender() {
        val ds = DenFamily.byPackage("com.quillandcell.dsden")!!
        assertEquals(
            "market://details?id=com.quillandcell.dsden&referrer=utm_source%3Dmegaden%26utm_medium%3Dden_family",
            DenFamily.marketUri(ds, self),
        )
        assertTrue(DenFamily.webUri(ds, self).startsWith("https://play.google.com/store/apps/details?id=com.quillandcell.dsden&"))
    }
}
