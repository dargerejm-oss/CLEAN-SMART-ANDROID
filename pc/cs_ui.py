# -*- coding: utf-8 -*-
"""CLEAN SMART PC : briques d'interface (couleurs, gros boutons, cartes, sablier, barre de progression, listes à cocher)."""
import os
import subprocess
import sys
import time
import tkinter as tk
from tkinter import font as tkfont

from cs_core import T, fmt_duree, fmt_octets, fmt_nombre, TXT

# couleurs reprises de l'appli Android
BLEU = "#0D47A1"
FOND = "#F4F6FB"
CARTE = "#FFFFFF"
CARTE2 = "#E9EDF7"
VERT = "#2E7D32"
VERT_CLAIR = "#DDEFDD"
ORANGE = "#EF6C00"
ROUGE = "#C62828"
VIOLET = "#6A1B9A"
TURQUOISE = "#00838F"
GRIS = "#5F6475"
TEXTE = "#1E2230"
BLANC = "#FFFFFF"

POLICE = "Segoe UI"


def police(taille=12, gras=False):
    return (POLICE, taille, "bold" if gras else "normal")


def ouvrir_fichier(chemin):
    try:
        if sys.platform.startswith("win"):
            os.startfile(chemin)   # noqa
        elif sys.platform == "darwin":
            subprocess.Popen(["open", chemin])
        else:
            subprocess.Popen(["xdg-open", chemin])
    except Exception:
        pass


def montrer_dans_dossier(chemin):
    try:
        if sys.platform.startswith("win"):
            subprocess.Popen(["explorer", "/select,", os.path.normpath(chemin)])
        else:
            ouvrir_fichier(os.path.dirname(chemin))
    except Exception:
        pass


# ------------------------------------------------------------------------------------------------ défilement

class Defilant(tk.Frame):
    """Un cadre qu'on fait défiler à la molette. Mettre le contenu dans `.interieur`."""

    def __init__(self, parent, fond=FOND):
        super().__init__(parent, bg=fond)
        self.canvas = tk.Canvas(self, bg=fond, highlightthickness=0)
        self.barre = tk.Scrollbar(self, orient="vertical", command=self.canvas.yview, width=30, elementborderwidth=2, troughcolor="#DDE3EF", bg="#8D93A8", activebackground="#5F6475")
        self.interieur = tk.Frame(self.canvas, bg=fond)
        self.fenetre = self.canvas.create_window((0, 0), window=self.interieur, anchor="nw")
        self.canvas.configure(yscrollcommand=self.barre.set)
        self.barre.pack(side="right", fill="y")
        self.canvas.pack(side="left", fill="both", expand=True)
        self.interieur.bind("<Configure>", lambda e: self.canvas.configure(scrollregion=self.canvas.bbox("all")))
        self.canvas.bind("<Configure>", lambda e: self.canvas.itemconfigure(self.fenetre, width=e.width))
        for w in (self.canvas, self.interieur, self.barre):   # 2.3.10 : la molette marche aussi sur l'ascenseur
            w.bind("<Enter>", self._lier)
            w.bind("<Leave>", self._delier)

    def _lier(self, _):
        self.canvas.bind_all("<MouseWheel>", self._molette)
        self.canvas.bind_all("<Button-4>", lambda e: self.canvas.yview_scroll(-3, "units"))
        self.canvas.bind_all("<Button-5>", lambda e: self.canvas.yview_scroll(3, "units"))

    def _delier(self, _):
        self.canvas.unbind_all("<MouseWheel>")
        self.canvas.unbind_all("<Button-4>")
        self.canvas.unbind_all("<Button-5>")

    def _molette(self, e):
        self.canvas.yview_scroll(int(-e.delta / 120) * 3 or (-3 if e.delta > 0 else 3), "units")

    def en_haut(self):
        self.canvas.yview_moveto(0)


# ------------------------------------------------------------------------------------------------ boutons et cartes

# ------------------------------------------------------------------------------------------------ émojis en couleur
# Tk (Windows) dessine les émojis en petits traits noirs. On les dessine donc nous-mêmes en couleur (Pillow + police Segoe UI Emoji).

_EMOJIS_BMP = set("✨✅⚠❓✏➕➖⏹⬆✉❌⭐❤☑✔")
_CACHE_ICONES = {}
_POLICE_EMOJI = []


def _separer(texte):
    """('📸 Photos') -> ('📸', 'Photos') ; sans émoji au début -> (None, texte)."""
    if not texte:
        return None, texte
    c = texte[0]
    if ord(c) >= 0x1F000 or c in _EMOJIS_BMP:
        i = 1
        while i < len(texte) and texte[i] in "\uFE0F\u200D":
            i += 1
        return texte[:i], texte[i:].lstrip()
    return None, texte


def _charger_police_emoji():
    if _POLICE_EMOJI:
        return _POLICE_EMOJI[0]
    from PIL import ImageFont
    essais = [(os.path.join(os.environ.get("WINDIR", "C:/Windows"), "Fonts", "seguiemj.ttf"), 128),
              ("/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf", 109)]
    for chemin, t in essais:
        try:
            if os.path.exists(chemin):
                _POLICE_EMOJI.append((ImageFont.truetype(chemin, t), t))
                return _POLICE_EMOJI[0]
        except Exception:
            pass
    _POLICE_EMOJI.append(None)
    return None


def icone(emoji, px):
    """Émoji en couleur, `px` pixels de haut ; None si la police couleur manque (on garde alors le texte)."""
    cle = (emoji, px)
    if cle in _CACHE_ICONES:
        return _CACHE_ICONES[cle]
    res = None
    try:
        from PIL import Image, ImageDraw, ImageTk
        f = _charger_police_emoji()
        if f:
            police_, t = f
            im = Image.new("RGBA", (t * 2, t * 2), (0, 0, 0, 0))
            ImageDraw.Draw(im).text((t // 2, t // 4), emoji, font=police_, embedded_color=True)
            box = im.getbbox()
            if box:
                im = im.crop(box)
                # si la police a dessiné l'émoji d'une seule couleur (pas de couleurs disponibles), on garde le texte
                couleurs = im.resize((24, 24)).getcolors(10000) or []
                teintes = {(r // 24, g // 24, b // 24) for _, (r, g, b, a) in couleurs if a > 128}
                if len(teintes) < 3:
                    _CACHE_ICONES[cle] = None
                    return None
                k = px / max(im.size)
                im = im.resize((max(1, int(im.width * k)), max(1, int(im.height * k))), Image.LANCZOS)
                res = ImageTk.PhotoImage(im)
    except Exception:
        res = None
    _CACHE_ICONES[cle] = res
    return res


def avec_icone(widget, texte, px=26, compound="left"):
    """Met `texte` sur le widget ; si il commence par un émoji, il est montré en couleur (image) à côté du texte."""
    em, reste = _separer(texte)
    img = icone(em, px) if em else None
    if img is not None:
        widget._icone = img
        tk.Label.configure(widget, image=img, text=(" " + reste) if (compound == "left" and reste) else reste, compound=compound)
    else:
        widget._icone = None
        tk.Label.configure(widget, image="", text=texte, compound="none")


class GrosBouton(tk.Label):
    """Gros bouton de couleur (un Label : les boutons ttk ignorent la couleur sous Windows)."""

    def __init__(self, parent, texte, commande, couleur=VIOLET, taille=15, actif=True, **kw):
        super().__init__(parent, text=texte, bg=couleur if actif else CARTE2, fg=BLANC if actif else GRIS,
                         font=police(taille, True), cursor="hand2" if actif else "arrow", pady=12, padx=14, wraplength=900, **kw)
        self._px = int(taille * 2.0)
        avec_icone(self, texte, self._px)
        self.couleur = couleur
        self.commande = commande
        self.actif = actif
        if actif:
            self.bind("<Button-1>", lambda e: self.commande())
            self.bind("<Enter>", lambda e: self.configure(bg=_assombrir(self.couleur)))
            self.bind("<Leave>", lambda e: self.configure(bg=self.couleur))

    def configure(self, cnf=None, **kw):
        if "text" in kw and hasattr(self, "_px"):
            t = kw.pop("text")
            avec_icone(self, t, self._px)
        return super().configure(cnf, **kw)

    def activer(self, oui):
        self.actif = oui
        self.configure(bg=self.couleur if oui else CARTE2, fg=BLANC if oui else GRIS, cursor="hand2" if oui else "arrow")
        self.unbind("<Button-1>")
        if oui:
            self.bind("<Button-1>", lambda e: self.commande())


def _assombrir(hexa, f=0.85):
    r, g, b = (int(hexa[i:i + 2], 16) for i in (1, 3, 5))
    return "#%02X%02X%02X" % (int(r * f), int(g * f), int(b * f))


def lien(parent, texte, commande, couleur=BLEU, taille=11, fond=None):
    l = tk.Label(parent, text=texte, fg=couleur, bg=fond or parent.cget("bg"), font=police(taille, True), cursor="hand2", anchor="w")
    avec_icone(l, texte, int(taille * 2.0))
    l.bind("<Button-1>", lambda e: commande())
    return l


def carte(parent, remplir=True, padx=0, pady=6):
    """Une carte blanche aux coins nets avec un liseré fin."""
    ext = tk.Frame(parent, bg=CARTE2)
    ext.pack(fill="x" if remplir else None, padx=padx, pady=pady)
    inter = tk.Frame(ext, bg=CARTE, padx=18, pady=14)
    inter.pack(fill="both", expand=True, padx=1, pady=1)
    return inter


def titre_section(parent, texte):
    tk.Label(parent, text=texte, bg=FOND, fg=GRIS, font=police(11, True), anchor="w").pack(fill="x", pady=(14, 2))


def ligne_info(parent, emoji, titre, sous="", commande=None, fond=CARTE):
    f = tk.Frame(parent, bg=fond, cursor="hand2" if commande else "arrow")
    f.pack(fill="x", pady=4)
    pastille = tk.Label(f, text=emoji, bg=CARTE2, font=(POLICE, 18), width=3, height=1)
    _im = icone(emoji, 30) if emoji else None
    if _im is not None:
        pastille.configure(image=_im, text="", width=54, height=42)
        pastille._icone = _im
    pastille.pack(side="left", padx=(0, 12))
    c = tk.Frame(f, bg=fond)
    c.pack(side="left", fill="x", expand=True)
    t1 = tk.Label(c, text=titre, bg=fond, fg=TEXTE, font=police(13, True), anchor="w", justify="left", wraplength=700)
    t1.pack(fill="x")
    t2 = None
    if sous:
        t2 = tk.Label(c, text=sous, bg=fond, fg=GRIS, font=police(11), anchor="w", justify="left", wraplength=700)
        t2.pack(fill="x")
    if commande:
        for w in (f, pastille, c, t1) + ((t2,) if t2 else ()):
            w.bind("<Button-1>", lambda e: commande())
        tk.Label(f, text="›", bg=fond, fg=GRIS, font=police(20, True)).pack(side="right")
    return f


# ------------------------------------------------------------------------------------------------ anneau de santé et camembert

def dessiner_anneau(canvas, x, y, r, fraction, couleur, epaisseur=14):
    canvas.create_oval(x - r, y - r, x + r, y + r, outline=CARTE2, width=epaisseur)
    if fraction > 0:
        canvas.create_arc(x - r, y - r, x + r, y + r, start=90, extent=-359.9 * min(1.0, fraction), style="arc",
                          outline=couleur, width=epaisseur)


def couleur_sable(p):
    """Rouge -> orange -> jaune -> vert foncé (comme le sablier de NETTOYAGE PRO)."""
    p = max(0.0, min(1.0, p))
    pts = [(0.0, (0xD3, 0x2F, 0x2F)), (0.34, (0xF5, 0x7C, 0x00)), (0.67, (0xF9, 0xC8, 0x25)), (1.0, (0x1B, 0x7A, 0x2E))]
    for (p1, c1), (p2, c2) in zip(pts, pts[1:]):
        if p <= p2:
            k = (p - p1) / (p2 - p1)
            return "#%02X%02X%02X" % tuple(int(c1[i] + (c2[i] - c1[i]) * k) for i in range(3))
    return "#1B7A2E"


def couleur_note(note):
    return couleur_sable(note / 100.0)


# ------------------------------------------------------------------------------------------------ sablier 3D + barre

class Sablier(tk.Label):
    """Le sablier 3D de l'appli Android (même dessin, mêmes couleurs, même mouvement) : verre avec reflets, socles en bois,
    sable qui passe du rouge au vert, filet et grains qui tombent, léger balancement permanent et deux grands balancements à la fin.
    Dessiné en haute définition (Pillow) puis réduit : bords lisses, et le sable reste TOUJOURS dans le verre (découpé à la forme des ampoules)."""

    BASE_L, BASE_H = 150.0, 220.0
    SUR = 2          # dessin 2 fois plus fin, puis réduit

    def __init__(self, parent, taille=170, fond=CARTE):
        self.largeur = int(taille * 150 / 220)
        self.hauteur = int(taille)
        super().__init__(parent, bg=fond, bd=0, highlightthickness=0, width=self.largeur, height=self.hauteur)
        self.fond = fond
        self.p = 0.0
        self.vivant = True
        self.t0 = time.time()
        self.t_fini = None
        self._img = None
        self._fixes = None
        self.bind("<Destroy>", self._detruit)
        self._actif = True
        self._boucle()

    # ---------------------------------------------------------------- interface
    def dessiner(self, p, vivant=True):
        self.p = max(0.0, min(1.0, p))
        self.vivant = vivant
        if self.p >= 1.0 and self.t_fini is None:
            self.t_fini = time.time()
        if self.p < 1.0:
            self.t_fini = None

    def _detruit(self, e):
        if e.widget is self:
            self._actif = False

    def _boucle(self):
        if not self._actif:
            return
        try:
            self._rendre()
        except Exception:
            try:
                import traceback
                from cs_core import dossier_donnees
                with open(os.path.join(dossier_donnees(), "erreurs.txt"), "a", encoding="utf-8") as f:
                    f.write(time.strftime("%Y-%m-%d %H:%M:%S ") + traceback.format_exc() + "\n")
            except Exception:
                pass
        self.after(40, self._boucle)

    # ---------------------------------------------------------------- dessin
    def _preparer(self, K):
        """Formes et dégradés qui ne bougent jamais (calculés une fois)."""
        from PIL import Image, ImageDraw
        import numpy as np
        W, H = int(150 * K), int(220 * K)

        def cubique(p0, p1, p2, p3, n=24):
            return [((1 - t) ** 3 * p0[0] + 3 * (1 - t) ** 2 * t * p1[0] + 3 * (1 - t) * t * t * p2[0] + t ** 3 * p3[0],
                     (1 - t) ** 3 * p0[1] + 3 * (1 - t) ** 2 * t * p1[1] + 3 * (1 - t) * t * t * p2[1] + t ** 3 * p3[1])
                    for t in [i / n for i in range(n + 1)]]

        haut = [(30, 28), (120, 28)] + cubique((120, 28), (120, 70), (88, 92), (80, 110))[1:] + [(70, 110)] + \
               cubique((70, 110), (62, 92), (30, 70), (30, 28))[1:]
        bas = [(70, 110), (80, 110)] + cubique((80, 110), (88, 128), (120, 150), (120, 192))[1:] + [(30, 192)] + \
              cubique((30, 192), (30, 150), (62, 128), (70, 110))[1:]

        def masque(pts):
            m = Image.new("L", (W, H), 0)
            ImageDraw.Draw(m).polygon([(x * K, y * K) for x, y in pts], fill=255)
            return m

        f = {"K": K, "W": W, "H": H, "haut": haut, "bas": bas, "m_haut": masque(haut), "m_bas": masque(bas), "cubique": cubique}

        # reflet doux sur le sable (radial blanc .45 -> transparent, centre (55,60), rayon 120)
        ys, xs = np.mgrid[0:H, 0:W]
        d = np.sqrt((xs - 55 * K) ** 2 + (ys - 60 * K) ** 2) / (120 * K)
        a = np.clip(1 - d, 0, 1) * 0.45
        refl = np.zeros((H, W, 4), np.uint8)
        refl[..., :3] = 255
        refl[..., 3] = (a * 255).astype(np.uint8)
        f["reflet"] = Image.fromarray(refl, "RGBA")

        # verre : dégradé horizontal blanc .75 / bleu clair / bleu / blanc .6
        stops = [(0.0, (255, 255, 255, 191)), (1 / 3, (0xCF, 0xE9, 0xF5, 0x40)), (2 / 3, (0x9F, 0xD0, 0xE8, 0x2E)), (1.0, (255, 255, 255, 153))]
        col = np.zeros((W, 4), np.float32)
        for i in range(W):
            t = i / max(1, W - 1)
            for (t1, c1), (t2, c2) in zip(stops, stops[1:]):
                if t <= t2:
                    k = (t - t1) / (t2 - t1)
                    col[i] = [c1[j] + (c2[j] - c1[j]) * k for j in range(4)]
                    break
        verre = np.repeat(col[None, :, :], H, axis=0).astype(np.uint8)
        f["verre"] = Image.fromarray(verre, "RGBA")
        return f

    @staticmethod
    def _bois(K, x0, y0, x1, y1):
        """Rectangle arrondi en bois (dégradé vertical A1672F -> 7B4A1D -> 4E2C0E)."""
        from PIL import Image, ImageDraw
        import numpy as np
        w, h = int((x1 - x0) * K), int((y1 - y0) * K)
        cols = [(0xA1, 0x67, 0x2F), (0x7B, 0x4A, 0x1D), (0x4E, 0x2C, 0x0E)]
        arr = np.zeros((h, w, 4), np.uint8)
        for j in range(h):
            t = j / max(1, h - 1) * 2
            i = min(int(t), 1)
            k = t - i
            c = [cols[i][q] + (cols[i + 1][q] - cols[i][q]) * k for q in range(3)]
            arr[j, :, :3] = c
        arr[..., 3] = 255
        im = Image.fromarray(arr, "RGBA")
        m = Image.new("L", (w, h), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, w - 1, h - 1], radius=int(6 * K), fill=255)
        im.putalpha(m)
        return im

    def _statiques(self, K):
        """Calques qui ne changent jamais : le fond (ombre + socle du bas) et l'avant (verre, contour, reflets, socle du haut)."""
        from PIL import Image, ImageDraw, ImageChops
        f = self._fixes
        W, H = f["W"], f["H"]
        bois_bas = self._bois(K, 16, 196, 134, 212)
        bois_haut = self._bois(K, 18, 14, 132, 30)
        fond = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(fond).ellipse([13 * K, 205 * K, 137 * K, 219 * K], fill=(0, 0, 0, 56))
        fond.alpha_composite(bois_bas, (int(16 * K), int(196 * K)))
        avant = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        for nom in ("haut", "bas"):
            v = f["verre"].copy()
            v.putalpha(ImageChops.multiply(v.getchannel("A"), f["m_" + nom]))
            avant = Image.alpha_composite(avant, v)
        trait = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        dt = ImageDraw.Draw(trait)
        for nom in ("haut", "bas"):
            pts = [(x * K, y * K) for x, y in f[nom]]
            dt.line(pts + [pts[0]], fill=(0x8F, 0xB9, 0xCC, 255), width=max(1, int(2.5 * K)), joint="curve")
        avant = Image.alpha_composite(avant, trait)
        cub = f["cubique"]
        refl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        dr = ImageDraw.Draw(refl)
        for pts, al, ep in ((cub((40, 36), (42, 66), (60, 84), (66, 104)), 191, 5), (cub((40, 184), (42, 160), (52, 148), (58, 138)), 115, 4)):
            P = [(x * K, y * K) for x, y in pts]
            dr.line(P, fill=(255, 255, 255, al), width=int(ep * K), joint="curve")
            r = ep * K / 2
            for (x, y) in (P[0], P[-1]):
                dr.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, al))
        avant = Image.alpha_composite(avant, refl)
        avant.alpha_composite(bois_haut, (int(18 * K), int(14 * K)))
        lis = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        dl = ImageDraw.Draw(lis)
        dl.rounded_rectangle([18 * K, 14 * K, 132 * K, 18 * K], radius=int(2 * K), fill=(255, 255, 255, 64))
        dl.rounded_rectangle([16 * K, 196 * K, 134 * K, 200 * K], radius=int(2 * K), fill=(255, 255, 255, 64))
        avant = Image.alpha_composite(avant, lis)
        f["fond"], f["avant"] = fond, avant

    def _sable(self, K, p, couleur):
        """Le sable (haut + bas), découpé à la forme du verre. Gardé en mémoire tant que l'avancement ne change pas d'un demi-pour-cent."""
        from PIL import Image, ImageDraw, ImageChops
        f = self._fixes
        W, H = f["W"], f["H"]
        cle = (round(p * 200), couleur)
        if f.get("sable_cle") == cle:
            return f["sable_img"]
        rgb = tuple(int(couleur[i:i + 2], 16) for i in (1, 3, 5))
        res = Image.new("RGBA", (W, H), (0, 0, 0, 0))

        def sable_dans(masque_verre, forme_fn):
            nonlocal res
            zone = Image.new("L", (W, H), 0)
            forme_fn(ImageDraw.Draw(zone))
            zone = ImageChops.multiply(zone, masque_verre)         # le sable ne sort jamais du verre
            calque = Image.new("RGBA", (W, H), (0, 0, 0, 0))
            calque.paste(Image.new("RGBA", (W, H), rgb + (255,)), (0, 0), zone)
            rf = f["reflet"].copy()
            rf.putalpha(ImageChops.multiply(rf.getchannel("A"), zone))
            res = Image.alpha_composite(Image.alpha_composite(res, calque), rf)

        h = 82.0 * (1 - p)
        if h > 0.5:
            sable_dans(f["m_haut"], lambda d: d.rectangle([20 * K, (110 - h) * K, 130 * K, 110 * K], fill=255))
        if p > 0.005:
            def tas(d):
                y = 192 - 58 * p
                bas_y = 192 - 70 * p - 6
                ts = [i / 16 for i in range(17)]
                pts = [(20, 192), (130, 192), (130, y)]
                pts += [((1 - t) ** 2 * 130 + 2 * (1 - t) * t * 100 + t * t * 75, (1 - t) ** 2 * y + 2 * (1 - t) * t * y + t * t * bas_y) for t in ts]
                pts += [((1 - t) ** 2 * 75 + 2 * (1 - t) * t * 50 + t * t * 20, (1 - t) ** 2 * bas_y + 2 * (1 - t) * t * y + t * t * y) for t in ts]
                d.polygon([(x * K, yy * K) for x, yy in pts], fill=255)
            sable_dans(f["m_bas"], tas)
        f["sable_cle"], f["sable_img"] = cle, res
        return res

    def _rendre(self):
        from PIL import Image, ImageDraw, ImageTk
        import math
        K = self.SUR * self.largeur / 150.0
        if self._fixes is None or self._fixes["K"] != K:
            self._fixes = self._preparer(K)
            self._statiques(K)
        f = self._fixes
        W, H = f["W"], f["H"]
        p = self.p
        now = time.time()
        ms = (now - self.t0) * 1000.0
        ph = (ms % 1400.0) / 1400.0
        couleur = couleur_sable(p)
        rgb = tuple(int(couleur[i:i + 2], 16) for i in (1, 3, 5))

        img = f["fond"].copy()
        img.alpha_composite(self._sable(K, p, couleur))
        if p < 1.0:    # filet (pointillés qui défilent) et grains qui tombent, par-dessus le sable
            fil = Image.new("RGBA", (W, H), (0, 0, 0, 0))
            d = ImageDraw.Draw(fil)
            fond = 192 - 70 * p - 6
            y = 108 - ph * 7
            while y < fond:
                ya, yb = max(y, 108), min(y + 3, fond)
                if yb > ya:
                    d.rectangle([(75 - 1.3) * K, ya * K, (75 + 1.3) * K, yb * K], fill=rgb + (255,))
                y += 7
            for i in range(7):
                ff = (ph + i / 7.0) % 1.0
                yy = 112 + (fond - 112) * ff * ff
                xx = 75 + math.sin(i * 2.1 + ff * 6) * 1.4
                al = int(255 * (1 - 0.4 * ff * ff))
                r = 2.1 * K
                d.ellipse([xx * K - r, yy * K - r, xx * K + r, yy * K + r], fill=rgb + (al,))
            img.alpha_composite(fil)
        img.alpha_composite(f["avant"])

        # balancement : léger en permanence + grand à la fin (2 fois)
        angle = 2.5 * math.sin(ms / 450.0)
        if self.t_fini is not None:
            t = (now - self.t_fini) * 1000.0
            seg = [(300, 0, -8), (400, -8, 8), (300, 8, 0)] * 2
            for dur, a0, a1 in seg:
                if t < dur:
                    angle += a0 + (a1 - a0) * (t / dur)
                    break
                t -= dur
        if abs(angle) > 0.05:
            img = img.rotate(angle, resample=Image.BILINEAR, center=(W / 2, H / 2))
        img = img.resize((self.largeur, self.hauteur), Image.BILINEAR if self.SUR <= 2 else Image.LANCZOS)
        fondrgb = tuple(int(self.fond[i:i + 2], 16) for i in (1, 3, 5)) if self.fond.startswith("#") else (255, 255, 255)
        sortie = Image.new("RGBA", img.size, fondrgb + (255,))
        sortie.alpha_composite(img)
        self._img = ImageTk.PhotoImage(sortie.convert("RGB"))
        self.configure(image=self._img)


class BarreProgres(tk.Canvas):
    """Grosse barre : bleue pendant le travail, verte à la fin, avec le pourcentage au milieu."""

    def __init__(self, parent, hauteur=46, fond=CARTE):
        super().__init__(parent, height=hauteur, bg=fond, highlightthickness=0)
        self.hauteur = hauteur

    def dessiner(self, p, fini=False):
        self.delete("all")
        w = self.winfo_width() or 600
        h = self.hauteur
        self.create_rectangle(0, 0, w, h, fill=CARTE2, outline="")
        couleur = VERT if fini else BLEU
        self.create_rectangle(0, 0, w * max(0.0, min(1.0, p)), h, fill=couleur, outline="")
        self.create_text(w / 2, h / 2, text="%d %%" % round(p * 100), font=police(16, True), fill=BLANC if p > 0.5 else TEXTE)


# ------------------------------------------------------------------------------------------------ avancement (travail long)

def bip(app):
    try:
        import winsound
        winsound.MessageBeep(winsound.MB_ICONASTERISK)
    except Exception:
        try:
            app.bell()
        except Exception:
            pass


def au_premier_plan(app):
    try:
        app.deiconify()
        app.lift()
        app.attributes("-topmost", True)
        app.after(600, lambda: app.attributes("-topmost", False))
        app.focus_force()
    except Exception:
        pass


class Avancement(tk.Frame):
    """Écran d'un travail en cours : sablier, grosse barre (bleue puis verte), pourcentage, temps écoulé / restant,
    dernières nouvelles, bouton STOP. À la fin : grand bandeau vert « TERMINÉ », bip, fenêtre au premier plan, puis `apres(travail)`."""

    def __init__(self, app, parent, travail, apres, attente_fin=1.4, titre=None):
        super().__init__(parent, bg=FOND)
        self.app, self.travail, self.apres = app, travail, apres
        self.attente_fin = attente_fin
        self.suite_lancee = False
        c = carte(self, pady=14)
        _t = tk.Label(c, text="", bg=CARTE, fg=BLEU, font=police(20, True))
        avec_icone(_t, titre or travail.titre, 36)
        _t.pack(anchor="w")
        ligne = tk.Frame(c, bg=CARTE)
        ligne.pack(fill="x", pady=10)
        self.sablier = Sablier(ligne)
        self.sablier.pack(side="left", padx=(0, 20))
        d = tk.Frame(ligne, bg=CARTE)
        d.pack(side="left", fill="both", expand=True)
        self.msg = tk.Label(d, text="", bg=CARTE, fg=TEXTE, font=police(13, True), anchor="w", justify="left", wraplength=700)
        self.msg.pack(fill="x")
        self.barre = BarreProgres(d)
        self.barre.pack(fill="x", pady=10)
        self.temps = tk.Label(d, text="", bg=CARTE, fg=GRIS, font=police(12), anchor="w")
        self.temps.pack(fill="x")
        self.nouvelles = tk.Label(d, text="", bg=CARTE, fg=GRIS, font=police(11), anchor="w", justify="left")
        self.nouvelles.pack(fill="x", pady=(8, 0))
        self.bandeau = tk.Label(c, text="", bg=CARTE, fg=BLANC, font=police(34, True))
        self.stop = GrosBouton(c, T("⏹ STOP"), self.arreter, ROUGE, taille=15)
        self.stop.pack(fill="x", pady=(10, 0))
        self.fini_affiche = False
        self.tourner()

    def arreter(self):
        self.travail.arreter()
        self.stop.activer(False)
        self.stop.configure(text=T("Je m'arrête…"))

    def tourner(self):
        t = self.travail
        if not self.winfo_exists():
            return
        if not t.fini:
            self.msg.configure(text=t.msg or "")
            self.barre.dessiner(t.p)
            self.sablier.dessiner(t.p)
            r = t.reste()
            self.temps.configure(text=T("Temps écoulé : %1", fmt_duree(t.ecoule())) + "     " +
                                 (T("Temps restant : %1", fmt_duree(r)) if r is not None else T("Temps restant : calcul…")))
            self.nouvelles.configure(text="\n".join(t.nouvelles[-4:]))
            self.after(100, self.tourner)
            return
        if not self.fini_affiche:
            self.fini_affiche = True
            self.stop.pack_forget()
            self.barre.dessiner(1.0 if not t.est_arrete() else t.p, fini=not t.est_arrete())
            self.sablier.dessiner(1.0 if not t.est_arrete() else t.p, vivant=False)
            self.temps.configure(text=T("Temps écoulé : %1", fmt_duree(t.ecoule())))
            if t.erreur:
                self.msg.configure(text=T("Un souci est arrivé :") + " " + t.erreur.splitlines()[0], fg=ROUGE)
                self.bandeau.configure(text="⚠  " + T("Souci"), bg=ROUGE)
            elif t.est_arrete():
                self.bandeau.configure(text="⏹  " + T("ARRÊTÉ"), bg=ORANGE)
            else:
                self.bandeau.configure(text="✓  " + T("TERMINÉ"), bg=VERT)
            self.bandeau.pack(fill="x", pady=(14, 0), ipady=10)
            bip(self.app)
            au_premier_plan(self.app)
            self.after(int(self.attente_fin * 1000), self.suite)

    def suite(self):
        if self.suite_lancee or not self.winfo_exists():
            return
        self.suite_lancee = True
        self.apres(self.travail)


# ------------------------------------------------------------------------------------------------ fenêtre de résumé

def fenetre_resume(app, titre, lignes, bouton=None):
    """Petite fenêtre « résumé » : bandeau vert TERMINÉ puis ce qui a été fait (combien, d'où, vers où)."""
    w = tk.Toplevel(app)
    w.title(titre)
    w.configure(bg=FOND)
    w.transient(app)
    tk.Label(w, text="✓  " + T("TERMINÉ"), bg=VERT, fg=BLANC, font=police(28, True)).pack(fill="x", ipady=10)
    corps = tk.Frame(w, bg=FOND, padx=24, pady=16)
    corps.pack(fill="both", expand=True)
    tk.Label(corps, text=titre, bg=FOND, fg=BLEU, font=police(17, True), anchor="w").pack(fill="x", pady=(0, 8))
    for l in lignes:
        tk.Label(corps, text=l, bg=FOND, fg=TEXTE, font=police(13), anchor="w", justify="left", wraplength=640).pack(fill="x", pady=3)
    GrosBouton(corps, bouton or T("✓ C'est bon"), w.destroy, VERT).pack(fill="x", pady=(14, 0))
    w.update_idletasks()
    largeur = max(560, w.winfo_reqwidth())
    w.geometry("%dx%d+%d+%d" % (largeur, w.winfo_reqheight(), app.winfo_x() + 80, app.winfo_y() + 80))
    w.grab_set()
    w.lift()
    return w


def barre_tout(parent, cocher, decocher, fond=None):
    """Deux boutons « Tout cocher » / « Tout décocher » pour les listes de choix (2.2.5)."""
    f = tk.Frame(parent, bg=fond or FOND, padx=14, pady=6)
    for texte, cmd in ((T("☑️ Tout cocher"), cocher), (T("⬜ Tout décocher"), decocher)):
        b = tk.Label(f, text=texte, bg=BLEU, fg=BLANC, font=police(12, True), cursor="hand2", padx=14, pady=6)
        b.bind("<Button-1>", lambda e, c=cmd: c())
        b.pack(side="left", padx=(0, 10))
    return f


# ------------------------------------------------------------------------------------------------ choix de fichiers à cocher

def fenetre_choix(app, titre, sous_titre, elements, coches_par_defaut, texte_bouton, quand_valide, detail=None, avertissement=None):
    """Liste de fichiers à cocher. elements : [(clé, nom, dossier, taille, date, info)]. Double-clic = ouvrir.
    `quand_valide(liste_des_cles_cochees)` est appelé quand on touche le gros bouton rouge."""
    w = tk.Toplevel(app)
    w.title(titre)
    w.configure(bg=FOND)
    w.transient(app)
    sw, sh = app.winfo_screenwidth(), app.winfo_screenheight()
    w.geometry("%dx%d+%d+%d" % (min(1100, int(sw * 0.8)), int(sh * 0.8), int(sw * 0.1), int(sh * 0.08)))
    tete = tk.Frame(w, bg=BLEU, padx=16, pady=12)
    tete.pack(fill="x")
    tk.Label(tete, text=titre, bg=BLEU, fg=BLANC, font=police(16, True), anchor="w", wraplength=900, justify="left").pack(fill="x")
    tk.Label(tete, text=sous_titre, bg=BLEU, fg="#DDE6FF", font=police(11), anchor="w", wraplength=900, justify="left").pack(fill="x")
    if avertissement:
        tk.Label(tete, text=avertissement, bg=BLEU, fg="#FFE0B2", font=police(10), anchor="w", wraplength=900, justify="left").pack(fill="x")
    etat = {k[0]: tk.BooleanVar(value=coches_par_defaut) for k in elements}
    compteur = tk.Label(tete, text="", bg=BLEU, fg=BLANC, font=police(11, True), anchor="w")
    compteur.pack(fill="x")

    def tout(val):
        for v in etat.values():
            v.set(val)
        maj()
    barre_tout(w, lambda: tout(True), lambda: tout(False)).pack(fill="x")
    bas = tk.Frame(w, bg=FOND, padx=14, pady=10)
    bas.pack(side="bottom", fill="x")
    zone = Defilant(w)
    zone.pack(fill="both", expand=True)
    bouton = GrosBouton(bas, "", lambda: valider(), ROUGE)
    bouton.pack(fill="x")
    tk.Label(bas, text=T("Annuler, ne rien supprimer"), bg=FOND, fg=GRIS, font=police(11, True), cursor="hand2").pack(pady=(8, 0))
    bas.winfo_children()[-1].bind("<Button-1>", lambda e: w.destroy())

    def maj(*_):
        n = sum(1 for v in etat.values() if v.get())
        taille = sum(e[3] for e in elements if etat[e[0]].get())
        compteur.configure(text=T("%1 sur %2 · %3", fmt_nombre(n), fmt_nombre(len(elements)), fmt_octets(taille)))
        bouton.configure(text=texte_bouton(n) if callable(texte_bouton) else texte_bouton)
        bouton.activer(n > 0)

    def valider():
        cles = [k for k, v in etat.items() if v.get()]
        if not cles:
            return
        w.destroy()
        quand_valide(cles)

    for (cle, nom, dossier, taille, date, info) in elements[:1500]:
        ligne = tk.Frame(zone.interieur, bg=CARTE, padx=10, pady=6, cursor="hand2")
        ligne.pack(fill="x", padx=10, pady=2)
        cb = tk.Checkbutton(ligne, variable=etat[cle], bg=CARTE, activebackground=CARTE, command=maj,
                            selectcolor="#FFFFFF", font=police(14))
        cb.pack(side="right")
        c = tk.Frame(ligne, bg=CARTE)
        c.pack(side="left", fill="x", expand=True)
        tk.Label(c, text=nom, bg=CARTE, fg=TEXTE, font=police(12, True), anchor="w").pack(fill="x")
        tk.Label(c, text=dossier + (("  ·  " + info) if info else ""), bg=CARTE, fg=GRIS, font=police(10), anchor="w").pack(fill="x")
        tk.Label(c, text="%s · %s" % (fmt_octets(taille), date), bg=CARTE, fg=GRIS, font=police(10), anchor="w").pack(fill="x")
        for wd in [ligne, c] + list(c.winfo_children()):
            wd.bind("<Double-Button-1>", lambda e, k=cle: (detail or ouvrir_fichier)(k))
    if len(elements) > 1500:
        tk.Label(zone.interieur, text=T("… et %1 autres (les plus gros sont montrés en premier)", fmt_nombre(len(elements) - 1500)),
                 bg=FOND, fg=GRIS, font=police(11)).pack(pady=8)
    maj()
    w.grab_set()
    return w
