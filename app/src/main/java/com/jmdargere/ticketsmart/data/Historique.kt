package com.jmdargere.ticketsmart.data

import kotlin.math.round

class Observation(val magasin: String, val date: Long, val prixPaye: Double, val prixAffiche: Double?, val devise: String)

class ProduitSuivi(val nom: String, val devise: String, val obs: List<Observation>, val cle: String = "") {
    /** Le prix payé le moins élevé. */
    val meilleur: Observation get() = obs.minByOrNull { it.prixPaye }!!
    val dernier: Observation get() = obs.maxByOrNull { it.date }!!
    val magasins: List<String> get() = obs.map { it.magasin }.distinct()

    /** Dernier prix de chaque magasin, avec l'évolution depuis la fois d'avant (+, −, 0 ou null s'il n'y a qu'un relevé). */
    fun parMagasin(): List<Triple<String, Observation, Double?>> = magasins.map { m ->
        val l = obs.filter { it.magasin == m }.sortedBy { it.date }
        val der = l.last()
        val evol = if (l.size >= 2) round((der.prixPaye - l[l.size - 2].prixPaye) * 100.0) / 100.0 else null
        Triple(m, der, evol)
    }.sortedBy { it.second.prixPaye }
}

/** Reconstruit l'historique à partir des courses déjà vérifiées : rien de plus à stocker. */
object Historique {
    /** Clé d'un article : le code-barres s'il existe, sinon le nom sans accents. */
    fun cleLigne(devise: String, l: LigneTicket, e: Etiquette?): String {
        val nom = l.nomFr.ifBlank { l.nom }.trim()
        val code = Rapprocher.codePropre(l.code).ifEmpty { e?.let { Rapprocher.codePropre(it.code) } ?: "" }
        return devise + "|" + if (code.isNotEmpty()) "code:$code" else Rapprocher.normaliser(nom)
    }

    fun construire(courses: List<Course>): List<ProduitSuivi> {
        val map = LinkedHashMap<String, Triple<String, String, MutableList<Observation>>>()
        for (c in courses) {
            val t = c.ticket ?: continue
            val magasin = t.magasin.trim().ifBlank { "Magasin ?" }
            for (l in t.lignes) {
                val nom = l.nomFr.ifBlank { l.nom }.trim()
                if (nom.isBlank()) continue
                val q = if (l.quantite > 0) l.quantite else 1.0
                val unitaire = round(((l.total - l.remise) / q) * 100.0) / 100.0
                val e = c.paires[l.id]?.let { id -> c.etiquettes.find { it.id == id } }
                val affiche = e?.let { it.prix / (if (it.lot > 1.0) it.lot else 1.0) }
                val code = Rapprocher.codePropre(l.code).ifEmpty { e?.let { Rapprocher.codePropre(it.code) } ?: "" }
                val cle = t.devise + "|" + if (code.isNotEmpty()) "code:$code" else Rapprocher.normaliser(nom)
                map.getOrPut(cle) { Triple(nom, t.devise, mutableListOf()) }.third += Observation(magasin, c.date, unitaire, affiche, t.devise)
            }
        }
        return map.entries.map { ProduitSuivi(it.value.first, it.value.second, it.value.third.sortedBy { o -> o.date }, it.key) }
            .sortedWith(compareByDescending<ProduitSuivi> { it.magasins.size }.thenByDescending { it.obs.size }.thenBy { it.nom })
    }
}
