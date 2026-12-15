package com.jmdargere.cleansmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jmdargere.cleansmart.Tr
import com.jmdargere.cleansmart.data.Historique
import com.jmdargere.cleansmart.data.fmtBytes

/** 2.3.14 : « Mon historique » : la place libérée chaque mois, sur 6 mois, en petites barres. */
@Composable
fun HistoriqueDialog(total: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val mois = remember { Historique.mois(ctx, 6) }
    val max = (mois.maxOfOrNull { it.octets } ?: 0L).coerceAtLeast(1L)
    val six = mois.sumOf { it.octets }
    Dialog(onDismissRequest = onClose) {
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Carte)) {
            Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📈 " + Tr.t("Mon historique"), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Bleu, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(Tr.t("Place libérée chaque mois"), color = Gris, fontSize = 14.sp)
                Spacer(Modifier.height(14.dp))
                if (six == 0L) {
                    Text(Tr.t("Pas encore d'historique : il se remplit à chaque ménage."), color = Texte, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
                } else {
                    Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        mois.forEach { m ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                Text(if (m.octets > 0) fmtBytes(m.octets) else "", fontSize = 10.sp, color = Texte, maxLines = 1)
                                Box(Modifier.padding(horizontal = 4.dp).fillMaxWidth()
                                    .height((110.dp * (m.octets.toFloat() / max)).coerceAtLeast(3.dp))
                                    .background(if (m.courant) Vert else Violet2, RoundedCornerShape(6.dp)))
                                Spacer(Modifier.height(4.dp))
                                Text(m.nom, fontSize = 11.sp, color = Gris, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(Tr.t("Ces 6 mois : %1", fmtBytes(six)), color = Texte, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                if (total > 0) Text(Tr.t("🎉 %1 libérés au total", fmtBytes(total)), color = Vert, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(14.dp))
                BigButton(Tr.t("J'ai compris"), color = Vert, onClick = onClose)
            }
        }
    }
}
