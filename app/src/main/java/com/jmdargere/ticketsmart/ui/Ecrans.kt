package com.jmdargere.ticketsmart.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.jmdargere.ticketsmart.AppViewModel
import com.jmdargere.ticketsmart.Ecran
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.jmdargere.ticketsmart.data.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.UUID

@Composable
fun App(vm: AppViewModel) {
    BackHandler(enabled = vm.ecran != Ecran.ACCUEIL) { vm.retour() }
    Column(Modifier.fillMaxSize().background(Fond)) {
        when (vm.ecran) {
            Ecran.ACCUEIL -> Accueil(vm)
            Ecran.ETIQUETTES -> Etiquettes(vm)
            Ecran.TICKET -> TicketEcran(vm)
            Ecran.RESULTAT -> Resultat(vm)
            Ecran.REGLAGES -> EcranReglages(vm)
            Ecran.CAISSE -> Caisse(vm)
            Ecran.HISTORIQUE -> HistoriqueEcran(vm)
            Ecran.LISTE -> ListeEcran(vm)
            Ecran.MOIS -> MoisEcran(vm)
            Ecran.COMPARE -> CompareEcran(vm)
            Ecran.TRADUCTION -> TraductionEcran(vm)
        }
    }
    vm.occupe?.let { Occupe(it) }
    vm.message?.let { Info("Attention", it) { vm.message = null } }
}

/** Boutons « Photographier » et « Galerie » : renvoient les photos choisies. */
@Composable
private fun BoutonsPhoto(multiple: Boolean, onPhotos: (List<Uri>) -> Unit) {
    val ctx = LocalContext.current
    var attendu by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = attendu
        if (ok && u != null) onPhotos(listOf(u))
        attendu = null
    }
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { l ->
        if (l.isNotEmpty()) onPhotos(if (multiple) l else l.take(1))
    }
    GrosBouton("📷  Photographier", Bleu) {
        val f = File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "p_${UUID.randomUUID()}.jpg")
        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fichiers", f)
        attendu = u
        camera.launch(u)
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { galerie.launch("image/*") }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
        Text("🖼️  Choisir dans la galerie", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Corps(contenu: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = contenu)
}

@Composable
private fun Etape(n: Int, titre: String, texte: String) {
    Bloc(Carte2) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            (1..3).forEach { i ->
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (i <= n) Bleu else Color(0xFFB8BED0)), contentAlignment = Alignment.Center) {
                    Text("$i", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                if (i < 3) Box(Modifier.width(16.dp).height(3.dp).background(Color(0xFFB8BED0)))
            }
            Spacer(Modifier.width(12.dp))
            Text(titre, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Bleu)
        }
        Spacer(Modifier.height(8.dp))
        Text(texte, fontSize = 15.sp, color = Gris)
    }
}

// ------------------------------------------------------------------ accueil

@Composable
private fun Accueil(vm: AppViewModel) {
    Bandeau("TICKET SMART", droite = {
        Text("⚙", color = Color.White, fontSize = 26.sp, modifier = Modifier.clickable { vm.ecran = Ecran.REGLAGES }.padding(12.dp))
    })
    Corps {
        vm.maj?.let { n ->
            Bloc(OrangeClair) {
                Text("🆕 Nouvelle version ${n.nom}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Orange)
                Spacer(Modifier.height(8.dp))
                GrosBouton("⬇  Mettre à jour", Orange, hauteur = 52.dp) { vm.installerMaj() }
            }
        }
        if (!vm.aUneCle) {
            Bloc(OrangeClair) {
                Text("Pour commencer", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Orange)
                Spacer(Modifier.height(4.dp))
                Text("Il me faut ta clé Gemini gratuite pour lire les photos. Ça prend 2 minutes, je te guide.", fontSize = 15.sp)
                Spacer(Modifier.height(10.dp))
                GrosBouton("🔑  Mettre ma clé", Orange, hauteur = 52.dp) { vm.ecran = Ecran.REGLAGES }
            }
        }
        Text("Je compare ce que le magasin affiche avec ce qu'il t'a fait payer.", fontSize = 16.sp, color = Gris)
        GrosBouton("🛒  Nouvelle course", Vert, hauteur = 76.dp) { vm.nouvelleCourse() }
        GrosBouton("📝  Ma liste de courses" + if (vm.liste.isNotEmpty()) " (${vm.liste.count { !it.fait }})" else "", Violet, hauteur = 56.dp) { vm.ecran = Ecran.LISTE }
        val haus = remember(vm.courses) { Extras.hausses(Historique.construire(vm.courses)) }
        if (haus.isNotEmpty()) {
            Bloc(RougeClair, Modifier.clickable { vm.ecran = Ecran.HISTORIQUE }) {
                Text("⚠ ${haus.size} prix en hausse", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Rouge)
                Text("${haus[0].produit.nom} : +${Format.montant(haus[0].evol, haus[0].produit.devise)}", fontSize = 14.sp)
            }
        }
        if (vm.courses.any { it.ticket != null }) {
            GrosBouton("📈  Historique des prix", Turquoise, hauteur = 56.dp) { vm.ecran = Ecran.HISTORIQUE }
            GrosBouton("📅  Mon résumé du mois", Orange, hauteur = 56.dp) { vm.ecran = Ecran.MOIS }
        }
        val ctxV = LocalContext.current
        val versionNom = remember { runCatching { ctxV.packageManager.getPackageInfo(ctxV.packageName, 0).versionName }.getOrNull() ?: "" }
        if (vm.courses.isNotEmpty()) {
            Text("Mes dernières courses", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Texte, modifier = Modifier.padding(top = 8.dp))
            vm.courses.forEach { c -> LigneCourse(vm, c) }
        }
        Text("Version " + versionNom, fontSize = 13.sp, color = Gris, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun LigneCourse(vm: AppViewModel, c: Course) {
    var confirmer by remember { mutableStateOf(false) }
    val v = remember(c) { c.ticket?.let { Rapprocher.verifier(it, c.etiquettes, c.paires) } }
    val devise = c.ticket?.devise ?: ""
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Carte).clickable { vm.ouvrir(c) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.ticket?.magasin?.ifBlank { null } ?: "Course", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(c.date)), fontSize = 13.sp, color = Gris)
            when {
                v == null -> Text("Pas encore vérifiée", fontSize = 14.sp, color = Orange)
                v.tropCher -> Text("⚠ ${Format.montant(v.enPlus, devise)} de trop", fontSize = 14.sp, color = Rouge, fontWeight = FontWeight.Bold)
                else -> Text("✅ Prix justes", fontSize = 14.sp, color = Vert, fontWeight = FontWeight.Bold)
            }
        }
        Text("🗑", fontSize = 22.sp, modifier = Modifier.clickable { confirmer = true }.padding(10.dp))
    }
    if (confirmer) AlertDialog(
        onDismissRequest = { confirmer = false },
        title = { Text("Effacer cette course ?") },
        text = { Text("Elle disparaît de l'appli (tes photos du téléphone ne sont pas touchées).") },
        confirmButton = { TextButton(onClick = { confirmer = false; vm.supprimerCourse(c) }) { Text("Effacer", color = Rouge, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmer = false }) { Text("Garder") } },
    )
}

// ------------------------------------------------------------------ étape 1 : les étiquettes

@Composable
private fun Etiquettes(vm: AppViewModel) {
    val c = vm.course ?: return
    var edition by remember { mutableStateOf<Etiquette?>(null) }
    Bandeau("Prix affichés", onRetour = { vm.retour() })
    Corps {
        Etape(1, "Les étiquettes", "En magasin, photographie l'étiquette de prix de chaque article que tu mets dans ton panier. Plusieurs étiquettes sur une photo, c'est possible.")
        BoutonsPhoto(multiple = true) { vm.photosEtiquettes(it) }
        if (c.etiquettes.isNotEmpty()) {
            Text("${c.etiquettes.size} article${if (c.etiquettes.size > 1) "s" else ""} lu${if (c.etiquettes.size > 1) "s" else ""} · touche un article pour le corriger", fontSize = 15.sp, color = Gris)
            c.etiquettes.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Carte).clickable { edition = e }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.nom, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if (e.nomFr.isNotBlank() && e.nomFr != e.nom) Text(e.nomFr, fontSize = 13.sp, color = Gris)
                        if (e.condition.isNotBlank()) Text("🏷 Promo : ${e.condition}", fontSize = 13.sp, color = Orange, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Format.montant(e.prix, "") + if (e.unite != "piece" && e.unite != "autre") " /${e.unite}" else "", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Bleu)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("−", fontSize = 24.sp, color = Gris, modifier = Modifier.clickable { vm.changerQte(e, -1.0) }.padding(horizontal = 12.dp, vertical = 2.dp))
                            Text("×${Format.montant(e.qte, "")}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("+", fontSize = 24.sp, color = Bleu, modifier = Modifier.clickable { vm.changerQte(e, 1.0) }.padding(horizontal = 12.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
        if (c.etiquettes.isNotEmpty()) {
            val nb = c.etiquettes.sumOf { it.qte }.toInt()
            Bloc(VertClair) {
                Text("🛒 $nb article${if (nb > 1) "s" else ""} dans le panier · total affiché", fontSize = 15.sp, color = Gris)
                Text(Format.montant(Rapprocher.totalAffiche(c.etiquettes), vm.devise), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Vert)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("THB" to "฿ Baht", "EUR" to "€ Euro").forEach { (code, nom) ->
                        val sel = vm.devise == code
                        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) Bleu else Carte).clickable { vm.changerDevise(code) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(nom, color = if (sel) Color.White else Texte, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        TextButton(onClick = { edition = Etiquette(UUID.randomUUID().toString(), "", "", 0.0, "piece") }) { Text("✏️  Ajouter un article à la main", fontSize = 16.sp) }
        Spacer(Modifier.height(4.dp))
        GrosBouton(if (c.etiquettes.isEmpty()) "Juste le ticket (sans étiquettes)  ›" else "Étape suivante : le ticket  ›", Vert) { vm.ecran = Ecran.TICKET }
        if (c.etiquettes.isEmpty()) Text("Sans étiquettes, je compare ton ticket avec les prix que tu as déjà payés.", fontSize = 14.sp, color = Gris)
    }
    edition?.let { e ->
        EditEtiquette(e, onSauver = { vm.modifierEtiquette(it); edition = null }, onSupprimer = { vm.supprimerEtiquette(e); edition = null }, onFermer = { edition = null })
    }
}

@Composable
private fun EditEtiquette(e: Etiquette, onSauver: (Etiquette) -> Unit, onSupprimer: () -> Unit, onFermer: () -> Unit) {
    val ctx = LocalContext.current
    var nom by remember { mutableStateOf(e.nom) }
    var prix by remember { mutableStateOf(if (e.prix > 0) Format.nombre(e.prix.toString())?.let { Format.montant(it, "") } ?: "" else "") }
    var qte by remember { mutableStateOf(Format.montant(e.qte, "")) }
    var code by remember { mutableStateOf(e.code) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Article affiché", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(nom, { nom = it }, label = { Text("Nom") }, singleLine = true)
                OutlinedTextField(prix, { prix = it }, label = { Text("Prix affiché") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(qte, { qte = it }, label = { Text("Quantité dans le panier") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(code, { code = it.filter { c -> c.isDigit() } }, label = { Text("Code-barres (facultatif)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TextButton(onClick = {
                    runCatching { GmsBarcodeScanning.getClient(ctx).startScan().addOnSuccessListener { b -> b.rawValue?.let { code = it.filter { c -> c.isDigit() } } } }
                }) { Text("📷  Scanner le code-barres") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = Format.nombre(prix); val q = Format.nombre(qte) ?: 1.0
                if (nom.isNotBlank() && p != null && p > 0) onSauver(e.copy(nom = nom.trim(), prix = p, qte = if (q < 1.0) 1.0 else q, code = code))
            }) { Text("Enregistrer", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (e.nom.isNotBlank()) TextButton(onClick = onSupprimer) { Text("Retirer", color = Rouge) }
                TextButton(onClick = onFermer) { Text("Annuler") }
            }
        },
    )
}

// ------------------------------------------------------------------ étape 2 : le ticket

@Composable
private fun TicketEcran(vm: AppViewModel) {
    Bandeau("Ticket de caisse", onRetour = { vm.retour() })
    Corps {
        Etape(2, "Le ticket", "À la caisse, pose le ticket bien à plat, avec de la lumière, et photographie-le en entier. S'il est long, fais plusieurs photos dans l'ordre, de haut en bas.")
        BoutonsPhoto(multiple = true) { vm.photosTicket(it) }
        if (vm.nbPhotosTicket > 0) {
            Bloc(VertClair) {
                Text("📄 ${vm.nbPhotosTicket} photo${if (vm.nbPhotosTicket > 1) "s" else ""} du ticket prête${if (vm.nbPhotosTicket > 1) "s" else ""}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Vert)
                TextButton(onClick = { vm.retirerPhotosTicket() }) { Text("Recommencer les photos du ticket", color = Gris) }
            }
        }
        Spacer(Modifier.height(4.dp))
        GrosBouton("🔎  Vérifier mes prix", Vert, actif = vm.nbPhotosTicket > 0, hauteur = 76.dp) { vm.verifier() }
    }
}

// ------------------------------------------------------------------ résultat

@Composable
private fun Resultat(vm: AppViewModel) {
    val c = vm.course ?: return
    val t = c.ticket ?: return
    val ctx = LocalContext.current
    val v = remember(c) { Rapprocher.verifier(t, c.etiquettes, c.paires) }
    val d = t.devise
    var edition by remember { mutableStateOf<Controle?>(null) }
    Bandeau("Résultat", onRetour = { vm.retour() })
    Corps {
        if (v.tropCher) {
            Bloc(RougeClair) {
                Text("⚠ Tu as payé ${Format.montant(v.enPlus, d)} de trop", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Rouge)
                Text("sur ${v.nbPlusCher} article${if (v.nbPlusCher > 1) "s" else ""} par rapport au prix affiché. Montre ce détail à la caisse ou au service client.", fontSize = 15.sp, color = Texte)
                Spacer(Modifier.height(10.dp))
                GrosBouton("🧾  Mode caisse : à montrer à la caissière", Rouge, hauteur = 64.dp) { vm.ecran = Ecran.CAISSE }
            }
        } else {
            if (c.etiquettes.isNotEmpty()) Bloc(VertClair) {
                Text("✅ Tous les prix sont justes", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Vert)
                Text("${v.nbOk} article${if (v.nbOk > 1) "s" else ""} vérifié${if (v.nbOk > 1) "s" else ""}, aucun écart.", fontSize = 15.sp)
            }
        }
        if (v.enMoins > 0.01) Text("Bonne surprise : ${Format.montant(v.enMoins, d)} de moins que l'affichage sur certains articles.", fontSize = 15.sp, color = Vert)
        if (!v.totalCoherent) Bloc(OrangeClair) {
            Text("⚠ Le total ne tombe pas juste", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Orange)
            Text("Les lignes lues font ${Format.montant(v.totalCalcule, d)} alors que le ticket indique ${Format.montant(v.totalLu ?: 0.0, d)}. Une ligne est peut-être mal lue ou manquante : touche les lignes pour les corriger, ou refais la photo du ticket.", fontSize = 14.sp)
        }

        if (t.enThai) GrosBouton("🇫🇷  Mon ticket en français", Turquoise, hauteur = 60.dp) { vm.ecran = Ecran.TRADUCTION }

        val affiche = Rapprocher.totalAffiche(c.etiquettes)
        if (affiche > 0 && t.total != null) Text("Total des prix affichés (articles photographiés) : ${Format.montant(affiche, d)} · total du ticket : ${Format.montant(t.total, d)}", fontSize = 14.sp, color = Gris)

        val pc = v.controles.filter { it.statut == Statut.PLUS_CHER }
        val mc = v.controles.filter { it.statut == Statut.MOINS_CHER }
        val se = v.controles.filter { it.statut == Statut.SANS_ETIQUETTE }
        val ok = v.controles.filter { it.statut == Statut.OK }
        val alertes = remember(c, vm.courses) { Extras.alertesHistorique(c, vm.courses, pc.map { it.ligne.id }.toSet()) }
        if (alertes.isNotEmpty()) {
            Titre("Plus cher que d'habitude", Orange)
            alertes.forEach { a ->
                Bloc(OrangeClair) {
                    Text(a.ligne.nomFr.ifBlank { a.ligne.nom }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Aujourd'hui ${Format.montant(a.actuel, a.devise)} · d'habitude ${Format.montant(a.habituel, a.devise)} (sur ${a.nbReleves} achats)", fontSize = 14.sp)
                }
            }
            Text("Ce n'est pas une preuve : le prix a peut-être vraiment changé. Va regarder l'étiquette en rayon pour en être sûr.", fontSize = 13.sp, color = Gris)
        }
        Section("À réclamer", Rouge, pc, d, v) { edition = it }
        Section("Moins cher que l'affichage", Vert, mc, d, v) { edition = it }
        if (v.sansTicket.isNotEmpty()) {
            Titre("Photographiés mais absents du ticket", Orange)
            v.sansTicket.forEach { e ->
                Bloc(OrangeClair) {
                    Text(e.nom, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Affiché ${Format.montant(e.prix, d)}. Pas trouvé sur le ticket : oublié à la caisse, remis en rayon, ou lu autrement ?", fontSize = 14.sp, color = Gris)
                }
            }
        }
        Section("Promo à vérifier", Orange, v.controles.filter { it.statut == Statut.A_VERIFIER }, d, v) { edition = it }
        Section("Sans étiquette photographiée", Gris, se, d, v) { edition = it }
        if (se.isNotEmpty()) Text("Pour la prochaine fois : photographie aussi ces articles en rayon pour que je puisse les vérifier.", fontSize = 14.sp, color = Gris)
        Section("Prix justes", Vert, ok, d, v) { edition = it }

        Spacer(Modifier.height(4.dp))
        GrosBouton("📤  Partager ce résultat", Bleu, hauteur = 56.dp) {
            val texte = texteResume(t, v)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, texte) }, "Partager"))
        }
        TextButton(onClick = { vm.refaireTicket() }, modifier = Modifier.fillMaxWidth()) { Text("📷  Refaire la photo du ticket", fontSize = 16.sp) }
    }
    edition?.let { ct ->
        EditLigne(ct, c.etiquettes, onSauver = { l, et -> vm.modifierLigne(l); vm.changerPaire(l.id, et); edition = null }, onFermer = { edition = null })
    }
}

@Composable
private fun Titre(t: String, couleur: Color) = Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = couleur, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Section(titre: String, couleur: Color, liste: List<Controle>, devise: String, v: Verdict, onTouche: (Controle) -> Unit) {
    if (liste.isEmpty()) return
    Titre("$titre (${liste.size})", couleur)
    liste.forEach { ct ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Carte).clickable { onTouche(ct) }.padding(14.dp), verticalAlignment = Alignment.Top) {
            if (ct.etiquette != null && ct.etiquette.photo.isNotBlank() && ct.statut != Statut.OK && ct.statut != Statut.MOINS_CHER) {
                Vignette(ct.etiquette, Modifier.width(96.dp).heightIn(max = 110.dp), 300)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                NomsArticle(ct.ligne)
                val q = if (ct.ligne.quantite != 1.0) " × ${Format.montant(ct.ligne.quantite, "")}" else ""
                val paye = ct.ligne.total - ct.ligne.remise
                if (ct.etiquette != null) {
                    val lot = if (ct.etiquette.lot > 1.0) " (pour ${Format.montant(ct.etiquette.lot, "")} articles)" else ""
                    Text("Affiché : ${Format.montant(ct.etiquette.prix, devise)}$lot$q", fontSize = 14.sp, color = Gris)
                    Text("Payé : ${Format.montant(paye, devise)}" + if (ct.ligne.remise > 0) " (après remise de ${Format.montant(ct.ligne.remise, devise)})" else "", fontSize = 14.sp, color = Gris)
                    if (ct.statut == Statut.A_VERIFIER) Text("Promo ${ct.etiquette.condition}: il faut ${Format.montant(ct.etiquette.lot, "")} articles pour qu'elle joue. Vérifie sur le ticket.", fontSize = 14.sp, color = Orange)
                    else if (ct.statut != Statut.OK) Text("Écart : ${Format.ecart(ct.ecart, devise)}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (ct.ecart > 0) Rouge else Vert)
                } else {
                    Text("Payé : ${Format.montant(paye, devise)}$q", fontSize = 14.sp, color = Gris)
                }
            }
        }
    }
}

@Composable
private fun EditLigne(ct: Controle, etiquettes: List<Etiquette>, onSauver: (LigneTicket, String?) -> Unit, onFermer: () -> Unit) {
    val l = ct.ligne
    var nom by remember { mutableStateOf(l.nom) }
    var nomFr by remember { mutableStateOf(l.nomFr) }
    var qte by remember { mutableStateOf(Format.montant(l.quantite, "")) }
    var total by remember { mutableStateOf(Format.montant(l.total, "")) }
    var remise by remember { mutableStateOf(Format.montant(l.remise, "")) }
    var choix by remember { mutableStateOf(ct.etiquette?.id) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Ligne du ticket", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nom, { nom = it }, label = { Text("Article") }, singleLine = true)
                OutlinedTextField(nomFr, { nomFr = it }, label = { Text("Nom en français") }, singleLine = true)
                OutlinedTextField(qte, { qte = it }, label = { Text("Quantité") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(total, { total = it }, label = { Text("Montant de la ligne") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(remise, { remise = it }, label = { Text("Remise") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("Étiquette correspondante", fontWeight = FontWeight.Bold)
                val options = listOf<Etiquette?>(null) + etiquettes
                options.forEach { e ->
                    Row(Modifier.fillMaxWidth().clickable { choix = e?.id }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choix == e?.id, onClick = { choix = e?.id })
                        Text(if (e == null) "Aucune" else "${e.nom} · ${Format.montant(e.prix, "")}", fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val q = Format.nombre(qte); val t = Format.nombre(total); val r = Format.nombre(remise) ?: 0.0
                if (q != null && q > 0 && t != null) onSauver(l.copy(nom = nom.trim(), nomFr = nomFr.trim(), quantite = q, total = t, remise = r), choix)
            }) { Text("Enregistrer", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

private fun texteResume(t: Ticket, v: Verdict): String {
    val d = t.devise
    val sb = StringBuilder()
    sb.append("Vérification du ticket ${t.magasin} ${t.date}\n")
    if (v.tropCher) sb.append("Écart : ${Format.montant(v.enPlus, d)} payés en trop par rapport aux prix affichés.\n\n") else sb.append("Tous les prix sont conformes à l'affichage.\n\n")
    v.controles.filter { it.statut == Statut.PLUS_CHER }.forEach {
        sb.append("• ${nomsTexte(it.ligne)} : affiché ${Format.montant(it.etiquette!!.prix, d)}, payé ${Format.montant(it.ligne.total - it.ligne.remise, d)} (écart ${Format.ecart(it.ecart, d)})\n")
    }
    return sb.toString().trim()
}

// ------------------------------------------------------------------ réglages

@Composable
private fun EcranReglages(vm: AppViewModel) {
    val ctx = LocalContext.current
    var cle by remember { mutableStateOf(vm.cle) }
    var modele by remember { mutableStateOf(vm.modele) }
    Bandeau("Ma clé Gemini", onRetour = { vm.retour() })
    Corps {
        Bloc {
            Text("Langue · ภาษา · Language", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Bleu)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("fr" to "Français", "th" to "ไทย", "en" to "English").forEach { (code, nom) ->
                    val sel = Tr.langue == code
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) Bleu else Color(0xFFE8EDF3)).clickable { Tr.langue = code; vm.reglages.langue = code }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        androidx.compose.material3.Text(nom, color = if (sel) Color.White else Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
        Bloc {
            Text("Comment avoir ta clé (gratuite)", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Bleu)
            Spacer(Modifier.height(6.dp))
            Text("1. Touche le bouton bleu ci-dessous : la page Google s'ouvre.\n2. Connecte-toi avec ton compte Google.\n3. Touche « Créer une clé API » (ou « Create API key »).\n4. Touche « Copier » à côté de la clé.\n5. Reviens ici et touche « Coller ma clé ».", fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))
            GrosBouton("🌐  Ouvrir la page des clés", Bleu, hauteur = 52.dp) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
        }
        Bloc {
            OutlinedTextField(cle, { cle = it }, label = { Text("Ma clé") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val t = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                if (t.isNotBlank()) cle = t.trim()
            }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text("📋  Coller ma clé", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            Text("Ta clé reste sur ce téléphone. Les photos sont envoyées à Gemini seulement pendant la lecture.", fontSize = 13.sp, color = Gris)
        }
        GrosBouton("✅  Enregistrer et tester", Vert) { vm.enregistrerReglages(cle, modele); vm.testerCle() }
        vm.cleTestee?.let {
            if (it == "ok") Bloc(VertClair) { Text("✅ Ta clé fonctionne.", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Vert) }
            else Bloc(RougeClair) { Text(it, fontSize = 15.sp, color = Rouge) }
        }
        var avance by remember { mutableStateOf(false) }
        TextButton(onClick = { avance = !avance }) { Text(if (avance) "▲ Réglages avancés" else "▼ Réglages avancés", color = Gris) }
        if (avance) Bloc {
            OutlinedTextField(modele, { modele = it }, label = { Text("Modèle Gemini") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Laisse « ${Gemini.MODELE_DEFAUT} » sauf si on te dit de changer.", fontSize = 13.sp, color = Gris)
        }
    }
}
