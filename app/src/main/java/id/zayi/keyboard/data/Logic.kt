package id.zayi.keyboard.data

import kotlin.math.abs

enum class KbMode(val label: String, val short: String) {
    NORMAL("Normal", "Normal"), CURVED("Curved", "Curved"),
    SPLIT("Split", "Split"),
    ONE_LEFT("One hand left", "Left"),
    ONE_RIGHT("One hand right", "Right"),
}

enum class KbPage { LETTERS, SYMBOLS, SYMBOLS2, EMOJI, CLIPBOARD }

/** Dictionary language for suggestions and autocorrect. */
enum class KbLang(val label: String, val short: String) {
    ENGLISH("English", "EN"),
    INDONESIAN("Indonesian", "ID"),
    MIXED("English + Indonesian", "EN+ID"),
}

val LETTER_ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
val NUMBER_ROW = "1234567890"
val SYMBOL_ROWS = listOf("1234567890", "@#\$%&-_=+/", "*\"':;!?()")
val SYMBOL2_ROWS = listOf("~`|^\\{}[]", "€£¥¢©®™°•", "…—–«»‹›")
val EMOJI_ROWS = listOf(
    "😀😁😂🤣😊😍😘😎🤔😴",
    "👍👎👏🙏💪🔥❤️💯🎉✨",
    "😢😭😡🥺😱🤯🥳😇🤗🫡",
    "🍜🍚🍗🍔🍕🍟🍰☕🍺🥤",
)

val LONG_PRESS: Map<Char, String> = mapOf(
    'a' to "àáâäãåæ", 'e' to "èéêë", 'i' to "ìíîï", 'o' to "òóôöõø",
    'u' to "ùúûü", 'n' to "ñ", 'c' to "ç", 's' to "ß",
    'q' to "1", 'w' to "2", 'e' to "èéêë3", 'r' to "4", 't' to "5",
    'y' to "6", 'u' to "ùúûü7", 'i' to "ìíîï8", 'o' to "òóôöõø9",
    'p' to "0", '.' to ",!?;:", ',' to ".!?;:",
)

/**
 * Vertical arc offset (fraction of key height) for a key at
 * horizontal fraction x (0..1) in curved/split modes. Centre
 * keys sit lower, thumb-side keys rise: rows bend to thumbs.
 */
fun arcOffset(mode: KbMode, x: Float): Float = when (mode) {
    KbMode.CURVED -> {
        val d = abs(x - 0.5f) * 2f
        -(d * d) * 0.55f
    }
    // Split uses per-half shear + key rotation in the view.
    KbMode.SPLIT -> 0f
    // One-hand keeps a gentle curve, compact like FLKB.
    KbMode.ONE_LEFT, KbMode.ONE_RIGHT -> {
        val d = abs(x - 0.5f) * 2f
        -(d * d) * 0.30f
    }
    else -> 0f
}

/** Board horizontal span as fractions of screen width. */
fun boardSpan(mode: KbMode): Pair<Float, Float> = when (mode) {
    KbMode.ONE_LEFT -> 0f to 0.78f
    KbMode.ONE_RIGHT -> 0.22f to 1f
    else -> 0f to 1f
}

/**
 * True-split variants, from SwiftKey evidence (REA 2026-12-08):
 * mode-switcher icons full/thumb/one-handed/float, dex enums
 * SPLIT_DOCKED / SPLIT_FULLSCREEN, NUMPAD_THUMB_LAYOUT string,
 * Microsoft docs: Thumb = split halves at screen edges,
 * central numpad option for thumb layout. Own geometry.
 */
enum class SplitVariant(val label: String, val short: String,
    val gap: Float, val angleDeg: Float) {
    // Thumb: angled halves, clear empty centre gap.
    THUMB("Thumb split", "Thumb", 0.24f, 7f),
    // Docked: straight halves docked to edges, widest gap.
    DOCKED("Docked split", "Docked", 0.30f, 0f),
    // Numpad: angled halves, number pad fills the centre.
    NUMPAD("Numpad split", "Numpad", 0.32f, 4f),
}

/** Half width fraction for a split variant. */
fun splitHalf(v: SplitVariant): Float = (1f - v.gap) / 2f

/** Centre gap fraction for split mode. */
fun centreGap(mode: KbMode): Float = if (mode == KbMode.SPLIT) 0.24f else 0f

// ---------- learning dictionary ----------

/**
 * On-device personal dictionary. Words and next-word pairs
 * with counts. Serialised as simple lines for export/import:
 * "w<TAB>word<TAB>count" and "p<TAB>prev<TAB>next<TAB>count".
 */
class LearnedDictionary {
    val words = mutableMapOf<String, Int>()
    val pairs = mutableMapOf<String, MutableMap<String, Int>>()

    fun learnWord(word: String, prev: String?) {
        val w = word.lowercase().trim()
        if (w.length < 2 || !w.all { it.isLetter() || it == '\'' }) return
        words[w] = (words[w] ?: 0) + 1
        val p = prev?.lowercase()?.trim().orEmpty()
        if (p.isNotEmpty()) {
            val m = pairs.getOrPut(p) { mutableMapOf() }
            m[w] = (m[w] ?: 0) + 1
        }
        // Keep the store bounded: drop rarest when huge.
        if (words.size > 20000) {
            words.entries.sortedBy { it.value }.take(2000)
                .forEach { words.remove(it.key) }
        }
    }

    fun completions(prefix: String, limit: Int = 3,
        lang: KbLang = KbLang.MIXED): List<String> {
        val p = prefix.lowercase()
        if (p.isEmpty()) return emptyList()
        val learned = words.entries
            .filter { it.key.startsWith(p) && it.key != p }
            .sortedByDescending { it.value }
            .map { it.key }
        val seed = seedWords(lang).filter { it.startsWith(p) && it != p }
        return (learned + seed).distinct().take(limit)
    }

    fun nextWords(prev: String, limit: Int = 3,
        lang: KbLang = KbLang.MIXED): List<String> {
        val p = prev.lowercase().trim()
        val fromPairs = pairs[p]?.entries
            ?.sortedByDescending { it.value }?.map { it.key }
            .orEmpty()
        val common = COMMON_NEXT[p].orEmpty()
            .filter { it in seedWords(lang) }
        return (fromPairs + common).distinct().take(limit)
    }

    /** Best autocorrect candidate, or null to keep as typed. */
    fun autocorrect(word: String,
        lang: KbLang = KbLang.MIXED): String? {
        val w = word.lowercase()
        if (w.length < 3) return null
        val seeds = seedWords(lang)
        if (words.containsKey(w) || w in seeds) return null
        val pool = (words.keys + seeds).distinct()
        var best: String? = null
        var bestScore = Int.MAX_VALUE
        for (cand in pool) {
            if (abs(cand.length - w.length) > 2) continue
            val d = editDistance(w, cand)
            if (d > 2) continue
            val rank = seeds.indexOf(cand)
                .let { if (it < 0) 5000 else it }
            val score = d * 100000 +
                abs(cand.length - w.length) * 10000 + rank -
                (words[cand] ?: 0).coerceAtMost(50) * 100
            if (score < bestScore) {
                bestScore = score; best = cand
            }
        }
        return best
    }

    /**
     * Glide typing: path is letters touched while sliding.
     * Candidate must start/end with path ends and its letters
     * appear in order along the path (subsequence match).
     */
    fun glideCandidates(path: String, limit: Int = 3,
        lang: KbLang = KbLang.MIXED): List<String> {
        val p = path.lowercase().filter { it.isLetter() }
        if (p.length < 3) return emptyList()
        fun subseq(word: String): Boolean {
            var i = 0
            for (c in p) if (i < word.length && word[i] == c) i++
            return i == word.length
        }
        val seeds = seedWords(lang)
        val pool = (words.keys + seeds).distinct()
        return pool.filter { w ->
            w.length >= 2 && w.first() == p.first() &&
                w.last() == p.last() && subseq(w)
        }.sortedWith(compareByDescending<String> {
            words[it] ?: 0
        }.thenBy { seeds.indexOf(it).let { i -> if (i < 0) 9999 else i } }
            .thenByDescending { it.length }).take(limit)
    }

    fun deleteWord(word: String) {
        words.remove(word.lowercase())
        pairs.values.forEach { it.remove(word.lowercase()) }
        pairs.remove(word.lowercase())
    }

    fun clear() { words.clear(); pairs.clear() }

    fun exportText(): String = buildString {
        appendLine("# Zayi Keyboard learned words")
        words.entries.sortedByDescending { it.value }
            .forEach { appendLine("w\t${it.key}\t${it.value}") }
        pairs.forEach { (prev, nexts) ->
            nexts.forEach { (next, count) ->
                appendLine("p\t$prev\t$next\t$count")
            }
        }
    }

    fun importText(text: String): Int {
        var added = 0
        text.lineSequence().forEach { line ->
            val parts = line.split("\t")
            when {
                parts.size == 3 && parts[0] == "w" -> {
                    val count = parts[2].toIntOrNull() ?: 1
                    val w = parts[1].lowercase()
                    words[w] = maxOf(words[w] ?: 0, count); added++
                }
                parts.size == 4 && parts[0] == "p" -> {
                    val count = parts[3].toIntOrNull() ?: 1
                    val m = pairs.getOrPut(parts[1].lowercase()) {
                        mutableMapOf()
                    }
                    val next = parts[2].lowercase()
                    m[next] = maxOf(m[next] ?: 0, count); added++
                }
            }
        }
        return added
    }
}

/** Edit distance with adjacent transposition costing 1 (teh→the). */
fun editDistance(a: String, b: String): Int {
    val dp = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) dp[i][0] = i
    for (j in 0..b.length) dp[0][j] = j
    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(
                dp[i - 1][j] + 1, dp[i][j - 1] + 1,
                dp[i - 1][j - 1] + cost,
            )
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] &&
                a[i - 2] == b[j - 1]) {
                dp[i][j] = minOf(dp[i][j], dp[i - 2][j - 2] + 1)
            }
        }
    }
    return dp[a.length][b.length]
}

/** Words before cursor from text, last two tokens. */
fun lastWords(text: String): Pair<String?, String> {
    val tokens = text.split(Regex("[^\\p{L}']+"))
        .filter { it.isNotEmpty() }
    val current = if (text.isNotEmpty() &&
        (text.last().isLetter() || text.last() == '\'')
    ) tokens.lastOrNull().orEmpty() else ""
    val prev = when {
        current.isNotEmpty() -> tokens.getOrNull(tokens.size - 2)
        else -> tokens.lastOrNull()
    }
    return prev to current
}

val COMMON_NEXT: Map<String, List<String>> = mapOf(
    "i" to listOf("am", "will", "have"),
    "thank" to listOf("you"),
    "terima" to listOf("kasih"),
    "selamat" to listOf("pagi", "siang", "malam"),
    "apa" to listOf("kabar", "yang"),
    "saya" to listOf("mau", "sudah", "akan"),
    "aku" to listOf("mau", "sudah", "lagi"),
    "good" to listOf("morning", "night", "luck"),
    "see" to listOf("you"),
    "how" to listOf("are", "is"),
)

val SEED_EN_LIST: List<String> = (
    "the of and a to in is you that it he was for on are as with his they i " +
    "at be this have from or one had by word but not what all were we when " +
    "your can said there use an each which she do how their if will up other " +
    "about out many then them these so some her would make like him into time " +
    "has look two more write go see number no way could people my than first " +
    "water been call who oil its now find long down day did get come made may " +
    "part over new sound take only little work know place year live me back " +
    "give most very after thing our just name good sentence man think say " +
    "great where help through much before line right too mean old any same " +
    "tell boy follow came want show also around form three small set put end " +
    "does another well large must big even such because turn here why ask " +
    "went men read need land different home us move try kind hand picture " +
    "again change off play spell air away animal house point page letter " +
    "mother answer found study still learn should world high every near add " +
    "food between own below country plant last school father keep tree never " +
    "start city earth eye light thought head under story saw left few while " +
    "along might close something seem next hard open example begin life always " +
    "those both paper together got group often run morning night today tomorrow " +
    "please thank thanks hello sorry yes okay really much love happy birthday " +
    "phone message call later soon meeting work home office money price buy " +
    "sell order delivery address payment bank account password email"
    ).split(" ")
val SEED_ID_LIST: List<String> = (
    "yang dan di ke dari ini itu dengan untuk tidak ada akan saya aku kamu " +
    "dia kami kita mereka bisa sudah juga atau karena tapi kalau jadi lebih " +
    "sangat hanya saja lagi masih harus mau ingin tahu seperti setelah sebelum " +
    "tentang antara sampai oleh pada dalam luar atas bawah depan belakang " +
    "hari ini besok kemarin sekarang nanti pagi siang sore malam selamat " +
    "terima kasih apa kabar baik bagus benar salah ya oke siap maaf tolong " +
    "makan minum tidur bangun kerja rumah kantor sekolah jalan pergi pulang " +
    "datang lihat dengar bicara bilang tanya jawab beli jual harga uang " +
    "bayar kirim terima pesan telepon nomor alamat nama orang anak ibu bapak " +
    "teman keluarga cinta suka senang sedih marah takut capek lapar haus " +
    "sakit sehat dokter obat nasi ayam ikan sayur buah kopi teh air " +
    "mobil motor sepeda kereta pesawat kota desa negara bahasa inggris " +
    "indonesia belajar mengajar membaca menulis buku film musik lagu " +
    "main game menang kalah cepat lambat besar kecil banyak sedikit semua " +
    "setiap beberapa pertama kedua terakhir baru lama muda tua cantik tampan"
    ).split(" ")
val SEED_WORD_LIST: List<String> = SEED_EN_LIST + SEED_ID_LIST
val SEED_WORDS: Set<String> = SEED_WORD_LIST.toSet()

fun seedWords(lang: KbLang): List<String> = when (lang) {
    KbLang.ENGLISH -> SEED_EN_LIST
    KbLang.INDONESIAN -> SEED_ID_LIST
    KbLang.MIXED -> SEED_WORD_LIST
}
