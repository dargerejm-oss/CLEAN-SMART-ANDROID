package com.jmdargere.cleansmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.Tr
import com.jmdargere.cleansmart.data.FicheContact
import com.jmdargere.cleansmart.data.plural

/**
 * 2.3.19 : liste de fiches de contacts (numeros sans nom, ou noms sans numero) : l'utilisateur coche celles a SUPPRIMER.
 * Rien ne part sans le bouton rouge ; le .vcf est fait d'abord si la sauvegarde est active.
 */
@Composable
fun ContactsChoixDialog(vm: AppViewModel, titre: String, fiches: List<FicheContact>, cochesParDefaut: Boolean, fermer: () -> Unit) {
    var coches by remember { mutableStateOf(if (cochesParDefaut) fiches.map { it.id }.toSet() else emptySet()) }
    Dialog(onDismissRequest = fermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Fond).padding(bottom = barreBas())) {
            Column(Modifier.fillMaxWidth().background(Bleu).padding(16.dp, 14.dp)) {
                Text(titre, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text(Tr.t("Décoche les fiches à garder."), color = Color(0xDDFFFFFF), fontSize = 13.sp)
                Text(Tr.t("Attention : la suppression est synchronisée avec ton compte (Google…)."), color = Color(0xDDFFFFFF), fontSize = 12.sp)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                items(fiches, key = { it.id }) { f ->
                    val suppr = f.id in coches
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .background(if (suppr) Carte else Vert.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .clickable { coches = if (suppr) coches - f.id else coches + f.id }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(f.texte, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Texte,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Checkbox(suppr, { coches = if (suppr) coches - f.id else coches + f.id }, colors = CheckboxDefaults.colors(checkedColor = Rouge))
                    }
                }
            }
            Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)) {
                if (vm.settings.backupBeforeDelete && vm.backupReady())
                    Text(Tr.t("Elles sont d'abord exportées en fichier .vcf dans ton dossier de sauvegarde."), color = Gris, fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 6.dp))
                BigButton(Tr.t("🗑️ Supprimer %1", plural(coches.size, "fiche")), color = Rouge, enabled = coches.isNotEmpty()) {
                    vm.supprimerContactsChoisis(coches.toList()); fermer()
                }
                TextButton(onClick = fermer, modifier = Modifier.fillMaxWidth()) { Text(Tr.t("Annuler, ne rien supprimer"), color = Gris) }
            }
        }
    }
}
