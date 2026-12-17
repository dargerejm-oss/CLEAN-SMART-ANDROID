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
}
