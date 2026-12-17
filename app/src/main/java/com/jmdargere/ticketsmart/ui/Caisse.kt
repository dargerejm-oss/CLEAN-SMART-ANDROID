package com.jmdargere.ticketsmart.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.jmdargere.ticketsmart.AppViewModel
import com.jmdargere.ticketsmart.Ecran
import com.jmdargere.ticketsmart.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La photo de l'étiquette (recadrée si on connaît son cadre). */
@Composable
fun Vignette(e: Etiquette, modifier: Modifier = Modifier, cote: Int = 500) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, e.photo, e.boite) {
        value = withContext(Dispatchers.IO) { Photos.vignette(ctx, e.photo, e.boite, cote) }
    }
    val b = bmp
    if (b != null) Image(bitmap = b.asImageBitmap(), contentDescription = "Photo de l'étiquette", modifier = modifier.clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Fit)
}

/** Écran à tendre à la caissière : gros, très lisible, en thaï et en français. */
@Composable
fun Caisse(vm: AppViewModel) {
    val c = vm.course ?: return
    val t = c.ticket ?: return
    val ctx = LocalContext.current
    val v = remember(c) { Rapprocher.verifier(t, c.etiquettes, c.paires) }
    val d = t.devise
    val liste = v.controles.filter { it.statut == Statut.PLUS_CHER && it.etiquette != null }
    val vue = LocalView.current
    DisposableEffect(Unit) { vue.keepScreenOn = true; onDispose { vue.keepScreenOn = false } }

    Bandeau("Mode caisse", onRetour = { vm.retour() })
    Column(
        Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("ราคาในใบเสร็จไม่ตรงกับราคาบนป้าย", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Rouge)
        Text("Les prix du ticket ne correspondent pas aux prix affichés", fontSize = 16.sp, color = Gris)
        Bloc(RougeClair) {
            Text("รวมที่ต้องคืน  ·  Total à rembourser", fontSize = 17.sp, color = Gris)
            Text(Format.montant(v.enPlus, d), fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Rouge)
            Text(listOf(t.magasin, t.date).filter { it.isNotBlank() }.joinToString("  ·  "), fontSize = 15.sp, color = Gris)
        }
        if (liste.isEmpty()) Text("Aucun article trop cher : rien à réclamer.", fontSize = 18.sp, color = Vert)
        liste.forEach { ct ->
            val e = ct.etiquette!!
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF7F8FC)).padding(12.dp), verticalAlignment = Alignment.Top) {
                if (e.photo.isNotBlank()) {
                    Vignette(e, Modifier.width(130.dp).heightIn(max = 160.dp), 500)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(ct.ligne.nom.ifBlank { ct.ligne.nomFr }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Texte)
                    if (ct.ligne.nomFr.isNotBlank() && ct.ligne.nomFr != ct.ligne.nom) Text(ct.ligne.nomFr, fontSize = 14.sp, color = Gris)
                    Text("ราคาบนป้าย · Prix affiché", fontSize = 13.sp, color = Gris)
                    Text(Format.montant(e.prix, d) + if (e.lot > 1.0) " /${Format.montant(e.lot, "")}" else "", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Texte)
                    Text("ราคาตามใบเสร็จ · Prix payé", fontSize = 13.sp, color = Gris)
                    Text(Format.montant(ct.ligne.total - ct.ligne.remise, d), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Texte)
                    Text("ส่วนต่าง · Écart : " + Format.ecart(ct.ecart, d), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Rouge)
                }
            }
        }
        Text("กรุณาคืนเงินส่วนต่าง", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Rouge)
        Text("Merci de rembourser la différence.", fontSize = 16.sp, color = Gris)
        GrosBouton("📤  Partager en image (LINE, mail…)", Bleu, hauteur = 60.dp) {
            val f = Preuve.creer(ctx, c, v)
            val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fichiers", f)
            val it = Intent(Intent.ACTION_SEND).apply { type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            ctx.startActivity(Intent.createChooser(it, "Partager la preuve"))
        }
    }
}

// ------------------------------------------------------------------ historique des prix

@Composable
fun HistoriqueEcran(vm: AppViewModel) {
    val produits = remember(vm.courses) { Historique.construire(vm.courses) }
    var recherche by remember { mutableStateOf("") }
    Bandeau("Historique des prix", onRetour = { vm.retour() })
    Corps {
        Text("Chaque prix payé est gardé : tu vois quel magasin est le moins cher et si un prix monte ou baisse.", fontSize = 15.sp, color = Gris)
        val ctx = LocalContext.current
        val hausses = remember(produits) { Extras.hausses(produits) }
        if (hausses.isNotEmpty()) {
            Bloc(RougeClair) {
                Text("⚠ Prix en hausse", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Rouge)
                hausses.take(5).forEach { h ->
                    Text("${h.produit.nom} · ${h.magasin} : +${Format.montant(h.evol, h.produit.devise)} (${Format.montant(h.prix, h.produit.devise)})", fontSize = 14.sp)
                }
            }
        }
        GrosBouton("📤  Exporter en tableau (Excel)", Bleu, hauteur = 52.dp) {
            val f = Extras.exporterCsv(ctx, vm.courses)
            val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fichiers", f)
            val it = Intent(Intent.ACTION_SEND).apply { type = "text/csv"; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            ctx.startActivity(Intent.createChooser(it, "Partager"))
        }
        OutlinedTextField(recherche, { recherche = it }, label = { Text("Chercher un article") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val q = Rapprocher.normaliser(recherche)
        val liste = produits.filter { q.isBlank() || Rapprocher.normaliser(it.nom).contains(q) }
        if (liste.isEmpty()) Text("Rien pour l'instant : vérifie un ticket et ses prix arriveront ici.", fontSize = 16.sp, color = Gris)
        liste.take(100).forEach { p ->
            Bloc {
                Text(p.nom, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (p.magasins.size > 1) Text("Le moins cher : ${p.meilleur.magasin} · ${Format.montant(p.meilleur.prixPaye, p.devise)}", fontSize = 14.sp, color = Vert, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                CourbePrix(p)
                p.parMagasin().forEach { (magasin, o, evol) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(magasin, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        if (evol != null && evol != 0.0) Text((if (evol > 0) "▲ +" else "▼ ") + Format.montant(evol, p.devise), fontSize = 13.sp, color = if (evol > 0) Rouge else Vert, modifier = Modifier.padding(end = 10.dp))
                        Text(Format.montant(o.prixPaye, p.devise), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Bleu)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ liste de courses

@Composable
fun ListeEcran(vm: AppViewModel) {
    var nouveau by remember { mutableStateOf("") }
    val produits = remember(vm.courses) { Historique.construire(vm.courses) }
    Bandeau("Ma liste de courses", onRetour = { vm.retour() })
    Corps {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(nouveau, { nouveau = it }, label = { Text("Article") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { vm.listeAjouter(nouveau); nouveau = "" }) { Text("+", fontSize = 22.sp) }
        }
        if (vm.liste.isEmpty()) Text("Ta liste est vide. Ajoute ce que tu veux acheter, puis coche en magasin.", fontSize = 16.sp, color = Gris)
        vm.liste.forEach { l ->
            Bloc {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = l.fait, onCheckedChange = { vm.listeCocher(l.id) })
                    Column(Modifier.weight(1f)) {
                        Text(l.texte, fontSize = 18.sp, color = if (l.fait) Gris else Texte)
                        if (!l.fait) Extras.trouver(produits, l.texte)?.let { p ->
                            val m = p.meilleur
                            Text("💡 " + m.magasin + " · " + Format.montant(m.prixPaye, p.devise) + if (p.magasins.size > 1) " (le moins cher)" else "", fontSize = 13.sp, color = Vert)
                        }
                    }
                    TextButton(onClick = { vm.listeRetirer(l.id) }) { Text("Retirer", color = Rouge) }
                }
            }
        }
        if (vm.liste.any { !it.fait }) GrosBouton("🏪  Comparer les magasins", Turquoise, hauteur = 52.dp) { vm.ecran = Ecran.COMPARE }
        if (vm.liste.any { it.fait }) TextButton(onClick = { vm.listeViderCoches() }) { Text("Enlever les articles cochés", fontSize = 16.sp) }
    }
}

// ------------------------------------------------------------------ résumé du mois

@Composable
fun MoisEcran(vm: AppViewModel) {
    val mois = remember(vm.courses) { Extras.resumeDuMois(vm.courses) }
    Bandeau("Mon résumé du mois", onRetour = { vm.retour() })
    Corps {
        if (mois.isEmpty()) Text("Rien pour l'instant : vérifie un ticket et le résumé arrivera ici.", fontSize = 16.sp, color = Gris)
        mois.forEach { m ->
            Bloc(if (m.aReclamer.isEmpty()) VertClair else OrangeClair) {
                Text(m.mois, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${m.courses} course(s) vérifiée(s)", fontSize = 15.sp, color = Gris)
                if (m.aReclamer.isEmpty()) Text("✅ Aucun écart de prix", fontSize = 16.sp, color = Vert, fontWeight = FontWeight.Bold)
                else {
                    Text("À réclamer : " + m.aReclamer.entries.joinToString(" + ") { Format.montant(it.value, it.key) }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Rouge)
                    Text("${m.nbEcarts} article(s) trop cher(s)", fontSize = 14.sp, color = Gris)
                }
            }
        }
    }
}

/** Petite courbe du prix payé dans le temps ; rouge = le plus haut, vert = le plus bas. */
@Composable
fun CourbePrix(p: ProduitSuivi) {
    val o = p.obs.sortedBy { it.date }
    if (o.size < 2) return
    val mn = o.minOf { it.prixPaye }; val mx = o.maxOf { it.prixPaye }
    val t0 = o.first().date; val dt = (o.last().date - t0).coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val w = size.width; val h = size.height; val m = 8f
            fun px(d: Long) = m + (w - 2 * m) * (d - t0).toFloat() / dt.toFloat()
            fun py(v: Double) = if (mx - mn < 0.001) h / 2 else (h - m - (h - 2 * m) * ((v - mn) / (mx - mn))).toFloat()
            val chemin = Path()
            o.forEachIndexed { i, ob -> if (i == 0) chemin.moveTo(px(ob.date), py(ob.prixPaye)) else chemin.lineTo(px(ob.date), py(ob.prixPaye)) }
            drawPath(chemin, Bleu, style = Stroke(width = 4f))
            o.forEach { ob -> drawCircle(if (ob.prixPaye >= mx && mx > mn) Rouge else if (ob.prixPaye <= mn && mx > mn) Vert else Bleu, 8f, Offset(px(ob.date), py(ob.prixPaye))) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("▼ " + Format.montant(mn, p.devise), fontSize = 12.sp, color = Vert)
            Text("▲ " + Format.montant(mx, p.devise), fontSize = 12.sp, color = Rouge)
        }
    }
}

// ------------------------------------------------------------------ comparer les magasins

@Composable
fun CompareEcran(vm: AppViewModel) {
    val produits = remember(vm.courses) { Historique.construire(vm.courses) }
    val textes = vm.liste.filter { !it.fait }.map { it.texte }
    val (lignes, connus) = remember(produits, vm.liste) { Extras.comparer(produits, textes) }
    Bandeau("Comparer les magasins", onRetour = { vm.retour() })
    Corps {
        Text("Combien coûte ta liste dans chaque magasin, d'après les prix que tu as déjà payés.", fontSize = 15.sp, color = Gris)
        if (textes.isEmpty()) Text("Ta liste est vide : ajoute des articles dans « Ma liste de courses ».", fontSize = 16.sp, color = Gris)
        else if (lignes.isEmpty()) Text("Je ne connais encore aucun de ces articles : vérifie d'abord quelques tickets.", fontSize = 16.sp, color = Gris)
        else {
            Text("$connus article(s) sur ${textes.size} déjà connus", fontSize = 14.sp, color = Gris)
            lignes.forEachIndexed { i, l ->
                Bloc(if (i == 0) VertClair else Carte) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (i == 0) "🏆 " else "") + l.magasin, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("${l.trouves} article(s) sur $connus", fontSize = 13.sp, color = if (l.trouves < connus) Orange else Gris)
                        }
                        Text(Format.montant(l.total, l.devise), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Bleu)
                    }
                }
            }
            Text("Un magasin qui n'a pas tous les articles peut sembler moins cher : regarde le nombre d'articles.", fontSize = 13.sp, color = Gris)
        }
    }
}
