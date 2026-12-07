package br.com.aldemir.galeria

import androidx.compose.ui.window.ComposeUIViewController
import br.com.aldemir.galeria.di.initKoin

fun MainViewController() = ComposeUIViewController {
    initKoin()
    App()
}
