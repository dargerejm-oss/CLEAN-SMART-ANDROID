package com.jmdargere.cleansmart.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 2.3.13 : petit journal de bord, gardé sur le téléphone (files/journal_clean_smart.txt).
 * Il note les temps (par mail, par étape) et les soucis, JAMAIS le contenu ni l'objet d'un mail, ni une adresse.
 * Il sert à deviner où ça traîne, et il est joint (visible avant l'envoi) au rapport « Envoyer le rapport ».
 */
object JournalMail {
    private var fichier: File? = null
    private val heure = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE)
    private const val MAX = 200_000L

    fun init(ctx: Context) { fichier = File(ctx.applicationContext.filesDir, "journal_clean_smart.txt") }

    @Synchronized
    fun note(texte: String) {
        val f = fichier ?: return
        runCatching {
            if (f.length() > MAX) {
                // on ne garde que la fin
                val fin = f.readLines().takeLast(400)
                f.writeText(fin.joinToString("\n") + "\n")
            }
            f.appendText(heure.format(Date()) + "  " + texte.replace('\n', ' ') + "\n")
        }
    }

    /** Les dernières lignes (pour le rapport). */
    @Synchronized
    fun fin(n: Int = 60): String = runCatching { fichier?.readLines()?.takeLast(n)?.joinToString("\n") }.getOrNull().orEmpty()

    /** Secondes avec une décimale : « 4,2 s ». */
    fun sec(ms: Long): String = String.format(Locale.FRANCE, "%.1f s", ms / 1000.0)
}

/**
 * 2.3.13 : sauvegarde des mails « reprise ». Les mails déjà copiés sont mémorisés ; si la sauvegarde est coupée
 * (téléphone éteint, réseau perdu, mail sauté), la fois suivante elle repart là où elle s'est arrêtée au lieu de tout recommencer.
 * La mémoire est propre à un compte mail et à un dossier de sauvegarde, et elle s'oublie au bout de 7 jours
 * (si le dossier a été vidé entre-temps, on recopie tout).
 */
class ReprisMails(ctx: Context, cle: String) {
    private val p: SharedPreferences = ctx.applicationContext.getSharedPreferences("mails_reprise", Context.MODE_PRIVATE)
    private val cleListe = "l_$cle"
    private val cleDate = "d_$cle"
    private val faits = HashSet<Long>()
    private var nonEcrits = 0

    init {
        val depuis = p.getLong(cleDate, 0)
        if (depuis > 0 && System.currentTimeMillis() - depuis < 7L * 24 * 3600 * 1000) {
            p.getStringSet(cleListe, emptySet())?.mapNotNullTo(faits) { it.toLongOrNull() }
        } else if (depuis > 0) {
            effacer()
        }
    }

    fun deja(uid: Long) = uid in faits

    fun marquer(uid: Long) {
        faits += uid
        if (++nonEcrits >= 10) ecrire()
    }

    fun ecrire() {
        nonEcrits = 0
        val date = p.getLong(cleDate, 0).takeIf { it > 0 } ?: System.currentTimeMillis()
        p.edit().putStringSet(cleListe, faits.map { it.toString() }.toSet()).putLong(cleDate, date).apply()
    }

    /** La sauvegarde est allée jusqu'au bout : plus rien à reprendre. */
    fun effacer() {
        faits.clear(); nonEcrits = 0
        p.edit().remove(cleListe).remove(cleDate).apply()
    }
}
