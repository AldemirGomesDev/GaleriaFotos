package br.com.aldemir.galeria.core.favorites

import platform.Foundation.NSUserDefaults

actual fun createEditorStore(): EditorStore = IosEditorStore()

internal class IosEditorStore : EditorStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun loadRotations(): Map<String, Int> {
        val dict = defaults.dictionaryRepresentation()
        val map = mutableMapOf<String, Int>()
        for ((key, value) in dict) {
            if (key is String && key.startsWith("rotation_") && value is Number) {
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
}
