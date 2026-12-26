package com.jmdargere.cleansmart

import android.app.Application
import android.content.Context
import android.content.IntentSender
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jmdargere.cleansmart.BuildConfig
import com.jmdargere.cleansmart.data.Backup
import com.jmdargere.cleansmart.data.ContactsCleaner
import com.jmdargere.cleansmart.data.ContactsResult
import com.jmdargere.cleansmart.data.MailAccount
import com.jmdargere.cleansmart.data.MailCleaner
import com.jmdargere.cleansmart.data.MailCriteria
import com.jmdargere.cleansmart.data.MailResult
import com.jmdargere.cleansmart.data.MailWithFiles
import com.jmdargere.cleansmart.data.MediaGroup
import com.jmdargere.cleansmart.data.MediaItem
import com.jmdargere.cleansmart.data.MediaResult
import com.jmdargere.cleansmart.data.MediaScanner
import com.jmdargere.cleansmart.data.Night
import com.jmdargere.cleansmart.data.Provider
import com.jmdargere.cleansmart.data.Souvenir
import com.jmdargere.cleansmart.data.VideoCompressor
import com.jmdargere.cleansmart.data.Settings
import com.jmdargere.cleansmart.data.fmtBytes
import com.jmdargere.cleansmart.data.fmtNum
import com.jmdargere.cleansmart.data.plural
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Les categories de photos/videos proposees au nettoyage. */
enum class Cat(val emoji: String, private val titreFr: String, private val aideFr: String, val grouped: Boolean) {
    DUPLICATES("🧬", "Doublons", "Copies identiques — l'original est gardé", true),
    SIMILAR("🎞️", "Photos similaires", "Rafales — la plus nette est gardée", true),
    BLURRY("🌫️", "Photos floues ou ratées", "Floues, trop sombres ou trop claires — vérifie avant de cocher", false),
    SCREENS("📱", "Captures d'écran", "Souvent inutiles après coup", false),
    BIG_VIDEOS("🎬", "Grosses vidéos", "Plus de 100 Mo chacune", false),
    WHATSAPP("💬", "Médias des messageries", "WhatsApp, LINE, Instagram, TikTok… : photos et vidéos reçues ou envoyées", false),
    BIGGEST("🐘", "Mes plus gros fichiers", "Les 30 photos et vidéos qui prennent le plus de place", false);

    /** Traduits a chaque affichage (le changement de langue s'applique tout de suite). */
    val title: String get() = Tr.t(titreFr)
    val hint: String get() = Tr.t(aideFr)
}

/** Travail en cours : affiche le sablier avec le temps passe et le temps restant estime. */
data class Busy(val title: String, val step: String = "", val pct: Int = 0, val start: Long = System.currentTimeMillis(),
                /** 2.3.12 : heure de la derniere nouvelle du travail (pour le tableau « Dernière nouvelle »). */
                val maj: Long = System.currentTimeMillis())

/** 2.3.8 : etat du sablier (temps restant, avancement affiche) garde d'une etape a l'autre d'un meme enchainement. */
class EtatSablier(val start: Long) {
    val mesures = ArrayDeque<Pair<Long, Int>>()
    var lisse = -1.0
    var vitesse = 0.0
    var glisse = -1f
}
data class Storage(val total: Long = 0, val free: Long = 0) {
    val used get() = total - free
    val ratio get() = if (total > 0) used.toFloat() / total else 0f
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication()
    private val scanner = MediaScanner(app)
    private val mail = MailCleaner(app)
    private val contactsCleaner = ContactsCleaner(app)
    private val backup = Backup(app)
    private val prefs = app.getSharedPreferences("compteur", Context.MODE_PRIVATE)

    var settings by mutableStateOf(Settings.load(app)); private set
    var storage by mutableStateOf(Storage()); private set
    var busy by mutableStateOf<Busy?>(null); private set
    /** La messagerie a refuse le mot de passe enregistre : l'ecran Mails propose de le changer tout de suite. */
    var mailRefuse by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    var media by mutableStateOf<MediaResult?>(null); private set
    var selected by mutableStateOf(setOf<String>()); private set
    var contacts by mutableStateOf<ContactsResult?>(null); private set
    var mailAccount by mutableStateOf(MailAccount()); private set
    var mailResult by mutableStateOf<MailResult?>(null); private set
    var freed by mutableLongStateOf(prefs.getLong("freed", 0)); private set

    // ------------------------------------------------------------------ mode demonstration

    /** Mode demonstration : fausses photos / mails / contacts, toutes les actions sont simulees. */
    var demo by mutableStateOf(prefs.getBoolean("demo", false)); private set

    fun changerDemo(on: Boolean) {
        demo = on
        prefs.edit().putBoolean("demo", on).apply()
        media = null; contacts = null; mailResult = null; selected = emptySet()
        swipeList = null; swipeTrash = emptyList(); swipeKeep = emptyList()
        guideDone = emptySet(); mailGuideDone = emptySet(); lastTrashed = emptyList()
        trash = emptyList()
        mailAccount = if (on) com.jmdargere.cleansmart.data.Demo.compte else mail.account()
        refreshStorage()
        if (!on) refreshTrash()
        say(if (on) Tr.t("🎬 Mode démonstration : rien n'est touché sur le téléphone") else Tr.t("Mode démonstration terminé"))
    }

    /** Petite progression factice pour la demonstration (le sablier tourne quelques secondes). */
    private suspend fun demoAttente(titre: String) {
        for (p in 0..100 step 10) { upd(titre, Tr.t("Démonstration…"), p); kotlinx.coroutines.delay(180) }
    }

    /** Elements en attente de la confirmation Android pour la corbeille. */
    private var pendingTrash: List<MediaItem> = emptyList()

    /** Le widget demande d'ouvrir directement le Menage guide. */
    var ouvrirGuide by mutableStateOf(false)

    /** Nom de la nouvelle version disponible sur GitHub (null = a jour). */
    var nouvelleVersion by mutableStateOf<String?>(null); private set
    /** 2.3.13 : « Quoi de neuf » de la nouvelle version (lu dans version.json). */
    var nouveautesMaj by mutableStateOf<String?>(null); private set

    /** Telecharge la nouvelle version et lance l'installation (sans passer par le navigateur). */
    fun installerMiseAJour(ouvrirLien: () -> Unit) = run(Tr.t("Mise à jour"), bandeau = false) {
        if (demo) { demoAttente(Tr.t("Mise à jour")); return@run }
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val f = com.jmdargere.cleansmart.data.MiseAJour.telecharger(ctx, progress(Tr.t("Mise à jour")))
                com.jmdargere.cleansmart.data.MiseAJour.installer(ctx, f)
            }.isSuccess
        }
        if (!ok) { say(Tr.t("Le téléchargement n'a pas marché : on essaie avec le navigateur.")); ouvrirLien() }
    }

    fun verifierMiseAJour(forcer: Boolean) {
        viewModelScope.launch {
            val v = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.MiseAJour.verifier(ctx, forcer) }
            nouvelleVersion = v
            nouveautesMaj = if (v != null) com.jmdargere.cleansmart.data.MiseAJour.notes(ctx) else null
            if (forcer && v == null) say(Tr.t("👍 Tu as déjà la dernière version (%1)", BuildConfig.VERSION_NAME))
        }
    }

    init {
        Tr.init(app)
        com.jmdargere.cleansmart.data.JournalMail.init(app)
        Tr.choix = Tr.CODES.getOrNull(settings.langue - 1)
        com.jmdargere.cleansmart.data.Regles.init(app)
        com.jmdargere.cleansmart.data.MaListe.init(app)
        com.jmdargere.cleansmart.data.AlertesMail.programmer(app)
        Night.schedule(app, settings)
        verifierMiseAJour(false)
        refreshStorage()
        viewModelScope.launch {
            mailAccount = if (demo) com.jmdargere.cleansmart.data.Demo.compte else withContext(Dispatchers.IO) { mail.account() }
        }
    }

    fun refreshStorage() {
        if (demo) { storage = Storage(128_000_000_000, 9_500_000_000 + freed); return }
        storage = runCatching {
            val st = StatFs(Environment.getDataDirectory().path)
            Storage(st.totalBytes, st.availableBytes)
        }.getOrDefault(Storage())
    }

    private fun say(t: String) { message = t }

    private fun progress(title: String): (String, Int) -> Unit {
        // les moteurs donnent des nouvelles souvent : au plus une mise a jour de l'ecran tous les 150 ms
        var dernier = 0L
        var dernierPct = -1
        return { step, pct ->
            val t = System.currentTimeMillis()
            // 2.3.8 : une nouvelle valeur differente de la derniere affichee n'est jamais jetee (sinon la fin d'une etape se perdait)
            if (t - dernier >= 150 || pct >= 100 || pct != dernierPct) {
                dernier = t
                dernierPct = pct
                viewModelScope.launch(Dispatchers.Main) { upd(title, step, pct) }
            }
        }
    }

    /** Met a jour la fenetre du sablier en gardant l'heure de depart (pour le temps passe / restant). */
    private fun upd(title: String, step: String, pct: Int) {
        val b = busy ?: return
        busy = b.copy(title = title, step = step, pct = pct.coerceIn(0, 100), maj = System.currentTimeMillis())
    }

    /** Bandeau vert « TERMINÉ » affiche a la fin d'un travail long. */
    var done by mutableStateOf<String?>(null)

    /** 2.3.8 : le sablier garde le meme depart et le meme etat tant que dure « Fais tout pour moi ». */
    private var chaineDebut = 0L
    private var etatSablier: EtatSablier? = null
    fun etatPour(start: Long): EtatSablier {
        val e = etatSablier
        if (e != null && e.start == start) return e
        return EtatSablier(start).also { etatSablier = it }
    }

    private fun run(title: String, bandeau: Boolean = true, apres: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy != null) return
        com.jmdargere.cleansmart.data.Activite.remettre()
        busy = Busy(title, start = if (pcAuto && chaineDebut > 0) chaineDebut else System.currentTimeMillis())
        viewModelScope.launch {
            val start = System.currentTimeMillis()
            var ok = false
            try { block(); ok = true }
            catch (e: Exception) {
                com.jmdargere.cleansmart.data.JournalMail.note("Erreur pendant « $title » : " + e.javaClass.simpleName + " " + (e.message ?: "").take(120))
                if (e is com.jmdargere.cleansmart.data.MotDePasseRefuse) mailRefuse = true
                say(e.message ?: Tr.t("Erreur inattendue"))
            }
            finally {
                busy = null
                refreshStorage()
                if (ok && bandeau && System.currentTimeMillis() - start > 2500) done = title
            }
            if (ok) apres()
        }
    }

    // ------------------------------------------------------------------ analyse

    fun analyse(withContacts: Boolean) = run(Tr.t("Analyse du téléphone")) {
        val p = progress(Tr.t("Analyse du téléphone"))
        if (demo) demoAttente(Tr.t("Analyse du téléphone"))
        val r = if (demo) com.jmdargere.cleansmart.data.Demo.media() else withContext(Dispatchers.IO) { scanner.scan(settings, p) }
        if (demo) {
            media = r
            selected = (r.duplicates + r.similar).flatMap { g -> g.items.filter { it.key != g.keep }.map { it.key } }.toSet()
            contacts = com.jmdargere.cleansmart.data.Demo.contacts()
            return@run
        }
        media = r
        // pre-selection : seulement les copies et les photos ratees (jamais celle a garder)
        selected = (r.duplicates + r.similar).flatMap { g -> g.items.filter { it.key != g.keep }.map { it.key } }.toSet()
        if (withContacts) contacts = withContext(Dispatchers.IO) { runCatching { contactsCleaner.scan() }.getOrNull() }
        trash = withContext(Dispatchers.IO) { runCatching { scanner.trashed() }.getOrDefault(emptyList()) }
        saveExcluded(discardKeys())
    }

    fun groups(c: Cat): List<MediaGroup> = media?.let {
        when (c) {
            Cat.DUPLICATES -> it.duplicates
            Cat.SIMILAR -> it.similar
            Cat.BLURRY -> it.blurry.map { m -> MediaGroup(listOf(m), "") }
            Cat.SCREENS -> it.screens.map { m -> MediaGroup(listOf(m), "") }
            Cat.BIG_VIDEOS -> it.bigVideos.map { m -> MediaGroup(listOf(m), "") }
            Cat.WHATSAPP -> it.whatsapp.map { m -> MediaGroup(listOf(m), "") }
            Cat.BIGGEST -> it.biggest.map { m -> MediaGroup(listOf(m), "") }
        }
    } ?: emptyList()

    /** Ce qui peut partir dans une categorie (sans les elements a garder). */
    fun removable(c: Cat): List<MediaItem> = groups(c).flatMap { g -> g.items.filter { it.key != g.keep } }

    private fun itemByKey(): Map<String, MediaItem> =
        Cat.entries.flatMap { c -> groups(c).flatMap { it.items } }.associateBy { it.key }

    val selectedBytes: Long get() { val m = itemByKey(); return selected.sumOf { m[it]?.size ?: 0L } }

    fun toggle(key: String) { selected = if (key in selected) selected - key else selected + key }

    fun selectAll(c: Cat, on: Boolean) {
        val keys = removable(c).map { it.key }.toSet()
        selected = if (on) selected + keys else selected - keys
    }

    // ------------------------------------------------------------------ nettoyage photos

    /** Sauvegarde si besoin, puis demande a Android la mise a la corbeille de la selection. */
    fun prepareTrash(onReady: (IntentSender) -> Unit) {
        val m = itemByKey()
        trashItems(selected.mapNotNull { m[it] }, onReady)
    }

    private fun trashItems(items: List<MediaItem>, onReady: (IntentSender) -> Unit) {
        if (demo) { pendingTrash = items; onTrashResult(items.isNotEmpty()); return }
        trashItemsVrai(items, onReady)
    }

    private fun trashItemsVrai(items: List<MediaItem>, onReady: (IntentSender) -> Unit) = run(Tr.t("Préparation")) {
        var items = items.filterNot { com.jmdargere.cleansmart.data.Proteges.photo(ctx, it) }   // 2.3.14 : 🛡️ jamais jetées
        if (items.isEmpty()) return@run
        val tree = settings.backupTree
        if (settings.backupBeforeDelete) {
            // 2.3.6 : chaque photo doit etre RELUE dans la sauvegarde avant d'aller a la corbeille ; sinon elle reste
            if (!backup.isUsable(tree)) {
                say(Tr.t("⚠️ Le dossier de sauvegarde n'est pas accessible (clé ou carte retirée ?) : rien n'a été jeté."))
                return@run
            }
            val n = withContext(Dispatchers.IO) {
                runCatching { backup.saveMedia(tree!!, items, progress(Tr.t("Sauvegarde avant suppression"))) }.getOrDefault(0)
            }
            val sures = withContext(Dispatchers.IO) { backup.alreadySaved(tree!!, items, progress(Tr.t("Vérification de la sauvegarde"))) }
            val cles = sures.map { it.key }.toSet()
            val restent = items.count { it.key !in cles }
            items = items.filter { it.key in cles }
            if (restent > 0) say(Tr.t("⚠️ %1 n'ont pas pu être mises à l'abri : elles restent sur le téléphone.", plural(restent, "photo")))
            else if (n > 0) say(Tr.t("%1 fichier(s) sauvegardé(s)", fmtNum(n)))
            if (items.isEmpty()) return@run
        }
        pendingTrash = items
        val pi = MediaStore.createTrashRequest(ctx.contentResolver, items.map { it.uri }, true)
        onReady(pi.intentSender)
    }

    fun onTrashResult(ok: Boolean) {
        val gone = pendingTrash.map { it.key }.toSet()
        val bytes = pendingTrash.sumOf { it.size }
        val pendingTrashDone = pendingTrash
        pendingTrash = emptyList()
        // Menage complet : apres les photos surs, on passe a l'etape 3
        val suiteParcours = pcAttendPhotos
        pcAttendPhotos = false
        if (!ok) { say(Tr.t("Rien n'a été supprimé.")); if (suiteParcours) parcoursEtape = 3; return }
        if (parcoursEtape in 1..4) { pcPhotos += pendingTrashDone.map { it.uri }; sauverParcours() }
        media = media?.let { r ->
            fun List<MediaItem>.clean() = filter { it.key !in gone }
            fun List<MediaGroup>.cleanG() = map { g -> g.copy(items = g.items.clean()) }
                .filter { g -> g.items.size > 1 && g.items.any { it.key == g.keep } }
            r.copy(duplicates = r.duplicates.cleanG(), similar = r.similar.cleanG(),
                screens = r.screens.clean(), bigVideos = r.bigVideos.clean(), whatsapp = r.whatsapp.clean(),
                blurry = r.blurry.clean(), biggest = r.biggest.clean())
        }
        selected = selected - gone
        if (abriParDossier.isNotEmpty()) {
            abriParDossier = abriParDossier.mapValues { e -> e.value.filter { it.key !in gone } }
            abriDossiers = abriDossiers.map { (n, _) -> n to (abriParDossier[n]?.size ?: 0) }
        }
        saveLastTrashed(pendingTrashDone)
        swipeList?.let { l ->
            swipeIndex = (swipeIndex - l.take(swipeIndex).count { it.key in gone }).coerceAtLeast(0)
            swipeList = l.filter { it.key !in gone }
        }
        swipeTrash = swipeTrash.filter { it.key !in gone }
        if (pendingGuideStep != 0) { guideDone = guideDone + pendingGuideStep; pendingGuideStep = 0 }
        if (parcoursEtape in 1..4) pcPhotosOctets += bytes
        addFreed(bytes)
        refreshStorage()
        refreshTrash()
        say(Tr.t("✨ %1 libérés (récupérables 30 jours dans la corbeille de la Galerie)", fmtBytes(bytes)))
        if (suiteParcours) parcoursEtape = 3
    }

    // ------------------------------------------------------------------ "J'ai fait une betise" (annuler)

    /** Les fichiers de la derniere mise a la corbeille (gardes meme si l'appli est fermee). */
    var lastTrashed by mutableStateOf(loadLastTrashed()); private set

    private fun loadLastTrashed(): List<android.net.Uri> =
        (prefs.getString("lastTrashed", "") ?: "").split('\n').filter { it.isNotBlank() }.map { android.net.Uri.parse(it) }

    private fun saveLastTrashed(items: List<MediaItem>) {
        lastTrashed = items.map { it.uri }
        if (!demo) com.jmdargere.cleansmart.data.SuiviCorbeille.ajouter(ctx, lastTrashed)
        prefs.edit().putString("lastTrashed", lastTrashed.joinToString("\n")).apply()
    }

    /** Remet dans la galerie les fichiers de la derniere mise a la corbeille. */
    fun prepareUndo(onReady: (IntentSender) -> Unit) {
        if (lastTrashed.isEmpty()) return
        if (demo) { onUndoResult(true); return }
        runCatching { MediaStore.createTrashRequest(ctx.contentResolver, lastTrashed, false) }
            .onSuccess { onReady(it.intentSender) }
            .onFailure { say(Tr.t("Impossible d'annuler : les fichiers ont peut-être déjà été supprimés définitivement.")) }
    }

    fun onUndoResult(ok: Boolean) {
        if (!ok) return
        say(Tr.t("↩️ %1 remis dans la galerie", plural(lastTrashed.size, "fichier")))
        com.jmdargere.cleansmart.data.SuiviCorbeille.retirer(ctx, lastTrashed)
        lastTrashed = emptyList()
        prefs.edit().remove("lastTrashed").apply()
        refreshTrash()
        refreshStorage()
    }

    // ------------------------------------------------------------------ 2.3.6 : photos bientot effacees pour de bon

    var corbeilleBientot by mutableStateOf<com.jmdargere.cleansmart.data.SuiviCorbeille.Bientot?>(null); private set
    fun verifierCorbeilleBientot() {
        if (demo) { corbeilleBientot = null; return }
        viewModelScope.launch {
            corbeilleBientot = withContext(Dispatchers.IO) { runCatching { com.jmdargere.cleansmart.data.SuiviCorbeille.bientot(ctx) }.getOrNull() }
        }
    }
    /** Remettre dans la galerie les photos qui allaient etre effacees (Android demande confirmation). */
    fun remettreBientot(onReady: (IntentSender) -> Unit) {
        val b = corbeilleBientot ?: return
        runCatching { MediaStore.createTrashRequest(ctx.contentResolver, b.uris, false) }
            .onSuccess { onReady(it.intentSender) }
            .onFailure { say(Tr.t("Impossible d'annuler : les fichiers ont peut-être déjà été supprimés définitivement.")) }
    }
    fun onRemettreBientot(ok: Boolean) {
        val b = corbeilleBientot ?: return
        if (!ok) return
        com.jmdargere.cleansmart.data.SuiviCorbeille.retirer(ctx, b.uris)
        say(Tr.t("↩️ %1 remis dans la galerie", plural(b.uris.size, "fichier")))
        corbeilleBientot = null
        refreshTrash(); refreshStorage()
    }
    /** « Laisser partir » : on ne previent plus pour ces photos. */
    fun laisserPartirBientot() {
        val b = corbeilleBientot ?: return
        com.jmdargere.cleansmart.data.SuiviCorbeille.retirer(ctx, b.uris)
        corbeilleBientot = null
    }

    // ------------------------------------------------------------------ proteger des photos (= favoris Android)

    private var pendingProtect: List<MediaItem> = emptyList()

    fun selectedIn(c: Cat): List<MediaItem> = groups(c).flatMap { it.items }.filter { it.key in selected }.distinctBy { it.key }

    fun prepareProtect(items: List<MediaItem>, onReady: (IntentSender) -> Unit) {
        if (items.isEmpty()) return
        pendingProtect = items
        if (demo) { onProtectResult(true); return }
        runCatching { MediaStore.createFavoriteRequest(ctx.contentResolver, items.map { it.uri }, true) }
            .onSuccess { onReady(it.intentSender) }
            .onFailure { say(it.message ?: Tr.t("Impossible de protéger ces photos")) }
    }

    fun onProtectResult(ok: Boolean) {
        val keys = pendingProtect.map { it.key }.toSet()
        pendingProtect = emptyList()
        if (!ok) return
        selected = selected - keys
        // une photo protegee n'est plus jamais proposee
        if (settings.protectFavorites) media = media?.let { r ->
            fun List<MediaItem>.clean() = filter { it.key !in keys }
            fun List<MediaGroup>.cleanG() = map { g -> g.copy(items = g.items.filter { it.key == g.keep || it.key !in keys }) }
                .filter { it.items.size > 1 }
            r.copy(duplicates = r.duplicates.cleanG(), similar = r.similar.cleanG(), screens = r.screens.clean(),
                bigVideos = r.bigVideos.clean(), whatsapp = r.whatsapp.clean(), blurry = r.blurry.clean(), biggest = r.biggest.clean())
        }
        swipeKeep = swipeKeep.filter { it.key !in keys }
        say(Tr.t("🛡️ %1 (mises en favori)", plural(keys.size, Tr.t("photo protégée"), Tr.t("photos protégées"))))
    }

    // ------------------------------------------------------------------ tri rapide (une photo a la fois)

    var swipeList by mutableStateOf<List<MediaItem>?>(null); private set
    var swipeIndex by mutableIntStateOf(0); private set
    var swipeTrash by mutableStateOf<List<MediaItem>>(emptyList()); private set
    /** Photos gardees au tri rapide (glissees a droite) : on propose de les mettre en favori. */
    var swipeKeep by mutableStateOf<List<MediaItem>>(emptyList()); private set

    fun loadSwipe() = run(Tr.t("Tri rapide")) {
        swipeList = if (demo) com.jmdargere.cleansmart.data.Demo.recentes()
            else withContext(Dispatchers.IO) { scanner.recentPhotos(settings, 1000) }
        swipeIndex = 0
        swipeTrash = emptyList()
        swipeKeep = emptyList()
        pendingGuideStep = 0
    }

    /** jeter = true : la photo part dans la pile "a jeter" ; false : on la garde. */
    fun swipe(jeter: Boolean) {
        val it = swipeList?.getOrNull(swipeIndex) ?: return
        swipeTrash = swipeTrash.filter { x -> x.key != it.key }
        if (jeter) swipeTrash = swipeTrash + it else { swipeKeep = swipeKeep + it; memoriserGardees(listOf(it.key)) }
        swipeIndex++
        // menage guide : la verification est faite quand on a tout regarde
        if (pendingGuideStep == 2 && swipeIndex >= (swipeList?.size ?: 0)) guideDone = guideDone + 2
    }

    fun swipeUndo() {
        val l = swipeList ?: return
        if (swipeIndex == 0) return
        swipeIndex--
        val back = l[swipeIndex]
        swipeTrash = swipeTrash.filter { it.key != back.key }
        swipeKeep = swipeKeep.filter { it.key != back.key }
        if (back.key in triGardees) { triGardees = triGardees - back.key; ecrireGardees() }
    }

    /** 2.3.5 : photos gardees au tri (une par une ou « Tout garder ») : on ne les repropose plus au tri suivant. */
    private val fichierGardees get() = java.io.File(ctx.filesDir, "photos_gardees_tri.txt")
    var triGardees by mutableStateOf<Set<String>>(
        runCatching { fichierGardees.readLines().filter { it.isNotBlank() }.toSet() }.getOrDefault(emptySet())); private set
    private fun ecrireGardees() { runCatching { fichierGardees.writeText(triGardees.joinToString("\n")) } }
    private fun memoriserGardees(keys: Collection<String>) {
        if (demo || keys.isEmpty()) return
        triGardees = triGardees + keys; ecrireGardees()
    }

    /** 2.3.6 : mosaique. Toucher une photo la met « a jeter » (ou la reprend). */
    fun mosaiqueBasculer(it: MediaItem) {
        swipeTrash = if (swipeTrash.any { x -> x.key == it.key }) swipeTrash.filter { x -> x.key != it.key } else swipeTrash + it
    }
    /** Mosaique validee : celles qui ne sont pas « a jeter » sont gardees (et ne seront plus reproposees). */
    fun mosaiqueValider() {
        val l = swipeList ?: return
        val jetees = swipeTrash.map { it.key }.toSet()
        memoriserGardees(l.drop(swipeIndex).filter { it.key !in jetees }.map { it.key })
        swipeIndex = l.size
        if (pendingGuideStep == 2) guideDone = guideDone + 2
    }

    /** 2.3.7 : « Revoir ce que j'ai garde » : on oublie les photos et expediteurs gardes au tri ; tout sera repropose. */
    fun oublierGardes() {
        val n = triGardees.size; val m = expGardes.size
        triGardees = emptySet(); expGardes = emptySet()
        runCatching { fichierGardees.delete() }; runCatching { fichierExpGardes.delete() }
        guideDone = guideDone - 2; mailGuideDone = mailGuideDone - 2
        say(Tr.t("🔄 %1 et %2 seront reproposés au prochain ménage.", plural(n, "photo"), plural(m, Tr.t("expéditeur"))))
    }

    /** « Tout garder » : les photos qui restent a trier sont laissees en place, rien n'est jete ni mis en favori. */
    fun swipeToutGarder() {
        val l = swipeList ?: return
        memoriserGardees(l.drop(swipeIndex).map { it.key })
        swipeIndex = l.size
        if (pendingGuideStep == 2) guideDone = guideDone + 2
    }

    /** Depuis le Menage complet, sans ouvrir le tri : toutes les photos a regarder sont gardees. */
    fun photosToutGarder() {
        memoriserGardees(reviewItems.map { it.key })
        guideDone = guideDone + 2
    }

    fun prepareSwipeTrash(onReady: (IntentSender) -> Unit) = trashItems(swipeTrash, onReady)

    /** Les photos gardees au tri rapide passent en favori : protegees et dans « Mes meilleures ». */
    fun prepareSwipeKeep(onReady: (IntentSender) -> Unit) {
        val l = swipeKeep.filter { !it.favorite }
        if (l.isEmpty()) { say(Tr.t("Elles sont déjà toutes en favori 👍")); return }
        prepareProtect(l, onReady)
    }

    // ------------------------------------------------------------------ corbeille Android

    /** Contenu de la corbeille (nombre, taille) : ces fichiers prennent encore de la place. */
    var trash by mutableStateOf<List<MediaItem>>(emptyList()); private set

    fun refreshTrash() {
        if (demo) return
        viewModelScope.launch {
            trash = withContext(Dispatchers.IO) { runCatching { scanner.trashed() }.getOrDefault(emptyList()) }
        }
    }

    /** Suppression definitive de la corbeille (Android demande confirmation). */
    fun prepareEmptyTrash(onReady: (IntentSender) -> Unit) {
        val items = trash
        if (items.isEmpty()) return
        runCatching { MediaStore.createDeleteRequest(ctx.contentResolver, items.map { it.uri }) }
            .onSuccess { onReady(it.intentSender) }
            .onFailure { say(it.message ?: Tr.t("Impossible de vider la corbeille")) }
    }

    fun onEmptyTrashResult(ok: Boolean) {
        val bytes = trash.sumOf { it.size }
        if (ok) say(Tr.t("🗑️ Corbeille vidée : %1 récupérés pour de bon", fmtBytes(bytes)))
        refreshTrash()
        refreshStorage()
    }

    // ------------------------------------------------------------------ bilan des mails (2.0)

    /** Mails mis a la corbeille et place liberee sur le compte mail, depuis le debut. */
    var mailJetes by mutableIntStateOf(prefs.getInt("mailJetes", 0)); private set
    var mailLibere by mutableLongStateOf(prefs.getLong("mailLibere", 0)); private set

    /** Met des mails a la corbeille du compte et les compte dans le bilan. */
    private suspend fun jeterMails(c: MailCriteria, dansSpam: Boolean = false): Int {
        val n = withContext(Dispatchers.IO) { mail.trash(c, dansSpam) }
        mailJetes += n; mailLibere += mail.derniersOctets
        prefs.edit().putInt("mailJetes", mailJetes).putLong("mailLibere", mailLibere).apply()
        return n
    }

    /** Compte Gmail : les mails et Google Photos partagent les memes 15 Go. */
    val mailGmail: Boolean get() = mailAccount.email.endsWith("@gmail.com", true) || mailAccount.email.endsWith("@googlemail.com", true)

    private fun addFreed(b: Long) { freed += b; prefs.edit().putLong("freed", freed).apply(); com.jmdargere.cleansmart.data.Historique.ajouter(getApplication<Application>(), b) }
    fun resetFreed() {
        freed = 0; mailJetes = 0; mailLibere = 0
        prefs.edit().putLong("freed", 0).putInt("mailJetes", 0).putLong("mailLibere", 0).apply()
    }

    // ------------------------------------------------------------------ contacts

    fun deleteDuplicateContacts() = run(Tr.t("Contacts en double")) {
        if (demo) { demoAttente(Tr.t("Contacts en double")); contacts = ContactsResult(642, emptyList()); say(Tr.t("✅ Doublons supprimés (démonstration)")); return@run }
        val r = contacts ?: return@run
        val ids = r.groups.flatMap { it.remove }
        if (ids.isEmpty()) return@run
        val tree = settings.backupTree
        if (settings.backupBeforeDelete && backup.isUsable(tree)) {
            withContext(Dispatchers.IO) { backup.saveContacts(tree!!, contactsCleaner.lookupKeys(ids)) }
        }
        val n = withContext(Dispatchers.IO) { contactsCleaner.delete(ids) }
        contacts = withContext(Dispatchers.IO) { contactsCleaner.scan() }
        if (n == 0) say(Tr.t("⚠ Android n'a supprimé aucune fiche. Ouvre l'appli Contacts d'Android pour les supprimer à la main.")) else say(Tr.t("✅ %1 doublon(s) supprimé(s)", fmtNum(n)))
    }

    /** 2.3.16 : REUNIR les fiches proches (meme numero, noms differents). Rien n'est efface : Android les montre comme un seul contact. */
    fun reunirContacts() = run(Tr.t("Contacts à réunir")) {
        val r = contacts ?: return@run
        if (demo) { demoAttente(Tr.t("Contacts à réunir")); contacts = r.copy(proches = emptyList()); say(Tr.t("✅ Fiches réunies (démonstration)")); return@run }
        val n = withContext(Dispatchers.IO) { contactsCleaner.reunir(r.proches) }
        contacts = withContext(Dispatchers.IO) { contactsCleaner.scan() }
        say(Tr.t("✅ %1 fiche(s) réunie(s)", fmtNum(n)))
    }

    /** 2.3.16 : supprimer les fiches totalement vides (ni nom, ni numero, ni mail). Le .vcf est fait d'abord si la sauvegarde est active. */
    fun supprimerContactsVides() = run(Tr.t("Contacts vides")) {
        val r = contacts ?: return@run
        if (demo) { demoAttente(Tr.t("Contacts vides")); contacts = r.copy(vides = emptyList()); say(Tr.t("✅ Fiches vides supprimées (démonstration)")); return@run }
        val ids = r.vides
        if (ids.isEmpty()) return@run
        val tree = settings.backupTree
        if (settings.backupBeforeDelete && backup.isUsable(tree)) {
            withContext(Dispatchers.IO) { backup.saveContacts(tree!!, contactsCleaner.lookupKeys(ids)) }
        }
        val n = withContext(Dispatchers.IO) { contactsCleaner.delete(ids) }
        contacts = withContext(Dispatchers.IO) { contactsCleaner.scan() }
        if (n == 0) say(Tr.t("⚠ Android n'a supprimé aucune fiche. Ouvre l'appli Contacts d'Android pour les supprimer à la main.")) else say(Tr.t("✅ %1 fiche(s) vide(s) supprimée(s)", fmtNum(n)))
    }

    /** 2.3.19 : supprimer les fiches que l'utilisateur a choisies (numeros sans nom, noms sans numero). Le .vcf est fait d'abord si la sauvegarde est active. */
    fun supprimerContactsChoisis(ids: List<Long>) = run(Tr.t("Contacts à supprimer")) {
        val r = contacts ?: return@run
        if (ids.isEmpty()) return@run
        if (demo) {
            demoAttente(Tr.t("Contacts à supprimer"))
            contacts = r.copy(sansNom = r.sansNom.filter { it.id !in ids }, sansCoordonnees = r.sansCoordonnees.filter { it.id !in ids })
            say(Tr.t("✅ Fiches supprimées (démonstration)")); return@run
        }
        val tree = settings.backupTree
        if (settings.backupBeforeDelete && backup.isUsable(tree)) {
            withContext(Dispatchers.IO) { backup.saveContacts(tree!!, contactsCleaner.lookupKeys(ids)) }
        }
        val n = withContext(Dispatchers.IO) { contactsCleaner.delete(ids) }
        contacts = withContext(Dispatchers.IO) { contactsCleaner.scan() }
        if (n == 0) say(Tr.t("⚠ Android n'a supprimé aucune fiche. Ouvre l'appli Contacts d'Android pour les supprimer à la main.")) else say(Tr.t("✅ %1 fiche(s) supprimée(s)", fmtNum(n)))
    }

    // ------------------------------------------------------------------ mails

    fun connectMail(p: Provider, host: String, email: String, password: String, onOk: () -> Unit) = run(Tr.t("Connexion à la messagerie")) {
        if (demo) { mailAccount = com.jmdargere.cleansmart.data.Demo.compte; onOk(); return@run }
        withContext(Dispatchers.IO) { mail.saveAndTest(p, host.ifBlank { p.host }, email, password) }
        mailAccount = withContext(Dispatchers.IO) { mail.account() }
        mailResult = null
        mailRefuse = false
        say(Tr.t("✅ Boîte mail connectée"))
        onOk()
    }

    fun forgetMail() {
        mail.forget()
        mailAccount = MailAccount()
        mailResult = null
    }

    fun analyseMail() = run(Tr.t("Analyse de la boîte mail")) {
        if (demo) { demoAttente(Tr.t("Analyse de la boîte mail")); mailResult = com.jmdargere.cleansmart.data.Demo.mails(); return@run }
        mailResult = withContext(Dispatchers.IO) { mail.scan(3000, settings, progress(Tr.t("Analyse de la boîte mail"))) }
        mailRefuse = false
    }

    fun trashNewsletters() {
        val r = mailResult ?: return
        // 2.3.21 : les mêmes mails que le compteur (avant, seuls les expéditeurs ayant écrit 2 fois ou plus étaient retrouvés : « Aucun mail à jeter ici »)
        if (r.newsUids.isNotEmpty()) mailVoir(Tr.t("📰 Newsletters et pubs"), MailCriteria.Uids(r.newsUids))
        else mailVoir(Tr.t("📰 Newsletters et pubs"), MailCriteria.From(r.senders.filter { it.newsletter }.map { it.email }))
    }

    fun trashDoublons() = mailResult?.doublons?.takeIf { it.isNotEmpty() }?.let { mailVoir(Tr.t("👯 Mails en double"), MailCriteria.Uids(it)) }

    // corbeille de la messagerie : remettre des mails
    var mailTrash by mutableStateOf<List<com.jmdargere.cleansmart.data.TrashedMail>?>(null); private set
    var mailTrashSel by mutableStateOf(setOf<Long>()); private set

    fun loadMailTrash() = run(Tr.t("Corbeille de la messagerie")) {
        if (demo) {
            mailTrash = listOf(com.jmdargere.cleansmart.data.TrashedMail(1, Tr.t("Boutique Mode"), Tr.t("Soldes d'hiver"), System.currentTimeMillis()),
                com.jmdargere.cleansmart.data.TrashedMail(2, Tr.t("Paul"), Tr.t("Photos du week-end"), System.currentTimeMillis() - 86_400_000))
            return@run
        }
        mailTrash = withContext(Dispatchers.IO) { mail.listTrash() }
        mailTrashSel = emptySet()
    }

    fun toggleMailTrash(uid: Long) { mailTrashSel = if (uid in mailTrashSel) mailTrashSel - uid else mailTrashSel + uid }

    fun restoreMails() = run(Tr.t("Remettre des mails")) {
        if (demo) { mailTrash = mailTrash?.filter { it.uid !in mailTrashSel }; mailTrashSel = emptySet(); say(Tr.t("↩️ Mails remis (démonstration)")); return@run }
        val n = withContext(Dispatchers.IO) { mail.restore(mailTrashSel.toList()) }
        say(Tr.t("↩️ %1 dans la boîte de réception", plural(n, Tr.t("mail remis"), Tr.t("mails remis"))))
        mailTrash = withContext(Dispatchers.IO) { mail.listTrash() }
        mailTrashSel = emptySet()
    }

    fun trashBigMails() = mailVoir(Tr.t("📎 Gros mails"), MailCriteria.Big(settings.bigMailMb))
    fun trashOldMails() = mailVoir(Tr.t("🕰️ Vieux mails"), MailCriteria.Old(settings.oldMailYears))

    private fun trashMail(c: MailCriteria) = run(Tr.t("Nettoyage de la boîte mail")) {
        upd(Tr.t("Nettoyage de la boîte mail"), Tr.t("Déplacement vers la corbeille…"), 50)
        val n = jeterMails(c)
        say(Tr.t("✨ %1 mails mis à la corbeille", fmtNum(n)))
        mailResult = withContext(Dispatchers.IO) { mail.scan(3000, settings, progress(Tr.t("Mise à jour"))) }
    }

    // ------------------------------------------------------------------ mails : relire avant de jeter (2.0)

    /** La liste a relire avant de valider (null = rien a relire). */
    var mailRevue by mutableStateOf<com.jmdargere.cleansmart.data.MailRevue?>(null); private set
    private var apresRevue: () -> Unit = {}

    /** Cherche les mails qui partiraient avec [c] et les montre : on decoche, puis on valide. */
    fun mailVoir(titre: String, c: MailCriteria, apres: () -> Unit = {}) = run(Tr.t("Recherche des mails")) {
        val liste = if (demo) com.jmdargere.cleansmart.data.Demo.revue()
                    else withContext(Dispatchers.IO) { mail.apercu(c) }
        if (liste.isEmpty()) { apres(); say(Tr.t("🎉 Aucun mail à jeter ici.")); return@run }
        apresRevue = apres
        mailRevue = com.jmdargere.cleansmart.data.MailRevue(titre, c, liste, liste.map { it.uid }.toSet(), c is MailCriteria.Spam)
    }

    fun revueCocher(uid: Long) { mailRevue = mailRevue?.let { r -> r.copy(coches = if (uid in r.coches) r.coches - uid else r.coches + uid) } }
    fun revueTout(oui: Boolean) { mailRevue = mailRevue?.let { r -> r.copy(coches = if (oui) r.mails.map { it.uid }.toSet() else emptySet()) } }
    fun revueFermer() { mailRevue = null }

    fun revueValider() = run(Tr.t("Nettoyage de la boîte mail")) {
        val r = mailRevue ?: return@run
        mailRevue = null
        if (demo) { demoAttente(Tr.t("Nettoyage de la boîte mail")); apresRevue(); say(Tr.t("✨ %1 mis à la corbeille (démonstration)", plural(r.coches.size, "mail"))); return@run }
        upd(Tr.t("Nettoyage de la boîte mail"), Tr.t("Déplacement vers la corbeille…"), 50)
        val n = jeterMails(MailCriteria.Uids(r.coches.toList()), dansSpam = r.spam)
        apresRevue()
        say(Tr.t("✨ %1 mis à la corbeille de ta messagerie (récupérables avec « Remettre des mails »)", plural(n, "mail")))
        mailResult = withContext(Dispatchers.IO) { runCatching { mail.scan(3000, settings, progress(Tr.t("Mise à jour"))) }.getOrDefault(mailResult) }
    }

    // ------------------------------------------------------------------ regles par expediteur, alertes, boite protegee, spam (2.0)

    /** Change a chaque modification des regles (pour mettre l'ecran a jour). */
    var reglesVersion by mutableIntStateOf(0); private set

    fun regle(cle: String, email: String) {
        com.jmdargere.cleansmart.data.Regles.basculer(ctx, cle, email)
        reglesVersion++
        val r = com.jmdargere.cleansmart.data.Regles
        say(when (cle) {
            "jeter" -> if (email.lowercase() in r.jeter) Tr.t("🗑️ Ses mails partiront à la corbeille chaque nuit") else Tr.t("Règle retirée")
            "garder" -> if (r.garder(email)) Tr.t("🛡️ Ses mails ne seront jamais jetés") else Tr.t("Règle retirée")
            else -> if (email.lowercase() in r.alertes) Tr.t("🔔 Tu seras prévenu quand il t'écrit") else Tr.t("Alerte retirée")
        })
    }

    /** Appliquer tout de suite les regles « toujours jeter » (sinon c'est fait chaque nuit). */
    fun appliquerRegles() = com.jmdargere.cleansmart.data.Regles.jeter.takeIf { it.isNotEmpty() }?.let {
        mailVoir(Tr.t("🗑️ Mes expéditeurs « toujours jeter »"), MailCriteria.From(it.toList()))
    }

    fun voirSpam() = mailVoir(Tr.t("🚫 Spam"), MailCriteria.Spam)

    /** Resultat du dernier rangement dans la boite protegee (dossier -> nombre de mails). */
    var mailProteges by mutableStateOf<Map<String, Int>?>(null); private set

    fun protegerMails() = run(Tr.t("Boîte protégée")) {
        if (demo) { demoAttente(Tr.t("Boîte protégée")); mailProteges = mapOf("Banque" to 214, "Impots - Administration" to 87, "Sante" to 52, "Famille" to 431); return@run }
        val contacts = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.Regles.emailsContacts(ctx) }
        mailProteges = withContext(Dispatchers.IO) { mail.proteger(contacts, progress(Tr.t("Boîte protégée"))) }
        ctx.getSharedPreferences("mail_regles", Context.MODE_PRIVATE).edit().putBoolean("protegerAuto", true).apply()
        say(Tr.t("🛡️ %1 rangés dans le dossier « Protégés » de ta messagerie", plural(mailProteges!!.values.sum(), "mail")))
    }

    // ------------------------------------------------------------------ gestionnaire d'applis (2.0)

    private val applisMoteur = com.jmdargere.cleansmart.data.Applis(app)
    var applis by mutableStateOf<List<com.jmdargere.cleansmart.data.Appli>?>(null); private set
    fun applisAcces() = applisMoteur.accesUsage()

    fun chargerApplis() = run(Tr.t("Mes applis")) {
        applis = withContext(Dispatchers.IO) { applisMoteur.lister() }
    }

    /** Relit la liste sans sablier (au retour de la desinstallation). */
    // ------------------------------------------------------------------ « Où part ma place ? » (2.3.16)

    private val placeMoteur = com.jmdargere.cleansmart.data.Place(app, applisMoteur)
    var place by mutableStateOf<com.jmdargere.cleansmart.data.PlaceMesure?>(null); private set

    /** Mesure la place prise par famille (lecture seule, rien n'est touche). */
    fun chargerPlace() {
        refreshStorage()
        val st = storage
        if (demo) { place = com.jmdargere.cleansmart.data.Place.demo(st.total, st.free); return }
        viewModelScope.launch { place = withContext(Dispatchers.IO) { placeMoteur.mesurer(st.total, st.free) } }
    }

    fun rafraichirApplis() { viewModelScope.launch { applis = withContext(Dispatchers.IO) { applisMoteur.lister() } } }

    // ------------------------------------------------------------------ vider les caches (2.3.14)

    private val cachesMoteur = com.jmdargere.cleansmart.data.Caches(app)
    /** Les applis dont le cache pese au moins 50 Mo (null = pas encore mesure). */
    var caches by mutableStateOf<List<com.jmdargere.cleansmart.data.CacheAppli>?>(null); private set
    /** 0 = le bilan, 1 = pas a pas (appli par appli), 2 = termine. */
    var cachesPhase by mutableStateOf(0); private set
    var cachesIndex by mutableStateOf(0); private set
    var cachesLibere by mutableLongStateOf(0L); private set
    var cachesFaites by mutableStateOf(0); private set
    /** Resultat de la derniere appli (nom, octets liberes), montre pendant que la suivante s'ouvre. */
    var cachesDernier by mutableStateOf<Pair<String, Long>?>(null); private set
    /** Vrai quand la page de l'appli suivante doit s'ouvrir toute seule (apres la premiere). */
    var cachesAuto by mutableStateOf(false); private set
    /** 2.4.5 : mode « tout seul » : ne repasse JAMAIS au pas a pas a la main. */
    var cachesSeul by mutableStateOf(false); private set
    /** Mode tout seul : les applis dont le cache n'a pas bouge. */
    var cachesRatees by mutableStateOf<List<String>>(emptyList()); private set
    /** Heure a laquelle on a ouvert la page Android de l'appli (0 = on n'attend pas de retour). */
    var cachesLance = 0L
    private var cachesEnCours = false
    /** Place libre du telephone avant / apres le pas a pas (avant/apres montre a la fin). */
    var cachesPlaceAvant by mutableLongStateOf(0L); private set
    var cachesPlaceApres by mutableLongStateOf(0L); private set
    private fun placeLibre(): Long = runCatching { android.os.StatFs(android.os.Environment.getDataDirectory().path).availableBytes }.getOrDefault(0L)
    var ouvrirCaches by mutableStateOf(false)

    fun cachesAcces() = cachesMoteur.acces()

    /** Mesure les caches sans sablier (c'est rapide) ; pas pendant le pas a pas. */
    fun cachesMesurer() {
        if (cachesEnCours || cachesPhase == 1) return
        cachesEnCours = true
        viewModelScope.launch {
            try { val l = withContext(Dispatchers.IO) { cachesMoteur.lister() }; if (cachesPhase != 1) caches = l }
            finally { cachesEnCours = false }
        }
    }

    fun cachesCourante() = caches?.getOrNull(cachesIndex)

    fun cachesDemarrer() {
        if (caches.isNullOrEmpty()) return
        cachesPhase = 1; cachesIndex = 0; cachesLibere = 0; cachesFaites = 0
        cachesDernier = null; cachesAuto = false; cachesLance = 0; cachesSeul = false; cachesRatees = emptyList()
        cachesPlaceAvant = placeLibre(); cachesPlaceApres = cachesPlaceAvant
    }

    private fun cachesSuite() {
        cachesIndex++
        if (cachesIndex >= (caches?.size ?: 0) || (cachesSeul && com.jmdargere.cleansmart.data.CacheAuto.abandon)) { cachesPhase = 2; cachesAuto = false }
        else cachesAuto = true
    }

    /** 2.4.2 : pas à pas, mais le service d'accessibilité clique tout seul sur « Vider le cache ». */
    fun cachesDemarrerAuto() { com.jmdargere.cleansmart.data.CacheAuto.repartir(); cachesDemarrer(); if (cachesPhase == 1) { cachesSeul = true; cachesAuto = true } }

    /** Retour de la page Android : on remesure le cache de l'appli pour dire combien de place est revenue. */
    fun cachesRetour() {
        val a = cachesCourante() ?: run { cachesPhase = 2; return }
        cachesLance = 0
        viewModelScope.launch {
            val apres = withContext(Dispatchers.IO) { cachesMoteur.mesurer(a.pkg) }
            val gagne = if (apres >= 0) (a.cache - apres).coerceAtLeast(0L) else 0L
            if (gagne > 0) { cachesLibere += gagne; cachesFaites++; addFreed(gagne) }
            if (apres >= 0) cachesMoteur.noter(a.pkg, apres)
            cachesPlaceApres = placeLibre()
            cachesDernier = a.nom to gagne
            if (cachesSeul && gagne == 0L) cachesRatees = cachesRatees + a.nom
            if (cachesPhase != 1) return@launch
            cachesSuite()
        }
    }

    fun cachesPasser() { cachesLance = 0; cachesDernier = null; cachesSuite() }

    fun cachesArreter() { cachesLance = 0; cachesAuto = false; cachesPhase = 2 }

    /** Retour au bilan : on remesure (les caches ont change). */
    fun cachesRecommencer() { cachesPhase = 0; cachesDernier = null; caches = null; cachesMesurer() }

    // ------------------------------------------------------------------ note de sante (2.0)

    /** Note de sante du telephone (0 a 100) et le conseil pour gagner le plus de points. */
    data class Sante(val note: Int, val conseil: String, val gain: Int = 0, val action: ActionSante? = null, val libelle: String = "")

    /** 2.3.17 : la prochaine chose a faire pour gagner des points (la partie ou on en perd le plus). */
    enum class ActionSante { MENAGE, DOSSIER_SAUVEGARDE, PHOTOS, INUTILES, MAILS }

    val sante: Sante
        get() {
            val pts = ArrayList<Triple<Int, String, Pair<ActionSante, String>>>()        // (points perdus, conseil, (action, libelle))
            var note = 0
            // 1. place libre : 40 points (pleine note a partir de 25 % libres)
            val libre = if (storage.total > 0) storage.free.toFloat() / storage.total else 0.25f
            val pPlace = (40 * (libre / 0.25f).coerceIn(0f, 1f)).toInt()
            note += pPlace; pts += Triple(40 - pPlace, Tr.t("libère de la place avec le Ménage complet"), ActionSante.MENAGE to Tr.t("libère de la place avec le Ménage complet"))
            // 2. sauvegarde : 20 points (moins de 8 jours)
            val derniere = maxOf(prefs.getLong("lastBackup", 0), ctx.getSharedPreferences("nuit", Context.MODE_PRIVATE).getLong("lastBackup", 0))
            val pSauv = when {
                !backupReady() -> 0
                System.currentTimeMillis() - derniere < 8L * 86_400_000 -> 20
                else -> 10
            }
            note += pSauv; pts += Triple(20 - pSauv, Tr.t("sauvegarde tes photos sur une clé ou une carte SD"),
                if (!backupReady()) ActionSante.DOSSIER_SAUVEGARDE to Tr.t("choisis un dossier de sauvegarde") else ActionSante.MENAGE to Tr.t("fais une sauvegarde de tes photos"))
            // 3. photos a trier : 15 points
            val m = media
            val pPhotos = if (m == null) 10 else {
                val aJeter = Cat.entries.filter { it != Cat.BIGGEST }.flatMap { removable(it) }.distinctBy { it.key }.sumOf { it.size }
                val ratio = if (m.photoBytes + m.videoBytes > 0) aJeter.toFloat() / (m.photoBytes + m.videoBytes) else 0f
                when { ratio < 0.02f -> 15; ratio < 0.10f -> 8; else -> 0 }
            }
            note += pPhotos; pts += Triple(15 - pPhotos, Tr.t("trie tes photos (doublons, rafales, floues)"), ActionSante.PHOTOS to Tr.t("trie tes photos (doublons, rafales, floues)"))
            // 4. fichiers inutiles : 15 points
            val j = junk
            val pJunk = if (j == null) 8 else {
                val surs = j.filter { it.sur }.sumOf { it.taille }
                when { surs < 100L shl 20 -> 15; surs < 1L shl 30 -> 8; else -> 0 }
            }
            note += pJunk; pts += Triple(15 - pJunk, Tr.t("nettoie les fichiers inutiles du téléphone"), ActionSante.INUTILES to Tr.t("nettoie les fichiers inutiles du téléphone"))
            // 5. boite mail : 10 points
            val r = mailResult
            val pMail = when {
                !mailAccount.ready || r == null || r.quotaMax <= 0 -> 7
                r.quotaUsed.toFloat() / r.quotaMax < 0.7f -> 10
                r.quotaUsed.toFloat() / r.quotaMax < 0.9f -> 5
                else -> 0
            }
            note += pMail; pts += Triple(10 - pMail, Tr.t("fais le ménage de ta boîte mail"), ActionSante.MAILS to (if (!mailAccount.ready) Tr.t("relie ta boîte mail") else Tr.t("fais le ménage de ta boîte mail")))
            val pire = pts.maxBy { it.first }
            val bon = pire.first <= 2
            return Sante(note.coerceIn(0, 100), if (bon) Tr.t("Tout va bien, continue comme ça !") else Tr.t("Pour gagner des points : %1.", pire.second),
                if (bon) 0 else pire.first, if (bon) null else pire.third.first, if (bon) "" else pire.third.second)
        }

    // ------------------------------------------------------------------ fichiers inutiles (2.0, repris de Nettoyage Pro)

    private val inutiles = com.jmdargere.cleansmart.data.Inutiles(app)
    var junk by mutableStateOf<List<com.jmdargere.cleansmart.data.GroupeInutile>?>(null); private set
    var junkChoix by mutableStateOf(setOf<String>())
    var junkCorbeille by mutableLongStateOf(0L); private set

    fun junkAcces() = inutiles.acces()

    /** 2.3.4 : fichiers inutiles que l'utilisateur a regardes et decide de GARDER (chemins). */
    var junkGardes by mutableStateOf(setOf<String>())
    fun junkBasculer(f: java.io.File) { junkGardes = if (f.path in junkGardes) junkGardes - f.path else junkGardes + f.path }

    /** Le groupe sans les fichiers gardes (et sa taille recalculee). */
    fun sansGardes(g: com.jmdargere.cleansmart.data.GroupeInutile): com.jmdargere.cleansmart.data.GroupeInutile {
        if (junkGardes.isEmpty() || g.fichiers.none { it.path in junkGardes }) return g
        val gardes = g.fichiers.filter { it.path in junkGardes }
        val moins = gardes.sumOf { f -> if (f.isDirectory) f.walk().filter { it.isFile }.sumOf { it.length() } else f.length() }
        return g.copy(fichiers = g.fichiers - gardes.toSet(), taille = (g.taille - moins).coerceAtLeast(0))
    }

    fun junkChercher() = run(Tr.t("Fichiers inutiles")) {
        if (demo) { demoAttente(Tr.t("Fichiers inutiles")); junkChercherDemo(); return@run }
        val r = withContext(Dispatchers.IO) { inutiles.chercher(progress(Tr.t("Fichiers inutiles"))) }
        junk = r
        junkChoix = r.filter { it.sur }.map { it.cle }.toSet()
        junkCorbeille = withContext(Dispatchers.IO) { inutiles.tailleCorbeille() }
    }

    private fun junkChercherDemo() {
        val f = java.io.File("demo")
        junk = listOf(
            com.jmdargere.cleansmart.data.GroupeInutile("temp", "🗒️", Tr.t("Fichiers temporaires"), Tr.t("Journaux, sauvegardes temporaires, téléchargements abandonnés. Ne servent plus."), List(214) { f }, 412L shl 20, true),
            com.jmdargere.cleansmart.data.GroupeInutile("mini", "🖼️", Tr.t("Miniatures"), Tr.t("Petites copies des photos pour l'affichage. Elles se recréent toutes seules."), List(3120) { f }, 690L shl 20, true),
            com.jmdargere.cleansmart.data.GroupeInutile("vides", "📂", Tr.t("Dossiers vides"), Tr.t("Ils ne contiennent rien."), List(37) { f }, 0, true),
            com.jmdargere.cleansmart.data.GroupeInutile("apk", "📦", Tr.t("Autres fichiers d'installation (.apk)"), Tr.t("Des applis téléchargées mais pas installées. À vérifier."), List(4) { f }, 180L shl 20, false),
        )
        junkChoix = junk!!.filter { it.sur }.map { it.cle }.toSet()
    }

    fun junkNettoyer() = run(Tr.t("Nettoyage des fichiers inutiles")) {
        val choisis = junk.orEmpty().filter { it.cle in junkChoix }.map { sansGardes(it) }.filter { it.fichiers.isNotEmpty() }
        if (demo) { demoAttente(Tr.t("Nettoyage des fichiers inutiles")); junk = junk.orEmpty().filter { g -> choisis.none { it.cle == g.cle } }; say(Tr.t("✨ 1,1 Go libérés (démonstration)")); return@run }
        val (n, octets) = withContext(Dispatchers.IO) { inutiles.nettoyer(choisis, progress(Tr.t("Nettoyage des fichiers inutiles"))) }
        val libere = choisis.filter { it.sur }.sumOf { it.taille }.coerceAtMost(octets)
        addFreed(libere)
        junkCorbeille = withContext(Dispatchers.IO) { inutiles.tailleCorbeille() }
        junk = junk.orEmpty().filter { g -> choisis.none { it.cle == g.cle } }
        say(Tr.t("✨ %1 nettoyés · %2 libérés", plural(n, Tr.t("élément")), fmtBytes(libere)) +
            if (choisis.any { !it.sur }) Tr.t(" · les fichiers « à vérifier » sont dans la corbeille Clean Smart (7 jours)") else "")
    }

    fun junkRemettre() = run(Tr.t("Remettre les fichiers")) {
        val n = withContext(Dispatchers.IO) { inutiles.remettre() }
        junkCorbeille = 0
        say(Tr.t("↩️ %1 remis à leur place", plural(n, Tr.t("fichier"))))
    }

    /** 2.3.12 : contenu de la corbeille Clean Smart (a lire hors du fil principal). */
    fun junkContenu() = inutiles.contenuCorbeille()

    fun junkViderCorbeille() = run(Tr.t("Vider la corbeille Clean Smart")) {
        val t = withContext(Dispatchers.IO) { inutiles.viderCorbeille() }
        addFreed(t); junkCorbeille = 0
        say(Tr.t("🗑️ Corbeille vidée : %1 récupérés pour de bon", fmtBytes(t)))
    }

    // ------------------------------------------------------------------ quitter Google Photos (export Takeout)

    /** Un suivi separe pour Google Photos et pour iCloud Photos. */
    private val exports = com.jmdargere.cleansmart.data.SourceExport.entries.associateWith { com.jmdargere.cleansmart.data.GoogleExport(app, it) }
    var google = exports.getValue(com.jmdargere.cleansmart.data.SourceExport.GOOGLE); private set
    var gpSource by mutableStateOf(com.jmdargere.cleansmart.data.SourceExport.GOOGLE); private set

    /** Choisit l'onglet : Google Photos ou iCloud Photos. */
    fun gpUtiliser(s: com.jmdargere.cleansmart.data.SourceExport) {
        if (s != gpSource) gpVerif = null
        google = exports.getValue(s); gpSource = s
        gpTotal = google.total(); gpTaille = google.tailleGoogleGo; gpDest = google.nomDestination(); gpDestOk = google.destinationOk()
        gpNb = google.nbFichiers; gpDemande = google.exportDemande; gpTermine = google.termine; gpEtats = google.etats(); gpDernier = null
    }

    var gpTotal by mutableStateOf(google.total()); private set
    var gpTaille by mutableIntStateOf(google.tailleGoogleGo); private set
    var gpDest by mutableStateOf(google.nomDestination()); private set
    var gpDestOk by mutableStateOf(google.destinationOk()); private set
    var gpNb by mutableIntStateOf(google.nbFichiers); private set
    var gpDemande by mutableStateOf(google.exportDemande); private set
    var gpTermine by mutableStateOf(google.termine); private set
    var gpEtats by mutableStateOf(google.etats()); private set
    var gpDernier by mutableStateOf<Pair<String, com.jmdargere.cleansmart.data.ExportStats>?>(null); private set

    /** Resultat de « Vérifier le disque » (null = pas encore fait). */
    var gpVerif by mutableStateOf<com.jmdargere.cleansmart.data.GoogleExport.Verification?>(null); private set

    fun gpVerifier() = run(Tr.t("Vérification du disque")) {
        if (demo) { demoAttente(Tr.t("Vérification du disque")); gpVerif = com.jmdargere.cleansmart.data.GoogleExport.Verification(8412, emptyList(), emptyList(), 0); return@run }
        gpVerif = withContext(Dispatchers.IO) { google.verifierDisque(progress(Tr.t("Vérification du disque"))) }
    }

    /** Relit l'etat de l'onglet (apres le mode automatique, qui travaille dans un service a part). */
    fun gpRafraichir() = gpUtiliser(gpSource)

    fun gpSetTaille(go: Int) { gpTaille = go; google.tailleGoogleGo = go }
    fun gpSetDest(uri: android.net.Uri) { google.destination = uri; gpDest = google.nomDestination(); gpDestOk = google.destinationOk() }
    fun gpRafraichirDisque() { gpDestOk = google.destinationOk() }
    fun gpSetNb(n: Int) { gpNb = n; google.nbFichiers = n }
    fun gpSetDemande(v: Boolean) { gpDemande = v; google.exportDemande = v }
    fun gpSetTermine(v: Boolean) { gpTermine = v; google.termine = v }

    /** Avancement global : part de la phototheque deja a l'abri (0..1). */
    val gpAvancement: Float get() = if (gpTaille > 0) (gpTotal.octets.toFloat() / (gpTaille * (1L shl 30))).coerceIn(0f, 1f) else 0f

    /** Probleme detecte avant de commencer (telephone plein, disque plein ou debranche...) : affiche avec les conseils. */
    var gpProbleme by mutableStateOf<String?>(null)

    /** Traite un fichier ZIP de l'export Google : rangement par annee, doublons, rafales, verification. */
    fun gpTraiter(zip: android.net.Uri, onFini: (android.net.Uri) -> Unit) = run(Tr.t("Fichier %1", gpSource.nom)) {
        if (demo) { say(Tr.t("En démonstration, aucun fichier n'est traité. Quitte la démonstration (Options) pour le faire vraiment.")); return@run }
        val pb = withContext(Dispatchers.IO) { google.verifierAvant(zip) }
        if (pb != null) { gpProbleme = pb; return@run }
        // la copie a ete effacee du disque : on oublie ce qui avait ete copie, et on recopie tout
        if (withContext(Dispatchers.IO) { google.copieEffacee() }) {
            withContext(Dispatchers.IO) { google.oublierCopies() }
            gpTotal = google.total(); gpEtats = google.etats(); gpTermine = false
            say(Tr.t("La copie sur le disque a été effacée : Clean Smart recopie tout depuis le début."))
        }
        val nom = google.nomDe(zip)
        upd(Tr.t("Fichier %1", gpSource.nom), Tr.t("Ouverture de %1…", nom), 0)
        val s = withContext(Dispatchers.IO) { google.traiterZip(zip, progress(nom)) }
        gpDernier = nom to s
        gpTotal = google.total()
        gpEtats = google.etats()
        val num = google.numero(nom)
        val annonce = google.totalDansNom(nom)          // Apple : « Part 3 of 12 » -> 12 fichiers
        if (maxOf(num, annonce) > gpNb) gpSetNb(maxOf(num, annonce))
        // notification : utile si le telephone est pose ou l'appli en arriere-plan
        Night.notify(ctx, 10,
            if (s.sansProbleme) Tr.t("✅ Fichier %1 terminé", if (num > 0) "%03d".format(num) else nom) else Tr.t("⚠️ Fichier %1 à reprendre", if (num > 0) "%03d".format(num) else nom),
            if (s.sansProbleme) Tr.t("%1 et %2 à l'abri. Tu peux le supprimer et télécharger le suivant.", plural(s.photos, "photo"), plural(s.videos, Tr.t("vidéo")))
            else Tr.t("Ouvre Clean Smart pour voir quoi faire. Rien n'est perdu."))
        onFini(zip)
    }

    fun gpSupprimerZip(zip: android.net.Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { google.supprimerZip(zip) }
            say(if (ok) Tr.t("🗑️ Fichier supprimé du téléphone : place libre pour le suivant")
                else Tr.t("Supprime ce fichier toi-même dans Téléchargements pour faire de la place."))
        }
    }

    /** « J'ai efface ma copie » : tout sera recopie, en gardant le disque et les reglages de l'onglet. */
    fun gpOublierCopies() {
        google.oublierCopies()
        gpTotal = google.total(); gpEtats = google.etats(); gpTermine = false; gpDernier = null
        say(Tr.t("C'est fait : le prochain fichier sera entièrement recopié."))
    }

    fun gpRecommencer() {
        google.remettreAZero()
        gpTotal = google.total(); gpTaille = 0; gpDest = google.nomDestination(); gpDestOk = false; gpDernier = null
        gpNb = 0; gpDemande = false; gpTermine = false; gpEtats = emptyMap()
    }

    // ------------------------------------------------------------------ Menage complet : parcours en 5 ecrans (2.2)
    //  1 je regarde tout · 2 ce que je nettoie tout seul (sans risque) · 3 a toi de decider · 4 je mets a l'abri · 5 bilan

    /** L'ecran du parcours ou l'on est (1 a 5). */
    var parcoursEtape by mutableIntStateOf(1)
    /** Mails surs trouves a l'etape 1 (pubs, newsletters, notifications, doublons) et nombre de spams. */
    var pcMailsSurs by mutableStateOf<List<com.jmdargere.cleansmart.data.BigMail>?>(null); private set
    var pcSpams by mutableIntStateOf(0); private set
    /** Mails surs que l'utilisateur a decide de garder (touches dans la liste « voir »). */
    var pcMailsGardes by mutableStateOf(setOf<Long>())
    fun pcMailBasculer(uid: Long) { pcMailsGardes = if (uid in pcMailsGardes) pcMailsGardes - uid else pcMailsGardes + uid }
    /** Les mails surs qui vont partir (sans ceux que l'utilisateur garde). */
    val pcMailsAJeter: List<com.jmdargere.cleansmart.data.BigMail> get() = pcMailsSurs.orEmpty().filter { it.uid !in pcMailsGardes }
    /** L'analyse de la boite mail a echoue (pas de reseau...). */
    var pcMailErreur by mutableStateOf(false); private set
    /** Ce que le parcours a deja fait (pour le bilan et pour « annuler le menage d'aujourd'hui »). */
    var pcLibereTel by mutableLongStateOf(0L); private set
    var pcPhotosOctets by mutableLongStateOf(0L); private set
    var pcMails by mutableIntStateOf(0); private set
    var pcMailsOctets by mutableLongStateOf(0L); private set
    private val pcPhotos = ArrayList<android.net.Uri>()
    private val pcMailIds = ArrayList<String>()
    private var pcAttendPhotos = false
    /** Date du dernier menage complet termine (feu tricolore de l'accueil). */
    var dernierMenage by mutableLongStateOf(prefs.getLong("dernierMenage", 0)); private set
    /** Le menage d'aujourd'hui peut etre annule (photos remises, mails remis). */
    val peutAnnulerParcours: Boolean get() = pcPhotos.isNotEmpty() || pcMailIds.isNotEmpty()

    private fun sauverParcours() {
        prefs.edit().putString("pcPhotos", pcPhotos.joinToString("\n")).putString("pcMails", pcMailIds.joinToString("\n")).apply()
    }

    init {
        prefs.getString("pcPhotos", null)?.split("\n")?.filter { it.isNotBlank() }?.forEach { pcPhotos += android.net.Uri.parse(it) }
        prefs.getString("pcMails", null)?.split("\n")?.filter { it.isNotBlank() }?.forEach { pcMailIds += it }
    }

    /** Le sablier : 3 parties (photos, telephone, mails) sur une seule jauge. */
    private fun pcEtape(n: Int, nom: String): (String, Int) -> Unit = { step, pct ->
        viewModelScope.launch(Dispatchers.Main) {
            upd(Tr.t("Je regarde tout"), if (step.isBlank()) nom else "$nom · $step", (n * 100 + pct.coerceIn(0, 100)) / 3)
        }
    }

    /** Recommence le parcours au debut (nouveau menage). */
    /**
     * 2.3.6 : « Fais tout pour moi » : j'analyse, je nettoie le sans-risque, je garde tout le personnel (sans le noter :
     * il sera repropose au prochain menage), je saute la sauvegarde et j'arrive au bilan. Annulable depuis le bilan.
     */
    var pcAuto by mutableStateOf(false); private set
    private var pcAutoNettoye = false
    fun lancerAuto() { pcAuto = true; pcAutoNettoye = false; chaineDebut = System.currentTimeMillis() }
    fun parcoursAutoSuite(nettoyer: () -> Unit) {
        if (!pcAuto || busy != null || pcAttendPhotos) return
        when (parcoursEtape) {
            2 -> if (!pcAutoNettoye) { pcAutoNettoye = true; nettoyer() }
            3, 4 -> {
                guideDone = guideDone + 2; mailGuideDone = mailGuideDone + 2
                pcAuto = false
                parcoursEtape = 4; parcoursSuivant()
            }
        }
    }

    fun parcoursNouveau() {
        pcAuto = false; pcAutoNettoye = false
        parcoursEtape = 1
        pcMailsSurs = null; pcSpams = 0; pcMailErreur = false; pcMailsGardes = emptySet()
        pcLibereTel = 0; pcPhotosOctets = 0; pcMails = 0; pcMailsOctets = 0
        pcPhotos.clear(); pcMailIds.clear(); sauverParcours()
        guideDone = emptySet(); mailGuideDone = emptySet(); safeGardees = emptySet()
    }

    /** Etape 1 : je regarde tout (photos, fichiers inutiles, boite mail). Rien n'est touche. */
    fun parcoursAnalyser(photosOk: Boolean, contactsOk: Boolean) = run(Tr.t("Je regarde tout"), bandeau = false,
        apres = { parcoursEtape = 2 }) {
        cachesMesurer()   // 2.3.14 : on mesure les caches en silence, pour le bonus du bilan
        // 1. les photos
        if (photosOk) {
            val p = pcEtape(0, Tr.t("📸 Photos"))
            p("", 0)
            if (demo) {
                demoAttente(Tr.t("Je regarde tout"))
                media = com.jmdargere.cleansmart.data.Demo.media()
                contacts = com.jmdargere.cleansmart.data.Demo.contacts()
            } else {
                val r = withContext(Dispatchers.IO) { scanner.scan(settings, p) }
                media = r
                selected = (r.duplicates + r.similar).flatMap { g -> g.items.filter { it.key != g.keep }.map { it.key } }.toSet()
                if (contactsOk) contacts = withContext(Dispatchers.IO) { runCatching { contactsCleaner.scan() }.getOrNull() }
                trash = withContext(Dispatchers.IO) { runCatching { scanner.trashed() }.getOrDefault(emptyList()) }
                saveExcluded(discardKeys())
            }
        }
        // 2. le telephone : fichiers inutiles (rien n'est efface ici)
        if (demo) junkChercherDemo()
        else if (inutiles.acces()) runCatching {
            val p = pcEtape(1, Tr.t("🧹 Téléphone"))
            p("", 0)
            val r = withContext(Dispatchers.IO) { inutiles.chercher(p) }
            junk = r
            junkChoix = r.filter { it.sur }.map { it.cle }.toSet()
            junkCorbeille = withContext(Dispatchers.IO) { inutiles.tailleCorbeille() }
        }
        // 3. les mails : on regarde seulement
        pcMailsSurs = null; pcSpams = 0; pcMailErreur = false
        if (mailAccount.ready) {
            val p = pcEtape(2, Tr.t("✉️ Mails"))
            p("", 0)
            try {
                if (demo) {
                    mailResult = com.jmdargere.cleansmart.data.Demo.mails()
                    pcMailsSurs = com.jmdargere.cleansmart.data.Demo.revue(); pcSpams = 23
                } else {
                    val r = withContext(Dispatchers.IO) { mail.scan(3000, settings, p) }
                    mailResult = r
                    pcMailsSurs = withContext(Dispatchers.IO) { mail.apercu(critereMailsSurs(r)) }
                    pcSpams = withContext(Dispatchers.IO) { runCatching { mail.apercu(MailCriteria.Spam).size }.getOrDefault(0) }
                }
            } catch (e: Exception) {
                pcMailErreur = true
                if (e is com.jmdargere.cleansmart.data.MotDePasseRefuse) mailRefuse = true
            }
        }
    }

    /** Les mails sans risque : pubs, newsletters, notifications automatiques, doublons (jamais les importants). */
    private fun critereMailsSurs(r: MailResult) = MailCriteria.Tous(listOf(
        MailCriteria.From(r.senders.filter { (it.newsletter || it.notif) && !it.important }.map { it.email }),
        MailCriteria.Uids(r.doublons)))

    /** Ce que l'etape 2 va nettoyer tout seul. */
    val pcJunkSurs: List<com.jmdargere.cleansmart.data.GroupeInutile> get() = junk.orEmpty().filter { it.sur }.map { sansGardes(it) }.filter { it.fichiers.isNotEmpty() }

    /**
     * Etape 2 : je nettoie tout seul ce qui est sans risque. Fichiers inutiles surs, mails surs + spam (corbeille de la
     * messagerie, 30 jours), puis les photos sures (Android demande une seule confirmation : [onPhotos]).
     */
    fun parcoursNettoyerSur(onPhotos: (IntentSender) -> Unit) = run(Tr.t("Nettoyage sans risque"), bandeau = false,
        apres = {
            if (safeItems.isEmpty()) parcoursEtape = 3
            else { pcAttendPhotos = true; pendingGuideStep = 1; trashItems(safeItems, onPhotos) }
        }) {
        val titre = Tr.t("Nettoyage sans risque")
        // 1. les fichiers inutiles surs
        val surs = pcJunkSurs
        if (surs.isNotEmpty()) {
            upd(titre, Tr.t("🧹 Téléphone"), 10)
            if (demo) { demoAttente(titre); pcLibereTel += surs.sumOf { it.taille } }
            else {
                val (_, octets) = withContext(Dispatchers.IO) { inutiles.nettoyer(surs, progress(titre)) }
                val lib = surs.sumOf { it.taille }.coerceAtMost(octets)
                addFreed(lib); pcLibereTel += lib
                junkCorbeille = withContext(Dispatchers.IO) { inutiles.tailleCorbeille() }
            }
            junk = junk.orEmpty().filter { g -> surs.none { it.cle == g.cle } }
        }
        // 2. les mails surs et le spam
        val r = mailResult
        if (mailAccount.ready && r != null && !pcMailErreur) {
            upd(titre, Tr.t("✉️ Mails"), 60)
            if (demo) { pcMails += pcMailsAJeter.size + pcSpams }
            else {
                val uids = pcMailsAJeter.map { it.uid }
                val n = if (uids.isEmpty()) 0 else jeterMails(MailCriteria.Uids(uids))
                pcMails += n; pcMailsOctets += mail.derniersOctets
                pcMailIds += mail.derniersIds
                if (pcSpams > 0) runCatching {
                    pcMails += jeterMails(MailCriteria.Spam, dansSpam = true); pcMailsOctets += mail.derniersOctets
                }
                sauverParcours()
                mailResult = withContext(Dispatchers.IO) { runCatching { mail.scan(3000, settings, progress(titre)) }.getOrDefault(r) }
            }
            pcMailsSurs = emptyList(); pcSpams = 0; pcMailsGardes = emptySet()
            mailGuideDone = mailGuideDone + 1
        }
    }

    /** Passer a l'etape suivante. A la fin : le menage est date (feu tricolore de l'accueil). */
    fun parcoursSuivant() {
        parcoursEtape = (parcoursEtape + 1).coerceAtMost(5)
        if (parcoursEtape == 5) {
            dernierMenage = System.currentTimeMillis()
            prefs.edit().putLong("dernierMenage", dernierMenage).apply()
        }
    }

    /** Place liberee sur le telephone pendant ce menage (fichiers inutiles + photos). */
    val pcLibereTotal: Long get() = pcLibereTel + pcPhotosOctets

    /** « Annuler le menage d'aujourd'hui » : les mails reviennent dans la boite, puis les photos ([onPhotos], confirme par Android). */
    fun parcoursAnnuler(onPhotos: (IntentSender) -> Unit) = run(Tr.t("Annuler le ménage d'aujourd'hui"), bandeau = false) {
        if (pcMailIds.isNotEmpty() && !demo) {
            val n = withContext(Dispatchers.IO) { runCatching { mail.restoreIds(pcMailIds.toList()) }.getOrDefault(-1) }
            if (n >= 0) { pcMailIds.clear(); sauverParcours(); say(Tr.t("↩️ %1 dans la boîte de réception", plural(n, Tr.t("mail remis"), Tr.t("mails remis")))) }
            else say(Tr.t("La boîte mail n'a pas répondu : réessaie plus tard."))
        }
        if (demo) { pcMailIds.clear(); pcPhotos.clear(); oublierDerniers(); say(Tr.t("↩️ Ménage annulé (démonstration)")); return@run }
        if (pcPhotos.isNotEmpty()) {
            runCatching { MediaStore.createTrashRequest(ctx.contentResolver, pcPhotos.toList(), false) }
                .onSuccess { onPhotos(it.intentSender) }
                .onFailure { say(Tr.t("Impossible d'annuler : les fichiers ont peut-être déjà été supprimés définitivement.")) }
        }
    }

    fun onParcoursAnnule(ok: Boolean) {
        if (!ok) return
        say(Tr.t("↩️ %1 remis dans la galerie", plural(pcPhotos.size, "fichier")))
        com.jmdargere.cleansmart.data.SuiviCorbeille.retirer(ctx, pcPhotos)
        pcPhotos.clear(); sauverParcours(); oublierDerniers()
        refreshTrash(); refreshStorage()
    }

    /** Les photos sont deja remises : « J'ai fait une betise » n'a plus rien a remettre. */
    private fun oublierDerniers() {
        lastTrashed = emptyList()
        prefs.edit().remove("lastTrashed").apply()
    }

    // ------------------------------------------------------------------ menage guide des mails (4 etapes)

    var mailGuideDone by mutableStateOf(setOf<Int>()); private set

    /** Etape 1 : newsletters et notifications (jamais les expediteurs importants). */
    val mailSafeSenders: List<com.jmdargere.cleansmart.data.Sender>
        get() = mailResult?.senders?.filter { (it.newsletter || it.notif) && !it.important } ?: emptyList()

    fun mailGuideClean() {
        if (demo) { mailVoir(Tr.t("🧹 Ménage sûr"), MailCriteria.Uids(emptyList())) { mailGuideDone = mailGuideDone + 1 }; return }
        val r = mailResult ?: return
        mailVoir(Tr.t("🧹 Ménage sûr : newsletters, notifications, doublons"),
            MailCriteria.Tous(listOf(MailCriteria.From(mailSafeSenders.map { it.email }), MailCriteria.Uids(r.doublons)))) { mailGuideDone = mailGuideDone + 1 }
    }

    // Etape 2 : tri par expediteur, une carte a la fois (gauche = tout jeter, droite = garder)
    var mailSwipeList by mutableStateOf<List<com.jmdargere.cleansmart.data.Sender>>(emptyList()); private set
    var mailSwipeIndex by mutableIntStateOf(0); private set
    var mailSwipeTrash by mutableStateOf<List<com.jmdargere.cleansmart.data.Sender>>(emptyList()); private set

    /** 2.3.6 : expediteurs gardes au tri (un par un ou « Tout garder ») : on ne les repropose plus. */
    private val fichierExpGardes get() = java.io.File(ctx.filesDir, "expediteurs_gardes_tri.txt")
    var expGardes by mutableStateOf<Set<String>>(
        runCatching { fichierExpGardes.readLines().filter { it.isNotBlank() }.toSet() }.getOrDefault(emptySet())); private set
    private fun memoriserExp(emails: Collection<String>) {
        if (demo || emails.isEmpty()) return
        expGardes = expGardes + emails.map { it.lowercase() }
        runCatching { fichierExpGardes.writeText(expGardes.joinToString("\n")) }
    }
    /** Les expediteurs a trier soi-meme : ni importants, ni newsletters, ni notifications, ni deja gardes. */
    val mailATrier: List<com.jmdargere.cleansmart.data.Sender>
        get() = mailResult?.senders?.filter { !it.important && !it.newsletter && !it.notif && it.email.lowercase() !in expGardes } ?: emptyList()
    fun mailSwipeToutGarder() {
        memoriserExp(mailSwipeList.drop(mailSwipeIndex).map { it.email })
        mailSwipeIndex = mailSwipeList.size
        if (mailSwipeTrash.isEmpty()) mailGuideDone = mailGuideDone + 2
    }
    fun mailToutGarder() {
        memoriserExp(mailATrier.map { it.email })
        mailGuideDone = mailGuideDone + 2
    }

    fun mailGuideReview() {
        mailSwipeList = mailATrier
        mailSwipeIndex = 0
        mailSwipeTrash = emptyList()
    }

    fun mailSwipe(jeter: Boolean) {
        val s = mailSwipeList.getOrNull(mailSwipeIndex) ?: return
        if (jeter) mailSwipeTrash = mailSwipeTrash + s else memoriserExp(listOf(s.email))
        mailSwipeIndex++
        if (mailSwipeIndex >= mailSwipeList.size && mailSwipeTrash.isEmpty()) mailGuideDone = mailGuideDone + 2
    }

    fun mailSwipeUndo() {
        if (mailSwipeIndex == 0) return
        mailSwipeIndex--
        val back = mailSwipeList[mailSwipeIndex]
        mailSwipeTrash = mailSwipeTrash.filter { it.email != back.email }
        if (back.email.lowercase() in expGardes) {
            expGardes = expGardes - back.email.lowercase()
            runCatching { fichierExpGardes.writeText(expGardes.joinToString(System.lineSeparator())) }
        }
    }

    fun mailSwipeApply() {
        if (demo) { mailSwipeTrash = emptyList(); mailGuideDone = mailGuideDone + 2; say(Tr.t("✨ Mails mis à la corbeille (démonstration)")); return }
        mailVoir(Tr.t("👆 Les expéditeurs que tu as jetés"), MailCriteria.From(mailSwipeTrash.map { it.email })) {
            mailSwipeTrash = emptyList(); mailGuideDone = mailGuideDone + 2
        }
    }

    /** Etape 3 : mettre a l'abri l'important (banque, administration, sante, factures) et tous les mails avec un PDF. */
    fun mailGuideSave() = run(Tr.t("Mettre à l'abri l'important")) {
        if (demo) { demoAttente(Tr.t("Mettre à l'abri l'important")); mailGuideDone = mailGuideDone + 3; say(Tr.t("✅ 312 mails importants à l'abri (démonstration)")); return@run }
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde (Options).")); return@run }
        val r = mailResult ?: return@run
        val avecPdf = withContext(Dispatchers.IO) {
            mail.listWithAttachments(3000, progress(Tr.t("Recherche des mails avec PDF"))).filter { it.hasPdf }.map { it.uid }
        }
        val uids = (r.aGarder + avecPdf).distinct()
        val saved = java.util.concurrent.CopyOnWriteArrayList<com.jmdargere.cleansmart.data.SavedMail>()
        val lot = sauverMails(tree!!, uids, Tr.t("Sauvegarde des mails importants"), saved, r.aGarder.toSet())
        // et dans la messagerie : la boite protegee (Banque, Impots, Sante, Maison, Famille)
        runCatching {
            val contacts = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.Regles.emailsContacts(ctx) }
            mailProteges = withContext(Dispatchers.IO) { mail.proteger(contacts, progress(Tr.t("Boîte protégée"))) }
            ctx.getSharedPreferences("mail_regles", Context.MODE_PRIVATE).edit().putBoolean("protegerAuto", true).apply()
        }
        mailGuideDone = mailGuideDone + 3
        say(Tr.t("✅ %1 mails importants à l'abri · %2 PDF réunis · archive index.html à jour", fmtNum(saved.size), fmtNum(saved.sumOf { it.pdf })) +
                texteLot(lot))
    }

    /**
     * 2.3.13 : sauvegarde des mails « reprise » (les mails deja copies ne sont pas recopies si la sauvegarde a ete coupee),
     * avec l'index mis a jour tous les 50 mails et la liste des mails sautes (pour « Reessayer ceux-la »).
     */
    private class LotMails(val sautes: List<com.jmdargere.cleansmart.data.Saute>, val repris: Int, val importants: Int)

    /** Mails sautes par la derniere sauvegarde (le bouton « Reessayer ceux-la » les relance). */
    var mailSautes by mutableStateOf<List<com.jmdargere.cleansmart.data.Saute>>(emptyList()); private set
    /** Parmi eux, ceux qui sont IMPORTANTS (banque, impots, sante, factures...) : alerte rouge. */
    var mailSautesImportants by mutableStateOf(0); private set
    private var mailImportantsUids: Set<Long> = emptySet()

    private suspend fun sauverMails(tree: android.net.Uri, uids: List<Long>, titre: String,
                                    saved: MutableList<com.jmdargere.cleansmart.data.SavedMail>, importants: Set<Long>): LotMails {
        val lot = withContext(Dispatchers.IO) {
            backup.nouveauLot()
            val reprise = com.jmdargere.cleansmart.data.ReprisMails(ctx, tree.toString() + "|" + mailAccount.email)
            val restant = uids.filter { !reprise.deja(it) }
            val deja = uids.size - restant.size
            if (deja > 0) com.jmdargere.cleansmart.data.JournalMail.note("Reprise : $deja mail(s) déjà sauvegardés, ${restant.size} à faire")
            var depuisIndex = 0
            val sautes = mail.forEachMail(restant, progress(titre), reussi = { uid ->
                reprise.marquer(uid)
                if (++depuisIndex % 50 == 0) runCatching { backup.updateMailIndex(tree, saved.toList()) }
            }) { m -> saved += backup.saveMail(tree, m) }
            backup.updateMailIndex(tree, saved.toList())
            if (sautes.isEmpty()) reprise.effacer() else reprise.ecrire()
            LotMails(sautes, deja, sautes.count { it.uid in importants })
        }
        mailImportantsUids = importants
        mailSautes = lot.sautes
        mailSautesImportants = lot.importants
        return lot
    }

    /** « Reessayer ceux-la » : relance la sauvegarde des seuls mails sautes. */
    fun mailReessayer() = run(Tr.t("Sauvegarde des mails sautés")) {
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde (Options).")); return@run }
        val uids = mailSautes.map { it.uid }
        if (uids.isEmpty()) return@run
        val saved = java.util.concurrent.CopyOnWriteArrayList<com.jmdargere.cleansmart.data.SavedMail>()
        val lot = sauverMails(tree!!, uids, Tr.t("Sauvegarde des mails sautés"), saved, mailImportantsUids)
        say(Tr.t("✅ %1 mail(s) sauvegardé(s) · %2 PDF · archive CleanSmart/Mails/index.html à jour", fmtNum(saved.size), fmtNum(saved.sumOf { it.pdf })) +
                texteLot(lot))
    }

    private fun texteLot(lot: LotMails): String =
        (if (lot.repris > 0) "\n" + Tr.t("↩️ %1 mail(s) déjà sauvegardés avant l'interruption : repris là où ça s'était arrêté.", fmtNum(lot.repris)) else "") +
        (if (lot.importants > 0) "\n" + Tr.t("🚨 Attention : %1 mail(s) important(s) n'ont PAS pu être sauvegardés.", fmtNum(lot.importants)) else "") +
        texteSautes(lot.sautes)

    /** 2.3.11 : mails que la messagerie n'a pas pu envoyer a temps (sautes pour ne pas bloquer le reste). */
    private fun texteSautes(sautes: List<com.jmdargere.cleansmart.data.Saute>): String =
        if (sautes.isEmpty()) "" else "\n" + Tr.t("⚠️ %1 mail(s) sautés (trop longs à télécharger ou illisibles) : relance cette étape plus tard.", fmtNum(sautes.size)) +
                " " + sautes.take(3).joinToString(" · ") { it.objet }

    /** Etape 4 : liberer la boite (vieux mails, jamais les importants). */
    fun mailGuideFree() {
        if (demo) { mailVoir(Tr.t("🕰️ Vieux mails"), MailCriteria.Uids(emptyList())) { mailGuideDone = mailGuideDone + 4 }; return }
        mailVoir(Tr.t("🕰️ Vieux mails (les importants sont gardés)"), MailCriteria.Old(settings.oldMailYears)) { mailGuideDone = mailGuideDone + 4 }
    }

    // ------------------------------------------------------------------ sauvegarde de mails choisis

    var mailFiles by mutableStateOf<List<MailWithFiles>?>(null); private set
    var mailFilesSel by mutableStateOf(setOf<Long>()); private set

    fun findMailAttachments() = run(Tr.t("Mails avec pièces jointes")) {
        if (demo) {
            mailFiles = listOf(com.jmdargere.cleansmart.data.MailWithFiles(1, Tr.t("Électricité"), Tr.t("Votre facture"), System.currentTimeMillis(), 300_000, listOf("facture.pdf")),
                com.jmdargere.cleansmart.data.MailWithFiles(2, Tr.t("Paul"), Tr.t("Photos du week-end"), System.currentTimeMillis(), 8_000_000, listOf("plage.jpg", "repas.jpg")))
            return@run
        }
        mailFiles = withContext(Dispatchers.IO) { mail.listWithAttachments(3000, progress(Tr.t("Mails avec pièces jointes"))) }
        mailFilesSel = emptySet()
    }

    fun toggleMailFile(uid: Long) { mailFilesSel = if (uid in mailFilesSel) mailFilesSel - uid else mailFilesSel + uid }

    /** Coche tout (ou seulement les mails avec un PDF), ou decoche tout. */
    fun selectMailFiles(mode: String) {
        val l = mailFiles ?: return
        mailFilesSel = when (mode) {
            "pdf" -> l.filter { it.hasPdf }.map { it.uid }.toSet()
            "all" -> l.map { it.uid }.toSet()
            else -> emptySet()
        }
    }

    fun saveSelectedMails() = run(Tr.t("Sauvegarde des mails")) {
        if (demo) { demoAttente(Tr.t("Sauvegarde des mails")); mailFilesSel = emptySet(); say(Tr.t("✅ Mails sauvegardés (démonstration)")); return@run }
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde.")); return@run }
        val uids = mailFilesSel.toList()
        val saved = java.util.concurrent.CopyOnWriteArrayList<com.jmdargere.cleansmart.data.SavedMail>()
        val lot = sauverMails(tree!!, uids, Tr.t("Sauvegarde des mails"), saved, emptySet())
        mailFilesSel = emptySet()
        say(Tr.t("✅ %1 mail(s) sauvegardé(s) · %2 PDF · archive CleanSmart/Mails/index.html à jour", fmtNum(saved.size), fmtNum(saved.sumOf { it.pdf })) +
                texteLot(lot))
    }

    // ------------------------------------------------------------------ sauvegarde & options

    // ------------------------------------------------------------------ 🛟 À l'abri (2.3.14)

    /** Dossiers de photos (nom, nombre) proposés à la mise à l'abri, et ceux qui sont cochés. */
    var abriDossiers by mutableStateOf<List<Pair<String, Int>>>(emptyList()); private set
    var abriDossiersSel by mutableStateOf<Set<String>>(emptySet())
    /** Expéditeurs de mails proposés, et ceux qui sont cochés. */
    var abriExp by mutableStateOf<List<com.jmdargere.cleansmart.data.Sender>>(emptyList()); private set
    var abriExpSel by mutableStateOf<Set<String>>(emptySet())
    var abriPdf by mutableStateOf(true)
    var abriFactures by mutableStateOf(true)
    var abriTout by mutableStateOf(false)
    var abriPret by mutableStateOf(false); private set
    /** Change à chaque 🛡️ posé ou retiré, pour redessiner l'écran. */
    var protegesVersion by mutableStateOf(0); private set
    var abriNouveaux by mutableStateOf(0); private set

    fun abriRafraichir() {
        abriNouveaux = com.jmdargere.cleansmart.data.Proteges.nouveauxDepuisAbri(ctx)
        protegesVersion++
    }

    fun abriProtegerDossier(nom: String) { com.jmdargere.cleansmart.data.Proteges.dossierBasculer(ctx, nom); abriRafraichir() }
    fun abriProtegerPhoto(m: MediaItem) { com.jmdargere.cleansmart.data.Proteges.photoBasculer(ctx, m.key, m.name); abriRafraichir() }
    /** Photos de chaque dossier, pour les voir et en protéger une par une. */
    var abriParDossier by mutableStateOf<Map<String, List<MediaItem>>>(emptyMap()); private set
    fun abriProtegerMail(m: com.jmdargere.cleansmart.data.BigMail) {
        com.jmdargere.cleansmart.data.Proteges.mailUidBasculer(ctx, mailAccount.email, m.uid, m.subject.ifBlank { m.from }); abriRafraichir()
    }
    /** Les mails d'un expéditeur (pour 👁️), lus sur le serveur. */
    suspend fun abriMailsDe(email: String): List<com.jmdargere.cleansmart.data.BigMail> =
        if (demo) emptyList() else withContext(Dispatchers.IO) { runCatching { mail.mailsDe(email) }.getOrDefault(emptyList()) }
    /** « Après la copie, enlever du téléphone ce qui est bien copié » (jamais les 🛡️, les contacts ni les mails importants). */
    var abriEnlever by mutableStateOf(false)
    var abriEnleverPhotos by mutableStateOf<List<MediaItem>>(emptyList()); private set
    var abriEnleverMails by mutableStateOf<List<Long>>(emptyList()); private set
    fun abriEnleverFait() { abriEnleverPhotos = emptyList(); abriEnleverMails = emptyList() }
    /** Met ces mails dans la corbeille du compte (récupérables ~30 jours). Les mails protégés un par un restent. */
    fun abriEffacerMails(uids: List<Long>) {
        if (uids.isEmpty() || demo) return
        viewModelScope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { mail.trash(MailCriteria.Uids(uids)) }.getOrDefault(0) }
            say(Tr.t("✅ %1 mail(s) mis à la corbeille", fmtNum(n)))
        }
    }
    suspend fun abriLireMail(uid: Long): Pair<String, List<String>>? =
        if (demo) null else withContext(Dispatchers.IO) { runCatching { mail.lireMail(uid) }.getOrNull() }
    fun abriProtegerExp(email: String) { com.jmdargere.cleansmart.data.Proteges.mailBasculer(ctx, email); abriRafraichir() }

    /** Prépare les listes : dossiers de photos, expéditeurs (tes contacts, les importants et les protégés sont cochés d'office). */
    fun abriPreparer() = run(Tr.t("Je prépare la liste"), bandeau = false) {
        if (demo) {
            abriDossiers = listOf("Camera" to 2480, "Voyage 2024" to 312, "WhatsApp Images" to 1210)
            abriDossiersSel = abriDossiers.map { it.first }.toSet()
            abriPret = true; abriRafraichir(); return@run
        }
        val dossiers = withContext(Dispatchers.IO) {
            val g = scanner.allMedia().groupBy { it.bucket.ifBlank { "—" } }
            abriParDossier = g.mapValues { e -> e.value.sortedByDescending { it.date } }
            g.map { it.key to it.value.size }.sortedByDescending { it.second }
        }
        abriDossiers = dossiers
        abriDossiersSel = dossiers.map { it.first }.toSet()
        if (mailAccount.ready) {
            if (mailResult == null) {
                mailResult = withContext(Dispatchers.IO) { runCatching { mail.scan(3000, settings, progress(Tr.t("Analyse de la boîte mail"))) }.getOrNull() }
            }
            val contacts = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.Regles.emailsContacts(ctx) }
            val gardes = com.jmdargere.cleansmart.data.Proteges.mails(ctx)
            val liste = mailResult?.senders.orEmpty()
                .sortedWith(compareByDescending<com.jmdargere.cleansmart.data.Sender> { it.email in gardes }
                    .thenByDescending { it.email in contacts }.thenByDescending { it.important }.thenByDescending { it.count })
            abriExp = liste
            abriExpSel = liste.filter { it.email in contacts || it.important || it.email in gardes }.map { it.email }.toSet()
        }
        abriPret = true
        abriRafraichir()
    }

    /** Copie ce qui est choisi (photos, mails) dans le dossier de sauvegarde, puis note la date. */
    fun abriLancer() = run(Tr.t("Mise à l'abri")) {
        if (demo) { demoAttente(Tr.t("Mise à l'abri")); say(Tr.t("✅ Mise à l'abri terminée (démonstration)")); return@run }
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde (Options).")); return@run }
        val titre = Tr.t("Mise à l'abri")
        var nPhotos = 0
        if (abriDossiersSel.isNotEmpty() || com.jmdargere.cleansmart.data.Proteges.dossiers(ctx).isNotEmpty()) {
            if (media == null) media = withContext(Dispatchers.IO) { scanner.scan(settings, progress(Tr.t("Tri avant la sauvegarde"))) }
            val skip = discardKeys()
            saveExcluded(skip)
            nPhotos = withContext(Dispatchers.IO) {
                val keep = scanner.allMedia().filter { m ->
                    com.jmdargere.cleansmart.data.Proteges.photo(ctx, m) || (m.bucket.ifBlank { "—" } in abriDossiersSel && m.key !in skip)
                }
                backup.saveMedia(tree!!, keep, progress(titre))
            }
            prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply()
            if (abriEnlever) {
                val cand = withContext(Dispatchers.IO) {
                    scanner.allMedia().filter { m ->
                        !com.jmdargere.cleansmart.data.Proteges.photo(ctx, m) && m.bucket.ifBlank { "—" } in abriDossiersSel && m.key !in skip
                    }
                }
                // seulement les photos RELUES dans la sauvegarde
                abriEnleverPhotos = withContext(Dispatchers.IO) { backup.alreadySaved(tree!!, cand, progress(Tr.t("Vérification de la sauvegarde"))) }
            }
        }
        var texteMails = ""
        if (mailAccount.ready) {
            val r = mailResult
            val uids = LinkedHashSet<Long>()
            if (abriTout) uids += withContext(Dispatchers.IO) { mail.tousUids(progress(titre)) }
            else {
                val exp = (abriExpSel + com.jmdargere.cleansmart.data.Proteges.mails(ctx)).toList()
                if (exp.isNotEmpty()) uids += withContext(Dispatchers.IO) { mail.uidsDe(exp, progress(titre)) }
                if (abriPdf) uids += withContext(Dispatchers.IO) {
                    mail.listWithAttachments(3000, progress(Tr.t("Recherche des mails avec PDF"))).filter { it.hasPdf }.map { it.uid }
                }
                if (abriFactures && r != null) uids += r.aGarder
                uids += com.jmdargere.cleansmart.data.Proteges.mailsUid(ctx, mailAccount.email)
            }
            if (uids.isNotEmpty()) {
                val saved = java.util.concurrent.CopyOnWriteArrayList<com.jmdargere.cleansmart.data.SavedMail>()
                val lot = sauverMails(tree!!, uids.toList(), Tr.t("Sauvegarde des mails importants"), saved, r?.aGarder?.toSet() ?: emptySet())
                runCatching {
                    val contacts = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.Regles.emailsContacts(ctx) }
                    mailProteges = withContext(Dispatchers.IO) { mail.proteger(contacts, progress(Tr.t("Boîte protégée"))) }
                }
                if (abriEnlever && !abriTout && lot.sautes.isEmpty()) {
                    val P = com.jmdargere.cleansmart.data.Proteges
                    val contacts = withContext(Dispatchers.IO) { com.jmdargere.cleansmart.data.Regles.emailsContacts(ctx) }.map { it.lowercase() }.toSet()
                    val gardes = P.mails(ctx).map { it.lowercase() }.toSet()
                    val vers = abriExp.filter { it.email in abriExpSel && !it.important && it.email.lowercase() !in contacts && it.email.lowercase() !in gardes }.map { it.email }
                    if (vers.isNotEmpty()) {
                        val interdits = P.mailsUid(ctx, mailAccount.email) + (r?.aGarder ?: emptyList())
                        abriEnleverMails = withContext(Dispatchers.IO) { mail.uidsDe(vers, progress(titre)) }.filter { it !in interdits }
                    }
                }
                texteMails = "\n" + Tr.t("✅ %1 mails à l'abri · %2 PDF réunis · archive index.html à jour", fmtNum(saved.size), fmtNum(saved.sumOf { it.pdf })) + texteLot(lot)
            }
        }
        com.jmdargere.cleansmart.data.Proteges.marquerAbri(ctx)
        abriRafraichir()
        say(Tr.t("✅ %1 photos copiées à l'abri", fmtNum(nPhotos)) + texteMails)
    }

    fun backupFolderLabel(): String = if (demo) Tr.t("Clé USB (démonstration)") else backup.folderLabel(settings.backupTree)
    fun backupReady(): Boolean = demo || backup.isUsable(settings.backupTree)
    /** 2.3.14 : nom du cloud si le dossier de sauvegarde est chez OneDrive, Dropbox, Drive… (sinon null). */
    fun backupCloud(): String? = if (demo) null else backup.cloud(settings.backupTree)

    /**
     * Sauvegarde INTELLIGENTE : seulement les bonnes photos. Les doublons en trop, les rafales en trop,
     * les photos ratees, les captures d'ecran et les photos jetees au tri rapide ne sont pas sauvegardees.
     * Les favoris vont en plus dans « Mes meilleures ».
     */
    fun backupEverything() = run(Tr.t("Sauvegarde de mes bonnes photos")) {
        if (demo) { demoAttente(Tr.t("Sauvegarde de mes bonnes photos")); guideDone = guideDone + 3; say(Tr.t("✅ 7 958 bonnes photos sauvegardées (démonstration)")); return@run }
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde (Options).")); return@run }
        if (media == null) {
            // on trie d'abord, pour ne pas sauvegarder les doublons et les photos ratees
            media = withContext(Dispatchers.IO) { scanner.scan(settings, progress(Tr.t("Tri avant la sauvegarde"))) }
        }
        val skip = discardKeys()
        saveExcluded(skip)
        // 2.3.10 : affichage tout de suite, avant la première copie (sinon 0 % figé pendant la préparation)
        progress(Tr.t("Sauvegarde de mes bonnes photos"))(Tr.t("Préparation…"), 0)
        val (n, ignored) = withContext(Dispatchers.IO) {
            val all = scanner.allMedia()
            val keep = all.filter { it.key !in skip }
            backup.saveMedia(tree!!, keep, progress(Tr.t("Sauvegarde de mes bonnes photos"))) to (all.size - keep.size)
        }
        guideDone = guideDone + 3
        prefs.edit().putLong("lastBackup", System.currentTimeMillis()).apply()
        say((if (n == 0) Tr.t("Tout était déjà sauvegardé 👍") else Tr.t("✅ %1 nouvelle(s) photo(s) sauvegardée(s)", fmtNum(n))) +
                if (ignored > 0) Tr.t(" · %1 doublons, rafales ou ratées non sauvegardés", fmtNum(ignored)) else "")
    }

    /** Ce qui ne merite pas d'etre sauvegarde (d'apres la derniere analyse et le tri rapide). */
    private fun discardKeys(): Set<String> {
        val r = media ?: return swipeTrash.map { it.key }.toSet()
        return (removable(Cat.DUPLICATES) + removable(Cat.SIMILAR) + r.blurry + r.screens + swipeTrash)
            .map { it.key }.toSet()
    }

    /** Memorise la liste pour la sauvegarde de nuit (qui ne refait pas toute l'analyse). */
    private fun saveExcluded(keys: Set<String>) {
        ctx.getSharedPreferences("nuit", Context.MODE_PRIVATE).edit().putStringSet("exclure", keys).apply()
    }

    // ------------------------------------------------------------------ menage guide (4 etapes)

    /** Etapes deja faites pendant cette session : 1 menage sur, 2 verification, 3 sauvegarde, 4 liberer. */
    var guideDone by mutableStateOf(setOf<Int>()); private set
    private var pendingGuideStep = 0

    /** Etape 1 : ce qui part sans hesiter (doublons, rafales en trop, photos noires/blanches, vieilles captures). */
    val safeItems: List<MediaItem>
        get() = safeTous.filter { it.key !in safeGardees }

    /** Toutes les photos du menage sur, y compris celles que l'utilisateur a decide de garder. */
    val safeTous: List<MediaItem>
        get() {
            val r = media ?: return emptyList()
            val oldScreens = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
            return (removable(Cat.DUPLICATES) + removable(Cat.SIMILAR) +
                    r.blurry.filter { it.note == "Trop sombre" || it.note == "Trop claire" } +
                    r.screens.filter { it.date < oldScreens }).distinctBy { it.key }
        }

    /** Photos du menage sur que l'utilisateur garde (touchees dans la liste a relire). */
    var safeGardees by mutableStateOf(setOf<String>())
    fun safeBasculer(key: String) { safeGardees = if (key in safeGardees) safeGardees - key else safeGardees + key }

    /** Etape 2 : le douteux, a regarder soi-meme (photos floues ou petites, photos WhatsApp, captures recentes). */
    val reviewItems: List<MediaItem>
        get() {
            val r = media ?: return emptyList()
            val safe = safeItems.map { it.key }.toSet()
            val gardees = triGardees
            return (r.blurry + r.whatsapp.filter { !it.video } + r.screens)
                .filter { it.key !in safe && it.key !in gardees }.distinctBy { it.key }.sortedByDescending { it.date }
        }

    fun guideClean(onReady: (IntentSender) -> Unit) {
        pendingGuideStep = 1
        trashItems(safeItems, onReady)
    }

    fun guideReview() {
        swipeList = reviewItems
        swipeIndex = 0
        swipeTrash = emptyList()
        swipeKeep = emptyList()
        pendingGuideStep = 2
    }

    fun guideMark(step: Int) { guideDone = guideDone + step }

    fun updateSettings(s: Settings) {
        Tr.choix = Tr.CODES.getOrNull(s.langue - 1)
        settings = s
        Settings.save(ctx, s)
        Night.schedule(ctx, s)
    }

    // ------------------------------------------------------------------ liberer la place (photos deja sauvegardees)

    /** Photos/videos de plus de N mois, deja presentes dans la sauvegarde : proposees a la corbeille. */
    var freeCandidates by mutableStateOf<List<MediaItem>?>(null); private set

    fun findFreeSpace() = run(Tr.t("Libérer la place")) {
        if (demo) { demoAttente(Tr.t("Libérer la place")); guideDone = guideDone + 4; addFreed(6_400_000_000); say(Tr.t("✨ 6,4 Go libérés (démonstration)")); return@run }
        val tree = settings.backupTree
        if (!backup.isUsable(tree)) { say(Tr.t("Choisis d'abord un dossier de sauvegarde et fais une sauvegarde.")); return@run }
        val limit = System.currentTimeMillis() - settings.keepMonths * 30L * 24 * 3600 * 1000
        freeCandidates = withContext(Dispatchers.IO) {
            val old = scanner.allMedia().filter { it.date in 1 until limit && !(settings.protectFavorites && it.favorite) }
            backup.alreadySaved(tree!!, old, progress(Tr.t("Libérer la place")))
        }
        if (freeCandidates.isNullOrEmpty()) say(Tr.t("Rien à libérer : aucune photo ancienne n'est encore dans la sauvegarde. Lance d'abord « Sauvegarder toutes mes photos »."))
    }

    fun prepareFreeSpace(onReady: (IntentSender) -> Unit) {
        val l = freeCandidates ?: return
        freeCandidates = null
        pendingGuideStep = 4
        trashItems(l, onReady)
    }

    fun cancelFreeSpace() { freeCandidates = null }

    // ------------------------------------------------------------------ PDF souvenir

    fun makeSouvenir(periode: Int, onDone: (android.net.Uri) -> Unit) = run(Tr.t("PDF souvenir")) {
        if (demo) { demoAttente(Tr.t("PDF souvenir")); say(Tr.t("📕 PDF souvenir créé (démonstration)")); return@run }
        upd(Tr.t("PDF souvenir"), Tr.t("Choix des plus belles photos…"), 20)
        val uri = withContext(Dispatchers.IO) { Souvenir.make(ctx, periode, settings) }
        if (uri == null) say(Tr.t("Pas de photos pour cette période.")) else { say(Tr.t("📕 PDF enregistré dans Téléchargements / Clean Smart")); onDone(uri) }
    }

    // ------------------------------------------------------------------ compression des videos

    /** Compresse les videos choisies en 720p, puis propose les originaux a la corbeille. */
    fun compressVideos(items: List<MediaItem>, onOriginals: (List<MediaItem>, Long) -> Unit) = run(Tr.t("Compression des vidéos")) {
        if (demo) { demoAttente(Tr.t("Compression des vidéos")); val v = items.filter { it.video }; onOriginals(v, (v.sumOf { it.size } * 0.75).toLong()); return@run }
        val done = ArrayList<MediaItem>()
        var gain = 0L
        items.filter { it.video }.forEachIndexed { i, v ->
            val label = "Vidéo ${i + 1} / ${items.count { it.video }}"
            val newSize = runCatching {
                VideoCompressor.compress(ctx, v) { pct -> upd(Tr.t("Compression des vidéos"), label, pct) }
            }.getOrElse { e -> say("${v.name} : ${e.message ?: Tr.t("compression impossible")}"); -1L }
            if (newSize in 1 until (v.size * 0.9).toLong()) { done += v; gain += v.size - newSize }
        }
        if (done.isEmpty()) say(Tr.t("Aucune vidéo n'a pu être réduite davantage."))
        else onOriginals(done, gain)
    }

    fun trashOriginals(items: List<MediaItem>, onReady: (IntentSender) -> Unit) = trashItems(items, onReady)
}
