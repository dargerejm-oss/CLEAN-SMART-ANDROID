package com.jmdargere.cleansmart.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Un mois de l'historique : nom court (« déc. »), place libérée (octets), vrai si c'est le mois en cours. */
data class MoisLibere(val nom: String, val octets: Long, val courant: Boolean)

/**
 * 2.3.14 : historique de la place gagnée, mois par mois (préférences « historique », clé AAAAMM).
 * Ne contient que des totaux : jamais de nom de fichier ni de contenu.
 */
object Historique {
    private fun cle(c: Calendar) = c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1

    /** À appeler chaque fois que de la place est libérée (nettoyage, mails, caches, nuit…). */
    fun ajouter(ctx: Context, octets: Long) {
        if (octets <= 0) return
        val p = ctx.getSharedPreferences("historique", Context.MODE_PRIVATE)
        val k = cle(Calendar.getInstance()).toString()
        p.edit().putLong(k, p.getLong(k, 0) + octets).apply()
    }

    /** Les [n] derniers mois, le plus ancien d'abord (les mois sans rien valent 0). */
    fun mois(ctx: Context, n: Int = 6): List<MoisLibere> {
        val p = ctx.getSharedPreferences("historique", Context.MODE_PRIVATE)
        val nom = SimpleDateFormat("MMM", Locale.getDefault())
        val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -(n - 1)) }
        return (0 until n).map { i ->
            val m = MoisLibere(nom.format(Date(c.timeInMillis)), p.getLong(cle(c).toString(), 0), i == n - 1)
            c.add(Calendar.MONTH, 1)
            m
        }
    }
}
