package com.jmdargere.ticketsmart.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Langue de l'interface : "fr", "th" ou "en". Les textes sont écrits en français dans le code et traduits à l'affichage. */
object Tr {
    var langue by mutableStateOf("fr")

    private val th = mapOf(
        "Mon ticket en français" to "ใบเสร็จของฉันเป็นภาษาฝรั่งเศส",
        "Traduire" to "แปล",
        "Nom en français" to "ชื่อภาษาฝรั่งเศส",
        "Remise sur le ticket" to "ส่วนลดทั้งใบเสร็จ",
        "Total payé" to "ยอดที่จ่าย",
        "Le reste du ticket" to "ส่วนอื่นของใบเสร็จ",
        "Partager la traduction" to "แชร์คำแปล",
        "Pour traduire aussi les promotions et les messages du bas, refais la photo de ce ticket." to "ถ้าต้องการแปลโปรโมชั่นและข้อความด้านล่างด้วย ให้ถ่ายรูปใบเสร็จนี้ใหม่",
        "Traduction automatique : les noms sont souvent abrégés sur les tickets, une erreur est possible. Les prix sont ceux du ticket." to "แปลอัตโนมัติ ชื่อในใบเสร็จมักเป็นตัวย่อ อาจมีข้อผิดพลาด ราคาเป็นราคาตามใบเสร็จ",
        "Annuler" to "ยกเลิก", "Article affiché" to "สินค้าที่แสดงราคา", "Article" to "สินค้า", "Attention" to "ระวัง",
        "Aucun article trop cher : rien à réclamer." to "ไม่มีสินค้าที่แพงเกินป้าย ไม่ต้องขอคืนเงิน",
        "Aucune" to "ไม่มี", "Chaque prix payé est gardé : tu vois quel magasin est le moins cher et si un prix monte ou baisse." to "เก็บทุกราคาที่จ่ายไว้ ดูได้ว่าร้านไหนถูกที่สุดและราคาขึ้นหรือลง",
        "Chercher un article" to "ค้นหาสินค้า", "Code-barres (facultatif)" to "บาร์โค้ด (ไม่บังคับ)", "Comment avoir ta clé (gratuite)" to "วิธีรับคีย์ (ฟรี)",
        "Course" to "การซื้อของ", "Effacer cette course ?" to "ลบการซื้อของครั้งนี้?", "Effacer" to "ลบ",
        "Elle disparaît de l'appli (tes photos du téléphone ne sont pas touchées)." to "จะหายไปจากแอป (รูปในโทรศัพท์ไม่ถูกลบ)",
        "En magasin, photographie l'étiquette de prix de chaque article que tu mets dans ton panier. Plusieurs étiquettes sur une photo, c'est possible." to "ในร้าน ให้ถ่ายป้ายราคาของสินค้าทุกชิ้นที่ใส่ตะกร้า ถ่ายหลายป้ายในรูปเดียวได้",
        "Enregistrer" to "บันทึก", "Garder" to "เก็บไว้", "Historique des prix" to "ประวัติราคา",
        "Il me faut ta clé Gemini gratuite pour lire les photos. Ça prend 2 minutes, je te guide." to "ต้องใช้คีย์ Gemini ฟรีเพื่ออ่านรูป ใช้เวลา 2 นาที ฉันจะพาทำทีละขั้น",
        "Je compare ce que le magasin affiche avec ce qu'il t'a fait payer." to "ฉันเทียบราคาที่ร้านแสดงกับราคาที่คุณจ่ายจริง",
        "Le ticket" to "ใบเสร็จ", "Les prix du ticket ne correspondent pas aux prix affichés" to "ราคาในใบเสร็จไม่ตรงกับราคาบนป้าย",
        "Les étiquettes" to "ป้ายราคา", "Ligne du ticket" to "รายการในใบเสร็จ", "Ma clé Gemini" to "คีย์ Gemini ของฉัน", "Ma clé" to "คีย์ของฉัน",
        "Merci de rembourser la différence." to "กรุณาคืนเงินส่วนต่าง", "Mes dernières courses" to "การซื้อของล่าสุด", "Mode caisse" to "โหมดแคชเชียร์",
        "Modèle Gemini" to "โมเดล Gemini", "Moins cher que l'affichage" to "ถูกกว่าราคาป้าย", "Montant de la ligne" to "ยอดของรายการ",
        "Nom" to "ชื่อ", "Partager la preuve" to "แชร์หลักฐาน", "Partager" to "แชร์", "Pas encore vérifiée" to "ยังไม่ได้ตรวจ",
        "Photo de l'étiquette" to "รูปป้ายราคา", "Photographie au moins une étiquette pour continuer." to "ถ่ายป้ายราคาอย่างน้อยหนึ่งป้ายเพื่อไปต่อ",
        "Photographiés mais absents du ticket" to "ถ่ายรูปแล้วแต่ไม่มีในใบเสร็จ", "Pour commencer" to "เริ่มต้น",
        "Pour la prochaine fois : photographie aussi ces articles en rayon pour que je puisse les vérifier." to "ครั้งหน้า ถ่ายป้ายสินค้าเหล่านี้ที่ชั้นวางด้วย เพื่อให้ฉันตรวจได้",
        "Prix affiché" to "ราคาบนป้าย", "Prix affichés" to "ราคาบนป้าย", "Prix justes" to "ราคาถูกต้อง", "Promo à vérifier" to "โปรโมชั่นที่ต้องตรวจ",
        "Quantité dans le panier" to "จำนวนในตะกร้า", "Quantité" to "จำนวน", "Recommencer les photos du ticket" to "ถ่ายรูปใบเสร็จใหม่",
        "Remise" to "ส่วนลด", "Retirer" to "เอาออก", "Rien pour l'instant : vérifie un ticket et ses prix arriveront ici." to "ยังไม่มีอะไร ตรวจใบเสร็จแล้วราคาจะมาอยู่ที่นี่",
        "Résultat" to "ผลลัพธ์", "Sans étiquette photographiée" to "ไม่มีรูปป้ายราคา",
        "Ta clé reste sur ce téléphone. Les photos sont envoyées à Gemini seulement pendant la lecture." to "คีย์อยู่ในโทรศัพท์นี้เท่านั้น รูปจะถูกส่งไป Gemini เฉพาะตอนอ่าน",
        "Ticket de caisse" to "ใบเสร็จรับเงิน", "Tous les prix sont conformes à l'affichage.\n\n" to "ทุกราคาตรงกับป้ายราคา\n\n",
        "À la caisse, pose le ticket bien à plat, avec de la lumière, et photographie-le en entier. S'il est long, fais plusieurs photos dans l'ordre, de haut en bas." to "ที่แคชเชียร์ วางใบเสร็จให้เรียบ มีแสงพอ แล้วถ่ายให้เห็นทั้งใบ ถ้ายาวให้ถ่ายหลายรูปเรียงจากบนลงล่าง",
        "À réclamer" to "ต้องขอคืน", "Étape suivante : le ticket  ›" to "ขั้นต่อไป: ใบเสร็จ  ›", "Étiquette correspondante" to "ป้ายราคาที่ตรงกัน",
        "Réglages avancés" to "ตั้งค่าขั้นสูง", "Le total ne tombe pas juste" to "ยอดรวมไม่ตรง", "Enregistrer et tester" to "บันทึกและทดสอบ",
        "Ta clé fonctionne." to "คีย์ใช้งานได้", "Tous les prix sont justes" to "ทุกราคาถูกต้อง", "Ajouter un article à la main" to "เพิ่มสินค้าด้วยตัวเอง",
        "Mettre à jour" to "อัปเดต", "Ouvrir la page des clés" to "เปิดหน้าคีย์", "Historique des prix" to "ประวัติราคา", "Coller ma clé" to "วางคีย์",
        "Partager ce résultat" to "แชร์ผลนี้", "Partager en image (LINE, mail…)" to "แชร์เป็นรูป (LINE, อีเมล…)", "Photographier" to "ถ่ายรูป",
        "Refaire la photo du ticket" to "ถ่ายใบเสร็จใหม่", "Scanner le code-barres" to "สแกนบาร์โค้ด", "Vérifier mes prix" to "ตรวจราคาของฉัน",
        "Mettre ma clé" to "ใส่คีย์ของฉัน", "Choisir dans la galerie" to "เลือกจากแกลเลอรี", "Nouvelle course" to "เริ่มซื้อของใหม่",
        "Mode caisse : à montrer à la caissière" to "โหมดแคชเชียร์: แสดงให้แคชเชียร์ดู", "Prix justes" to "ราคาถูกต้อง",
        "Ma liste de courses" to "รายการซื้อของ", "Mon résumé du mois" to "สรุปประจำเดือน", "Prix en hausse" to "ราคาที่สูงขึ้น",
        "Exporter en tableau (Excel)" to "ส่งออกเป็นตาราง (Excel)", "Retirer" to "เอาออก", "Enlever les articles cochés" to "เอารายการที่ติ๊กแล้วออก",
        "Ta liste est vide. Ajoute ce que tu veux acheter, puis coche en magasin." to "รายการว่างอยู่ เพิ่มสิ่งที่อยากซื้อ แล้วติ๊กตอนอยู่ในร้าน",
        "Aucun écart de prix" to "ไม่มีส่วนต่างราคา", "Plus cher que d'habitude" to "แพงกว่าปกติ",
        "Juste le ticket (sans étiquettes)  ›" to "เฉพาะใบเสร็จ (ไม่มีป้ายราคา)  ›",
        "Sans étiquettes, je compare ton ticket avec les prix que tu as déjà payés." to "ถ้าไม่มีป้ายราคา ฉันจะเทียบใบเสร็จกับราคาที่คุณเคยจ่ายแล้ว",
        "Ce n'est pas une preuve : le prix a peut-être vraiment changé. Va regarder l'étiquette en rayon pour en être sûr." to "นี่ไม่ใช่หลักฐาน ราคาอาจเปลี่ยนจริง ไปดูป้ายราคาที่ชั้นวางเพื่อความแน่ใจ", "Comparer les magasins" to "เปรียบเทียบร้านค้า",
        "Combien coûte ta liste dans chaque magasin, d'après les prix que tu as déjà payés." to "รายการของคุณราคาเท่าไรในแต่ละร้าน จากราคาที่เคยจ่ายแล้ว",
        "Ta liste est vide : ajoute des articles dans « Ma liste de courses »." to "รายการว่างอยู่ เพิ่มสินค้าใน «รายการซื้อของ»", "Rien pour l'instant : vérifie un ticket et le résumé arrivera ici." to "ยังไม่มีอะไร ตรวจใบเสร็จแล้วสรุปจะมาอยู่ที่นี่",
    )
    private val en = mapOf(
        "Mon ticket en français" to "My receipt in French",
        "Traduire" to "Translate",
        "Nom en français" to "French name",
        "Remise sur le ticket" to "Receipt discount",
        "Total payé" to "Total paid",
        "Le reste du ticket" to "Rest of the receipt",
        "Partager la traduction" to "Share the translation",
        "Pour traduire aussi les promotions et les messages du bas, refais la photo de ce ticket." to "To also translate the promotions and the messages at the bottom, retake the photo of this receipt.",
        "Traduction automatique : les noms sont souvent abrégés sur les tickets, une erreur est possible. Les prix sont ceux du ticket." to "Automatic translation: names are often abbreviated on receipts, so mistakes are possible. Prices are those on the receipt.",
        "Annuler" to "Cancel", "Article affiché" to "Displayed item", "Article" to "Item", "Attention" to "Warning",
        "Aucun article trop cher : rien à réclamer." to "No item is overpriced: nothing to claim.", "Aucune" to "None",
        "Chaque prix payé est gardé : tu vois quel magasin est le moins cher et si un prix monte ou baisse." to "Every price you paid is kept: see which store is cheapest and whether a price goes up or down.",
        "Chercher un article" to "Search an item", "Code-barres (facultatif)" to "Barcode (optional)", "Comment avoir ta clé (gratuite)" to "How to get your key (free)",
        "Course" to "Shopping trip", "Effacer cette course ?" to "Delete this trip?", "Effacer" to "Delete",
        "Elle disparaît de l'appli (tes photos du téléphone ne sont pas touchées)." to "It disappears from the app (your phone photos are not touched).",
        "En magasin, photographie l'étiquette de prix de chaque article que tu mets dans ton panier. Plusieurs étiquettes sur une photo, c'est possible." to "In the store, photograph the price label of each item you put in your basket. Several labels in one photo is fine.",
        "Enregistrer" to "Save", "Garder" to "Keep", "Historique des prix" to "Price history",
        "Il me faut ta clé Gemini gratuite pour lire les photos. Ça prend 2 minutes, je te guide." to "I need your free Gemini key to read the photos. It takes 2 minutes, I'll guide you.",
        "Je compare ce que le magasin affiche avec ce qu'il t'a fait payer." to "I compare what the store displays with what it charged you.",
        "Le ticket" to "The receipt", "Les prix du ticket ne correspondent pas aux prix affichés" to "The receipt prices do not match the displayed prices",
        "Les étiquettes" to "The labels", "Ligne du ticket" to "Receipt line", "Ma clé Gemini" to "My Gemini key", "Ma clé" to "My key",
        "Merci de rembourser la différence." to "Please refund the difference.", "Mes dernières courses" to "My latest trips", "Mode caisse" to "Cashier mode",
        "Modèle Gemini" to "Gemini model", "Moins cher que l'affichage" to "Cheaper than displayed", "Montant de la ligne" to "Line amount",
        "Nom" to "Name", "Partager la preuve" to "Share the proof", "Partager" to "Share", "Pas encore vérifiée" to "Not checked yet",
        "Photo de l'étiquette" to "Label photo", "Photographie au moins une étiquette pour continuer." to "Photograph at least one label to continue.",
        "Photographiés mais absents du ticket" to "Photographed but not on the receipt", "Pour commencer" to "Getting started",
        "Pour la prochaine fois : photographie aussi ces articles en rayon pour que je puisse les vérifier." to "Next time: also photograph these items on the shelf so I can check them.",
        "Prix affiché" to "Displayed price", "Prix affichés" to "Displayed prices", "Prix justes" to "Correct prices", "Promo à vérifier" to "Promo to check",
        "Quantité dans le panier" to "Quantity in basket", "Quantité" to "Quantity", "Recommencer les photos du ticket" to "Redo the receipt photos",
        "Remise" to "Discount", "Retirer" to "Remove", "Rien pour l'instant : vérifie un ticket et ses prix arriveront ici." to "Nothing yet: check a receipt and its prices will appear here.",
        "Résultat" to "Result", "Sans étiquette photographiée" to "No label photographed",
        "Ta clé reste sur ce téléphone. Les photos sont envoyées à Gemini seulement pendant la lecture." to "Your key stays on this phone. Photos are sent to Gemini only while reading.",
        "Ticket de caisse" to "Receipt", "Tous les prix sont conformes à l'affichage.\n\n" to "All prices match the displayed prices.\n\n",
        "À la caisse, pose le ticket bien à plat, avec de la lumière, et photographie-le en entier. S'il est long, fais plusieurs photos dans l'ordre, de haut en bas." to "At the till, lay the receipt flat in good light and photograph all of it. If it is long, take several photos in order, top to bottom.",
        "À réclamer" to "To claim", "Étape suivante : le ticket  ›" to "Next step: the receipt  ›", "Étiquette correspondante" to "Matching label",
        "Réglages avancés" to "Advanced settings", "Le total ne tombe pas juste" to "The total does not add up", "Enregistrer et tester" to "Save and test",
        "Ta clé fonctionne." to "Your key works.", "Tous les prix sont justes" to "All prices are correct", "Ajouter un article à la main" to "Add an item by hand",
        "Mettre à jour" to "Update", "Ouvrir la page des clés" to "Open the keys page", "Coller ma clé" to "Paste my key",
        "Partager ce résultat" to "Share this result", "Partager en image (LINE, mail…)" to "Share as image (LINE, mail…)", "Photographier" to "Take a photo",
        "Refaire la photo du ticket" to "Retake the receipt photo", "Scanner le code-barres" to "Scan the barcode", "Vérifier mes prix" to "Check my prices",
        "Mettre ma clé" to "Enter my key", "Choisir dans la galerie" to "Pick from gallery", "Nouvelle course" to "New trip",
        "Mode caisse : à montrer à la caissière" to "Cashier mode: show it to the cashier",
        "Ma liste de courses" to "My shopping list", "Mon résumé du mois" to "My monthly summary", "Prix en hausse" to "Rising prices",
        "Exporter en tableau (Excel)" to "Export as spreadsheet (Excel)", "Enlever les articles cochés" to "Remove ticked items",
        "Ta liste est vide. Ajoute ce que tu veux acheter, puis coche en magasin." to "Your list is empty. Add what you want to buy, then tick it in the store.",
        "Aucun écart de prix" to "No price difference", "Plus cher que d'habitude" to "More expensive than usual",
        "Juste le ticket (sans étiquettes)  ›" to "Receipt only (no labels)  ›",
        "Sans étiquettes, je compare ton ticket avec les prix que tu as déjà payés." to "Without labels, I compare your receipt with prices you already paid.",
        "Ce n'est pas une preuve : le prix a peut-être vraiment changé. Va regarder l'étiquette en rayon pour en être sûr." to "This is not proof: the price may really have changed. Check the shelf label to be sure.", "Comparer les magasins" to "Compare stores",
        "Combien coûte ta liste dans chaque magasin, d'après les prix que tu as déjà payés." to "How much your list costs in each store, from prices you already paid.",
        "Ta liste est vide : ajoute des articles dans « Ma liste de courses »." to "Your list is empty: add items in \"My shopping list\".", "Rien pour l'instant : vérifie un ticket et le résumé arrivera ici." to "Nothing yet: check a receipt and the summary will appear here.",
    )

    /** Traduit un texte français ; garde l'éventuel emoji de début et reste en français si la phrase est inconnue ou contient un montant. */
    fun t(s: String): String {
        if (langue == "fr" || s.isEmpty()) return s
        val table = if (langue == "th") th else en
        table[s]?.let { return it }
        val i = s.indexOfFirst { it.isLetter() }
        if (i <= 0) return s
        val debut = s.substring(0, i); val reste = s.substring(i)
        return table[reste]?.let { debut + it } ?: s
    }
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    androidx.compose.material3.Text(
        Tr.t(text), modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        textAlign = textAlign, lineHeight = lineHeight, maxLines = maxLines,
    )
}
