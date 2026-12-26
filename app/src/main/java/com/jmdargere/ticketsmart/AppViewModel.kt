package com.jmdargere.ticketsmart

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jmdargere.ticketsmart.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class Ecran { ACCUEIL, ETIQUETTES, TICKET, RESULTAT, REGLAGES, CAISSE, HISTORIQUE, LISTE, MOIS, COMPARE, TRADUCTION }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val reglages = Reglages(app)

    var ecran by mutableStateOf(Ecran.ACCUEIL)
    var courses by mutableStateOf(Stockage.charger(app))
    var course by mutableStateOf<Course?>(null)
    var occupe by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var cle by mutableStateOf(reglages.cle)
    var modele by mutableStateOf(reglages.modele)
    var cleTestee by mutableStateOf<String?>(null)

    /** Photos du ticket de la course en cours (pas encore lues). */
    private val photosTicket = mutableListOf<ByteArray>()
    var nbPhotosTicket by mutableStateOf(0)

    val aUneCle get() = cle.isNotBlank()

    var liste by mutableStateOf(Liste.lire(app))
    private fun majListe(l: List<LigneListe>) { liste = l; Liste.ecrire(ctx, l) }
    fun listeAjouter(t: String) { if (t.isNotBlank()) majListe(liste + LigneListe(java.util.UUID.randomUUID().toString(), t.trim(), false)) }
    fun listeCocher(id: String) = majListe(liste.map { if (it.id == id) LigneListe(it.id, it.texte, !it.fait) else it })
    fun listeRetirer(id: String) = majListe(liste.filter { it.id != id })
    fun listeViderCoches() = majListe(liste.filter { !it.fait })

    var devise by mutableStateOf(reglages.devise)
    fun changerDevise(d: String) { devise = d; reglages.devise = d }

    // ---- mise à jour depuis l'appli ----
    var maj by mutableStateOf<MiseAJour.Nouvelle?>(null)

    fun verifierMaj(forcer: Boolean = false) {
        viewModelScope.launch { maj = withContext(Dispatchers.IO) { MiseAJour.verifier(ctx, forcer) } }
    }

    fun installerMaj() {
        val n = maj ?: return
        viewModelScope.launch {
            try {
                occupe = "Téléchargement de la nouvelle version…"
                val f = withContext(Dispatchers.IO) { MiseAJour.telecharger(ctx, n.lien) { pct -> occupe = "Téléchargement : $pct %" } }
                occupe = "J'ouvre l'installation…"
                MiseAJour.installer(ctx, f)
            } catch (e: Exception) {
                message = "Je n'ai pas pu télécharger la mise à jour. Vérifie ta connexion Internet et réessaie."
            } finally {
                occupe = null
            }
        }
    }

    fun changerQte(e: Etiquette, delta: Double) {
        val c = course ?: return
        sauver(c.copy(etiquettes = c.etiquettes.map { if (it.id == e.id) it.copy(qte = (it.qte + delta).coerceAtLeast(1.0)) else it }))
    }

    private fun sauver(c: Course) {
        course = c
        Stockage.sauver(ctx, c)
        courses = Stockage.charger(ctx)
    }

    fun nouvelleCourse() {
        photosTicket.clear(); nbPhotosTicket = 0
        course = Course(UUID.randomUUID().toString(), System.currentTimeMillis(), emptyList(), null, emptyMap(), 0)
        ecran = Ecran.ETIQUETTES
    }

    fun ouvrir(c: Course) {
        course = c
        photosTicket.clear(); nbPhotosTicket = 0
        ecran = if (c.ticket != null) Ecran.RESULTAT else Ecran.ETIQUETTES
    }

    fun supprimerCourse(c: Course) {
        Stockage.supprimer(ctx, c.id)
        courses = Stockage.charger(ctx)
        if (course?.id == c.id) course = null
    }

    fun retour() {
        when (ecran) {
            Ecran.ACCUEIL -> {}
            Ecran.TICKET -> ecran = Ecran.ETIQUETTES
            Ecran.CAISSE, Ecran.TRADUCTION -> ecran = Ecran.RESULTAT
            else -> { ecran = Ecran.ACCUEIL }
        }
    }

    // ---- réglages ----
    fun enregistrerReglages(nouvelleCle: String, nouveauModele: String) {
        cle = nouvelleCle.trim(); modele = nouveauModele.trim().ifBlank { Gemini.MODELE_DEFAUT }
        reglages.cle = cle; reglages.modele = modele
        cleTestee = null
    }

    fun testerCle() {
        viewModelScope.launch {
            occupe = "Je teste ta clé…"
            cleTestee = try { val m = Gemini.tester(cle, modele); if (m != modele) { modele = m; reglages.modele = m }; "ok" } catch (e: GeminiErreur) { e.message } catch (e: Exception) { "Le test a échoué (" + (e.message ?: "erreur inconnue") + "). Réessaie." } finally { occupe = null }
        }
    }

    // ---- étape 1 : les étiquettes ----
    fun photosEtiquettes(uris: List<Uri>) {
        val c0 = course ?: return
        viewModelScope.launch {
            var ajoutees = 0
            val refusees = mutableListOf<String>()
            try {
                uris.forEachIndexed { i, u ->
                    occupe = if (uris.size > 1) "Je lis l'étiquette ${i + 1} sur ${uris.size}…" else "Je lis l'étiquette…"
                    val img = Photos.preparer(ctx, u) ?: throw GeminiErreur("Je n'ai pas pu ouvrir cette photo.")
                    val q = Photos.qualite(img)
                    if (q.refaire) { refusees += "la photo ${i + 1} (${q.raison()})"; return@forEachIndexed }
                    val brutes = Gemini.lireEtiquettes(cle, modele, img)
                    val nomPhoto = "${c0.id}_${UUID.randomUUID()}.jpg"
                    if (brutes.isNotEmpty()) Photos.garder(ctx, nomPhoto, img)
                    val lues = brutes.map { it.copy(photo = nomPhoto) }
                    ajoutees += lues.size
                    val actuelle = course ?: c0
                    sauver(actuelle.copy(etiquettes = actuelle.etiquettes + lues, ticket = null, paires = emptyMap()))
                }
                val avis = mutableListOf<String>()
                if (refusees.isNotEmpty()) avis += "Je n'ai pas lu ${refusees.joinToString(", ")}. Refais-la : rapproche-toi de l'étiquette, bien droit, avec de la lumière."
                if (ajoutees == 0 && refusees.isEmpty()) avis += "Je n'ai pas réussi à lire de prix sur cette photo. Rapproche-toi de l'étiquette, bien droit, avec de la lumière."
                if (avis.isNotEmpty()) message = avis.joinToString("\n\n")
            } catch (e: GeminiErreur) {
                message = e.message
            } finally {
                occupe = null
            }
        }
    }

    fun modifierEtiquette(e: Etiquette) {
        val c = course ?: return
        val liste = if (c.etiquettes.any { it.id == e.id }) c.etiquettes.map { if (it.id == e.id) e else it } else c.etiquettes + e
        sauver(c.copy(etiquettes = liste, ticket = null, paires = emptyMap()))
    }

    fun supprimerEtiquette(e: Etiquette) {
        val c = course ?: return
        sauver(c.copy(etiquettes = c.etiquettes.filter { it.id != e.id }, ticket = null, paires = emptyMap()))
    }

    // ---- étape 2 : le ticket ----
    fun photosTicket(uris: List<Uri>) {
        viewModelScope.launch {
            occupe = "Je prépare la photo…"
            var echec = 0
            val refusees = mutableListOf<String>()
            for (u in uris) {
                val img = Photos.preparer(ctx, u)
                if (img == null) { echec++; continue }
                val q = Photos.qualite(img)
                if (q.refaire) { refusees += q.raison(); continue }
                photosTicket += img
            }
            nbPhotosTicket = photosTicket.size
            occupe = null
            val avis = mutableListOf<String>()
            if (refusees.isNotEmpty()) avis += "${refusees.size} photo${if (refusees.size > 1) "s" else ""} du ticket ${if (refusees.size > 1) "sont" else "est"} ${refusees.first()} : je ne l'ai pas gardée. Refais-la bien à plat, avec de la lumière, sans reflet."
            if (echec > 0) avis += "Une photo n'a pas pu être ouverte."
            if (avis.isNotEmpty()) message = avis.joinToString("\n\n")
        }
    }

    fun retirerPhotosTicket() { photosTicket.clear(); nbPhotosTicket = 0 }

    fun verifier() {
        val c = course ?: return
        if (photosTicket.isEmpty()) return
        viewModelScope.launch {
            try {
                occupe = "Je lis le ticket de caisse…"
                val t = Gemini.lireTicket(cle, modele, photosTicket.toList())
                occupe = "Je compare avec les prix affichés…"
                val paires = Gemini.apparier(cle, modele, c.etiquettes, t)
                sauver(c.copy(ticket = t, paires = paires, nbPhotosTicket = photosTicket.size))
                photosTicket.clear(); nbPhotosTicket = 0
                ecran = Ecran.RESULTAT
            } catch (e: GeminiErreur) {
                message = e.message
            } finally {
                occupe = null
            }
        }
    }

    // ---- corrections dans le résultat ----
    fun modifierLigne(l: LigneTicket) {
        val c = course ?: return
        val t = c.ticket ?: return
        sauver(c.copy(ticket = t.copy(lignes = t.lignes.map { if (it.id == l.id) l else it })))
    }

    /** Traduit les articles qui n'ont pas encore de nom français (tickets anciens). */
    fun traduireTicket() {
        val c = course ?: return
        val t = c.ticket ?: return
        viewModelScope.launch {
            try {
                occupe = "Je traduis le ticket…"
                val noms = Gemini.traduire(cle, modele, t.lignes.filter { it.aTraduire })
                if (noms.isEmpty()) message = "Je n'ai pas réussi à traduire. Réessaie dans un instant."
                else sauver(c.copy(ticket = t.copy(lignes = t.lignes.map { l -> noms[l.id]?.let { l.copy(nomFr = it) } ?: l })))
            } catch (e: GeminiErreur) {
                message = e.message
            } finally {
                occupe = null
            }
        }
    }

    fun changerPaire(ligneId: String, etiquetteId: String?) {
        val c = course ?: return
        val p = c.paires.toMutableMap()
        p.remove(ligneId)
        if (etiquetteId != null) { p.entries.removeAll { it.value == etiquetteId }; p[ligneId] = etiquetteId }
        sauver(c.copy(paires = p))
    }

    fun refaireTicket() {
        val c = course ?: return
        photosTicket.clear(); nbPhotosTicket = 0
        sauver(c.copy(ticket = null, paires = emptyMap()))
        ecran = Ecran.TICKET
    }
}
