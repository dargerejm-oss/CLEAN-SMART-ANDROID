package com.jmdargere.cleansmart.ui

import com.jmdargere.cleansmart.Tr

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.data.CacheAppli
import com.jmdargere.cleansmart.data.CacheAuto
import com.jmdargere.cleansmart.data.fmtBytes
import kotlinx.coroutines.delay

/**
 * 2.3.14 : « Vider les caches » (Facebook, WhatsApp, Chrome…).
 * Android interdit à une appli de vider le cache des autres : Clean Smart mesure, puis emmène appli par appli sur la page
 * Android prévue pour ça (Stockage › Vider le cache), remesure au retour et passe tout seul à la suivante.
 * Un cache se recrée tout seul : ni photo, ni message, ni mot de passe n'est touché.
 */
@Composable
fun Caches(vm: AppViewModel, fermer: () -> Unit) {
    val ctx = LocalContext.current
    var acces by remember { mutableStateOf(vm.cachesAcces()) }
    var auto by remember { mutableStateOf(CacheAuto.actif(ctx)) }
    var pret by remember { mutableStateOf(CacheAuto.pret(ctx)) }
    /** L'utilisateur est parti activer le mode tout seul : au retour, on demarre sans rien demander. */
    var demande by remember { mutableStateOf(false) }
    val vie = LocalLifecycleOwner.current

    var aideAllume by remember { mutableStateOf(false) }

    fun activer() {
        demande = true
        if (vm.cachesPhase == 2) vm.cachesRecommencer()
        runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    fun ouvrir() {
        val a = vm.cachesCourante() ?: return
        if (vm.cachesSeul && !CacheAuto.pret(ctx)) { vm.cachesArreter(); return }   // coupe en route : on le dit, sans passer a la main
        vm.cachesLance = System.currentTimeMillis()
        if (vm.cachesSeul) {
            CacheAuto.attendre(a.pkg, a.nom)
            Toast.makeText(ctx, Tr.t("Je clique toute seule sur « Vider le cache »."), Toast.LENGTH_LONG).show()
        } else {
            CacheAuto.fini()
            Toast.makeText(ctx, Tr.t("Touche « Stockage », puis « Vider le cache », puis reviens à Clean Smart."), Toast.LENGTH_LONG).show()
        }
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg))) }
            .onFailure { vm.cachesPasser() }
    }

    DisposableEffect(vie) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                auto = CacheAuto.actif(ctx)
                val a = vm.cachesAcces()
                if (a != acces) acces = a
                if (a) {
                    if (vm.cachesPhase == 1) {
                        // retour de la page Android : on remesure (au moins 1,2 s après l'ouverture)
                        if (vm.cachesLance > 0 && System.currentTimeMillis() - vm.cachesLance > 1200) vm.cachesRetour()
                    } else if (vm.cachesPhase == 0) vm.cachesMesurer()
                }
            }
        }
        vie.lifecycle.addObserver(o)
        onDispose { vie.lifecycle.removeObserver(o) }
    }
    // on quitte l'écran en plein pas à pas (hors page Android) : on arrête, pour ne pas rouvrir une page toute seule plus tard
    DisposableEffect(Unit) { onDispose { CacheAuto.fini(); if (vm.cachesPhase == 1 && vm.cachesLance == 0L) vm.cachesArreter() } }
    // le service se branche une ou deux secondes apres l'ouverture de l'appli ou apres l'interrupteur
    LaunchedEffect(Unit) {
        while (true) {
            auto = CacheAuto.actif(ctx); pret = CacheAuto.pret(ctx)
            val visible = vie.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (visible && demande && pret && acces && vm.cachesPhase == 0 && !vm.caches.isNullOrEmpty()) { demande = false; vm.cachesDemarrerAuto() }
            // rien ne se passe plus et Clean Smart est a l'ecran : on passe a l'appli suivante
            if (visible && vm.cachesPhase == 1 && vm.cachesSeul && vm.cachesLance > 0 && CacheAuto.pkg == null &&
                System.currentTimeMillis() - vm.cachesLance > 4000) vm.cachesRetour()
            delay(700)
        }
    }
    LaunchedEffect(acces) { if (acces && vm.cachesPhase == 0 && vm.caches == null) vm.cachesMesurer() }

    // après la première appli, la page de la suivante s'ouvre toute seule (après un petit temps pour lire le résultat)
    LaunchedEffect(vm.cachesPhase, vm.cachesIndex, vm.cachesAuto) {
        if (vm.cachesPhase == 1 && vm.cachesAuto && vm.cachesLance == 0L) {
            delay(if (vm.cachesSeul) 1200 else 2500)
            if (vm.cachesPhase == 1 && vm.cachesAuto && vm.cachesLance == 0L) ouvrir()
        }
    }

    if (aideAllume) ResterAllumeDialog(accessibilite = ::activer) { aideAllume = false }

    val liste = vm.caches ?: emptyList()
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
        when {
            !acces -> item {
                BoxCard {
                    Text(Tr.t("🔓 Une autorisation, une seule fois"), fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Gap(6)
                    Text(Tr.t("Pour voir le cache de chaque appli, Clean Smart a besoin de « Accès aux données d'utilisation ». Rien n'est envoyé nulle part."),
                        color = Texte, fontSize = 15.sp, lineHeight = 21.sp)
                    Gap(10)
                    BigButton(Tr.t("🔓 Autoriser"), color = Vert) {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }
                            .recoverCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    }
                }
            }
            vm.cachesPhase == 1 -> item { PasAPas(vm, ::ouvrir) }
            vm.cachesPhase == 2 -> item { Fin(vm, pret, ::activer, { aideAllume = true }, fermer) }
            vm.caches == null -> item {
                BoxCard { Text(Tr.t("Je regarde le cache de tes applis…"), color = Gris, fontSize = 15.sp) }
            }
            liste.isEmpty() -> item {
                BoxCard {
                    Text(Tr.t("🎉 Aucun cache ne dépasse 50 Mo : il n'y a rien à vider."), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Texte)
                }
            }
            else -> {
                item { Bilan(vm, liste, auto, pret, ::activer) { aideAllume = true } }
                items(liste, key = { it.pkg }) { a -> LigneCache(a) }
            }
        }
    }
}

@Composable
private fun Bilan(vm: AppViewModel, liste: List<CacheAppli>, auto: Boolean, pret: Boolean, activer: () -> Unit, allume: () -> Unit) {
    val total = liste.sumOf { it.cache }
    BoxCard {
        Text(Tr.t("🧊 Les caches de tes applis"), fontWeight = FontWeight.Black, fontSize = 17.sp, color = Texte)
        Gap(4)
        Text(fmtBytes(total), fontWeight = FontWeight.Black, fontSize = 34.sp, color = Vert)
        Text(Tr.t("à récupérer dans %1", com.jmdargere.cleansmart.data.plural(liste.size, Tr.t("appli"))), color = Gris, fontSize = 14.sp)
        Gap(10)
        Text(Tr.t("Un cache, ce sont des copies temporaires que les applis gardent pour aller plus vite (images de Facebook, médias de WhatsApp, pages de Chrome…). Elles se recréent toutes seules : tu ne perds ni photo, ni message, ni mot de passe. La première ouverture d'une appli est juste un peu plus lente."),
            color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
        Gap(6)
        if (!auto) Text(Tr.t("Android ne laisse pas une appli vider les caches des autres. Je t'emmène donc appli par appli : sur chaque page, 2 touches (Stockage, puis Vider le cache), puis tu reviens et je passe à la suivante."),
            color = Gris, fontSize = 13.sp, lineHeight = 19.sp)
        Gap(10)
        if (auto && !pret) {
            Text(Tr.t("Le mode tout seul est coupé par Android. Dans Accessibilité, coupe l'interrupteur de Clean Smart, remets-le, puis reviens ici : je démarre sans rien te demander."),
                color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
            Gap(6)
            BigButton(Tr.t("Ouvrir Accessibilité"), color = Vert) { activer() }
            Gap(8)
            BigButton("🔋 " + Tr.t("Pour que ça reste allumé"), color = Bleu) { allume() }
        } else if (auto) {
            Text(Tr.t("Je clique moi-même sur « Vider le cache » pour chaque appli, puis je reviens ici."), color = Gris, fontSize = 13.sp, lineHeight = 19.sp)
            Gap(6)
            BigButton(Tr.t("⚡ Vider tout seul"), color = Vert) { vm.cachesDemarrerAuto() }
            Text("🔋 " + Tr.t("Pour que ça reste allumé") + " ›", color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { allume() }.padding(12.dp))
        } else {
            Text(Tr.t("Pour que Clean Smart clique tout seul sur « Vider le cache » à ta place, active-le une seule fois dans Accessibilité. Il ne touche qu'à ce bouton."),
                color = Gris, fontSize = 13.sp, lineHeight = 19.sp)
            Gap(6)
            BigButton(Tr.t("⚡ Activer le mode tout seul"), color = Vert) { activer() }
            Gap(6)
            Text(Tr.t("Si Android refuse (« Paramètre restreint ») : ouvre la page de Clean Smart dans les réglages du téléphone, touche ⋮ en haut à droite, puis « Autoriser les paramètres restreints »."),
                color = Gris, fontSize = 13.sp, lineHeight = 19.sp)
            Text(Tr.t("Je préfère le faire à la main ›"), color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { vm.cachesDemarrer() }.padding(12.dp))
        }
    }
}

@Composable
private fun PasAPas(vm: AppViewModel, ouvrir: () -> Unit) {
    val liste = vm.caches ?: emptyList()
    val a = vm.cachesCourante() ?: return
    val n = vm.cachesIndex + 1
    BoxCard {
        Text(Tr.t("Appli %1 sur %2", n.toString(), liste.size.toString()), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Gris)
        Gap(6)
        Box(Modifier.fillMaxWidth().height(10.dp).background(Carte2, RoundedCornerShape(5.dp))) {
            Box(Modifier.fillMaxWidth(((n - 1).toFloat() / liste.size).coerceIn(0.02f, 1f)).height(10.dp).background(Vert, RoundedCornerShape(5.dp)))
        }
        vm.cachesDernier?.let { (nom, gagne) ->
            Gap(10)
            Text(
                if (gagne > 0) Tr.t("✅ %1 : %2 récupérés", nom, fmtBytes(gagne)) else Tr.t("%1 : rien n'a changé (cache pas vidé)", nom),
                color = if (gagne > 0) Vert else Gris, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Gap(12)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconeAppli(a.pkg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.nom, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Texte, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Tr.t("Cache : %1", fmtBytes(a.cache)), color = Gris, fontSize = 14.sp)
            }
        }
        Gap(10)
        if (vm.cachesSeul) {
            Text(Tr.t("Je m'en occupe : ne touche à rien. La page de chaque appli s'ouvre, puis se referme toute seule."), color = Texte, fontSize = 15.sp, lineHeight = 21.sp)
        } else if (vm.cachesAuto && vm.cachesLance == 0L) {
            Text(Tr.t("Je t'emmène sur la page de %1 dans un instant…", a.nom), color = Texte, fontSize = 15.sp, lineHeight = 21.sp)
        } else {
            Text(Tr.t("Sur la page qui s'ouvre : touche « Stockage », puis « Vider le cache », puis reviens à Clean Smart."), color = Texte, fontSize = 15.sp, lineHeight = 21.sp)
            Gap(10)
            BigButton(Tr.t("Ouvrir la page de %1", a.nom), color = Vert) { ouvrir() }
        }
        Text(Tr.t("Passer cette appli ›"), color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { vm.cachesPasser() }.padding(12.dp))
        Text(Tr.t("Arrêter"), color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { vm.cachesArreter() }.padding(8.dp))
    }
}

@Composable
private fun Fin(vm: AppViewModel, pret: Boolean, activer: () -> Unit, allume: () -> Unit, fermer: () -> Unit) {
    BoxCard {
        if (vm.cachesLibere > 0) {
            Text(Tr.t("🎉 Terminé !"), fontWeight = FontWeight.Black, fontSize = 20.sp, color = Vert)
            Gap(4)
            Text(fmtBytes(vm.cachesLibere), fontWeight = FontWeight.Black, fontSize = 34.sp, color = Vert)
            Text(Tr.t("récupérés dans %1", com.jmdargere.cleansmart.data.plural(vm.cachesFaites, Tr.t("appli"))), color = Gris, fontSize = 14.sp)
        } else {
            Text(Tr.t("Rien n'a été vidé"), fontWeight = FontWeight.Black, fontSize = 18.sp, color = Texte)
            Gap(4)
            if (vm.cachesSeul) { if (pret && vm.cachesRatees.isNotEmpty()) Text(Tr.t("Le mode tout seul n'a réussi sur aucune appli. Envoie le rapport à l'auteur (Options › Réglages avancés) : il dit ce qui a bloqué."),
                color = Gris, fontSize = 14.sp, lineHeight = 20.sp) }
            else Text(Tr.t("Sur la page de chaque appli, il faut toucher « Stockage », puis « Vider le cache ». Tu peux recommencer quand tu veux."),
                color = Gris, fontSize = 14.sp, lineHeight = 20.sp)
        }
        if (vm.cachesLibere > 0 && vm.cachesPlaceApres > vm.cachesPlaceAvant) {
            Gap(8)
            Text(Tr.t("Place libre sur le téléphone : %1 → %2", fmtBytes(vm.cachesPlaceAvant), fmtBytes(vm.cachesPlaceApres)),
                fontWeight = FontWeight.Bold, color = Texte, fontSize = 15.sp)
        }
        vm.cachesDernier?.let { (nom, gagne) ->
            if (vm.cachesLibere > 0 && gagne > 0) { Gap(6); Text(Tr.t("Dernière : %1 (%2)", nom, fmtBytes(gagne)), color = Gris, fontSize = 13.sp) }
        }
        if (vm.cachesRatees.isNotEmpty()) { Gap(8); Text(Tr.t("Pas vidées : %1", vm.cachesRatees.joinToString(", ")), color = Gris, fontSize = 14.sp, lineHeight = 20.sp) }
        if (vm.cachesSeul && !pret) {
            Gap(8)
            Text(Tr.t("Le mode tout seul est coupé par Android. Dans Accessibilité, coupe l'interrupteur de Clean Smart, remets-le, puis reviens ici : je démarre sans rien te demander."),
                color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
            Gap(6)
            BigButton(Tr.t("Ouvrir Accessibilité"), color = Vert) { activer() }
            Gap(8)
            BigButton("🔋 " + Tr.t("Pour que ça reste allumé"), color = Bleu) { allume() }
        }
        Gap(12)
        BigButton(Tr.t("Terminé"), color = Vert) { fermer() }
        Text(Tr.t("Revoir les caches ›"), color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { vm.cachesRecommencer() }.padding(12.dp))
    }
}

@Composable
private fun IconeAppli(pkg: String) {
    val ctx = LocalContext.current
    val icone = remember(pkg) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    if (icone != null) Image(icone, null, Modifier.size(44.dp)) else Text("📱", fontSize = 32.sp)
}

@Composable
private fun LigneCache(a: CacheAppli) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Carte, RoundedCornerShape(14.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconeAppli(a.pkg)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.nom, fontWeight = FontWeight.Bold, color = Texte, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (a.regonfle > 0) Text(Tr.t("Revenu : +%1 en %2", fmtBytes(a.regonfle), com.jmdargere.cleansmart.data.plural(a.jours.coerceAtLeast(1), Tr.t("jour"))),
                color = Gris, fontSize = 12.sp)
        }
        Text(fmtBytes(a.cache), fontWeight = FontWeight.Bold, color = Violet2)
    }
}
