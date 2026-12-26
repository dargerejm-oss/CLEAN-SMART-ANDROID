package com.jmdargere.ticketsmart.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** Prix affiché en rayon, lu sur la photo d'une étiquette. */
data class Etiquette(
    val id: String,
    val nom: String,
    val nomFr: String,
    val prix: Double,
    /** "piece", "kg", "100g", "litre"… */
    val unite: String,
    /** Fichier de la photo d'où vient l'étiquette (dans files/photos), vide si saisie à la main. */
    val photo: String = "",
    /** Cadre de l'étiquette sur la photo : ymin, xmin, ymax, xmax en millièmes (0 à 1000). */
    val boite: List<Int>? = null,
    /** Nombre d'articles auxquels le prix s'applique (« 2 pour 100 » : lot 2, prix 100). */
    val lot: Double = 1.0,
    /** Texte de la promotion, vide s'il n'y en a pas. */
    val condition: String = "",
    /** Nombre d'articles mis dans le panier (pour le total qui s'additionne). */
    val qte: Double = 1.0,
    /** Code-barres lu sur l'étiquette (chiffres), vide si inconnu. */
    val code: String = "",
)

/** Une ligne du ticket de caisse. */
data class LigneTicket(
    val id: String,
    val nom: String,
    val nomFr: String,
    val quantite: Double,
    val prixUnitaire: Double?,
    /** Montant de la ligne avant remise. */
    val total: Double,
    /** Remise rattachée à la ligne (nombre positif). */
    val remise: Double,
    /** Code article imprimé sur la ligne, vide si absent. */
    val code: String = "",
) {
    /** Il manque une vraie traduction : pas de nom français, ou encore du thaï dedans. */
    val aTraduire: Boolean get() = nom.enThai() && (nomFr.isBlank() || nomFr.enThai())
}

/** Vrai s'il y a des lettres thaïes. */
fun String.enThai(): Boolean = any { it in '\u0E00'..'\u0E7F' }

/** Autre texte du ticket (promotion, message, paiement…) et sa traduction. */
data class TexteTicket(val texte: String, val fr: String)

data class Ticket(
    val magasin: String,
    val date: String,
    val devise: String,
    val total: Double?,
    val remisesGlobales: Double,
    val lignes: List<LigneTicket>,
    /** Le reste du ticket, traduit en français (vide sur les tickets lus avant la version 1.6). */
    val autres: List<TexteTicket> = emptyList(),
) {
    val enThai: Boolean get() = magasin.enThai() || lignes.any { it.nom.enThai() } || autres.any { it.texte.enThai() }
}

enum class Statut { OK, PLUS_CHER, MOINS_CHER, SANS_ETIQUETTE, A_VERIFIER }

/** Résultat du contrôle d'une ligne du ticket. [ecart] = payé moins affiché, pour toute la ligne. */
data class Controle(val ligne: LigneTicket, val etiquette: Etiquette?, val statut: Statut, val ecart: Double)

data class Verdict(
    val controles: List<Controle>,
    /** Étiquettes photographiées qui ne figurent pas sur le ticket. */
    val sansTicket: List<Etiquette>,
    val totalLu: Double?,
    val totalCalcule: Double,
    val totalCoherent: Boolean,
) {
    val enPlus: Double get() = controles.filter { it.statut == Statut.PLUS_CHER }.sumOf { it.ecart }
    val enMoins: Double get() = -controles.filter { it.statut == Statut.MOINS_CHER }.sumOf { it.ecart }
    val nbOk: Int get() = controles.count { it.statut == Statut.OK }
    val nbPlusCher: Int get() = controles.count { it.statut == Statut.PLUS_CHER }
    val tropCher: Boolean get() = nbPlusCher > 0
}

data class Course(
    val id: String,
    val date: Long,
    val etiquettes: List<Etiquette>,
    val ticket: Ticket?,
    /** ligne du ticket -> étiquette. */
    val paires: Map<String, String>,
    val nbPhotosTicket: Int,
)

object Format {
    fun symbole(devise: String): String = when (devise.uppercase(Locale.ROOT)) {
        "THB", "฿", "BAHT" -> "฿"
        "EUR", "€", "EURO" -> "€"
        "USD", "$" -> "$"
        "" -> ""
        else -> devise
    }

    fun montant(v: Double, devise: String): String {
        val s = symbole(devise)
        val ronde = abs(v - round(v)) < 0.005
        val n = if (ronde) String.format(Locale.FRANCE, "%.0f", v) else String.format(Locale.FRANCE, "%.2f", v)
        return if (s.isEmpty()) n else "$n $s"
    }

    fun ecart(v: Double, devise: String): String = (if (v > 0) "+" else if (v < 0) "−" else "") + montant(abs(v), devise)

    /** « 12,5 » ou « 12.5 » tapé par l'utilisateur. */
    fun nombre(s: String): Double? = s.trim().replace(',', '.').replace(" ", "").toDoubleOrNull()
}
