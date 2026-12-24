package io.github.super07s.narrator

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

/** Highlight colours for each player look (the same as the extension's). */
object Looks {
    data class Look(val line: Int, val word: Int)

    private val map = mapOf(
        "classic" to Look(Color.argb(56, 242, 181, 68), Color.parseColor("#F2B544")),
        "quest" to Look(Color.argb(66, 96, 124, 255), Color.parseColor("#FFD84A")),
        "deck" to Look(Color.argb(51, 255, 90, 31), Color.parseColor("#FF5A1F")),
        "expressive" to Look(Color.argb(51, 216, 198, 255), Color.parseColor("#D8C6FF")),
        "dots" to Look(Color.argb(41, 255, 255, 255), Color.parseColor("#F2F2F2")),
    )

    fun current(): Look = map[NarratorApp.instance.store.string("theme", "classic")] ?: map.getValue("classic")
    fun alpha(c: Int, a: Float) = Color.argb((a * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))
}

private fun Context.dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

/** Draws the sentence and the word being read on top of the screen. Touches go straight through. */
class GlowView(context: Context) : View(context) {
    private var lines: List<RectF> = emptyList()
    private var word: RectF? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val loc = IntArray(2)
    private val r = context.dp(5f)

    fun show(lineRects: List<RectF>, wordRect: RectF?) {
        lines = lineRects
        word = wordRect
        invalidate()
    }

    fun clear() = show(emptyList(), null)

    override fun onDraw(c: Canvas) {
        getLocationOnScreen(loc)
        c.translate(-loc[0].toFloat(), -loc[1].toFloat())
        val look = Looks.current()
        fill.color = look.line
        val pad = context.dp(3f)
        for (l in lines) c.drawRoundRect(l.left - pad, l.top - pad, l.right + pad, l.bottom + pad, r, r, fill)
        word?.let { w ->
            val p = context.dp(2f)
            fill.color = Looks.alpha(look.word, 0.34f)
            c.drawRoundRect(w.left - p, w.top - p, w.right + p, w.bottom + p, r, r, fill)
            stroke.color = look.word
            stroke.strokeWidth = context.dp(1.5f)
            c.drawRoundRect(w.left - p, w.top - p, w.right + p, w.bottom + p, r, r, stroke)
        }
    }
}

/**
 * The "pick text off the screen" layer: a still picture of the screen with the
 * words Narrator found. Tap the first word and the last word, or drag a box.
 */
@SuppressLint("ViewConstructor")
class PickView(
    context: Context,
    private val shot: Bitmap,
    private val onDone: (List<Int>) -> Unit,
    private val onCancel: () -> Unit,
) : FrameLayout(context) {

    private var words: List<Word> = emptyList()
    private var boxes: Map<Int, LineBox> = emptyMap()
    private var ready = false
    private var failed: String? = null
    private var start = -1
    private var preview = -1
    private var done = false
    private val canvasView = Ink()
    private val hint = TextView(context)
    private val loc = IntArray(2)

    init {
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = context.dp(10f).toInt()
            setPadding(context.dp(16f).toInt(), pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = context.dp(16f)
                setColor(Color.parseColor("#1B1F2A"))
                setStroke(context.dp(1f).toInt(), Color.argb(40, 236, 230, 216))
            }
            elevation = context.dp(8f)
        }
        hint.setTextColor(Color.parseColor("#ECE6D8"))
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        hint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        bar.addView(hint, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val cancel = Button(context).apply {
            text = "Cancel"
            isAllCaps = false
            setTextColor(Color.parseColor("#ECE6D8"))
            background = GradientDrawable().apply {
                cornerRadius = context.dp(12f)
                setColor(Color.parseColor("#262C3A"))
            }
            minHeight = context.dp(40f).toInt()
            minimumHeight = context.dp(40f).toInt()
            setPadding(context.dp(16f).toInt(), 0, context.dp(16f).toInt(), 0)
            setOnClickListener { cancel() }
        }
        bar.addView(cancel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(40f).toInt()).apply { marginStart = context.dp(10f).toInt() })
        val barLp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        barLp.topMargin = context.dp(36f).toInt()
        barLp.leftMargin = context.dp(16f).toInt()
        barLp.rightMargin = context.dp(16f).toInt()
        addView(bar, barLp)
        setHint()
    }

    fun setWords(w: List<Word>, lines: List<List<Int>>, error: String?) {
        words = w
        boxes = PickLogic.lineBoxes(w, lines)
        failed = error
        ready = true
        setHint()
        canvasView.invalidate()
    }

    private fun setHint(text: String? = null) {
        hint.text = text ?: when {
            !ready -> "Finding the words on your screen…"
            failed != null -> "Couldn't read the screen. Tap Cancel and try again."
            words.isEmpty() -> "No text found on this screen."
            start < 0 -> "Tap the first word, then the last word. Or drag a box round the text."
            else -> "Now tap the last word."
        }
    }

    private fun cancel() {
        if (done) return
        done = true
        onCancel()
    }

    private fun finish(ids: List<Int>) {
        if (done || ids.isEmpty()) return
        done = true
        onDone(ids)
    }

    private inner class Ink : View(context) {
        private val veil = Paint().apply { color = Color.argb(56, 8, 10, 16) }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(context.dp(6f), context.dp(4f)), 0f)
        }
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var drag: RectF? = null
        private val slop = context.dp(10f)
        private val r = context.dp(5f)

        override fun onDraw(c: Canvas) {
            getLocationOnScreen(loc)
            val ox = loc[0].toFloat()
            val oy = loc[1].toFloat()
            c.drawBitmap(shot, -ox, -oy, null)
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), veil)
            c.translate(-ox, -oy)
            val look = Looks.current()
            if (ready && !done) {
                p.color = Looks.alpha(look.word, 0.12f)
                for (w in words) c.drawRoundRect(w.x - 1, w.y + w.h + 1, w.x + w.w + 1, w.y + w.h + context.dp(2.5f), 2f, 2f, p)
                if (start >= 0) {
                    val sel = if (preview >= 0) PickLogic.rangeIds(words, boxes, start, preview) else listOf(start)
                    p.color = Looks.alpha(look.word, 0.28f)
                    val byLine = sel.groupBy { words[it].line }
                    for ((li, ids) in byLine) {
                        val box = boxes[li] ?: continue
                        val x0 = ids.minOf { words[it].x }
                        val x1 = ids.maxOf { words[it].x + words[it].w }
                        c.drawRoundRect(x0 - 3, box.y0 - 3, x1 + 3, box.y1 + 3, r, r, p)
                    }
                    val s = words[start]
                    p.color = Looks.alpha(look.word, 0.6f)
                    c.drawRoundRect(s.x - 2, s.y - 2, s.x + s.w + 2, s.y + s.h + 2, r, r, p)
                }
            }
            drag?.let { d ->
                p.color = Looks.alpha(look.word, 0.12f)
                c.drawRect(d.left + ox, d.top + oy, d.right + ox, d.bottom + oy, p)
                dash.color = look.word
                dash.strokeWidth = context.dp(1.5f)
                c.drawRect(d.left + ox, d.top + oy, d.right + ox, d.bottom + oy, dash)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (done) return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x; downY = e.y; dragging = false; drag = null
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && hypot(e.x - downX, e.y - downY) > slop) dragging = true
                    if (dragging) {
                        drag = RectF(minOf(downX, e.x), minOf(downY, e.y), maxOf(downX, e.x), maxOf(downY, e.y))
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    getLocationOnScreen(loc)
                    val ox = loc[0]; val oy = loc[1]
                    val d = drag
                    drag = null
                    if (dragging && d != null) {
                        dragging = false
                        invalidate()
                        if (!ready) return true.also { setHint("Still finding the words. Try again in a moment.") }
                        val ids = PickLogic.boxIds(words, boxes, d.left + ox, d.top + oy, d.right + ox, d.bottom + oy)
                        if (ids.isNotEmpty()) finish(ids) else setHint("There are no words in that box. Try again, or tap the first word.")
                    } else tap(e.x + ox, e.y + oy)
                }
                MotionEvent.ACTION_CANCEL -> {
                    dragging = false; drag = null; invalidate()
                }
            }
            return true
        }

        private fun tap(x: Float, y: Float) {
            if (!ready) return setHint("Still finding the words. One moment…")
            if (words.isEmpty()) return
            val id = PickLogic.wordAt(words, boxes, x, y, context.dp(14f))
            if (id < 0) return setHint("Tap right on a word.")
            if (start < 0) {
                start = id
                preview = id
                setHint()
                invalidate()
            } else finish(PickLogic.rangeIds(words, boxes, start, id))
        }
    }
}
