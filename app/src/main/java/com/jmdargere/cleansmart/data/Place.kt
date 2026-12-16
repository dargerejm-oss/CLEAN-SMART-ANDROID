package com.jmdargere.cleansmart.data

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Process
import android.os.storage.StorageManager
import android.provider.MediaStore

/** Les grandes familles de « où part ma place ». `cle` sert à choisir l'outil qui nettoie la famille. */
enum class FamillePlace(val emoji: String) { PHOTOS("📸"), VIDEOS("🎬"), AUDIO("🎵"), APPLIS("📱"), CACHES("🧊"), AUTRES("📂") }

data class LignePlace(val famille: FamillePlace, val octets: Long)

/** Place prise par famille. `complet` = faux quand Android n'a pas encore donne l'« Accès aux données d'utilisation ». */
data class PlaceMesure(val total: Long, val utilise: Long, val lignes: List<LignePlace>, val complet: Boolean)

/**
 * « Où part ma place ? » (2.3.16) : un anneau et des barres par famille (photos, videos, musiques, applis, caches, autres).
 * Lecture seule : rien n'est modifie. Avec l'acces aux donnees d'utilisation, Android donne tous les totaux d'un coup
 * (StorageStatsManager) ; sans lui, on compte seulement les photos et les videos de la galerie (MediaStore).
 */
class Place(private val ctx: Context, private val applis: Applis) {

    fun mesurer(total: Long, libre: Long): PlaceMesure {
        val utilise = (total - libre).coerceAtLeast(0)
        if (applis.accesUsage()) {
            runCatching {
                val sm = ctx.getSystemService(StorageStatsManager::class.java)
                val moi = Process.myUserHandle()
                val ext = sm.queryExternalStatsForUser(StorageManager.UUID_DEFAULT, moi)
                val app = sm.queryStatsForUser(StorageManager.UUID_DEFAULT, moi)
                val cache = app.cacheBytes
                val applisOctets = (app.appBytes + app.dataBytes - cache).coerceAtLeast(0)
                val connu = ext.imageBytes + ext.videoBytes + ext.audioBytes + applisOctets + cache
                val lignes = listOf(
                    LignePlace(FamillePlace.PHOTOS, ext.imageBytes),
                    LignePlace(FamillePlace.VIDEOS, ext.videoBytes),
                    LignePlace(FamillePlace.AUDIO, ext.audioBytes),
                    LignePlace(FamillePlace.APPLIS, applisOctets),
                    LignePlace(FamillePlace.CACHES, cache),
                    LignePlace(FamillePlace.AUTRES, (utilise - connu).coerceAtLeast(0)),
                ).filter { it.octets > 0 }.sortedByDescending { it.octets }
                return PlaceMesure(total, maxOf(utilise, connu), lignes, true)
            }
        }
        // Repli : seulement la galerie (photos et videos), sans autorisation speciale
        val photos = somme(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        val videos = somme(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        val lignes = listOf(LignePlace(FamillePlace.PHOTOS, photos), LignePlace(FamillePlace.VIDEOS, videos))
            .filter { it.octets > 0 }.sortedByDescending { it.octets }
        return PlaceMesure(total, utilise, lignes, false)
    }

    private fun somme(uri: android.net.Uri): Long = runCatching {
        var s = 0L
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
            while (c.moveToNext()) s += c.getLong(0)
        }
        s
    }.getOrDefault(0L)

    companion object {
        /** Mode demonstration : des chiffres plausibles pour presenter l'ecran. */
        fun demo(total: Long, libre: Long) = PlaceMesure(total, total - libre, listOf(
            LignePlace(FamillePlace.PHOTOS, 31_000_000_000), LignePlace(FamillePlace.VIDEOS, 24_000_000_000),
            LignePlace(FamillePlace.APPLIS, 22_000_000_000), LignePlace(FamillePlace.AUTRES, 20_000_000_000),
            LignePlace(FamillePlace.CACHES, 3_000_000_000), LignePlace(FamillePlace.AUDIO, 5_000_000_000),
        ).sortedByDescending { it.octets }, true)
    }
}
