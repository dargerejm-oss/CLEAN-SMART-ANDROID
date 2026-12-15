package com.jmdargere.cleansmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.BuildConfig
import com.jmdargere.cleansmart.Tr

/** 2.3.13 : le petit « ? » du bandeau du haut. Deux lignes pour dire ce que fait l'ecran. */
@Composable
fun AideDialog(titre: String, texte: String, ouvrirManuel: (() -> Unit)?, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Carte)) {
            Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("❓ " + titre, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Bleu, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(texte, color = Texte, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 23.sp)
                Spacer(Modifier.height(14.dp))
                BigButton(Tr.t("J'ai compris"), color = Vert, onClick = onClose)
                if (ouvrirManuel != null) TextButton(onClick = { onClose(); ouvrirManuel() }) {
                    Text(Tr.t("📖 Voir le mode d'emploi"), color = Violet, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Le texte d'aide d'un ecran (une ou deux phrases, sans jargon). */
fun texteAide(code: String): String = when (code) {
    "ACCUEIL" -> Tr.t("Touche le gros bouton vert : Clean Smart te guide, un écran après l'autre. Rien n'est effacé pour de bon avant 30 jours.")
    "PARCOURS" -> Tr.t("Les 5 ronds en haut montrent où tu en es. Touche le gros bouton pour continuer ; tu peux passer une étape.")
    "GUIDE" -> Tr.t("Suis les étapes dans l'ordre. Chaque étape te dit ce qu'elle va faire avant de le faire.")
    "GOOGLE" -> Tr.t("Ici tu copies toutes tes photos Google ou iCloud sur une clé ou un disque. C'est toi qui effaces à la fin, seulement quand tout est vérifié.")
    "CATEGORIE" -> Tr.t("Touche une photo pour la cocher, puis « Nettoyer ». Un appui long l'affiche en grand. Tout part à la corbeille, tu peux tout remettre.")
    "TRI" -> Tr.t("Une photo à la fois : glisse à gauche pour la jeter, à droite pour la garder.")
    "MAILS" -> Tr.t("Connecte ta messagerie, puis choisis : trier les expéditeurs, mettre l'important à l'abri ou vider les vieux mails. Tes mails de banque, d'impôts et de santé ne sont jamais touchés.")
    "MAIL_GUIDE" -> Tr.t("Quatre étapes pour une boîte mail en ordre. Les mails jetés vont dans la corbeille de ta messagerie, 30 jours.")
    "MAIL_TRI" -> Tr.t("Une carte par expéditeur : glisse à gauche pour jeter TOUS ses mails, à droite pour les garder.")
    "MAILS_SAUVER" -> Tr.t("Coche les mails à garder : ils sont copiés avec leurs pièces jointes dans ton dossier de sauvegarde. Si ça s'arrête, la fois suivante reprend là où c'était.")
    "MAILS_CORBEILLE" -> Tr.t("Les mails jetés par erreur sont ici pendant 30 jours. Touche-les pour les remettre dans ta boîte.")
    "OPTIONS" -> Tr.t("Les réglages restent simples. Ce qui est rare est dans « Réglages avancés ». Un souci ? « Envoyer le rapport » m'écrit un mail déjà rempli.")
    "INUTILES" -> Tr.t("Clean Smart cherche les fichiers temporaires et inutiles. Tes photos, vidéos et musiques ne sont jamais touchées. Ce qui est douteux attend 7 jours dans une corbeille.")
    "PHOTOS" -> Tr.t("Choisis une catégorie (doublons, photos ratées, captures…) pour voir ce que Clean Smart te propose. Rien n'est effacé sans que tu touches « Nettoyer ».")
    "APPLIS" -> Tr.t("Les applis qui prennent le plus de place, et celles que tu n'ouvres plus. Touche-en une pour la désinstaller, si tu le veux.")
    else -> ""
}

/** 2.3.13 : la fiche « Nouveautes », une seule fois apres chaque mise a jour. */
@Composable
fun NouveautesDialog(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Carte)) {
            Column(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎉 " + Tr.t("Nouveautés de la version %1", BuildConfig.VERSION_NAME), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                    color = Bleu, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                listOf(
                    Tr.t("🧊 Nouveau : « Vider les caches » (Facebook, WhatsApp, Chrome…). Je te guide appli par appli pour récupérer de la place."),
                    Tr.t("🎁 Un bonus à la fin du Ménage complet : « Fais tout pour moi » reste 100 % automatique."),
                    Tr.t("🔔 Un rappel par mois si les caches pèsent plus d'1 Go, et un bouton « 🧊 Caches » sur le widget."),
                    Tr.t("💬 Les vieux fichiers de messagerie (WhatsApp, Telegram) apparaissent dans « Téléphone »."),
                    Tr.t("👯 Les doublons de fichiers (documents, musiques…), « 📈 Mon historique » de la place gagnée et la sauvegarde vers un cloud."),
                    Tr.t("🛟 Nouveau : « Mettre à l'abri ». Tu choisis tes photos et tes mails à protéger, même des autres applis, avec un bouclier 🛡️ pour ne jamais les effacer."),
                ).forEach {
                    Text(it, color = Texte, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                Spacer(Modifier.height(14.dp))
                BigButton(Tr.t("J'ai compris"), color = Vert, onClick = onClose)
            }
        }
    }
}

/**
 * 2.3.13 : carte affichee sous une sauvegarde de mails quand certains mails ont ete sautes.
 * Rouge si l'un d'eux est IMPORTANT (banque, impots, sante, factures), orange sinon. Le bouton relance seulement ceux-la.
 */
@Composable
fun CarteSautes(vm: AppViewModel, modifier: Modifier = Modifier) {
    val n = vm.mailSautes.size
    if (n == 0 || vm.busy != null) return
    val grave = vm.mailSautesImportants > 0
    val couleur = if (grave) Rouge else Orange
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp).background(couleur.copy(alpha = 0.12f), RoundedCornerShape(16.dp)).padding(14.dp)) {
        Text(
            if (grave) Tr.t("🚨 %1 mail(s) important(s) ne sont PAS à l'abri", vm.mailSautesImportants)
            else Tr.t("⚠️ %1 mail(s) n'ont pas pu être sauvegardés", n),
            fontWeight = FontWeight.Black, fontSize = 16.sp, color = Texte)
        Spacer(Modifier.height(4.dp))
        Text(Tr.t("La messagerie ne les a pas envoyés à temps. Ce n'est pas grave : ils sont toujours dans ta boîte mail."), color = Texte, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(8.dp))
        BigButton(Tr.t("↩️ Réessayer ceux-là"), color = couleur) { vm.mailReessayer() }
    }
}
