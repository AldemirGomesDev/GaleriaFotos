package br.com.aldemir.galeria.core.favorites

/**
 * Armazena os ângulos de rotação e timestamps de modificação das fotos de forma persistente.
 */
interface EditorStore {
    fun loadRotations(): Map<String, Int>
    fun setRotation(id: String, rotation: Int)
    fun loadTimestamps(): Map<String, Long>
    fun setTimestamp(id: String, timestamp: Long)
}

/** Fábrica multiplataforma resolvida por expect/actual. */
expect fun createEditorStore(): EditorStore

expect fun getCurrentTimeMillis(): Long
