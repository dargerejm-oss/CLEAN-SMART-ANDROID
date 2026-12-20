# -*- coding: utf-8 -*-
"""CLEAN SMART PC : socle commun (textes en 16 langues, réglages, corbeille, formats, travail en tâche de fond).

Règle d'or (comme sur Android) : jamais de suppression directe des fichiers de l'utilisateur.
Fichiers, photos, documents -> corbeille de Windows (send2trash). Mails -> corbeille du compte (IMAP).
Seuls les caches et fichiers temporaires du système sont effacés directement (la liste est montrée avant).
"""
import json
import locale
import os
import re
import shutil
import sys
import threading
import time

VERSION = "2.3.11"
DEPOT = "dargerejm-oss/CLEAN-SMART-ANDROID"

# ------------------------------------------------------------------------------------------------ chemins

def dossier_appli():
    return os.path.dirname(os.path.abspath(getattr(sys, "_MEIPASS", None) or __file__))


def dossier_donnees():
    base = os.environ.get("APPDATA") or os.path.join(os.path.expanduser("~"), ".config")
    d = os.path.join(base, "CleanSmartPC")
    os.makedirs(d, exist_ok=True)
    return d


def maison():
    return os.path.expanduser("~")


# ------------------------------------------------------------------------------------------------ réglages

class Reglages:
    """Petit fichier JSON dans %APPDATA%\\CleanSmartPC\\reglages.json."""

    def __init__(self, fichier=None):
        self.fichier = fichier or os.path.join(dossier_donnees(), "reglages.json")
        self.d = {}
        try:
            with open(self.fichier, encoding="utf-8") as f:
                self.d = json.load(f)
        except Exception:
            self.d = {}

    def get(self, cle, defaut=None):
        return self.d.get(cle, defaut)

    def set(self, cle, valeur):
        self.d[cle] = valeur
        self.sauver()

    def sauver(self):
        try:
            tmp = self.fichier + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(self.d, f, ensure_ascii=False, indent=1)
            os.replace(tmp, self.fichier)
        except Exception:
            pass


# ------------------------------------------------------------------------------------------------ textes (16 langues)

CODES = ["fr", "en", "es", "pt", "de", "it", "th", "hi", "zh", "ar", "id", "ja", "ko", "tr", "vi", "el"]
NOMS = {"fr": "Français", "en": "English", "es": "Español", "pt": "Português", "de": "Deutsch", "it": "Italiano",
        "th": "ไทย", "hi": "हिन्दी", "zh": "中文", "ar": "العربية", "id": "Indonesia", "ja": "日本語",
        "ko": "한국어", "tr": "Türkçe", "vi": "Tiếng Việt", "el": "Ελληνικά"}


def _chercher_i18n():
    base = dossier_appli()
    for rel in ("i18n", os.path.join("..", "store", "i18n", "langues")):
        d = os.path.normpath(os.path.join(base, rel))
        if os.path.exists(os.path.join(d, "cles.json")):
            return d
    return None


def _lire_tren(chemin):
    """TrEn.kt : lignes  put("francais", "english")  -> dict."""
    en = {}
    if not chemin or not os.path.exists(chemin):
        return en
    motif = re.compile(r'put\("((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)')

    def dec(s):
        return s.replace('\\"', '"').replace("\\n", "\n").replace("\\$", "$").replace("\\\\", "\\")
    with open(chemin, encoding="utf-8") as f:
        for m in motif.finditer(f.read()):
            en[dec(m.group(1))] = dec(m.group(2))
    return en


class Textes:
    """T("français %1", x) : la langue choisie, puis l'anglais, puis le français. Mêmes tables que l'appli Android."""

    def __init__(self):
        self.code = "fr"
        self.cles = []
        self.tables = {}
        self.en = {}
        d = _chercher_i18n()
        if d:
            try:
                with open(os.path.join(d, "cles.json"), encoding="utf-8") as f:
                    self.cles = json.load(f)
            except Exception:
                self.cles = []
            tren = os.path.join(d, "TrEn.kt")
            if not os.path.exists(tren):
                tren = os.path.normpath(os.path.join(d, "..", "..", "..", "app", "src", "main", "java", "com", "jmdargere", "cleansmart", "TrEn.kt"))
            self.en = _lire_tren(tren)
            self.dossier = d
        else:
            self.dossier = None
        self.supplement = {}   # textes propres à la version PC : {code: {francais: traduction}}

    def choisir(self, code):
        if code == "auto" or not code:
            try:
                code = (locale.getdefaultlocale()[0] or "fr")[:2].lower()
            except Exception:
                code = "fr"
        self.code = code if code in CODES else "en"
        if self.code not in ("fr", "en") and self.code not in self.tables and self.dossier:
            t = {}
            try:
                with open(os.path.join(self.dossier, self.code + ".txt"), encoding="utf-8") as f:
                    for ligne in f.read().split("\n"):
                        if not ligne.strip():
                            continue
                        num, _, tr = ligne.partition("\t")
                        i = int(num)
                        if i < len(self.cles):
                            t[self.cles[i]] = tr.replace("\\n", "\n")
            except Exception:
                pass
            self.tables[self.code] = t

    def rtl(self):
        return self.code == "ar"

    def t(self, fr, *args):
        txt = fr
        if self.code != "fr":
            txt = (self.supplement.get(self.code, {}).get(fr)
                   or self.tables.get(self.code, {}).get(fr)
                   or self.supplement.get("en", {}).get(fr)
                   or self.en.get(fr) or fr)
        for i, a in enumerate(args, 1):
            txt = txt.replace("%" + str(i), str(a))
        return txt


TXT = Textes()


def T(fr, *args):
    return TXT.t(fr, *args)


# ------------------------------------------------------------------------------------------------ formats

def fmt_octets(n):
    n = float(n)
    for u in ("o", "Ko", "Mo", "Go", "To"):
        if n < 1024 or u == "To":
            if u == "o":
                return "%d %s" % (n, u)
            return ("%.1f %s" % (n, u)).replace(".", ",") if n < 100 else "%d %s" % (round(n), u)
        n /= 1024.0


def fmt_nombre(n):
    return "{:,}".format(int(n)).replace(",", " ")


def fmt_duree(s):
    s = int(max(0, s))
    if s < 60:
        return "%d s" % s
    if s < 3600:
        return "%d min %02d s" % (s // 60, s % 60)
    return "%d h %02d min" % (s // 3600, (s % 3600) // 60)


def pluriel(n, mot, mots=None):
    """1 photo / 3 photos (le mot passe par la traduction)."""
    if n == 1:
        return "%s %s" % (fmt_nombre(n), T(mot))
    return "%s %s" % (fmt_nombre(n), T(mots or mot + "s"))


# ------------------------------------------------------------------------------------------------ corbeille

class Corbeille:
    """Jamais de suppression directe : corbeille de Windows via send2trash ; à défaut, le dossier « Corbeille Clean Smart »."""

    def __init__(self):
        self.dossier_secours = os.path.join(dossier_donnees(), "Corbeille Clean Smart")
        self.dernier_secours = None      # où est allé le dernier fichier si la corbeille de Windows a refusé

    def envoyer(self, chemin):
        """Retourne True si le fichier ou le dossier est parti à la corbeille."""
        self.dernier_secours = None
        try:
            import send2trash
            send2trash.send2trash(os.path.normpath(chemin))
            return True
        except Exception:
            pass
        try:
            os.makedirs(self.dossier_secours, exist_ok=True)
            nom = os.path.basename(chemin.rstrip("\\/")) or "fichier"
            cible = os.path.join(self.dossier_secours, time.strftime("%Y%m%d-%H%M%S-") + nom)
            shutil.move(chemin, cible)
            self.dernier_secours = cible
            return True
        except Exception:
            return False


CORBEILLE = Corbeille()


def taille_dossier(chemin, arret=None, limite_temps=None):
    """Taille totale d'un dossier (sans suivre les liens). `arret` : objet avec .stop (Event) ; `limite_temps` : secondes."""
    total = 0
    debut = time.time()
    pile = [chemin]
    while pile:
        d = pile.pop()
        if arret is not None and arret.est_arrete():
            break
        if limite_temps and time.time() - debut > limite_temps:
            break
        try:
            with os.scandir(d) as it:
                for e in it:
                    try:
                        if e.is_symlink():
                            continue
                        if e.is_dir(follow_symlinks=False):
                            pile.append(e.path)
                        else:
                            total += e.stat(follow_symlinks=False).st_size
                    except OSError:
                        pass
        except OSError:
            pass
    return total


# ------------------------------------------------------------------------------------------------ travail en tâche de fond

class Travail:
    """Un travail long : tourne dans un thread, avance de 0 à 1, peut être arrêté (bouton STOP). L'interface le lit toutes les 100 ms."""

    def __init__(self, titre):
        self.titre = titre
        self.p = 0.0
        self.msg = ""
        self.debut = time.time()
        self.fin = None
        self.erreur = None
        self.resultat = None
        self.nouvelles = []     # derniers événements (« 12 photos floues trouvées »)
        self._stop = threading.Event()
        self._fini = False

    def est_arrete(self):
        return self._stop.is_set()

    def arreter(self):
        self._stop.set()

    def avance(self, p, msg=None):
        self.p = max(self.p, min(1.0, p))
        if msg is not None:
            self.msg = msg

    def dit(self, msg):
        self.nouvelles.append(msg)
        self.nouvelles = self.nouvelles[-6:]

    @property
    def fini(self):
        return self._fini

    def ecoule(self):
        return (self.fin or time.time()) - self.debut

    def reste(self):
        e = self.ecoule()
        if self.p < 0.02 or e < 1.5:
            return None
        return e * (1 - self.p) / self.p

    def lancer(self, fonction, *args):
        def cible():
            try:
                self.resultat = fonction(self, *args)
            except Exception as e:  # le travail ne doit jamais faire planter la fenêtre
                import traceback
                self.erreur = "%s\n%s" % (e, traceback.format_exc())
            finally:
                self.p = 1.0 if not self.est_arrete() and not self.erreur else self.p
                self.fin = time.time()
                self._fini = True
        threading.Thread(target=cible, daemon=True).start()
        return self


# ------------------------------------------------------------------------------------------------ historique des places gagnées

def noter_libere(reglages, octets):
    if octets <= 0:
        return
    h = reglages.get("historique", {})
    mois = time.strftime("%Y-%m")
    h[mois] = int(h.get(mois, 0)) + int(octets)
    reglages.set("historique", h)
    reglages.set("libere_total", int(reglages.get("libere_total", 0)) + int(octets))


# ------------------------------------------------------------------------------------------------ fichiers protégés (« Mettre à l'abri »)

def est_protege(reglages, chemin):
    """Un fichier ou dossier mis à l'abri n'est jamais touché par aucun nettoyage.
    2.3.7 : tous les PDF sont protégés (contrats, billets, factures, attestations), sauf si l'option est coupée."""
    reglages = reglages or {}
    if reglages.get("proteger_pdf", True) and os.path.splitext(chemin)[1].lower() == ".pdf":
        return True
    c = os.path.normcase(os.path.abspath(chemin))
    for p in reglages.get("proteges", []):
        pn = os.path.normcase(os.path.abspath(p))
        if c == pn or c.startswith(pn.rstrip("\\/") + os.sep):
            return True
    return False


def liste_perso(reglages):
    """2.3.8 : ce que l'utilisateur ajoute lui-même à « Ma liste protégée » (mots dans un mail, expéditeurs)."""
    reglages = reglages or {}
    mots = [str(m).strip() for m in (reglages.get("mots_proteges") or []) if str(m).strip()]
    exp = [str(e).strip().lower() for e in (reglages.get("expediteurs_proteges") or []) if str(e).strip()]
    return {"mots": mots, "expediteurs": exp}


# ------------------------------------------------------------------------------------------------ mot de passe retenu (chiffré par Windows)

class Secret:
    """Garde un mot de passe sur ce PC : chiffré par Windows (DPAPI) pour ton compte Windows seulement.
    Un autre utilisateur ou un autre PC ne peut pas le relire, même en copiant le fichier de réglages."""

    @staticmethod
    def _dpapi(donnees, chiffrer):
        import ctypes
        from ctypes import wintypes

        class BLOB(ctypes.Structure):
            _fields_ = [("cbData", wintypes.DWORD), ("pbData", ctypes.POINTER(ctypes.c_char))]

        entree = BLOB(len(donnees), ctypes.cast(ctypes.create_string_buffer(donnees, len(donnees)), ctypes.POINTER(ctypes.c_char)))
        sortie = BLOB()
        f = ctypes.windll.crypt32.CryptProtectData if chiffrer else ctypes.windll.crypt32.CryptUnprotectData
        if not f(ctypes.byref(entree), None, None, None, None, 0, ctypes.byref(sortie)):
            raise OSError("DPAPI")
        try:
            return ctypes.string_at(sortie.pbData, sortie.cbData)
        finally:
            ctypes.windll.kernel32.LocalFree(sortie.pbData)

    @staticmethod
    def chiffrer(texte):
        import base64
        brut = texte.encode("utf-8")
        if sys.platform.startswith("win"):
            return "dpapi:" + base64.b64encode(Secret._dpapi(brut, True)).decode("ascii")
        return "essai:" + base64.b64encode(brut).decode("ascii")      # hors Windows (essais seulement)

    @staticmethod
    def dechiffrer(valeur):
        import base64
        try:
            if valeur.startswith("dpapi:") and sys.platform.startswith("win"):
                return Secret._dpapi(base64.b64decode(valeur[6:]), False).decode("utf-8")
            if valeur.startswith("essai:"):
                return base64.b64decode(valeur[6:]).decode("utf-8")
        except Exception:
            pass
        return ""
