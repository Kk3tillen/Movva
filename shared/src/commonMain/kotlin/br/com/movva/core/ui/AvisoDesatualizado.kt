package br.com.movva.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Faixa mostrada acima de uma lista que veio do aparelho porque o servidor falhou. */
@Composable
fun AvisoDesatualizado(texto: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = texto,
        color = colors.onSurfaceVariant,
        fontSize = 12.sp,
        modifier = modifier
            .fillMaxWidth()
            .background(colors.outline.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { contentDescription = "Aviso: dados desatualizados. $texto" },
    )
}
