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

    /** Libelles de la ligne « Stockage » de la page d'une appli (selon les marques). */
    private val STOCKAGE = listOf(
        "Stockage", "Stockage et cache", "Espace de stockage et cache", "Espace de stockage",
        "Storage", "Storage & cache", "Storage and cache", "Almacenamiento", "Almacenamiento y caché",
        "Armazenamento", "Armazenamento e cache", "Speicher", "Speicher und Cache", "Speicher & Cache",
        "Spazio di archiviazione", "Spazio di archiviazione e cache", "Memoria", "Memoria archiviazione",
        "存储", "存储和缓存", "存储空间和缓存", "ストレージ", "ストレージとキャッシュ", "저장공간", "저장공간 및 캐시",
        "Penyimpanan", "Penyimpanan & cache", "Depolama", "Depolama ve önbellek", "Bộ nhớ", "Bộ nhớ và bộ nhớ đệm",
        "Αποθηκευτικός χώρος", "Αποθηκευτικός χώρος και κρυφή μνήμη", "พื้นที่เก็บข้อมูล", "พื้นที่เก็บข้อมูลและแคช",
        "स्टोरेज", "स्टोरेज और कैश", "التخزين", "مساحة التخزين", "مساحة التخزين وذاكرة التخزين المؤقت"
    )

    /** Le texte exact ecrit par les reglages de CE telephone, dans sa langue (vide si introuvable). */
    private fun duTelephone(ctx: Context, vararg noms: String, chez: String = "com.android.settings"): List<String> = runCatching {
        val r = ctx.packageManager.getResourcesForApplication(chez)
        noms.mapNotNull { n ->
            val id = r.getIdentifier(n, "string", chez)
            if (id == 0) null else runCatching { r.getString(id).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
    }.getOrDefault(emptyList())

    fun vider(ctx: Context): List<String> = (duTelephone(ctx, "clear_cache_btn_text") +
        duTelephone(ctx, "app_manager_clear_cache", chez = XIAOMI) + LIBELLES).distinct()

    private const val XIAOMI = "com.miui.securitycenter"

    /** Xiaomi : « Effacer toutes les donnees » : jamais touche (l'appli n'a pas de cache). */
    fun toutesDonnees(ctx: Context): List<String> = duTelephone(ctx, "app_manager_clear_all_data", chez = XIAOMI)

    /** Xiaomi : « Effacer les donnees », qui ouvre un petit menu ou se trouve « Vider le cache ». */
    fun menuDonnees(ctx: Context): List<String> =
        duTelephone(ctx, "app_manager_menu_clear_data", chez = XIAOMI).ifEmpty { listOf("Effacer les données", "Clear data") } - toutesDonnees(ctx).toSet()

    /** Xiaomi : le titre de la question « Vider le cache ? ». */
    fun questions(ctx: Context): List<String> =
        duTelephone(ctx, "app_manager_dlg_clear_cache_title", chez = XIAOMI) + listOf("Vider le cache ?", "Clear cache?")

    /** 2.4.5 : une appli ratee est sautee. On n'arrete que si les 4 premieres ratent sans AUCUNE reussite (telephone inconnu). */
    @Volatile var abandon = false; private set
    private var echecs = 0
    private var reussites = 0
    fun resultat(reussi: Boolean) {
        if (reussi) reussites++ else echecs++
        if (reussites == 0 && echecs >= 4) abandon = true
    }
    fun repartir() { echecs = 0; reussites = 0; abandon = false }

    fun stockage(ctx: Context): List<String> =
        (duTelephone(ctx, "storage_settings_for_app", "storage_label") + STOCKAGE).distinct()

    /** Appli dont on attend le bouton (null = rien à faire). */
    @Volatile var pkg: String? = null
    /** Nom affiché de cette appli, pour vérifier qu'on est bien sur sa page. */
    @Volatile var nom: String = ""

    /** Le service tourne vraiment (Android peut le laisser coche dans les reglages alors qu'il est arrete). */
    fun pret(ctx: Context) = actif(ctx) && CacheAccessibility.enMarche != null

    fun attendre(p: String, n: String) { pkg = p; nom = n; CacheAccessibility.enMarche?.commencer() }

    fun fini() { pkg = null; nom = "" }

    /** Le service d'accessibilité de Clean Smart est-il activé par l'utilisateur ? */
    fun actif(ctx: Context): Boolean {
        val liste = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val moi = ComponentName(ctx, CacheAccessibility::class.java).flattenToString()
        return liste.split(':').any { it.equals(moi, ignoreCase = true) }
    }
}
