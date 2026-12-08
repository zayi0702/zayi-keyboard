package id.zayi.keyboard.data

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.tan

enum class KbMode(val label: String, val short: String) {
    NORMAL("Normal", "Normal"), CURVED("Curved", "Curved"),
    SPLIT("Split", "Split"),
    ONE_LEFT("One hand left", "Left"),
    ONE_RIGHT("One hand right", "Right"),
}

enum class KbPage { LETTERS, SYMBOLS, SYMBOLS2, EMOJI, CLIPBOARD }

/** Visual options (REA Gboard/SwiftKey: many themes/shapes).
 * Plain picker in Settings > Look, with live preview. */
enum class KbTheme(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark"),
    OCEAN("Ocean"), FOREST("Forest"), SUNSET("Sunset"),
}
enum class KeyShape(val label: String) {
    ROUNDED("Rounded"), ELLIPSE("Ellipse"),
    TRAPEZIUM("Trapezium"), FLAT("Flat"),
}
enum class SuggestionShape(val label: String) {
    PILL("Pill"), ROUNDED("Rounded"), TRAPEZIUM("Trapezium"),
}
enum class ToolbarStyle(val label: String) {
    PILL("Pill"), FLAT("Flat"),
}

/** Dictionary language for suggestions and autocorrect. */
enum class KbLang(val label: String, val short: String) {
    ENGLISH("English", "EN"),
    INDONESIAN("Indonesian", "ID"),
    MIXED("English + Indonesian", "EN+ID"),
}

val LETTER_ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
val NUMBER_ROW = "1234567890"
/** Zen layout spec 2026-12-08: 3 letter rows + 1 bottom
 * row (space, symbol shortcut, emoji). No separate number
 * row by default; numbers via long-press or ?123 shortcut.
 * Toggle remains in settings, off by default. */
const val DEFAULT_NUMBER_ROW = false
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
 * Arc dip (dp): how far centre keys sit below edge keys.
 * v1.1.6 (Zen Realme photo: "curved not curved"): the old
 * dip was 0.40 x key height = 19.2dp at any width, with
 * unrotated keys, and read as straight rows on device,
 * worst in landscape. Dip now scales with board width,
 * capped sane: curved 39.6dp at 360dp wide, 48dp cap at
 * 800dp (landscape/tablet); one-hand 30.9dp on its 281dp
 * span at 360dp screen, 40dp cap.
 */
fun arcDipDp(mode: KbMode, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float = when (mode) {
    KbMode.CURVED -> (widthDp * 0.11f).coerceIn(36f, 48f)
    KbMode.ONE_LEFT, KbMode.ONE_RIGHT ->
        (widthDp * 0.11f).coerceIn(28f, 40f)
    else -> 0f
}

/** Vertical arc offset (dp, negative = up) for a key at
 * horizontal fraction x (0..1). Centre keys sit lower,
 * thumb-side keys rise: rows bend to thumbs. */
fun arcOffsetDp(mode: KbMode, x: Float, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float {
    val amp = arcDipDp(mode, widthDp, keyHeightDp)
    if (amp == 0f) return 0f
    val d = abs(x - 0.5f) * 2f
    return -(d * d) * amp
}

/**
 * Key rotation (degrees) following the arc tangent, damped
 * to 55% and capped at 11 degrees so labels stay readable
 * and rotated corners do not hit neighbours. Left keys
 * tilt down-right (+), centre flat, right keys up-right.
 * v1.1.6: curved keys were unrotated, half the reason the
 * arc read as straight on the Realme.
 */
fun keyAngleDeg(mode: KbMode, x: Float, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float {
    val amp = arcDipDp(mode, widthDp, keyHeightDp)
    if (amp == 0f || widthDp <= 0f) return 0f
    val slope = -4f * amp * (2f * x - 1f) / widthDp
    val tangent = Math.toDegrees(atan(slope.toDouble()))
        .toFloat()
    return (tangent * 0.55f).coerceIn(-11f, 11f)
}

/**
 * Arc rise (dp) of edge keys above the key-row base. Since
 * v1.1.5 this space is not reserved empty: suggestion chips
 * dip into the arc bowl above the centre keys (Zen photo
 * feedback), inset from the rising edge keys, so total
 * keyboard height drops while overlap stays zero.
 */
fun arcHeadroomDp(mode: KbMode, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float =
    arcDipDp(mode, widthDp, keyHeightDp)

/** Extra bottom space (dp) split shear + rotation needs. */
fun splitBottomPadDp(widthDp: Float, v: SplitVariant): Float {
    val shear = widthDp * splitHalf(v) *
        kotlin.math.tan(Math.toRadians(v.angleDeg.toDouble()))
            .toFloat()
    return shear + 6f
}

// ---------- toolbar geometry (dp, pure, unit-tested) ----------

/** Suggestion chips are 48dp tall (tap target). */
const val SUGGESTION_CHIP_H_DP = 48f
const val CONTROL_CHIP_H_DP = 36f
/** Flat-mode pre-key height: controls + suggestions. */
const val TOOLBAR_H_DP = 98f
const val KEY_H_DP = 48f

enum class ToolbarKind {
    SUGGESTION, MODE, LANG, VARIANT,
    CLIPBOARD, VOICE, SETTINGS, HIDE,
}

data class ChipRect(
    val kind: ToolbarKind,
    val label: String,
    val left: Float, val top: Float,
    val right: Float, val bottom: Float,
    /** Original suggestion index for SUGGESTION chips. */
    val index: Int = -1,
    /** Centre suggestion (best candidate) is highlighted. */
    val highlighted: Boolean = false,
    /** Rotation along the toolbar arc tangent (degrees). */
    val angleDeg: Float = 0f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    /** Axis-aligned bounds of the rotated chip. */
    fun bounds(): ChipRect {
        if (angleDeg == 0f) return this
        val rad = Math.toRadians(abs(angleDeg).toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val sn = kotlin.math.sin(rad).toFloat()
        val bw = width * c + height * sn
        val bh = width * sn + height * c
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        return ChipRect(kind, label, cx - bw / 2f, cy - bh / 2f,
            cx + bw / 2f, cy + bh / 2f, index, highlighted)
    }
    /** Rotated corners (for exact overlap tests). */
    fun corners(): List<Pair<Float, Float>> {
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val rad = Math.toRadians(angleDeg.toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val sn = kotlin.math.sin(rad).toFloat()
        return listOf(
            -width / 2f to -height / 2f, width / 2f to -height / 2f,
            width / 2f to height / 2f, -width / 2f to height / 2f,
        ).map { (dx, dy) ->
            (cx + dx * c - dy * sn) to (cy + dx * sn + dy * c)
        }
    }
    /** Exact rotated-rect overlap (separating axis test). */
    fun overlaps(o: ChipRect): Boolean {
        val polys = listOf(corners(), o.corners())
        for (poly in polys) {
            for (i in poly.indices) {
                val (x1, y1) = poly[i]
                val (x2, y2) = poly[(i + 1) % poly.size]
                val ax = -(y2 - y1); val ay = x2 - x1
                fun proj(p: List<Pair<Float, Float>>) =
                    p.map { it.first * ax + it.second * ay }
                val pa = proj(polys[0]); val pb = proj(polys[1])
                if (pa.max() <= pb.min() || pb.max() <= pa.min())
                    return false
            }
        }
        return true
    }
}

/**
 * Suggestion chips in the empty arc space (v1.1.5, Zen
 * photo feedback: "why not put the suggestion word on
 * empty space?"). Curved keys leave a bowl above the
 * centre keys: edge keys rise, centre keys sit low. The
 * three suggestion chips now sit IN that bowl, inset from
 * the rising edge keys, centre chip lowest and highlighted,
 * side chips higher following the arc, each rotated to the
 * arc tangent. Controls are compact clusters at the left
 * and right edges above them, centre top left empty.
 * Split: chips dip toward the empty centre gap. One-hand:
 * same inside the compact span. Normal/Docked: flat.
 * Pre-key height curved 127.7dp at 360dp width (was 162dp
 * with reserved band + headroom): about 50dp shorter.
 */
fun toolbarArcDipDp(mode: KbMode, variant: SplitVariant,
    x: Float, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float = when (mode) {
    KbMode.CURVED, KbMode.ONE_LEFT, KbMode.ONE_RIGHT -> {
        val amp = arcDipDp(mode, widthDp, keyHeightDp)
        val d = abs(x - 0.5f) * 2f
        (1f - d * d) * amp
    }
    KbMode.SPLIT -> {
        val half = splitHalf(variant)
        val maxDip = widthDp * half *
            tan(Math.toRadians(variant.angleDeg.toDouble()))
                .toFloat()
        val inner = if (x < 0.5f) (x / half).coerceAtMost(1f)
            else ((1f - x) / half).coerceAtMost(1f)
        inner * maxDip
    }
    KbMode.NORMAL -> 0f
}

/** Max arc dip for a mode (pre-key height sizing). */
fun toolbarMaxDipDp(mode: KbMode, variant: SplitVariant,
    widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float = when (mode) {
    KbMode.CURVED, KbMode.ONE_LEFT, KbMode.ONE_RIGHT ->
        arcDipDp(mode, widthDp, keyHeightDp)
    KbMode.SPLIT -> widthDp * splitHalf(variant) *
        tan(Math.toRadians(variant.angleDeg.toDouble()))
            .toFloat()
    KbMode.NORMAL -> 0f
}

/** Chip rotation: tangent angle of the arc. */
fun toolbarAngleDeg(mode: KbMode, variant: SplitVariant,
    x: Float, widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float = when (mode) {
    KbMode.CURVED, KbMode.ONE_LEFT, KbMode.ONE_RIGHT -> {
        // dip(x) = A(1-(2x-1)^2); slope dy/dx in dp/dp.
        val amp = arcDipDp(mode, widthDp, keyHeightDp)
        val slope = -4f * amp * (2f * x - 1f) / widthDp
        Math.toDegrees(atan(slope.toDouble())).toFloat()
            .coerceIn(-12f, 12f)
    }
    KbMode.SPLIT -> when {
        x < 0.49f -> variant.angleDeg
        x > 0.51f -> -variant.angleDeg
        else -> 0f // centre chip straddles the gap, flat
    }
    KbMode.NORMAL -> 0f
}

/**
 * Height (dp) from keyboard top to the first key-row base.
 * Flat modes: 98dp (control row + suggestion row). Arc
 * modes add only 75% of the arc dip: suggestion chips use
 * the remaining bowl space above the centre keys instead
 * of reserving the full arc as empty headroom.
 */
fun preKeyHeightDp(mode: KbMode, variant: SplitVariant,
    widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float =
    TOOLBAR_H_DP + toolbarMaxDipDp(mode, variant, widthDp,
        keyHeightDp) * 0.75f

/**
 * Toolbar band above the arc headroom, kept for callers
 * that sized the old reserved band. Chips may extend below
 * this into the arc bowl; preKeyHeightDp is the true
 * distance to the key-row base.
 */
fun toolbarHeightDp(mode: KbMode, variant: SplitVariant,
    widthDp: Float,
    keyHeightDp: Float = KEY_H_DP): Float =
    preKeyHeightDp(mode, variant, widthDp, keyHeightDp) -
        arcHeadroomDp(mode, widthDp, keyHeightDp)

/** Back-compat: centre dip at unit width. */
fun toolbarDipDp(mode: KbMode, x: Float): Float =
    toolbarArcDipDp(mode, SplitVariant.THUMB, x, 360f)

/**
 * Compact controls at the edges, suggestions in the arc
 * bowl. Row 1 (y 4..40): mode / split-style / language
 * cluster at the left edge, icon cluster at the right
 * edge, centre top empty. Row 2: three suggestion chips
 * (best candidate centre, highlighted, 48dp tall, 6dp
 * separators), inset from rising edge keys in arc modes,
 * bottoms following the arc 6dp above the key tops.
 * Empty suggestion chips are hidden (v1.1.4).
 */
fun toolbarChips(
    widthDp: Float,
    mode: KbMode,
    variant: SplitVariant,
    langLabel: String,
    suggestions: List<String>,
    leftDp: Float = 0f,
    keyHeightDp: Float = KEY_H_DP,
): List<ChipRect> {
    // widthDp = board span width; leftDp = span left edge.
    // One-hand toolbar/suggestions stay inside the compact
    // keyboard span, anchored to its side (v1.1.4 Realme).
    val pad = 6f
    val sep = 6f
    val maxDip = toolbarMaxDipDp(mode, variant, widthDp,
        keyHeightDp)
    val preKey = preKeyHeightDp(mode, variant, widthDp,
        keyHeightDp)
    val out = mutableListOf<ChipRect>()
    // Suggestions in the arc bowl. Display order puts the
    // best candidate (index 0) in the centre chip.
    val inset = if (maxDip == 0f) pad
        else maxOf(36f, widthDp * 0.13f) // clear rising edge keys (v1.1.6)
    val order = listOf(1, 0, 2)
    val sugW = (widthDp - inset * 2 - sep * 2) / 3f
    for (slot in 0 until 3) {
        val idx = order[slot]
        if (suggestions.getOrNull(idx).isNullOrEmpty()) continue
        val left = leftDp + inset + slot * (sugW + sep)
        val cx = (left - leftDp + sugW / 2f) / widthDp
        val dip = toolbarArcDipDp(mode, variant, cx, widthDp,
            keyHeightDp)
        val bottom = preKey - 6f - (maxDip - dip)
        out += ChipRect(
            ToolbarKind.SUGGESTION,
            suggestions.getOrNull(idx).orEmpty(),
            left, bottom - SUGGESTION_CHIP_H_DP,
            left + sugW, bottom,
            index = idx,
            highlighted = slot == 1,
            angleDeg = toolbarAngleDeg(mode, variant, cx,
                widthDp, keyHeightDp),
        )
    }
    // Controls: compact edge clusters, flat for readability.
    data class Seg(val kind: ToolbarKind, val label: String,
        val width: Float)
    val leftSegs = mutableListOf(
        Seg(ToolbarKind.MODE, mode.label, 72f),
    )
    if (mode == KbMode.SPLIT) {
        leftSegs += Seg(ToolbarKind.VARIANT,
            variant.short + " ▸", 61f)
    }
    leftSegs += Seg(ToolbarKind.LANG, langLabel, 54f)
    val rightSegs = listOf(
        Seg(ToolbarKind.CLIPBOARD, "📋", 38f),
        Seg(ToolbarKind.VOICE, "🎤", 38f),
        Seg(ToolbarKind.SETTINGS, "⚙", 38f),
        Seg(ToolbarKind.HIDE, "⌄", 38f),
    )
    val segs = leftSegs + rightSegs
    // Keep a centre gap; scale clusters down on narrow spans.
    val avail = widthDp - pad * 2 - sep * (segs.size - 1) - 18f
    val total = segs.sumOf { it.width.toDouble() }.toFloat()
    val scale = minOf(1f, avail / total)
    // Toolbar controls curve with the keyboard (v1.1.3
    // behaviour restored, Zen 2026-12-08 13:44: flat edge
    // controls read as "toolbar not curved"). Each control
    // chip dips toward the centre bowl and rotates to the
    // arc tangent, same arc as suggestions and keys.
    fun controlChip(seg: Seg, left: Float, w: Float): ChipRect {
        val cx = (left - leftDp + w / 2f) / widthDp
        val dip = toolbarArcDipDp(mode, variant, cx, widthDp,
            keyHeightDp)
        val top = 4f + dip * 0.45f
        return ChipRect(seg.kind, seg.label, left, top,
            left + w, top + CONTROL_CHIP_H_DP,
            angleDeg = toolbarAngleDeg(mode, variant, cx,
                widthDp, keyHeightDp))
    }
    var x = leftDp + pad
    for (seg in leftSegs) {
        val w = seg.width * scale
        out += controlChip(seg, x, w)
        x += w + sep
    }
    x = leftDp + widthDp - pad -
        rightSegs.sumOf { (it.width * scale).toDouble() }
            .toFloat() - sep * (rightSegs.size - 1)
    for (seg in rightSegs) {
        val w = seg.width * scale
        out += controlChip(seg, x, w)
        x += w + sep
    }
    return out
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

/** Map a row fraction into its split half, clamped so a
 * key crossing the centre (g/v/space on odd rows) can never
 * extend into the centre gap / numpad (v1.1.4 Realme). */
fun splitMapX(f: Float, leftSide: Boolean, half: Float): Float =
    if (leftSide) ((f / 0.5f) * half).coerceIn(0f, half)
    else (1f - half + ((f - 0.5f) / 0.5f) * half)
        .coerceIn(1f - half, 1f)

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
    /** Language tag per learned word (v1.2.0: suggestions
     * must match the selected language; Zen 2026-12-08). */
    val wordLang = mutableMapOf<String, KbLang>()
    val pairs = mutableMapOf<String, MutableMap<String, Int>>()

    /** Strict language match: tagged words only in their
     * language; untagged legacy words only when they are
     * exclusive to that language's seed list. Mixed = all. */
    fun matchesLang(word: String, lang: KbLang): Boolean {
        if (lang == KbLang.MIXED) return true
        val tag = wordLang[word]
        if (tag != null) return tag == lang || tag == KbLang.MIXED
        val inEn = word in SEED_EN_LIST
        val inId = word in SEED_ID_LIST
        return if (lang == KbLang.ENGLISH) inEn && !inId
            else inId && !inEn
    }

    fun learnWord(word: String, prev: String?,
        lang: KbLang = KbLang.MIXED) {
        val w = word.lowercase().trim()
        if (w.length < 2 || !w.all { it.isLetter() || it == '\'' }) return
        words[w] = (words[w] ?: 0) + 1
        if (lang != KbLang.MIXED) wordLang[w] = lang
        else if (w !in wordLang) {
            val inEn = w in SEED_EN_LIST
            val inId = w in SEED_ID_LIST
            if (inEn && !inId) wordLang[w] = KbLang.ENGLISH
            if (inId && !inEn) wordLang[w] = KbLang.INDONESIAN
        }
        val p = prev?.lowercase()?.trim().orEmpty()
        if (p.isNotEmpty()) {
            val m = pairs.getOrPut(p) { mutableMapOf() }
            m[w] = (m[w] ?: 0) + 1
        }
        // Keep the store bounded: drop rarest when huge.
        if (words.size > 20000) {
            words.entries.sortedBy { it.value }.take(2000)
                .forEach { words.remove(it.key)
                    wordLang.remove(it.key) }
        }
    }

    fun completions(prefix: String, limit: Int = 3,
        lang: KbLang = KbLang.MIXED,
        sentenceStart: Boolean = false): List<String> {
        val p = prefix.lowercase()
        if (p.isEmpty()) return emptyList()
        val learned = words.entries
            .filter { it.key.startsWith(p) && it.key != p &&
                matchesLang(it.key, lang) }
            .sortedByDescending { it.value }
            .map { it.key }
        val seed = seedWords(lang).filter { it.startsWith(p) && it != p }
        val grammar = grammarFix(p, lang)?.let { listOf(it) }
            .orEmpty()
        val out = (grammar + learned + seed).distinct()
            .take(limit)
        return if (sentenceStart) out.map {
            it.replaceFirstChar { c -> c.uppercaseChar() }
        } else out
    }

    fun nextWords(prev: String, limit: Int = 3,
        lang: KbLang = KbLang.MIXED): List<String> {
        val p = prev.lowercase().trim()
        val fromPairs = pairs[p]?.entries
            ?.filter { matchesLang(it.key, lang) }
            ?.sortedByDescending { it.value }?.map { it.key }
            .orEmpty()
        val common = COMMON_NEXT[p].orEmpty()
            .filter { it in seedWords(lang) }
        val grammar = grammarNext(p, lang)
        return (fromPairs + grammar + common).distinct()
            .take(limit)
    }

    /** Best autocorrect candidate, or null to keep as typed. */
    fun autocorrect(word: String,
        lang: KbLang = KbLang.MIXED): String? {
        val w = word.lowercase()
        if (w.length < 3) return null
        val seeds = seedWords(lang)
        if (words.containsKey(w) || w in seeds) return null
        val pool = (words.keys.filter {
            matchesLang(it, lang) } + seeds).distinct()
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
        val pool = (words.keys.filter {
            matchesLang(it, lang) } + seeds).distinct()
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
        wordLang.remove(word.lowercase())
        pairs.values.forEach { it.remove(word.lowercase()) }
        pairs.remove(word.lowercase())
    }

    fun clear() { words.clear(); wordLang.clear()
        pairs.clear() }

    fun exportText(): String = buildString {
        appendLine("# Zayi Keyboard learned words")
        words.entries.sortedByDescending { it.value }
            .forEach { appendLine("w\t${it.key}\t${it.value}" +
                (wordLang[it.key]?.let { l -> "\t${l.name}" }
                    .orEmpty())) }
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
                (parts.size == 3 || parts.size == 4) &&
                    parts[0] == "w" -> {
                    val count = parts[2].toIntOrNull() ?: 1
                    val w = parts[1].lowercase()
                    words[w] = maxOf(words[w] ?: 0, count); added++
                    if (parts.size == 4) runCatching {
                        wordLang[w] = KbLang.valueOf(parts[3])
                    }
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


/** Common grammar/spelling fixes, by language. Applied as
 * autocorrect with undo, and offered as first suggestion
 * while typing. EN contractions + "i" -> "I"; ID chat
 * abbreviations -> full words. */
val GRAMMAR_FIX_EN: Map<String, String> = mapOf(
    "i" to "I", "dont" to "don't", "cant" to "can't",
    "wont" to "won't", "im" to "I'm", "ive" to "I've",
"thats" to "that's", "whats" to "what's",
    "lets" to "let's", "youre" to "you're",
    "theyre" to "they're", "weve" to "we've",
    "didnt" to "didn't", "doesnt" to "doesn't",
    "isnt" to "isn't", "arent" to "aren't",
    "wasnt" to "wasn't", "werent" to "weren't",
    "havent" to "haven't", "hasnt" to "hasn't",
    "couldnt" to "couldn't", "shouldnt" to "shouldn't",
    "wouldnt" to "wouldn't", "alot" to "a lot",
    "teh" to "the", "recieve" to "receive",
    "seperate" to "separate", "occured" to "occurred",
)
val GRAMMAR_FIX_ID: Map<String, String> = mapOf(
    "yg" to "yang", "dgn" to "dengan", "utk" to "untuk",
    "krn" to "karena", "sdh" to "sudah", "blm" to "belum",
    "tdk" to "tidak", "jgn" to "jangan", "bgt" to "banget",
    "kalo" to "kalau", "udah" to "sudah",
)

/** Grammar fix for a finished/typed word, or null. */
fun grammarFix(word: String, lang: KbLang): String? {
    val w = word.lowercase()
    return when (lang) {
        KbLang.ENGLISH -> GRAMMAR_FIX_EN[w]
        KbLang.INDONESIAN -> GRAMMAR_FIX_ID[w]
        KbLang.MIXED -> GRAMMAR_FIX_EN[w] ?: GRAMMAR_FIX_ID[w]
    }
}

/** Grammar-aware next words (subject-verb agreement etc). */
fun grammarNext(prev: String, lang: KbLang): List<String> {
    val p = prev.lowercase()
    val en = when (p) {
        "i" -> listOf("am", "will", "have")
        "he", "she", "it" -> listOf("is", "was", "has")
        "they", "we", "you" -> listOf("are", "were", "have")
        "thank" -> listOf("you")
        "good" -> listOf("morning", "night", "luck")
        else -> emptyList()
    }
    val id = when (p) {
        "saya", "aku" -> listOf("mau", "sudah", "akan")
        "terima" -> listOf("kasih")
        "selamat" -> listOf("pagi", "siang", "malam")
        "apa" -> listOf("kabar", "yang")
        else -> emptyList()
    }
    return when (lang) {
        KbLang.ENGLISH -> en
        KbLang.INDONESIAN -> id
        KbLang.MIXED -> en + id
    }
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
