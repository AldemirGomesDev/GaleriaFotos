package br.com.aldemir.galeria.core.favorites

/**
 * Armazena os ângulos de rotação das fotos de forma persistente.
 */
interface EditorStore {
    fun loadRotations(): Map<String, Int>
    fun setRotation(id: String, rotation: Int)
}

/** Fábrica multiplataforma resolvida por expect/actual. */
expect fun createEditorStore(): EditorStore
