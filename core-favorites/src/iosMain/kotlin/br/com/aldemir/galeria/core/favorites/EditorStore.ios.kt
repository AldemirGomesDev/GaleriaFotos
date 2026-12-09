package br.com.aldemir.galeria.core.favorites

import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.timeIntervalSince1970

actual fun createEditorStore(): EditorStore = IosEditorStore()

actual fun getCurrentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

internal class IosEditorStore : EditorStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun loadRotations(): Map<String, Int> {
        val dict = defaults.dictionaryRepresentation()
        val map = mutableMapOf<String, Int>()
        for ((key, value) in dict) {
            if (key is String && key.startsWith("rotation_") && !key.endsWith("_time") && value is Number) {
                val photoId = key.removePrefix("rotation_")
                map[photoId] = value.toInt()
            }
        }
        return map
    }

    override fun setRotation(id: String, rotation: Int) {
        val key = "rotation_$id"
        if (rotation == 0) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setInteger(rotation.toLong(), forKey = key)
        }
    }

    override fun loadTimestamps(): Map<String, Long> {
        val dict = defaults.dictionaryRepresentation()
        val map = mutableMapOf<String, Long>()
        for ((key, value) in dict) {
            if (key is String && key.startsWith("time_") && value is Number) {
                val photoId = key.removePrefix("time_")
                map[photoId] = value.toLong()
            }
        }
        return map
    }

    override fun setTimestamp(id: String, timestamp: Long) {
        val key = "time_$id"
        if (timestamp == 0L) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setInteger(timestamp, forKey = key)
        }
    }
}
