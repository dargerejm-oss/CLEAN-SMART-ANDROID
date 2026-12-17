package com.jmdargere.ticketsmart.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mise à jour depuis l'appli : on regarde sur GitHub la dernière version publiée (au plus toutes les 10 minutes),
 * on télécharge l'APK et on laisse l'installateur d'Android demander la confirmation. Aucune donnée personnelle n'est envoyée.
 */
object MiseAJour {
    private const val API = "https://api.github.com/repos/dargerejm-oss/CLEAN-SMART-ANDROID/releases?per_page=30"

    class Nouvelle(val nom: String, val code: Int, val lien: String)

    fun codeActuel(ctx: Context): Int =
        @Suppress("DEPRECATION") ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

    private fun lire(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "TicketSmart")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    /** La nouvelle version s'il y en a une, sinon null. */
    fun verifier(ctx: Context, forcer: Boolean = false): Nouvelle? {
        val p = ctx.getSharedPreferences("mise_a_jour", Context.MODE_PRIVATE)
        val actuel = codeActuel(ctx)
        val maintenant = System.currentTimeMillis()
        if (!forcer && maintenant - p.getLong("dernier", 0) < 10L * 60 * 1000) {
            val code = p.getInt("code", 0)
            val lien = p.getString("lien", "") ?: ""
            return if (code > actuel && lien.isNotEmpty()) Nouvelle(p.getString("nom", "") ?: "", code, lien) else null
        }
        return runCatching {
            val tab = JSONArray(lire(API))
            var meilleur: JSONObject? = null; var numero = -1
            for (i in 0 until tab.length()) {
                val r = tab.getJSONObject(i)
                val n = r.optString("tag_name").removePrefix("ticket-").toIntOrNull() ?: continue
                if (r.optString("tag_name").startsWith("ticket-") && n > numero) { numero = n; meilleur = r }
            }
            val r = meilleur ?: return@runCatching null
            val assets = r.getJSONArray("assets")
            var lienApk = ""; var lienVersion = ""
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                when (a.optString("name")) {
                    "TICKET_SMART.apk" -> lienApk = a.optString("browser_download_url")
                    "version.json" -> lienVersion = a.optString("browser_download_url")
                }
            }
            if (lienApk.isEmpty() || lienVersion.isEmpty()) return@runCatching null
            val js = JSONObject(lire(lienVersion))
            val code = js.optInt("versionCode"); val nom = js.optString("versionName")
            p.edit().putLong("dernier", maintenant).putInt("code", code).putString("nom", nom).putString("lien", lienApk).apply()
            if (code > actuel) Nouvelle(nom, code, lienApk) else null
        }.getOrNull()
    }

    fun telecharger(ctx: Context, lien: String, progress: (Int) -> Unit): File {
        val dossier = File(ctx.cacheDir, "maj").apply { mkdirs() }
        dossier.listFiles()?.forEach { it.delete() }
        val f = File(dossier, "TicketSmart.apk")
        val c = URL(lien).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.instanceFollowRedirects = true
        val total = c.contentLengthLong
        if (c.responseCode != 200) throw IllegalStateException("HTTP " + c.responseCode)
        c.inputStream.use { i ->
            f.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                var lu = 0L; var dernier = -1
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n); lu += n
                    val pct = if (total > 0) (100 * lu / total).toInt() else 50
                    if (pct != dernier) { dernier = pct; progress(pct) }
                }
            }
        }
        if (total > 0 && f.length() != total) throw IllegalStateException("incomplet")
        return f
    }

    fun installer(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { i -> s.openWrite("TicketSmart", 0, f.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val intent = Intent(ctx, Recepteur::class.java).setPackage(ctx.packageName)
            val pend = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(pend.intentSender)
        }
    }

    class Recepteur : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                @Suppress("DEPRECATION")
                val confirmer = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirmer.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(confirmer) }
            }
        }
    }
}
