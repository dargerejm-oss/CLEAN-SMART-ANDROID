package com.jmdargere.cleansmart.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts

data class ContactDup(val name: String, val number: String, val keep: Long, val remove: List<Long>)

/** Meme numero, noms un peu differents (« Marie » et « Marie Dupont ») : on peut les REUNIR en une seule fiche, sans rien perdre. */
data class ContactProche(val noms: List<String>, val number: String, val ids: List<Long>)

/** Une fiche que l'utilisateur peut choisir de supprimer (id Android + ce qu'on lui montre : numero ou nom). */
data class FicheContact(val id: Long, val texte: String)

data class ContactsResult(
    val total: Int,
    val groups: List<ContactDup>,
    val proches: List<ContactProche> = emptyList(),
    /** Fiches totalement vides : ni nom, ni numero, ni mail, rien. Les seules que Clean Smart propose de supprimer. */
    val vides: List<Long> = emptyList(),
    /** Numeros ou mails sans nom : l'utilisateur choisit ceux a supprimer (decoches par defaut). */
    val sansNom: List<FicheContact> = emptyList(),
    /** Fiches avec un nom mais ni numero ni mail : l'utilisateur choisit ceux a supprimer (coches par defaut). */
    val sansCoordonnees: List<FicheContact> = emptyList(),
) {
    val duplicates get() = groups.sumOf { it.remove.size }
    /** Y a-t-il quelque chose a proposer en plus des doublons exacts ? */
    val aVoir get() = proches.isNotEmpty() || vides.isNotEmpty() || sansNom.isNotEmpty() || sansCoordonnees.isNotEmpty()
}

/**
 * Contacts. Doublons = meme nom ET meme numero (9 derniers chiffres) : le premier est garde (supprime apres un .vcf).
 * 2.3.16 : en plus, fiches proches a REUNIR (rien n'est efface), fiches vides, numeros sans nom, noms sans numero.
 */
class ContactsCleaner(ctx: Context) {

    private val cr = ctx.contentResolver

    private fun chiffres(num: String): String {
        val d = num.filter { it.isDigit() }
        return if (d.length > 9) d.takeLast(9) else d
    }

    private fun ressembleAUnNumero(nom: String) = nom.isNotBlank() && nom.length >= 5 && nom.all { it.isDigit() || it in "+ -.()" }

    fun scan(): ContactsResult {
        // 1. Tous les contacts : id -> nom affiche
        val noms = LinkedHashMap<Long, String>()
        cr.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.DISPLAY_NAME_PRIMARY), null, null, Contacts._ID + " ASC")?.use { c ->
            while (c.moveToNext()) noms[c.getLong(0)] = (c.getString(1) ?: "").trim()
        }
        // 2. Les numeros
        val byKey = LinkedHashMap<String, LinkedHashSet<Long>>()
        val byNumber = LinkedHashMap<String, LinkedHashSet<Long>>()
        val info = LinkedHashMap<Long, Pair<String, String>>()
        val avecNumero = HashSet<Long>()
        cr.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER),
            null, null, Phone.CONTACT_ID + " ASC")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = (c.getString(1) ?: "").trim()
                val num = c.getString(2) ?: ""
                val digits = chiffres(num)
                info.putIfAbsent(id, name to num)
                if (digits.isEmpty()) continue
                avecNumero += id
                byKey.getOrPut(name.lowercase() + "|" + digits) { LinkedHashSet() } += id
                byNumber.getOrPut(digits) { LinkedHashSet() } += id
            }
        }
        val seen = HashSet<Long>()
        val groups = byKey.values.filter { it.size > 1 }.mapNotNull { ids ->
            val list = ids.toList()
            if (list[0] in seen) return@mapNotNull null
            seen += list
            val (name, num) = info.getValue(list[0])
            ContactDup(name, num, list[0], list.drop(1))
        }
        val aSupprimer = groups.flatMap { it.remove }.toHashSet()

        // 3. Fiches proches : meme numero, noms differents (hors celles deja prises comme doublons exacts)
        val proches = byNumber.entries.mapNotNull { (digits, ids) ->
            val restants = ids.filter { it !in aSupprimer }
            if (restants.size < 2) return@mapNotNull null
            val differents = restants.map { noms[it].orEmpty().lowercase() }.distinct()
            if (differents.size < 2) return@mapNotNull null
            ContactProche(restants.map { noms[it].orEmpty().ifEmpty { digits } }.distinct(), info[restants[0]]?.second ?: digits, restants)
        }

        // 4. Mails et autres donnees : pour reconnaitre les fiches vides
        val avecMail = HashSet<Long>()
        cr.query(Email.CONTENT_URI, arrayOf(Email.CONTACT_ID), null, null, null)?.use { c ->
            while (c.moveToNext()) avecMail += c.getLong(0)
        }
        val avecDonnees = HashSet<Long>()
        cr.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE), null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getString(1) != StructuredName.CONTENT_ITEM_TYPE) avecDonnees += c.getLong(0)
        }
        val vides = noms.filter { (id, nom) -> nom.isBlank() && id !in avecDonnees && id !in avecNumero && id !in avecMail }.keys.toList()
        val sansNom = noms.filter { (id, nom) -> (id in avecNumero || id in avecMail) && (nom.isBlank() || ressembleAUnNumero(nom)) }
            .map { (id, nom) -> FicheContact(id, nom.ifBlank { info[id]?.second ?: "" }) }.filter { it.texte.isNotBlank() }
        val sansCoordonnees = noms.filter { (id, nom) -> nom.isNotBlank() && !ressembleAUnNumero(nom) && id !in avecNumero && id !in avecMail && id !in vides }
            .map { FicheContact(it.key, it.value) }

        return ContactsResult(noms.size.coerceAtLeast(info.size), groups, proches, vides, sansNom, sansCoordonnees)
    }

    /** Cles "lookup" pour exporter ces contacts en .vcf avant suppression. */
    fun lookupKeys(ids: List<Long>): List<String> {
        if (ids.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        ids.chunked(200).forEach { part ->
            cr.query(Contacts.CONTENT_URI, arrayOf(Contacts.LOOKUP_KEY),
                Contacts._ID + " IN (" + part.joinToString(",") + ")", null, null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let { out += it }
            }
        }
        return out
    }

    /** 2.3.22 : suppression par l'adresse de chaque fiche (Contacts/ID) ; la suppression par « _id=? » sur Contacts.CONTENT_URI peut ne rien supprimer sans erreur. Retourne le nombre de fiches vraiment supprimees. */
    fun delete(ids: List<Long>): Int =
        ids.sumOf { runCatching { cr.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, it), null, null) }.getOrDefault(0) }

    /**
     * REUNIR des fiches proches : Android les affiche comme UN seul contact et garde tout (noms, numeros, mails, photos).
     * Rien n'est efface ; « Separer » dans l'appli Contacts d'Android remet les fiches comme avant. Retourne le nombre de regroupements faits.
     */
    fun reunir(groupes: List<ContactProche>): Int {
        var faits = 0
        groupes.forEach { g ->
            val bruts = ArrayList<Long>()
            g.ids.chunked(200).forEach { part ->
                cr.query(ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts._ID),
                    ContactsContract.RawContacts.CONTACT_ID + " IN (" + part.joinToString(",") + ")", null, null)?.use { c ->
                    while (c.moveToNext()) bruts += c.getLong(0)
                }
            }
            if (bruts.size < 2) return@forEach
            val ok = bruts.drop(1).count { autre ->
                val v = ContentValues().apply {
                    put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                    put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, bruts[0])
                    put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, autre)
                }
                runCatching { cr.update(ContactsContract.AggregationExceptions.CONTENT_URI, v, null, null) }.getOrDefault(0) > 0
            }
            if (ok > 0) faits++
        }
        return faits
    }
}
