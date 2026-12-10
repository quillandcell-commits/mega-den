package com.quillandcell.megaden.cheats

import org.junit.Assert.assertEquals
import org.junit.Test

class CheatFilesTest {
    @Test
    fun retroArchCht() {
        val text = """
            cheats = 3

            cheat0_desc = "Infinite lives"
            cheat0_code = "ACLA-ATD4"
            cheat0_enable = true

            cheat1_desc = "Max rings"
            cheat1_code = "FFFE20:0099+AJ9T-AA2T"
            cheat1_enable = false

            cheat2_desc = "Broken"
            cheat2_code = "not a code"
            cheat2_enable = false
        """.trimIndent()
        val r = CheatFiles.parse(text.toByteArray())
        assertEquals(listOf(
            CheatFiles.Entry("Infinite lives", "ACLA-ATD4", true),
            CheatFiles.Entry("Max rings", "FFFE20:0099+AJ9T-AA2T", false),
        ), r.entries)
        assertEquals(1, r.skipped)
    }

    @Test
    fun gensKegaPatFiles() {
        val text = "# Sonic cheats\nACLA-ATD4\tInfinite lives\nFFFE20:0099\tMax rings\nRFAA-A6VR Level select\n\nnonsense line here\n"
        val r = CheatFiles.parse(text.toByteArray())
        assertEquals(listOf(
            CheatFiles.Entry("Infinite lives", "ACLA-ATD4", false),
            CheatFiles.Entry("Max rings", "FFFE20:0099", false),
            CheatFiles.Entry("Level select", "RFAA-A6VR", false),
        ), r.entries)
        assertEquals(1, r.skipped)
    }

    @Test
    fun junkIsIgnored() {
        assertEquals(0, CheatFiles.parse("hello world".toByteArray()).entries.size)
        assertEquals(0, CheatFiles.parse(ByteArray(0)).entries.size)
    }
}
