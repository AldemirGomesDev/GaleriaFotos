package br.com.aldemir.galeria.core.favorites

import android.content.Context
import android.content.SharedPreferences

private const val PREFS_NAME = "galeria_editor_prefs"

private lateinit var appContext: Context

fun initEditorModule(context: Context) {
    appContext = context.applicationContext
}

actual fun createEditorStore(): EditorStore = AndroidEditorStore(appContext)

actual fun getCurrentTimeMillis(): Long = System.currentTimeMillis()

internal class AndroidEditorStore(
    private val context: Context,
) : EditorStore {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun loadRotations(): Map<String, Int> {
        val all = prefs.all
        val map = mutableMapOf<String, Int>()
        for ((key, value) in all) {
            if (!key.endsWith("_time") && value is Int) {
                map[key] = value
            }
        }
        return map
    }

    override fun setRotation(id: String, rotation: Int) {
        if (rotation == 0) {
            prefs.edit().remove(id).apply()
        } else {
            prefs.edit().putInt(id, rotation).apply()
        }
    }

    override fun loadTimestamps(): Map<String, Long> {
        val all = prefs.all
        val map = mutableMapOf<String, Long>()
        for ((key, value) in all) {
            if (key.endsWith("_time") && value is Long) {
                val photoId = key.removeSuffix("_time")
                map[photoId] = value
            }
        }
        return map
    }

    override fun setTimestamp(id: String, timestamp: Long) {
        val key = "${id}_time"
        if (timestamp == 0L) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putLong(key, timestamp).apply()
        }
    }
}
