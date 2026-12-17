package com.jmdargere.ticketsmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun Bandeau(titre: String, onRetour: (() -> Unit)? = null, droite: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Bleu).statusBarsPadding().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterStart) {
            if (onRetour != null) Text("‹", color = Color.White, fontSize = 34.sp, modifier = Modifier.clickable { onRetour() }.padding(horizontal = 14.dp))
        }
        Text(titre, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) { droite() }
    }
}

@Composable
fun GrosBouton(texte: String, couleur: Color, actif: Boolean = true, hauteur: Dp = 64.dp, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = actif,
        modifier = Modifier.fillMaxWidth().height(hauteur),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = couleur, contentColor = Color.White, disabledContainerColor = Color(0xFFB8BED0), disabledContentColor = Color.White),
    ) { Text(texte, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
fun Bloc(fond: Color = Carte, modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(fond).padding(16.dp), content = contenu)
}

@Composable
fun Occupe(message: String) {
    Dialog(onDismissRequest = {}) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Carte).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Bleu, strokeWidth = 5.dp, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text(message, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Texte, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Info(titre: String, texte: String, onFermer: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFermer,
        confirmButton = { TextButton(onClick = onFermer) { Text("OK", fontSize = 18.sp, fontWeight = FontWeight.Bold) } },
        title = { Text(titre, fontWeight = FontWeight.Bold) },
        text = { Text(texte, fontSize = 16.sp) },
    )
}
