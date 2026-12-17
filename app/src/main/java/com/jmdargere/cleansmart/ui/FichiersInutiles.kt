package com.jmdargere.cleansmart.ui

import com.jmdargere.cleansmart.Tr
import android.content.Intent
import android.graphics.BitmapFactory
import android.webkit.MimeTypeMap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.data.GroupeInutile
import com.jmdargere.cleansmart.data.fmtBytes
import com.jmdargere.cleansmart.data.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * 2.3.4 : voir les fichiers d'un groupe de « fichiers inutiles » AVANT d'accepter : nom, dossier, taille, date,
 * apercu des images. Toucher un fichier l'ouvre dans l'appli qui convient ; decocher le garde.
 */
@Composable
fun FichiersInutilesDialog(vm: AppViewModel, g: GroupeInutile, fermer: () -> Unit) {
    val ctx = LocalContext.current
    val racine = remember { android.os.Environment.getExternalStorageDirectory().path }
    val gardes = g.fichiers.count { it.path in vm.junkGardes }
    Dialog(onDismissRequest = fermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Fond).padding(bottom = barreBas())) {
            Column(Modifier.fillMaxWidth().background(Bleu).padding(16.dp, 14.dp)) {
                Text(g.emoji + "  " + g.titre, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text(Tr.t("Touche un fichier pour l'ouvrir. Décoche ceux à garder."), color = Color(0xDDFFFFFF), fontSize = 13.sp)
                if (gardes > 0) Text(Tr.t("Gardés : %1", plural(gardes, Tr.t("fichier"))), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp)) {
                items(g.fichiers, key = { it.path }) { f ->
                    val jete = f.path !in vm.junkGardes
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .background(if (jete) Carte else Vert.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .clickable { ouvrir(ctx, f) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Apercu(f)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(f.name.ifEmpty { f.path }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Texte,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(f.parent?.removePrefix(racine)?.ifEmpty { "/" } ?: "", color = Gris, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(infos(f), color = Gris, fontSize = 12.sp)
                        }
                        Checkbox(jete, { vm.junkBasculer(f) }, colors = CheckboxDefaults.colors(checkedColor = Rouge))
                    }
                }
            }
            Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)) {
                BigButton(Tr.t("✓ C'est bon"), color = Vert, onClick = fermer)
            }
        }
    }
}

/** Petite image pour les photos, sinon une icone selon le type de fichier. */
@Composable
private fun Apercu(f: File) {
    val ext = f.extension.lowercase()
    val image = ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
    var bmp by remember(f.path) { mutableStateOf<ImageBitmap?>(null) }
    if (image) LaunchedEffect(f.path) {
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                var n = 1
                while (o.outWidth / (n * 2) >= 96 && o.outHeight / (n * 2) >= 96) n *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Carte2), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.size(48.dp), contentScale = ContentScale.Crop)
        else Text(when {
            f.isDirectory -> "📂"
            image -> "🖼️"
            ext == "apk" -> "📦"
            ext in setOf("mp4", "mkv", "3gp", "webm", "mov") -> "🎬"
            ext in setOf("mp3", "m4a", "ogg", "opus", "wav", "aac") -> "🎵"
            ext in setOf("pdf") -> "📕"
            ext in setOf("txt", "log", "json", "xml") -> "🗒️"
            else -> "📄"
        }, fontSize = 22.sp)
    }
}

private fun infos(f: File): String {
    val date = if (f.lastModified() > 0) DateFormat.getDateInstance(DateFormat.SHORT).format(Date(f.lastModified())) else ""
    val taille = if (f.isDirectory) Tr.t("Dossier") else fmtBytes(f.length())
    return listOf(taille, date).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Ouvre le fichier dans l'appli qui convient (un dossier ou un fichier d'installation ne s'ouvre pas : ce serait risque). */
private fun ouvrir(ctx: android.content.Context, f: File) {
    if (f.isDirectory || !f.exists()) return
    if (f.extension.equals("apk", true)) return
    runCatching {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fichiers", f)
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, f.name))
    }
}
