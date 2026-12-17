package com.jmdargere.ticketsmart.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LigneListe(val id: String, val texte: String, val fait: Boolean)

/** Liste de courses à cocher, gardée sur le téléphone. */
object Liste {
    private fun p(ctx: Context) = ctx.getSharedPreferences("liste", Context.MODE_PRIVATE)

    fun lire(ctx: Context): List<LigneListe> = try {
        val a = JSONArray(p(ctx).getString("lignes", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> LigneListe(o.getString("id"), o.getString("texte"), o.optBoolean("fait")) } }
    } catch (e: Exception) { emptyList() }

    fun ecrire(ctx: Context, l: List<LigneListe>) {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("id", it.id).put("texte", it.texte).put("fait", it.fait)) }
        p(ctx).edit().putString("lignes", a.toString()).apply()
    }
}

class MoisResume(val mois: String, val courses: Int, val aReclamer: Map<String, Double>, val nbEcarts: Int)

object Extras {
    /** Par mois : nombre de courses vérifiées et argent à réclamer (par monnaie). */
    fun resumeDuMois(courses: List<Course>): List<MoisResume> {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        return courses.filter { it.ticket != null }.groupBy { fmt.format(Date(it.date)) }.map { (mois, l) ->
            val somme = LinkedHashMap<String, Double>(); var nb = 0
            for (c in l) {
                val t = c.ticket ?: continue
                val v = Rapprocher.verifier(t, c.etiquettes, c.paires)
                val ecarts = v.controles.filter { it.statut == Statut.PLUS_CHER }
                if (ecarts.isNotEmpty()) { somme[t.devise] = (somme[t.devise] ?: 0.0) + v.enPlus; nb += ecarts.size }
            }
            MoisResume(mois, l.size, somme, nb)
        }.sortedByDescending { it.mois }.take(12)
    }

    class Hausse(val produit: ProduitSuivi, val magasin: String, val evol: Double, val prix: Double)

    /** Articles dont le dernier prix payé dans un magasin est plus haut que la fois d'avant. */
    fun hausses(produits: List<ProduitSuivi>): List<Hausse> =
        produits.flatMap { p -> p.parMagasin().filter { (it.third ?: 0.0) > 0.0 }.map { Hausse(p, it.first, it.third!!, it.second.prixPaye) } }
            .sortedByDescending { it.evol / (it.prix - it.evol).coerceAtLeast(0.01) }

    /** Écrit l'historique en fichier tableau (CSV, s'ouvre dans Excel / Google Sheets). */
    fun exporterCsv(ctx: Context, courses: List<Course>): File {
        val d = File(ctx.cacheDir, "partage").apply { mkdirs() }
        val f = File(d, "historique_prix.csv")
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("\uFEFFdate;magasin;article;quantite;prix_unitaire_paye;prix_affiche;devise;code\n")
        for (c in courses.sortedBy { it.date }) {
            val t = c.ticket ?: continue
            for (l in t.lignes) {
                val e = c.paires[l.id]?.let { id -> c.etiquettes.find { it.id == id } }
                val qte = if (l.quantite > 0) l.quantite else 1.0
                val paye = (l.total - l.remise) / qte
                val aff = e?.let { it.prix / (if (it.lot > 1.0) it.lot else 1.0) }
                sb.append(fmt.format(Date(c.date))).append(';').append(q(t.magasin)).append(';').append(q(l.nomFr.ifBlank { l.nom })).append(';')
                    .append(qte).append(';').append("%.2f".format(Locale.ROOT, paye)).append(';').append(aff?.let { "%.2f".format(Locale.ROOT, it) } ?: "")
                    .append(';').append(t.devise).append(';').append(Rapprocher.codePropre(l.code).ifEmpty { e?.code ?: "" }).append('\n')
            }
        }
        f.writeText(sb.toString())
        return f
    }
}
