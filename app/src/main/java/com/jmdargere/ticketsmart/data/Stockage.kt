package com.jmdargere.ticketsmart.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Réglages (clé Gemini, modèle) et historique des courses, gardés sur le téléphone seulement. */
class Reglages(ctx: Context) {
    private val p = ctx.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    var cle: String
        get() = p.getString("cle", "") ?: ""
        set(v) { p.edit().putString("cle", v.trim()).apply() }
    var modele: String
        get() = (p.getString("modele", "") ?: "").ifBlank { Gemini.MODELE_DEFAUT }
        set(v) { p.edit().putString("modele", v.trim()).apply() }
    /** Monnaie du magasin pour le total qui s'additionne (THB ou EUR). */
    var devise: String
        get() = p.getString("devise", "THB") ?: "THB"
        set(v) { p.edit().putString("devise", v).apply() }
    var langue: String
        get() = p.getString("langue", "") ?: ""
        set(v) { p.edit().putString("langue", v).apply() }
}

object Stockage {
    private fun dossier(ctx: Context) = File(ctx.filesDir, "courses").apply { mkdirs() }

    fun charger(ctx: Context): List<Course> =
        (dossier(ctx).listFiles() ?: emptyArray()).mapNotNull { f ->
            try { lire(JSONObject(f.readText())) } catch (e: Exception) { null }
        }.sortedByDescending { it.date }

    fun sauver(ctx: Context, c: Course) { File(dossier(ctx), "${c.id}.json").writeText(ecrire(c).toString()) }

    fun supprimer(ctx: Context, id: String) {
        File(dossier(ctx), "$id.json").delete()
        File(ctx.filesDir, "photos").listFiles { f -> f.name.startsWith(id) }?.forEach { it.delete() }
    }

    private fun ecrire(c: Course): JSONObject {
        val o = JSONObject().put("id", c.id).put("date", c.date).put("nbPhotosTicket", c.nbPhotosTicket)
        val e = JSONArray()
        for (x in c.etiquettes) e.put(JSONObject().put("id", x.id).put("nom", x.nom).put("nomFr", x.nomFr).put("prix", x.prix).put("unite", x.unite)
            .put("photo", x.photo).put("lot", x.lot).put("condition", x.condition).put("qte", x.qte).put("code", x.code)
            .put("boite", x.boite?.let { b -> JSONArray().also { a -> b.forEach { v -> a.put(v) } } } ?: JSONObject.NULL))
        o.put("etiquettes", e)
        val p = JSONObject(); for ((k, v) in c.paires) p.put(k, v)
        o.put("paires", p)
        c.ticket?.let { t ->
            val l = JSONArray()
            for (x in t.lignes) l.put(JSONObject().put("id", x.id).put("nom", x.nom).put("nomFr", x.nomFr).put("quantite", x.quantite)
                .put("prixUnitaire", x.prixUnitaire ?: JSONObject.NULL).put("total", x.total).put("remise", x.remise).put("code", x.code))
            o.put("ticket", JSONObject().put("magasin", t.magasin).put("date", t.date).put("devise", t.devise)
                .put("total", t.total ?: JSONObject.NULL).put("remisesGlobales", t.remisesGlobales).put("lignes", l)
                .put("autres", JSONArray().also { a -> t.autres.forEach { x -> a.put(JSONObject().put("texte", x.texte).put("fr", x.fr)) } }))
        }
        return o
    }

    private fun JSONObject.dbl(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null

    private fun lire(o: JSONObject): Course {
        val et = o.getJSONArray("etiquettes").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { Etiquette(it.getString("id"), it.getString("nom"), it.optString("nomFr"), it.getDouble("prix"), it.optString("unite", "piece"),
            it.optString("photo"), it.optJSONArray("boite")?.let { b -> if (b.length() == 4) (0 until 4).map { k -> b.optInt(k) } else null }, it.optDouble("lot", 1.0).let { v -> if (v < 1.0) 1.0 else v }, it.optString("condition"), it.optDouble("qte", 1.0), it.optString("code")) } } }
        val pa = o.optJSONObject("paires")?.let { p -> p.keys().asSequence().associateWith { p.getString(it) } } ?: emptyMap()
        val t = o.optJSONObject("ticket")?.let { t ->
            val l = t.getJSONArray("lignes").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let {
                LigneTicket(it.getString("id"), it.getString("nom"), it.optString("nomFr"), it.getDouble("quantite"), it.dbl("prixUnitaire"), it.getDouble("total"), it.optDouble("remise", 0.0), it.optString("code")) } } }
            Ticket(t.optString("magasin"), t.optString("date"), t.optString("devise", "THB"), t.dbl("total"), t.optDouble("remisesGlobales", 0.0), l,
                t.optJSONArray("autres")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { x -> TexteTicket(x.optString("texte"), x.optString("fr")) } } } ?: emptyList())
        }
        return Course(o.getString("id"), o.getLong("date"), et, t, pa, o.optInt("nbPhotosTicket"))
    }
}
