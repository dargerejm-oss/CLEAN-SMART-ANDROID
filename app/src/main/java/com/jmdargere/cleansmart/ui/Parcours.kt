package com.jmdargere.cleansmart.ui

import com.jmdargere.cleansmart.Tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.data.fmtBytes
import com.jmdargere.cleansmart.data.fmtNum
import com.jmdargere.cleansmart.data.plural

/**
 * MENAGE COMPLET (2.2) : 5 tableaux l'un apres l'autre, toujours un seul gros bouton pour continuer.
 *  1 Je regarde tout · 2 Je nettoie tout seul (vert, sans risque) · 3 A toi de decider (orange, le personnel)
 *  4 Je mets a l'abri · 5 Bilan (tout est recuperable 30 jours, « annuler le menage d'aujourd'hui »).
 */
class ParcoursActions(
    val analyser: () -> Unit,
    val nettoyerSur: () -> Unit,
    val voirPhotos: () -> Unit,
    val donnerAccesFichiers: () -> Unit,
    val connecterMail: () -> Unit,
    val voirFichiers: () -> Unit,
    val viderCaches: () -> Unit,
    val abri: () -> Unit,
    val trierPhotos: () -> Unit,
    val trierMails: () -> Unit,
    val choisirDossier: () -> Unit,
    val annuler: () -> Unit,
    val activerDimanche: () -> Unit,
    val terminer: () -> Unit,
)

@Composable
fun Parcours(vm: AppViewModel, a: ParcoursActions, accesFichiers: Boolean) {
    var voirMails by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val e = vm.parcoursEtape
    // 2.3.6 : « Fais tout pour moi » enchaine les etapes tout seul
    androidx.compose.runtime.LaunchedEffect(e, vm.busy == null, vm.pcAuto) { vm.parcoursAutoSuite(a.nettoyerSur) }
    Column(Modifier.fillMaxSize()) {
        Etapes(e)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
            item {
                when (e) {
                    1 -> Etape1(vm, a, accesFichiers)
                    2 -> Etape2(vm, a, accesFichiers) { voirMails = true }
                    3 -> Etape3(vm, a)
                    4 -> Etape4(vm, a)
                    else -> Etape5(vm, a)
                }
            }
        }
    }
    if (voirMails) MailsSursDialog(vm) { voirMails = false }
}

/** La barre du haut : 5 ronds, celui ou l'on est en grand. */
@Composable
private fun Etapes(e: Int) {
    val noms = listOf(Tr.t("Je regarde"), Tr.t("Sans risque"), Tr.t("À toi"), Tr.t("À l'abri"), Tr.t("Bilan"))
    Column(Modifier.fillMaxWidth().background(Carte).padding(12.dp, 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            noms.forEachIndexed { i, nom ->
                val n = i + 1
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(if (n == e) 34.dp else 26.dp)
                        .background(if (n < e) Vert else if (n == e) couleurEtape(n) else Color(0xFFD5D9E2), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(if (n < e) "✓" else "$n", color = Color.White, fontWeight = FontWeight.Black, fontSize = if (n == e) 16.sp else 13.sp)
                    }
                    Text(nom, fontSize = 11.sp, color = if (n == e) Texte else Gris, fontWeight = if (n == e) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Gap(4)
        Text(Tr.t("Étape %1 sur %2", e, 5), color = Gris, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

private fun couleurEtape(n: Int) = when (n) { 2 -> Vert; 3 -> Orange; 4 -> Violet; 5 -> Vert; else -> Bleu }

/** En-tete colore d'une etape : grosse icone, titre, phrase qui rassure. */
@Composable
private fun EnTete(emoji: String, titre: String, texte: String, couleur: Color) {
    Column(Modifier.fillMaxWidth().background(couleur, RoundedCornerShape(20.dp)).padding(18.dp)) {
        Text(emoji, fontSize = 40.sp)
        Text(titre, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
        Gap(4)
        Text(texte, color = Color(0xEEFFFFFF), fontSize = 15.sp, lineHeight = 21.sp)
    }
    Gap(10)
}

/** Une ligne : icone, titre, explication, et a droite un petit bouton (ou « Fait ✔ »). */
@Composable
private fun Ligne(emoji: String, titre: String, texte: String, bouton: String? = null, fait: Boolean = false, onClick: () -> Unit = {}) {
    BoxCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 28.sp)
            RowGap(12)
            Column(Modifier.weight(1f)) {
                Text(titre, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Texte)
                Text(texte, color = Gris, fontSize = 14.sp, lineHeight = 19.sp)
            }
            if (fait) Text(Tr.t("Fait ✔"), color = Vert, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            else if (bouton != null) TextButton(onClick = onClick) { Text(bouton, color = Violet, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun PetitLien(texte: String, onClick: () -> Unit) {
    Text(texte, color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp))
}

// ------------------------------------------------------------------ 1. je regarde tout

@Composable
private fun Etape1(vm: AppViewModel, a: ParcoursActions, accesFichiers: Boolean) {
    EnTete("🔍", Tr.t("Je regarde tout"), Tr.t("Clean Smart regarde ton téléphone, tes photos et ta boîte mail. Rien n'est supprimé à cette étape."), Bleu)
    Ligne("📸", Tr.t("Photos"), Tr.t("Doublons, rafales, photos ratées, captures"))
    Ligne("🧹", Tr.t("Téléphone"),
        if (accesFichiers) Tr.t("Fichiers temporaires, miniatures, dossiers vides, restes d'applis")
        else Tr.t("Il faut donner une fois l'accès aux fichiers pour les nettoyer."),
        if (accesFichiers) null else Tr.t("Autoriser"), onClick = a.donnerAccesFichiers)
    Ligne("✉️", Tr.t("Mails"),
        if (vm.mailAccount.ready) vm.mailAccount.email else Tr.t("Boîte mail pas encore connectée"),
        if (vm.mailAccount.ready) null else Tr.t("Connecter"), onClick = a.connecterMail)
    Gap(8)
    BigButton(Tr.t("🔍 Commencer"), color = Vert, onClick = a.analyser)
    Gap(8)
    BigButton(Tr.t("⚡ Fais tout pour moi"), color = Violet) { vm.lancerAuto(); a.analyser() }
    Text(Tr.t("Je nettoie seulement ce qui est sans risque, je garde tout le reste et je te montre le bilan. Tu pourras tout annuler."),
        color = Gris, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

// ------------------------------------------------------------------ 2. ce que je nettoie tout seul

@Composable
private fun Etape2(vm: AppViewModel, a: ParcoursActions, accesFichiers: Boolean, voirMails: () -> Unit) {
    EnTete("✅", Tr.t("Ce que je nettoie tout seul"),
        Tr.t("Ici, il n'y a aucun risque : tu n'as rien à trier. Tout part dans une corbeille, récupérable pendant 30 jours."), Vert)
    val junk = vm.pcJunkSurs.sumOf { it.taille }
    Ligne("🧹", Tr.t("Téléphone"),
        if (!accesFichiers) Tr.t("Il faut donner une fois l'accès aux fichiers pour les nettoyer.")
        else if (vm.junk == null) Tr.t("Pas encore regardé")
        else if (vm.pcJunkSurs.isEmpty()) Tr.t("Rien à nettoyer")
        else Tr.t("%1 de fichiers inutiles : temporaires, miniatures, dossiers vides, restes d'applis.", fmtBytes(junk)),
        if (!accesFichiers) Tr.t("Autoriser") else if (vm.junk == null) Tr.t("Regarder") else if (vm.pcJunkSurs.isNotEmpty()) Tr.t("Voir") else null,
        onClick = if (!accesFichiers) a.donnerAccesFichiers else if (vm.junk == null) ({ vm.junkChercher() }) else a.voirFichiers)
    val safe = vm.safeItems
    Ligne("📸", Tr.t("Photos"),
        if (vm.media == null) Tr.t("Pas encore regardé")
        else if (safe.isEmpty()) Tr.t("Rien à nettoyer")
        else Tr.t("%1 · %2 : doublons, rafales en trop, photos noires ou blanches, captures de plus d'un mois. Les meilleures sont gardées.", plural(safe.size, "photo"), fmtBytes(safe.sumOf { it.size })),
        if (safe.isNotEmpty() || vm.safeGardees.isNotEmpty()) Tr.t("Voir") else null, onClick = a.voirPhotos)
    val mails = vm.pcMailsAJeter
    Ligne("✉️", Tr.t("Mails"),
        if (!vm.mailAccount.ready) Tr.t("Boîte mail pas encore connectée")
        else if (vm.mailRefuse) Tr.t("🔑 Ta messagerie refuse le mot de passe enregistré")
        else if (vm.pcMailErreur) Tr.t("La boîte mail n'a pas répondu : réessaie plus tard.")
        else if (mails.isEmpty() && vm.pcSpams == 0) Tr.t("Rien à nettoyer")
        else Tr.t("%1 : pubs, newsletters, notifications, doublons.", plural(mails.size, "mail")) +
                (if (vm.pcSpams > 0) " " + Tr.t("Et %1 dans le dossier Spam.", plural(vm.pcSpams, "spam")) else "") +
                " " + Tr.t("Les mails importants (banque, impôts, santé…) ne sont jamais touchés."),
        if (!vm.mailAccount.ready) Tr.t("Connecter") else if (vm.mailRefuse) Tr.t("Changer") else if (vm.pcMailsSurs.orEmpty().isNotEmpty()) Tr.t("Voir") else null,
        onClick = if (!vm.mailAccount.ready || vm.mailRefuse) a.connecterMail else voirMails)
    Gap(8)
    val rien = vm.pcJunkSurs.isEmpty() && safe.isEmpty() && mails.isEmpty() && vm.pcSpams == 0
    if (rien) BigButton(Tr.t("Rien à nettoyer · Suivant ›"), color = Vert) { vm.parcoursSuivant() }
    else {
        BigButton(Tr.t("🧹 Nettoyer tout ça"), color = Vert, onClick = a.nettoyerSur)
        if (safe.isNotEmpty()) Text(Tr.t("Android va te demander une confirmation pour les photos : réponds « Autoriser »."),
            color = Gris, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        PetitLien(Tr.t("Passer cette étape ›")) { vm.parcoursSuivant() }
    }
}

/** La liste des mails sans risque : on peut en garder certains en les touchant. */
@Composable
private fun MailsSursDialog(vm: AppViewModel, fermer: () -> Unit) {
    val tous = vm.pcMailsSurs.orEmpty()
    Dialog(onDismissRequest = fermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Fond).padding(bottom = barreBas())) {
            Column(Modifier.fillMaxWidth().background(Bleu).padding(16.dp, 14.dp)) {
                Text(Tr.t("✉️ Mails sans risque"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text(Tr.t("Touche un mail pour le garder."), color = Color(0xDDFFFFFF), fontSize = 13.sp)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                items(tous, key = { it.uid }) { m ->
                    val garde = m.uid in vm.pcMailsGardes
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .background(if (garde) Vert.copy(alpha = 0.12f) else Carte, RoundedCornerShape(12.dp))
                        .clickable { vm.pcMailBasculer(m.uid) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.from, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Texte, maxLines = 1)
                            Text(m.subject, color = Gris, fontSize = 13.sp, maxLines = 1)
                        }
                        Text(if (garde) Tr.t("Gardé ✔") else "🗑️", color = if (garde) Vert else Gris, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)) {
                BigButton(Tr.t("✓ C'est bon"), color = Vert, onClick = fermer)
            }
        }
    }
}

// ------------------------------------------------------------------ 3. a toi de decider

@Composable
private fun Etape3(vm: AppViewModel, a: ParcoursActions) {
    EnTete("🤔", Tr.t("À toi de décider"),
        Tr.t("Ici, c'est personnel : c'est toi qui choisis. Une chose à la fois : glisse à gauche pour jeter, à droite pour garder."), Orange)
    val photos = vm.reviewItems
    val photosFait = 2 in vm.guideDone || (vm.media != null && photos.isEmpty())
    Ligne("📸", Tr.t("Photos"),
        if (vm.media == null) Tr.t("Pas encore regardé")
        else if (photos.isEmpty()) Tr.t("Rien à trier")
        else Tr.t("%1 à regarder : un peu floues, reçues sur WhatsApp, captures récentes.", plural(photos.size, "photo")),
        if (photos.isNotEmpty()) Tr.t("Trier") else null, fait = photosFait, onClick = a.trierPhotos)
    if (photos.isNotEmpty() && !photosFait) PetitLien(Tr.t("✋ Tout garder, ne rien trier ›")) { vm.photosToutGarder() }
    val r = vm.mailResult
    val exp = vm.mailATrier
    val mailsFait = 2 in vm.mailGuideDone || (r != null && exp.isEmpty())
    Ligne("✉️", Tr.t("Mails"),
        if (!vm.mailAccount.ready) Tr.t("Boîte mail pas encore connectée")
        else if (r == null) Tr.t("Pas encore regardé")
        else if (exp.isEmpty()) Tr.t("Rien à trier")
        else Tr.t("%1 à trier : tu gardes ou tu jettes tous leurs mails.", plural(exp.size, Tr.t("expéditeur"))),
        if (exp.isNotEmpty() && vm.mailAccount.ready) Tr.t("Trier") else if (!vm.mailAccount.ready) Tr.t("Connecter") else null,
        fait = mailsFait && vm.mailAccount.ready, onClick = if (vm.mailAccount.ready) a.trierMails else a.connecterMail)
    if (vm.mailAccount.ready && exp.isNotEmpty() && !mailsFait) PetitLien(Tr.t("✋ Tout garder, ne rien trier ›")) { vm.mailToutGarder() }
    Gap(8)
    // 2.3.6 : partout le meme petit lien « Passer cette étape › » en bas quand ce n'est pas fini
    if (photosFait && (mailsFait || !vm.mailAccount.ready)) BigButton(Tr.t("Suivant ›"), color = Vert) { vm.parcoursSuivant() }
    else PetitLien(Tr.t("Passer cette étape ›")) { vm.parcoursSuivant() }
}

// ------------------------------------------------------------------ 4. je mets a l'abri

@Composable
private fun Etape4(vm: AppViewModel, a: ParcoursActions) {
    EnTete("💾", Tr.t("Je mets à l'abri"),
        Tr.t("Une copie de ce qui compte, sur une carte SD, une clé USB ou Google Drive. Seulement les bonnes photos : jamais les doublons ni les ratées."), Violet)
    val pret = vm.backupReady()
    if (!pret) Ligne("📁", Tr.t("Dossier de sauvegarde"), Tr.t("Choisis d'abord un dossier : carte SD, clé USB ou Google Drive."),
        Tr.t("Choisir"), onClick = a.choisirDossier)
    else Ligne("📁", Tr.t("Dossier de sauvegarde"), vm.backupFolderLabel(), Tr.t("Changer"), onClick = a.choisirDossier)
    // 2.3.14 : sauvegarde vers un cloud (dossier propose par OneDrive, Dropbox, Google Drive, Nextcloud dans le selecteur d'Android)
    val cloud = vm.backupCloud()
    if (!pret) Text(Tr.t("☁️ Un cloud marche aussi : dans la fenêtre qui s'ouvre, choisis un dossier OneDrive, Dropbox, Google Drive ou Nextcloud (s'il est proposé)."),
        color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
    else if (cloud != null) Text(Tr.t("☁️ Dossier dans le cloud (%1) : la copie est envoyée par l'appli %1. Garde le Wi-Fi et laisse-la finir : c'est plus lent qu'une clé USB.", cloud),
        color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
    Ligne("📸", Tr.t("Mes bonnes photos"), Tr.t("Les favoris vont aussi dans « Mes meilleures »."),
        if (pret) Tr.t("Sauvegarder") else null, fait = 3 in vm.guideDone) { vm.backupEverything() }
    if (vm.mailAccount.ready) Ligne("✉️", Tr.t("Mes mails importants"), Tr.t("Banque, impôts, santé, factures et tous les mails avec un PDF."),
        if (pret) Tr.t("Mettre à l'abri") else null, fait = 3 in vm.mailGuideDone) { vm.mailGuideSave() }
    Ligne("🛟", Tr.t("Choisir précisément"), Tr.t("Quels dossiers de photos, quels expéditeurs de mails, et ce que tu protèges pour toujours (🛡️)."), Tr.t("Choisir"), onClick = a.abri)
    CarteSautes(vm)
    Gap(8)
    val fini = 3 in vm.guideDone && (!vm.mailAccount.ready || 3 in vm.mailGuideDone)
    if (fini) BigButton(Tr.t("Suivant ›"), color = Vert) { vm.parcoursSuivant() }
    else PetitLien(Tr.t("Passer cette étape ›")) { vm.parcoursSuivant() }
}

// ------------------------------------------------------------------ 5. bilan

@Composable
private fun Etape5(vm: AppViewModel, a: ParcoursActions) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🎉", fontSize = 60.sp)
        Text(Tr.t("Ménage terminé !"), fontWeight = FontWeight.Black, fontSize = 26.sp, color = Vert)
    }
    Gap(10)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).background(Vert.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).padding(14.dp)) {
            Text(Tr.t("📱 Téléphone"), color = Gris, fontSize = 13.sp)
            Text(fmtBytes(vm.pcLibereTotal), color = Vert, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(Tr.t("libérés"), color = Gris, fontSize = 12.sp)
        }
        Column(Modifier.weight(1f).background(Violet.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).padding(14.dp)) {
            Text(Tr.t("✉️ Boîte mail"), color = Gris, fontSize = 13.sp)
            Text(fmtNum(vm.pcMails), color = Violet, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(Tr.t("mails à la corbeille"), color = Gris, fontSize = 12.sp)
        }
    }
    // 2.3.14 : BONUS apres le menage (jamais pendant « Fais tout pour moi ») : les caches des applis, 2 touches par appli
    LaunchedEffect(Unit) { if (vm.cachesAcces() && vm.caches == null) vm.cachesMesurer() }
    var bonusCache by remember { mutableStateOf(true) }
    val cachesListe = vm.caches
    // 2.4.4 : rien a vider : on le dit (au lieu de faire disparaitre le bonus)
    if (vm.cachesAcces() && cachesListe != null && cachesListe.isEmpty())
        BoxCard(onClick = a.viderCaches) {
            Text(Tr.t("🧊 Les caches de tes applis"), fontWeight = FontWeight.ExtraBold, color = Bleu, fontSize = 16.sp)
            Text(Tr.t("🎉 Aucun cache ne dépasse 50 Mo : il n'y a rien à vider."), color = Texte, fontSize = 14.sp)
        }
    if (bonusCache && (!vm.cachesAcces() || !cachesListe.isNullOrEmpty())) {
        Gap(10)
        Column(Modifier.fillMaxWidth().background(Bleu.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).border(2.dp, Bleu, RoundedCornerShape(16.dp)).padding(14.dp)) {
            Text(Tr.t("🧊 Bonus : les caches de tes applis"), fontWeight = FontWeight.ExtraBold, color = Bleu, fontSize = 16.sp)
            Text(
                if (!vm.cachesAcces()) Tr.t("Facebook, WhatsApp, Chrome… gardent des copies temporaires. Autorise une fois « Accès aux données d'utilisation » pour les voir et les vider.")
                else Tr.t("%1 à récupérer dans %2 (Facebook, WhatsApp, Chrome…). Je te guide appli par appli, ça prend 2 minutes. Rien n'est perdu : ça se recrée tout seul.",
                    fmtBytes(cachesListe.orEmpty().sumOf { it.cache }), plural(cachesListe.orEmpty().size, Tr.t("appli"))),
                color = Gris, fontSize = 14.sp, lineHeight = 19.sp)
            Gap(6)
            BigButton(Tr.t("Oui, vas-y"), color = Bleu, onClick = a.viderCaches)
            PetitLien(Tr.t("Pas maintenant")) { bonusCache = false }
        }
    }
    Gap(10)
    Column(Modifier.fillMaxWidth().background(Vert.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).padding(14.dp)) {
        Text(Tr.t("🛟 Rien n'est perdu"), fontWeight = FontWeight.ExtraBold, color = Vert, fontSize = 16.sp)
        Text(Tr.t("Tout ce qui est parti est dans une corbeille pendant 30 jours. Tu peux tout remettre d'un geste."),
            color = Gris, fontSize = 14.sp, lineHeight = 19.sp)
    }
    if (vm.peutAnnulerParcours) {
        Gap(8)
        OutlinedButton(onClick = a.annuler, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text(Tr.t("↩️ Annuler le ménage d'aujourd'hui"), color = Rouge, fontWeight = FontWeight.Bold)
        }
    }
    if (!vm.settings.sundayClean) {
        Gap(10)
        BoxCard {
            Text(Tr.t("✨ Et chaque dimanche, je le fais tout seul ?"), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Texte)
            Text(Tr.t("Seulement ce qui est sans risque (fichiers inutiles, spam, pubs). Tu reçois une petite notification avec la place gagnée."),
                color = Gris, fontSize = 14.sp, lineHeight = 19.sp)
            Gap(6)
            BigButton(Tr.t("Oui, chaque dimanche"), color = Violet, onClick = a.activerDimanche)
        }
    }
    Gap(12)
    BigButton(Tr.t("Terminer"), color = Vert, onClick = a.terminer)
}

// ------------------------------------------------------------------ feu tricolore de l'accueil

/** Sur l'accueil : vert = rien a faire, orange = quelque chose attend. Le toucher ouvre le Menage complet. */
@Composable
fun FeuMenage(vm: AppViewModel, onClick: () -> Unit) {
    val m = vm.media
    val jours = if (vm.dernierMenage > 0) ((System.currentTimeMillis() - vm.dernierMenage) / 86_400_000L).toInt() else -1
    val sur = vm.safeItems.sumOf { it.size } + vm.pcJunkSurs.sumOf { it.taille }
    val aDecider = if (m != null) vm.reviewItems.size else 0
    val (vert, texte) = when {
        m != null && sur == 0L && aDecider == 0 -> true to Tr.t("Tout est propre")
        m != null && sur > 0 && aDecider > 0 -> false to Tr.t("%1 à nettoyer sans risque · %2 attendent ta décision", fmtBytes(sur), plural(aDecider, "photo"))
        m != null && sur > 0 -> false to Tr.t("%1 à nettoyer sans risque", fmtBytes(sur))
        m != null -> false to Tr.t("%1 attendent ta décision", plural(aDecider, "photo"))
        jours < 0 -> false to Tr.t("Pas encore de ménage : touche ici pour commencer")
        jours == 0 -> true to Tr.t("Ménage fait aujourd'hui")
        jours <= 7 -> true to Tr.t("Ménage fait il y a %1", plural(jours, Tr.t("jour")))
        else -> false to Tr.t("Dernier ménage il y a %1", plural(jours, Tr.t("jour")))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Carte, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).background(if (vert) Vert else Orange, CircleShape))
        RowGap(10)
        Text(texte, color = Texte, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("›", color = Gris, fontSize = 20.sp)
    }
}
