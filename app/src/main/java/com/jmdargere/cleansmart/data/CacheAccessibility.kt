package com.jmdargere.cleansmart.data

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.jmdargere.cleansmart.MainActivity

/**
 * 2.4.2 : clique sur « Vider le cache » dans les Réglages, et seulement là. Il ne touche jamais à
 * « Vider les données », « Désinstaller » ou « Forcer l'arrêt ». Une fois le clic fait, il ramène Clean Smart au premier plan.
 */
class CacheAccessibility : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (CacheAuto.pkg == null || CacheAuto.nom.isEmpty()) return
        val racine = rootInActiveWindow ?: return
        // Sécurité : la page affichée doit être celle de l'appli attendue.
        if (racine.findAccessibilityNodeInfosByText(CacheAuto.nom).isEmpty()) return
        for (libelle in CacheAuto.LIBELLES) {
            for (noeud in racine.findAccessibilityNodeInfosByText(libelle)) {
                val texte = noeud.text?.toString()?.trim() ?: continue
                if (!texte.equals(libelle, ignoreCase = true)) continue
                val bouton = trouverCliquable(noeud) ?: continue
                // Bouton grisé : l'appli n'a rien à vider. On passe à la suivante sans cliquer.
                if (bouton.isEnabled) bouton.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                CacheAuto.fini()
                revenir()
                return
            }
        }
    }

    private fun trouverCliquable(noeud: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var c: AccessibilityNodeInfo? = noeud
        while (c != null) {
            if (c.isClickable) return c
            c = c.parent
        }
        return null
    }

    private fun revenir() {
        main.postDelayed({
            runCatching {
                startActivity(Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
        }, 700)
    }

    override fun onInterrupt() {}
}
