package com.jmdargere.cleansmart.data

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import java.io.File

/**
 * 2.3.6 : suivi des photos mises a la corbeille Android par Clean Smart. Android les efface pour de bon apres 30 jours ;
 * 5 jours avant, Clean Smart previent (notification de nuit + carte sur l'accueil) pour qu'on puisse les remettre.
 */
object SuiviCorbeille {
    private const val JOUR = 24 * 3600 * 1000L
    private fun fichier(c: Context) = File(c.filesDir, "corbeille_suivi.txt")

    /** Une entree par ligne : « heure<TAB>uri ». */
    private fun lire(c: Context): List<Pair<Long, String>> = runCatching {
        fichier(c).readLines().mapNotNull { l ->
            val p = l.split('\t'); if (p.size == 2) p[0].toLongOrNull()?.let { it to p[1] } else null
        }
    }.getOrDefault(emptyList())

    private fun ecrire(c: Context, l: List<Pair<Long, String>>) {
        runCatching { fichier(c).writeText(l.joinToString("\n") { "${it.first}\t${it.second}" }) }
    }

    fun ajouter(c: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val now = System.currentTimeMillis()
        val deja = uris.map { it.toString() }.toSet()
        // on oublie ce qui a plus de 31 jours (Android l'a efface) et les anciennes lignes des memes photos
        ecrire(c, lire(c).filter { now - it.first < 31 * JOUR && it.second !in deja } + uris.map { now to it.toString() })
    }

    fun retirer(c: Context, uris: Collection<Uri>) {
        val r = uris.map { it.toString() }.toSet()
        ecrire(c, lire(c).filter { it.second !in r })
    }

    class Bientot(val uris: List<Uri>, val jours: Int, val octets: Long)

    /**
     * Les photos encore dans la corbeille, effacees pour de bon dans 5 jours ou moins.
     * La date d'effacement est lue chez Android (DATE_EXPIRES) ; a defaut, 30 jours apres la mise a la corbeille.
     */
    fun bientot(c: Context): Bientot? {
        val now = System.currentTimeMillis()
        val l = lire(c).filter { now - it.first >= 20 * JOUR && now - it.first < 31 * JOUR }
        if (l.isEmpty()) return null
        val args = Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE) }
        val cols = arrayOf(MediaStore.MediaColumns.IS_TRASHED, MediaStore.MediaColumns.DATE_EXPIRES, MediaStore.MediaColumns.SIZE)
        val out = ArrayList<Uri>(); var minJours = Int.MAX_VALUE; var octets = 0L
        for ((t, s) in l) {
            val u = Uri.parse(s)
            runCatching {
                c.contentResolver.query(u, cols, args, null)?.use { q ->
                    if (q.moveToFirst() && q.getInt(0) == 1) {
                        val expire = q.getLong(1).takeIf { it > 0 }?.times(1000) ?: (t + 30 * JOUR)
                        val j = ((expire - now + JOUR - 1) / JOUR).toInt()
                        if (j in 0..5) { out += u; minJours = minOf(minJours, j); octets += q.getLong(2) }
                    }
                }
            }
        }
        return if (out.isEmpty()) null else Bientot(out, minJours.coerceAtLeast(0), octets)
    }
}
