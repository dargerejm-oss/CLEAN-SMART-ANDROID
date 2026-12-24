package com.jmdargere.cleansmart.data

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/**
 * 2.4.2 : « Vider les caches tout seul ». Le service d'accessibilité [CacheAccessibility] clique à la place de
 * l'utilisateur sur « Vider le cache », uniquement sur la page de l'appli attendue (son nom doit être à l'écran).
 * L'utilisateur active le service une seule fois dans Réglages › Accessibilité.
 */
object CacheAuto {
    /** Libellés du bouton « Vider le cache » dans les réglages Android (16 langues de l'appli, plus l'anglais). */
    val LIBELLES = listOf(
        "Vider le cache", "Vider la mémoire cache", "Effacer le cache",
        "Borrar caché", "Limpar cache", "Cache leeren", "Svuota cache",
        "ล้างแคช", "कैश साफ़ करें", "清除缓存", "清除快取",
        "مسح ذاكرة التخزين المؤقت", "Hapus cache", "キャッシュを消去", "캐시 지우기",
        "Önbelleği temizle", "Xóa bộ nhớ đệm", "Εκκαθάριση προσωρινής μνήμης",
        "Clear cache", "Clear Cache"
    )

    /** Appli dont on attend le bouton (null = rien à faire). */
    @Volatile var pkg: String? = null
    /** Nom affiché de cette appli, pour vérifier qu'on est bien sur sa page. */
    @Volatile var nom: String = ""

    fun attendre(p: String, n: String) { pkg = p; nom = n }

    fun fini() { pkg = null; nom = "" }

    /** Le service d'accessibilité de Clean Smart est-il activé par l'utilisateur ? */
    fun actif(ctx: Context): Boolean {
        val liste = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val moi = ComponentName(ctx, CacheAccessibility::class.java).flattenToString()
        return liste.split(':').any { it.equals(moi, ignoreCase = true) }
    }
}
