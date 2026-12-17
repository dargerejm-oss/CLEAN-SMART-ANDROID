package com.jmdargere.ticketsmart.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream

/** Image « preuve » à montrer à la caisse ou à envoyer (LINE, mail…) : thaï + français, photo de l'étiquette, prix affiché, prix payé. */
object Preuve {
    private const val L = 1080
    private const val H_ENTETE = 360
    private const val H_LIGNE = 360

    private fun peinture(taille: Float, couleur: Int, gras: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = taille; color = couleur; typeface = if (gras) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun texte(cv: Canvas, s: String, x: Float, y: Float, p: Paint, largeur: Float) {
        var t = s
        while (t.length > 1 && p.measureText(t) > largeur) t = t.dropLast(1)
        if (t.length < s.length) t = t.dropLast(1) + "…"
        cv.drawText(t, x, y, p)
    }

    fun creer(ctx: Context, c: Course, v: Verdict): File {
        val t = c.ticket!!
        val d = t.devise
        val liste = v.controles.filter { it.statut == Statut.PLUS_CHER && it.etiquette != null }
        val h = H_ENTETE + liste.size * H_LIGNE + 150
        val bmp = Bitmap.createBitmap(L, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.WHITE)
        val rouge = Color.rgb(198, 40, 40)
        val gris = Color.rgb(95, 100, 117)
        val noir = Color.rgb(30, 34, 48)

        cv.drawRect(0f, 0f, L.toFloat(), 130f, Paint().apply { color = rouge })
        texte(cv, "ราคาในใบเสร็จไม่ตรงกับราคาบนป้าย", 40f, 62f, peinture(46f, Color.WHITE, true), L - 80f)
        texte(cv, "Les prix du ticket ne correspondent pas aux prix affichés", 40f, 108f, peinture(30f, Color.WHITE), L - 80f)
        texte(cv, listOf(t.magasin, t.date).filter { it.isNotBlank() }.joinToString("  ·  "), 40f, 185f, peinture(34f, noir, true), L - 80f)
        texte(cv, "รวมที่ต้องคืน  ·  Total à rembourser", 40f, 250f, peinture(34f, gris), L - 80f)
        texte(cv, Format.montant(v.enPlus, d), 40f, 335f, peinture(92f, rouge, true), L - 80f)

        var y = H_ENTETE.toFloat()
        for (ct in liste) {
            val e = ct.etiquette!!
            cv.drawRect(40f, y, L - 40f, y + 3f, Paint().apply { color = Color.rgb(220, 224, 235) })
            val bm = Photos.vignette(ctx, e.photo, e.boite, 640)
            if (bm != null) {
                val k = minOf(330f / bm.width, 300f / bm.height)
                val w = bm.width * k; val hh = bm.height * k
                cv.drawBitmap(bm, null, RectF(40f, y + 30f, 40f + w, y + 30f + hh), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val x = 410f; val lg = L - x - 40f
            val nom = ct.ligne.nom.ifBlank { ct.ligne.nomFr }
            texte(cv, nom, x, y + 62f, peinture(38f, noir, true), lg)
            if (ct.ligne.nomFr.isNotBlank() && ct.ligne.nomFr != nom) texte(cv, ct.ligne.nomFr, x, y + 104f, peinture(30f, gris), lg)
            texte(cv, "ราคาบนป้าย · Prix affiché : " + Format.montant(e.prix, d) + if (e.lot > 1.0) " /${Format.montant(e.lot, "")}" else "", x, y + 170f, peinture(32f, noir), lg)
            texte(cv, "ราคาตามใบเสร็จ · Prix payé : " + Format.montant(ct.ligne.total - ct.ligne.remise, d), x, y + 220f, peinture(32f, noir), lg)
            texte(cv, "ส่วนต่าง · Écart : " + Format.ecart(ct.ecart, d), x, y + 290f, peinture(42f, rouge, true), lg)
            y += H_LIGNE
        }
        texte(cv, "กรุณาคืนเงินส่วนต่าง · Merci de rembourser la différence", 40f, h - 60f, peinture(34f, rouge, true), L - 80f)

        val dossier = File(ctx.cacheDir, "partage").apply { mkdirs() }
        val f = File(dossier, "preuve_${c.id.take(8)}.jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return f
    }
}
