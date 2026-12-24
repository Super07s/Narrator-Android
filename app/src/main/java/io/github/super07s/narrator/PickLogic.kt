package io.github.super07s.narrator

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A word found on the screen, in screen pixels. */
data class Word(val t: String, val x: Float, val y: Float, val w: Float, val h: Float, val line: Int) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
}

/** Where each word sits in the text that is read out. */
data class Span(val a: Int, var b: Int, val id: Int)

class LineBox(val li: Int, val ids: List<Int>, val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
    val cy get() = (y0 + y1) / 2
    val h get() = max(1f, y1 - y0)
}

/**
 * Picking words off the screen: the same rules as Narrator for PC.
 * Kept free of Android classes so it can be tested on its own.
 */
object PickLogic {

    fun lineBoxes(words: List<Word>, lines: List<List<Int>>): Map<Int, LineBox> {
        val out = HashMap<Int, LineBox>()
        for (ids in lines) {
            if (ids.isEmpty()) continue
            val li = words[ids[0]].line
            var x0 = Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            for (i in ids) {
                val w = words[i]
                x0 = min(x0, w.x); y0 = min(y0, w.y)
                x1 = max(x1, w.x + w.w); y1 = max(y1, w.y + w.h)
            }
            out[li] = LineBox(li, ids.sortedBy { words[it].x }, x0, y0, x1, y1)
        }
        return out
    }

    /** Lines in reading order: top to bottom, left to right on the same row. */
    fun ordered(lines: Collection<LineBox>): List<Int> {
        val rows = ArrayList<MutableList<LineBox>>()
        val rowCy = ArrayList<Float>()
        for (l in lines.sortedBy { it.cy }) {
            val last = rows.lastOrNull()
            if (last != null && abs(l.cy - rowCy.last()) < min(l.h, last.minOf { it.h }) * 0.5f) last.add(l)
            else {
                rows.add(mutableListOf(l))
                rowCy.add(l.cy)
            }
        }
        val out = ArrayList<Int>()
        for (r in rows) for (l in r.sortedBy { it.x0 }) out.addAll(l.ids)
        return out
    }

    /**
     * Every word from one word to another, staying in the same column, so a
     * side panel next to the text isn't read out in the middle of it.
     */
    fun rangeIds(words: List<Word>, boxes: Map<Int, LineBox>, s: Int, e: Int): List<Int> {
        val a = boxes[words[s].line] ?: return listOf(s)
        val b = boxes[words[e].line] ?: return listOf(s)
        val colX0 = min(a.x0, b.x0)
        val colX1 = max(a.x1, b.x1)
        val tol = max(a.h, b.h) * 2
        val top = min(a.y0, b.y0)
        val bottom = max(a.y1, b.y1)
        fun inColumn(l: LineBox): Boolean {
            if (l.x0 >= colX0 - tol && l.x0 <= colX1) return true
            val over = min(l.x1, colX1) - max(l.x0, colX0)
            return over > 0 && over / max(1f, min(l.x1 - l.x0, colX1 - colX0)) >= 0.6f
        }
        val lines = boxes.values.filter { it.cy >= top - 1 && it.cy <= bottom + 1 && (it === a || it === b || inColumn(it)) }
        val flat = ordered(lines)
        var i = flat.indexOf(s)
        var j = flat.indexOf(e)
        if (i < 0 || j < 0) return listOf(s)
        if (i > j) i = j.also { j = i }
        return flat.subList(i, j + 1).toList()
    }

    /** The words whose middles are inside a box, in reading order. */
    fun boxIds(words: List<Word>, boxes: Map<Int, LineBox>, x0: Float, y0: Float, x1: Float, y1: Float): List<Int> {
        val left = min(x0, x1); val right = max(x0, x1)
        val top = min(y0, y1); val bottom = max(y0, y1)
        val inside = HashSet<Int>()
        words.forEachIndexed { i, w -> if (w.cx in left..right && w.cy in top..bottom) inside.add(i) }
        val lines = inside.map { words[it].line }.toSet().mapNotNull { boxes[it] }
        return ordered(lines).filter { it in inside }
    }

    /** The word under a finger, allowing for fingers being less exact than a mouse. */
    fun wordAt(words: List<Word>, boxes: Map<Int, LineBox>, px: Float, py: Float, slop: Float): Int {
        var best = -1
        var bestD = Float.MAX_VALUE
        words.forEachIndexed { i, w ->
            val l = boxes[w.line]
            val y0 = min(w.y, l?.y0 ?: w.y) - slop
            val y1 = max(w.y + w.h, l?.y1 ?: (w.y + w.h)) + slop
            if (py < y0 || py > y1) return@forEachIndexed
            val dx = when {
                px < w.x -> w.x - px
                px > w.x + w.w -> px - (w.x + w.w)
                else -> 0f
            }
            if (dx > max(slop, (l?.h ?: w.h) * 0.8f)) return@forEachIndexed
            val d = dx * 4 + abs(py - w.cy)
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    /** Words in reading order -> the text to read, and where each word is in it. */
    fun compose(words: List<Word>, ids: List<Int>): Pair<String, List<Span>> {
        val text = StringBuilder()
        val map = ArrayList<Span>()
        var prev: Word? = null
        for (id in ids) {
            val w = words[id]
            val p = prev
            if (p != null) {
                var sep = " "
                if (w.line != p.line) {
                    val lh = max(max(p.h, w.h), 1f)
                    val gap = w.y - (p.y + p.h)
                    if (gap > lh * 1.1f) sep = "\n"
                    // a word broken across two lines: "re-" + "member"
                    if (p.t.length > 1 && p.t.endsWith("-") && p.t[p.t.length - 2].isLetter() && w.t.firstOrNull()?.isLowerCase() == true) {
                        text.setLength(text.length - 1)
                        map.last().b -= 1
                        sep = ""
                    }
                }
                text.append(sep)
            }
            val a = text.length
            text.append(w.t)
            map.add(Span(a, text.length, id))
            prev = w
        }
        return text.toString() to map
    }
}
