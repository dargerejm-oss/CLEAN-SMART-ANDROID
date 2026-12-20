# -*- coding: utf-8 -*-
"""CLEAN SMART PC : le moteur. Aucune interface ici (testable sans écran).

Place (où part ma place), caches, fichiers inutiles, doublons, photos, contacts (.vcf), mails (IMAP), mise à l'abri, santé.
Rien n'est supprimé ici sans que l'appelant l'ait demandé : les fonctions `chercher_*` ne font que LIRE.
"""
import hashlib
import os
import sys
import re
import shutil
import time

from cs_core import (CORBEILLE, T, est_protege, maison, taille_dossier)

# ================================================================================================ place

_GUIDS = {
    "photos": "{33E28130-4E1E-4676-835A-98395C3BC3BB}", "videos": "{18989B1D-99B5-455B-841C-AB7C74E4DDFC}",
    "musique": "{4BD8D571-6D19-48D3-BE97-422220080E43}", "documents": "{FDD39AD0-238F-46AF-ADB4-6C85480369C7}",
    "telechargements": "{374DE290-123F-4565-9164-39C4925E467B}", "bureau": "{B4BFCC3A-DB2C-424C-B029-7FE99A87C641}",
}
_NOMS = {
    "photos": ("Pictures", "Images", "Mes images"), "videos": ("Videos", "Vidéos", "Mes vidéos"),
    "musique": ("Music", "Musique", "Ma musique"), "documents": ("Documents", "Mes documents"),
    "telechargements": ("Downloads", "Téléchargements"), "bureau": ("Desktop", "Bureau"),
}


def _dossier_windows(cle):
    """Le vrai dossier connu de Windows (suit le nom français et OneDrive). None si on ne sait pas."""
    if os.name != "nt":
        return None
    try:
        import ctypes
        from ctypes import wintypes
        import uuid
        g = uuid.UUID(_GUIDS[cle])

        class GUID(ctypes.Structure):
            _fields_ = [("a", wintypes.DWORD), ("b", wintypes.WORD), ("c", wintypes.WORD), ("d", ctypes.c_ubyte * 8)]
        guid = GUID(g.time_low, g.time_mid, g.time_hi_version, (ctypes.c_ubyte * 8)(*g.bytes[8:]))
        ptr = ctypes.c_wchar_p()
        if ctypes.windll.shell32.SHGetKnownFolderPath(ctypes.byref(guid), 0, None, ctypes.byref(ptr)) == 0:
            chemin = ptr.value
            ctypes.windll.ole32.CoTaskMemFree(ptr)
            return chemin
    except Exception:
        pass
    return None


def _trouver_dossier(cle):
    h = maison()
    vu = _dossier_windows(cle)
    if vu and os.path.isdir(vu):
        return vu
    for base in (h, os.path.join(h, "OneDrive")):
        for n in _NOMS[cle]:
            p = os.path.join(base, n)
            if os.path.isdir(p):
                return p
    return os.path.join(h, _NOMS[cle][0])


def dossiers_utilisateur():
    h = maison()
    d = {cle: _trouver_dossier(cle) for cle in _GUIDS}
    d["applis"] = os.environ.get("LOCALAPPDATA") or os.path.join(h, "AppData", "Local")
    return d


def disque():
    """(total, libre) du disque de l'utilisateur."""
    try:
        u = shutil.disk_usage(maison())
        return u.total, u.free
    except Exception:
        return 0, 0


def mesurer_place(travail=None):
    """Liste (famille, octets) triée de la plus grosse à la plus petite + total + libre. Lecture seule."""
    total, libre = disque()
    d = dossiers_utilisateur()
    lignes = []
    cles = list(d)
    for i, k in enumerate(cles):
        if travail is not None:
            if travail.est_arrete():
                break
            travail.avance(i / (len(cles) + 1), "")
        lignes.append((k, taille_dossier(d[k], travail, limite_temps=90) if os.path.isdir(d[k]) else 0))
    connu = sum(o for _, o in lignes)
    utilise = max(0, total - libre)
    autres = max(0, utilise - connu)
    lignes.append(("autres", autres))
    lignes.sort(key=lambda x: -x[1])
    return {"total": total, "libre": libre, "utilise": utilise, "lignes": lignes}


def detailler_autres(travail):
    """Que contient « Autres » ? Gros dossiers du disque système et du profil, hors familles déjà comptées. Lecture seule.
    Retourne [(chemin, octets, explication)] du plus gros au plus petit."""
    d = dossiers_utilisateur()
    h = maison()
    deja = {os.path.normcase(os.path.normpath(p)) for p in d.values()}
    deja.add(os.path.normcase(os.path.normpath(h)))
    racine = os.path.splitdrive(h)[0] + os.sep if os.name == "nt" else os.sep
    candidats = []
    for base in (racine, h, os.path.join(h, "AppData")):
        try:
            noms = os.listdir(base)
        except OSError:
            continue
        for n in noms:
            p = os.path.join(base, n)
            if os.path.normcase(os.path.normpath(p)) in deja or (n.startswith("$") and n.lower() != "$recycle.bin") or n.lower() in ("appdata", "system volume information", "recovery", "users"):
                continue
            if os.path.islink(p):
                continue
            candidats.append(p)
    EXPL = {
        "windows": "Windows lui-même. À ne pas toucher à la main (le « Nettoyage de disque » de Windows le fait sans risque).",
        "program files": "Tes programmes installés. Se désinstallent dans Paramètres › Applications.",
        "program files (x86)": "Tes programmes installés (32 bits). Se désinstallent dans Paramètres › Applications.",
        "programdata": "Données partagées des programmes. Ne pas supprimer à la main.",
        "users": "Les profils des utilisateurs de ce PC.",
        "hiberfil.sys": "Fichier de veille prolongée de Windows (se réduit dans les paramètres d'alimentation).",
        "pagefile.sys": "Mémoire virtuelle de Windows. Normal.",
        "swapfile.sys": "Mémoire virtuelle de Windows. Normal.",
        "windows.old": "Ancienne version de Windows : se supprime avec le « Nettoyage de disque » de Windows › Nettoyer les fichiers système.",
        "onedrive": "Tes fichiers OneDrive synchronisés (clic droit › Libérer de l'espace pour les garder seulement en ligne).",
        "$recycle.bin": "La corbeille de Windows : vide-la (clic droit sur l'icône Corbeille) pour libérer cette place.",
        "roaming": "Réglages et données de tes programmes (mails Thunderbird, etc.). Ne pas supprimer à la main.",
    }
    res = []
    for i, p in enumerate(candidats):
        if travail.est_arrete():
            break
        travail.avance(i / max(1, len(candidats)), os.path.basename(p))
        try:
            t = os.path.getsize(p) if os.path.isfile(p) else taille_dossier(p, travail, limite_temps=120)
        except OSError:
            t = 0
        if t < 200 * 1024 * 1024:
            continue
        nom = os.path.basename(p).lower()
        res.append((p, t, EXPL.get(nom, "Un dossier à toi ou d'un programme : ouvre-le pour voir ce qu'il y a dedans.")))
    res.sort(key=lambda x: -x[1])
    return res[:15]


# ================================================================================================ caches (effacés directement, liste montrée avant)

def _glob_profils(base, sous):
    out = []
    if os.path.isdir(base):
        for n in os.listdir(base):
            p = os.path.join(base, n, sous)
            if os.path.isdir(p):
                out.append(p)
    return out


def liste_caches():
    """[(clé, nom, [dossiers ou fichiers])] : seulement des caches et fichiers temporaires que le système ou les navigateurs refont seuls."""
    la = os.environ.get("LOCALAPPDATA") or os.path.join(maison(), "AppData", "Local")
    ra = os.environ.get("APPDATA") or os.path.join(maison(), "AppData", "Roaming")
    temp = os.environ.get("TEMP") or os.environ.get("TMP") or os.path.join(la, "Temp")
    chrome = os.path.join(la, "Google", "Chrome", "User Data")
    edge = os.path.join(la, "Microsoft", "Edge", "User Data")
    liste = [
        ("temp", "Fichiers temporaires de Windows", [temp, os.path.join(os.environ.get("WINDIR", "C:\\Windows"), "Temp")]),
        ("chrome", "Cache de Google Chrome",
         [os.path.join(chrome, p, s) for p in ("Default",) for s in ("Cache", "Code Cache", "GPUCache")]
         + [os.path.join(chrome, "ShaderCache")]),
        ("edge", "Cache de Microsoft Edge",
         [os.path.join(edge, p, s) for p in ("Default",) for s in ("Cache", "Code Cache", "GPUCache")]
         + [os.path.join(edge, "ShaderCache")]),
        ("firefox", "Cache de Firefox", _glob_profils(os.path.join(la, "Mozilla", "Firefox", "Profiles"), "cache2")),
        ("inet", "Cache d'Internet de Windows", [os.path.join(la, "Microsoft", "Windows", "INetCache")]),
        ("miniatures", "Miniatures des images (Windows les refait)",
         [os.path.join(la, "Microsoft", "Windows", "Explorer")]),
        ("rapports", "Rapports d'erreurs", [os.path.join(la, "CrashDumps"), os.path.join(la, "Microsoft", "Windows", "WER")]),
        ("teams", "Cache de Teams / Discord / Spotify",
         [os.path.join(ra, "Microsoft", "Teams", "Cache"), os.path.join(ra, "discord", "Cache"),
          os.path.join(ra, "discord", "Code Cache"), os.path.join(la, "Spotify", "Storage")]),
    ]
    return liste


def _fichiers_cache(cle, chemins):
    """Les fichiers réellement concernés (pour les miniatures : seulement thumbcache_*.db)."""
    out = []
    for c in chemins:
        if not os.path.exists(c):
            continue
        if cle == "miniatures":
            try:
                for n in os.listdir(c):
                    if n.lower().startswith(("thumbcache_", "iconcache_")) and n.lower().endswith(".db"):
                        out.append(os.path.join(c, n))
            except OSError:
                pass
        elif os.path.isfile(c):
            out.append(c)
        else:
            out.append(c)
    return out


def mesurer_caches(travail=None):
    """[(clé, nom, octets, chemins)] pour ce qui existe et pèse quelque chose. Lecture seule."""
    res = []
    items = liste_caches()
    for i, (cle, nom, chemins) in enumerate(items):
        if travail is not None:
            if travail.est_arrete():
                break
            travail.avance(i / len(items))
        total = 0
        vrais = _fichiers_cache(cle, chemins)
        for c in vrais:
            try:
                total += os.path.getsize(c) if os.path.isfile(c) else taille_dossier(c, travail, limite_temps=60)
            except OSError:
                pass
        if total > 0:
            res.append((cle, nom, total, vrais))
    res.sort(key=lambda x: -x[2])
    return res


def vider_caches(travail, choix):
    """Efface le CONTENU des caches choisis (jamais le dossier lui-même). Ce qui est utilisé par un programme ouvert est laissé. Retourne les octets libérés."""
    libere = 0
    n = len(choix)
    for i, (cle, nom, octets, chemins) in enumerate(choix):
        if travail.est_arrete():
            break
        travail.avance(i / max(1, n), nom)
        for c in chemins:
            if travail.est_arrete():
                break
            if os.path.isfile(c):
                try:
                    t = os.path.getsize(c)
                    os.remove(c)
                    libere += t
                except OSError:
                    pass
                continue
            for racine, dirs, fichiers in os.walk(c, topdown=False):
                if travail.est_arrete():
                    break
                for f in fichiers:
                    p = os.path.join(racine, f)
                    try:
                        t = os.path.getsize(p)
                        os.remove(p)
                        libere += t
                    except OSError:
                        pass
                for dd in dirs:
                    try:
                        os.rmdir(os.path.join(racine, dd))
                    except OSError:
                        pass
        travail.dit("%s : fait" % nom)
    return libere


# ================================================================================================ fichiers inutiles (corbeille Windows après accord)

class Fichier:
    __slots__ = ("chemin", "taille", "date")

    def __init__(self, chemin, taille, date):
        self.chemin, self.taille, self.date = chemin, taille, date


class Groupe:
    def __init__(self, cle, emoji, titre, explication, fichiers, defaut_a_jeter=True):
        self.cle, self.emoji, self.titre, self.explication = cle, emoji, titre, explication
        self.fichiers = fichiers
        self.defaut_a_jeter = defaut_a_jeter

    @property
    def taille(self):
        return sum(f.taille for f in self.fichiers)


def _parcours(racine, ignorer=("appdata", "node_modules", ".git", "$recycle.bin", "windows", "program files", "program files (x86)")):
    for r, dirs, fichiers in os.walk(racine):
        dirs[:] = [d for d in dirs if d.lower() not in ignorer]
        for f in fichiers:
            p = os.path.join(r, f)
            try:
                st = os.stat(p)
            except OSError:
                continue
            yield p, st.st_size, st.st_mtime


def chercher_inutiles(travail, reglages):
    """Groupes de fichiers « probablement inutiles ». Lecture seule ; rien n'est touché."""
    d = dossiers_utilisateur()
    maintenant = time.time()
    six_mois = maintenant - 183 * 86400
    un_mois = maintenant - 30 * 86400
    vieux, installateurs, temporaires, gros = [], [], [], []
    racines = [d["telechargements"], d["documents"], d["bureau"], d["photos"], d["videos"]]
    for i, racine in enumerate(racines):
        if travail.est_arrete():
            break
        travail.avance(i / len(racines), racine)
        if not os.path.isdir(racine):
            continue
        for p, t, m in _parcours(racine):
            if travail.est_arrete():
                break
            if est_protege(reglages, p):
                continue
            bas = p.lower()
            nom = os.path.basename(bas)
            en_dl = racine == d["telechargements"]
            if en_dl and m < six_mois:
                vieux.append(Fichier(p, t, m))
            if en_dl and nom.endswith((".exe", ".msi", ".msix", ".iso")) and m < un_mois:
                installateurs.append(Fichier(p, t, m))
            if nom.endswith((".tmp", ".temp", ".crdownload", ".part")) or nom.startswith("~$") or nom in ("thumbs.db",):
                temporaires.append(Fichier(p, t, m))
            if t >= 300 * 1024 * 1024:
                gros.append(Fichier(p, t, m))
    # un fichier ne figure que dans un seul groupe (le plus précis)
    deja = set()
    groupes = []

    def ajouter(cle, emoji, titre, expl, fichiers, defaut=True):
        liste = [f for f in sorted(fichiers, key=lambda f: -f.taille) if f.chemin not in deja]
        for f in liste:
            deja.add(f.chemin)
        if liste:
            groupes.append(Groupe(cle, emoji, titre, expl, liste, defaut))
    ajouter("tmp", "🧽", "Fichiers temporaires oubliés", "Restes de téléchargements interrompus, fichiers ~$ d'Office, Thumbs.db.", temporaires)
    ajouter("install", "💿", "Programmes d'installation déjà utilisés", "Fichiers .exe, .msi, .iso de plus d'un mois dans Téléchargements.", installateurs)
    ajouter("vieux", "📥", "Vieux téléchargements (plus de 6 mois)", "Touche un fichier pour l'ouvrir. Décoche ceux à garder.", vieux)
    ajouter("gros", "🐘", "Très gros fichiers (plus de 300 Mo)", "À toi de voir : rien n'est coché au départ.", gros, defaut=False)
    return groupes


def envoyer_corbeille(travail, chemins, reglages=None):
    """Envoie à la corbeille de Windows (récupérable). Retourne (nombre, octets, échecs)."""
    n = octets = echecs = 0
    total = len(chemins)
    journal = []
    travail.journal = journal      # pour pouvoir « annuler ce que je viens de faire »
    for i, p in enumerate(chemins):
        if travail.est_arrete():
            break
        if reglages is not None and est_protege(reglages, p):
            continue
        travail.avance(i / max(1, total), os.path.basename(p))
        try:
            t = os.path.getsize(p) if os.path.isfile(p) else 0
        except OSError:
            t = 0
        if CORBEILLE.envoyer(p):
            n += 1
            octets += t
            journal.append({"orig": os.path.normpath(p), "secours": CORBEILLE.dernier_secours})
        else:
            echecs += 1
    return n, octets, echecs


_SCRIPT_RESTAURER = r"""
param([string]$fichier)
$ErrorActionPreference = 'SilentlyContinue'
$wanted = Get-Content -Raw -Encoding UTF8 $fichier | ConvertFrom-Json
$sh = New-Object -ComObject Shell.Application
$bin = $sh.Namespace(10)
$restaures = @()
foreach ($it in @($bin.Items())) {
  $loc = $bin.GetDetailsOf($it, 1)
  $ext = [IO.Path]::GetExtension($it.Path)
  foreach ($w in $wanted) {
    $dir = [IO.Path]::GetDirectoryName($w)
    $leaf = [IO.Path]::GetFileName($w)
    if (($loc -eq $dir) -and (($it.Name -eq $leaf) -or (($it.Name + $ext) -eq $leaf))) {
      $ok = $false
      foreach ($v in $it.Verbs()) { $n = $v.Name.Replace('&','').ToLower(); if ($n -match 'restaur|restore|undelete|annuler la suppression') { $v.DoIt(); $ok = $true; break } }
      if (-not $ok) { $it.InvokeVerb('undelete') }
      $restaures += $w
      break
    }
  }
}
Start-Sleep -Milliseconds 600
$restaures | ConvertTo-Json -Compress
"""


def restaurer_corbeille(travail, entrees):
    """Remet à leur place d'origine les fichiers envoyés à la corbeille (journal [{orig, secours}]).
    Retourne (remis, introuvables). Un fichier déjà revenu, ou déjà vidé de la corbeille, est compté « introuvable »."""
    import json, subprocess, tempfile
    remis, restant = 0, []
    a_windows = []
    for i, e in enumerate(entrees):
        if travail.est_arrete():
            break
        travail.avance(0.4 * i / max(1, len(entrees)), os.path.basename(e["orig"]))
        if e.get("secours"):
            try:
                if os.path.exists(e["secours"]) and not os.path.exists(e["orig"]):
                    os.makedirs(os.path.dirname(e["orig"]), exist_ok=True)
                    shutil.move(e["secours"], e["orig"])
                    remis += 1
                    continue
            except Exception:
                pass
            restant.append(e["orig"])
        elif os.path.exists(e["orig"]):
            remis += 1                      # déjà revenu (tu l'as peut-être remis toi-même)
        else:
            a_windows.append(e["orig"])
    if a_windows and sys.platform.startswith("win"):
        travail.avance(0.5, T("Je les sors de la corbeille de Windows…"))
        fich = os.path.join(tempfile.gettempdir(), "cs_restaurer.json")
        with open(fich, "w", encoding="utf-8") as f:
            json.dump(a_windows, f)
        scr = os.path.join(tempfile.gettempdir(), "cs_restaurer.ps1")
        with open(scr, "w", encoding="utf-8-sig") as f:
            f.write(_SCRIPT_RESTAURER)
        try:
            subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", scr, fich],
                           capture_output=True, timeout=600, creationflags=0x08000000)
        except Exception:
            pass
        travail.avance(0.9, T("Je vérifie…"))
        for p in a_windows:
            if os.path.exists(p):
                remis += 1
            else:
                restant.append(p)
    else:
        restant += a_windows
    return remis, restant


# ================================================================================================ doublons de fichiers

def _md5(chemin, limite=None):
    h = hashlib.md5()
    try:
        with open(chemin, "rb") as f:
            lu = 0
            while True:
                bloc = f.read(1 << 20)
                if not bloc:
                    break
                h.update(bloc)
                lu += len(bloc)
                if limite and lu >= limite:
                    break
    except OSError:
        return None
    return h.hexdigest()


# 2.3.11 : photos et vidéos ne sont jamais traitées par « Doublons de fichiers » : ce sont les applis photo qui s'en occupent.
EXT_MEDIAS = (".jpg", ".jpeg", ".png", ".bmp", ".webp", ".tif", ".tiff", ".heic", ".heif", ".cr2", ".cr3", ".nef", ".arw", ".raf", ".dng", ".orf", ".rw2",
              ".mp4", ".mov", ".avi", ".mkv", ".wmv", ".m4v", ".3gp", ".mts", ".m2ts", ".webm")

def chercher_doublons(travail, reglages, racines=None, taille_min=20 * 1024, extensions=None, sans_medias=True):
    """Groupes de fichiers identiques : taille -> début du fichier -> fichier entier. Retourne [[Fichier, ...]] (le premier = celui à garder)."""
    d = dossiers_utilisateur()
    racines = racines or [d["documents"], d["photos"], d["telechargements"], d["bureau"], d["videos"], d["musique"]]
    par_taille = {}
    fichiers_vus = 0
    for i, racine in enumerate(racines):
        if travail.est_arrete():
            break
        travail.avance(0.25 * i / max(1, len(racines)), "Je compte les fichiers…")
        if not os.path.isdir(racine):
            continue
        for p, t, m in _parcours(racine):
            if travail.est_arrete():
                break
            if t < taille_min or est_protege(reglages, p):
                continue
            if extensions and not p.lower().endswith(extensions):
                continue
            if sans_medias and not extensions and p.lower().endswith(EXT_MEDIAS):
                continue
            par_taille.setdefault(t, []).append(Fichier(p, t, m))
            fichiers_vus += 1
    candidats = [l for l in par_taille.values() if len(l) > 1]
    nb = sum(len(l) for l in candidats)
    fait = 0
    groupes = []
    for liste in candidats:
        if travail.est_arrete():
            break
        debut = {}
        for f in liste:
            fait += 1
            travail.avance(0.25 + 0.7 * fait / max(1, nb), os.path.basename(f.chemin))
            h = _md5(f.chemin, 65536)
            if h:
                debut.setdefault(h, []).append(f)
        for l2 in debut.values():
            if len(l2) < 2:
                continue
            entier = {}
            for f in l2:
                h = _md5(f.chemin)
                if h:
                    entier.setdefault(h, []).append(f)
            for l3 in entier.values():
                if len(l3) > 1:
                    groupes.append(_ordre_garder(l3, d))
    groupes.sort(key=lambda g: -g[0].taille * (len(g) - 1))
    return groupes


def _ordre_garder(liste, d):
    """Le premier de la liste est gardé : plutôt hors de Téléchargements/Bureau, plutôt le plus ancien, plutôt le chemin le plus court."""
    def cle(f):
        bas = os.path.normcase(f.chemin)
        mauvais = bas.startswith(os.path.normcase(d["telechargements"])) or bas.startswith(os.path.normcase(d["bureau"]))
        copie = bool(re.search(r"(\(\d+\)|- copie|- copy|copie de)", bas))
        return (mauvais, copie, f.date, len(f.chemin))
    return sorted(liste, key=cle)


# ================================================================================================ photos

EXT_PHOTOS = (".jpg", ".jpeg", ".png", ".bmp", ".webp", ".tif", ".tiff")


def _gris_reduit(chemin, cote=640):
    from PIL import Image
    import numpy as np
    with Image.open(chemin) as im:
        im.draft("L", (cote, cote))
        im = im.convert("L")
        im.thumbnail((cote, cote))
        return np.asarray(im, dtype="float32"), im.size


def nettete(gris):
    """Variance du laplacien : petite = floue."""
    import numpy as np
    g = gris
    if g.shape[0] < 3 or g.shape[1] < 3:
        return 0.0
    lap = -4 * g[1:-1, 1:-1] + g[:-2, 1:-1] + g[2:, 1:-1] + g[1:-1, :-2] + g[1:-1, 2:]
    return float(np.var(lap))


def empreinte(gris):
    """dHash 64 bits : deux photos presque identiques (rafale) ont des empreintes proches."""
    from PIL import Image
    import numpy as np
    im = Image.fromarray(gris.astype("uint8")).resize((9, 8))
    a = np.asarray(im, dtype="int16")
    bits = (a[:, 1:] > a[:, :-1]).flatten()
    v = 0
    for b in bits:
        v = (v << 1) | int(b)
    return v


def _date_prise(chemin, mtime):
    try:
        from PIL import Image
        with Image.open(chemin) as im:
            ex = im.getexif()
            s = ex.get(36867) or ex.get(306)
            if not s:
                sub = ex.get_ifd(0x8769)
                s = sub.get(36867) or sub.get(36868)
            if s:
                return time.mktime(time.strptime(str(s)[:19], "%Y:%m:%d %H:%M:%S"))
    except Exception:
        pass
    return mtime


def _fichier_memoire_photos():
    from cs_core import dossier_donnees
    return os.path.join(dossier_donnees(), "mesures_photos.json")


def charger_memoire_photos():
    """2.3.14 : mesures déjà faites (netteté, luminosité, empreinte), par photo. Une photo non modifiée n'est pas remesurée."""
    import json
    try:
        with open(_fichier_memoire_photos(), encoding="utf-8") as fh:
            m = json.load(fh)
        return m if isinstance(m, dict) else {}
    except Exception:
        return {}


def sauver_memoire_photos(mesures):
    import json
    try:
        chemin = _fichier_memoire_photos()
        with open(chemin + ".tmp", "w", encoding="utf-8") as fh:
            json.dump(mesures, fh)
        os.replace(chemin + ".tmp", chemin)
    except Exception:
        pass


def chercher_photos(travail, reglages, racines=None):
    """Photos à regarder. Retourne un dict catégorie -> [(Fichier, détail)]. Lecture seule ; la meilleure photo de chaque rafale est gardée.
    2.3.14 : les mesures sont gardées ; une 2e analyse ne remesure que les photos nouvelles ou modifiées."""
    d = dossiers_utilisateur()
    racines = racines or [d["photos"]]
    fichiers = []
    for racine in racines:
        if os.path.isdir(racine):
            for p, t, m in _parcours(racine):
                if p.lower().endswith(EXT_PHOTOS) and not est_protege(reglages, p):
                    fichiers.append(Fichier(p, t, m))
    n = len(fichiers)
    res = {"rafales": [], "floues": [], "sombres": [], "claires": [], "captures": []}
    infos = []
    memo = charger_memoire_photos()
    nouvelle = {}
    for i, f in enumerate(sorted(fichiers, key=lambda f: f.date)):
        if travail.est_arrete():
            break
        travail.avance(0.9 * i / max(1, n), os.path.basename(f.chemin))
        bas = f.chemin.lower()
        nom = os.path.basename(bas)
        if re.search(r"(screenshot|capture d.?écran|capture d.?ecran|screen shot|capture_)", nom) or "screenshots" in bas:
            res["captures"].append((f, ""))
            continue
        cle = "%s|%d|%d" % (f.chemin, f.taille, int(f.date))
        x = memo.get(cle)
        if x is None:
            try:
                g, _taille = _gris_reduit(f.chemin)
                x = {"moy": float(g.mean()), "std": float(g.std()), "net": float(nettete(g)),
                     "emp": int(empreinte(g)), "dp": float(_date_prise(f.chemin, f.date))}
            except Exception:
                continue
        nouvelle[cle] = x
        if x["moy"] < 30:
            res["sombres"].append((f, ""))
            continue
        if x["moy"] > 240 and x["std"] < 12:
            res["claires"].append((f, ""))
            continue
        infos.append((f, x["net"], x["emp"], x["dp"]))
        if x["net"] < 25:
            res["floues"].append((f, ""))
    sauver_memoire_photos(nouvelle)
    # rafales : empreintes proches ET moins de 15 s entre deux photos ; la plus nette est gardée
    infos.sort(key=lambda x: x[3])
    i = 0
    while i < len(infos):
        j = i + 1
        groupe = [infos[i]]
        while j < len(infos) and infos[j][3] - infos[j - 1][3] <= 15 and bin(infos[j][2] ^ infos[i][2]).count("1") <= 10:
            groupe.append(infos[j])
            j += 1
        if len(groupe) > 1:
            meilleur = max(groupe, key=lambda x: (x[1], x[0].taille))
            for x in groupe:
                if x is not meilleur:
                    res["rafales"].append((x[0], "meilleure : " + os.path.basename(meilleur[0].chemin)))
        i = j
    # une photo floue qui est déjà dans une rafale n'est comptée qu'une fois
    deja = {f.chemin for f, _ in res["rafales"]}
    res["floues"] = [(f, x) for f, x in res["floues"] if f.chemin not in deja]
    # 2.3.12 : les doublons de photos ne sont plus cherchés ici : ce sont les applis photo qui s'en occupent.
    travail.avance(0.98, "Presque fini…")
    res["_n"] = n
    return res

class _SousTravail:
    """Fait avancer un travail entre deux valeurs (pour enchaîner deux étapes)."""

    def __init__(self, t, a, b):
        self.t, self.a, self.b = t, a, b

    def est_arrete(self):
        return self.t.est_arrete()

    def avance(self, p, msg=None):
        self.t.avance(self.a + (self.b - self.a) * p, msg)

    def dit(self, m):
        self.t.dit(m)


# ================================================================================================ contacts (.vcf)

class Fiche:
    def __init__(self, brut):
        self.brut = brut
        self.nom = ""
        self.tels = []
        self.mails = []
        self.autres = False

    @property
    def chiffres(self):
        return [("".join(c for c in t if c.isdigit()))[-9:] for t in self.tels if any(c.isdigit() for c in t)]


def lire_vcf(chemin):
    with open(chemin, encoding="utf-8", errors="replace") as f:
        texte = f.read()
    texte = re.sub(r"\r?\n[ \t]", "", texte)   # lignes repliées
    fiches = []
    for m in re.finditer(r"BEGIN:VCARD(.*?)END:VCARD", texte, re.S | re.I):
        brut = "BEGIN:VCARD" + m.group(1) + "END:VCARD"
        fi = Fiche(brut)
        n_struct = ""
        for ligne in m.group(1).splitlines():
            if ":" not in ligne:
                continue
            champ, _, val = ligne.partition(":")
            nom_champ = champ.split(";")[0].upper()
            val = val.strip()
            if nom_champ == "FN":
                fi.nom = val
            elif nom_champ == "N":
                n_struct = " ".join(p for p in val.split(";")[::-1] if p).strip()
            elif nom_champ == "TEL" and val:
                fi.tels.append(val)
            elif nom_champ == "EMAIL" and val:
                fi.mails.append(val)
            elif nom_champ in ("ADR", "ORG", "NOTE", "URL", "BDAY", "PHOTO", "TITLE"):
                if val:
                    fi.autres = True
        if not fi.nom:
            fi.nom = n_struct
        fiches.append(fi)
    return fiches


def _ressemble_numero(nom):
    return bool(nom) and len(nom) >= 5 and all(c.isdigit() or c in "+ -.()" for c in nom)


def analyser_contacts(fiches):
    """doublons exacts, fiches proches (même numéro, noms différents), vides, numéros sans nom, noms sans numéro ni mail."""
    par_cle, par_num = {}, {}
    for i, f in enumerate(fiches):
        for c in set(f.chiffres):
            par_cle.setdefault((f.nom.lower(), c), []).append(i)
            par_num.setdefault(c, []).append(i)
    doublons, pris = [], set()
    for ids in par_cle.values():
        ids = [i for i in ids if i not in pris]
        if len(ids) > 1:
            doublons.append(ids)
            pris.update(ids[1:])
    proches = []
    for c, ids in par_num.items():
        ids = [i for i in ids if i not in pris]
        if len(ids) > 1 and len({fiches[i].nom.lower() for i in ids}) > 1:
            proches.append(ids)
    vides = [i for i, f in enumerate(fiches) if not f.nom and not f.tels and not f.mails and not f.autres]
    sans_nom = [i for i, f in enumerate(fiches) if (f.tels or f.mails) and (not f.nom or _ressemble_numero(f.nom))]
    sans_coord = [i for i, f in enumerate(fiches) if f.nom and not _ressemble_numero(f.nom) and not f.tels and not f.mails and i not in vides]
    return {"doublons": doublons, "proches": proches, "vides": vides, "sans_nom": sans_nom, "sans_coord": sans_coord}


def fusionner(fiches, ids):
    """Une seule fiche avec tous les noms, numéros et mails (le nom le plus long)."""
    nom = max((fiches[i].nom for i in ids), key=len)
    tels, mails = [], []
    for i in ids:
        for t in fiches[i].tels:
            if t not in tels:
                tels.append(t)
        for m in fiches[i].mails:
            if m not in mails:
                mails.append(m)
    lignes = ["BEGIN:VCARD", "VERSION:3.0", "FN:" + nom, "N:;" + nom + ";;;"]
    lignes += ["TEL:" + t for t in tels] + ["EMAIL:" + m for m in mails] + ["END:VCARD"]
    return "\r\n".join(lignes)


def ecrire_vcf_propre(fiches, a_enlever, fusions, chemin):
    """Écrit un NOUVEAU fichier .vcf (l'original n'est jamais modifié). `fusions` : liste de listes d'indices."""
    cache = set(a_enlever)
    sorties = []
    for ids in fusions:
        sorties.append(fusionner(fiches, ids))
        cache.update(ids)
    for i, f in enumerate(fiches):
        if i not in cache:
            sorties.append(f.brut)
    with open(chemin, "w", encoding="utf-8", newline="") as fo:
        fo.write("\r\n".join(sorties) + "\r\n")
    return len(sorties)


# ================================================================================================ mails (IMAP)

SERVEURS = {
    "Gmail": ("imap.gmail.com", "Gmail : il faut un « mot de passe d'application » (Compte Google › Sécurité)."),
    "Outlook / Hotmail": ("outlook.office365.com", ""),
    "Yahoo": ("imap.mail.yahoo.com", "Yahoo : il faut un « mot de passe d'application »."),
    "Orange": ("imap.orange.fr", ""),
    "Free": ("imap.free.fr", ""),
    "La Poste": ("imap.laposte.net", ""),
    "SFR": ("imap.sfr.fr", ""),
    "Autre": ("", ""),
}

# 2.3.7 : mails à protéger (jamais proposés à la suppression), par catégorie demandée :
# administrations, banques, voyages et billets, santé, assurances, et services « assistance » / « service client ».
IMPORTANT = re.compile(
    # administrations
    r"(administration|service[- ]public|gouv|impots|impôts|dgfip|urssaf|ameli|cpam|caf\b|carsat|sécurité sociale|securite sociale|"
    r"retraite|pôle emploi|pole emploi|france travail|préfecture|prefecture|mairie|trésor public|tresor public|amende|antai|"
    # banques
    r"banque|bank|crédit|credit|caisse d'épargne|caisse d'epargne|bnp|société générale|societe generale|lcl\b|boursorama|revolut|"
    r"relevé|releve|virement|prélèvement|prelevement|"
    # factures, commandes, colis
    r"facture|invoice|reçu|recu|receipt|commande|order|colis|livraison|"
    # voyages et billets
    r"voyage|billet|ticket|e-ticket|eticket|boarding|embarquement|réservation|reservation|booking|\bvol\b|hôtel|hotel|"
    r"airline|air france|lufthansa|ryanair|easyjet|transavia|vueling|emirates|qatar|klm|sncf|trainline|flixbus|expedia|"
    # santé
    r"santé|sante|médecin|medecin|docteur|hôpital|hopital|laboratoire|ordonnance|doctolib|pharmac|résultat|resultat|"
    r"analyse|rendez-vous|\brdv\b|"
    # assurances
    r"assurance|assureur|mutuelle|axa|maif|macif|matmut|allianz|groupama|maaf|generali|sinistre|contrat|attestation|police|"
    # assistance et service client (les services qui écrivent pour un dossier)
    r"assistance|service client|service-client|customer service|support|"
    # sécurité et mots de passe
    r"mot de passe|password|code de sécurité|sécurité|verification|vérification|loyer|notaire|avocat)", re.I)


def est_important(de, sujet, perso=None):
    """2.3.8 : la liste de base (IMPORTANT) plus ce que l'utilisateur a ajouté dans « Ma liste protégée »."""
    texte = de + " " + sujet
    if IMPORTANT.search(texte):
        return True
    if not perso:
        return False
    bas = texte.lower()
    if any(m.lower() in bas for m in perso.get("mots", [])):
        return True
    return any(e in de.lower() for e in perso.get("expediteurs", []))


class Mails:
    def __init__(self):
        self.m = None
        self.corbeille = None

    def connecter(self, hote, adresse, mot_de_passe):
        import imaplib
        self.m = imaplib.IMAP4_SSL(hote, 993, timeout=60)
        self.m.login(adresse, mot_de_passe)
        self.corbeille = self._trouver_corbeille()

    def fermer(self):
        try:
            if self.m:
                self.m.logout()
        except Exception:
            pass

    def _trouver_corbeille(self):
        typ, lst = self.m.list()
        noms = []
        for l in lst or []:
            s = l.decode("utf-8", "replace") if isinstance(l, bytes) else str(l)
            mm = re.match(r'\((.*?)\)\s+"(.*?)"\s+(.*)$', s)
            if not mm:
                continue
            attrs, sep, nom = mm.group(1), mm.group(2), mm.group(3).strip().strip('"')
            if "\\Trash" in attrs:
                return nom
            noms.append(nom)
        for pref in ("[Gmail]/Trash", "[Gmail]/Corbeille", "Trash", "Deleted Items", "Deleted", "INBOX.Trash", "Corbeille", "Éléments supprimés"):
            for n in noms:
                if n.lower() == pref.lower():
                    return n
        return None

    def quota(self):
        try:
            typ, d = self.m.getquotaroot("INBOX")
            for x in d:
                s = x.decode() if isinstance(x, bytes) else str(x)
                mm = re.search(r"STORAGE (\d+) (\d+)", s)
                if mm:
                    return int(mm.group(1)) * 1024, int(mm.group(2)) * 1024
        except Exception:
            pass
        return None

    def scanner(self, travail, plus_vieux_que_jours=730, gros_octets=10 * 1024 * 1024, perso=None):
        """Lit seulement les en-têtes de la boîte de réception. Retourne {'newsletters': {expéditeur: [msg]}, 'gros': [...], 'vieux': [...], 'importants': nb}."""
        from email.header import decode_header, make_header
        from email.utils import parsedate_to_datetime
        self.m.select("INBOX", readonly=True)
        typ, d = self.m.uid("SEARCH", None, "ALL")
        uids = d[0].split() if d and d[0] else []
        res = {"newsletters": {}, "gros": [], "vieux": [], "importants": 0, "total": len(uids)}
        limite = time.time() - plus_vieux_que_jours * 86400
        for debut in range(0, len(uids), 300):
            if travail.est_arrete():
                break
            travail.avance(debut / max(1, len(uids)), "%d / %d" % (debut, len(uids)))
            lot = b",".join(uids[debut:debut + 300]).decode()
            typ, data = self.m.uid("FETCH", lot, "(RFC822.SIZE BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE LIST-UNSUBSCRIBE)])")
            for item in data:
                if not isinstance(item, tuple):
                    continue
                meta = item[0].decode("utf-8", "replace")
                mu = re.search(r"UID (\d+)", meta)
                ms = re.search(r"RFC822.SIZE (\d+)", meta)
                if not mu:
                    continue
                en = {}
                for ligne in re.split(r"\r?\n(?![ \t])", item[1].decode("utf-8", "replace")):
                    if ":" in ligne:
                        k, _, v = ligne.partition(":")
                        en[k.strip().lower()] = re.sub(r"\s+", " ", v).strip()

                def dec(s):
                    try:
                        return str(make_header(decode_header(s or "")))
                    except Exception:
                        return s or ""
                de, sujet = dec(en.get("from")), dec(en.get("subject"))
                try:
                    ts = parsedate_to_datetime(en.get("date", "")).timestamp()
                except Exception:
                    ts = time.time()
                msg = {"uid": mu.group(1), "de": de, "sujet": sujet, "taille": int(ms.group(1)) if ms else 0, "date": ts}
                if est_important(de, sujet, perso):
                    res["importants"] += 1
                    continue   # jamais proposé
                adresse = re.search(r"[\w.+-]+@[\w.-]+", de)
                exp = (adresse.group(0).lower() if adresse else de)
                if en.get("list-unsubscribe"):
                    res["newsletters"].setdefault(exp, []).append(msg)
                elif msg["taille"] >= gros_octets:
                    res["gros"].append(msg)
                elif ts < limite:
                    res["vieux"].append(msg)
        return res

    def lire(self, uid, max_car=20000):
        """2.2.6 : texte d'un mail, en lecture seule (BODY.PEEK : le mail n'est pas marqué « lu »). Retourne (texte, [pièces jointes])."""
        import email
        from email import policy
        self.m.select("INBOX", readonly=True)
        typ, data = self.m.uid("FETCH", str(uid), "(BODY.PEEK[])")
        brut = None
        for item in data or []:
            if isinstance(item, tuple):
                brut = item[1]
                break
        if not brut:
            return "", []
        msg = email.message_from_bytes(brut, policy=policy.default)
        textes, pj = [], []
        corps = msg.get_body(preferencelist=("plain", "html"))
        for part in msg.walk():
            nom = part.get_filename()
            if nom:
                pj.append(nom)
        if corps is not None:
            try:
                txt = corps.get_content()
            except Exception:
                txt = ""
            if corps.get_content_type() == "text/html":
                txt = re.sub(r"(?is)<(script|style).*?</\1>", " ", txt)
                txt = re.sub(r"(?i)<br\s*/?>|</p>|</div>|</tr>", "\n", txt)
                txt = re.sub(r"<[^>]+>", " ", txt)
            textes.append(txt)
        return "\n".join(textes).strip()[:max_car], pj

    def jeter(self, travail, uids):
        """Vers la corbeille DU COMPTE (récupérable). Si on ne trouve pas la corbeille, on ne fait rien."""
        if not self.corbeille:
            raise RuntimeError("Je ne trouve pas la corbeille de ce compte : je n'efface rien.")
        self.m.select("INBOX")
        n = 0
        for debut in range(0, len(uids), 100):
            if travail.est_arrete():
                break
            lot = ",".join(uids[debut:debut + 100])
            travail.avance(debut / max(1, len(uids)))
            typ, _ = self.m.uid("COPY", lot, '"%s"' % self.corbeille)
            if typ != "OK":
                raise RuntimeError("La copie vers la corbeille a échoué : je m'arrête.")
            self.m.uid("STORE", lot, "+FLAGS", "(\\Deleted)")
            self.m.expunge()
            n += len(uids[debut:debut + 100])
        return n


# ================================================================================================ mettre à l'abri (copie, jamais de suppression)

def _liste_a_copier(sources, destination):
    """[(source, cible, taille)] des fichiers à copier (nouveaux ou modifiés) + octets déjà à l'abri. Lecture seule."""
    paires = []
    for src in sources:
        if os.path.isfile(src):
            paires.append((src, os.path.join(destination, os.path.basename(os.path.dirname(src)) or "racine", os.path.basename(src))))
            continue
        base = os.path.basename(os.path.normpath(src)) or "racine"
        for r, dirs, fichiers in os.walk(src):
            for f in fichiers:
                p = os.path.join(r, f)
                paires.append((p, os.path.join(destination, base, os.path.relpath(p, src))))
    a_copier, deja = [], 0
    for p, cible in paires:
        try:
            st = os.stat(p)
        except OSError:
            continue
        try:
            sc = os.stat(cible)
            if sc.st_size == st.st_size and sc.st_mtime >= st.st_mtime - 2:
                deja += st.st_size
                continue
        except OSError:
            pass
        a_copier.append((p, cible, st.st_size))
    return a_copier, deja


def estimer_abri(sources, destination, arret=None):
    """Combien de place faut-il ? Retourne (nombre de fichiers, octets à copier, octets déjà à l'abri, place libre à destination)."""
    a_copier, deja = _liste_a_copier(sources, destination or os.path.join(maison(), "_inexistant_"))
    octets = sum(t for _, _, t in a_copier)
    libre = 0
    if destination:
        d = destination
        while d and not os.path.exists(d):
            nd = os.path.dirname(d)
            if nd == d:
                break
            d = nd
        try:
            libre = shutil.disk_usage(d).free
        except OSError:
            libre = 0
    return len(a_copier), octets, deja, libre


def meme_disque(a, b):
    try:
        return os.path.splitdrive(os.path.abspath(a))[0].lower() == os.path.splitdrive(os.path.abspath(b))[0].lower() if os.name == "nt" \
            else os.stat(a).st_dev == os.stat(b if os.path.exists(b) else os.path.dirname(b)).st_dev
    except OSError:
        return False


def mettre_a_l_abri(travail, sources, destination):
    """Copie les nouveaux fichiers ou ceux modifiés, puis RELIT la taille de chaque copie. Ne supprime rien.
    Vérifie la place avant et pendant. Retourne (copiés, octets, erreurs, manque) ; manque = octets qui n'ont pas tenu (0 si tout va bien)."""
    travail.avance(0.0, "Je calcule la place nécessaire…")
    a_copier, _ = _liste_a_copier(sources, destination)
    total_octets = sum(t for _, _, t in a_copier) or 1
    n = octets = erreurs = 0
    manque = 0
    fait = 0
    for p, cible, t in a_copier:
        if travail.est_arrete():
            break
        travail.avance(fait / total_octets, os.path.basename(p))
        try:
            os.makedirs(os.path.dirname(cible), exist_ok=True)
            libre = shutil.disk_usage(os.path.dirname(cible)).free
            if libre < t + 50 * 1024 * 1024:       # on garde 50 Mo de marge : on s'arrête proprement avant que le disque soit plein
                manque = sum(x for _, _, x in a_copier) - fait
                break
            shutil.copy2(p, cible)
            if os.path.getsize(cible) != t:
                erreurs += 1
                try:
                    os.remove(cible)
                except OSError:
                    pass
                continue
            n += 1
            octets += t
        except OSError:
            erreurs += 1
        fait += t
    return n, octets, erreurs, manque


# ================================================================================================ santé (même calcul que sur le téléphone)

def calculer_sante(reglages):
    """Note sur 100 et LA prochaine chose à faire. Retourne (note, gain, action, libellé). Mêmes parties que sur Android."""
    total, libre = disque()
    parts = []
    ratio = (libre / total) if total else 0.25
    # Sur un gros disque de PC, 25 % libres est irréaliste (930 Go -> 232 Go) : on donne tous les points à partir de
    # 15 % libres OU de 120 Go libres, le plus facile des deux.
    objectif = max(ratio / 0.15, libre / (120 * 1024 ** 3))
    p_place = int(40 * min(1.0, max(0.0, objectif)))
    parts.append((40 - p_place, "menage", "libère de la place avec le Ménage complet"))
    dossier = reglages.get("dossier_sauvegarde")
    derniere = reglages.get("derniere_sauvegarde", 0)
    if not dossier or not os.path.isdir(dossier):
        p_sauv, act, lib = 0, "dossier_sauvegarde", "choisis un dossier de sauvegarde"
    elif time.time() - derniere < 8 * 86400:
        p_sauv, act, lib = 20, "abri", ""
    else:
        p_sauv, act, lib = 10, "abri", "fais une sauvegarde de tes fichiers"
    parts.append((20 - p_sauv, act, lib))
    r = reglages.get("ratio_photos")
    p_ph = 10 if r is None else (15 if r < 0.02 else 8 if r < 0.10 else 0)
    parts.append((15 - p_ph, "photos", "trie tes photos (doublons, rafales, floues)"))
    j = reglages.get("junk_sur")
    p_j = 8 if j is None else (15 if j < 100 * 1024 ** 2 else 8 if j < 1024 ** 3 else 0)
    parts.append((15 - p_j, "inutiles", "nettoie les fichiers inutiles du PC"))
    q = reglages.get("quota_mail")
    if not reglages.get("mail_relie"):
        p_m, lib_m = 7, "relie ta boîte mail"
    elif q is None:
        p_m, lib_m = 7, "fais le ménage de ta boîte mail"
    else:
        p_m, lib_m = (10 if q < 0.7 else 5 if q < 0.9 else 0), "fais le ménage de ta boîte mail"
    parts.append((10 - p_m, "mails", lib_m))
    note = p_place + p_sauv + p_ph + p_j + p_m
    pire = max(parts, key=lambda x: x[0])
    if pire[0] <= 2:
        return note, 0, None, ""
    return note, pire[0], pire[1], pire[2]


# ================================================================================================ comparer deux dossiers (2.2.6)

def comparer_dossiers(a, b, travail=None):
    """Compare deux dossiers par chemin relatif et taille. Retourne (seulement_a, seulement_b, identiques, differents) en listes de chemins relatifs."""
    def liste(racine):
        out = {}
        for r, _dirs, fichiers in os.walk(racine):
            for f in fichiers:
                p = os.path.join(r, f)
                try:
                    out[os.path.relpath(p, racine)] = os.path.getsize(p)
                except OSError:
                    pass
        return out
    fa, fb = liste(a), liste(b)
    seul_a = sorted(k for k in fa if k not in fb)
    seul_b = sorted(k for k in fb if k not in fa)
    communs = [k for k in fa if k in fb]
    identiques = sorted(k for k in communs if fa[k] == fb[k])
    differents = sorted(k for k in communs if fa[k] != fb[k])
    return seul_a, seul_b, identiques, differents
