package com.quillandcell.megaden.rom

/**
 * Turns the many ways Mega Drive games were dumped into plain ROM bytes (what the core and
 * [MdHeader] expect). Pure Kotlin, unit-tested.
 *
 *  * .smd (Super Magic Drive): 512-byte header, then 16 KB blocks holding the odd bytes in the
 *    first 8 KB and the even bytes in the second ("interleaved").
 *  * .md (Multi Game Doctor 2): the whole file's odd bytes, then all its even bytes.
 *  * byte-swapped dumps ("ESAGM GE ARDVI E" at $100).
 *  * a stray 512-byte copier header in front of an otherwise plain .bin / .gen.
 *
 * Every conversion is only kept if it produces "SEGA" in the header, so a plain ROM that merely
 * happens to have a .smd name is left alone.
 */
object RomNormalizer {

    enum class Layout { PLAIN, SMD_INTERLEAVED, MGD_INTERLEAVED, BYTE_SWAPPED, COPIER_HEADER }

    class Result(val bytes: ByteArray, val layout: Layout)

    private const val SMD_HEADER = 512
    private const val SMD_BLOCK = 16 * 1024

    private fun hasSega(rom: ByteArray, at: Int = 0x100): Boolean {
        if (rom.size < at + 16) return false
        val s = String(rom, at, 16, Charsets.ISO_8859_1)
        return s.contains("SEGA")
    }

    fun normalize(data: ByteArray, fileName: String = ""): Result {
        val ext = RomFormats.extensionOf(fileName)
        if (hasSega(data) && ext != "smd") return Result(data, Layout.PLAIN)

        if (looksLikeSmd(data, ext)) {
            val d = deinterleaveSmd(data)
            if (hasSega(d)) return Result(d, Layout.SMD_INTERLEAVED)
        }
        if (hasSega(data)) return Result(data, Layout.PLAIN)  // a plain ROM named .smd
        if (data.size >= 0x200 && hasSega(byteSwap(data))) return Result(byteSwap(data), Layout.BYTE_SWAPPED)
        if (data.size % SMD_BLOCK == SMD_HEADER && hasSega(data, 0x100 + SMD_HEADER)) {
            return Result(data.copyOfRange(SMD_HEADER, data.size), Layout.COPIER_HEADER)
        }
        if (data.size % 2 == 0 && data.size >= 0x400) {
            val d = deinterleaveMgd(data)
            if (hasSega(d)) return Result(d, Layout.MGD_INTERLEAVED)
        }
        return Result(data, Layout.PLAIN)
    }

    /** SMD signature: 512-byte header with $AA $BB at offset 8 (or a .smd name), 16 KB blocks. */
    fun looksLikeSmd(data: ByteArray, ext: String): Boolean {
        if (data.size < SMD_HEADER + SMD_BLOCK || (data.size - SMD_HEADER) % SMD_BLOCK != 0) return false
        val signature = (data[8].toInt() and 0xFF) == 0xAA && (data[9].toInt() and 0xFF) == 0xBB
        return signature || ext == "smd"
    }

    fun deinterleaveSmd(data: ByteArray): ByteArray {
        val blocks = (data.size - SMD_HEADER) / SMD_BLOCK
        val out = ByteArray(blocks * SMD_BLOCK)
        val half = SMD_BLOCK / 2
        for (b in 0 until blocks) {
            val src = SMD_HEADER + b * SMD_BLOCK
            val dst = b * SMD_BLOCK
            for (i in 0 until half) {
                out[dst + i * 2 + 1] = data[src + i]          // first half: odd bytes
                out[dst + i * 2] = data[src + half + i]       // second half: even bytes
            }
        }
        return out
    }

    fun deinterleaveMgd(data: ByteArray): ByteArray {
        val half = data.size / 2
        val out = ByteArray(data.size)
        for (i in 0 until half) {
            out[i * 2 + 1] = data[i]
            out[i * 2] = data[half + i]
        }
        return out
    }

    fun byteSwap(data: ByteArray): ByteArray {
        val out = data.copyOf()
        var i = 0
        while (i + 1 < out.size) {
            val t = out[i]; out[i] = out[i + 1]; out[i + 1] = t
            i += 2
        }
        return out
    }
}
