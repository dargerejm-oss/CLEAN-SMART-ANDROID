package com.jmdargere.cleansmart.ui

import com.jmdargere.cleansmart.Tr

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.data.FamillePlace
import com.jmdargere.cleansmart.data.fmtBytes

private fun couleurDe(f: FamillePlace): Color = when (f) {
    FamillePlace.PHOTOS -> Orange
    FamillePlace.VIDEOS -> Pourpre
    FamillePlace.AUDIO -> Turquoise
    FamillePlace.APPLIS -> Violet
    FamillePlace.CACHES -> Rouge
    FamillePlace.AUTRES -> Color(0xFF8D93A8)
}

private fun nomDe(f: FamillePlace): String = when (f) {
    FamillePlace.PHOTOS -> Tr.t("Photos")
    FamillePlace.VIDEOS -> Tr.t("Vidéos")
    FamillePlace.AUDIO -> Tr.t("Musiques et audio")
    FamillePlace.APPLIS -> Tr.t("Applis")
    FamillePlace.CACHES -> Tr.t("Caches des applis")
    FamillePlace.AUTRES -> Tr.t("Autres (documents, système…)")
}

/**
 * « Où part ma place ? » (2.3.16) : un anneau et une barre par famille, la plus grosse en premier.
 * On regarde seulement : rien n'est modifie ici. Toucher une ligne ouvre l'outil qui nettoie cette famille.
 */
@Composable
fun Place(vm: AppViewModel, openPhotos: () -> Unit, openApplis: () -> Unit, openCaches: () -> Unit, openInutiles: () -> Unit) {
    val ctx = LocalContext.current
    val vie = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { vm.chargerPlace() }
    DisposableEffect(vie) {
        // au retour de l'ecran d'autorisation d'Android, on mesure a nouveau
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && vm.place != null) vm.chargerPlace() }
        vie.lifecycle.addObserver(o)
        onDispose { vie.lifecycle.removeObserver(o) }
    }
    val p = vm.place
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
        if (p == null) {
            item { BoxCard { Text(Tr.t("Je mesure…"), color = Gris, fontSize = 15.sp) } }
            return@LazyColumn
        }
        item {
            val pct = if (p.total > 0) (p.utilise * 100 / p.total).toInt().coerceIn(0, 100) else 0
            BoxCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(132.dp)) {
                            val trait = Stroke(16.dp.toPx(), cap = StrokeCap.Butt)
                            drawArc(Carte2, 0f, 360f, false, style = trait)
                            var debut = -90f
                            p.lignes.forEach { l ->
                                val balayage = 360f * l.octets / p.total.coerceAtLeast(1)
                                if (balayage > 0.6f) drawArc(couleurDe(l.famille), debut, balayage - 0.6f, false, style = trait)
                                debut += balayage
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$pct %", fontWeight = FontWeight.Black, fontSize = 28.sp, color = Texte)
                            Text(Tr.t("utilisé"), color = Gris, fontSize = 12.sp)
                        }
                    }
                    RowGap(16)
                    Column(Modifier.weight(1f)) {
                        Text(Tr.t("%1 utilisés sur %2", fmtBytes(p.utilise), fmtBytes(p.total)), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Texte)
                        Text(Tr.t("%1 libres", fmtBytes((p.total - p.utilise).coerceAtLeast(0))), color = Vert, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
        if (!p.complet) item {
            BoxCard {
                Text(Tr.t("🔓 Une autorisation pour en savoir plus"), fontWeight = FontWeight.Black, fontSize = 16.sp)
                Text(Tr.t("Sans « Accès aux données d'utilisation », je ne peux compter que les photos et les vidéos. Avec, tu vois tout : applis, caches, musiques… Rien n'est envoyé nulle part."),
                    color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
                Gap(8)
                BigButton(Tr.t("🔓 Autoriser"), color = Vert) {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }
                        .recoverCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                }
            }
        }
        item {
            Text(Tr.t("Touche une ligne pour la nettoyer. Ici, on regarde seulement : rien n'est modifié."), color = Gris, fontSize = 13.sp,
                modifier = Modifier.padding(4.dp, 8.dp))
        }
        val plusGrosse = p.lignes.maxOfOrNull { it.octets } ?: 1L
        p.lignes.forEach { l ->
            item {
                val action = when (l.famille) {
                    FamillePlace.PHOTOS, FamillePlace.VIDEOS -> openPhotos
                    FamillePlace.APPLIS -> openApplis
                    FamillePlace.CACHES -> openCaches
                    FamillePlace.AUDIO, FamillePlace.AUTRES -> openInutiles
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Carte, RoundedCornerShape(14.dp)).clickable(onClick = action).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.famille.emoji, fontSize = 22.sp)
                        RowGap(10)
                        Text(nomDe(l.famille), Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Texte, fontSize = 15.sp)
                        Text(fmtBytes(l.octets), fontWeight = FontWeight.Black, color = couleurDe(l.famille), fontSize = 15.sp)
                    }
                    Gap(6)
                    Box(Modifier.fillMaxWidth().height(10.dp).background(Carte2, RoundedCornerShape(5.dp))) {
                        Box(Modifier.fillMaxWidth((l.octets.toFloat() / plusGrosse).coerceIn(0.02f, 1f)).height(10.dp)
                            .background(couleurDe(l.famille), RoundedCornerShape(5.dp)))
                    }
                    Text(Tr.t("Nettoyer ›"), color = Bleu, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        }
    }
}
