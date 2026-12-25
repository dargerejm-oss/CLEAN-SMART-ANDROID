package com.jmdargere.cleansmart.data

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.jmdargere.cleansmart.MainActivity
import com.jmdargere.cleansmart.Tr

/**
 * 2.4.3 : sur la page Android de l'appli attendue, ouvre « Stockage » puis touche « Vider le cache », et ramene Clean Smart.
 * Ne touche JAMAIS a « Effacer les donnees », « Desinstaller » ou « Forcer l'arret » : seuls les libelles de [CacheAuto] sont
 * cliques. Si le bouton n'est pas trouve en quelques secondes (page differente selon la marque), il laisse la main et le dit.
 */
class CacheAccessibility : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var suivi: String? = null      // appli en cours de traitement
    private var stockageOuvert = false
    private var essais = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val p = CacheAuto.pkg ?: return
        if (suivi == p) return
        suivi = p; stockageOuvert = false; essais = 0
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ tour() }, PAS_MS)
    }

    private fun tour() {
        if (CacheAuto.pkg == null || CacheAuto.pkg != suivi) { suivi = null; return }
        if (++essais > ESSAIS_MAX) {
            CacheAuto.fini(); suivi = null
            Toast.makeText(this, Tr.t("Touche « Stockage », puis « Vider le cache », puis reviens à Clean Smart."), Toast.LENGTH_LONG).show()
            return
        }
        if (runCatching { chercher() }.getOrDefault(false)) return
        main.postDelayed({ tour() }, PAS_MS)
    }

    /** Vrai quand c'est fini pour cette appli. */
    private fun chercher(): Boolean {
        val racine = rootInActiveWindow ?: return false
        if (racine.packageName?.toString() !in REGLAGES) return false
        // Securite : la premiere page doit porter le nom de l'appli attendue.
        if (!stockageOuvert && racine.findAccessibilityNodeInfosByText(CacheAuto.nom).isEmpty()) return false
        trouver(racine, CacheAuto.vider(this))?.let { bouton ->
            // bouton grise : rien a vider, on passe a la suite sans toucher
            if (bouton.isEnabled && !bouton.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false
            CacheAuto.fini(); suivi = null
            revenir()
            return true
        }
        if (!stockageOuvert) {
            val ligne = trouver(racine, CacheAuto.stockage(this))
            if (ligne != null && ligne.isEnabled) stockageOuvert = ligne.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else if (essais % 4 == 0) defiler(racine)
        }
        return false
    }

    /** Le bouton ou la ligne dont le texte est EXACTEMENT un des libelles. */
    private fun trouver(racine: AccessibilityNodeInfo, libelles: List<String>): AccessibilityNodeInfo? {
        for (l in libelles) for (n in racine.findAccessibilityNodeInfosByText(l)) {
            if (n.text?.toString()?.trim()?.equals(l, ignoreCase = true) != true) continue
            var c: AccessibilityNodeInfo? = n
            var niveau = 0
            while (c != null && niveau < 4) {
                if (c.isClickable) return c
                c = c.parent; niveau++
            }
        }
        return null
    }

    private fun defiler(n: AccessibilityNodeInfo): Boolean {
        if (n.isScrollable && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        for (i in 0 until n.childCount) { val e = n.getChild(i) ?: continue; if (defiler(e)) return true }
        return false
    }

    /** CLEAR_TOP : ferme les pages des reglages ouvertes par-dessus Clean Smart. */
    private fun revenir() {
        main.postDelayed({
            runCatching {
                startActivity(Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
        }, 1500)
    }

    override fun onInterrupt() {}

    override fun onDestroy() { main.removeCallbacksAndMessages(null); super.onDestroy() }

    private companion object {
        const val PAS_MS = 500L
        const val ESSAIS_MAX = 20
        val REGLAGES = setOf("com.android.settings", "com.miui.securitycenter")
    }
}
