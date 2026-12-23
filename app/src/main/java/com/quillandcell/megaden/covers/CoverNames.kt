package com.quillandcell.megaden.covers

import java.net.URLEncoder

/**
 * Turns a game into the names its box art goes by in the libretro-thumbnails collection, and
 * pairs games with pictures the player already keeps on their device. Pure Kotlin (unit-tested).
 *
 * Name lists (assets/covers, built by tools/gen_covernames.py from libretro-database, CC BY-SA 4.0):
 *  - md_names.tsv: CRC32 of the cartridge data -> No-Intro name. Exact, so it's tried first.
 *  - mcd_names.tsv: Redump names of CD games (matched by a cleaned-up file name).
 *  - sms_names.tsv, gg_names.tsv, sg_names.tsv: CRC32 -> No-Intro name for the 8-bit systems
 *    (same format as md_names.tsv; each has its own libretro-thumbnails collection).
 */
object CoverNames {
    const val CART_REPO = "Sega_-_Mega_Drive_-_Genesis"
    const val CD_REPO = "Sega_-_Mega-CD_-_Sega_CD"
    const val SMS_REPO = "Sega_-_Master_System_-_Mark_III"
    const val GG_REPO = "Sega_-_Game_Gear"
    const val SG_REPO = "Sega_-_SG-1000"
    private const val BASE = "https://raw.githubusercontent.com/libretro-thumbnails/"

    /** Cover-able picture files on the player's own storage. */
    val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")

    class Table(
        val byCrc: Map<Long, String>,
        cartNames: Collection<String>,
        cdNames: Collection<String>,
    ) {
        internal val cartByKey: Map<String, List<String>> = cartNames.groupBy(::looseKey)
        internal val cdByKey: Map<String, List<String>> = cdNames.groupBy(::looseKey)
        internal val cartExact: Map<String, String> = cartNames.associateBy { it.lowercase() }
        internal val cdExact: Map<String, String> = cdNames.associateBy { it.lowercase() }

        companion object {
            val EMPTY = Table(emptyMap(), emptyList(), emptyList())

            /** Parses md_names.tsv ("CRC<TAB>name") and mcd_names.tsv (one name per line). */
            fun parse(cartLines: Sequence<String>, cdLines: Sequence<String>): Table {
                val byCrc = HashMap<Long, String>()
                for (line in cartLines) {
                    if (line.isBlank() || line.startsWith("#")) continue
                    val tab = line.indexOf('\t')
                    if (tab != 8) continue
                    val crc = line.substring(0, 8).toLongOrNull(16) ?: continue
                    byCrc.putIfAbsent(crc, line.substring(tab + 1).trim())
                }
                val cd = cdLines.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.trim() }.toList()
                return Table(byCrc, byCrc.values.toSet(), cd)
            }
        }
    }

    /**
     * Names to try, best first (at most 3, so at most 3 image requests per game).
     * @param crc the cartridge's CRC32 (ignored for CD games, whose IDs aren't Redump checksums)
     */
    fun candidates(table: Table, crc: Long, isCd: Boolean, fileName: String, displayTitle: String, headerTitle: String?): List<String> {
        val out = LinkedHashSet<String>()
        if (!isCd) table.byCrc[crc and 0xFFFFFFFFL]?.let(out::add)
        val exact = if (isCd) table.cdExact else table.cartExact
        val byKey = if (isCd) table.cdByKey else table.cartByKey
        val base = fileName.substringBeforeLast('.').trim()
        exact[base.lowercase()]?.let(out::add) // already a No-Intro / Redump name
        for (title in listOfNotNull(base, displayTitle, headerTitle)) {
            val key = looseKey(title)
            if (key.length < 2) continue
            byKey[key]?.let { names -> best(names)?.let(out::add) }
        }
        return out.filter { it.isNotBlank() }.take(3)
    }

    /** "Revenge of Shinobi, The (USA, Europe) [!]" -> "revengeofshinobi". Case, tags, "The" and punctuation ignored. */
    fun looseKey(name: String): String {
        var s = name.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").lowercase().trim()
        s = s.replace('_', ' ').replace("&", " and ")
        s = s.removeSuffix(", the").trim()
        s = s.replace(Regex(""",\s*the(\s+-|\s*$)"""), "$1")
        if (s.startsWith("the ")) s = s.removePrefix("the ")
        return s.filter { it.isLetterOrDigit() }
    }

    /** Of several releases with the same title, the one most players would recognise. */
    internal fun best(names: List<String>): String? = names.minWithOrNull(compareBy({ rank(it) }, { it.length }, { it }))

    private fun rank(name: String): Int {
        val tags = Regex("""\(([^)]*)\)""").findAll(name).map { it.groupValues[1].lowercase() }.toList()
        var r = when {
            tags.any { it == "usa, europe" || it == "usa, europe, brazil" } -> 0
            tags.any { it == "usa" } -> 1
            tags.any { it == "world" } -> 2
            tags.any { it.startsWith("usa") } -> 3
            tags.any { it == "europe" || it.startsWith("europe") } -> 4
            tags.any { it.startsWith("japan") } -> 6
            else -> 5
        }
        if (tags.any { t -> listOf("beta", "proto", "demo", "sample", "pirate", "program").any { t.startsWith(it) } }) r += 20
        if (tags.any { it.startsWith("rev ") }) r += 1
        return r
    }

    /** libretro-thumbnails replaces these characters with '_' in its file names. */
    fun thumbnailName(name: String): String = name.replace(Regex("""[&*/:`<>?\\|"]"""), "_")

    /** HTTPS address of a game's box art. The game's name is the only information in it. */
    fun url(name: String, isCd: Boolean): String = url(name, if (isCd) CD_REPO else CART_REPO)

    /** [repo]: one of the *_REPO collections (one per console). */
    fun url(name: String, repo: String): String =
        BASE + repo + "/master/Named_Boxarts/" +
            URLEncoder.encode(thumbnailName(name), "UTF-8").replace("+", "%20") + ".png"

    fun isImage(fileName: String) = fileName.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    /**
     * Pairs games with the player's own pictures, by name: "Some Game (USA).md" matches
     * "Some Game (USA).png" next to it or in a "covers" folder, and also "Some Game.jpg"
     * (tags in brackets ignored). Exact names win over loose ones; pictures in a folder named
     * "covers" win over others with the same name.
     * @param images (file name, uri, in a "covers" folder?)
     * @return game key -> image uri
     */
    fun <K> matchLocal(games: List<Pair<K, String>>, images: List<Triple<String, String, Boolean>>): Map<K, String> {
        val exact = HashMap<String, String>()
        val loose = HashMap<String, String>()
        for ((name, uri, _) in images.sortedByDescending { it.third }) {
            if (!isImage(name)) continue
            exact.putIfAbsent(name.substringBeforeLast('.').trim().lowercase(), uri)
            looseKey(name.substringBeforeLast('.')).takeIf { it.length >= 2 }?.let { loose.putIfAbsent(it, uri) }
        }
        val out = HashMap<K, String>()
        for ((key, fileName) in games) {
            val base = fileName.substringBeforeLast('.').trim()
            val hit = exact[base.lowercase()] ?: looseKey(base).takeIf { it.length >= 2 }?.let { loose[it] }
            if (hit != null) out[key] = hit
        }
        return out
    }
}
