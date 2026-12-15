package com.jmdargere.cleansmart.data

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Process
import android.os.storage.StorageManager

/**
 * Le cache d'une appli : nom, place prise par son cache (octets).
 * [apres] = taille du cache juste après notre dernier vidage (-1 = jamais vidé avec Clean Smart), [jours] = il y a combien de jours.
 */
data class CacheAppli(val pkg: String, val nom: String, val cache: Long, val apres: Long = -1L, val jours: Int = 0) {
    /** Combien le cache a regonflé depuis le dernier vidage (0 si inconnu ou petit). */
    val regonfle: Long get() = if (apres >= 0 && cache - apres > Caches.MINIMUM) cache - apres else 0L
}

/**
 * 2.3.14 : « Vider les caches ». Android interdit à une appli de vider le cache des autres : Clean Smart
 * MESURE le cache de chaque appli (avec « Accès aux données d'utilisation »), puis emmène l'utilisateur, appli par
 * appli, sur la page Android prévue pour ça (Stockage › Vider le cache) et remesure au retour.
 * Un cache se recrée tout seul : aucun risque pour les données de l'appli.
 */
class Caches(private val ctx: Context) {

    companion object {
        /** En dessous, ça ne vaut pas la peine de déranger l'utilisateur. */
        const val MINIMUM = 50L * 1024 * 1024
        /** Seuil du rappel mensuel : le total des caches dépasse 1 Go. */
        const val SEUIL_RAPPEL = 1L shl 30
    }

    private val applis = Applis(ctx)
    private val memo = ctx.getSharedPreferences("caches", Context.MODE_PRIVATE)

    /** On note la taille du cache juste après un vidage, pour dire plus tard « Facebook est revenu à +900 Mo en 14 jours ». */
    fun noter(pkg: String, apres: Long) {
        if (apres >= 0) memo.edit().putString(pkg, apres.toString() + ";" + System.currentTimeMillis()).apply()
    }

    private fun lu(pkg: String): Pair<Long, Int>? {
        val p = memo.getString(pkg, null)?.split(";") ?: return null
        val t = p.getOrNull(0)?.toLongOrNull() ?: return null
        val d = p.getOrNull(1)?.toLongOrNull() ?: return null
        return t to ((System.currentTimeMillis() - d) / 86_400_000L).toInt().coerceAtLeast(0)
    }

    fun acces(): Boolean = applis.accesUsage()

    /** Cache d'une seule appli (-1 si Android ne le dit pas). */
    fun mesurer(pkg: String): Long = runCatching {
        ctx.getSystemService(StorageStatsManager::class.java)
            .queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle()).cacheBytes
    }.getOrDefault(-1L)

    /**
     * Les applis qu'on peut ouvrir (Facebook, WhatsApp, Chrome, YouTube…, y compris celles livrées avec le téléphone),
     * dont le cache pèse au moins [minimum], les plus lourdes d'abord. Vide sans l'accès aux données d'utilisation.
     */
    fun lister(minimum: Long = MINIMUM): List<CacheAppli> {
        if (!acces()) return emptyList()
        val pm = ctx.packageManager
        return runCatching {
            pm.getInstalledApplications(0)
                .asSequence()
                .filter { it.packageName != ctx.packageName && pm.getLaunchIntentForPackage(it.packageName) != null }
                .mapNotNull { ai ->
                    val c = mesurer(ai.packageName)
                    if (c >= minimum) {
                        val m = lu(ai.packageName)
                        CacheAppli(ai.packageName, pm.getApplicationLabel(ai).toString(), c, m?.first ?: -1L, m?.second ?: 0)
                    } else null
                }
                .sortedByDescending { it.cache }
                .toList()
        }.getOrDefault(emptyList())
    }

    /** Total des caches qui valent la peine d'être vidés (pour le rappel du mois). */
    fun total(): Long = lister().sumOf { it.cache }
}
