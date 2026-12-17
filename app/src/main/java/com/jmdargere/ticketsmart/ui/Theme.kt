package com.jmdargere.ticketsmart.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fond = Color(0xFFF4F6FB)
val Carte = Color(0xFFFFFFFF)
val Carte2 = Color(0xFFE9EDF7)
val Texte = Color(0xFF1E2230)
val Gris = Color(0xFF5F6475)
val Bleu = Color(0xFF0D47A1)
val Vert = Color(0xFF2E7D32)
val VertClair = Color(0xFFE3F3E4)
val Rouge = Color(0xFFC62828)
val RougeClair = Color(0xFFFCE4E4)
val Orange = Color(0xFFEF6C00)
val OrangeClair = Color(0xFFFFF0DD)
val Turquoise = Color(0xFF00838F)
val Violet = Color(0xFF6A1B9A)

private val Scheme = lightColorScheme(
    primary = Bleu, onPrimary = Color.White, secondary = Vert,
    background = Fond, onBackground = Texte, surface = Carte, onSurface = Texte,
    surfaceVariant = Carte2, onSurfaceVariant = Gris, error = Rouge,
)

@Composable
fun TicketSmartTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
