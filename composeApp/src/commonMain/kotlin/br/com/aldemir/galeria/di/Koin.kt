package br.com.aldemir.galeria.di

import br.com.aldemir.galeria.core.gallery.GalleryRepository
import br.com.aldemir.galeria.core.gallery.createGalleryRepository
import br.com.aldemir.galeria.feature.gallery.GalleryViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val galleryModule = module {
    single<GalleryRepository> { createGalleryRepository() }
    viewModelOf(::GalleryViewModel)
}

fun initKoin() {
    try {
        startKoin {
            modules(galleryModule)
        }
    } catch (_: Exception) {
        // Koin já inicializado
    }
}
