package io.github.super07s.narrator

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Surface
import android.view.WindowManager
import android.widget.Toast
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/** What was picked off the screen, so its words can be highlighted there. */
class ScreenDoc(val words: List<Word>, val spans: List<Span>)

/**
 * Runs the show: the floating player, reading text, picking text off the
 * screen and the on-screen highlight.
 */
class Narrator(private val app: NarratorApp) {
    private val main = Handler(Looper.getMainLooper())
    private val hosts = CopyOnWriteArrayList<WebHost>()

    private var player: PlayerWindow? = null
    private var playerReady = false
    private val outbox = ArrayList<String>()
    private var hasDoc = false
    private var current: ScreenDoc? = null
    var pendingText: String? = null

    private var glow: GlowView? = null
    private var pick: PickView? = null

    init {
        app.store.onChange { changes ->
            for (h in hosts) h.js("window.__narratorStorageChanged && window.__narratorStorageChanged($changes)")
            if (changes.contains("\"appGlow\"") && !app.store.bool("appGlow", true)) hideGlow()
        }
    }

    fun register(h: WebHost) {
        hosts.add(h)
    }

    fun unregister(h: WebHost) {
        hosts.remove(h)
    }

    // ------------------------------------------------------------ status ---

    fun accessibilityOn(): Boolean {
        if (NarratorAccessibility.instance != null) return true
        val enabled = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(app, NarratorAccessibility::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun status(): JSONObject {
        val notifyNeeded = Build.VERSION.SDK_INT >= 33
        val notifyOn = !notifyNeeded || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return JSONObject()
            .put("overlay", Settings.canDrawOverlays(app))
            .put("accessibility", accessibilityOn())
            .put("pickSupported", Build.VERSION.SDK_INT >= 30)
            .put("notifications", notifyOn)
            .put("notificationsNeeded", notifyNeeded)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("version", app.versionName)
    }

    fun statusChanged() {
        val json = JSONObject().put("type", "status").put("status", status()).toString()
        for (h in hosts) h.event(json)
    }

    // ------------------------------------------------------------ player ---

    private fun ensurePlayer(): PlayerWindow {
        player?.let { return it }
        val host = WebHost(app, "player")
        val p = PlayerWindow(app, host)
        player = p
        playerReady = false
        host.load("player.html")
        return p
    }

    private fun toPlayer(msg: JSONObject) {
        val p = player
        if (p != null && playerReady) p.host.js("window.__narratorToPlayer && window.__narratorToPlayer(${msg})")
        else outbox.add(msg.toString())
    }

    fun readText(raw: String?, screen: ScreenDoc? = null) {
        val text = (raw ?: "").replace("\r\n", "\n").replace('\r', '\n').trim()
        if (text.isEmpty()) {
            toast("There's no text to read.")
            return
        }
        if (!Settings.canDrawOverlays(app)) {
            pendingText = text
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_NEED_OVERLAY, true))
            toast("First, let Narrator show its player over other apps.")
            return
        }
        current = screen
        if (screen == null) hideGlow()
        hasDoc = true
        val p = ensurePlayer()
        p.show()
        PlaybackService.start(app)
        toPlayer(JSONObject().put("type", "load").put("text", text).put("docId", "a${System.currentTimeMillis()}"))
    }

    fun togglePlay() {
        if (!hasDoc) return
        player?.show()
        toPlayer(JSONObject().put("type", "toggle"))
    }

    /** The notification's Close: the same as the player's ✕ (stops, then hides). */
    fun closePlayer() {
        if (playerReady && player?.visible == true) toPlayer(JSONObject().put("type", "close"))
        else {
            player?.hide()
            hideGlow()
            PlaybackService.stop(app)
        }
    }

    fun onPlayerEvent(host: WebHost, m: JSONObject) {
        val p = player ?: return
        if (host !== p.host) return
        when (m.optString("type")) {
            "ready" -> {
                playerReady = true
                for (msg in outbox) p.host.js("window.__narratorToPlayer && window.__narratorToPlayer($msg)")
                outbox.clear()
                if (!hasDoc) toPlayer(JSONObject().put("type", "hint").put("html", "Select text and choose <b>Narrator</b> in the menu, or pick it off the screen."))
            }
            "size" -> p.resize(m.optDouble("w", 380.0).toFloat(), m.optDouble("h", 233.0).toFloat())
            "drag" -> p.startDrag()
            "dragEnd" -> p.endDrag()
            "highlight" -> paintGlow(m)
            "close" -> {
                p.hide()
                hideGlow()
                PlaybackService.stop(app)
            }
            "pick" -> startPick()
        }
    }

    fun configurationChanged() {
        player?.reclamp()
        hideGlow()
    }

    // ------------------------------------------------ picking off the screen ---

    fun startPick(delayMs: Long = 0) {
        val svc = NarratorAccessibility.instance
        if (Build.VERSION.SDK_INT < 30) {
            toast("Picking text off the screen needs Android 11 or newer.")
            return
        }
        if (svc == null) {
            toast("Turn on Pick text off the screen in Narrator first.")
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (pick != null) return
        main.postDelayed({
            player?.ghost(true)
            hideGlow()
            main.postDelayed({
                svc.screenshot { bmp ->
                    player?.ghost(false)
                    if (bmp == null) toast("Couldn't take a picture of the screen. Try again.")
                    else showPick(svc, upright(svc, bmp))
                }
            }, 140)
        }, delayMs)
    }

    // Some devices hand the picture over in the screen's natural orientation.
    private fun upright(svc: NarratorAccessibility, bmp: Bitmap): Bitmap {
        val wm = svc.getSystemService(WindowManager::class.java)
        val b = wm.currentWindowMetrics.bounds
        val screenWide = b.width() > b.height()
        val shotWide = bmp.width > bmp.height
        if (screenWide == shotWide) return bmp
        val rot = svc.display?.rotation ?: Surface.ROTATION_0
        val deg = when (rot) {
            Surface.ROTATION_90 -> -90f
            Surface.ROTATION_270 -> 90f
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    }

    private fun overlayParams(touchable: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun showPick(svc: NarratorAccessibility, shot: Bitmap) {
        val wm = svc.getSystemService(WindowManager::class.java)
        lateinit var view: PickView
        val close = {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
            pick = null
        }
        var words: List<Word> = emptyList()
        view = PickView(svc, shot,
            onDone = { ids ->
                close()
                val (text, spans) = PickLogic.compose(words, ids)
                readText(text, ScreenDoc(words, spans))
            },
            onCancel = { close() },
        )
        pick = view
        try {
            wm.addView(view, overlayParams(touchable = true))
        } catch (e: Exception) {
            pick = null
            toast("Couldn't open the pick screen.")
            return
        }
        Ocr.read(shot) { w, lines, err ->
            words = w
            view.setWords(w, lines, err)
        }
    }

    // ---------------------------------------------------- highlight on screen ---

    private fun ensureGlow(): GlowView? {
        glow?.let { return it }
        val svc = NarratorAccessibility.instance ?: return null
        val v = GlowView(svc)
        return try {
            svc.getSystemService(WindowManager::class.java).addView(v, overlayParams(touchable = false))
            glow = v
            v
        } catch (_: Exception) {
            null
        }
    }

    fun hideGlow() {
        glow?.clear()
    }

    fun dropGlow() {
        glow = null
    }

    private fun paintGlow(m: JSONObject) {
        val doc = current ?: return
        if (!app.store.bool("appGlow", true)) return
        val s = m.optJSONArray("s")
        val w = m.optJSONArray("w")
        if (s == null && w == null) {
            hideGlow()
            return
        }
        fun over(r: org.json.JSONArray?, sp: Span) = r != null && sp.a < r.optInt(1) && sp.b > r.optInt(0)
        val byLine = LinkedHashMap<Int, RectF>()
        for (sp in doc.spans) {
            if (!over(s, sp)) continue
            val wd = doc.words[sp.id]
            val r = RectF(wd.x, wd.y, wd.x + wd.w, wd.y + wd.h)
            byLine[wd.line]?.union(r) ?: run { byLine[wd.line] = r }
        }
        var word: RectF? = null
        for (sp in doc.spans) {
            if (!over(w, sp)) continue
            val wd = doc.words[sp.id]
            val r = RectF(wd.x, wd.y, wd.x + wd.w, wd.y + wd.h)
            word = word?.apply { union(r) } ?: r
        }
        ensureGlow()?.show(byLine.values.toList(), word)
    }

    // ---------------------------------------------------------- commands ---

    fun command(o: JSONObject, host: WebHost) {
        when (o.optString("type")) {
            "openOverlaySettings" -> openSystem(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${app.packageName}")))
            "openAccessibilitySettings" -> {
                openSystem(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                toast("Find Narrator (under Downloaded apps or Installed apps) and turn it on.")
            }
            "openAppInfo" -> openSystem(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")))
            "requestNotifications" -> if (Build.VERSION.SDK_INT >= 33) host.activity?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
            "readText" -> readText(o.optString("text"))
            "readClipboard" -> readClipboard(host.activity)
            "startPick" -> {
                val a = host.activity
                if (a != null && NarratorAccessibility.instance != null) {
                    // step out of Narrator so the picture shows the app underneath
                    a.moveTaskToBack(true)
                    startPick(650)
                } else startPick()
            }
            "openSettings" -> openSettings(o.optString("part"))
        }
    }

    private fun readClipboard(activity: Activity?) {
        val cm = (activity ?: app).getSystemService(ClipboardManager::class.java)
        val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()
        if (text.isNullOrBlank()) toast("There's no text on the clipboard. Copy some text first.")
        else readText(text)
    }

    private fun openSystem(i: Intent) {
        try {
            app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            toast("Couldn't open that settings page.")
        }
    }

    fun openSettings(part: String) {
        app.startActivity(Intent(app, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(SettingsActivity.EXTRA_PART, part))
    }

    fun openUrl(url: String) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        try {
            app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            toast("There's no browser to open that link.")
        }
    }

    fun toast(text: String) {
        main.post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
    }
}
