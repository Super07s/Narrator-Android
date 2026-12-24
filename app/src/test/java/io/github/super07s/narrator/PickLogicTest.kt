package io.github.super07s.narrator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PickLogicTest {

    // A chat column (x 300..900) with a side menu on the left (x 20..200).
    private val words = ArrayList<Word>()
    private val lines = ArrayList<List<Int>>()

    private fun line(y: Float, x: Float, vararg ws: String) {
        val li = lines.size
        var cx = x
        val ids = ArrayList<Int>()
        for (t in ws) {
            ids.add(words.size)
            val w = t.length * 10f
            words.add(Word(t, cx, y, w, 16f, li))
            cx += w + 8
        }
        lines.add(ids)
    }

    init {
        line(40f, 20f, "Stories")
        line(40f, 300f, "The", "sea", "of", "clouds", "dissolved.")
        line(64f, 20f, "Characters")
        line(64f, 300f, "Behind", "you,", "the", "walls", "re-")
        line(88f, 300f, "mained", "standing.")
        line(130f, 300f, "Ahead,", "the", "road", "wound", "west.")
        line(130f, 20f, "Settings")
    }

    private val boxes get() = PickLogic.lineBoxes(words, lines)
    private fun id(t: String) = words.indexOfFirst { it.t == t }
    private fun text(ids: List<Int>) = PickLogic.compose(words, ids).first

    @Test
    fun rangeStaysInTheColumn() {
        val ids = PickLogic.rangeIds(words, boxes, id("Behind"), id("west."))
        val t = text(ids)
        assertTrue(t.startsWith("Behind you,"))
        assertTrue(t.endsWith("west."))
        assertFalse("side menu must not be read", t.contains("Characters") || t.contains("Settings"))
    }

    @Test
    fun backwardsPickWorks() {
        assertEquals(PickLogic.rangeIds(words, boxes, id("Behind"), id("west.")), PickLogic.rangeIds(words, boxes, id("west."), id("Behind")))
    }

    @Test
    fun hyphenatedWordIsJoinedAndParagraphsBreak() {
        val ids = PickLogic.rangeIds(words, boxes, id("Behind"), id("west."))
        val t = text(ids)
        assertTrue(t, t.contains("remained standing."))
        assertTrue(t, t.contains("standing.\nAhead,"))
    }

    @Test
    fun spansPointAtTheWords() {
        val ids = PickLogic.rangeIds(words, boxes, id("The"), id("dissolved."))
        val (t, spans) = PickLogic.compose(words, ids)
        assertEquals("The sea of clouds dissolved.", t)
        for (s in spans) assertEquals(words[s.id].t, t.substring(s.a, s.b))
    }

    @Test
    fun boxPicksOnlyWordsInside() {
        val t = text(PickLogic.boxIds(words, boxes, 290f, 120f, 950f, 160f))
        assertEquals("Ahead, the road wound west.", t)
    }

    @Test
    fun fingerFindsTheNearestWord() {
        val w = words[id("clouds")]
        assertEquals(id("clouds"), PickLogic.wordAt(words, boxes, w.cx, w.y - 6, 24f))
        assertEquals(-1, PickLogic.wordAt(words, boxes, 260f, 300f, 24f))
    }
}
