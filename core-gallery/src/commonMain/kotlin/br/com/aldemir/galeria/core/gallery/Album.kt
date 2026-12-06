package br.com.aldemir.galeria.core.gallery

/**
 * Representação de um álbum/pasta de fotos ou vídeos.
 */
data class Album(
    val id: String,
    val name: String,
    val coverUri: String?,
    val photoCount: Int,
)
