package com.jmdargere.cleansmart.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.jmdargere.cleansmart.MainActivity

/**
 * 2.4.3 : vide le cache de l'appli attendue a la place de l'utilisateur, puis revient a Clean Smart.
 *  - Android habituel : « Stockage » puis « Vider le cache ».
 *  - Xiaomi / Redmi / POCO : « Effacer les donnees » (qui ouvre seulement un petit menu), « Vider le cache », puis OK.
 * Garde-fous : le menu « Effacer toutes les donnees » n'est jamais choisi, et OK n'est touche que si la question affichee est
 * bien « Vider le cache ? » ET que l'on vient de choisir « Vider le cache ». Au moindre doute : retour, sans rien valider.
 */
class CacheAccessibility : AccessibilityService() {

    private enum class Etape { PAGE, STOCKAGE, MENU, QUESTION }

    private val main = Handler(Looper.getMainLooper())
    private var suivi: String? = null      // appli en cours de traitement
    private var etape = Etape.PAGE
    private var essais = 0                 // depuis le debut de l'etape
    private var place: Rect? = null        // position du bouton au tour precedent (le menu glisse en s'ouvrant)

    private var pageVue = false            // les reglages se sont ouverts pour cette appli

    override fun onServiceConnected() { super.onServiceConnected(); enMarche = this; JournalMail.init(this) }

    override fun onUnbind(intent: Intent?): Boolean { enMarche = null; return super.onUnbind(intent) }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = commencer()

    /** Appele aussi directement par [CacheAuto.attendre] : on ne depend plus d'un signal d'Android qui peut manquer. */
    fun commencer() {
        val p = CacheAuto.pkg ?: return
        if (suivi == p) return
        main.removeCallbacksAndMessages(null)
        suivi = p; pageVue = false; aller(Etape.PAGE)
        main.postDelayed({ tour() }, PAS_MS)
    }

    private fun aller(e: Etape) { etape = e; essais = 0; place = null }

    private fun tour() {
        if (CacheAuto.pkg == null || CacheAuto.pkg != suivi) { suivi = null; return }
        essais++
        val fini = runCatching { avancer() }.getOrElse { JournalMail.note("cache auto : erreur " + it.javaClass.simpleName); false }
        if (!fini) main.postDelayed({ tour() }, PAS_MS)
    }

    /** Un pas. Vrai quand c'est termine pour cette appli. */
    private fun avancer(): Boolean {
        val racine = rootInActiveWindow
        val chez = racine?.packageName?.toString()
        if (racine == null || chez !in REGLAGES) {
            if (essais < ESSAIS_MAX) return false
            // page jamais ouverte (l'ecran « Vider les caches » passe a la suite) ou utilisateur parti ailleurs
            JournalMail.note("cache auto : page des reglages pas visible, etape $etape")
            CacheAuto.resultat(false)
            CacheAuto.fini(); suivi = null
            return true
        }
        if (!pageVue) { pageVue = true; essais = 1 }
        val xiaomi = chez == XIAOMI
        val vider = CacheAuto.vider(this)
        when (etape) {
            Etape.PAGE, Etape.STOCKAGE -> {
                // Securite : la premiere page doit porter le nom de l'appli attendue.
                if (etape == Etape.PAGE && racine.findAccessibilityNodeInfosByText(CacheAuto.nom).isEmpty()) return trop(racine)
                texte(racine, vider)?.let { n ->
                    val b = cliquable(n)
                    if (b != null) {
                        if (!b.isEnabled) return termine(true)          // bouton grise : rien a vider
                        if (b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            if (!xiaomi) return termine(true)
                            aller(Etape.QUESTION); return false
                        }
                    }
                }
                if (etape == Etape.PAGE) {
                    if (xiaomi) {
                        val b = texte(racine, CacheAuto.menuDonnees(this))?.let { cliquable(it) }
                        if (b != null) {
                            if (!b.isEnabled) return termine(true)
                            if (b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) aller(Etape.MENU)
                            return false
                        }
                        // seulement « Effacer toutes les donnees » : cette appli n'a pas de cache a vider
                        if (essais >= 4 && texte(racine, CacheAuto.toutesDonnees(this)) != null) return termine(true)
                    } else {
                        val b = texte(racine, CacheAuto.stockage(this))?.let { cliquable(it) }
                        if (b != null && b.isEnabled && b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { aller(Etape.STOCKAGE); return false }
                    }
                    if (essais % 4 == 0) defiler(racine)
                }
                return trop(racine)
            }
            Etape.MENU -> {
                val n = texte(racine, vider)
                if (n == null) return if (essais >= 8) termine(true) else false     // menu sans « Vider le cache » : rien a vider
                val r = Rect().also { n.getBoundsInScreen(it) }
                if (r.isEmpty || r != place) { place = r; return trop(racine) }     // on attend que le menu ne bouge plus
                val b = cliquable(n)
                if (b == null || !b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) toucher(r)
                aller(Etape.QUESTION)
                return false
            }
            Etape.QUESTION -> {
                if (questionCache(racine, vider)) {
                    val ok = racine.findAccessibilityNodeInfosByViewId("android:id/button1").firstOrNull { it.isEnabled }
                    if (ok != null && ok.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return termine(true)
                }
                return trop(racine)
            }
        }
    }

    /** Vrai seulement si la fenetre demande « Vider le cache ? » et ne parle pas d'effacer les donnees dans son titre. */
    private fun questionCache(racine: AccessibilityNodeInfo, vider: List<String>): Boolean {
        val titres = racine.findAccessibilityNodeInfosByViewId("android:id/alertTitle") +
            racine.findAccessibilityNodeInfosByViewId("$XIAOMI:id/alertTitle") +
            racine.findAccessibilityNodeInfosByViewId("miuix.appcompat:id/alertTitle")
        val bons = (CacheAuto.questions(this) + vider).map(::net)
        return titres.isNotEmpty() && titres.all { net(it.text) in bons }
    }

    private fun net(t: CharSequence?) = t?.toString().orEmpty().lowercase().filter { it.isLetterOrDigit() }

    /** Trop d'essais : on note ce que montre la page (pour le rapport), on revient, on passe a la suite. */
    private fun trop(racine: AccessibilityNodeInfo): Boolean {
        if (essais < ESSAIS_MAX) return false
        JournalMail.note("cache auto bloque, etape $etape, ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} Android ${android.os.Build.VERSION.RELEASE} : " + decrire(racine))
        return termine(false)
    }

    private fun termine(reussi: Boolean): Boolean {
        CacheAuto.resultat(reussi)
        CacheAuto.fini(); suivi = null
        main.postDelayed({ revenir(0) }, 1300)
        return true
    }

    /** Retour : la touche « Retour » referme les reglages poses par-dessus Clean Smart ; sinon on rouvre Clean Smart. */
    private fun revenir(n: Int) {
        val chez = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (chez == packageName) return
        if (n < 5 && (chez == null || chez in REGLAGES)) {
            if (chez != null) performGlobalAction(GLOBAL_ACTION_BACK)
            main.postDelayed({ revenir(n + 1) }, 600)
            return
        }
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    /** Le texte visible qui est EXACTEMENT un des libelles. */
    private fun texte(racine: AccessibilityNodeInfo, libelles: List<String>): AccessibilityNodeInfo? {
        for (l in libelles) for (n in racine.findAccessibilityNodeInfosByText(l))
            if (n.isVisibleToUser && n.text?.toString()?.trim()?.equals(l, ignoreCase = true) == true) return n
        return null
    }

    private fun cliquable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var c: AccessibilityNodeInfo? = n
        var niveau = 0
        while (c != null && niveau < 4) { if (c.isClickable) return c; c = c.parent; niveau++ }
        return null
    }

    private fun toucher(r: Rect) {
        val p = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)
    }

    private fun defiler(n: AccessibilityNodeInfo): Boolean {
        if (n.isScrollable && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        for (i in 0 until n.childCount) { val e = n.getChild(i) ?: continue; if (defiler(e)) return true }
        return false
    }

    /** Les textes de la page de reglages (rien d'autre), pour comprendre un telephone different. */
    private fun decrire(racine: AccessibilityNodeInfo): String {
        val s = StringBuilder(racine.packageName)
        fun voir(n: AccessibilityNodeInfo, profondeur: Int) {
            if (s.length > 1500 || profondeur > 25) return
            val t = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) s.append(" | ").append(t.take(40)).append(" [").append(n.viewIdResourceName?.substringAfter('/').orEmpty())
                .append(if (n.isClickable) " clic" else "").append(if (n.isEnabled) "" else " gris").append(']')
            for (i in 0 until n.childCount) n.getChild(i)?.let { voir(it, profondeur + 1) }
        }
        runCatching { voir(racine, 0) }
        return s.toString()
    }

    override fun onInterrupt() {}

    override fun onDestroy() { enMarche = null; main.removeCallbacksAndMessages(null); super.onDestroy() }

    companion object {
        /** Le service en marche (null = arrete). */
        @Volatile var enMarche: CacheAccessibility? = null; private set
        private const val PAS_MS = 400L
        private const val ESSAIS_MAX = 18
        private const val XIAOMI = "com.miui.securitycenter"
        private val REGLAGES = setOf("com.android.settings", XIAOMI)
    }
}
