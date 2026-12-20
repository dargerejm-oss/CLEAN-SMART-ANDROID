package com.jmdargere.cleansmart.data

import android.content.Context

/**
 * 2.3.22 : « Ma liste protégée » du téléphone. Indépendante de celle du PC (chaque appli garde la sienne).
 * Les mots et les expéditeurs ajoutés ici rejoignent la liste de base (MailTri) : les mails concernés ne sont jamais jetés.
 */
object MaListe {
    private const val PREFS = "ma_liste"
    @Volatile private var mots: Set<String> = emptySet()
    @Volatile private var exp: Set<String> = emptySet()

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(c: Context) {
        val sp = p(c)
        mots = sp.getStringSet("mots", emptySet())?.toSet() ?: emptySet()
        exp = sp.getStringSet("exp", emptySet())?.toSet() ?: emptySet()
    }

    fun mots(): List<String> = mots.sorted()
    fun expediteurs(): List<String> = exp.sorted()

    fun ajouterMot(c: Context, v: String): Boolean {
        val x = v.trim()
        if (x.isEmpty()) return false
        mots = mots + x
        sauver(c)
        return true
    }

    fun retirerMot(c: Context, v: String) {
        mots = mots - v
        sauver(c)
    }

    fun ajouterExpediteur(c: Context, v: String): Boolean {
        val x = v.trim().lowercase()
        if (x.isEmpty()) return false
        exp = exp + x
        sauver(c)
        return true
    }

    fun retirerExpediteur(c: Context, v: String) {
        exp = exp - v
        sauver(c)
    }

    /** Vrai si le mail contient un mot ajouté par l'utilisateur, ou vient d'un expéditeur ajouté. */
    fun protege(email: String, name: String): Boolean {
        val s = (email + " " + name).lowercase()
        return mots.any { it.isNotBlank() && it.lowercase() in s } || exp.any { it.isNotBlank() && it in s }
    }

    private fun sauver(c: Context) {
        p(c).edit().putStringSet("mots", mots).putStringSet("exp", exp).apply()
    }
}
