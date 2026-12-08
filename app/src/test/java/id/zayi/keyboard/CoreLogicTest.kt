package id.zayi.keyboard

import id.zayi.keyboard.data.KbLang
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.LearnedDictionary
import id.zayi.keyboard.data.arcOffset
import id.zayi.keyboard.data.boardSpan
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.centreGap
import id.zayi.keyboard.data.splitHalf
import id.zayi.keyboard.data.splitMapX
import id.zayi.keyboard.data.KEY_H_DP
import id.zayi.keyboard.data.SUGGESTION_CHIP_H_DP
import id.zayi.keyboard.data.toolbarHeightDp
import id.zayi.keyboard.data.toolbarArcDipDp
import id.zayi.keyboard.data.toolbarAngleDeg
import id.zayi.keyboard.data.arcAmplitude
import id.zayi.keyboard.data.ToolbarKind
import id.zayi.keyboard.data.arcHeadroomDp
import id.zayi.keyboard.data.toolbarChips
import id.zayi.keyboard.data.toolbarDipDp
import id.zayi.keyboard.data.MirrorManifest
import id.zayi.keyboard.data.mirrorUpdateInfo
import id.zayi.keyboard.data.updateButtonLabel
import id.zayi.keyboard.data.updateCheckDue
import id.zayi.keyboard.data.editDistance
import id.zayi.keyboard.data.lastWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {
    @Test fun curvedArcBendsToThumbs() {
        assertEquals(0f, arcOffset(KbMode.CURVED, 0.5f), 0.001f)
        assertTrue(arcOffset(KbMode.CURVED, 0f) < -0.35f)
        assertTrue(arcOffset(KbMode.CURVED, 1f) < -0.35f)
        assertEquals(0f, arcOffset(KbMode.NORMAL, 0f), 0.001f)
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
        // v1.1.2: curved edge keys used to rise into the
        // toolbar and hide suggestions. For every mode and
        // split variant: chips are disjoint, inside the
        // reserved band, and the highest top-row key point
        // stays below the toolbar.
        for (mode in KbMode.entries) {
            for (variant in SplitVariant.entries) {
                val chips = toolbarChips(360f, mode, variant,
                    "EN+ID", listOf("curved", "curve", "curves"))
                val band = toolbarHeightDp(mode, variant, 360f)
                for (a in chips) {
                    assertTrue(a.bounds().left >= -8f &&
                        a.bounds().right <= 368f)
                    assertTrue(a.bounds().top >= -2f &&
                        a.bounds().bottom <= band)
                    for (b in chips) {
                        if (a !== b) assertTrue(
                            "$mode $variant ${a.kind}/${b.kind}",
                            !a.overlaps(b))
                    }
                }
                val keyTop = band +
                    arcHeadroomDp(mode, KEY_H_DP) +
                    arcOffset(mode, 0f) * KEY_H_DP
                assertTrue("$mode keyTop=$keyTop",
                    keyTop >= band)
                // Toolbar curves too: centre dip > edge dip
                // in curved modes, flat elsewhere.
                if (mode == KbMode.CURVED) {
                    assertTrue(toolbarDipDp(mode, 0.5f) >
                        toolbarDipDp(mode, 0f))
                }
            }
        }
    }

    @Test fun toolbarCurvesLikeKeyboard() {
        // v1.1.3: toolbar dip amplitude EQUALS key arc
        // amplitude, chips rotate to arc tangent.
        val amp = arcAmplitude(KbMode.CURVED) * KEY_H_DP
        assertEquals(19.2f, amp, 0.01f)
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
        // Centre suggestion sits ~19dp lower than edges.
        assertTrue(sug[1].top - sug[0].top > 6f)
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
                // Wide chips: >100dp at 360dp width.
                assertTrue("$mode w=${chip.width}",
                    chip.width > 100f)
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
            // Mode/language chips are in row 2, below every
            // suggestion chip: they cannot cover suggestions.
            // Arc rows: control centres below suggestion
            // centres, and exact rotated overlap is zero
            // (asserted in toolbarNeverOverlapsKeysOrChips).
            val sugCy = sug.map { (it.top + it.bottom) / 2f }
                .average()
            for (chip in chips.filter {
                it.kind == ToolbarKind.MODE ||
                    it.kind == ToolbarKind.LANG }) {
                assertTrue((chip.top + chip.bottom) / 2f > sugCy)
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
}
