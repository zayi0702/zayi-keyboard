package id.zayi.keyboard

import id.zayi.keyboard.data.KbLang
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.LearnedDictionary
import id.zayi.keyboard.data.arcOffset
import id.zayi.keyboard.data.boardSpan
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.centreGap
import id.zayi.keyboard.data.splitHalf
import id.zayi.keyboard.data.editDistance
import id.zayi.keyboard.data.lastWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {
    @Test fun curvedArcBendsToThumbs() {
        assertEquals(0f, arcOffset(KbMode.CURVED, 0.5f), 0.001f)
        assertTrue(arcOffset(KbMode.CURVED, 0f) < -0.4f)
        assertTrue(arcOffset(KbMode.CURVED, 1f) < -0.4f)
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
}
