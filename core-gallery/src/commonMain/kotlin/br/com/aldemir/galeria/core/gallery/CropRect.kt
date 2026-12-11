package br.com.aldemir.galeria.core.gallery

/**
 * Representação normalizada de um retângulo de corte (valores de 0.0 a 1.0).
 */
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
)
