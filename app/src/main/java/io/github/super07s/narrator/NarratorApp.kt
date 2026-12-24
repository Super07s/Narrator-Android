package io.github.super07s.narrator

import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.webkit.WebView
import java.io.File

class NarratorApp : Application() {
    lateinit var store: Store
        private set
    lateinit var narrator: Narrator
        private set
    var versionName = "1.0.0"
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: versionName
        } catch (_: Exception) {
            versionName
        }
        store = Store(File(filesDir, "settings.json"))
        narrator = Narrator(this)
        // Lets the pages be inspected from a computer over USB (chrome://inspect).
        WebView.setWebContentsDebuggingEnabled(true)
        registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = narrator.configurationChanged()
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {}
        })
    }

    companion object {
        lateinit var instance: NarratorApp
            private set
    }
}
