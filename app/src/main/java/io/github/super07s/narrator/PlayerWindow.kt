package io.github.super07s.narrator

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The floating player: the player page in a small window over other apps.
 * It keeps its bottom-right corner where it is when it changes size, like
 * the extension, and you drag it by the player's top bar.
 */
@SuppressLint("ClickableViewAccessibility")
class PlayerWindow(private val ctx: Context, val host: WebHost) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val frame = FrameLayout(ctx)
    private val density get() = ctx.resources.displayMetrics.density
    private var added = false
    private var cssW = 380f
    private var cssH = 233f
    var visible = false
        private set

    private val lp = WindowManager.LayoutParams(
        1, 1,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        title = "Narrator player"
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    // dragging, worked out from where the finger is on the screen
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0

    init {
        frame.addView(host.web, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        host.web.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; dragging = false
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    lp.x = startX + (e.rawX - downX).roundToInt()
                    lp.y = startY + (e.rawY - downY).roundToInt()
                    clamp()
                    update()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    savePosition()
                }
            }
            false
        }
    }

    private fun screen(): Rect =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds
        else Rect(0, 0, ctx.resources.displayMetrics.widthPixels, ctx.resources.displayMetrics.heightPixels)

    private fun pxW() = max(1, (cssW * density).roundToInt())
    private fun pxH() = max(1, (cssH * density).roundToInt())

    fun show() {
        if (!added) {
            lp.width = pxW(); lp.height = pxH()
            placeFromSaved()
            wm.addView(frame, lp)
            added = true
        }
        if (!visible) {
            visible = true
            frame.visibility = View.VISIBLE
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            lp.alpha = 1f
            placeFromSaved()
            update()
        }
    }

    fun hide() {
        if (!added || !visible) return
        visible = false
        frame.visibility = View.GONE
        // an empty window would still catch touches, so let them through
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        update()
    }

    /** Invisible for a moment, while a picture of the screen is taken. */
    fun ghost(on: Boolean) {
        if (!added || !visible) return
        lp.alpha = if (on) 0f else 1f
        update()
    }

    fun resize(w: Float, h: Float) {
        val oldW = lp.width
        val oldH = lp.height
        cssW = w; cssH = h
        lp.width = pxW(); lp.height = pxH()
        if (added) {
            lp.x += oldW - lp.width
            lp.y += oldH - lp.height
            clamp()
            update()
        }
    }

    fun startDrag() {
        dragging = true
    }

    fun endDrag() {
        if (dragging) {
            dragging = false
            savePosition()
        }
    }

    fun reclamp() {
        if (!added) return
        placeFromSaved()
        update()
    }

    private fun clamp() {
        val s = screen()
        lp.x = min(max(lp.x, s.left), s.right - lp.width)
        lp.y = min(max(lp.y, s.top), s.bottom - lp.height)
    }

    private fun placeFromSaved() {
        val s = screen()
        val saved = NarratorApp.instance.store.obj("appPlayerPos")
        val margin = (16 * density).roundToInt()
        val right = saved?.optInt("right", margin) ?: margin
        val bottom = saved?.optInt("bottom", (96 * density).roundToInt()) ?: (96 * density).roundToInt()
        lp.x = s.right - right - lp.width
        lp.y = s.bottom - bottom - lp.height
        clamp()
    }

    private fun savePosition() {
        val s = screen()
        NarratorApp.instance.store.put("appPlayerPos", JSONObject().put("right", s.right - (lp.x + lp.width)).put("bottom", s.bottom - (lp.y + lp.height)))
    }

    private fun update() {
        if (added) try {
            wm.updateViewLayout(frame, lp)
        } catch (_: Exception) {
        }
    }

    fun remove() {
        if (added) try {
            wm.removeView(frame)
        } catch (_: Exception) {
        }
        added = false
        visible = false
    }
}
