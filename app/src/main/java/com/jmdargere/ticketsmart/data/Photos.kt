package com.jmdargere.ticketsmart.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

object Photos {
    private const val COTE_MAX = 1800

    /** Lit la photo, la redresse (EXIF), la réduit et la renvoie en JPEG : assez fin pour lire un ticket, assez léger pour Internet. */
    suspend fun preparer(ctx: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val orient = ctx.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
            val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bornes) }
            var ech = 1
            while (max(bornes.outWidth, bornes.outHeight) / ech > COTE_MAX * 2) ech *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = ech }
            var bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@withContext null
            val m = Matrix()
            when (orient) {
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            }
            val grand = max(bmp.width, bmp.height)
            if (grand > COTE_MAX) {
                val k = COTE_MAX.toFloat() / grand
                m.postScale(k, k)
            }
            if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    class Qualite(val flou: Boolean, val sombre: Boolean, val surexpose: Boolean) {
        val refaire get() = flou || sombre || surexpose
        fun raison(): String = when {
            sombre -> "trop sombre"
            surexpose -> "trop claire (reflet ou flash)"
            else -> "floue"
        }
    }

    /** Alerte seulement quand la photo est NETTEMENT floue, sombre ou brûlée : on préfère lire une photo moyenne que refuser une bonne. */
    suspend fun qualite(jpeg: ByteArray): Qualite = withContext(Dispatchers.Default) {
        try {
            val brut = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return@withContext Qualite(false, false, false)
            val l = 480
            val h = max(1, brut.height * l / max(1, brut.width))
            val p = Bitmap.createScaledBitmap(brut, l, h, true)
            val px = IntArray(l * h)
            p.getPixels(px, 0, l, 0, 0, l, h)
            val g = IntArray(l * h) { i -> val c = px[i]; (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000 }
            var somme = 0.0; var somme2 = 0.0; var n = 0; var moy = 0.0
            for (v in g) moy += v
            moy /= g.size
            for (y in 1 until h - 1) for (x in 1 until l - 1) {
                val i = y * l + x
                val lap = 4 * g[i] - g[i - 1] - g[i + 1] - g[i - l] - g[i + l]
                somme += lap; somme2 += lap.toDouble() * lap; n++
            }
            val variance = if (n > 0) somme2 / n - (somme / n) * (somme / n) else 999.0
            Qualite(flou = variance < 25.0, sombre = moy < 35.0, surexpose = moy > 250.0)
        } catch (e: Exception) {
            Qualite(false, false, false)
        }
    }

    fun fichier(ctx: Context, nom: String) = File(File(ctx.filesDir, "photos").apply { mkdirs() }, nom)

    fun garder(ctx: Context, nom: String, jpeg: ByteArray) { fichier(ctx, nom).writeBytes(jpeg) }

    /** La photo d'une étiquette, recadrée sur son cadre si on le connaît, réduite à [cote] pixels. */
    fun vignette(ctx: Context, nom: String, boite: List<Int>?, cote: Int): Bitmap? {
        if (nom.isBlank()) return null
        val f = fichier(ctx, nom)
        if (!f.exists()) return null
        return try {
            var bmp = BitmapFactory.decodeFile(f.path) ?: return null
            if (boite != null && boite.size == 4) {
                val ymin = boite[0]; val xmin = boite[1]; val ymax = boite[2]; val xmax = boite[3]
                val mx = (xmax - xmin) * 0.08f; val my = (ymax - ymin) * 0.08f
                val x0 = (((xmin - mx) / 1000f) * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                val y0 = (((ymin - my) / 1000f) * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                val x1 = (((xmax + mx) / 1000f) * bmp.width).toInt().coerceIn(x0 + 1, bmp.width)
                val y1 = (((ymax + my) / 1000f) * bmp.height).toInt().coerceIn(y0 + 1, bmp.height)
                if (x1 - x0 > 30 && y1 - y0 > 30) bmp = Bitmap.createBitmap(bmp, x0, y0, x1 - x0, y1 - y0)
            }
            val grand = max(bmp.width, bmp.height)
            if (grand > cote) {
                val k = cote.toFloat() / grand
                bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
            }
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
