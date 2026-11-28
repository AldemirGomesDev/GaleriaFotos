package br.com.aldemir.galeria.feature.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import br.com.aldemir.galeria.core.gallery.PrivacyPolicy

@Composable
fun PrivacyPolicyItem() {
    val uriHandler = LocalUriHandler.current

    ListItem(
        headlineContent = {
            Text("Política de Privacidade")
        },
        supportingContent = {
            Text("Saiba como seus dados são tratados")
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                uriHandler.openUri(PrivacyPolicy.URL)
            }
    )
}