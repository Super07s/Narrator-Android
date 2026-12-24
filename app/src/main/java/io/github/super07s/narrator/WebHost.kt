package io.github.super07s.narrator

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

const val ASSET_HOST = "appassets.androidplatform.net"

/** JavaScript string literal for any text. */
fun jsq(s: String?): String = if (s == null) "null" else JSONObject.quote(s)

/**
 * A WebView running one of Narrator's pages (player, home or settings), with
 * the app's files served from https://appassets.androidplatform.net/assets/
 * and window.NarratorAndroid as the bridge to the app.
 */
@SuppressLint("SetJavaScriptEnabled")
class WebHost(context: Context, val role: String, var activity: Activity? = null) {
    private val main = Handler(Looper.getMainLooper())
    private val app = NarratorApp.instance
    val web: WebView = WebView(context)
    var destroyed = false
        private set

    init {
        web.setBackgroundColor(Color.TRANSPARENT)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            textZoom = 100
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }
        web.isVerticalScrollBarEnabled = role != "player"
        web.isHorizontalScrollBarEnabled = false
        web.overScrollMode = WebView.OVER_SCROLL_NEVER
        web.addJavascriptInterface(Bridge(), "NarratorAndroid")
        web.webViewClient = Client()
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                Log.d("Narrator/$role", "${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                return true
            }
        }
        app.narrator.register(this)
    }

    fun load(page: String) = web.loadUrl("https://$ASSET_HOST/assets/web/$page")

    fun js(code: String) {
        if (destroyed) return
        if (Looper.myLooper() == Looper.getMainLooper()) web.evaluateJavascript(code, null)
        else main.post { if (!destroyed) web.evaluateJavascript(code, null) }
    }

    fun event(json: String) = js("window.__narratorAppEvent && window.__narratorAppEvent($json)")

    fun destroy() {
        if (destroyed) return
        destroyed = true
        app.narrator.unregister(this)
        web.stopLoading()
        web.loadUrl("about:blank")
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.destroy()
    }

    // ------------------------------------------------------------ files ---

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val u = req.url
            if (u.host == ASSET_HOST) return false
            main.post { app.narrator.openUrl(u.toString()) }
            return true
        }

        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
            val u = req.url
            if (u.host != ASSET_HOST) return null
            val path = u.path ?: return missing()
            if (path.startsWith("/__narrator/fetch/")) return Voices.take(path.substringAfterLast('/'))
            if (!path.startsWith("/assets/") || path.contains("..")) return missing()
            val rel = Uri.decode(path.removePrefix("/assets/"))
            return try {
                val stream = view.context.assets.open(rel)
                val ext = rel.substringAfterLast('.', "").lowercase()
                if (ext == "html") {
                    val html = stream.bufferedReader().use { it.readText() }
                        .replaceFirst(Regex("(?i)<head>"), "<head>\n<script src=\"/assets/web/shim.js\"></script>")
                    WebResourceResponse("text/html", "utf-8", 200, "OK", HEADERS, ByteArrayInputStream(html.toByteArray()))
                } else {
                    val mime = MIME[ext] ?: "application/octet-stream"
                    val enc = if (mime.startsWith("text/") || mime.endsWith("json")) "utf-8" else null
                    WebResourceResponse(mime, enc, 200, "OK", HEADERS, stream)
                }
            } catch (e: IOException) {
                missing()
            }
        }

        private fun missing() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found", HEADERS, ByteArrayInputStream(ByteArray(0)))
    }

    // ----------------------------------------------------------- bridge ---

    private inner class Bridge {
        @JavascriptInterface fun role(): String = role
        @JavascriptInterface fun version(): String = app.versionName
        @JavascriptInterface fun storageGet(keys: String): String = app.store.getJson(keys)
        @JavascriptInterface fun storageSet(obj: String) = app.store.setJson(obj)
        @JavascriptInterface fun storageRemove(keys: String) = app.store.removeJson(keys)
        @JavascriptInterface fun storageClear() = app.store.clear()
        @JavascriptInterface fun playerEvent(json: String) {
            main.post { app.narrator.onPlayerEvent(this@WebHost, JSONObject(json)) }
        }
        @JavascriptInterface fun openUrl(url: String) {
            main.post { app.narrator.openUrl(url) }
        }
        @JavascriptInterface fun openSettings(part: String) {
            main.post { app.narrator.openSettings(part) }
        }
        @JavascriptInterface fun fetchStart(id: String, method: String, url: String, headers: String, body: String) {
            Voices.start(this@WebHost, id, method, url, headers, body)
        }
        @JavascriptInterface fun fetchCancel(id: String) = Voices.cancel(id)
        @JavascriptInterface fun appCmd(json: String): String {
            val o = JSONObject(json)
            if (o.optString("type") == "status") return app.narrator.status().toString()
            main.post { app.narrator.command(o, this@WebHost) }
            return "null"
        }
    }

    companion object {
        val HEADERS = mapOf(
            "Cross-Origin-Opener-Policy" to "same-origin",
            "Cross-Origin-Embedder-Policy" to "require-corp",
            "Cross-Origin-Resource-Policy" to "same-origin",
            "Cache-Control" to "no-cache",
        )
        val MIME = mapOf(
            "js" to "text/javascript", "mjs" to "text/javascript", "css" to "text/css", "json" to "application/json",
            "wasm" to "application/wasm", "png" to "image/png", "svg" to "image/svg+xml", "woff2" to "font/woff2",
            "txt" to "text/plain", "onnx" to "application/octet-stream",
        )
    }
}

/**
 * Gemini and Grok requests, made by the app on the voice engine's behalf. The
 * answer is kept until the page reads it back from /__narrator/fetch/<id>.
 */
object Voices {
    private val pool = Executors.newFixedThreadPool(4)
    private val results = ConcurrentHashMap<String, ByteArray>()
    private val running = ConcurrentHashMap<String, HttpURLConnection>()
    private val allowed = listOf("https://generativelanguage.googleapis.com/", "https://api.x.ai/")

    fun start(host: WebHost, id: String, method: String, url: String, headersJson: String, body: String) {
        pool.execute {
            try {
                require(allowed.any { url.startsWith(it) }) { "Narrator only talks to Gemini and Grok here." }
                val c = URL(url).openConnection() as HttpURLConnection
                running[id] = c
                c.requestMethod = method
                c.connectTimeout = 20_000
                c.readTimeout = 180_000
                c.instanceFollowRedirects = true
                val h = JSONObject(headersJson)
                for (k in h.keys()) c.setRequestProperty(k, h.getString(k))
                if (body.isNotEmpty() && method != "GET" && method != "HEAD") {
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                val stream = if (code >= 400) c.errorStream else c.inputStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                val headers = JSONObject()
                for ((k, v) in c.headerFields) {
                    if (k == null) continue
                    val key = k.lowercase()
                    if (key == "content-length" || key == "content-encoding" || key == "transfer-encoding") continue
                    headers.put(key, v.joinToString(", "))
                }
                running.remove(id)
                results[id] = bytes
                host.js("window.__narratorFetchReady(${jsq(id)}, $code, ${jsq(headers.toString())}, null)")
            } catch (e: Exception) {
                running.remove(id)
                host.js("window.__narratorFetchReady(${jsq(id)}, 0, null, ${jsq(e.message ?: e.javaClass.simpleName)})")
            }
        }
    }

    fun take(id: String): WebResourceResponse {
        val bytes = results.remove(id) ?: ByteArray(0)
        return WebResourceResponse("application/octet-stream", null, 200, "OK", WebHost.HEADERS, ByteArrayInputStream(bytes))
    }

    fun cancel(id: String) {
        running.remove(id)?.disconnect()
        results.remove(id)
    }
}
