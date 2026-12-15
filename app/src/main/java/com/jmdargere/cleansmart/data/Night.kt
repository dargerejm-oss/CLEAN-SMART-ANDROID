package com.jmdargere.cleansmart.data

import com.jmdargere.cleansmart.Tr

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jmdargere.cleansmart.MainActivity
import com.jmdargere.cleansmart.R
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Le travail de nuit (une fois par jour, vers 2 h du matin) :
 *  - sauvegarde automatique des nouvelles photos dans le dossier choisi (option) ;
 *  - alerte si le telephone n'a presque plus de place (au plus tous les 3 jours) ;
 *  - rapport du mois, le 1er de chaque mois.
 */
object Night {

    private const val WORK = "clean_smart_nuit"
    private const val CHANNEL = "clean_smart"
    private const val LOW_SPACE = 1L shl 30   // 1 Go

    /** Programme (ou arrete) le travail de nuit selon les options. */
    fun schedule(ctx: Context, s: Settings) {
        val wm = WorkManager.getInstance(ctx)
        if (!s.nightBackup && !s.alerts && !s.sundayClean) { wm.cancelUniqueWork(WORK); return }
        val now = Calendar.getInstance()
        val next = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 2); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
        val req = PeriodicWorkRequestBuilder<NightWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun notify(ctx: Context, id: Int, title: String, text: String, ouvrirCaches: Boolean = false) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, Tr.t("Clean Smart"), NotificationManager.IMPORTANCE_DEFAULT))
        val intention = Intent(ctx, MainActivity::class.java)
        if (ouvrirCaches) intention.putExtra(com.jmdargere.cleansmart.Widget.OUVRIR_CACHES, true)   // 2.3.14 : le rappel ouvre « Vider les caches »
        val open = PendingIntent.getActivity(ctx, if (ouvrirCaches) 9 else 0, intention,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_cx_front)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun freeBytes(): Long = runCatching { StatFs(Environment.getDataDirectory().path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    /**
     * Le menage du dimanche, sans rien demander : fichiers inutiles SURS (temporaires, miniatures, caches, dossiers vides,
     * .apk deja installes), spam vers la corbeille de la messagerie. Les photos ne peuvent pas etre jetees sans l'accord
     * de l'utilisateur (Android) : une notification dit combien sont a trier.
     */
    private fun menageDuDimanche(ctx: Context, s: Settings) {
        var libere = 0L
        val inutiles = Inutiles(ctx)
        if (inutiles.acces()) runCatching {
            val surs = inutiles.chercher { _, _ -> }.filter { it.sur }
            libere += inutiles.nettoyer(surs) { _, _ -> }.second
        }
        var spams = 0
        val mc = MailCleaner(ctx)
        if (mc.account().ready) {
            spams = runCatching { mc.trash(MailCriteria.Spam) }.getOrDefault(0)
            // 2.2 : aussi les pubs, newsletters, notifications et doublons (jamais les importants ; corbeille 30 jours)
            spams += runCatching {
                val r = mc.scan(3000, s) { _, _ -> }
                val surs = r.senders.filter { (it.newsletter || it.notif) && !it.important }.map { it.email }
                if (surs.isEmpty() && r.doublons.isEmpty()) 0
                else mc.trash(MailCriteria.Tous(listOf(MailCriteria.From(surs), MailCriteria.Uids(r.doublons))))
            }.getOrDefault(0)
        }
        val compteur = ctx.getSharedPreferences("compteur", Context.MODE_PRIVATE)
        compteur.edit().putLong("freed", compteur.getLong("freed", 0) + libere).apply()
        Historique.ajouter(ctx, libere)
        val photos = runCatching {
            val r = MediaScanner(ctx).scan(s) { _, _ -> }
            (r.duplicates + r.similar).sumOf { g -> g.items.count { it.key != g.keep } }
        }.getOrDefault(0)
        notify(ctx, 7, Tr.t("✨ Ménage du dimanche"),
            Tr.t("%1 libérés sur le téléphone", fmtBytes(libere)) +
                    (if (spams > 0) Tr.t(" · %1 à la corbeille", plural(spams, "mail")) else "") +
                    (if (photos > 0) Tr.t(". %1 en double ou en rafale à trier : touche ici.", plural(photos, "photo")) else "."))
    }

    class NightWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            val s = Settings.load(ctx)
            Tr.init(ctx); Tr.choix = Tr.CODES.getOrNull(s.langue - 1)
            val p = ctx.getSharedPreferences("nuit", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()

            // 1. Sauvegarde automatique
            if (s.nightBackup) {
                val backup = Backup(ctx)
                val tree = s.backupTree
                if (backup.isUsable(tree)) {
                    // seulement les bonnes photos : pas les doublons/rafales/ratees reperes a la derniere analyse,
                    // ni les captures d'ecran
                    val exclure = p.getStringSet("exclure", emptySet()) ?: emptySet()
                    val bonnes = MediaScanner(ctx).allMedia().filter {
                        it.key !in exclure && !it.path.contains("screenshot", true) && !it.name.startsWith("Screenshot", true)
                    }
                    val n = runCatching { backup.saveMedia(tree!!, bonnes) { _, _ -> } }.getOrDefault(-1)
                    p.edit().putLong("lastBackup", now).putInt("lastBackupCount", n).apply()
                    if (n > 0) notify(ctx, 1, Tr.t("💾 Sauvegarde de la nuit"), Tr.t("%1 copié(s) dans ton dossier de sauvegarde.", plural(n, Tr.t("nouveau fichier"), Tr.t("nouveaux fichiers"))))
                    if (n < 0) notify(ctx, 1, Tr.t("⚠️ Sauvegarde de la nuit"), Tr.t("La sauvegarde n'a pas pu se faire. Ouvre Clean Smart pour vérifier le dossier."))
                } else {
                    notify(ctx, 1, Tr.t("⚠️ Aucune sauvegarde cette nuit"), Tr.t("Le dossier de sauvegarde n'est pas accessible. Ouvre Clean Smart > Options pour le choisir."))
                }
            }

            // Menage automatique du dimanche (une fois par semaine)
            val cal0 = Calendar.getInstance()
            val semaine = cal0.get(Calendar.YEAR) * 100 + cal0.get(Calendar.WEEK_OF_YEAR)
            if (s.sundayClean && cal0.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY && p.getInt("dimanche", 0) != semaine) {
                p.edit().putInt("dimanche", semaine).apply()
                runCatching { menageDuDimanche(ctx, s) }
            }

            // Mails : regles « toujours jeter » et boite protegee (si une boite mail est connectee)
            Regles.init(ctx)
            val mc = MailCleaner(ctx)
            if (mc.account().ready) {
                if (Regles.jeter.isNotEmpty()) runCatching {
                    val n = mc.trash(MailCriteria.From(Regles.jeter.toList()))
                    if (n > 0) notify(ctx, 6, Tr.t("🧹 Mails triés cette nuit"),
                        Tr.t("%1 de tes expéditeurs « toujours jeter » mis à la corbeille (récupérables 30 jours).", plural(n, "mail")))
                }
                if (ctx.getSharedPreferences("mail_regles", Context.MODE_PRIVATE).getBoolean("protegerAuto", false))
                    runCatching { mc.proteger(Regles.emailsContacts(ctx)) { _, _ -> } }
            }

            // 2.3.6 : photos jetees par Clean Smart, effacees pour de bon dans 5 jours ou moins (au plus tous les 2 jours)
            runCatching {
                val b = SuiviCorbeille.bientot(ctx)
                if (b != null && now - p.getLong("lastBientot", 0) > 2 * 24 * 3600 * 1000L) {
                    p.edit().putLong("lastBientot", now).apply()
                    notify(ctx, 8, Tr.t("🗑️ Photos bientôt effacées pour de bon"),
                        Tr.t("%1 mises à la corbeille par Clean Smart seront effacées dans %2. Touche ici pour les remettre si tu veux les garder.",
                            plural(b.uris.size, "photo"), plural(b.jours.coerceAtLeast(1), Tr.t("jour"))))
                }
            }

            if (s.alerts) {
                // 2. Telephone presque plein (au plus tous les 3 jours)
                val free = freeBytes()
                if (free < LOW_SPACE && now - p.getLong("lastLowAlert", 0) > 3 * 24 * 3600 * 1000L) {
                    p.edit().putLong("lastLowAlert", now).apply()
                    notify(ctx, 2, Tr.t("📱 Téléphone presque plein"), Tr.t("Il ne reste que %1. Ouvre Clean Smart pour libérer de la place en un clic.", fmtBytes(free)))
                }
                // 2.3.14 : les caches des applis (Facebook, WhatsApp, Chrome…) pesent plus d'1 Go : une notification par mois au plus
                runCatching {
                    val jour = 24 * 3600 * 1000L
                    val caches = Caches(ctx)
                    if (caches.acces() && now - p.getLong("lastCacheCheck", 0) > 7 * jour && now - p.getLong("lastCacheAlert", 0) > 30 * jour) {
                        p.edit().putLong("lastCacheCheck", now).apply()
                        val total = caches.total()
                        if (total >= Caches.SEUIL_RAPPEL) {
                            p.edit().putLong("lastCacheAlert", now).apply()
                            // les applis qui ont le plus regonflé depuis notre dernier vidage (s'il y en a)
                            val gourmandes = caches.lister().filter { it.regonfle > 0 }.sortedByDescending { it.regonfle }.take(2)
                                .joinToString(" ") { Tr.t("%1 : +%2 en %3.", it.nom, fmtBytes(it.regonfle), plural(it.jours.coerceAtLeast(1), Tr.t("jour"))) }
                            notify(ctx, 9, Tr.t("🧊 Tes caches pèsent %1", fmtBytes(total)),
                                (if (gourmandes.isNotEmpty()) "$gourmandes " else "") +
                                Tr.t("Facebook, WhatsApp, Chrome… gardent des copies temporaires qui se recréent toutes seules. Ouvre Clean Smart > Téléphone > Vider les caches : je te guide, appli par appli."),
                                ouvrirCaches = true)
                        }
                    }
                }
                // 3. Rappel tous les 2 mois : une nouvelle copie Google / iCloud pour les nouvelles photos
                for (src in SourceExport.entries) {
                    val derniere = GoogleExport(ctx, src).derniereCopie
                    val cle = "rappelCopie_" + src.name
                    val deuxMois = 60L * 24 * 3600 * 1000
                    if (derniere > 0 && now - maxOf(derniere, p.getLong(cle, 0)) > deuxMois) {
                        p.edit().putLong(cle, now).apply()
                        if (src == SourceExport.GOOGLE)
                            notify(ctx, 4, Tr.t("📦 Ta nouvelle copie Google est peut-être prête"),
                                Tr.t("Tes photos des 2 derniers mois ne sont pas encore sur le disque. Demande une nouvelle copie sur Google Takeout, puis le mode automatique n'ajoutera que les nouvelles photos, sans doublon."))
                        else
                            notify(ctx, 5, Tr.t("🍏 Pense à une nouvelle copie iCloud"),
                                Tr.t("Tes photos des 2 derniers mois ne sont pas encore sur le disque. Demande une nouvelle copie à Apple : Clean Smart n'ajoutera que les nouvelles photos, sans doublon."))
                    }
                }
                // 4. Rapport du mois (le 1er)
                val cal = Calendar.getInstance()
                val month = cal.get(Calendar.YEAR) * 100 + cal.get(Calendar.MONTH)
                if (cal.get(Calendar.DAY_OF_MONTH) == 1 && p.getInt("lastReport", 0) != month) {
                    p.edit().putInt("lastReport", month).apply()
                    val since = now - 31L * 24 * 3600 * 1000
                    val newPhotos = runCatching { MediaScanner(ctx).allMedia().count { it.date > since } }.getOrDefault(0)
                    val freed = ctx.getSharedPreferences("compteur", Context.MODE_PRIVATE).getLong("freed", 0)
                    notify(ctx, 3, Tr.t("📅 Ton rapport du mois"),
                        Tr.t("%1 ce mois-ci. ", plural(newPhotos, Tr.t("photo ou vidéo prise"), Tr.t("photos ou vidéos prises"))) +
                                Tr.t("Espace libéré depuis le début : %1. Une petite analyse ?", fmtBytes(freed)))
                }
            }
            return Result.success()
        }
    }
}
