package com.jmdargere.ticketsmart.data

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

/** Les calculs : jamais confiés à l'IA. */
object Rapprocher {
    private val POIDS = setOf("kg", "100g", "litre", "l", "g")

    private fun arrondi(v: Double) = round(v * 100.0) / 100.0

    /** Total des prix affichés des articles du panier (prix à l'unité × quantité). */
    fun totalAffiche(et: List<Etiquette>): Double = arrondi(et.sumOf { it.prix / (if (it.lot > 1.0) it.lot else 1.0) * it.qte })

    fun verifier(t: Ticket, etiquettes: List<Etiquette>, paires: Map<String, String>): Verdict {
        val parId = etiquettes.associateBy { it.id }
        val utilisees = mutableSetOf<String>()
        val controles = t.lignes.map { l ->
            val e = paires[l.id]?.let { parId[it] }
            if (e == null) {
                Controle(l, null, Statut.SANS_ETIQUETTE, 0.0)
            } else {
                utilisees += e.id
                val q = if (l.quantite > 0) l.quantite else 1.0
                val poids = e.unite.lowercase() in POIDS && l.prixUnitaire != null
                val lot = if (e.lot > 1.0) e.lot else 1.0
                if (!poids && lot > 1.0 && (q % lot) > 0.001) {
                    // promotion « N pour X » : pas assez d'articles pour qu'elle joue, on ne conclut pas
                    Controle(l, e, Statut.A_VERIFIER, 0.0)
                } else {
                    val ecart = if (poids) {
                        arrondi((l.prixUnitaire!! - e.prix) * q)
                    } else {
                        arrondi((l.total - l.remise) - e.prix / lot * q)
                    }
                    val st = when {
                        abs(ecart) < 0.02 -> Statut.OK
                        ecart > 0 -> Statut.PLUS_CHER
                        else -> Statut.MOINS_CHER
                    }
                    Controle(l, e, st, ecart)
                }
            }
        }
        val calcule = arrondi(t.lignes.sumOf { it.total - it.remise } - t.remisesGlobales)
        val coherent = t.total == null || abs(calcule - t.total) <= max(0.1, abs(t.total) * 0.005)
        return Verdict(controles, etiquettes.filter { it.id !in utilisees }, t.total, calcule, coherent)
    }

    /** Chiffres du code sans les zéros de tête ; vide si trop court pour être fiable. */
    fun codePropre(c: String): String = c.filter { it.isDigit() }.trimStart('0').takeIf { it.length >= 6 } ?: ""

    /** Même code-barres sur l'étiquette et sur le ticket : l'association est sûre. */
    fun apparierParCode(etiquettes: List<Etiquette>, t: Ticket): Map<String, String> {
        val res = LinkedHashMap<String, String>(); val prises = mutableSetOf<String>()
        for (l in t.lignes) {
            val cl = codePropre(l.code); if (cl.isEmpty()) continue
            val e = etiquettes.firstOrNull { it.id !in prises && codePropre(it.code) == cl } ?: continue
            res[l.id] = e.id; prises += e.id
        }
        return res
    }

    // ---- repli sans Internet : ressemblance des noms + prix identique ----

    fun normaliser(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun trigrammes(s: String): Set<String> {
        val t = " $s "
        return if (t.length < 3) setOf(t) else (0..t.length - 3).map { t.substring(it, it + 3) }.toSet()
    }

    private fun ressemblance(a: String, b: String): Double {
        val x = normaliser(a); val y = normaliser(b)
        if (x.isBlank() || y.isBlank()) return 0.0
        val ta = trigrammes(x); val tb = trigrammes(y)
        return ta.intersect(tb).size.toDouble() / ta.union(tb).size
    }

    fun apparierLocal(etiquettes: List<Etiquette>, t: Ticket): Map<String, String> {
        val parCode = apparierParCode(etiquettes, t)
        if (parCode.isNotEmpty()) {
            val reste = apparierLocal(etiquettes.filter { it.id !in parCode.values }, t.copy(lignes = t.lignes.filter { it.id !in parCode.keys }))
            return parCode + reste
        }
        val scores = mutableListOf<Triple<Double, String, String>>()
        for (l in t.lignes) for (e in etiquettes) {
            val q = if (l.quantite > 0) l.quantite else 1.0
            val nom = maxOf(ressemblance(l.nom, e.nom), ressemblance(l.nomFr, e.nomFr), ressemblance(l.nomFr, e.nom), ressemblance(l.nom, e.nomFr))
            val bonus = if (abs(l.total / q - e.prix) < 0.011) 0.3 else 0.0
            val s = nom + bonus
            if (s >= 0.3) scores += Triple(s, l.id, e.id)
        }
        val res = LinkedHashMap<String, String>(); val prises = mutableSetOf<String>()
        for ((_, li, et) in scores.sortedByDescending { it.first }) {
            if (li !in res && et !in prises) { res[li] = et; prises += et }
        }
        return res
    }
}
