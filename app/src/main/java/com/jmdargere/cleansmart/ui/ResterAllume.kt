package com.jmdargere.cleansmart.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jmdargere.cleansmart.Tr

/**
 * 2.4.6 : « Pour que ça reste allumé ». Les Xiaomi / Redmi / POCO (et d'autres) arretent le service d'accessibilite pour
 * economiser la batterie : l'interrupteur reste coche mais « Ce service ne fonctionne pas ». Android interdit a une appli de
 * le rallumer elle-meme : on ouvre seulement les bonnes pages de reglages.
 */
object ResterAllume {
    val xiaomi: Boolean get() = listOf(android.os.Build.MANUFACTURER, android.os.Build.BRAND)
        .any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }

    /** Ouvre la premiere page qui existe sur ce telephone ; en dernier, la page de Clean Smart dans les reglages. */
    private fun ouvrir(ctx: Context, vararg pages: Intent) {
        val fiche = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
        for (p in pages.toList() + fiche) if (runCatching { ctx.startActivity(p) }.isSuccess) return
    }

    fun demarrage(ctx: Context) = ouvrir(ctx, Intent().setComponent(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))

    fun batterie(ctx: Context) =
        if (xiaomi) ouvrir(ctx, Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", ctx.packageName).putExtra("package_label", "Clean Smart"))
        else ouvrir(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

}

@Composable
fun ResterAllumeDialog(accessibilite: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val x = ResterAllume.xiaomi
    Dialog(onDismissRequest = onClose) {
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Carte)) {
            Column(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text("🔋 " + Tr.t("Pour que ça reste allumé"), fontWeight = FontWeight.Black, fontSize = 20.sp, color = Bleu)
                Gap(6)
                Text(Tr.t("Pour économiser la batterie, ton téléphone arrête Clean Smart, et l'interrupteur d'Accessibilité ne marche plus. Fais ces réglages une seule fois."),
                    color = Texte, fontSize = 15.sp, lineHeight = 21.sp)
                var n = 1
                if (x) Etape(n++, Tr.t("Dans la liste, allume l'interrupteur de Clean Smart."), Tr.t("Démarrage automatique")) { ResterAllume.demarrage(ctx) }
                Etape(n++, if (x) Tr.t("Choisis « Aucune restriction », puis reviens ici.") else Tr.t("Trouve Clean Smart et choisis « Ne pas optimiser » ou « Aucune restriction », puis reviens ici."),
                    Tr.t("Batterie")) { ResterAllume.batterie(ctx) }
                Etape(n++, Tr.t("Affiche les applis récentes, appuie longtemps sur Clean Smart et touche le cadenas, s'il y en a un."), null) {}
                Etape(n, Tr.t("Coupe l'interrupteur de Clean Smart, puis remets-le."), Tr.t("Ouvrir Accessibilité")) { onClose(); accessibilite() }
                Gap(14)
                Text(Tr.t("Après un redémarrage du téléphone, il faut parfois refaire seulement la dernière étape."), color = Gris, fontSize = 13.sp, lineHeight = 19.sp)
                Gap(10)
                BigButton(Tr.t("J'ai compris"), color = Vert, onClick = onClose)
            }
        }
    }
}

@Composable
private fun Etape(n: Int, texte: String, bouton: String?, action: () -> Unit) {
    Gap(14)
    Text("$n. $texte", color = Texte, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp)
    if (bouton != null) { Gap(6); BigButton(bouton, color = Bleu, onClick = action) }
}
