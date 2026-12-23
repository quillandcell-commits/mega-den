package com.quillandcell.megaden.cheats

import com.quillandcell.megaden.data.db.CheatFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheatCodesTest {
    private fun valid(input: String) = CheatCodes.parse(input) as CheatCodes.Result.Valid
    private fun invalid(input: String) = CheatCodes.parse(input) as CheatCodes.Result.Invalid

    @Test
    fun gameGenieDecodesExactlyLikeTheCore() {
        // Reference values printed by ClownMDEmu's own decoder (common/cheat.c).
        assertEquals(CheatCodes.Decoded(0x00947A, 0x0800), CheatCodes.decode("ACLA-ATD4"))
        assertEquals(CheatCodes.Decoded(0x00402E, 0x4E71), CheatCodes.decode("RFAA-A6VR"))
        assertEquals(CheatCodes.Decoded(0x003F10, 0x6002), CheatCodes.decode("AJ9T-AA2T"))
        assertEquals(CheatCodes.Decoded(0x009C76, 0x5478), CheatCodes.decode("SCRA-BJX0"))
        assertEquals(CheatCodes.Decoded(0x000000, 0x0000), CheatCodes.decode("AAAA-AAAA"))
        assertEquals(CheatCodes.Decoded(0x3B443A, 0x7C00), CheatCodes.decode("ABCD-1234"))
    }

    @Test
    fun gameGenieIsNormalisedToUpperCaseWithADash() {
        val r = valid("aj9t-aa2t")
        assertEquals(listOf("AJ9T-AA2T"), r.codes)
        assertEquals(CheatFormat.GAME_GENIE, r.format)
        assertEquals(listOf("AJ9T-AA2T"), valid("AJ9TAA2T").codes)
    }

    @Test
    fun proActionReplayForms() {
        assertEquals(listOf("FFFE10:0063"), valid("FFFE10:0063").codes)
        assertEquals(listOf("FFFE10:0063"), valid("fffe10:63").codes)
        assertEquals(listOf("FFFE10:0063"), valid("FFFE100063").codes)
        assertEquals(CheatFormat.PRO_ACTION_REPLAY, valid("FFFE10:0063").format)
        // The device's own 5+5 form: 0FA81 4E714 -> address 0FA814, value E714.
        assertEquals(listOf("0FA814:E714"), valid("0FA81 4E714").codes)
        assertEquals(CheatCodes.Decoded(0xFFFE10, 0x63), CheatCodes.decode("FFFE10:0063"))
    }

    @Test
    fun severalCodesInOneCheatMixedFormatsAreRaw() {
        val r = valid("ACLA-ATD4 + FF0001:0009\nRFAA-A6VR")
        assertEquals(listOf("ACLA-ATD4", "FF0001:0009", "RFAA-A6VR"), r.codes)
        assertEquals(CheatFormat.RAW, r.format)
        assertEquals(2, valid("ACLA-ATD4, AJ9T-AA2T").codes.size)
    }

    @Test
    fun oddAddressesOnlyForOneByteRamCodes() {
        assertEquals(listOf("FF0001:0009"), valid("FF0001:09").codes)          // RAM byte: fine
        assertTrue(invalid("FF0001:1234").message.contains("odd address"))     // RAM word at odd address
        assertTrue(invalid("000123:4E71").message.contains("odd address"))     // ROM, odd
        assertTrue(invalid("500000:0001").message.contains("outside"))         // neither ROM nor RAM
    }

    @Test
    fun rejectsJunkWithAHelpfulMessage() {
        assertTrue(invalid("IOQU-1234").message.contains("IOQU-1234"))        // I, O, Q, U aren't Game Genie letters
        assertTrue(CheatCodes.parse("   ") is CheatCodes.Result.Invalid)
        assertTrue(CheatCodes.parse("FFFE1:0063") is CheatCodes.Result.Invalid)  // 5-digit address
        assertTrue(CheatCodes.parse("hello") is CheatCodes.Result.Invalid)
    }

    @Test
    fun uiExampleCodesAreValidMegaDriveCodes() {
        val gg = CheatCodes.parse("AAAA-AAAA") as CheatCodes.Result.Valid
        assertEquals(CheatFormat.GAME_GENIE, gg.format)
        val par = CheatCodes.parse("FF0001:0000") as CheatCodes.Result.Valid
        assertEquals(CheatFormat.PRO_ACTION_REPLAY, par.format)
    }

    @Test
    fun eightBitCodes() {
        val par = CheatCodes.parse("00c0-0010", eightBit = true) as CheatCodes.Result.Valid
        assertEquals(listOf("00C0-0010"), par.codes)
        assertEquals(CheatFormat.PRO_ACTION_REPLAY, par.format)
        val gg = CheatCodes.parse("00A-12B + 00a12be6e", eightBit = true) as CheatCodes.Result.Valid
        assertEquals(listOf("00A-12B", "00A-12B-E6E"), gg.codes)
        assertEquals(CheatFormat.GAME_GENIE, gg.format)
        assertTrue(CheatCodes.parse("ACLA-ATD4", eightBit = true) is CheatCodes.Result.Invalid)
        // 8-bit codes aren't Mega Drive codes (each system checks its own formats).
        assertTrue(CheatCodes.parse("00A-12B") is CheatCodes.Result.Invalid)
    }
}
