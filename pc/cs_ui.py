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
BLEU = "#1F4599"
FOND = "#F3F4FA"
CARTE = "#FFFFFF"
CARTE2 = "#E9ECF6"
VERT = "#2F7D32"
VERT_CLAIR = "#DDEFDD"
ORANGE = "#EF6C00"
ROUGE = "#B3342F"
VIOLET = "#7B3FA0"
TURQUOISE = "#00897B"
GRIS = "#5F6578"
TEXTE = "#1B1F33"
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
        self.barre = tk.Scrollbar(self, orient="vertical", command=self.canvas.yview, width=18)
        self.interieur = tk.Frame(self.canvas, bg=fond)
        self.fenetre = self.canvas.create_window((0, 0), window=self.interieur, anchor="nw")
        self.canvas.configure(yscrollcommand=self.barre.set)
        self.barre.pack(side="right", fill="y")
        self.canvas.pack(side="left", fill="both", expand=True)
        self.interieur.bind("<Configure>", lambda e: self.canvas.configure(scrollregion=self.canvas.bbox("all")))
        self.canvas.bind("<Configure>", lambda e: self.canvas.itemconfigure(self.fenetre, width=e.width))
        for w in (self.canvas, self.interieur):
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

class GrosBouton(tk.Label):
    """Gros bouton de couleur (un Label : les boutons ttk ignorent la couleur sous Windows)."""

    def __init__(self, parent, texte, commande, couleur=VIOLET, taille=15, actif=True, **kw):
        super().__init__(parent, text=texte, bg=couleur if actif else CARTE2, fg=BLANC if actif else GRIS,
                         font=police(taille, True), cursor="hand2" if actif else "arrow", pady=12, padx=14, wraplength=900, **kw)
        self.couleur = couleur
        self.commande = commande
        self.actif = actif
        if actif:
            self.bind("<Button-1>", lambda e: self.commande())
            self.bind("<Enter>", lambda e: self.configure(bg=_assombrir(self.couleur)))
            self.bind("<Leave>", lambda e: self.configure(bg=self.couleur))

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

class Sablier(tk.Canvas):
    """Un sablier qui se vide : le sable change de couleur avec l'avancement, des grains tombent en continu."""

    def __init__(self, parent, taille=170, fond=CARTE):
        super().__init__(parent, width=taille * 0.75, height=taille, bg=fond, highlightthickness=0)
        self.h = taille
        self.w = taille * 0.75
        self.p = 0.0
        self.t0 = time.time()

    def dessiner(self, p, vivant=True):
        self.delete("all")
        w, h = self.w, self.h
        cx = w / 2
        haut, bas = 10, h - 10
        mid = h / 2
        gauche, droite = 14, w - 14
        col = couleur_sable(p)
        # verre (reflet clair)
        self.create_polygon(gauche, haut, droite, haut, cx + 6, mid, droite, bas, gauche, bas, cx - 6, mid, fill="#EAF2FB", outline="#5C7A99", width=3)
        # sable du haut : triangle qui rétrécit
        reste = 1 - p
        if reste > 0.01:
            hh = (mid - haut - 6) * reste
            y0 = mid - 6 - hh
            demi = (droite - gauche) / 2 * (1 - (mid - 6 - y0) / (mid - haut) * 0.92)
            self.create_polygon(cx - demi, y0, cx + demi, y0, cx + 4, mid - 6, cx - 4, mid - 6, fill=col, outline="")
        # sable du bas : tas qui monte
        if p > 0.01:
            hb = (bas - mid - 6) * p
            y1 = bas - hb
            demi = (droite - gauche) / 2 * (hb / (bas - mid) * 0.9 + 0.1)
            self.create_polygon(cx - (droite - gauche) / 2 + 4, bas - 2, cx + (droite - gauche) / 2 - 4, bas - 2, cx + demi, y1, cx - demi, y1, fill=col, outline="")
        # filet de grains
        if vivant and p < 1:
            t = (time.time() - self.t0) * 6
            for k in range(5):
                y = mid - 4 + ((t + k * 7) % 28) * ((bas - mid - 10) * p + 6) / 28
                self.create_oval(cx - 2, y, cx + 2, y + 4, fill=col, outline="")
        # reflet
        self.create_line(gauche + 8, haut + 10, gauche + 8, mid - 14, fill="#FFFFFF", width=3)
        # socles
        self.create_rectangle(gauche - 6, haut - 8, droite + 6, haut, fill="#6D4C41", outline="")
        self.create_rectangle(gauche - 6, bas, droite + 6, bas + 8, fill="#6D4C41", outline="")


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
        tk.Label(c, text=titre or travail.titre, bg=CARTE, fg=BLEU, font=police(20, True)).pack(anchor="w")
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
