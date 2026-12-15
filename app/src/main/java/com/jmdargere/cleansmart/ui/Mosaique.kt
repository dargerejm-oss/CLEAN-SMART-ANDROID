package com.jmdargere.cleansmart.ui

import com.jmdargere.cleansmart.Tr

import android.util.Size
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jmdargere.cleansmart.AppViewModel
import com.jmdargere.cleansmart.data.MediaItem
import com.jmdargere.cleansmart.data.fmtBytes
import com.jmdargere.cleansmart.data.fmtDate
import com.jmdargere.cleansmart.data.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 2.3.6 : tri en mosaique. Toutes les photos a regarder d'un coup ; on touche seulement celles a jeter
 * (appui long = la voir en grand), puis un seul bouton : « Jeter N, garder les autres » ou « Tout garder ».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TriMosaique(vm: AppViewModel, list: List<MediaItem>, onTrash: () -> Unit, modifier: Modifier = Modifier) {
    val reste = list.drop(vm.swipeIndex)
    val jetees = vm.swipeTrash.map { it.key }.toSet()
    val nJeter = reste.count { it.key in jetees }
    var grand by remember { mutableStateOf<MediaItem?>(null) }
    Column(modifier) {
        Text(Tr.t("Touche les photos à jeter. Toutes les autres sont gardées. Appui long : la voir en grand."),
            color = Gris, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(2.dp)) {
            items(reste, key = { it.key }) { m ->
                val jete = m.key in jetees
                Box(Modifier.padding(3.dp).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Carte2)
                    .border(if (jete) 4.dp else 0.dp, if (jete) Rouge else Color.Transparent, RoundedCornerShape(10.dp))
                    .combinedClickable(onClick = { vm.mosaiqueBasculer(m) }, onLongClick = { grand = m })) {
                    Vignette(m, 360, Modifier.fillMaxSize())
                    if (jete) {
                        Box(Modifier.fillMaxSize().background(Color(0x66C62828)))
                        Text("✕", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Rouge, CircleShape).padding(8.dp, 2.dp))
                    }
                }
            }
        }
        Gap()
        if (nJeter > 0) {
            BigButton(Tr.t("🧹 Jeter %1, garder les autres", plural(nJeter, "photo")), color = Rouge) {
                vm.mosaiqueValider(); onTrash()
            }
        } else {
            BigButton(Tr.t("✋ Tout garder, ne rien trier (%1)", plural(reste.size, "photo")), color = Vert) { vm.mosaiqueValider() }
        }
    }
    grand?.let { m ->
        Dialog(onDismissRequest = { grand = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { grand = null }) {
                Vignette(m, 1600, Modifier.fillMaxSize(), ContentScale.Fit)
                Text("${fmtDate(m.date)} · ${fmtBytes(m.size)}   ·   " + Tr.t("Touche pour fermer"), color = Color.White, fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp)
                        .background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(12.dp, 6.dp))
            }
        }
    }
}

@Composable
internal fun Vignette(m: MediaItem, taille: Int, modifier: Modifier, echelle: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, m.key, taille) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                (if (com.jmdargere.cleansmart.data.Demo.estDemo(m.uri)) com.jmdargere.cleansmart.data.Demo.image(m.key, taille)
                else ctx.contentResolver.loadThumbnail(m.uri, Size(taille, taille), null)).asImageBitmap()
            }.getOrNull()
        }
    }
    bmp?.let { Image(it, null, modifier, contentScale = echelle) }
}
