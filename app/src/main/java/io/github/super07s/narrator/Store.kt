package io.github.super07s.narrator

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * The app's stand-in for chrome.storage.local: one JSON file in the app's
 * private folder, which no other app can read.
 */
class Store(private val file: File) {
    private val data = JSONObject()
    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()
    private var pending: ScheduledFuture<*>? = null

    init {
        for (f in listOf(file, File(file.path + ".bak"))) {
            try {
                val o = JSONObject(f.readText())
                for (k in o.keys()) data.put(k, o.get(k))
                break
            } catch (_: Exception) {
            }
        }
    }

    // A value written with its type, so "1" and 1 count as different.
    private fun enc(v: Any?): String = JSONArray().put(v ?: JSONObject.NULL).toString()

    @Synchronized
    fun getJson(keysJson: String): String {
        val keys = try {
            JSONTokener(keysJson).nextValue()
        } catch (_: Exception) {
            null
        }
        val out = JSONObject()
        when (keys) {
            null, JSONObject.NULL -> return data.toString()
            is String -> if (data.has(keys)) out.put(keys, data.get(keys))
            is JSONArray -> for (i in 0 until keys.length()) {
                val k = keys.optString(i)
                if (data.has(k)) out.put(k, data.get(k))
            }
            is JSONObject -> for (k in keys.keys()) out.put(k, if (data.has(k)) data.get(k) else keys.get(k))
        }
        return out.toString()
    }

    fun setJson(objJson: String) {
        val changes = JSONObject()
        synchronized(this) {
            val o = JSONObject(objJson)
            for (k in o.keys()) {
                val v = o.get(k)
                val old = data.opt(k)
                if (old != null && enc(old) == enc(v)) continue
                val c = JSONObject()
                if (old != null) c.put("oldValue", old)
                c.put("newValue", v)
                changes.put(k, c)
                data.put(k, v)
            }
        }
        commit(changes)
    }

    fun removeJson(keysJson: String) {
        val changes = JSONObject()
        synchronized(this) {
            val keys = JSONTokener(keysJson).nextValue()
            val list = when (keys) {
                is String -> listOf(keys)
                is JSONArray -> (0 until keys.length()).map { keys.optString(it) }
                else -> emptyList()
            }
            for (k in list) {
                if (!data.has(k)) continue
                changes.put(k, JSONObject().put("oldValue", data.get(k)))
                data.remove(k)
            }
        }
        commit(changes)
    }

    fun clear() {
        val changes = JSONObject()
        synchronized(this) {
            for (k in data.keys().asSequence().toList()) {
                changes.put(k, JSONObject().put("oldValue", data.get(k)))
                data.remove(k)
            }
        }
        commit(changes)
    }

    @Synchronized
    fun string(key: String, def: String = ""): String = data.optString(key, def)

    @Synchronized
    fun bool(key: String, def: Boolean): Boolean = if (data.has(key)) data.optBoolean(key, def) else def

    @Synchronized
    fun obj(key: String): JSONObject? = data.optJSONObject(key)

    fun put(key: String, value: Any) = setJson(JSONObject().put(key, value).toString())

    fun onChange(fn: (String) -> Unit) {
        listeners.add(fn)
    }

    private fun commit(changes: JSONObject) {
        if (changes.length() == 0) return
        scheduleSave()
        val json = changes.toString()
        main.post { for (fn in listeners) fn(json) }
    }

    @Synchronized
    private fun scheduleSave() {
        pending?.cancel(false)
        pending = io.schedule({ saveNow() }, 300, TimeUnit.MILLISECONDS)
    }

    private fun saveNow() {
        val text = synchronized(this) { data.toString() }
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text)
            if (file.exists()) file.copyTo(File(file.path + ".bak"), overwrite = true)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }
}
