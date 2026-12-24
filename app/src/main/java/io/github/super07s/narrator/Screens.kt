package io.github.super07s.narrator

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.app.PendingIntent
import android.widget.FrameLayout

/** Narrator's home screen: setup steps and quick ways to read. */
class MainActivity : Activity() {
    private lateinit var host: WebHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = WebHost(this, "home", this)
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(host.web)
        })
        host.load("home.html")
    }

    override fun onResume() {
        super.onResume()
        val n = NarratorApp.instance.narrator
        n.statusChanged()
        val pending = n.pendingText
        if (pending != null && android.provider.Settings.canDrawOverlays(this)) {
            n.pendingText = null
            n.readText(pending)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        NarratorApp.instance.narrator.statusChanged()
    }

    override fun onDestroy() {
        host.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_NEED_OVERLAY = "needOverlay"
    }
}

/** Voices, keys, looks and spending: the extension's settings page. */
class SettingsActivity : Activity() {
    private lateinit var host: WebHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = WebHost(this, "settings", this)
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(host.web)
        })
        val part = intent.getStringExtra(EXTRA_PART).orEmpty()
        host.load("options.html" + if (part.isNotEmpty()) "#$part" else "")
    }

    override fun onResume() {
        super.onResume()
        NarratorApp.instance.narrator.statusChanged()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (host.web.canGoBack()) host.web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        host.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PART = "part"
    }
}

/** "Narrator" in the text-selection menu and the Share sheet: hands the text over and closes. */
class ReadTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?: intent.getStringExtra(Intent.EXTRA_TEXT)
        NarratorApp.instance.narrator.readText(text?.toString())
        finish()
        overridePendingTransition(0, 0)
    }
}

/** Opened by the Quick Settings tile, so the panel closes before the picture is taken. */
class PickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
        overridePendingTransition(0, 0)
        NarratorApp.instance.narrator.startPick(450)
    }
}

/** The "Pick text" tile in Quick Settings. */
class PickTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let {
            // always tappable: with picking off, it opens Narrator to turn it on
            it.state = Tile.STATE_INACTIVE
            it.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val target = if (NarratorAccessibility.instance != null) PickActivity::class.java else MainActivity::class.java
        val i = Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}
