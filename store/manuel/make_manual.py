"""
Fabrique le mode d'emploi illustre de Clean Smart, en francais et en anglais :
    app/src/main/assets/manuel_fr.pdf
    app/src/main/assets/manuel_en.pdf

Usage :  python store/manuel/make_manual.py      (depuis le dossier CLEAN_SMART, sous Windows)
Besoin : pip install reportlab pillow
         polices Windows : Segoe UI (texte) et Segoe UI Emoji (icones en couleur)
"""
import os
import tempfile

from PIL import Image, ImageDraw, ImageFont
from reportlab.lib.colors import HexColor, white
from reportlab.lib.pagesizes import A5
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas

FONTS = os.environ.get("CS_FONTS", r"C:\Windows\Fonts")  # Linux : dossier avec segoeui.ttf, segoeuib.ttf, seguisb.ttf, seguiemj.ttf (ou equivalents)
pdfmetrics.registerFont(TTFont("UI", os.path.join(FONTS, "segoeui.ttf")))
pdfmetrics.registerFont(TTFont("UIB", os.path.join(FONTS, "segoeuib.ttf")))
pdfmetrics.registerFont(TTFont("UISB", os.path.join(FONTS, "seguisb.ttf")))
EMOJI_FONT = os.path.join(FONTS, "seguiemj.ttf")

W, H = A5                      # 420 x 595 points
M = 30                         # marge
VIOLET = HexColor("#6A5CFF")
NUIT = HexColor("#0F0F1E")
ENCRE = HexColor("#1E1E2E")
GRIS = HexColor("#6B6B80")
FOND = HexColor("#F6F5FF")
VERT_TXT = HexColor("#1F7A4D")
COUL = {
    "vert": HexColor("#2E7D32"), "turquoise": HexColor("#00838F"), "bleu": HexColor("#1E4FB4"), "rouge": HexColor("#C62828"),
    "violet": HexColor("#6A1B9A"), "orange": HexColor("#EF6C00"), "indigo": HexColor("#5B4BE0"),
}

# ---------------------------------------------------------------- icones (emoji en couleur)

_EMOJI_DIR = tempfile.mkdtemp(prefix="cs_emoji_")
_EMOJI_CACHE = {}


def emoji_png(e):
    """Dessine un emoji en couleur (Segoe UI Emoji) et renvoie le chemin d'une image PNG carree."""
    if e in _EMOJI_CACHE:
        return _EMOJI_CACHE[e]
    font = ImageFont.truetype(EMOJI_FONT, 109)
    img = Image.new("RGBA", (300, 200), (0, 0, 0, 0))
    ImageDraw.Draw(img).text((20, 20), e, font=font, embedded_color=True)
    box = img.getbbox() or (0, 0, 1, 1)
    img = img.crop(box)
    side = max(img.size)
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.paste(img, ((side - img.width) // 2, (side - img.height) // 2), img)
    path = os.path.join(_EMOJI_DIR, f"e{len(_EMOJI_CACHE)}.png")
    sq.save(path)
    _EMOJI_CACHE[e] = path
    return path


def icon(c, e, x, y, size):
    c.drawImage(emoji_png(e), x, y, size, size, mask="auto")


def icon_round(c, e, cx, cy, r, bg=white):
    c.setFillColor(bg)
    c.circle(cx, cy, r, stroke=0, fill=1)
    s = r * 1.25
    icon(c, e, cx - s / 2, cy - s / 2, s)


# ---------------------------------------------------------------- texte

def fr_spaces(text):
    """Espaces insecables avant « » ? ! : » et apres « (typographie francaise : pas de signe seul en debut de ligne)."""
    for a, b in ((" »", " »"), ("« ", "« "), (" ?", " ?"), (" !", " !"), (" :", " :")):
        text = text.replace(a, b)
    return text


def wrap(c, text, font, size, width):
    lines = []
    for para in fr_spaces(text).split("\n"):
        cur = ""
        for w in [x for x in para.split(" ") if x]:
            t = (cur + " " + w).strip()
            if c.stringWidth(t, font, size) <= width:
                cur = t
            else:
                if cur:
                    lines.append(cur)
                cur = w
        lines.append(cur)
    return lines


def text_block(c, text, x, y, width, font="UI", size=16.5, color=ENCRE, lead=1.32):
    """Ecrit un paragraphe et renvoie la nouvelle position y (sous le texte)."""
    c.setFillColor(color)
    c.setFont(font, size)
    for line in wrap(c, text, font, size, width):
        c.drawString(x, y - size, line)
        y -= size * lead
    return y


# ---------------------------------------------------------------- mise en page

class Doc:
    def __init__(self, path, t):
        self.c = canvas.Canvas(path, pagesize=A5)
        self.c.setTitle(f"Clean Smart - {t['subtitle']}")
        self.c.setAuthor("JM Dargère")
        self.t = t
        self.page = 0
        self.y = 0

    def new_page(self, header=True):
        if self.page:
            self.footer()
            self.c.showPage()
        self.page += 1
        c = self.c
        c.setFillColor(white)
        c.rect(0, 0, W, H, stroke=0, fill=1)
        if header:
            c.setFillColor(VIOLET)
            c.rect(0, H - 46, W, 46, stroke=0, fill=1)
            icon(c, "✨", M - 4, H - 37, 26)
            c.setFillColor(white)
            c.setFont("UIB", 20)
            c.drawString(M + 28, H - 31, "CLEAN SMART")
            self.y = H - 66
        else:
            self.y = H - M

    def footer(self):
        if self.page <= 1:
            return
        c = self.c
        c.setFillColor(GRIS)
        c.setFont("UI", 8.5)
        c.drawString(M, 16, self.t["footer"])
        c.drawRightString(W - M, 16, str(self.page))

    def need(self, h):
        if self.y - h < 40:
            self.new_page()

    def banner(self, e, title, color):
        """Grand bandeau de couleur avec icone : le titre de la page."""
        c = self.c
        lines = wrap(c, title.upper(), "UIB", 17, W - 2 * M - 80)
        h = max(52, 22 + len(lines) * 21)
        self.need(h + 10)
        c.setFillColor(COUL[color])
        c.roundRect(M, self.y - h, W - 2 * M, h, 14, stroke=0, fill=1)
        icon(c, e, M + 14, self.y - h / 2 - 17, 34)
        c.setFillColor(white)
        c.setFont("UIB", 17)
        ty = self.y - (h - len(lines) * 21) / 2 - 16
        for ln in lines:
            c.drawCentredString(W / 2 + 22, ty, ln)
            ty -= 21
        self.y -= h + 16

    def para(self, text, size=16.5, color=ENCRE, font="UI"):
        lines = wrap(self.c, text, font, size, W - 2 * M)
        self.need(len(lines) * size * 1.32 + 6)
        self.y = text_block(self.c, text, M, self.y, W - 2 * M, font, size, color) - 8

    def step(self, n, text, color):
        """Etape numerotee : rond de couleur + texte en gros."""
        c = self.c
        size = 16.5
        lines = wrap(c, text, "UI", size, W - 2 * M - 40)
        h = len(lines) * size * 1.32
        self.need(h + 12)
        c.setFillColor(COUL[color])
        c.circle(M + 14, self.y - 14, 14, stroke=0, fill=1)
        c.setFillColor(white)
        c.setFont("UIB", 14)
        c.drawCentredString(M + 14, self.y - 19, str(n))
        self.y = text_block(c, text, M + 40, self.y - 2, W - 2 * M - 40, "UI", size) - 12

    def item(self, e, title, text):
        """Ligne avec icone : un titre en gras et une explication."""
        c = self.c
        tl = wrap(c, title, "UIB", 16, W - 2 * M - 44)
        bl = wrap(c, text, "UI", 15, W - 2 * M - 44)
        h = len(tl) * 21 + len(bl) * 19.5 + 8
        self.need(h + 6)
        icon_round(c, e, M + 15, self.y - 15, 15, FOND)
        y = text_block(c, title, M + 42, self.y, W - 2 * M - 44, "UIB", 16, lead=1.3)
        y = text_block(c, text, M + 42, y, W - 2 * M - 44, "UI", 15, GRIS, lead=1.3)
        self.y = y - 10

    def option(self, e, title, text, know):
        """Annexe des options : bandeau bleu + explication + « A savoir »."""
        c = self.c
        bl = wrap(c, text, "UI", 14.5, W - 2 * M - 8)
        kl = wrap(c, know, "UI", 14, W - 2 * M - 8)
        self.need(34 + len(bl) * 19 + len(kl) * 18.5 + 14)
        c.setFillColor(COUL["bleu"])
        c.roundRect(M, self.y - 28, W - 2 * M, 28, 9, stroke=0, fill=1)
        icon(c, e, M + 8, self.y - 23, 18)
        c.setFillColor(white)
        c.setFont("UIB", 14.5)
        c.drawString(M + 34, self.y - 19.5, title)
        y = text_block(c, text, M + 4, self.y - 34, W - 2 * M - 8, "UI", 14.5, lead=1.3)
        y = text_block(c, know, M + 4, y, W - 2 * M - 8, "UI", 14, VERT_TXT, lead=1.3)
        self.y = y - 12

    def card(self, e, title, text, color):
        """Carte de couleur de la page « Comment ca marche ? »."""
        c = self.c
        tl = wrap(c, title, "UIB", 16.5, W - 2 * M - 78)
        bl = wrap(c, text, "UI", 14.5, W - 2 * M - 78)
        h = max(70, 18 + len(tl) * 21 + len(bl) * 19.2)
        self.need(h + 8)
        c.setFillColor(COUL[color])
        c.roundRect(M, self.y - h, W - 2 * M, h, 14, stroke=0, fill=1)
        icon_round(c, e, M + 32, self.y - h / 2, 22)
        y = text_block(c, title, M + 64, self.y - 8, W - 2 * M - 78, "UIB", 16.5, white, 1.27)
        text_block(c, text, M + 64, y, W - 2 * M - 78, "UI", 14.5, white, 1.32)
        self.y -= h + 9

    def save(self):
        self.footer()
        self.c.save()


def phone(c, x, y, w, h):
    """Petit dessin du telephone avec l'ecran d'accueil de Clean Smart."""
    c.setFillColor(HexColor("#2B2B3A"))
    c.roundRect(x, y, w, h, 16, stroke=0, fill=1)
    sx, sy, sw, sh = x + 6, y + 6, w - 12, h - 12
    c.setFillColor(HexColor("#F4F6FB"))
    c.roundRect(sx, sy, sw, sh, 12, stroke=0, fill=1)
    # bandeau bleu
    c.setFillColor(HexColor("#0D47A1"))
    c.roundRect(sx, sy + sh - 24, sw, 24, 12, stroke=0, fill=1)
    c.rect(sx, sy + sh - 24, sw, 12, stroke=0, fill=1)
    c.setFillColor(white)
    c.setFont("UIB", 8.5)
    c.drawCentredString(sx + sw / 2, sy + sh - 16, "CLEAN SMART")
    # 2.3 : carte « mon telephone » (note de sante dans le cercle), le gros bouton vert, « Plus d'outils »
    c.setFillColor(white); c.roundRect(sx + 6, sy + sh - 86, sw - 12, 54, 7, stroke=0, fill=1)
    cx, cy, r = sx + 26, sy + sh - 59, 15
    c.setStrokeColor(HexColor("#E9EDF7")); c.setLineWidth(5); c.circle(cx, cy, r, stroke=1, fill=0)
    c.setStrokeColor(HexColor("#2E7D32")); c.arc(cx - r, cy - r, cx + r, cy + r, 90, -280)
    c.setFillColor(HexColor("#2E7D32")); c.setFont("UIB", 10); c.drawCentredString(cx, cy - 3.5, "78")
    c.setFillColor(HexColor("#B0B6C8"))
    for k, lw in enumerate((sw - 60, sw - 70, sw - 64)):
        c.roundRect(sx + 48, sy + sh - 50 - k * 10, lw, 5, 2.5, stroke=0, fill=1)
    c.setFillColor(HexColor("#2E7D32")); c.roundRect(sx + 6, sy + sh - 136, sw - 12, 42, 8, stroke=0, fill=1)
    icon(c, "✨", sx + sw / 2 - 7, sy + sh - 116, 14)
    c.setFillColor(white); c.roundRect(sx + 20, sy + sh - 128, sw - 40, 4, 2, stroke=0, fill=1)
    c.setFillColor(white); c.roundRect(sx + 6, sy + sh - 170, sw - 12, 26, 7, stroke=0, fill=1)
    icon(c, "🧰", sx + 12, sy + sh - 164, 14)
    c.setFillColor(HexColor("#B0B6C8")); c.roundRect(sx + 32, sy + sh - 160, sw - 56, 6, 3, stroke=0, fill=1)


# ---------------------------------------------------------------- contenu

TEXTS = {
    "fr": {
        "subtitle": "Mode d'emploi",
        "tag": "Plus de place sur ton téléphone,\nsimplement et sans risque.",
        "credit": "Créé par JM Dargère",
        "footer": "CLEAN SMART — Créé par JM Dargère",
        "how_title": "Comment ça marche ?",
        "how": [
            ("📱", "rouge", "1. Ouvre Clean Smart", "L'accueil montre la santé de ton téléphone (de 0 à 100) et la place libre."),
            ("✨", "vert", "2. Un seul bouton : Ménage complet", "Je te guide, un écran après l'autre. Tu n'as jamais à chercher où aller."),
            ("✅", "violet", "3. Tu ne décides que le personnel", "Ce qui est sans risque se nettoie tout seul. Toi, tu choisis seulement tes photos et tes mails personnels."),
            ("🛟", "orange", "4. Rien n'est perdu", "Tout passe par une corbeille pendant 30 jours. « Annuler » remet tout d'un geste."),
        ],
        "sections": [
            ("✨", "vert", "Le Ménage complet en 5 écrans",
             "Touche le gros bouton vert de l'accueil. En haut, 5 ronds montrent où tu en es. Un seul gros bouton pour continuer.",
             [("step", "Je regarde tout : Clean Smart analyse le téléphone, les photos et la boîte mail. Rien n'est supprimé."),
              ("step", "Sans risque (vert) : fichiers inutiles, doublons, rafales en trop, photos noires ou blanches, pubs, newsletters et spam. Un seul bouton « Nettoyer tout ça ». « Voir » permet d'en garder."),
              ("step", "À toi (orange) : photos un peu floues, photos WhatsApp, captures récentes et expéditeurs inconnus. Glisse à gauche pour jeter, à droite pour garder."),
              ("step", "À l'abri : tes bonnes photos et tes mails importants sont copiés sur une carte SD, une clé USB ou Google Drive."),
              ("step", "Bilan : la place gagnée. « Annuler le ménage d'aujourd'hui » remet photos et mails. Tu peux aussi activer le ménage du dimanche."),
              ("step", "Bonus : les caches de tes applis. « Oui, vas-y » te guide appli par appli, « Pas maintenant » passe. « Fais tout pour moi » reste 100 % automatique et ne s'en occupe jamais tout seul.")]),
            ("🏠", "bleu", "L'accueil",
             "Seulement trois choses à l'écran :",
             [("item", "❤️", "Mon téléphone", "La note de santé dans le cercle, la place libre et ce qui a déjà été libéré."),
              ("item", "✨", "Le gros bouton vert", "Il dit ce qu'il va faire : la place à libérer sans risque, ou « Tout est propre »."),
              ("item", "🧰", "Plus d'outils", "Photos, Téléphone, Mails, sauvegarde, Google Photos, iCloud et ce mode d'emploi."),
              ("item", "🛟", "Mettre à l'abri", "Bouton violet sous le gros bouton vert : tu choisis les photos et les mails à copier hors du téléphone."),
              ("item", "↩️", "Annuler · Vider la corbeille", "Ces deux liens n'apparaissent qu'après un ménage."),
              ("item", "👁️", "Voir ce qu'il y a dedans", "Avant de vider une corbeille, touche « Voir » : tu vois chaque fichier et tu peux tout garder."),
              ("item", "📈", "Mon historique", "Touche « Mon historique » sous la note de santé : la place libérée chaque mois, sur 6 mois."),
              ("item", "📊", "Où part ma place ?", "Touche « Où part ma place ? » sous la note de santé : un anneau, puis une barre par famille (photos, vidéos, applis, caches, fichiers inutiles), la plus grosse d'abord. Touche une ligne pour ouvrir l'outil qui nettoie. Autorise « Accès aux données d'utilisation » pour tout voir ; sinon, seules les photos et vidéos sont comptées."),
              ("item", "👉", "Le conseil sous l'anneau", "Sous la note de santé, un conseil touchable, par exemple « +10 points : choisis un dossier de sauvegarde ». Touche-le : Clean Smart ouvre le bon écran, puis te propose le suivant."),
              ("item", "☁️", "Sauvegarde dans un cloud", "Au moment de choisir le dossier de sauvegarde, prends un dossier OneDrive, Dropbox, Google Drive ou Nextcloud s'il est proposé. La copie part par l'appli du cloud : garde le Wi-Fi.")]),
            ("🛟", "violet", "À l'abri : protégé même des autres applis",
             "Clean Smart n'efface rien sans ton accord. « À l'abri » va plus loin : une copie est mise hors du téléphone, donc protégée si une autre appli efface un fichier ou si le téléphone est perdu.",
             [("step", "Touche le bouton violet « Mettre à l'abri ce qui compte » sur l'accueil, puis choisis la carte SD, la clé USB ou le dossier cloud."),
              ("step", "Photos : coche les dossiers à copier. Mails : tes contacts, tes banques, l'administration et la santé sont cochés d'office ; coche ou décoche les autres, ou choisis « Tout sauvegarder »."),
              ("step", "Le bouclier protège un dossier ou un expéditeur pour toujours : il n'est jamais proposé à la suppression et il est toujours copié. Pour une seule photo, touche l'œil à côté du dossier, puis touche la photo."),
              ("step", "Pour les mails, touche l'œil à côté d'un expéditeur : tu vois ses mails. Un appui long sur un mail l'ouvre pour le lire, sans le marquer comme lu. Un simple toucher le protège."),
              ("step", "Dans l'œil d'un dossier ou d'un expéditeur, le bouton « Effacer » te laisse choisir ce que tu enlèves : les photos vont dans la corbeille d'Android, les mails dans la corbeille du compte, récupérables environ 30 jours. Ce qui est protégé ne peut pas être effacé."),
              ("step", "En bas de l'écran, la case « Après la copie, enlever du téléphone » libère de la place : seul ce qui est bien copié part, jamais les éléments protégés, tes contacts ni les mails importants. Une confirmation te dit combien."),
              ("step", "Un rappel te dit quand tu as protégé du nouveau qui n'est pas encore copié. « Voir mes protégés » montre la liste, avec le journal.")]),
            ("📸", "violet", "Photos",
             "Dans Plus d'outils › Photos, pour choisir toi-même :",
             [("item", "🧬", "Doublons", "Copies identiques. L'original est gardé."),
              ("item", "🎞️", "Photos similaires", "Rafales prises à quelques secondes. La meilleure est gardée (yeux ouverts, la plus nette)."),
              ("item", "🌫️", "Photos ratées", "Floues, trop sombres, trop claires ou trop petites."),
              ("item", "📱", "Captures d'écran", "Souvent inutiles après coup."),
              ("item", "🎬", "Grosses vidéos", "Plus de 100 Mo. « Compresser » les rend 3 à 5 fois plus légères."),
              ("item", "💬", "Médias des messageries", "WhatsApp, LINE, Instagram, TikTok… : photos et vidéos reçues ou envoyées."),
              ("item", "👆", "Tri rapide", "Une photo à la fois : glisse à gauche pour jeter, à droite pour garder."),
              ("item", "🛡️", "Protéger ou envoyer", "Coche des photos dans une catégorie : protéger (favori, plus jamais proposée) ou envoyer.")]),
            ("🧹", "turquoise", "Téléphone : fichiers inutiles",
             "Fichiers temporaires, miniatures, dossiers vides, restes d'applis. Les photos, vidéos et musiques ne sont jamais touchées.",
             [("step", "Une seule fois : autorise « Accès à tous les fichiers ». La recherche démarre toute seule."),
              ("step", "Les fichiers sûrs partent tout de suite. Ceux « à vérifier » restent 7 jours dans la corbeille Clean Smart."),
              ("step", "Mes applis : les plus grosses, celles que tu n'ouvres plus depuis 3 mois, et celles livrées avec le téléphone que tu n'as jamais ouvertes (bouton « Désactiver » sur la page d'Android)."),
              ("step", "Vider les caches : Clean Smart mesure le cache de Facebook, WhatsApp, Chrome… puis te guide appli par appli (2 touches : Stockage, puis Vider le cache). À la fin, tu vois la place libre avant et après."),
              ("step", "Un rappel une fois par mois si les caches pèsent plus d'1 Go, et un bouton Caches sur le widget."),
              ("step", "Vieux fichiers de messagerie : notes vocales, audios et documents de WhatsApp ou Telegram de plus de 6 mois. À vérifier, puis 7 jours dans la corbeille Clean Smart."),
              ("step", "Doublons de fichiers : documents, musiques et archives identiques au bit près. Un exemplaire est gardé, les copies vont 7 jours dans la corbeille Clean Smart. Les photos et vidéos restent dans « Doublons »."),
              ("step", "Journaux Xiaomi : supprimés tout de suite. Enregistrements d'écran, corbeille de la Galerie Xiaomi, photos en double RAW + JPEG et plus gros fichiers : jamais cochés, tu décides ; 7 jours dans la corbeille Clean Smart.")]),
            ("📇", "indigo", "Contacts",
             "Dans Plus d'outils › Photos, section Contacts. Rien n'est supprimé sans ton accord, et une copie .vcf est écrite avant si la sauvegarde est active.",
             [("step", "Doublons exacts : des fiches identiques. Une seule est gardée."),
              ("step", "Fiches proches : même numéro, noms différents. Clean Smart les RÉUNIT sans rien supprimer. Pour les séparer, ouvre la fiche dans Contacts d'Android, puis « Séparer »."),
              ("step", "Fiches vides : ni nom, ni numéro, ni mail. Ce sont les seules qui peuvent être supprimées d'un coup."),
              ("step", "Numéros sans nom et noms sans numéro ni mail : touche « Voir et choisir », puis coche seulement les fiches à supprimer. Elles peuvent être utiles : rien ne part sans ton accord."),
              ("step", "Le bouton « Ouvrir mes contacts » t'emmène dans l'appli Contacts d'Android pour corriger une fiche à la main.")]),
            ("✉️", "bleu", "Mails",
             "Gmail, Outlook, Yahoo, iCloud, Orange, Free, SFR, La Poste…",
             [("step", "Connecter : Gmail, Yahoo et iCloud demandent un MOT DE PASSE D'APPLICATION (16 lettres). Clean Smart ouvre la bonne page."),
              ("step", "Les pubs, newsletters, notifications et le spam partent sans relecture, dans la corbeille de ta messagerie (30 jours)."),
              ("step", "Les mails de ta banque, des impôts ou de santé ne sont JAMAIS touchés."),
              ("step", "Touche un expéditeur : toujours jeter, toujours garder, ou me prévenir quand il écrit."),
              ("step", "« Remettre des mails » récupère ceux de la corbeille. « Sauvegarder des mails » garde les mails et leurs PDF."),
              ("step", "Si la sauvegarde est coupée, elle reprend là où elle s'était arrêtée. Si un mail important n'a pas pu être sauvegardé, une alerte rouge apparaît avec le bouton « Réessayer ceux-là ».")]),
            ("📦", "rouge", "Quitter Google Photos ou iCloud",
             "Toutes tes photos sur une clé ou un disque, rangées par année, sans doublon.",
             [("step", "Branche la clé ou le disque (adaptateur USB-C) et choisis un dossier dessus."),
              ("step", "Demande la copie à Google (Takeout) ou à Apple (privacy.apple.com) : le modèle montre quoi cocher."),
              ("step", "Touche les fichiers reçus : chacun est copié, vérifié et rangé par année."),
              ("step", "« Libérer Google » n'apparaît que lorsque tout est copié et vérifié. C'est toi qui effaces.")]),
            ("💾", "vert", "Sauvegarde et automatique",
             "Clean Smart peut aussi travailler tout seul.",
             [("step", "Choisis un dossier de sauvegarde : carte SD, clé USB ou Google Drive."),
              ("step", "Sauvegarde chaque nuit : vers 2 h, les nouvelles photos sont copiées."),
              ("step", "Ménage du dimanche : fichiers inutiles sûrs, spam et pubs partent tout seuls ; une notification fait le bilan."),
              ("step", "Mise à jour : un bandeau orange apparaît. Touche-le : la nouvelle version se télécharge et s'installe.")]),
        ],
        "options_title": "Les options expliquées",
        "options": [
            ("🔠", "Taille du texte", "Normale, gros ou très gros.", "À savoir : il y a un peu plus à faire défiler."),
            ("🌍", "Langue", "Comme le téléphone, ou l'une des 16 langues.", "À savoir : le changement s'applique tout de suite."),
            ("🛡️", "Protéger mes favoris", "Les photos en favori ne sont jamais proposées.", "À savoir : activé par défaut."),
            ("⚖️", "Sévérité", "Prudente : moins de photos proposées. Stricte : davantage.", "À savoir : relance l'analyse après un changement."),
            ("💾", "Sauvegarder avant de supprimer", "Copie les photos dans ton dossier avant chaque nettoyage.", "À savoir : désactivé par défaut."),
            ("🎬", "Démonstration", "Montre l'appli avec de fausses photos et de faux mails.", "À savoir : rien n'est touché sur le téléphone."),
        ],
        "contact": "Une question, ou la version complète ? Écris-moi : dargerejm@gmail.com — Instagram @jean_michel_dargere — WhatsApp 06 13 37 10 42",
        "faq_title": "Questions fréquentes",
        "faq": [
            ("Mes photos sont-elles supprimées tout de suite ?", "Non. Elles vont dans la corbeille pendant 30 jours. « Annuler » les remet."),
            ("Mes photos partent-elles sur Internet ?", "Non. Tout se passe sur le téléphone. Seule la sauvegarde va où tu l'as choisi."),
            ("Mon mot de passe d'application est refusé ?", "Tape les 16 lettres sans espaces, créées sur le bon compte Google. Changer ton mot de passe Google annule les anciens codes."),
            ("La place ne revient pas après le nettoyage ?", "La corbeille garde les photos 30 jours. Touche « Vider la corbeille » sur l'accueil."),
            ("Comment avoir la dernière version ?", "Un bandeau orange apparaît sur l'accueil : touche-le. Ou Options › « Rechercher une mise à jour »."),
            ("Le sablier est lent : est-ce bloqué ?", "Regarde le petit tableau sous la barre. Tant que le point vert clignote et que les données augmentent, ça travaille. Une sauvegarde de mails peut durer plusieurs minutes."),
            ("Un souci : comment te prévenir ?", "Options › Réglages avancés › « Envoyer le rapport à l'auteur » : un mail déjà rempli, sans tes photos ni le contenu de tes mails."),
        ],
    },
    "en": {
        "subtitle": "User guide",
        "tag": "More space on your phone,\nsimply and safely.",
        "credit": "Created by JM Dargère",
        "footer": "CLEAN SMART — Created by JM Dargère",
        "how_title": "How does it work?",
        "how": [
            ("📱", "rouge", "1. Open Clean Smart", "The home screen shows your phone's health (from 0 to 100) and its free space."),
            ("✨", "vert", "2. One button: Complete clean-up", "I guide you, one screen at a time. You never have to look for where to go."),
            ("✅", "violet", "3. You only decide on personal things", "What is risk-free is cleaned on its own. You only choose your personal photos and emails."),
            ("🛟", "orange", "4. Nothing is lost", "Everything goes through a bin for 30 days. \"Undo\" puts it all back in one tap."),
        ],
        "sections": [
            ("✨", "vert", "The complete clean-up in 5 screens",
             "Tap the big green button on the home screen. At the top, 5 circles show where you are. One big button to continue.",
             [("step", "I look at everything: Clean Smart scans the phone, the photos and the mailbox. Nothing is deleted."),
              ("step", "Risk-free (green): junk files, duplicates, extra bursts, black or white photos, ads, newsletters and spam. One single \"Clean all this\" button. \"See\" lets you keep some."),
              ("step", "Your call (orange): slightly blurry photos, WhatsApp photos, recent screenshots and unknown senders. Swipe left to throw away, right to keep."),
              ("step", "Safe copy: your good photos and important emails are copied to an SD card, a USB drive or Google Drive."),
              ("step", "Summary: the space you gained. \"Undo today's clean-up\" puts photos and emails back. You can also turn on the Sunday clean-up."),
              ("step", "Bonus: your apps' caches. \"Yes, go ahead\" guides you app by app, \"Not now\" skips. \"Do it all for me\" stays 100% automatic and never handles them on its own.")]),
            ("🏠", "bleu", "The home screen",
             "Only three things on the screen:",
             [("item", "❤️", "My phone", "The health score in the circle, the free space and what has already been freed."),
              ("item", "✨", "The big green button", "It says what it will do: the space to free risk-free, or \"Everything is clean\"."),
              ("item", "🧰", "More tools", "Photos, Phone, Emails, backup, Google Photos, iCloud and this user guide."),
              ("item", "🛟", "Put it safe", "Purple button under the big green one: you choose the photos and mails to copy outside the phone."),
              ("item", "↩️", "Undo · Empty the bin", "These two links only appear after a clean-up."),
              ("item", "👁️", "See what is inside", "Before emptying a bin, tap \"See\": you see every file and can keep anything."),
              ("item", "📈", "My history", "Tap \"My history\" under the health score: the space freed each month, over 6 months."),
              ("item", "📊", "Where does my space go?", "Tap \"Where does my space go?\" under the health score: a ring, then one bar per family (photos, videos, apps, caches, useless files), the biggest first. Tap a line to open the tool that cleans it. Allow \"Usage data access\" to see everything; without it, only photos and videos are counted."),
              ("item", "👉", "The tip under the ring", "Under the health score, a tappable tip, for example \"+10 points: choose a backup folder\". Tap it: Clean Smart opens the right screen, then suggests the next one."),
              ("item", "☁️", "Backup to a cloud", "When you choose the backup folder, pick a OneDrive, Dropbox, Google Drive or Nextcloud folder if it is offered. The copy is sent by the cloud's app: keep Wi-Fi on.")]),
            ("🛟", "violet", "Put it safe: protected even from other apps",
             "Clean Smart deletes nothing without your approval. \"Put it safe\" goes further: a copy is placed outside the phone, so it is protected if another app deletes a file or the phone is lost.",
             [("step", "Tap the purple \"Put what matters safe\" button on the home screen, then choose the SD card, the USB drive or the cloud folder."),
              ("step", "Photos: tick the folders to copy. Mails: your contacts, banks, administration and health senders are ticked by default; tick or untick the others, or choose \"Save everything\"."),
              ("step", "The shield protects a folder or a sender forever: it is never offered for deletion and always copied. For a single photo, tap the eye next to the folder, then tap the photo."),
              ("step", "For mails, tap the eye next to a sender: you see their mails. A long press opens a mail to read it, without marking it as read. A simple tap protects it."),
              ("step", "Inside the eye of a folder or sender, the \"Delete\" button lets you choose what to remove: photos go to Android's bin, mails to the account's bin, recoverable for about 30 days. Anything protected cannot be deleted."),
              ("step", "At the bottom of the screen, the \"After copying, remove from the phone\" box frees space: only what is safely copied leaves, never protected items, your contacts or important mails. A confirmation tells you how many."),
              ("step", "A reminder tells you when you have protected something new that is not copied yet. \"See my protected items\" shows the list, with the log.")]),
            ("📸", "violet", "Photos",
             "In More tools › Photos, to choose yourself:",
             [("item", "🧬", "Duplicates", "Identical copies. The original is kept."),
              ("item", "🎞️", "Similar photos", "Bursts taken seconds apart. The best one is kept (eyes open, sharpest)."),
              ("item", "🌫️", "Failed photos", "Blurry, too dark, too bright or too small."),
              ("item", "📱", "Screenshots", "Often useless afterwards."),
              ("item", "🎬", "Large videos", "Over 100 MB. \"Compress\" makes them 3 to 5 times lighter."),
              ("item", "💬", "Messaging media", "WhatsApp, LINE, Instagram, TikTok…: photos and videos received or sent."),
              ("item", "👆", "Quick sort", "One photo at a time: swipe left to throw away, right to keep."),
              ("item", "🛡️", "Protect or send", "Tick photos in a category: protect (favourite, never suggested again) or send.")]),
            ("🧹", "turquoise", "Phone: junk files",
             "Temporary files, thumbnails, empty folders, app leftovers. Photos, videos and music are never touched.",
             [("step", "Just once: allow \"All files access\". The search starts on its own."),
              ("step", "Safe files go right away. Those \"to check\" stay 7 days in the Clean Smart bin."),
              ("step", "My apps: the biggest ones, those you have not opened for 3 months, and those that came with the phone and that you have never opened (“Disable” button on Android's page)."),
              ("step", "Clear caches: Clean Smart measures the cache of Facebook, WhatsApp, Chrome… then guides you app by app (2 taps: Storage, then Clear cache). At the end you see the free space before and after."),
              ("step", "A reminder once a month if caches weigh over 1 GB, and a Caches button on the widget."),
              ("step", "Old messaging files: voice notes, audio and documents from WhatsApp or Telegram older than 6 months. To check, then 7 days in the Clean Smart bin."),
              ("step", "Duplicate files: documents, music and archives that are identical bit for bit. One copy is kept, the others go to the Clean Smart bin for 7 days. Photos and videos stay in \"Duplicates\"."),
              ("step", "Xiaomi logs: deleted right away. Screen recordings, Xiaomi Gallery trash, duplicate RAW + JPEG photos and biggest files: never ticked, you decide; 7 days in the Clean Smart trash.")]),
            ("📇", "indigo", "Contacts",
             "In More tools › Photos, Contacts section. Nothing is deleted without your approval, and a .vcf copy is written first if backup is on.",
             [("step", "Exact duplicates: identical entries. Only one is kept."),
              ("step", "Close entries: same number, different names. Clean Smart MERGES them without deleting anything. To separate them, open the entry in Android Contacts, then \"Separate\"."),
              ("step", "Empty entries: no name, no number, no email. These are the only ones that can be deleted at once."),
              ("step", "Numbers without a name and names without a number or email: tap \"See and choose\", then tick only the entries to delete. They may be useful: nothing leaves without your approval."),
              ("step", "The \"Open my contacts\" button takes you to Android's Contacts app to fix an entry by hand.")]),
            ("✉️", "bleu", "Emails",
             "Gmail, Outlook, Yahoo, iCloud, Orange, Free, SFR, La Poste…",
             [("step", "Connect: Gmail, Yahoo and iCloud require an APP PASSWORD (16 letters). Clean Smart opens the right page."),
              ("step", "Ads, newsletters, notifications and spam go without review, into your mailbox bin (30 days)."),
              ("step", "Emails from your bank, tax office or health services are NEVER touched."),
              ("step", "Tap a sender: always delete, always keep, or notify me when they write."),
              ("step", "\"Restore emails\" gets back those in the bin. \"Save emails\" keeps emails and their PDFs."),
              ("step", "If the backup is interrupted, it picks up where it stopped. If an important email could not be backed up, a red alert appears with a \"Try those again\" button.")]),
            ("📦", "rouge", "Leave Google Photos or iCloud",
             "All your photos on a USB drive or disk, sorted by year, without duplicates.",
             [("step", "Plug in the USB drive or disk (USB-C adapter) and choose a folder on it."),
              ("step", "Ask Google (Takeout) or Apple (privacy.apple.com) for a copy: the model shows what to tick."),
              ("step", "Tap the files you receive: each one is copied, checked and sorted by year."),
              ("step", "\"Free up Google\" only appears when everything is copied and checked. You do the deleting.")]),
            ("💾", "vert", "Backup and automatic",
             "Clean Smart can also work on its own.",
             [("step", "Choose a backup folder: SD card, USB drive or Google Drive."),
              ("step", "Backup every night: around 2 am, new photos are copied."),
              ("step", "Sunday clean-up: safe junk files, spam and ads go on their own; a notification sums it up."),
              ("step", "Update: an orange banner appears. Tap it: the new version downloads and installs.")]),
        ],
        "options_title": "Options explained",
        "options": [
            ("🔠", "Text size", "Normal, large or very large.", "Good to know: a bit more scrolling."),
            ("🌍", "Language", "Same as the phone, or one of 16 languages.", "Good to know: the change applies right away."),
            ("🛡️", "Protect my favourites", "Favourite photos are never suggested.", "Good to know: on by default."),
            ("⚖️", "Severity", "Careful: fewer photos suggested. Strict: more.", "Good to know: scan again after a change."),
            ("💾", "Back up before deleting", "Copies photos to your folder before each clean-up.", "Good to know: off by default."),
            ("🎬", "Demo mode", "Shows the app with fake photos and fake emails.", "Good to know: nothing is touched on the phone."),
        ],
        "contact": "A question, or the full version? Write to me: dargerejm@gmail.com — Instagram @jean_michel_dargere — WhatsApp +33 6 13 37 10 42",
        "faq_title": "Frequently asked questions",
        "faq": [
            ("Are my photos deleted right away?", "No. They go to the bin for 30 days. \"Undo\" puts them back."),
            ("Do my photos go on the Internet?", "No. Everything happens on the phone. Only the backup goes where you chose."),
            ("My app password is refused?", "Type the 16 letters without spaces, created on the right Google account. Changing your Google password cancels old codes."),
            ("The space does not come back after cleaning?", "The bin keeps photos for 30 days. Tap \"Empty the bin\" on the home screen."),
            ("How do I get the latest version?", "An orange banner appears on the home screen: tap it. Or Options › \"Check for updates\"."),
            ("The hourglass is slow: is it stuck?", "Look at the small panel under the bar. As long as the green dot blinks and the data grows, it is working. An email backup can take several minutes."),
            ("A problem: how do I tell you?", "Options › Advanced settings › \"Send the report to the author\": a pre-filled email, without your photos or the content of your emails."),
        ],
    },
}



def build(lang, path):
    t = TEXTS[lang]
    d = Doc(path, t)
    c = d.c

    # ---- couverture
    d.new_page(header=False)
    c.setFillColor(NUIT)
    c.rect(0, 0, W, H, stroke=0, fill=1)
    c.setFillColor(VIOLET)
    c.roundRect(W / 2 - 50, H - 200, 100, 100, 26, stroke=0, fill=1)
    icon(c, "✨", W / 2 - 36, H - 186, 72)
    c.setFillColor(white)
    c.setFont("UIB", 38)
    c.drawCentredString(W / 2, H - 252, "CLEAN SMART")
    c.setFillColor(HexColor("#B9B2FF"))
    c.setFont("UI", 19)
    c.drawCentredString(W / 2, H - 280, t["subtitle"])
    c.setFillColor(white)
    c.setFont("UI", 15)
    y = H - 320
    for ln in t["tag"].split("\n"):
        c.drawCentredString(W / 2, y, ln)
        y -= 21
    for i, e in enumerate(["🧹", "📸", "✉️", "💾", "🛡️"]):
        icon(c, e, W / 2 - 130 + i * 56, 120, 40)
    c.setFillColor(HexColor("#A3A3C7"))
    c.setFont("UI", 10)
    c.drawCentredString(W / 2, 40, t["credit"])

    # ---- comment ca marche
    d.new_page()
    c.setFillColor(ENCRE)
    c.setFont("UIB", 22)
    c.drawString(M, d.y - 20, t["how_title"])
    d.y -= 38
    for e, col, title, text in t["how"]:
        d.card(e, title, text, col)

    # ---- une page par fonction (avec le dessin du telephone sur la premiere)
    for i, (e, col, title, intro, parts) in enumerate(t["sections"]):
        d.new_page()
        d.banner(e, title, col)
        if intro:
            d.para(intro)
        n = 0
        for p in parts:
            if p[0] == "step":
                n += 1
                d.step(n, p[1], col)
            else:
                d.item(p[1], p[2], p[3])
        if i == 0 and d.y > 230:
            phone(c, W / 2 - 65, 50, 130, d.y - 80 if d.y - 80 < 250 else 250)

    # ---- options
    d.new_page()
    c.setFillColor(ENCRE)
    c.setFont("UIB", 22)
    c.drawString(M, d.y - 20, t["options_title"])
    d.y -= 38
    for e, title, text, know in t["options"]:
        d.option(e, title, text, know)

    # ---- questions frequentes
    d.new_page()
    c.setFillColor(ENCRE)
    c.setFont("UIB", 22)
    c.drawString(M, d.y - 20, t["faq_title"])
    d.y -= 40
    for q, a in t["faq"]:
        lines = wrap(c, q, "UIB", 17.5, W - 2 * M)
        d.need(len(lines) * 23 + 64)
        d.y = text_block(c, q, M, d.y, W - 2 * M, "UIB", 17.5, COUL["orange"], 1.28) - 2
        d.y = text_block(c, a, M, d.y, W - 2 * M, "UI", 15.5, ENCRE, 1.32) - 9
    # encadre vert « Une question ? Ecris-moi » (comme dans Mail Simple / Photo Simple)
    contact = t["contact"]
    lignes = wrap(c, contact, "UI", 15, W - 2 * M - 32)
    h = 26 + len(lignes) * 20.5
    d.need(h + 10)
    c.setFillColor(COUL["vert"])
    c.roundRect(M, d.y - h, W - 2 * M, h, 14, stroke=0, fill=1)
    text_block(c, contact, M + 16, d.y - 12, W - 2 * M - 32, "UI", 15, white, 1.35)
    d.y -= h + 10
    d.save()


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    assets = os.path.normpath(os.path.join(here, "..", "..", "app", "src", "main", "assets"))
    os.makedirs(assets, exist_ok=True)
    for lang in ("fr", "en"):
        out = os.path.join(assets, f"manuel_{lang}.pdf")
        build(lang, out)
        print("OK", out)
