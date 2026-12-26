package com.jmdargere.ticketsmart.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

open class GeminiErreur(message: String) : Exception(message)

/** Gemini n'a pas répondu à temps (la connexion elle-même marche). */
class GeminiLent(message: String) : GeminiErreur(message)

/** Lecture des photos par Gemini (gratuit avec une clé Google AI Studio). Tout le calcul des prix reste dans l'appli. */
object Gemini {
    const val MODELE_DEFAUT = "gemini-flash-latest"

    private const val CONSIGNE_ETIQUETTE = """Tu lis la photo d'une ou plusieurs étiquettes de prix de rayon de supermarché (Thaïlande ou France).
Réponds UNIQUEMENT par un JSON de la forme :
{"articles":[{"nom":"nom de l'article tel qu'écrit","nom_fr":"nom court en français (traduit ou translittéré si thaï)","prix":12.5,"unite":"piece","lot":1,"condition":"","code":"","boite":[ymin,xmin,ymax,xmax]}]}
Règles : une entrée par étiquette lisible. "prix" = le prix que le client doit payer (le prix promotionnel s'il y en a un), nombre avec un point décimal, sans monnaie. "unite" vaut "piece", "kg", "100g", "litre" ou "autre" (prix au kilo, au litre…). "lot" = nombre d'articles auxquels ce prix s'applique : pour « 2 pour 100 บาท » ou « 2 for 100 », lot vaut 2 et prix vaut 100 ; sinon 1. "condition" = texte court de la promotion s'il y en a une (« 2 pour 100 », « -20 % »), sinon une chaîne vide. "code" = les chiffres du code-barres imprimé sur l'étiquette s'ils sont lisibles, sinon une chaîne vide. "boite" = le cadre de cette étiquette sur la photo, [ymin, xmin, ymax, xmax] en millièmes de la hauteur et de la largeur (0 à 1000). Si un prix ou un nom est illisible, ignore cette étiquette : ne devine jamais un chiffre."""

    private const val CONSIGNE_TICKET = """Tu lis un ticket de caisse (Thaïlande ou France), éventuellement en plusieurs photos qui se suivent.
Réponds UNIQUEMENT par un JSON de la forme :
{"magasin":"nom du magasin","date":"AAAA-MM-JJ ou vide","devise":"THB ou EUR","total":123.5,
 "lignes":[{"nom":"libellé tel qu'imprimé","nom_fr":"nom court en français (traduit ou translittéré si thaï)","quantite":1,"prix_unitaire":12.5,"total_ligne":12.5,"remise":0,"code":""}],
 "remises_globales":0,
 "autres":[{"texte":"autre texte du ticket tel qu'imprimé","fr":"sa traduction en français"}]}
Règles : une ligne par article acheté. "nom_fr" est en français compréhensible, abréviations développées, jamais de lettres thaïes ; garde la marque et le poids ou le volume. "quantite" = nombre d'articles (ou poids si vendu au poids). "prix_unitaire" = prix pour une pièce ou par kilo si le ticket l'indique, sinon null. "total_ligne" = montant de la ligne avant remise. "code" = le code article imprimé sur la ligne (souvent 8 à 13 chiffres) s'il y en a un, sinon une chaîne vide. Une ligne de remise ou de promotion se rattache à l'article concerné dans "remise" (nombre positif) ; une remise sur tout le ticket va dans "remises_globales". N'inclus PAS la TVA, les sous-totaux, l'argent donné, la monnaie rendue, les points de fidélité. "total" = montant final à payer. "autres" = les autres textes utiles du ticket, dans l'ordre et 15 au maximum (promotions, sous-total, TVA, mode de paiement, monnaie rendue, points gagnés, conditions d'échange, messages), chacun avec sa traduction ; n'y mets JAMAIS de nom de personne, de téléphone, de numéro de carte ou de membre. Nombres avec un point décimal, sans monnaie. Ne devine jamais un chiffre illisible."""

    private const val CONSIGNE_APPARIER = """Voici des étiquettes de prix photographiées en rayon et les lignes du ticket de caisse du même passage en caisse.
Associe chaque ligne du ticket à l'étiquette du même article (les noms peuvent être écrits différemment : abréviations, thaï/anglais/français, marque seule).
Réponds UNIQUEMENT par un JSON : {"paires":[{"ligne":"id de la ligne","etiquette":"id de l'étiquette"}]}
Règles : n'associe que si tu es raisonnablement sûr qu'il s'agit du même article ; chaque ligne et chaque étiquette au plus une fois ; ne compare pas les prix pour décider (un prix différent est justement ce qu'on cherche)."""

    private const val CONSIGNE_TRADUIRE = """Voici des libellés d'articles imprimés en thaï sur un ticket de caisse de supermarché, souvent abrégés.
Traduis chacun en français simple et court, abréviations développées ; garde la marque et le poids ou le volume. Jamais de lettres thaïes dans la réponse.
Réponds UNIQUEMENT par un JSON : {"noms":[{"id":"id reçu","fr":"nom en français"}]}"""

    private suspend fun appeler(cle: String, modele: String, consigne: String, images: List<ByteArray>, donnees: String? = null, rapide: Boolean = false): JSONObject =
        withContext(Dispatchers.IO) {
            if (cle.isBlank()) throw GeminiErreur("Il manque ta clé Gemini : ouvre les réglages (⚙) pour la coller.")
            val parts = JSONArray()
            parts.put(JSONObject().put("text", consigne))
            if (donnees != null) parts.put(JSONObject().put("text", donnees))
            for (img in images) {
                parts.put(JSONObject().put("inline_data", JSONObject()
                    .put("mime_type", "image/jpeg")
                    .put("data", Base64.encodeToString(img, Base64.NO_WRAP))))
            }
            val corps = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0))
                .toString()
            var essai = 0
            while (true) {
                essai++
                val cx = URL("https://generativelanguage.googleapis.com/v1beta/models/$modele:generateContent").openConnection() as HttpURLConnection
                try {
                    cx.requestMethod = "POST"
                    cx.connectTimeout = if (rapide) 10000 else 20000
                    cx.readTimeout = if (rapide) 35000 else 90000
                    cx.doOutput = true
                    cx.setRequestProperty("Content-Type", "application/json")
                    cx.setRequestProperty("x-goog-api-key", cle.trim())
                    cx.outputStream.use { it.write(corps.toByteArray()) }
                    val code = cx.responseCode
                    if (code in 200..299) {
                        val rep = cx.inputStream.bufferedReader().readText()
                        val texte = JSONObject(rep).getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                        return@withContext JSONObject(nettoyer(texte))
                    }
                    val err = cx.errorStream?.bufferedReader()?.readText().orEmpty()
                    if (!rapide && (code == 429 || code == 503) && essai < 3) {
                        delay(3000L * essai)
                        continue
                    }
                    throw GeminiErreur(when (code) {
                        400 -> if (err.contains("API key", true) || err.contains("API_KEY", true)) "Ta clé Gemini n'est pas valable : vérifie-la dans les réglages (⚙)." else "Gemini n'a pas compris la demande (photo trop lourde ?). Réessaie."
                        401, 403 -> "Ta clé Gemini est refusée : vérifie-la dans les réglages (⚙)."
                        404 -> "Le modèle « $modele » n'existe plus. Dans les réglages (⚙), remets le modèle par défaut."
                        429 -> "Tu as atteint la limite gratuite de Gemini pour le moment. Attends une minute, ou demain si c'est la limite du jour."
                        else -> "Gemini ne répond pas (erreur $code). Réessaie dans un instant."
                    })
                } catch (e: GeminiErreur) {
                    throw e
                } catch (e: java.net.SocketTimeoutException) {
                    throw GeminiLent("Gemini met trop de temps à répondre. Vérifie ta connexion Internet, puis réessaie dans un instant.")
                } catch (e: java.io.IOException) {
                    throw GeminiErreur("Pas de connexion à Internet : je ne peux pas lire la photo.")
                } catch (e: org.json.JSONException) {
                    throw GeminiErreur("Je n'ai pas réussi à lire la réponse de Gemini. Réessaie avec une photo plus nette.")
                } finally {
                    cx.disconnect()
                }
            }
            @Suppress("UNREACHABLE_CODE")
            throw GeminiErreur("inattendu")
        }

    private fun nettoyer(t: String): String {
        var s = t.trim()
        if (s.startsWith("```")) s = s.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return s
    }

    private fun JSONObject.nombre(cle: String): Double? {
        if (!has(cle) || isNull(cle)) return null
        val v = get(cle)
        return when (v) {
            is Number -> v.toDouble()
            is String -> Format.nombre(v)
            else -> null
        }
    }

    /** Test en 2 temps, avec un message précis : 1) la clé et la connexion (simple lecture de la liste des modèles), 2) une vraie petite demande. */
    suspend fun tester(cle: String, modele: String): String /* le modèle qui répond */ = withContext(Dispatchers.IO) {
        if (cle.isBlank()) throw GeminiErreur("Il manque ta clé Gemini : colle-la d'abord.")
        // 1) connexion + clé
        val cx = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1").openConnection() as HttpURLConnection
        val debut = System.currentTimeMillis()
        try {
            cx.connectTimeout = 12000
            cx.readTimeout = 12000
            cx.setRequestProperty("x-goog-api-key", cle.trim())
            val code = cx.responseCode
            if (code !in 200..299) {
                val err = cx.errorStream?.bufferedReader()?.readText().orEmpty()
                throw GeminiErreur(when (code) {
                    400 -> "Google dit que la clé n'est pas valable (erreur 400). Recopie-la en entier, sans espace."
                    401 -> "Google refuse cette clé (erreur 401)."
                    403 -> "Google refuse cette clé pour Gemini (erreur 403). Crée-en une nouvelle dans « un nouveau projet » sur aistudio.google.com/apikey."
                    else -> "Google répond par l'erreur $code. " + err.take(120)
                })
            }
        } catch (e: GeminiErreur) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            throw GeminiErreur("Ce téléphone ne trouve pas l'adresse de Google (DNS). Vérifie le Wi-Fi, un VPN ou le « DNS privé ».")
        } catch (e: java.net.SocketTimeoutException) {
            val t = (System.currentTimeMillis() - debut) / 1000
            throw GeminiErreur("Pas de réponse de Google après $t s. L'appli est peut-être bloquée par le réseau (Xiaomi : Paramètres › Applications › Ticket Smart › Restriction des données). Détail : " + (e.message ?: "délai dépassé"))
        } catch (e: java.io.IOException) {
            throw GeminiErreur("Connexion à Google impossible : " + (e.javaClass.simpleName) + " " + (e.message ?: ""))
        } finally {
            cx.disconnect()
        }
        // 2) une vraie demande ; si le modèle est lent, on essaie des modèles plus légers
        val essais = listOf(modele, "gemini-flash-lite-latest", "gemini-2.5-flash-lite").distinct()
        for (m in essais) {
            try {
                appeler(cle, m, "Réponds par le JSON {\"ok\":true}.", emptyList(), rapide = true)
                return@withContext m
            } catch (e: GeminiLent) {
                continue
            }
        }
        throw GeminiErreur("Ta clé est bonne et la connexion à Google marche, mais Gemini ne répond pas à temps depuis ce téléphone. Réessaie dans quelques minutes, ou avec un autre Wi-Fi.")
    }

    suspend fun lireEtiquettes(cle: String, modele: String, photo: ByteArray): List<Etiquette> {
        val r = appeler(cle, modele, CONSIGNE_ETIQUETTE, listOf(photo))
        val tab = r.optJSONArray("articles") ?: return emptyList()
        val res = mutableListOf<Etiquette>()
        for (i in 0 until tab.length()) {
            val o = tab.optJSONObject(i) ?: continue
            val prix = o.nombre("prix") ?: continue
            val nom = o.optString("nom").ifBlank { o.optString("nom_fr") }
            if (nom.isBlank() || prix <= 0) continue
            val boite = o.optJSONArray("boite")?.let { b -> if (b.length() == 4) (0 until 4).map { k -> b.optDouble(k, -1.0).toInt().coerceIn(0, 1000) } else null }
            val lot = (o.nombre("lot") ?: 1.0).let { if (it < 1.0) 1.0 else it }
            res += Etiquette(UUID.randomUUID().toString(), nom, o.optString("nom_fr"), prix, o.optString("unite", "piece").ifBlank { "piece" },
                boite = boite, lot = lot, condition = o.optString("condition").trim(), code = o.optString("code").filter { it.isDigit() })
        }
        return res
    }

    suspend fun lireTicket(cle: String, modele: String, photos: List<ByteArray>): Ticket {
        val r = appeler(cle, modele, CONSIGNE_TICKET, photos)
        val tab = r.optJSONArray("lignes") ?: JSONArray()
        val lignes = mutableListOf<LigneTicket>()
        for (i in 0 until tab.length()) {
            val o = tab.optJSONObject(i) ?: continue
            val total = o.nombre("total_ligne") ?: continue
            val nom = o.optString("nom").ifBlank { o.optString("nom_fr") }
            lignes += LigneTicket(
                UUID.randomUUID().toString(), nom, o.optString("nom_fr"),
                (o.nombre("quantite") ?: 1.0).let { if (it <= 0) 1.0 else it },
                o.nombre("prix_unitaire"), total, kotlin.math.abs(o.nombre("remise") ?: 0.0), o.optString("code").filter { it.isDigit() },
            )
        }
        if (lignes.isEmpty()) throw GeminiErreur("Je n'ai trouvé aucun article sur ce ticket. Reprends la photo bien à plat, avec de la lumière, tout le ticket visible.")
        return Ticket(
            r.optString("magasin"), r.optString("date"), r.optString("devise").ifBlank { "THB" },
            r.nombre("total"), kotlin.math.abs(r.nombre("remises_globales") ?: 0.0), lignes, lireAutres(r.optJSONArray("autres")),
        )
    }

    private fun lireAutres(tab: JSONArray?): List<TexteTicket> {
        if (tab == null) return emptyList()
        return (0 until tab.length()).mapNotNull { i ->
            val o = tab.optJSONObject(i) ?: return@mapNotNull null
            val x = TexteTicket(o.optString("texte").trim(), o.optString("fr").trim())
            if (x.fr.isBlank()) null else x
        }.take(20)
    }

    /** Traduit les articles d'un ticket déjà lu (sans photo). Rend : id de la ligne -> nom français. */
    suspend fun traduire(cle: String, modele: String, lignes: List<LigneTicket>): Map<String, String> {
        if (lignes.isEmpty()) return emptyMap()
        // de petits numéros plutôt que les longs identifiants, pour que la réponse soit sûre
        val a = JSONArray(); lignes.forEachIndexed { i, l -> a.put(JSONObject().put("id", "$i").put("nom", l.nom)) }
        val tab = appeler(cle, modele, CONSIGNE_TRADUIRE, emptyList(), a.toString()).optJSONArray("noms") ?: return emptyMap()
        val res = LinkedHashMap<String, String>()
        for (i in 0 until tab.length()) {
            val o = tab.optJSONObject(i) ?: continue
            val l = lignes.getOrNull(o.optString("id").toIntOrNull() ?: continue) ?: continue
            val fr = o.optString("fr").trim()
            if (fr.isNotBlank() && !fr.enThai()) res[l.id] = fr
        }
        return res
    }

    /** ligne du ticket -> étiquette. Si Gemini est injoignable, on se rabat sur la ressemblance des noms et des prix. */
    suspend fun apparier(cle: String, modele: String, etiquettes: List<Etiquette>, ticket: Ticket): Map<String, String> {
        if (etiquettes.isEmpty()) return emptyMap()
        val parCode = Rapprocher.apparierParCode(etiquettes, ticket)
        val restesE = etiquettes.filter { it.id !in parCode.values }
        val restesL = ticket.lignes.filter { it.id !in parCode.keys }
        if (restesE.isEmpty() || restesL.isEmpty()) return parCode
        return parCode + apparierNoms(cle, modele, restesE, ticket.copy(lignes = restesL))
    }

    private suspend fun apparierNoms(cle: String, modele: String, etiquettes: List<Etiquette>, ticket: Ticket): Map<String, String> {
        return try {
            val e = JSONArray(); for (x in etiquettes) e.put(JSONObject().put("id", x.id).put("nom", x.nom).put("nom_fr", x.nomFr).put("prix", x.prix))
            val l = JSONArray(); for (x in ticket.lignes) l.put(JSONObject().put("id", x.id).put("nom", x.nom).put("nom_fr", x.nomFr).put("quantite", x.quantite).put("total", x.total))
            val donnees = JSONObject().put("etiquettes", e).put("lignes_ticket", l).toString()
            val r = appeler(cle, modele, CONSIGNE_APPARIER, emptyList(), donnees)
            val tab = r.optJSONArray("paires") ?: JSONArray()
            val idsE = etiquettes.map { it.id }.toSet(); val idsL = ticket.lignes.map { it.id }.toSet()
            val res = LinkedHashMap<String, String>(); val prises = mutableSetOf<String>()
            for (i in 0 until tab.length()) {
                val o = tab.optJSONObject(i) ?: continue
                val li = o.optString("ligne"); val et = o.optString("etiquette")
                if (li in idsL && et in idsE && li !in res && et !in prises) { res[li] = et; prises += et }
            }
            res
        } catch (e: GeminiErreur) {
            Rapprocher.apparierLocal(etiquettes, ticket)
        }
    }
}
