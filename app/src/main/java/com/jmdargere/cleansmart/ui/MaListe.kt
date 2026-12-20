package com.jmdargere.cleansmart.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jmdargere.cleansmart.Tr
import com.jmdargere.cleansmart.data.MaListe

/** 2.3.22 : « Ma liste protégée » : ce qui ne sera jamais touché par le ménage des mails. Modifiable ici. */
@Composable
fun MaListeEcran() {
    val ctx = LocalContext.current
    var mots by remember { mutableStateOf(MaListe.mots()) }
    var exp by remember { mutableStateOf(MaListe.expediteurs()) }
    var nouveauMot by remember { mutableStateOf("") }
    var nouvelExp by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(Tr.t("Tout ce qui est ici ne sera jamais touché par le ménage des mails."), color = Gris, fontSize = 14.sp)
        Gap(12)
        SectionTitle(Tr.t("🔤 Mots dans un mail"))
        mots.forEach { m -> InfoRow("✖", m, Tr.t("Touche pour retirer"), onClick = { MaListe.retirerMot(ctx, m); mots = MaListe.mots() }) }
        OutlinedTextField(value = nouveauMot, onValueChange = { nouveauMot = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), label = { Text(Tr.t("Un mot")) })
        OutlinedButton(onClick = { if (MaListe.ajouterMot(ctx, nouveauMot)) { nouveauMot = ""; mots = MaListe.mots() } }) {
            Text(Tr.t("➕ Ajouter ce mot"))
        }
        Gap(12)
        SectionTitle(Tr.t("👤 Expéditeurs"))
        exp.forEach { e -> InfoRow("✖", e, Tr.t("Touche pour retirer"), onClick = { MaListe.retirerExpediteur(ctx, e); exp = MaListe.expediteurs() }) }
        OutlinedTextField(value = nouvelExp, onValueChange = { nouvelExp = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), label = { Text(Tr.t("Une adresse ou un nom")) })
        OutlinedButton(onClick = { if (MaListe.ajouterExpediteur(ctx, nouvelExp)) { nouvelExp = ""; exp = MaListe.expediteurs() } }) {
            Text(Tr.t("➕ Ajouter cet expéditeur"))
        }
        Gap(12)
        Text(Tr.t("Les mails des administrations, banques, voyages, santé et assurances sont déjà protégés : ta liste s'y ajoute."),
            color = Gris, fontSize = 13.sp)
    }
}
