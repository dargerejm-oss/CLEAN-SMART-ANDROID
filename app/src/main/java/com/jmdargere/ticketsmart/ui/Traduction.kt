package com.jmdargere.ticketsmart.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jmdargere.ticketsmart.AppViewModel
import com.jmdargere.ticketsmart.data.*

/** Le nom en grand (français, ou thaï si l'appli est en thaï), l'autre en petit dessous. */
@Composable
fun NomsArticle(l: LigneTicket) {
    val fr = l.nomFr.ifBlank { l.nom }
    val origine = l.nom.ifBlank { l.nomFr }
    val grand = if (Tr.langue == "th") origine else fr
    val petit = if (Tr.langue == "th") fr else origine
    Text(grand, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    if (petit != grand) Text(petit, fontSize = 13.sp, color = Gris)
}

/** « Riz jasmin 5 kg (ข้าวหอมมะลิ 5กก) » pour les textes partagés. */
fun nomsTexte(l: LigneTicket): String {
    val fr = l.nomFr.ifBlank { l.nom }
    return if (l.nom.isBlank() || l.nom == fr) fr else "$fr (${l.nom})"
}

private fun detail(l: LigneTicket, d: String): String {
    val q = if (l.quantite != 1.0) Format.montant(l.quantite, "") + (l.prixUnitaire?.let { " × " + Format.montant(it, d) } ?: " articles") else ""
    val r = if (l.remise > 0) "remise de " + Format.montant(l.remise, d) else ""
    return listOf(q, r).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Tout le ticket traduit en français. */
@Composable
fun TraductionEcran(vm: AppViewModel) {
    val t = vm.course?.ticket ?: return
    val d = t.devise
    val ctx = LocalContext.current
    val manque = t.lignes.count { it.aTraduire }
    Bandeau("Mon ticket en français", onRetour = { vm.retour() })
    Corps {
        if (manque > 0) Bloc(OrangeClair) {
            Text("$manque article${if (manque > 1) "s" else ""} pas encore traduit${if (manque > 1) "s" else ""}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Orange)
            Spacer(Modifier.height(8.dp))
            GrosBouton("🇫🇷  Traduire", Turquoise, hauteur = 52.dp) { vm.traduireTicket() }
        }
        Bloc {
            if (t.magasin.isNotBlank()) Text(t.magasin, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Bleu)
            if (t.date.isNotBlank()) Text(t.date, fontSize = 14.sp, color = Gris)
            t.lignes.forEach { l ->
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFFE1E5EF))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        NomsArticle(l)
                        val x = detail(l, d)
                        if (x.isNotEmpty()) Text(x, fontSize = 13.sp, color = Gris)
                    }
                    Text(Format.montant(l.total - l.remise, d), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (t.remisesGlobales > 0) {
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFFE1E5EF))
                Row(Modifier.fillMaxWidth()) {
                    Text("Remise sur le ticket", fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("−" + Format.montant(t.remisesGlobales, d), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Vert)
                }
            }
            t.total?.let {
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Texte)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Total payé", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(Format.montant(it, d), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Bleu)
                }
            }
        }
        if (t.autres.isNotEmpty()) Bloc {
            Text("Le reste du ticket", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Bleu)
            t.autres.forEach { x ->
                Spacer(Modifier.height(10.dp))
                Text(x.fr, fontSize = 16.sp)
                if (x.texte.isNotBlank() && x.texte != x.fr) Text(x.texte, fontSize = 13.sp, color = Gris)
            }
        } else Text("Pour traduire aussi les promotions et les messages du bas, refais la photo de ce ticket.", fontSize = 14.sp, color = Gris)
        Text("Traduction automatique : les noms sont souvent abrégés sur les tickets, une erreur est possible. Les prix sont ceux du ticket.", fontSize = 13.sp, color = Gris)
        GrosBouton("📤  Partager la traduction", Bleu, hauteur = 56.dp) {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texteTraduit(t)) }, "Partager"))
        }
    }
}

private fun texteTraduit(t: Ticket): String {
    val d = t.devise
    val sb = StringBuilder("🧾 " + listOf(t.magasin, t.date).filter { it.isNotBlank() }.joinToString(" · ") + "\n\n")
    t.lignes.forEach { l ->
        val x = detail(l, d)
        sb.append("• " + nomsTexte(l) + (if (x.isEmpty()) "" else " · $x") + " : " + Format.montant(l.total - l.remise, d) + "\n")
    }
    if (t.remisesGlobales > 0) sb.append("Remise sur le ticket : −" + Format.montant(t.remisesGlobales, d) + "\n")
    t.total?.let { sb.append("\nTotal payé : " + Format.montant(it, d) + "\n") }
    if (t.autres.isNotEmpty()) { sb.append("\n"); t.autres.forEach { sb.append(it.fr + "\n") } }
    return sb.toString().trim()
}
