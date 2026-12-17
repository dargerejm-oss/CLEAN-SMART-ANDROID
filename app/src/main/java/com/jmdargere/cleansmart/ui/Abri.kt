package com.jmdargere.cleansmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.Tr
import com.jmdargere.cleansmart.data.Proteges
import com.jmdargere.cleansmart.data.Regles
import com.jmdargere.cleansmart.data.fmtNum

/**
 * 2.3.14 : « 🛟 Mettre à l'abri » : tu choisis le dossier, les photos (par dossier), les mails (par expéditeur),
 * tu poses des 🛡️ (jamais effacé) puis tu lances. Tout est regroupé ici.
 */
@Composable
fun Abri(vm: AppViewModel, chooseFolder: () -> Unit) {
    val ctx = LocalContext.current
    var filtre by remember { mutableStateOf("") }
    var mesProteges by remember { mutableStateOf(false) }
    var voir by remember { mutableStateOf<String?>(null) }
    var voirMails by remember { mutableStateOf<String?>(null) }
    val trashLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onTrashResult(it.resultCode == android.app.Activity.RESULT_OK)
    }
    val effacerPhotos: (List<com.jmdargere.cleansmart.data.MediaItem>) -> Unit = { l ->
        vm.trashOriginals(l) { s -> trashLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(s).build()) }
    }
    var confirmer by remember { mutableStateOf<Confirm?>(null) }
    LaunchedEffect(vm.abriEnleverPhotos, vm.abriEnleverMails, vm.busy) {
        val p = vm.abriEnleverPhotos; val m = vm.abriEnleverMails
        if (vm.busy == null && (p.isNotEmpty() || m.isNotEmpty()) && confirmer == null) {
            confirmer = Confirm(Tr.t("Enlever du téléphone ?"),
                Tr.t("%1 photo(s) et %2 mail(s) bien copiés vont partir du téléphone. Ils restent récupérables environ 30 jours dans les corbeilles.", fmtNum(p.size), fmtNum(m.size)),
                Tr.t("Oui, enlever")) { if (p.isNotEmpty()) effacerPhotos(p); vm.abriEffacerMails(m) }
        }
    }
    confirmer?.let { ConfirmDialog(it) { confirmer = null; vm.abriEnleverFait() } }
    LaunchedEffect(Unit) { if (!vm.abriPret && vm.busy == null) vm.abriPreparer() else vm.abriRafraichir() }
    val v = vm.protegesVersion   // lu pour redessiner quand un 🛡️ change
    val dossiersProteges = remember(v) { Proteges.dossiers(ctx) }
    val mailsProteges = remember(v) { Proteges.mails(ctx) }
    val pret = vm.backupReady()
    val exp = remember(vm.abriExp, filtre) {
        val f = filtre.trim().lowercase()
        (if (f.isEmpty()) vm.abriExp else vm.abriExp.filter { f in it.email.lowercase() || f in it.name.lowercase() }).take(120)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 12.dp)) {
            // 1. deux protections, bien distinguees
            item {
                BoxCard {
                    Text(Tr.t("🛡️ Déjà protégé par Clean Smart"), fontWeight = FontWeight.Black, fontSize = 16.sp, color = Vert)
                    Gap(4)
                    Text(Tr.t("Clean Smart n'efface rien sans ton accord : tout passe par une corbeille, et ce que tu protèges n'est jamais proposé à la suppression."),
                        fontSize = 14.sp, lineHeight = 20.sp, color = Texte)
                    Gap(12)
                    Text(Tr.t("🛟 À l'abri : protégé même des autres applis"), fontWeight = FontWeight.Black, fontSize = 16.sp, color = Violet)
                    Gap(4)
                    Text(Tr.t("Une copie est mise en dehors du téléphone. Si une autre appli (galerie, nettoyeur, cloud…) efface un fichier, si le téléphone tombe en panne ou se perd, ta copie est là."),
                        fontSize = 14.sp, lineHeight = 20.sp, color = Texte)
                }
            }
            // 2. dossier de sauvegarde
            item {
                BoxCard {
                    InfoRow("📁", Tr.t("Où mettre à l'abri"), if (pret) vm.backupFolderLabel() else Tr.t("Choisis une carte SD, une clé USB ou un cloud"),
                        value = if (pret) Tr.t("Changer") else Tr.t("Choisir"), onClick = chooseFolder)
                    vm.backupCloud()?.let {
                        Text(Tr.t("☁️ Dossier dans le cloud (%1) : la copie est envoyée par l'appli %1. Garde le Wi-Fi et laisse-la finir : c'est plus lent qu'une clé USB.", it),
                            color = Gris, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
            if (vm.abriNouveaux > 0) item {
                Text(Tr.t("🔔 Depuis ta dernière mise à l'abri, tu as protégé %1 élément(s) de plus : lance la mise à l'abri pour les copier.", fmtNum(vm.abriNouveaux)),
                    color = Orange, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(4.dp, 8.dp))
            }
            // 3. photos
            item { SectionTitle(Tr.t("📸 PHOTOS : QUELS DOSSIERS")) }
            item {
                Text(Tr.t("Coche pour mettre à l'abri. Le bouclier 🛡️ protège le dossier pour toujours : Clean Smart ne l'efface jamais. Pour protéger une seule photo, touche 👁️ et choisis-la. Les doublons et photos ratées ne sont pas copiés."),
                    color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(4.dp, 0.dp, 4.dp, 6.dp))
            }
            if (!vm.abriPret) item { Text(Tr.t("Je prépare la liste…"), color = Gris, modifier = Modifier.padding(8.dp)) }
            items(vm.abriDossiers.take(80), key = { "d" + it.first }) { (nom, n) ->
                val on = nom in vm.abriDossiersSel
                val prot = nom in dossiersProteges
                LigneAbri(on, { vm.abriDossiersSel = if (on) vm.abriDossiersSel - nom else vm.abriDossiersSel + nom },
                    nom, Tr.t("%1 photos et vidéos", fmtNum(n)), prot, voir = if (vm.abriParDossier[nom] != null) ({ voir = nom }) else null) { vm.abriProtegerDossier(nom) }
            }
            // 4. mails
            item { SectionTitle(Tr.t("✉️ MAILS : QUELS EXPÉDITEURS")) }
            if (!vm.mailAccount.ready) item {
                Text(Tr.t("Connecte ta boîte mail dans « Mails » pour choisir ici les expéditeurs à mettre à l'abri."), color = Gris, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
            } else {
                item {
                    BoxCard {
                        Option(Tr.t("Tout sauvegarder (toute la boîte de réception)"), vm.abriTout) { vm.abriTout = it }
                        if (!vm.abriTout) {
                            Option(Tr.t("Tous les mails avec un PDF"), vm.abriPdf) { vm.abriPdf = it }
                            Option(Tr.t("Factures et papiers (impôts, contrats, attestations…)"), vm.abriFactures) { vm.abriFactures = it }
                        }
                    }
                }
                if (!vm.abriTout) {
                    item {
                        Text(Tr.t("Tes contacts, les banques, l'administration, la santé et tes expéditeurs protégés sont cochés d'office. Coche ou décoche les autres. Le bouclier 🛡️ garde l'expéditeur pour toujours."),
                            color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(4.dp, 6.dp))
                        OutlinedTextField(filtre, { filtre = it }, singleLine = true, label = { Text(Tr.t("Chercher un expéditeur")) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            TextButton(onClick = { vm.abriExpSel = vm.abriExpSel + exp.map { it.email } }) { Text(Tr.t("Tout cocher"), color = Violet) }
                            TextButton(onClick = { vm.abriExpSel = vm.abriExpSel - exp.map { it.email }.toSet() }) { Text(Tr.t("Rien"), color = Violet) }
                        }
                    }
                    items(exp, key = { "e" + it.email }) { s ->
                        val on = s.email in vm.abriExpSel
                        val prot = s.email in mailsProteges
                        LigneAbri(on, { vm.abriExpSel = if (on) vm.abriExpSel - s.email else vm.abriExpSel + s.email },
                            s.name.ifBlank { s.email }, s.email + " · " + Tr.t("%1 mails", fmtNum(s.count)), prot, voir = { voirMails = s.email }) { vm.abriProtegerExp(s.email) }
                    }
                }
            }
            item {
                Text(Tr.t("🛡️ Voir mes protégés"), color = Violet, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clickable { mesProteges = true }.padding(14.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("Après la copie, enlever du téléphone ce qui est bien copié (jamais les 🛡️, tes contacts ni les mails importants)"),
                Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = Texte)
            Switch(vm.abriEnlever, { vm.abriEnlever = it })
        }
        Box(Modifier.fillMaxWidth().padding(16.dp, 8.dp)) {
            BigButton(if (pret) Tr.t("🛟 Mettre à l'abri") else Tr.t("📁 Choisir d'abord le dossier"), color = Vert) {
                if (pret) vm.abriLancer() else chooseFolder()
            }
        }
    }
    if (mesProteges) MesProteges(vm) { mesProteges = false }
    voir?.let { PhotosDossier(vm, it, effacerPhotos) { voir = null } }
    voirMails?.let { MailsExpediteur(vm, it) { voirMails = null } }
}

@Composable
private fun Option(texte: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texte, Modifier.weight(1f), fontSize = 14.sp, color = Texte)
        Switch(on, change)
    }
}

@Composable
private fun LigneAbri(coche: Boolean, bascule: () -> Unit, titre: String, sous: String, protege: Boolean, voir: (() -> Unit)? = null, bouclier: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Carte, RoundedCornerShape(14.dp)).clickable(onClick = bascule).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(coche, { bascule() }, colors = CheckboxDefaults.colors(checkedColor = Violet))
        Column(Modifier.weight(1f)) {
            Text(titre, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Texte)
            Text(sous, color = Gris, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (voir != null) TextButton(onClick = voir) { Text("👁️", fontSize = 22.sp) }
        TextButton(onClick = bouclier) {
            Text(if (protege) "🛡️" else "🛡", fontSize = 22.sp, color = if (protege) Vert else Gris.copy(alpha = 0.5f))
        }
    }
}

/** 🛡️ Mes protégés : dossiers de photos et expéditeurs protégés (avec « Retirer »), et le petit journal. */
@Composable
private fun MesProteges(vm: AppViewModel, fermer: () -> Unit) {
    val ctx = LocalContext.current
    val v = vm.protegesVersion
    val dossiers = remember(v) { Proteges.dossiers(ctx).sorted() }
    val mails = remember(v) { Proteges.mails(ctx).sorted() }
    val journal = remember(v) { Proteges.journal(ctx).reversed().take(10) }
    Dialog(onDismissRequest = fermer) {
        androidx.compose.material3.Card(shape = RoundedCornerShape(24.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Carte)) {
            LazyColumn(Modifier.padding(20.dp)) {
                item {
                    Text(Tr.t("🛡️ Mes protégés"), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Bleu)
                    Gap(4)
                    Text(Tr.t("Clean Smart ne les efface jamais, et la mise à l'abri les copie toujours. Les photos en favori ⭐ sont protégées aussi."),
                        color = Gris, fontSize = 13.sp, lineHeight = 18.sp)
                    Gap(10)
                }
                if (dossiers.isEmpty() && mails.isEmpty()) item { Text(Tr.t("Rien n'est protégé pour l'instant."), color = Texte, fontSize = 14.sp) }
                items(dossiers, key = { "pd" + it }) { d ->
                    LigneRetirer("📁 $d") { vm.abriProtegerDossier(d) }
                }
                items(mails, key = { "pm" + it }) { m ->
                    LigneRetirer("✉️ $m") { vm.abriProtegerExp(m) }
                }
                if (journal.isNotEmpty()) item {
                    Gap(12)
                    Text(Tr.t("Journal"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Texte)
                    Text(journal.joinToString("\n"), color = Gris, fontSize = 12.sp, lineHeight = 17.sp)
                }
                item { Gap(12); BigButton(Tr.t("J'ai compris"), color = Vert, onClick = fermer) }
            }
        }
    }
}

@Composable
private fun LigneRetirer(texte: String, retirer: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(texte, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Texte)
        TextButton(onClick = retirer) { Text(Tr.t("Retirer"), color = Rouge, fontWeight = FontWeight.Bold) }
    }
}

/** 👁️ Les photos d'un dossier : touche une photo pour la protéger (🛡️) ou la retirer ; appui long = en grand. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PhotosDossier(vm: AppViewModel, dossier: String, effacer: (List<com.jmdargere.cleansmart.data.MediaItem>) -> Unit, fermer: () -> Unit) {
    val ctx = LocalContext.current
    val v = vm.protegesVersion
    val protegees = remember(v) { Proteges.photosCles(ctx) }
    val dossierProtege = remember(v) { dossier in Proteges.dossiers(ctx) }
    val liste = vm.abriParDossier[dossier].orEmpty()
    var grand by remember { mutableStateOf<com.jmdargere.cleansmart.data.MediaItem?>(null) }
    var effacerMode by remember { mutableStateOf(false) }
    var aEffacer by remember { mutableStateOf<Set<String>>(emptySet()) }
    androidx.compose.ui.window.Dialog(onDismissRequest = fermer,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Carte).padding(12.dp).padding(bottom = barreBas())) {
            Text("📁 $dossier", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Bleu)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BigButton(Tr.t("🛡️ Protéger"), color = if (!effacerMode) Vert else Gris) { effacerMode = false } }
                Box(Modifier.weight(1f)) { BigButton(Tr.t("🗑️ Effacer"), color = if (effacerMode) Rouge else Gris) { effacerMode = true } }
            }
            Text(if (effacerMode) Tr.t("Touche les photos à effacer. Elles iront dans la corbeille d'Android (30 jours). Une photo protégée ne peut pas être effacée : retire d'abord sa protection.")
                 else Tr.t("Touche une photo pour la protéger (🛡️) ou la retirer. Appui long : en grand.") +
                (if (dossierProtege) "  " + Tr.t("Le dossier entier est déjà protégé.") else ""),
                color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 6.dp))
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Fixed(3), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                gridItems(liste.take(600), key = { it.key }) { m ->
                    val prot = m.favorite || dossierProtege || m.key in protegees
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Gris.copy(alpha = 0.15f))
                        .combinedClickable(onClick = {
                            if (effacerMode) { if (!prot) aEffacer = if (m.key in aEffacer) aEffacer - m.key else aEffacer + m.key }
                            else if (!dossierProtege && !m.favorite) vm.abriProtegerPhoto(m)
                        }, onLongClick = { grand = m })) {
                        Vignette(m, 256, Modifier.fillMaxSize())
                        if (m.key in aEffacer) Box(Modifier.fillMaxSize().background(Color(0x88C62828)), contentAlignment = Alignment.Center) { Text("🗑️", fontSize = 28.sp) }
                        if (prot) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).background(Vert, RoundedCornerShape(50)).padding(5.dp, 1.dp)) {
                            Text("🛡️", fontSize = 16.sp)
                        }
                    }
                }
            }
            Gap(8)
            if (effacerMode && aEffacer.isNotEmpty()) {
                BigButton(Tr.t("🗑️ Effacer %1 photo(s)", fmtNum(aEffacer.size)), color = Rouge) {
                    effacer(liste.filter { it.key in aEffacer }); aEffacer = emptySet()
                }
                Gap(6)
            }
            BigButton(Tr.t("Fermer"), color = Vert, onClick = fermer)
        }
    }
    grand?.let { m ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { grand = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { grand = null }) {
                Vignette(m, 1024, Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Fit)
            }
        }
    }
}

/** 👁️ Les mails d'un expéditeur : touche un mail pour le protéger (🛡️) ou retirer la protection. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MailsExpediteur(vm: AppViewModel, email: String, fermer: () -> Unit) {
    val ctx = LocalContext.current
    val v = vm.protegesVersion
    val protegesUid = remember(v) { Proteges.mailsUid(ctx, vm.mailAccount.email) }
    val expProtege = remember(v) { email.lowercase() in Proteges.mails(ctx) }
    var liste by remember { mutableStateOf<List<com.jmdargere.cleansmart.data.BigMail>?>(null) }
    var effacerMode by remember { mutableStateOf(false) }
    var aEffacer by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var sur by remember { mutableStateOf(false) }
    var lire by remember { mutableStateOf<com.jmdargere.cleansmart.data.BigMail?>(null) }
    LaunchedEffect(email) { liste = vm.abriMailsDe(email) }
    val fmt = remember { java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()) }
    androidx.compose.ui.window.Dialog(onDismissRequest = fermer,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Carte).padding(12.dp).padding(bottom = barreBas())) {
            Text("✉️ $email", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Bleu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!expProtege) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BigButton(Tr.t("🛡️ Protéger"), color = if (!effacerMode) Vert else Gris) { effacerMode = false } }
                Box(Modifier.weight(1f)) { BigButton(Tr.t("🗑️ Effacer"), color = if (effacerMode) Rouge else Gris) { effacerMode = true } }
            }
            Text(Tr.t("Appui long sur un mail : le lire."), color = Violet, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text((if (effacerMode) Tr.t("Touche les mails à effacer. Ils iront dans la corbeille de ton compte (30 jours). Un mail protégé ne peut pas être effacé.")
                  else Tr.t("Touche un mail pour le protéger (🛡️) ou retirer la protection.")) +
                (if (expProtege) "  " + Tr.t("Cet expéditeur est déjà protégé en entier.") else ""),
                color = Gris, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 6.dp))
            val l = liste
            if (l == null) Text(Tr.t("Je lis les mails…"), color = Gris, modifier = Modifier.padding(8.dp))
            else if (l.isEmpty()) Text(Tr.t("Aucun mail trouvé."), color = Gris, modifier = Modifier.padding(8.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(l.orEmpty(), key = { it.uid }) { m ->
                    val prot = expProtege || m.uid in protegesUid
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Carte2, RoundedCornerShape(12.dp))
                        .combinedClickable(onLongClick = { lire = m }, onClick = {
                            if (expProtege) return@combinedClickable
                            if (effacerMode) { if (m.uid !in protegesUid) aEffacer = if (m.uid in aEffacer) aEffacer - m.uid else aEffacer + m.uid }
                            else vm.abriProtegerMail(m)
                        }).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.subject.ifBlank { Tr.t("(sans objet)") }, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Texte)
                            Text(fmt.format(java.util.Date(m.date)), color = Gris, fontSize = 12.sp)
                        }
                        if (m.uid in aEffacer) Text("🗑️", fontSize = 22.sp) else if (prot) Text("🛡️", fontSize = 22.sp, color = Vert)
                    }
                }
            }
            Gap(8)
            if (effacerMode && aEffacer.isNotEmpty()) {
                BigButton(Tr.t("🗑️ Mettre %1 mail(s) à la corbeille", fmtNum(aEffacer.size)), color = Rouge) { sur = true }
                Gap(6)
            }
            BigButton(Tr.t("Fermer"), color = Vert, onClick = fermer)
        }
    }
    lire?.let { m -> LireMail(vm, m) { lire = null } }
    if (sur) ConfirmDialog(Confirm(Tr.t("Mettre à la corbeille ?"), Tr.t("Ces mails iront dans la corbeille de ton compte, récupérables environ 30 jours."),
        Tr.t("Oui, enlever")) {
        val l = aEffacer.toList(); aEffacer = emptySet(); vm.abriEffacerMails(l)
        liste = liste?.filter { it.uid !in l }
    }) { sur = false }
}

/** Lecture d'un mail, sans le marquer « lu ». */
@Composable
private fun LireMail(vm: AppViewModel, m: com.jmdargere.cleansmart.data.BigMail, fermer: () -> Unit) {
    var contenu by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var fini by remember { mutableStateOf(false) }
    LaunchedEffect(m.uid) { contenu = vm.abriLireMail(m.uid); fini = true }
    androidx.compose.ui.window.Dialog(onDismissRequest = fermer,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Carte).padding(14.dp).padding(bottom = barreBas())) {
            Text(m.subject.ifBlank { Tr.t("(sans objet)") }, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Bleu)
            Text(m.from + " · " + java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(m.date)), color = Gris, fontSize = 12.sp)
            Gap(8)
            val c = contenu
            Column(Modifier.weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                if (!fini) Text(Tr.t("Je lis le mail…"), color = Gris)
                else if (c == null || (c.first.isBlank() && c.second.isEmpty())) Text(Tr.t("Mail illisible ou vide."), color = Gris)
                else {
                    if (c.second.isNotEmpty()) Text("📎 " + Tr.t("Pièces jointes : %1", c.second.joinToString(", ")), color = Violet, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Gap(6)
                    Text(c.first, color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            Gap(8)
            BigButton(Tr.t("Fermer"), color = Vert, onClick = fermer)
        }
    }
}
