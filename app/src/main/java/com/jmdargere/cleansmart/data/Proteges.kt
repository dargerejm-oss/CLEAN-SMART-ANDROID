package com.jmdargere.cleansmart.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 2.3.14 : « 🛡️ Protégé » = Clean Smart ne l'efface JAMAIS et la mise à l'abri le copie toujours.
 *  - photos : un favori (⭐) ou un dossier protégé (ex. « Voyage 2024 »), prefs « proteges » ;
 *  - mails : un expéditeur « toujours garder » (même règle que Regles.gardes, donc aussi gardé par le tri des mails).
 * Un petit journal (les 30 dernières lignes) dit ce qui a été protégé ou retiré, et quand.
 */
object Proteges {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("proteges", Context.MODE_PRIVATE)

    fun dossiers(ctx: Context): Set<String> = p(ctx).getStringSet("dossiers", emptySet())?.toSet() ?: emptySet()

    /** Une photo protégée n'est jamais mise à la corbeille par Clean Smart. */
    fun photo(ctx: Context, it: MediaItem): Boolean = it.favorite || it.bucket in dossiers(ctx) || it.key in photosCles(ctx)

    /** Photos protégées une par une (depuis « Mettre à l'abri › Voir »), sans passer par la confirmation d'Android. */
    fun photosCles(ctx: Context): Set<String> = p(ctx).getStringSet("photos", emptySet())?.toSet() ?: emptySet()

    fun photoBasculer(ctx: Context, cle: String, nom: String): Boolean {
        val a = photosCles(ctx)
        val ajout = cle !in a
        p(ctx).edit().putStringSet("photos", if (ajout) a + cle else a - cle).apply()
        note(ctx, (if (ajout) "🛡️ " else "↩️ ") + nom)
        return ajout
    }

    fun dossierBasculer(ctx: Context, nom: String): Boolean {
        val a = dossiers(ctx)
        val ajout = nom !in a
        p(ctx).edit().putStringSet("dossiers", if (ajout) a + nom else a - nom).apply()
        note(ctx, (if (ajout) "🛡️ " else "↩️ ") + nom)
        return ajout
    }

    fun mails(ctx: Context): Set<String> { Regles.init(ctx); return Regles.gardes }

    fun mailBasculer(ctx: Context, email: String): Boolean {
        val ajout = email.lowercase() !in mails(ctx)
        Regles.basculer(ctx, "garder", email)
        note(ctx, (if (ajout) "🛡️ " else "↩️ ") + email)
        return ajout
    }

    /** Mails protégés un par un (« compte|uid »), depuis « Mettre à l'abri › 👁️ ». */
    fun mailsUid(ctx: Context, compte: String): Set<Long> =
        (p(ctx).getStringSet("mailsUid", emptySet()) ?: emptySet()).mapNotNull { k ->
            if (k.substringBefore('|') == compte) k.substringAfter('|').toLongOrNull() else null }.toSet()

    fun mailUidBasculer(ctx: Context, compte: String, uid: Long, nom: String): Boolean {
        val a = p(ctx).getStringSet("mailsUid", emptySet())?.toSet() ?: emptySet()
        val k = "$compte|$uid"
        val ajout = k !in a
        p(ctx).edit().putStringSet("mailsUid", if (ajout) a + k else a - k).apply()
        note(ctx, (if (ajout) "🛡️ " else "↩️ ") + nom)
        return ajout
    }

    // --- journal
    fun journal(ctx: Context): List<String> =
        (p(ctx).getString("journal", "") ?: "").split("\n").filter { it.isNotBlank() }

    private fun note(ctx: Context, texte: String) {
        val jour = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
        val l = (journal(ctx) + "$jour  $texte").takeLast(30)
        p(ctx).edit().putString("journal", l.joinToString("\n")).apply()
    }

    // --- rappel : combien d'éléments protégés depuis la dernière mise à l'abri
    fun total(ctx: Context): Int = dossiers(ctx).size + mails(ctx).size + photosCles(ctx).size + (p(ctx).getStringSet("mailsUid", emptySet())?.size ?: 0)
    fun marquerAbri(ctx: Context) { p(ctx).edit().putInt("abriNb", total(ctx)).putLong("abriQuand", System.currentTimeMillis()).apply() }
    fun nouveauxDepuisAbri(ctx: Context): Int = (total(ctx) - p(ctx).getInt("abriNb", 0)).coerceAtLeast(0)
}
