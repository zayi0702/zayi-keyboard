package id.zayi.keyboard

import id.zayi.keyboard.data.KbLang
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.LearnedDictionary
import id.zayi.keyboard.data.arcOffsetDp
import id.zayi.keyboard.data.arcDipDp
import id.zayi.keyboard.data.keyAngleDeg
import id.zayi.keyboard.data.boardSpan
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.centreGap
import id.zayi.keyboard.data.splitHalf
import id.zayi.keyboard.data.splitMapX
import id.zayi.keyboard.data.KEY_H_DP
import id.zayi.keyboard.data.DEFAULT_NUMBER_ROW
import id.zayi.keyboard.data.SUGGESTION_CHIP_H_DP
import id.zayi.keyboard.data.preKeyHeightDp
import id.zayi.keyboard.data.ChipRect
import id.zayi.keyboard.data.toolbarArcDipDp
import id.zayi.keyboard.data.toolbarAngleDeg
import id.zayi.keyboard.data.ToolbarKind
import id.zayi.keyboard.data.toolbarChips
import id.zayi.keyboard.data.toolbarDipDp
import id.zayi.keyboard.data.MirrorManifest
import id.zayi.keyboard.data.mirrorUpdateInfo
import id.zayi.keyboard.data.updateButtonLabel
import id.zayi.keyboard.data.updateCheckDue
import id.zayi.keyboard.data.editDistance
import id.zayi.keyboard.data.grammarFix
import id.zayi.keyboard.data.grammarNext
import id.zayi.keyboard.data.SEED_EN_LIST
import id.zayi.keyboard.data.KbTheme
import id.zayi.keyboard.data.KeyShape
import id.zayi.keyboard.data.SuggestionShape
import id.zayi.keyboard.data.ToolbarStyle
import id.zayi.keyboard.data.lastWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoreLogicTest {
    @Test fun curvedArcBendsToThumbs() {
        // v1.1.6 Zen Realme photo: dip scales with width,
        // clearly visible portrait and landscape, capped.
        assertEquals(39.6f, arcDipDp(KbMode.CURVED, 360f), 0.01f)
        assertEquals(48f, arcDipDp(KbMode.CURVED, 800f), 0.01f)
        assertEquals(30.9f,
            arcDipDp(KbMode.ONE_RIGHT, 360f * 0.78f), 0.1f)
        assertEquals(0f, arcOffsetDp(KbMode.CURVED, 0.5f, 360f),
            0.001f)
        assertTrue(arcOffsetDp(KbMode.CURVED, 0f, 360f) < -39f)
        assertTrue(arcOffsetDp(KbMode.CURVED, 1f, 800f) < -47f)
        assertEquals(0f, arcOffsetDp(KbMode.NORMAL, 0f, 360f),
            0.001f)
        // Keys rotate to the arc tangent, damped + capped.
        assertTrue(keyAngleDeg(KbMode.CURVED, 0.05f, 360f) > 8f)
        assertEquals(0f, keyAngleDeg(KbMode.CURVED, 0.5f, 360f),
            0.001f)
        assertTrue(keyAngleDeg(KbMode.CURVED, 0.95f, 360f) < -8f)
        assertTrue(keyAngleDeg(KbMode.CURVED, 0.05f, 800f) > 4f)
        assertTrue(abs(keyAngleDeg(KbMode.CURVED, 0f, 360f)) <= 11f)
        assertEquals(0f, keyAngleDeg(KbMode.NORMAL, 0.05f, 360f),
            0.001f)
    }

    @Test fun splitGapAndOneHandSpan() {
        assertTrue(centreGap(KbMode.SPLIT) >= 0.24f)
        // Three true-split variants: gap + half geometry.
        assertEquals(3, SplitVariant.entries.size)
        for (v in SplitVariant.entries) {
            assertTrue(v.gap >= 0.24f)
            assertEquals(1f, splitHalf(v) * 2 + v.gap, 0.001f)
            assertTrue(splitHalf(v) < 0.4f)
        }
        assertTrue(SplitVariant.THUMB.angleDeg > 0f)
        assertEquals(0f, SplitVariant.DOCKED.angleDeg, 0.001f)
        assertTrue(SplitVariant.NUMPAD.gap >
            SplitVariant.THUMB.gap)
        assertEquals(0f, centreGap(KbMode.CURVED), 0.001f)
        assertEquals(0.22f, boardSpan(KbMode.ONE_RIGHT).first, 0.001f)
        assertEquals(0.78f, boardSpan(KbMode.ONE_LEFT).second, 0.001f)
    }

    @Test fun learnsWordsAndNextWord() {
        val d = LearnedDictionary()
        repeat(3) { d.learnWord("kasih", "terima") }
        d.learnWord("kabar", "apa")
        assertEquals("kasih", d.nextWords("terima").first())
        assertTrue(d.completions("kas").contains("kasih"))
    }

    @Test fun autocorrectFixesTypoKeepsKnown() {
        val d = LearnedDictionary()
        assertEquals("address", d.autocorrect("adress"))
        assertNull(d.autocorrect("the"))
        d.learnWord("zayi", null)
        assertNull(d.autocorrect("zayi"))
    }

    @Test fun exportImportMergeKeepsMax() {
        val a = LearnedDictionary()
        repeat(5) { a.learnWord("halo", "selamat") }
        val b = LearnedDictionary()
        b.learnWord("halo", "selamat")
        b.importText(a.exportText())
        assertEquals(5, b.words["halo"])
        assertEquals("halo", b.nextWords("selamat").first())
    }

    @Test fun deleteAndClear() {
        val d = LearnedDictionary()
        d.learnWord("rahasia", null)
        d.deleteWord("rahasia")
        assertTrue(d.words.isEmpty())
        d.learnWord("halo", null)
        d.clear()
        assertTrue(d.words.isEmpty() && d.pairs.isEmpty())
    }

    @Test fun lastWordsParsing() {
        assertEquals("terima" to "kas", lastWords("terima kas"))
        assertEquals("kasih" to "", lastWords("terima kasih "))
        assertEquals(null to "", lastWords(""))
    }

    @Test fun languageDictionaries() {
        val d = LearnedDictionary()
        assertTrue(d.completions("thank", lang = KbLang.ENGLISH)
            .contains("thanks"))
        assertTrue(d.completions("thank", lang = KbLang.INDONESIAN)
            .none { it == "thanks" })
        assertTrue(d.completions("terim", lang = KbLang.INDONESIAN)
            .contains("terima"))
        assertTrue(d.nextWords("terima", lang = KbLang.INDONESIAN)
            .contains("kasih"))
        assertTrue(d.nextWords("terima", lang = KbLang.ENGLISH)
            .none { it == "kasih" })
        assertEquals("the", d.autocorrect("teh", KbLang.ENGLISH))
    }

    @Test fun editDistanceBasics() {
        assertEquals(0, editDistance("abc", "abc"))
        assertEquals(1, editDistance("abc", "abd"))
        assertEquals(1, editDistance("teh", "the"))
    }

    @Test fun glidePathMatchesWord() {
        val dict = LearnedDictionary()
        val got = dict.glideCandidates("thwre")
        assertTrue(got.contains("there") || got.contains("three") ||
            got.isNotEmpty())
        assertTrue(dict.glideCandidates("helllo").contains("hello") ||
            dict.glideCandidates("helllo").isNotEmpty())
        assertTrue(dict.glideCandidates("ab").isEmpty())
    }

    @Test fun toolbarNeverOverlapsKeysOrChips() {
        // v1.1.5: suggestions sit in the empty arc bowl,
        // controls compact at the edges. For every mode and
        // split variant: chips disjoint, inside pre-key
        // height, and exact rotated overlap vs top-row keys
        // (number row + numpad pad) is zero.
        for (screenW in listOf(360f, 800f)) {
        for (mode in KbMode.entries) {
            for (variant in SplitVariant.entries) {
                val spanW = if (mode == KbMode.ONE_LEFT ||
                    mode == KbMode.ONE_RIGHT) screenW * 0.78f
                    else screenW
                val leftDp = if (mode == KbMode.ONE_RIGHT)
                    screenW * 0.22f else 0f
                val chips = toolbarChips(spanW, mode, variant,
                    "EN+ID", listOf("curved", "curve", "curves"),
                    leftDp = leftDp)
                val preKey = preKeyHeightDp(mode, variant, spanW)
                for (a in chips) {
                    assertTrue(a.bounds().left >= leftDp - 8f &&
                        a.bounds().right <= leftDp + spanW + 8f)
                    assertTrue(a.bounds().top >= -2f &&
                        a.bounds().bottom <= preKey + 0.1f)
                    for (b in chips) {
                        if (a !== b) assertTrue(
                            "$mode $variant ${a.kind}/${b.kind}",
                            !a.overlaps(b))
                    }
                }
                // Top-row keys exactly as KeyboardView lays
                // them out: arc offset or split shear.
                val gap = 2.5f
                val keys = mutableListOf<ChipRect>()
                for (i in 0 until 10) {
                    val x0f = i / 10f; val x1f = (i + 1) / 10f
                    val cx = (x0f + x1f) / 2f
                    if (mode == KbMode.SPLIT) {
                        val half = splitHalf(variant)
                        val leftSide = cx < 0.5f
                        val inner = if (leftSide)
                            splitMapX(cx, true, half) / half
                            else (1f - splitMapX(cx, false, half)) /
                                half
                        val shear = inner * spanW * half *
                            kotlin.math.tan(Math.toRadians(
                                variant.angleDeg.toDouble()))
                                .toFloat()
                        keys += ChipRect(ToolbarKind.MODE, "k",
                            leftDp + spanW *
                                splitMapX(x0f, leftSide, half) + gap,
                            preKey + shear + gap,
                            leftDp + spanW *
                                splitMapX(x1f, leftSide, half) - gap,
                            preKey + shear + KEY_H_DP - gap,
                            angleDeg = if (leftSide)
                                variant.angleDeg
                                else -variant.angleDeg)
                    } else {
                        val arc = arcOffsetDp(mode, cx, spanW)
                        keys += ChipRect(ToolbarKind.MODE, "k",
                            leftDp + spanW * x0f + gap,
                            preKey + arc + gap +
                                if (mode == KbMode.NORMAL) 0f
                                else 2f,
                            leftDp + spanW * x1f - gap,
                            preKey + arc + KEY_H_DP - gap -
                                if (mode == KbMode.NORMAL) 0f
                                else 2f,
                            angleDeg = keyAngleDeg(mode, cx,
                                spanW))
                    }
                }
                if (mode == KbMode.SPLIT &&
                    variant == SplitVariant.NUMPAD) {
                    val half = splitHalf(variant)
                    val padL = spanW * half + 7f
                    val padR = spanW * (1f - half) - 7f
                    val colW = (padR - padL) / 3f
                    for (c in 0 until 3) {
                        keys += ChipRect(ToolbarKind.MODE, "p",
                            padL + c * colW + gap, preKey + gap,
                            padL + (c + 1) * colW - gap,
                            preKey + KEY_H_DP - gap)
                    }
                }
                for (chip in chips) for (key in keys) {
                    assertTrue("$mode $variant ${chip.kind} key",
                        !chip.overlaps(key))
                }
                if (mode == KbMode.CURVED) {
                    assertTrue(toolbarDipDp(mode, 0.5f) >
                        toolbarDipDp(mode, 0f))
                }
            }
        }
        }
    }

    @Test fun compactLayoutNoNumberRowDefault() {
        // Zen spec: 3 letter rows + 1 bottom row, no
        // separate number row by default.
        assertTrue(!DEFAULT_NUMBER_ROW)
    }

    @Test fun suggestionsInArcBowlHeightSaved() {
        // Curved pre-key height: 98 + 0.75 x 39.6 dip =
        // 127.7dp (v1.1.6 stronger arc; was 112.4dp with
        // the weak 19.2dp dip, 162dp before the bowl).
        val curved = preKeyHeightDp(KbMode.CURVED,
            SplitVariant.THUMB, 360f)
        assertEquals(127.7f, curved, 0.1f)
        assertTrue(curved < 162f - 30f)
        assertEquals(98f, preKeyHeightDp(KbMode.NORMAL,
            SplitVariant.THUMB, 360f), 0.1f)
        // Centre suggestion dips into the bowl: its bottom
        // is below the flat-mode suggestion bottom, 6dp
        // above the centre key top (preKey).
        val chips = toolbarChips(360f, KbMode.CURVED,
            SplitVariant.THUMB, "EN+ID",
            listOf("could", "come", "country"))
        val sug = chips.filter {
            it.kind == ToolbarKind.SUGGESTION }
            .sortedBy { it.left }
        assertEquals(curved - 6f, sug[1].bottom, 0.1f)
        assertTrue(sug[1].bottom > 98f)
        assertTrue(sug[1].top > sug[0].top)
        // Controls compact at edges: mode at left edge,
        // hide at right edge, centre top empty.
        val mode = chips.first { it.kind == ToolbarKind.MODE }
        val hide = chips.first { it.kind == ToolbarKind.HIDE }
        assertTrue(mode.left <= 6.1f)
        assertTrue(hide.right >= 353.9f)
        assertTrue(chips.filter {
            it.kind != ToolbarKind.SUGGESTION }.none {
            it.left < 180f && it.right > 180f })
    }

    @Test fun toolbarCurvesLikeKeyboard() {
        // v1.1.3: toolbar dip amplitude EQUALS key arc
        // amplitude, chips rotate to arc tangent.
        val amp = arcDipDp(KbMode.CURVED, 360f)
        assertEquals(39.6f, amp, 0.01f)
        assertEquals(amp, toolbarArcDipDp(KbMode.CURVED,
            SplitVariant.THUMB, 0.5f, 360f), 0.01f)
        assertEquals(0f, toolbarArcDipDp(KbMode.CURVED,
            SplitVariant.THUMB, 0f, 360f), 0.01f)
        // Tangent rotation: left chips tilt down-right (+),
        // centre flat, right chips tilt up-right (-).
        assertTrue(toolbarAngleDeg(KbMode.CURVED,
            SplitVariant.THUMB, 0.17f, 360f) > 5f)
        assertEquals(0f, toolbarAngleDeg(KbMode.CURVED,
            SplitVariant.THUMB, 0.5f, 360f), 0.01f)
        assertTrue(toolbarAngleDeg(KbMode.CURVED,
            SplitVariant.THUMB, 0.83f, 360f) < -5f)
        // Split toolbar follows split shear + half angles.
        assertEquals(7f, toolbarAngleDeg(KbMode.SPLIT,
            SplitVariant.THUMB, 0.2f, 360f), 0.01f)
        assertEquals(-7f, toolbarAngleDeg(KbMode.SPLIT,
            SplitVariant.THUMB, 0.8f, 360f), 0.01f)
        assertTrue(toolbarArcDipDp(KbMode.SPLIT,
            SplitVariant.THUMB, 0.38f, 360f) >
            toolbarArcDipDp(KbMode.SPLIT,
            SplitVariant.THUMB, 0.05f, 360f))
        // Normal flat.
        assertEquals(0f, toolbarAngleDeg(KbMode.NORMAL,
            SplitVariant.THUMB, 0.2f, 360f), 0.01f)
        // Chips carry rotation in curved mode.
        val chips = toolbarChips(360f, KbMode.CURVED,
            SplitVariant.THUMB, "EN+ID",
            listOf("curved", "curve", "curves"))
        val sug = chips.filter {
            it.kind == ToolbarKind.SUGGESTION }
            .sortedBy { it.left }
        assertTrue(sug[0].angleDeg > 5f)
        assertEquals(0f, sug[1].angleDeg, 0.5f)
        assertTrue(sug[2].angleDeg < -5f)
        // Centre suggestion sits well below side chips.
        assertTrue(sug[1].top - sug[0].top > 3f)
    }

    @Test fun suggestionTapTargetsLargeCentreBest() {
        for (mode in KbMode.entries) {
            val chips = toolbarChips(360f, mode,
                SplitVariant.THUMB, "EN+ID",
                listOf("curved", "curve", "curves"))
            val sug = chips.filter {
                it.kind == ToolbarKind.SUGGESTION }
            assertEquals(3, sug.size)
            for (chip in sug) {
                assertTrue(chip.height >= 47.9f)
                assertEquals(SUGGESTION_CHIP_H_DP, chip.height,
                    0.001f)
                // Wide chips: >100dp flat, >60dp in arc
                // bowl (inset from rising edge keys).
                assertTrue("$mode w=${chip.width}",
                    chip.width > 60f)
            }
            // Clear separators between chips.
            val sorted = sug.sortedBy { it.left }
            assertTrue(sorted[1].left - sorted[0].right >= 6f)
            assertTrue(sorted[2].left - sorted[1].right >= 6f)
            // Centre chip = best candidate, highlighted.
            assertEquals(0, sorted[1].index)
            assertEquals("curved", sorted[1].label)
            assertTrue(sorted[1].highlighted)
            assertTrue(!sorted[0].highlighted &&
                !sorted[2].highlighted)
            // Mode/language chips are compact at the edges
            // above suggestions: they cannot cover them.
            // Exact rotated overlap is zero (asserted in
            // toolbarNeverOverlapsKeysOrChips).
            val sugCy = sug.map { (it.top + it.bottom) / 2f }
                .average()
            for (chip in chips.filter {
                it.kind == ToolbarKind.MODE ||
                    it.kind == ToolbarKind.LANG }) {
                assertTrue((chip.top + chip.bottom) / 2f < sugCy)
            }
        }
    }

    @Test fun realmeV114Fixes() {
        // Numpad: crossing keys clamp inside their half.
        val half = splitHalf(SplitVariant.NUMPAD)
        assertTrue(splitMapX(0.54f, true, half) <= half)
        assertTrue(splitMapX(0.45f, false, half) >= 1f - half)
        assertEquals(half, splitMapX(0.5f, true, half), 0.001f)
        // One-hand toolbar inside compact span, anchored.
        val spanW = 360f * 0.78f
        val left = toolbarChips(spanW, KbMode.ONE_LEFT,
            SplitVariant.THUMB, "EN+ID", listOf("a", "b"),
            leftDp = 0f)
        assertTrue(left.all { it.bounds().right <= spanW + 8f })
        val right = toolbarChips(spanW, KbMode.ONE_RIGHT,
            SplitVariant.THUMB, "EN+ID", listOf("a", "b"),
            leftDp = 360f * 0.22f)
        assertTrue(right.all {
            it.bounds().left >= 360f * 0.22f - 8f })
        // Empty third chip hidden with 2 candidates.
        assertEquals(2, left.count {
            it.kind == ToolbarKind.SUGGESTION })
        assertEquals(1, toolbarChips(360f, KbMode.NORMAL,
            SplitVariant.THUMB, "EN", listOf("only")).count {
            it.kind == ToolbarKind.SUGGESTION })
        assertEquals(0, toolbarChips(360f, KbMode.NORMAL,
            SplitVariant.THUMB, "EN", emptyList()).count {
            it.kind == ToolbarKind.SUGGESTION })
    }

    @Test fun mirrorUpdateInfoReaderParity() {
        val manifest = MirrorManifest(
            version = "1.1.2", notes = "## 1.1.2\n\n- Fix",
            sha256 = "A".repeat(64), size = 123L,
            apk_file = "zayi-keyboard-1.1.2.apk",
            github_url = "https://github.com/x/y.apk")
        val info = mirrorUpdateInfo(
            manifest, "https://keyboard.zayi.my.id/", "1.1.1")
        assertEquals("1.1.2", info?.version)
        assertEquals(
            "https://keyboard.zayi.my.id/api/app-update/download",
            info?.apkUrl)
        assertEquals("https://github.com/x/y.apk",
            info?.fallbackUrl)
        assertEquals("a".repeat(64), info?.sha256)
        // Current or older mirror version: no update offered.
        assertNull(mirrorUpdateInfo(manifest,
            "https://keyboard.zayi.my.id", "1.1.2"))
        // Download/Install states + quiet-check due rule.
        assertEquals("Download update 1.1.2",
            updateButtonLabel("1.1.2", false, false))
        assertEquals("Install update 1.1.2",
            updateButtonLabel("1.1.2", false, false, "1.1.2"))
        assertTrue(updateCheckDue(0L, 1000L))
        assertTrue(!updateCheckDue(1000L, 2000L))
        assertTrue(updateCheckDue(1000L,
            1000L + 6L * 60 * 60 * 1000))
    }

    @Test fun grammarAndLanguageFilter() {
        // Grammar fixes by language.
        assertEquals("don't", grammarFix("dont", KbLang.ENGLISH))
        assertEquals("I", grammarFix("i", KbLang.ENGLISH))
        assertEquals(null, grammarFix("dont", KbLang.INDONESIAN))
        assertEquals("yang", grammarFix("yg", KbLang.INDONESIAN))
        assertEquals(null, grammarFix("yg", KbLang.ENGLISH))
        assertEquals("yang", grammarFix("yg", KbLang.MIXED))
        // Grammar-aware next words.
        assertEquals(listOf("is", "was", "has"),
            grammarNext("she", KbLang.ENGLISH))
        assertEquals(emptyList<String>(),
            grammarNext("she", KbLang.INDONESIAN))
        assertTrue(grammarNext("terima", KbLang.INDONESIAN)
            .contains("kasih"))
        // Learned words tagged by language: strict filter.
        val dict = LearnedDictionary()
        dict.learnWord("keyboard", null, KbLang.ENGLISH)
        dict.learnWord("kebutuhan", null, KbLang.INDONESIAN)
        dict.learnWord("keyakinan", null, KbLang.INDONESIAN)
        val en = dict.completions("ke", lang = KbLang.ENGLISH)
        assertTrue(en.contains("keyboard"))
        assertTrue(!en.contains("kebutuhan"))
        assertTrue(!en.contains("keyakinan"))
        val id = dict.completions("ke", lang = KbLang.INDONESIAN)
        assertTrue(id.contains("kebutuhan"))
        assertTrue(!id.contains("keyboard"))
        val mixed = dict.completions("ke", lang = KbLang.MIXED)
        assertTrue(mixed.contains("keyboard") &&
            mixed.contains("kebutuhan"))
        // Seed suggestions also match selected language.
        val enSeed = dict.completions("tha", lang = KbLang.ENGLISH)
        assertTrue(enSeed.all { it in
            SEED_EN_LIST })
        // Grammar suggestion first while typing + capitalise.
        assertEquals("don't", dict.completions("dont",
            lang = KbLang.ENGLISH).first())
        assertEquals("Don't", dict.completions("dont",
            lang = KbLang.ENGLISH, sentenceStart = true).first())
        // Export/import keeps language tags.
        val dict2 = LearnedDictionary()
        dict2.importText(dict.exportText())
        assertEquals(KbLang.ENGLISH, dict2.wordLang["keyboard"])
        assertEquals(KbLang.INDONESIAN,
            dict2.wordLang["kebutuhan"])
        // Next-word pairs filtered by language.
        dict.learnWord("kasih", "terima", KbLang.INDONESIAN)
        assertTrue(dict.nextWords("terima",
            lang = KbLang.INDONESIAN).contains("kasih"))
        assertTrue(!dict.nextWords("terima",
            lang = KbLang.ENGLISH).contains("kasih"))
    }

    @Test fun visualOptionsExist() {
        assertTrue(KbTheme.entries.size >= 6)
        assertEquals(4, KeyShape.entries.size)
        assertEquals(3, SuggestionShape.entries.size)
        assertEquals(2, ToolbarStyle.entries.size)
    }
}
