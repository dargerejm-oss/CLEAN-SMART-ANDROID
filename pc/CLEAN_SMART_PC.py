# -*- coding: utf-8 -*-
"""CLEAN SMART PC : le même esprit que l'appli du téléphone, sur Windows.

Un anneau de santé, un conseil, un gros bouton vert « Ménage complet », « Mettre à l'abri ce qui compte »,
et quelques outils : photos, fichiers inutiles, doublons, caches, mails, contacts.
Jamais de suppression directe : corbeille de Windows (fichiers), corbeille du compte (mails), nouveau fichier .vcf (contacts).
"""
import json
import os
import sys
import threading
import time
import tkinter as tk
import webbrowser
from tkinter import filedialog, ttk

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import cs_core as C
import cs_scan as S
from cs_core import T, fmt_octets, fmt_nombre, pluriel, TXT
from cs_ui import (Avancement, Defilant, GrosBouton, carte, dessiner_anneau, couleur_note, fenetre_choix, fenetre_resume,
                   ligne_info, lien, police, titre_section, ouvrir_fichier, avec_icone)
import cs_ui as U


def adresse_contact(reglages):
    """L'adresse « Un souci ? Écris-moi » n'est pas écrite dans le programme : elle vient des réglages (contact_mail) ou de CLEAN_SMART_CONTACT."""
    return reglages.get("contact_mail") or os.environ.get("CLEAN_SMART_CONTACT") or ""


class _Resultat:
    """Enveloppe un résultat déjà calculé, pour réafficher un écran sans relancer l'analyse (2.3.14)."""
    def __init__(self, resultat):
        self.resultat = resultat


class App(tk.Tk):
    def __init__(self):
        super().__init__()
        self.reglages = C.Reglages()
        if self.reglages.get("proteges") is None:   # 2.2.6 : Bureau et Documents protégés par défaut
            try:
                d_ = S.dossiers_utilisateur()
                self.reglages.set("proteges", [d_["bureau"], d_["documents"]])
            except Exception:
                pass
        TXT.choisir(self.reglages.get("langue", "auto"))
        self.title("CLEAN SMART PC " + C.VERSION)
        self.configure(bg=U.FOND)
        sw, sh = self.winfo_screenwidth(), self.winfo_screenheight()
        largeur = min(1100, int(sw * 0.96))
        self.geometry("%dx%d+%d+%d" % (largeur, min(780, int(sh * 0.9)), max(0, (sw - largeur) // 2), 10))
        self.minsize(760, 520)
        self.mails = None
        self.maj = None
        self.libere_session = 0
        self.ecran_courant = None
        self._tete()
        self.zone = tk.Frame(self, bg=U.FOND)
        self.zone.pack(fill="both", expand=True)
        threading.Thread(target=self._chercher_maj, daemon=True).start()
        self.protocol("WM_DELETE_WINDOW", self._quitter)
        self.accueil()

    # ------------------------------------------------------------------ cadre commun

    def _tete(self):
        self.tete = tk.Frame(self, bg=U.BLEU, height=64)
        self.tete.pack(fill="x")
        self.tete.pack_propagate(False)
        self.btn_retour = tk.Label(self.tete, text="‹ " + T("Retour"), bg=U.BLEU, fg="white", font=police(14, True), cursor="hand2", padx=18)
        self.btn_retour.bind("<Button-1>", lambda e: self.accueil())
        self.titre = tk.Label(self.tete, text="CLEAN SMART", bg=U.BLEU, fg="white", font=police(22, True), compound="left")
        self.titre.place(relx=0.5, rely=0.5, anchor="center")
        aide = tk.Label(self.tete, text="❓", bg=U.BLEU, fg="#FF8A80", font=police(20, True), cursor="hand2", padx=16)
        aide.pack(side="right")
        aide.bind("<Button-1>", lambda e: self.aide())

    def _quitter(self):
        try:
            if self.mails:
                self.mails.fermer()
        except Exception:
            pass
        self.destroy()

    def nouvel_ecran(self, titre="CLEAN SMART", retour=True):
        for w in self.zone.winfo_children():
            w.destroy()
        avec_icone(self.titre, titre, 36)
        if retour:
            self.btn_retour.configure(text="‹ " + T("Retour"))
            self.btn_retour.place(x=0, rely=0.5, anchor="w")
        else:
            self.btn_retour.place_forget()
        d = Defilant(self.zone)
        d.pack(fill="both", expand=True)
        corps = tk.Frame(d.interieur, bg=U.FOND)
        corps.pack(fill="both", expand=True, padx=24, pady=14)
        if getattr(self, "menage_etape", None):
            self._barre_menage(corps)
        elif titre in self._sections():
            texte, couleur = self._sections()[titre]
            self._banniere(corps, titre, texte, couleur)
        return corps

    def _sections(self):
        """Texte et couleur de l'en-tête de chaque écran, comme sur l'Android (clés traduites)."""
        return {
            T("📸 Photos"): (T("Doublons, rafales, photos ratées, captures : tu choisis ce qui part."), U.ORANGE),
            T("🧽 Fichiers inutiles"): (T("Fichiers temporaires, téléchargements anciens, corbeille : la liste est montrée avant."), U.TURQUOISE),
            T("👯 Doublons de fichiers"): (T("Fichiers identiques : un seul exemplaire est gardé."), U.VIOLET),
            T("🧊 Vider les caches"): (T("Caches des navigateurs et des applis : sans risque."), "#2D62B8"),
            T("✉️ Mails"): (T("Newsletters, gros mails, vieux mails : les mails importants ne sont jamais touchés."), U.ROUGE),
            T("📇 Contacts"): (T("Doublons et fiches vides : un fichier de sauvegarde est créé avant."), "#5D6B82"),
            T("📈 Mon historique"): (T("Ce que Clean Smart a libéré, mois par mois."), U.BLEU),
            T("📊 Où part ma place ?"): (T("Qui prend la place sur ton PC."), U.BLEU),
            T("🛟 Mettre à l'abri ce qui compte"): (T("Copie tes photos et tes mails importants ailleurs, avant tout nettoyage."), "#1565C0"),
            T("🔍 Comparer deux dossiers"): (T("Ce qui est dans l'un et pas dans l'autre. Rien n'est modifié."), U.BLEU),
            T("🔎 Que contient « Autres » ?"): (T("Le détail de la place prise par « Autres »."), U.BLEU),
            T("🛡️ Ma liste protégée"): (T("Ce qui ne sera jamais touché : tu ajoutes et retires ici."), U.VERT),
        }

    def _banniere(self, corps, titre, texte, couleur):
        """Bandeau coloré en haut de l'écran, comme les en-têtes de l'Android."""
        b = tk.Frame(corps, bg=couleur)
        b.pack(fill="x", pady=(0, 12))
        tk.Label(b, text=titre, bg=couleur, fg="white", font=police(20, True), anchor="w").pack(fill="x", padx=16, pady=(12, 0))
        tk.Label(b, text=texte, bg=couleur, fg="white", font=police(12), anchor="w", justify="left",
                 wraplength=880).pack(fill="x", padx=16, pady=(4, 12))

    def lancer(self, titre, fonction, args, apres, attente_fin=1.4):
        """Écran d'avancement + travail dans un fil ; `apres(travail)` quand c'est fini (bandeau TERMINÉ affiché d'abord)."""
        for w in self.zone.winfo_children():
            w.destroy()
        avec_icone(self.titre, titre, 36)
        self.btn_retour.place_forget()
        t = C.Travail(titre)
        cadre = tk.Frame(self.zone, bg=U.FOND, padx=24, pady=14)
        cadre.pack(fill="both", expand=True)
        Avancement(self, cadre, t, apres, attente_fin=attente_fin).pack(fill="both", expand=True)
        t.lancer(fonction, *args)
        return t

    def resume(self, titre, lignes, ensuite=None):
        w = fenetre_resume(self, titre, lignes)
        self.wait_window(w)
        (ensuite or self.accueil)()

    def message(self, titre, texte, ensuite=None):
        corps = self.nouvel_ecran(titre, retour=ensuite is None)
        c = carte(corps)
        tk.Label(c, text=texte, bg=U.CARTE, fg=U.TEXTE, font=police(14), justify="left", anchor="w", wraplength=900).pack(fill="x")
        GrosBouton(c, T("✓ C'est bon"), ensuite or self.accueil, U.VERT).pack(fill="x", pady=(14, 0))

    def aide(self):
        fenetre_resume(self, T("Comment ça marche"), [
            T("Rien n'est supprimé directement : les fichiers vont à la corbeille de Windows, les mails à la corbeille de ton compte."),
            T("Seuls les caches (navigateurs, fichiers temporaires) sont effacés, et la liste est montrée d'abord."),
            T("« Mettre à l'abri » copie tes fichiers sur un disque externe ou une clé, sans rien supprimer."),
            T("Les dossiers mis à l'abri sont protégés : aucun nettoyage ne les touche."),
        ], bouton=T("✓ C'est bon"))

    # ------------------------------------------------------------------ accueil

    def lancer_pc_disque(self):
        """Ouvre PC & DISQUE PRO (logiciel séparé pour le système, le disque et le démarrage).
        Le chemin est demandé une seule fois, puis mémorisé dans les réglages."""
        import subprocess
        chemin = self.reglages.get("chemin_pc_disque") or ""
        if not chemin or not os.path.exists(chemin):
            chemin = filedialog.askopenfilename(
                title=T("Où est PC_DISQUE_PRO ?"),
                filetypes=[(T("PC & DISQUE PRO"), "PC_DISQUE_PRO.py PC_DISQUE_PRO.exe"), (T("Tous les fichiers"), "*.*")])
            if not chemin:
                return
            self.reglages.set("chemin_pc_disque", chemin)
            self.reglages.sauver()
        try:
            if chemin.lower().endswith(".py"):
                exe = sys.executable
                pyw = exe.replace("python.exe", "pythonw.exe")
                if os.path.exists(pyw):
                    exe = pyw
                subprocess.Popen([exe, chemin], cwd=os.path.dirname(chemin))
            else:
                os.startfile(chemin)
        except Exception as e:
            self.message(T("PC & DISQUE PRO"), T("Impossible de l'ouvrir : %1", str(e)), ensuite=self.accueil)

    def accueil(self):
        """Accueil calqué sur l'Android : la carte santé, le gros bouton vert, « Mettre à l'abri », « Plus d'outils » replié."""
        self.ecran_courant = "accueil"
        self.menage_etape = None
        corps = self.nouvel_ecran("CLEAN SMART", retour=False)
        if self.maj:
            b = tk.Label(corps, text="⬆  " + T("Une nouvelle version est disponible (%1) : touche ici pour la télécharger.", self.maj[0]),
                         bg=U.ORANGE, fg="white", font=police(13, True), cursor="hand2", pady=10)
            b.pack(fill="x", pady=(0, 8))
            b.bind("<Button-1>", lambda e: webbrowser.open(self.maj[1]))
        note, gain, action, libelle = S.calculer_sante(self.reglages)
        couleur = couleur_note(note)
        c = carte(corps, pady=4)
        ligne = tk.Frame(c, bg=U.CARTE)
        ligne.pack(fill="x")
        cv = tk.Canvas(ligne, width=170, height=170, bg=U.CARTE, highlightthickness=0)
        cv.pack(side="left", padx=(0, 22))
        dessiner_anneau(cv, 85, 85, 70, note / 100.0, couleur, 14)
        cv.create_text(85, 78, text=str(note), font=police(40, True), fill=couleur)
        cv.create_text(85, 120, text="/ 100", font=police(12), fill=U.GRIS)
        d = tk.Frame(ligne, bg=U.CARTE)
        d.pack(side="left", fill="x", expand=True)
        etat = T("En pleine forme") if note >= 80 else T("Correct, mais peut mieux faire") if note >= 55 else T("Il a besoin d'un bon ménage")
        tk.Label(d, text=etat, bg=U.CARTE, fg=couleur, font=police(19, True), anchor="w").pack(fill="x")
        total, libre = S.disque()
        tk.Label(d, text=T("%1 libres sur %2", fmt_octets(libre), fmt_octets(total)), bg=U.CARTE, fg=U.TEXTE,
                 font=police(14, True), anchor="w").pack(fill="x", pady=(2, 0))
        lib = int(self.reglages.get("libere_total", 0))
        if lib > 0:
            tk.Label(d, text="🎉 " + T("%1 libérés au total", fmt_octets(lib)), bg=U.CARTE, fg=U.VERT,
                     font=police(13, True), anchor="w").pack(fill="x")
        lien(d, T("📊 Où part ma place ?"), self.place, taille=13).pack(fill="x", pady=(6, 0))
        lien(d, T("📈 Mon historique"), self.historique, taille=13).pack(fill="x")
        if action:
            suite = {"menage": self.menage_complet, "dossier_sauvegarde": self.abri, "abri": self.abri, "photos": self.photos,
                     "inutiles": self.inutiles, "mails": self.mails_ecran}[action]
            b = tk.Label(c, text=T("👉 +%1 points : %2", gain, T(libelle)), bg=U.ORANGE, fg="white", font=police(13, True),
                         cursor="hand2", pady=10)
            b.pack(fill="x", pady=(12, 0))
            b.bind("<Button-1>", lambda e: suite())
        elif note >= 95:
            tk.Label(c, text=T("✅ Tout est parfait"), bg=U.CARTE, fg=U.VERT, font=police(13, True)).pack(pady=(10, 0))
        # le gros bouton vert : même rôle que sur l'Android
        GrosBouton(corps, T("✨ Ménage complet"), self.menage_complet, U.VERT, taille=24).pack(fill="x", pady=(12, 0), ipady=10)
        GrosBouton(corps, T("⚡ Fais tout pour moi"), self.fais_tout, U.BLEU, taille=16).pack(fill="x", pady=(8, 0), ipady=6)
        tk.Label(corps, text=T("Fichiers, photos et mails : je te guide, un écran après l'autre"), bg=U.FOND, fg=U.GRIS,
                 font=police(11)).pack(pady=(4, 8))
        GrosBouton(corps, T("🛟 Mettre à l'abri ce qui compte"), self.abri, U.BLEU, taille=16).pack(fill="x")
        tk.Label(corps, text=T("Choisis tes photos et tes mails à protéger, même des autres applis."), bg=U.FOND, fg=U.GRIS,
                 font=police(11)).pack(pady=(4, 4))
        nb_annul = len((self.reglages.get("journal_corbeille") or {}).get("entrees") or [])
        if nb_annul:
            lien(corps, T("↩️ Annuler ce que je viens de faire (%1 fichiers)", fmt_nombre(nb_annul)), self.annuler_dernier,
                 couleur=U.ROUGE, taille=12).pack(fill="x", pady=(0, 6))
        # « Plus d'outils » : replié par défaut, comme sur l'Android
        plus = carte(corps, pady=6)
        if not getattr(self, "plus_ouvert", False):
            ligne_info(plus, "🧰", T("Plus d'outils"), T("Photos, fichiers, mails, contacts, outils Windows…"),
                       commande=self.basculer_plus)
        else:
            outils = [("📸", T("Photos"), T("Doublons, rafales, floues"), self.photos),
                      ("🧹", T("Fichiers inutiles"), T("Corbeille, téléchargements, fichiers temporaires"), self.inutiles),
                      ("👯", T("Doublons de fichiers"), T("Fichiers identiques à supprimer"), self.doublons),
                      ("🧊", T("Vider les caches"), T("Navigateurs, applis, Windows"), self.caches),
                      ("✉️", T("Mails"), T("Trier, protéger"), self.mails_ecran),
                      ("📇", T("Contacts"), T("Doublons et fiches vides"), self.contacts),
                      ("🔍", T("Comparer deux dossiers"), T("Ce qui manque dans l'un ou l'autre"), self.comparer),
                      ("🛡️", T("Ma liste protégée"), T("Ce qui ne sera jamais touché"), self.ma_liste),
                      ("🖥️", T("PC & DISQUE PRO"), T("Système, disque, démarrage"), self.lancer_pc_disque)]
            for em, nom, sous, cmd in outils:
                ligne_info(plus, em, nom, sous, commande=cmd)
            lien(plus, T("Replier ▲"), self.basculer_plus, couleur=U.GRIS, taille=12).pack(fill="x", pady=(6, 2))
        # un souci ? message déjà prêt, comme l'Android
        contact = adresse_contact(self.reglages)
        if contact:
            lien(corps, T("💬 Un souci ? Écris-moi"),
                 lambda: webbrowser.open("mailto:" + contact + "?subject=Clean Smart PC " + C.VERSION),
                 couleur=U.GRIS, taille=12).pack(pady=(14, 0))
        # pied : langue + version
        pied = tk.Frame(corps, bg=U.FOND)
        pied.pack(fill="x", pady=(14, 4))
        tk.Label(pied, text="🌐", bg=U.FOND, font=police(14)).pack(side="left")
        self.choix_langue = ttk.Combobox(pied, state="readonly", width=16, values=[C.NOMS[k] for k in C.CODES], font=police(11))
        cur = self.reglages.get("langue", "auto")
        self.choix_langue.set(C.NOMS.get(TXT.code if cur == "auto" else cur, "Français"))
        self.choix_langue.pack(side="left", padx=8)
        self.choix_langue.bind("<<ComboboxSelected>>", self._changer_langue)
        tk.Label(pied, text="v" + C.VERSION, bg=U.FOND, fg=U.GRIS, font=police(10)).pack(side="right", padx=14)

    def ma_liste(self):
        """2.3.8 : « Ma liste protégée » : ce qui ne sera jamais touché par un nettoyage, modifiable ici."""
        corps = self.nouvel_ecran(T("🛡️ Ma liste protégée"))
        tk.Label(corps, text=T("Tout ce qui est ici ne sera jamais touché par un nettoyage, même avec « Ménage complet »."),
                 bg=U.FOND, fg=U.GRIS, font=police(11), wraplength=860, justify="left").pack(anchor="w", pady=(0, 4))
        c = carte(corps, pady=6)
        pdf = tk.BooleanVar(value=self.reglages.get("proteger_pdf", True))

        def cocher_pdf():
            self.reglages.set("proteger_pdf", pdf.get())
        tk.Checkbutton(c, text=T("📄 Tous les PDF (contrats, factures, billets, attestations)"), variable=pdf, command=cocher_pdf,
                       bg=U.CARTE, activebackground=U.CARTE, font=police(12), selectcolor="white").pack(anchor="w", padx=14, pady=10)
        self._liste_protegee(corps, T("🛟 Dossiers protégés"), "proteges", T("➕ Ajouter un dossier"), dossier=True)
        self._liste_protegee(corps, T("🔤 Mots dans un mail"), "mots_proteges", T("➕ Ajouter un mot"))
        self._liste_protegee(corps, T("👤 Expéditeurs"), "expediteurs_proteges", T("➕ Ajouter une adresse ou un nom"))
        tk.Label(corps, text=T("Les mails des administrations, banques, voyages, santé et assurances sont déjà protégés : cette liste s'y ajoute."),
                 bg=U.FOND, fg=U.GRIS, font=police(10), wraplength=860, justify="left").pack(anchor="w", pady=(10, 0))

    def _liste_protegee(self, corps, titre, cle, bouton, dossier=False):
        """Une liste modifiable : ajouter, retirer la sélection."""
        U.titre_section(corps, titre)
        c = carte(corps, pady=2)
        liste = tk.Listbox(c, height=4, font=police(12), selectmode="extended")
        liste.pack(fill="x", padx=14, pady=(10, 4))
        for v in self.reglages.get(cle) or []:
            liste.insert("end", v)
        entree = None
        if not dossier:
            entree = tk.Entry(c, font=police(12))
            entree.pack(fill="x", padx=14, pady=4)
            entree.bind("<Return>", lambda e: ajouter())

        def ajouter():
            if dossier:
                v = filedialog.askdirectory(title=titre, parent=self) or ""
            else:
                v = entree.get().strip()
            if not v:
                return
            vals = list(self.reglages.get(cle) or [])
            if v not in vals:
                vals.append(v)
                self.reglages.set(cle, vals)
            self.ma_liste()

        def retirer():
            sel = set(liste.curselection())
            if not sel:
                return
            vals = [v for i, v in enumerate(self.reglages.get(cle) or []) if i not in sel]
            self.reglages.set(cle, vals)
            self.ma_liste()
        lien(c, bouton, ajouter, couleur=U.VERT, taille=12).pack(anchor="w", padx=14, pady=(0, 4))
        lien(c, T("✖ Retirer la sélection"), retirer, couleur=U.ROUGE, taille=12).pack(anchor="w", padx=14, pady=(0, 10))

    def basculer_plus(self):
        self.plus_ouvert = not getattr(self, "plus_ouvert", False)
        self.accueil()

    def _changer_langue(self, _):
        nom = self.choix_langue.get()
        code = next((k for k, v in C.NOMS.items() if v == nom), "fr")
        self.reglages.set("langue", code)
        TXT.choisir(code)
        self.accueil()

    # ------------------------------------------------------------------ mise à jour

    def _chercher_maj(self):
        try:
            import urllib.request
            req = urllib.request.Request("https://api.github.com/repos/%s/releases?per_page=30" % C.DEPOT,
                                         headers={"User-Agent": "CleanSmartPC"})
            with urllib.request.urlopen(req, timeout=10) as r:
                data = json.load(r)

            def num(v):
                return tuple(int(x) for x in v.split(".") if x.isdigit())
            meilleur = None
            for rel in data:
                tag = rel.get("tag_name", "")
                if tag.startswith("pc-2") and not rel.get("prerelease"):
                    v = tag[3:]
                    if num(v) > num(C.VERSION) and (meilleur is None or num(v) > num(meilleur[0])):
                        meilleur = (v, rel.get("html_url"))
            if meilleur:
                self.maj = meilleur
                self.after(0, lambda: self.ecran_courant == "accueil" and self.accueil())
        except Exception:
            pass

    # ------------------------------------------------------------------ où part ma place

    LIBELLES = {"photos": "📸 Photos", "videos": "🎞️ Vidéos", "musique": "🎵 Musiques et audio", "documents": "📄 Documents",
                "telechargements": "📥 Téléchargements", "bureau": "🖥️ Bureau", "applis": "🧩 Applis et caches", "autres": "Autres (documents, système…)"}
    COULEURS = {"photos": U.ORANGE, "videos": U.VIOLET, "musique": U.TURQUOISE, "documents": "#2D62B8", "telechargements": U.ROUGE,
                "bureau": "#5D6B82", "applis": "#8E6A00", "autres": "#8D93A8"}

    def place(self):
        self.lancer(T("📊 Où part ma place ?"), lambda t: S.mesurer_place(t), (), self._place_resultat, attente_fin=0.6)

    def _place_resultat(self, t):
        if t.erreur or not t.resultat:
            return self.accueil()
        r = t.resultat
        corps = self.nouvel_ecran(T("📊 Où part ma place ?"))
        c = carte(corps)
        cv = tk.Canvas(c, width=210, height=210, bg=U.CARTE, highlightthickness=0)
        cv.pack(side="left", padx=(0, 24))
        debut = 90.0
        total = max(1, r["total"])
        for cle, octets in r["lignes"]:
            ang = 360.0 * octets / total
            if ang > 0.4:
                cv.create_arc(15, 15, 195, 195, start=debut, extent=-ang, style="arc", outline=self.COULEURS[cle], width=26)
                debut -= ang
        pct = round(100.0 * r["utilise"] / total)
        cv.create_text(105, 95, text="%d %%" % pct, font=police(30, True), fill=U.TEXTE)
        cv.create_text(105, 128, text=T("utilisé"), font=police(13), fill=U.GRIS)
        d = tk.Frame(c, bg=U.CARTE)
        d.pack(side="left", fill="x", expand=True)
        tk.Label(d, text=T("%1 utilisés sur %2", fmt_octets(r["utilise"]), fmt_octets(r["total"])), bg=U.CARTE, fg=U.TEXTE, font=police(15, True), anchor="w").pack(fill="x")
        tk.Label(d, text=T("%1 libres", fmt_octets(r["libre"])), bg=U.CARTE, fg=U.VERT, font=police(15, True), anchor="w").pack(fill="x")
        tk.Label(d, text=T("Touche une ligne pour la nettoyer. Ici, on regarde seulement : rien n'est modifié."), bg=U.CARTE, fg=U.GRIS,
                 font=police(11), anchor="w", justify="left", wraplength=560).pack(fill="x", pady=(8, 0))
        cible = {"photos": self.photos, "videos": self.doublons, "musique": self.doublons, "documents": self.doublons,
                 "telechargements": self.inutiles, "bureau": self.doublons, "applis": self.caches, "autres": self.autres_detail}
        plus = max(1, max(o for _, o in r["lignes"]))
        for cle, octets in r["lignes"]:
            cm = cible[cle]
            c2 = carte(corps, pady=3)
            f = tk.Frame(c2, bg=U.CARTE, cursor="hand2" if cm else "arrow")
            f.pack(fill="x")
            tk.Label(f, text=T(self.LIBELLES[cle]), bg=U.CARTE, fg=U.TEXTE, font=police(14, True), anchor="w").pack(side="left")
            if cm:
                tk.Label(f, text=T("Voir le détail ›") if cle == "autres" else T("Nettoyer ›"), bg=U.CARTE, fg=U.BLEU, font=police(12, True)).pack(side="right")
            tk.Label(f, text=fmt_octets(octets), bg=U.CARTE, fg=U.GRIS, font=police(13, True)).pack(side="right", padx=14)
            barre = tk.Canvas(c2, height=12, bg=U.CARTE, highlightthickness=0)
            barre.pack(fill="x", pady=(6, 0))
            barre.bind("<Configure>", lambda e, b=barre, o=octets, k=cle: (b.delete("all"), b.create_rectangle(0, 0, e.width, 12, fill=U.CARTE2, outline=""),
                                                                           b.create_rectangle(0, 0, e.width * o / plus, 12, fill=self.COULEURS[k], outline="")))
            if cm:
                for w in (c2, f) + tuple(f.winfo_children()):
                    w.bind("<Button-1>", lambda e, cm=cm: cm())

    def autres_detail(self):
        self.lancer(T("🔎 Que contient « Autres » ?"), lambda t: S.detailler_autres(t), (), self._autres_resultat, attente_fin=0.5)

    def _autres_resultat(self, t):
        liste = t.resultat
        if t.erreur or liste is None:
            return self.place()
        corps = self.nouvel_ecran(T("🔎 Que contient « Autres » ?"))
        c = carte(corps)
        tk.Label(c, text=T("Voici les plus gros dossiers qui ne sont ni tes photos, ni tes vidéos, ni tes documents. Je ne supprime RIEN ici : ouvre un dossier pour voir ce qu'il contient."),
                 bg=U.CARTE, fg=U.GRIS, font=police(12), anchor="w", justify="left", wraplength=900).pack(fill="x")
        if not liste:
            tk.Label(c, text=T("Aucun gros dossier trouvé : le reste est fait de très nombreux petits fichiers système."), bg=U.CARTE, fg=U.TEXTE,
                     font=police(13), anchor="w", wraplength=900, justify="left").pack(fill="x", pady=8)
        for chemin, octets, expl in liste:
            c2 = carte(corps, pady=3)
            f = tk.Frame(c2, bg=U.CARTE)
            f.pack(fill="x")
            tk.Label(f, text=chemin, bg=U.CARTE, fg=U.TEXTE, font=police(13, True), anchor="w").pack(side="left")
            tk.Label(f, text=fmt_octets(octets), bg=U.CARTE, fg=U.ROUGE, font=police(14, True)).pack(side="right")
            tk.Label(c2, text=T(expl), bg=U.CARTE, fg=U.GRIS, font=police(11), anchor="w", justify="left", wraplength=900).pack(fill="x")

            def ouvrir(p=chemin):
                try:
                    os.startfile(p) if os.name == "nt" else None
                except Exception:
                    pass
            lien(c2, T("📂 Ouvrir ce dossier"), ouvrir).pack(anchor="w", pady=(4, 0))

    # ------------------------------------------------------------------ historique

    def historique(self):
        """2.2.6 : histogramme des 6 derniers mois (une barre par mois, valeur au-dessus)."""
        h = self.reglages.get("historique", {}) or {}
        corps = self.nouvel_ecran(T("📈 Mon historique"))
        c = carte(corps)
        if not h:
            tk.Label(c, text=T("Rien de libéré pour l'instant : lance un ménage !"), bg=U.CARTE, fg=U.GRIS, font=police(13), anchor="w").pack(fill="x")
        else:
            tk.Label(c, text=T("Place libérée, mois par mois (6 derniers mois)"), bg=U.CARTE, fg=U.TEXTE, font=police(13, True), anchor="w").pack(fill="x", pady=(0, 6))
            annees = time.localtime().tm_year, time.localtime().tm_mon
            cles = []
            y, m = annees
            for _ in range(6):
                cles.append("%04d-%02d" % (y, m))
                m -= 1
                if m == 0:
                    m, y = 12, y - 1
            cles.reverse()
            valeurs = [int(h.get(k, 0)) for k in cles]
            maxi = max(valeurs) or 1
            larg, haut = 820, 300
            cv = tk.Canvas(c, width=larg, height=haut + 60, bg=U.CARTE, highlightthickness=0)
            cv.pack(fill="x", padx=10, pady=8)
            espace = larg / 6.0
            for i, (k, v) in enumerate(zip(cles, valeurs)):
                x0 = i * espace + espace * 0.22
                x1 = (i + 1) * espace - espace * 0.22
                hauteur = (v / maxi) * (haut - 30) if v else 2
                y0 = haut - hauteur
                cv.create_rectangle(x0, y0, x1, haut, fill=U.VERT if v else "#D9DDE8", outline="")
                cv.create_text((x0 + x1) / 2, y0 - 10, text=fmt_octets(v) if v else "0", fill=U.TEXTE, font=police(11, True))
                mm, aa = k[5:7], k[0:4]
                cv.create_text((x0 + x1) / 2, haut + 18, text="%s/%s" % (mm, aa[2:]), fill=U.GRIS, font=police(11))
            total = sum(int(v) for v in h.values())
            tk.Label(c, text=T("Total depuis le début : %1", fmt_octets(total)), bg=U.CARTE, fg=U.TEXTE, font=police(13, True), anchor="w").pack(fill="x", pady=(6, 0))
        GrosBouton(corps, T("✓ Terminé"), self.accueil, U.VERT).pack(fill="x", pady=(14, 0))

    # ------------------------------------------------------------------ caches

    def caches(self, ensuite=None, auto=False):
        ensuite = ensuite or self.accueil
        self.lancer(T("🧊 Vider les caches"), lambda t: S.mesurer_caches(t), (), lambda t: self._caches_liste(t, ensuite, auto), attente_fin=0.5)

    def _caches_liste(self, t, ensuite, auto):
        liste = t.resultat or []
        if not liste:
            return self.message(T("🧊 Vider les caches"), T("Rien à vider : tes caches sont déjà légers."), ensuite)
        etat = {}
        if auto:   # Ménage complet : le sans-risque part tout seul, on dit ce qui est vidé
            return self._caches_vider(liste, ensuite)
        corps = self.nouvel_ecran(T("🧊 Vider les caches"))
        c = carte(corps)
        tk.Label(c, text=T("Les navigateurs et Windows refont ces fichiers tout seuls. Je ne touche à aucun de tes documents."),
                 bg=U.CARTE, fg=U.GRIS, font=police(12), anchor="w", justify="left", wraplength=900).pack(fill="x", pady=(0, 8))
        barre = U.barre_tout(c, lambda: [v.set(True) for v in etat.values()], lambda: [v.set(False) for v in etat.values()], fond=U.CARTE)
        barre.pack(fill="x", pady=(0, 4))
        for cle, nom, octets, chemins in liste:
            v = tk.BooleanVar(value=True)
            etat[cle] = v
            f = tk.Frame(c, bg=U.CARTE)
            f.pack(fill="x", pady=3)
            tk.Checkbutton(f, variable=v, bg=U.CARTE, activebackground=U.CARTE, selectcolor="white").pack(side="left")
            tk.Label(f, text=T(nom), bg=U.CARTE, fg=U.TEXTE, font=police(13, True)).pack(side="left")
            tk.Label(f, text=fmt_octets(octets), bg=U.CARTE, fg=U.GRIS, font=police(13, True)).pack(side="right")
        total = sum(o for _, _, o, _ in liste)
        tk.Label(c, text=T("Un programme ouvert garde ses fichiers : ferme tes navigateurs avant pour tout vider."), bg=U.CARTE, fg=U.ORANGE,
                 font=police(11), anchor="w").pack(fill="x", pady=(8, 0))
        GrosBouton(c, T("🧊 Vider ces caches (%1)", fmt_octets(total)),
                   lambda: self._caches_vider([x for x in liste if etat[x[0]].get()], ensuite), U.VERT).pack(fill="x", pady=(12, 0))

    def _caches_vider(self, choix, ensuite):
        noms = [T(n) for _, n, _, _ in choix]

        def fin(t):
            octets = t.resultat or 0
            C.noter_libere(self.reglages, octets)
            self.libere_session += octets
            self.resume(T("🧊 Caches vidés"), [T("Place gagnée : %1", fmt_octets(octets))] + [("• " + n) for n in noms], ensuite)
        self.lancer(T("🧊 Je vide les caches"), S.vider_caches, (choix,), fin)

    # ------------------------------------------------------------------ fichiers inutiles

    def inutiles(self, ensuite=None):
        ensuite = ensuite or self.accueil
        self.lancer(T("🧽 Fichiers inutiles"), S.chercher_inutiles, (self.reglages,), lambda t: self._inutiles_liste(t, ensuite), attente_fin=0.5)

    def _inutiles_liste(self, t, ensuite):
        groupes = t.resultat or []
        sur = sum(g.taille for g in groupes if g.cle in ("tmp", "install", "vieux"))
        self.reglages.set("junk_sur", sur)
        if not groupes:
            return self.message(T("🧽 Fichiers inutiles"), T("Rien d'inutile trouvé : ton PC est propre."), ensuite)
        corps = self.nouvel_ecran(T("🧽 Fichiers inutiles"))
        # comme l'Android : une tuile colorée par groupe (touche pour voir et choisir)
        couleurs = [U.TURQUOISE, U.ORANGE, U.VIOLET, U.BLEU, U.ROUGE, "#5D6B82"]
        grille = tk.Frame(corps, bg=U.FOND)
        grille.pack(fill="x")
        for i, g in enumerate(groupes):
            t = tk.Label(grille, text="%s\n%s\n%s · %s\n%s" % (g.emoji, T(g.titre), pluriel(len(g.fichiers), "fichier"),
                                                          fmt_octets(g.taille), T(g.explication)),
                         bg=couleurs[i % len(couleurs)], fg="white", font=police(13, True), cursor="hand2", pady=14,
                         wraplength=380, justify="center")
            t.grid(row=i // 2, column=i % 2, sticky="nsew", padx=5, pady=5)
            t.bind("<Button-1>", lambda e, g=g: self._choisir_fichiers(g, ensuite))
        for k in range(2):
            grille.grid_columnconfigure(k, weight=1, uniform="inutile")
        GrosBouton(corps, T("✓ Terminé"), ensuite, U.VERT).pack(fill="x", pady=(14, 0))

    def _choisir_fichiers(self, g, ensuite):
        elements = [(f.chemin, os.path.basename(f.chemin), os.path.dirname(f.chemin), f.taille, time.strftime("%d/%m/%Y", time.localtime(f.date)), "")
                    for f in g.fichiers]
        fenetre_choix(self, g.emoji + "  " + T(g.titre), T("Touche un fichier pour l'ouvrir. Décoche ceux à garder."), elements, g.defaut_a_jeter,
                      lambda n: T("🗑️ Mettre %1 à la corbeille", pluriel(n, "fichier")),
                      lambda cles: self._corbeille(cles, T(g.titre), lambda: self.inutiles(ensuite)),
                      avertissement=T("Tout va dans la corbeille de Windows : tu peux les remettre."))

    # ---- annuler ce que je viens de faire ----

    def _noter_journal(self, entrees):
        if not entrees:
            return
        j = self.reglages.get("journal_corbeille") or {"date": 0, "entrees": []}
        if time.time() - j.get("date", 0) > 3 * 3600:     # une nouvelle série de ménage : on repart de zéro
            j = {"date": 0, "entrees": []}
        j["date"] = time.time()
        j["entrees"] = j["entrees"] + entrees
        self.reglages.set("journal_corbeille", j)

    def annuler_dernier(self):
        j = self.reglages.get("journal_corbeille") or {}
        entrees = j.get("entrees") or []
        if not entrees:
            return self.accueil()

        def fin(t):
            if t.erreur or t.resultat is None:
                return self.accueil()
            remis, restant = t.resultat
            self.reglages.set("journal_corbeille", {"date": 0, "entrees": []} if not restant else {"date": time.time(), "entrees": [e for e in entrees if e["orig"] in set(restant)]})
            lignes = [T("%1 fichiers remis à leur place d'origine", fmt_nombre(remis))]
            if restant:
                lignes.append(T("%1 introuvables dans la corbeille (déjà vidée, ou fichier d'un disque sans corbeille).", fmt_nombre(len(restant))))
            self.resume(T("↩ Annulé"), lignes, self.accueil)
        self.lancer(T("↩ Je remets tout en place"), S.restaurer_corbeille, (entrees,), fin)

    def _corbeille(self, chemins, titre, ensuite):
        # 2.2.6 : récapitulatif et accord explicite avant d'envoyer quoi que ce soit à la corbeille
        if not chemins:
            return ensuite()
        from tkinter import messagebox
        octets = 0
        for p_ in chemins:
            try:
                octets += os.path.getsize(p_) if os.path.isfile(p_) else 0
            except OSError:
                pass
        ok = messagebox.askyesno(
            T("Mettre à la corbeille ?"),
            T("%1 vont à la corbeille de Windows (%2).", pluriel(len(chemins), "élément"), fmt_octets(octets)) + "\n\n" +
            T("Ils restent récupérables : tu peux les remettre depuis la corbeille.") + "\n" +
            T("Les dossiers protégés (Bureau, Documents…) ne sont jamais touchés."),
            parent=self)
        if not ok:
            return ensuite()

        def fin(t):
            if t.erreur or not t.resultat:
                return ensuite()
            n, octets, echecs = t.resultat
            self._noter_journal(getattr(t, "journal", []))
            C.noter_libere(self.reglages, octets)
            self.libere_session += octets
            lignes = [T("%1 envoyés à la corbeille de Windows (%2)", fmt_nombre(n), fmt_octets(octets)),
                      T("Pour tout remettre à sa place : bouton « Annuler ce que je viens de faire » sur l'accueil.")]
            if echecs:
                lignes.append(T("%1 n'ont pas pu partir (fichier ouvert ?) : ils sont restés en place.", echecs))
            self.resume(titre, lignes, ensuite)
        self.lancer(T("🗑️ Je mets à la corbeille"), S.envoyer_corbeille, (chemins, self.reglages), fin)

    # ------------------------------------------------------------------ doublons

    def doublons(self, ensuite=None):
        ensuite = ensuite or self.accueil
        self.lancer(T("👯 Doublons de fichiers"), S.chercher_doublons, (self.reglages,), lambda t: self._doublons_liste(t, ensuite), attente_fin=0.5)

    def _doublons_liste(self, t, ensuite):
        groupes = t.resultat or []
        if not groupes:
            return self.message(T("👯 Doublons de fichiers"), T("Aucun doublon : chaque fichier existe une seule fois."), ensuite)
        elements, total = [], 0
        for g in groupes:
            for f in g[1:]:
                elements.append((f.chemin, os.path.basename(f.chemin), os.path.dirname(f.chemin), f.taille,
                                 time.strftime("%d/%m/%Y", time.localtime(f.date)), T("identique à %1", os.path.basename(g[0].chemin))))
                total += f.taille
        corps = self.nouvel_ecran(T("👯 Doublons de fichiers"))
        c = carte(corps)
        tk.Label(c, text=T("Espace à récupérer"), bg=U.CARTE, fg=U.GRIS, font=police(13)).pack(fill="x")
        tk.Label(c, text=fmt_octets(total), bg=U.CARTE, fg=U.VIOLET, font=police(34, True)).pack(fill="x")
        tk.Label(c, text=T("%1 à récupérer. Un exemplaire de chaque est toujours gardé.", pluriel(len(elements), "doublon")),
                 bg=U.CARTE, fg=U.GRIS, font=police(12)).pack(fill="x")
        GrosBouton(c, T("📇 Voir et choisir"), lambda: fenetre_choix(
            self, T("👯 Doublons de fichiers"), T("Un exemplaire de chaque fichier est gardé. Coche ceux que tu veux supprimer."), elements, False,
            lambda n: T("🗑️ Mettre %1 à la corbeille", pluriel(n, "doublon")),
            lambda cles: self._corbeille(cles, T("👯 Doublons de fichiers"), ensuite),
            avertissement=T("Tout va dans la corbeille de Windows : tu peux les remettre.")), U.ROUGE, taille=13).pack(fill="x", pady=(8, 0))
        GrosBouton(corps, T("Passer cette étape ›"), ensuite, "#8D93A8", taille=13).pack(fill="x", pady=(10, 0))

    # ------------------------------------------------------------------ photos

    # 2.2.6 : rien n'est coché au départ : c'est toi qui choisis ce qui part (vert = garder, rouge = jeter)
    CATS = [("rafales", "📸", "Rafales : les photos en trop", False),
            ("floues", "🌫️", "Photos floues", False), ("sombres", "🌑", "Photos très sombres", False),
            ("claires", "⬜", "Photos blanches ou vides", False), ("captures", "📱", "Captures d'écran", False)]

    def photos(self, ensuite=None, forcer=True):
        """2.3.14 : forcer=False réaffiche l'analyse déjà faite, sans rien relire. Par défaut, on refait l'analyse (rapide : seules les photos nouvelles ou modifiées sont remesurées)."""
        ensuite = ensuite or self.accueil
        if not forcer and getattr(self, "photos_res", None) is not None:
            return self._photos_liste(_Resultat(self.photos_res), ensuite)

        def fin(t):
            self.photos_res = t.resultat
            self._photos_liste(t, ensuite)
        self.lancer(T("📸 Photos"), S.chercher_photos, (self.reglages,), fin, attente_fin=0.5)

    def _photos_retirer(self, chemins, ensuite):
        """2.3.14 : après une suppression, on retire ces photos de l'analyse déjà faite et on réaffiche la liste. Rien n'est relancé."""
        retires = set(chemins)
        res = dict(getattr(self, "photos_res", None) or {})
        for k, v in list(res.items()):
            if not k.startswith("_"):
                res[k] = [(f, x) for f, x in v if f.chemin not in retires]
        self.photos_res = res
        self._photos_liste(_Resultat(res), ensuite)

    def _photos_liste(self, t, ensuite):
        res = t.resultat
        if not res or not res.get("_n"):
            return self.message(T("📸 Photos"), T("Je n'ai pas trouvé de photos dans ton dossier Images."), ensuite)
        n = res.get("_n", 0) or 1
        self.reglages.set("ratio_photos", sum(len(v) for k, v in res.items() if not k.startswith("_") and k != "captures") / n)
        corps = self.nouvel_ecran(T("📸 Photos"))
        # comme l'Android : un seul total (chaque photo comptée une fois), puis des tuiles colorées
        uniques = {}
        items = []
        for cle, em, nom, defaut in self.CATS:
            liste = res.get(cle, [])
            if not liste:
                continue
            items.append((em, nom, defaut, liste))
            for f, _ in liste:
                uniques[f.chemin] = f.taille
        if not items:
            return self.message(T("📸 Photos"), T("Tes photos sont en ordre : rien à jeter."), ensuite)
        c = carte(corps)
        tk.Label(c, text=T("Espace à récupérer"), bg=U.CARTE, fg=U.GRIS, font=police(13)).pack(fill="x")
        tk.Label(c, text=fmt_octets(sum(uniques.values())), bg=U.CARTE, fg=U.VIOLET, font=police(34, True)).pack(fill="x")
        tk.Label(c, text=T("%1 photos analysées", fmt_nombre(res.get("_n", 0))), bg=U.CARTE, fg=U.GRIS, font=police(12)).pack(fill="x")
        titre_section(corps, T("PHOTOS ET VIDÉOS"))
        grille = tk.Frame(corps, bg=U.FOND)
        grille.pack(fill="x")
        couleurs = [U.ORANGE, U.TURQUOISE, U.VIOLET, U.ROUGE, U.BLEU, "#5D6B82"]
        for i, (em, nom, defaut, liste) in enumerate(items):
            t = tk.Label(grille, text="%s\n%s\n%s · %s" % (em, T(nom), pluriel(len(liste), "photo"), fmt_octets(sum(f.taille for f, _ in liste))),
                         bg=couleurs[i % len(couleurs)], fg="white", font=police(14, True), cursor="hand2", pady=16,
                         wraplength=380, justify="center")
            t.grid(row=i // 2, column=i % 2, sticky="nsew", padx=5, pady=5)
            t.bind("<Button-1>", lambda e, l=liste, n=nom, d=defaut: self._mosaique(l, n, d, ensuite))
        for k in range(2):
            grille.grid_columnconfigure(k, weight=1, uniform="photo")
        GrosBouton(corps, T("✓ Terminé"), ensuite, U.VERT).pack(fill="x", pady=(14, 0))

    def _mosaique(self, liste, nom, defaut, ensuite):
        """Vignettes : touche une photo pour la GARDER (cadre vert) ou la remettre à jeter (cadre rouge)."""
        try:
            from PIL import Image, ImageTk
        except Exception:
            return
        w = tk.Toplevel(self)
        w.title(T(nom))
        w.configure(bg=U.FOND)
        w.transient(self)
        sw, sh = self.winfo_screenwidth(), self.winfo_screenheight()
        w.geometry("%dx%d+%d+%d" % (min(1100, int(sw * 0.85)), int(sh * 0.85), int(sw * 0.07), int(sh * 0.05)))
        tete = tk.Frame(w, bg=U.BLEU, padx=16, pady=10)
        tete.pack(fill="x")
        tk.Label(tete, text=T(nom), bg=U.BLEU, fg="white", font=police(16, True), anchor="w").pack(fill="x")
        tk.Label(tete, text=T("Touche une photo pour la garder. Double-clic : l'ouvrir en grand. Tout va dans la corbeille de Windows."),
                 bg=U.BLEU, fg="#DDE6FF", font=police(11), anchor="w").pack(fill="x")
        compteur = tk.Label(tete, text="", bg=U.BLEU, fg="white", font=police(11, True), anchor="w")
        compteur.pack(fill="x")
        jetees = {f.chemin: defaut for f, _ in liste}
        cases, images = {}, []

        def tout(val):
            for p_ in jetees:
                jetees[p_] = val
                if p_ in cases:
                    cases[p_].configure(bg=U.ROUGE if val else U.VERT)
            maj()
        U.barre_tout(w, lambda: tout(True), lambda: tout(False)).pack(fill="x")
        bas = tk.Frame(w, bg=U.FOND, padx=14, pady=10)
        bas.pack(side="bottom", fill="x")
        zone = Defilant(w)
        zone.pack(fill="both", expand=True)

        def maj():
            n = sum(1 for v in jetees.values() if v)
            taille = sum(f.taille for f, _ in liste if jetees[f.chemin])
            compteur.configure(text=T("%1 sur %2 · %3", fmt_nombre(n), fmt_nombre(len(liste)), fmt_octets(taille)))
            bouton.configure(text=T("🗑️ Mettre %1 à la corbeille", pluriel(n, "photo")))
            bouton.activer(n > 0)

        def basculer(p):
            jetees[p] = not jetees[p]
            cases[p].configure(bg=U.ROUGE if jetees[p] else U.VERT)
            maj()

        def valider():
            chemins = [p for p, v in jetees.items() if v]
            w.destroy()
            self._corbeille(chemins, T(nom), lambda: self._photos_retirer(chemins, ensuite))
        bouton = GrosBouton(bas, "", valider, U.ROUGE)
        bouton.pack(fill="x")
        lien(bas, T("Annuler, ne rien supprimer"), w.destroy, couleur=U.GRIS, fond=U.FOND).pack(pady=(8, 0))
        colonnes = 6
        for i, (f, info) in enumerate(liste[:300]):
            cadre = tk.Frame(zone.interieur, bg=U.ROUGE if defaut else U.VERT, padx=4, pady=4)
            cadre.grid(row=i // colonnes, column=i % colonnes, padx=4, pady=4)
            cases[f.chemin] = cadre
            try:
                with Image.open(f.chemin) as im:
                    im.draft("RGB", (300, 300))
                    im = im.convert("RGB")
                    im.thumbnail((140, 140))
                    ph = ImageTk.PhotoImage(im)
            except Exception:
                ph = None
            images.append(ph)
            lab = tk.Label(cadre, image=ph, text="" if ph else "?", bg=U.CARTE, width=140, height=140)
            lab.pack()
            lab.bind("<Button-1>", lambda e, p=f.chemin: basculer(p))
            lab.bind("<Double-Button-1>", lambda e, p=f.chemin: ouvrir_fichier(p))
        if len(liste) > 300:
            tk.Label(zone.interieur, text=T("… et %1 autres (relance après ce lot)", fmt_nombre(len(liste) - 300)), bg=U.FOND, fg=U.GRIS).grid(columnspan=colonnes)
        w._images = images
        maj()
        w.grab_set()

    # ------------------------------------------------------------------ mails

    def mails_ecran(self, ensuite=None, forcer_formulaire=False):
        ensuite = ensuite or self.accueil
        corps = self.nouvel_ecran(T("✉️ Mails"))
        if self.reglages.get("mail_relie") and self.reglages.get("mail_adresse") and not forcer_formulaire:
            return self._mails_connecte(corps, ensuite)
        c = carte(corps)
        tk.Label(c, text=T("Je regarde seulement les en-têtes (qui écrit, la taille, la date). Rien n'est lu, et rien n'est effacé sans ton accord : les mails vont à la corbeille de ton compte."),
                 bg=U.CARTE, fg=U.GRIS, font=police(12), anchor="w", justify="left", wraplength=900).pack(fill="x", pady=(0, 10))
        champs = {}
        for etiquette, cle in ((T("Ma messagerie"), "fourn"), (T("Serveur"), "hote"), (T("Mon adresse mail"), "adresse"), (T("Mot de passe"), "mdp")):
            f = tk.Frame(c, bg=U.CARTE)
            f.pack(fill="x", pady=4)
            tk.Label(f, text=etiquette, bg=U.CARTE, fg=U.TEXTE, font=police(13, True), width=18, anchor="w").pack(side="left")
            if cle == "fourn":
                e = ttk.Combobox(f, state="readonly", values=list(S.SERVEURS), font=police(13), width=30)
                e.set(self.reglages.get("mail_fournisseur", "Gmail"))
            else:
                e = tk.Entry(f, font=police(13), width=34, show="•" if cle == "mdp" else "")
                if cle == "adresse":
                    e.insert(0, self.reglages.get("mail_adresse", ""))
                if cle == "mdp" and self.reglages.get("mail_mdp"):
                    e.insert(0, C.Secret.dechiffrer(self.reglages.get("mail_mdp")))
            e.pack(side="left")
            champs[cle] = e
        note = tk.Label(c, text="", bg=U.CARTE, fg=U.ORANGE, font=police(11), anchor="w", justify="left", wraplength=900)
        note.pack(fill="x", pady=(4, 0))

        def majf(_=None):
            h, n = S.SERVEURS.get(champs["fourn"].get(), ("", ""))
            champs["hote"].delete(0, "end")
            champs["hote"].insert(0, h)
            note.configure(text=T(n) if n else "")
        champs["fourn"].bind("<<ComboboxSelected>>", majf)
        majf()
        retenir = tk.BooleanVar(value=bool(self.reglages.get("mail_mdp")) or self.reglages.get("mail_retenir", True))
        tk.Checkbutton(c, text=T("🔒 Retenir mon mot de passe sur ce PC (chiffré par Windows, lisible seulement par toi)"), variable=retenir, bg=U.CARTE,
                       activebackground=U.CARTE, font=police(12), selectcolor="white").pack(anchor="w", pady=(6, 0))
        liens = tk.Frame(c, bg=U.CARTE)
        liens.pack(fill="x", pady=(4, 0))
        lien(liens, T("🔑 Créer mon mot de passe d'application Gmail"), lambda: webbrowser.open("https://myaccount.google.com/apppasswords")).pack(side="left")
        if self.reglages.get("mail_mdp"):
            def oublier():
                self.reglages.set("mail_mdp", "")
                champs["mdp"].delete(0, "end")
                note.configure(text=T("Mot de passe oublié : il n'est plus gardé sur ce PC."))
            lien(liens, T("🗑 Oublier mon mot de passe"), oublier, couleur=U.GRIS).pack(side="left", padx=20)

        def go():
            hote, adr, mdp = champs["hote"].get().strip(), champs["adresse"].get().strip(), champs["mdp"].get()
            if not hote or not adr or not mdp:
                note.configure(text=T("Remplis le serveur, ton adresse et ton mot de passe."))
                return
            self.reglages.set("mail_fournisseur", champs["fourn"].get())
            self.reglages.set("mail_adresse", adr)
            self.reglages.set("mail_retenir", bool(retenir.get()))
            self.reglages.set("mail_mdp", C.Secret.chiffrer(mdp) if retenir.get() else "")
            self._mails_analyser(hote, adr, mdp, ensuite)
        GrosBouton(c, T("🔎 Me connecter et regarder"), go, U.ROUGE).pack(fill="x", pady=(12, 0))

    def _mails_connecte(self, corps, ensuite):
        """Compte déjà relié : la tuile verte « Ménage guidé des mails » et le compte, comme sur l'Android."""
        adr = self.reglages.get("mail_adresse", "")
        fourn = self.reglages.get("mail_fournisseur", "Gmail")
        hote = S.SERVEURS.get(fourn, ("", ""))[0]
        GrosBouton(corps, T("🧭 Ménage guidé des mails"), lambda: self._mails_guide(ensuite), U.VERT, taille=20).pack(fill="x", pady=(6, 0), ipady=8)
        tk.Label(corps, text=T("Trier, mettre l'important à l'abri, vider la boîte · 4 étapes · conseillé"), bg=U.FOND, fg=U.GRIS,
                 font=police(11)).pack(pady=(4, 10))
        c = carte(corps)
        ligne_info(c, "✉️", adr, hote or fourn)
        liens = tk.Frame(c, bg=U.CARTE)
        liens.pack(fill="x", pady=(4, 0))
        lien(liens, T("🔁 Changer de messagerie"), lambda: self.mails_ecran(ensuite, forcer_formulaire=True), couleur=U.GRIS).pack(side="left")

    def _mails_guide(self, ensuite):
        """Relance le ménage avec le compte gardé ; sans mot de passe gardé, on repasse par le formulaire."""
        chiffre = self.reglages.get("mail_mdp")
        if not chiffre:
            return self.mails_ecran(ensuite, forcer_formulaire=True)
        fourn = self.reglages.get("mail_fournisseur", "Gmail")
        hote = S.SERVEURS.get(fourn, ("", ""))[0]
        self._mails_analyser(hote, self.reglages.get("mail_adresse", ""), C.Secret.dechiffrer(chiffre), ensuite)

    def _mails_analyser(self, hote, adr, mdp, ensuite):
        def travail(t):
            if self.mails:
                self.mails.fermer()
            self.mails = S.Mails()
            t.avance(0.02, T("Connexion…"))
            self.mails.connecter(hote, adr, mdp)
            q = self.mails.quota()
            if q and q[1] > 0:
                self.reglages.set("quota_mail", q[0] / q[1])
            self.reglages.set("mail_relie", True)
            return self.mails.scanner(t, perso=C.liste_perso(self.reglages))

        def fin(t):
            if t.erreur or not t.resultat:
                msg = (t.erreur or "").splitlines()[0] if t.erreur else ""
                return self.message(T("✉️ Mails"), T("Je n'ai pas pu me connecter : vérifie l'adresse, le serveur et le mot de passe (Gmail et Yahoo demandent un mot de passe d'application).") + ("\n\n" + msg if msg else ""),
                                    lambda: self.mails_ecran(ensuite))
            self._mails_resultat(t.resultat, ensuite)
        self.lancer(T("✉️ Je regarde ta boîte mail"), travail, (), fin, attente_fin=0.6)

    def _mails_resultat(self, res, ensuite):
        corps = self.nouvel_ecran(T("✉️ Mails"))
        c = carte(corps)
        ligne_info(c, "🛡️", T("%1 mails regardés", fmt_nombre(res["total"])),
                   T("%1 mails importants (banque, impôts, factures, santé…) sont protégés : je ne les propose jamais.", fmt_nombre(res["importants"])))
        groupes = []
        if res["newsletters"]:
            groupes.append(("newsletters", "📰", T("Newsletters et publicités"), True))
        if res["gros"]:
            groupes.append(("gros", "📦", T("Gros mails (plus de 10 Mo)"), False))
        if res["vieux"]:
            groupes.append(("vieux", "🕰️", T("Vieux mails (plus de 2 ans)"), False))
        if not groupes:
            tk.Label(c, text=T("Ta boîte est en ordre : rien à proposer."), bg=U.CARTE, fg=U.VERT, font=police(14, True)).pack(pady=8)
        for cle, em, nom, defaut in groupes:
            c2 = carte(corps)
            if cle == "newsletters":
                n = sum(len(v) for v in res["newsletters"].values())
                taille = sum(m["taille"] for v in res["newsletters"].values() for m in v)
                ligne_info(c2, em, "%s · %s" % (nom, pluriel(n, "mail")), "%s · %s" % (pluriel(len(res["newsletters"]), "expéditeur"), fmt_octets(taille)))
            else:
                n = len(res[cle])
                ligne_info(c2, em, "%s · %s" % (nom, pluriel(n, "mail")), fmt_octets(sum(m["taille"] for m in res[cle])))
            GrosBouton(c2, T("📇 Voir et choisir"), lambda cle=cle, nom=nom, d=defaut: self._mails_choisir(res, cle, nom, d, ensuite), U.ROUGE, taille=13).pack(fill="x", pady=(8, 0))
        GrosBouton(corps, T("✓ Terminé"), ensuite, U.VERT).pack(fill="x", pady=(14, 0))

    def _mails_choisir(self, res, cle, nom, defaut, ensuite):
        if cle == "newsletters":
            elements = [(exp, exp, T("%1 mails", len(msgs)), sum(m["taille"] for m in msgs), time.strftime("%d/%m/%Y", time.localtime(max(m["date"] for m in msgs))),
                         msgs[0]["sujet"][:70]) for exp, msgs in sorted(res["newsletters"].items(), key=lambda x: -len(x[1]))]
            tous = {exp: [m["uid"] for m in msgs] for exp, msgs in res["newsletters"].items()}
        else:
            elements = [(m["uid"], m["sujet"][:80] or "(sans objet)", m["de"][:60], m["taille"], time.strftime("%d/%m/%Y", time.localtime(m["date"])), "") for m in res[cle]]
            tous = {m["uid"]: [m["uid"]] for m in res[cle]}

        def valider(cles):
            uids = [u for k in cles for u in tous[k]]

            def fin(t):
                if t.erreur:
                    return self.message(T("✉️ Mails"), (t.erreur.splitlines()[0]), lambda: self.mails_ecran(ensuite))
                n = t.resultat or 0
                self.resume(T("✉️ Mails à la corbeille"), [T("%1 mails envoyés dans la corbeille de ton compte.", fmt_nombre(n)),
                                                           T("Ils y restent environ 30 jours : tu peux les remettre.")], ensuite)
            self.lancer(T("✉️ Je mets les mails à la corbeille"), lambda t: self.mails.jeter(t, uids), (), fin)
        def lire(k):
            # 2.2.6 : lire le mail avant de le jeter (double-clic sur la ligne ; pour un expéditeur : son dernier mail)
            uid = tous[k][-1] if isinstance(k, str) and k in tous and cle == "newsletters" else k
            try:
                texte, pj = self.mails.lire(uid)
            except Exception as e:
                texte, pj = T("Je n'ai pas pu relire ce mail (%1).", str(e)[:80]), []
            self._fenetre_texte(T("✉️ Lecture — rien n'est jeté"), texte or T("Mail vide ou illisible."), pj)

        fenetre_choix(self, nom, T("Décoche ce que tu veux garder. Double-clic : relire le mail."), elements, defaut,
                      lambda n: T("🗑️ Mettre %1 à la corbeille", fmt_nombre(n)), valider,
                      detail=lire, avertissement=T("Les mails vont à la corbeille de ton compte, pas effacés pour toujours."))

    def _fenetre_texte(self, titre, texte, pj=()):
        """Fenêtre de lecture seule (mails, comparaisons)."""
        w = tk.Toplevel(self)
        w.title(titre)
        w.configure(bg=U.FOND)
        w.transient(self)
        sw, sh = self.winfo_screenwidth(), self.winfo_screenheight()
        w.geometry("%dx%d+%d+%d" % (min(900, int(sw * 0.7)), int(sh * 0.8), int(sw * 0.15), int(sh * 0.08)))
        tete = tk.Frame(w, bg=U.BLEU, padx=14, pady=10)
        tete.pack(fill="x")
        tk.Label(tete, text=titre, bg=U.BLEU, fg="white", font=police(15, True), anchor="w").pack(fill="x")
        if pj:
            tk.Label(tete, text="📎 " + T("Pièces jointes : %1", ", ".join(pj)), bg=U.BLEU, fg="#FFE0B2", font=police(11), anchor="w", wraplength=820, justify="left").pack(fill="x")
        bas = tk.Frame(w, bg=U.FOND, padx=14, pady=10)
        bas.pack(side="bottom", fill="x")
        GrosBouton(bas, T("Fermer"), w.destroy, U.VERT).pack(fill="x")
        cadre = tk.Frame(w, bg=U.CARTE)
        cadre.pack(fill="both", expand=True, padx=12, pady=12)
        t = tk.Text(cadre, wrap="word", font=police(12), bg=U.CARTE, fg=U.TEXTE, relief="flat", padx=12, pady=10)
        bar = tk.Scrollbar(cadre, command=t.yview)
        t.configure(yscrollcommand=bar.set)
        bar.pack(side="right", fill="y")
        t.pack(side="left", fill="both", expand=True)
        t.insert("1.0", texte)
        t.configure(state="disabled")
        w.grab_set()

    def comparer(self, ensuite=None):
        """2.2.6 : compare deux dossiers. Rien n'est modifié : on montre seulement les différences."""
        ensuite = ensuite or self.accueil
        a = filedialog.askdirectory(title=T("Premier dossier"), parent=self)
        if not a:
            return ensuite()
        b = filedialog.askdirectory(title=T("Deuxième dossier"), parent=self)
        if not b:
            return ensuite()
        self.lancer(T("🔍 Comparer deux dossiers"), lambda t: S.comparer_dossiers(a, b, t), (), lambda t: self._comparer_resultat(t, a, b, ensuite), attente_fin=0.3)

    def _comparer_resultat(self, t, a, b, ensuite):
        if t.erreur or not t.resultat:
            return self.message(T("🔍 Comparer deux dossiers"), T("Je n'ai pas pu comparer ces dossiers."), ensuite)
        seul_a, seul_b, ident, diff = t.resultat
        corps = self.nouvel_ecran(T("🔍 Comparer deux dossiers"))
        c = carte(corps)
        tk.Label(c, text=T("Rien n'a été modifié. Je regarde seulement."), bg=U.CARTE, fg=U.GRIS, font=police(12), anchor="w").pack(fill="x", pady=(0, 8))
        for etiquette, n in ((T("Seulement dans %1", os.path.basename(a) or a), len(seul_a)),
                             (T("Seulement dans %1", os.path.basename(b) or b), len(seul_b)),
                             (T("Identiques dans les deux"), len(ident)),
                             (T("Même nom, contenu différent"), len(diff))):
            ligne_info(c, "📁", etiquette, pluriel(n, "fichier"))
        def voir(titre, liste, base):
            self._fenetre_texte(titre, "\n".join(liste) if liste else T("Aucun fichier."), ())
        GrosBouton(c, T("Voir ce qui n'est que dans le 1er"), lambda: voir(T("Seulement dans le 1er"), seul_a, a), U.BLEU, taille=13).pack(fill="x", pady=(10, 0))
        GrosBouton(c, T("Voir ce qui n'est que dans le 2e"), lambda: voir(T("Seulement dans le 2e"), seul_b, b), U.BLEU, taille=13).pack(fill="x", pady=(6, 0))
        GrosBouton(c, T("Voir les contenus différents"), lambda: voir(T("Contenus différents"), diff, a), U.BLEU, taille=13).pack(fill="x", pady=(6, 0))
        GrosBouton(corps, T("✓ Terminé"), ensuite, U.VERT).pack(fill="x", pady=(14, 0))

    # ------------------------------------------------------------------ contacts (.vcf)

    def contacts(self, ensuite=None):
        ensuite = ensuite or self.accueil
        corps = self.nouvel_ecran(T("📇 Contacts"))
        c = carte(corps)
        ligne_info(c, "📥", T("Exporte tes contacts"), T("Google Contacts › Exporter › vCard (fichier .vcf)"))
        ligne_info(c, "🔎", T("Je repère les doublons et les fiches vides"), T("Rien n'est supprimé sans ton accord"))
        ligne_info(c, "🛡️", T("Ton fichier d'origine n'est jamais modifié"), T("Je te prépare un NOUVEAU fichier propre"))

        def choisir():
            p = filedialog.askopenfilename(title=T("Mon fichier de contacts"), filetypes=[("vCard", "*.vcf"), ("*", "*.*")])
            if p:
                self._contacts_analyse(p, ensuite)
        GrosBouton(c, T("📂 Choisir mon fichier .vcf"), choisir, U.VIOLET).pack(fill="x")

    def _contacts_analyse(self, chemin, ensuite):
        try:
            fiches = S.lire_vcf(chemin)
        except Exception as e:
            return self.message(T("📇 Contacts"), str(e), ensuite)
        a = S.analyser_contacts(fiches)
        corps = self.nouvel_ecran(T("📇 Contacts"))
        c = carte(corps)
        ligne_info(c, "📇", T("%1 contacts lus", fmt_nombre(len(fiches))), os.path.basename(chemin))
        choix = {}
        defs = [("doublons", "👥", T("Contacts en double"), "Même nom et même numéro : un seul est gardé.", True),
                ("proches", "🧩", T("Fiches à réunir"), "Même numéro, noms un peu différents : je les réunis en une seule fiche, sans rien perdre.", True),
                ("vides", "🕳️", T("Fiches vides"), "Ni nom, ni numéro, ni mail : il n'y a rien dedans.", True),
                ("sans_coord", "📵", T("Noms sans numéro ni mail"), "Souvent des restes (« . Météo »). Décoche ceux que tu veux garder.", True),
                ("sans_nom", "❓", T("Numéros sans nom"), "Peut-être des gens à rappeler : rien n'est coché au départ.", False)]
        for cle, em, titre, expl, defaut in defs:
            lst = a[cle]
            if not lst:
                continue
            c2 = carte(corps)
            nb = len(lst)
            if cle in ("doublons", "proches"):
                exemples = ", ".join(fiches[g[0]].nom or "?" for g in lst[:3])
            else:
                exemples = ", ".join((fiches[i].nom or (fiches[i].tels[0] if fiches[i].tels else "?")) for i in lst[:3])
            ligne_info(c2, em, "%s · %s" % (titre, nb), "%s\n%s" % (exemples + ("…" if nb > 3 else ""), T(expl)))
            v = tk.BooleanVar(value=defaut)
            choix[cle] = v
            tk.Checkbutton(c2, text=T("Faire cela dans le nouveau fichier"), variable=v, bg=U.CARTE, activebackground=U.CARTE, font=police(12),
                           selectcolor="white").pack(anchor="w")
        if not choix:
            tk.Label(c, text=T("Tes contacts sont en ordre : rien à proposer."), bg=U.CARTE, fg=U.VERT, font=police(14, True)).pack(pady=8)

        def creer():
            a_enlever, fusions = [], []
            if choix.get("doublons") and choix["doublons"].get():
                a_enlever += [i for g in a["doublons"] for i in g[1:]]
            if choix.get("proches") and choix["proches"].get():
                fusions = a["proches"]
            for k in ("vides", "sans_coord", "sans_nom"):
                if choix.get(k) and choix[k].get():
                    a_enlever += a[k]
            sortie = os.path.splitext(chemin)[0] + "_nettoye.vcf"
            n = S.ecrire_vcf_propre(fiches, a_enlever, fusions, sortie)
            self.resume(T("📇 Fichier de contacts prêt"), [
                T("Nouveau fichier : %1", sortie), T("%1 contacts dedans (au lieu de %2).", fmt_nombre(n), fmt_nombre(len(fiches))),
                T("Ton fichier d'origine n'a pas changé. Importe le nouveau dans Google Contacts ou Outlook quand tu es prêt.")], ensuite)
        if choix:
            GrosBouton(corps, T("📄 Créer le fichier nettoyé"), creer, U.VERT).pack(fill="x", pady=(14, 0))
        GrosBouton(corps, T("Passer cette étape ›"), ensuite, "#8D93A8", taille=13).pack(fill="x", pady=(10, 0))

    # ------------------------------------------------------------------ mettre à l'abri

    def abri(self, ensuite=None, passer=False):
        ensuite = ensuite or self.accueil
        corps = self.nouvel_ecran(T("🛟 Mettre à l'abri ce qui compte"))
        h = C.maison()
        sources = self.reglages.get("sources_abri") or [p for p in (S.dossiers_utilisateur()["documents"], S.dossiers_utilisateur()["photos"]) if os.path.isdir(p)]
        dest = {"v": self.reglages.get("dossier_sauvegarde", "")}
        c = carte(corps)
        tk.Label(c, text=T("Je COPIE tes fichiers importants vers un disque externe ou une clé. Je ne supprime rien, et je relis chaque copie pour vérifier."),
                 bg=U.CARTE, fg=U.GRIS, font=police(12), anchor="w", justify="left", wraplength=900).pack(fill="x", pady=(0, 8))
        tk.Label(c, text=T("Ce que je mets à l'abri :"), bg=U.CARTE, fg=U.TEXTE, font=police(13, True), anchor="w").pack(fill="x")
        liste = tk.Listbox(c, height=5, font=police(12), selectmode="extended")
        liste.pack(fill="x", pady=4)
        for s in sources:
            liste.insert("end", s)
        bt = tk.Frame(c, bg=U.CARTE)
        bt.pack(fill="x")

        def ajouter():
            p = filedialog.askdirectory(title=T("Un dossier à mettre à l'abri"))
            if p and os.path.normpath(p) not in liste.get(0, "end"):
                liste.insert("end", os.path.normpath(p))
                estimer()

        def retirer():
            for i in reversed(liste.curselection()):
                liste.delete(i)
            estimer()
        lien(bt, T("➕ Ajouter un dossier"), ajouter).pack(side="left")
        lien(bt, T("➖ Retirer"), retirer, couleur=U.GRIS).pack(side="left", padx=18)
        tk.Label(c, text=T("Où je les mets :"), bg=U.CARTE, fg=U.TEXTE, font=police(13, True), anchor="w").pack(fill="x", pady=(10, 0))
        d_lab = tk.Label(c, text=dest["v"] or T("(pas encore choisi)"), bg=U.CARTE2, fg=U.TEXTE, font=police(12), anchor="w", padx=8, pady=6)
        d_lab.pack(fill="x", pady=4)

        def choisir_dest():
            p = filedialog.askdirectory(title=T("Mon disque ou ma clé de sauvegarde"))
            if p:
                dest["v"] = os.path.normpath(p)
                d_lab.configure(text=dest["v"], fg=U.TEXTE)
                estimer()
        lien(c, T("📁 Choisir le dossier de sauvegarde"), choisir_dest).pack(anchor="w")
        est_lab = tk.Label(c, text="", bg=U.CARTE2, fg=U.TEXTE, font=police(12), anchor="w", justify="left", padx=8, pady=6, wraplength=880)
        est_lab.pack(fill="x", pady=(10, 0))
        etat = {"n": 0, "vivant": True}

        def estimer():
            srcs = list(liste.get(0, "end"))
            if not srcs or not dest["v"]:
                est_lab.configure(text=T("📏 Choisis ce que je copie et où : je te dirai la place nécessaire."), fg=U.GRIS)
                return
            etat["n"] += 1
            num = etat["n"]
            est_lab.configure(text=T("📏 Je calcule la place nécessaire…"), fg=U.GRIS)

            def calc():
                try:
                    r = S.estimer_abri(srcs, dest["v"])
                except Exception:
                    r = None
                try:
                    self.after(0, lambda: montrer(num, srcs, r))
                except Exception:
                    pass
            threading.Thread(target=calc, daemon=True).start()

        def montrer(num, srcs, r):
            if num != etat["n"] or not est_lab.winfo_exists():
                return
            if r is None:
                est_lab.configure(text=T("📏 Je n'ai pas pu calculer la place nécessaire."), fg=U.ROUGE)
                return
            nb, octets, deja, libre = r
            lignes = [T("📏 À copier : %1 fichiers, %2 (déjà à l'abri : %3).", fmt_nombre(nb), fmt_octets(octets), fmt_octets(deja)),
                      T("💽 Place libre à destination : %1.", fmt_octets(libre))]
            couleur = U.VERT
            if S.meme_disque(srcs[0], dest["v"]):
                lignes.append(T("⚠ La sauvegarde est sur le MÊME disque que tes fichiers : si ce disque tombe en panne, tout part avec. Choisis un disque externe ou une clé."))
                couleur = U.ROUGE
            if octets + 50 * 1024 * 1024 > libre:
                lignes.append(T("❌ Il manque %1 de place. Libère de la place ou choisis un disque plus grand (ou retire un dossier de la liste).", fmt_octets(octets + 50 * 1024 * 1024 - libre)))
                couleur = U.ROUGE
            elif couleur != U.ROUGE:
                lignes.append(T("✅ Il y a assez de place."))
            est_lab.configure(text="\n".join(lignes), fg=couleur)
        lien(c, T("🔄 Recalculer la place nécessaire"), estimer, couleur=U.GRIS).pack(anchor="w", pady=(6, 0))
        self.after(200, estimer)
        prot = tk.BooleanVar(value=self.reglages.get("proteger_sources", True))
        tk.Checkbutton(c, text=T("🛡️ Protéger ces dossiers : aucun nettoyage ne les touchera"), variable=prot, bg=U.CARTE, activebackground=U.CARTE,
                       font=police(12), selectcolor="white").pack(anchor="w", pady=(10, 0))

        def go():
            srcs = list(liste.get(0, "end"))
            if not srcs or not dest["v"]:
                d_lab.configure(text=T("⚠ Choisis d'abord ce que je mets à l'abri et où."), fg=U.ROUGE)
                return
            if any(os.path.normcase(dest["v"]).startswith(os.path.normcase(s)) for s in srcs):
                d_lab.configure(text=T("⚠ Le dossier de sauvegarde ne doit pas être dans un dossier à mettre à l'abri."), fg=U.ROUGE)
                return
            self.reglages.set("sources_abri", srcs)
            self.reglages.set("dossier_sauvegarde", dest["v"])
            self.reglages.set("proteger_sources", prot.get())
            if prot.get():   # 2.3.8 : on ajoute aux dossiers protégés, sans effacer « Ma liste protégée »
                deja = list(self.reglages.get("proteges") or [])
                self.reglages.set("proteges", deja + [s for s in srcs if s not in deja])

            def fin(t):
                if t.erreur or not t.resultat:
                    return ensuite()
                n, octets, erreurs, manque = t.resultat
                if not manque:
                    self.reglages.set("derniere_sauvegarde", time.time())
                lignes = [T("%1 fichiers copiés (%2)", fmt_nombre(n), fmt_octets(octets)), T("De : %1", " ; ".join(srcs)), T("Vers : %1", dest["v"])]
                if manque:
                    lignes.append(T("⚠ ARRÊTÉ : le disque de sauvegarde est plein. Il manque encore %1. Rien n'a été supprimé ; relance avec un disque plus grand : les fichiers déjà copiés ne seront pas recopiés.", fmt_octets(manque)))
                lignes.append(T("Chaque copie a été relue : tout est bon.") if not erreurs else T("%1 fichiers n'ont pas pu être copiés.", erreurs))
                self.resume(T("🛟 Mis à l'abri"), lignes, ensuite)
            self.lancer(T("🛟 Je mets à l'abri"), S.mettre_a_l_abri, (srcs, dest["v"]), fin)
        GrosBouton(c, T("🛟 Mettre à l'abri maintenant"), go, "#2D62B8").pack(fill="x", pady=(14, 0))
        if passer:
            GrosBouton(corps, T("Passer cette étape ›"), ensuite, "#8D93A8", taille=13).pack(fill="x", pady=(10, 0))

    # ------------------------------------------------------------------ ménage complet

    # ---------- Ménage complet : 5 étapes, comme sur l'Android ----------
    MENAGE_NOMS = ("Je regarde", "Sans risque", "À toi", "À l'abri", "Bilan")

    def _barre_menage(self, corps):
        """Barre des 5 étapes + bannière colorée, en haut de chaque écran du Ménage complet."""
        n = self.menage_etape
        em, titre, texte, couleur = {
            1: ("🔍", "Je regarde tout", "Clean Smart regarde ton PC, tes photos et ta boîte mail. Rien n'est supprimé à cette étape.", "#0D47A1"),
            2: ("✅", "Ce que je nettoie tout seul", "Caches et fichiers sans risque. La liste est montrée avant.", U.VERT),
            3: ("🤔", "À toi de décider", "Fichiers, doublons et photos : tu choisis, rien n'est jeté sans ton accord.", U.ORANGE),
            4: ("💾", "Je mets à l'abri", "Copie ce qui compte à part, avant tout nettoyage définitif.", "#1565C0"),
            5: ("🎉", "Bilan", "Voilà ce qui a été fait pendant ce ménage.", U.VERT),
        }[n]
        barre = tk.Frame(corps, bg=U.CARTE)
        barre.pack(fill="x", pady=(0, 10))
        for i, nom in enumerate(self.MENAGE_NOMS, 1):
            col = tk.Frame(barre, bg=U.CARTE)
            col.grid(row=0, column=i - 1, sticky="ew", padx=4, pady=8)
            if i < n:
                rond, fond = "✓", U.VERT
            elif i == n:
                rond, fond = str(i), couleur
            else:
                rond, fond = str(i), "#D5D9E2"
            tk.Label(col, text=rond, bg=fond, fg="white", font=police(16 if i == n else 13, True),
                     width=3, height=1).pack()
            tk.Label(col, text=T(nom), bg=U.CARTE, fg=U.TEXTE if i == n else U.GRIS,
                     font=police(10, i == n)).pack()
        for i in range(5):
            barre.grid_columnconfigure(i, weight=1, uniform="etape")
        tk.Label(corps, text=T("Étape %1 sur %2", n, 5), bg=U.FOND, fg=U.GRIS, font=police(11)).pack(anchor="w")
        bandeau = tk.Frame(corps, bg=couleur)
        bandeau.pack(fill="x", pady=(4, 12))
        tk.Label(bandeau, text=em + "  " + T(titre), bg=couleur, fg="white", font=police(20, True),
                 anchor="w").pack(fill="x", padx=16, pady=(12, 0))
        tk.Label(bandeau, text=T(texte), bg=couleur, fg="white", font=police(12), anchor="w", justify="left",
                 wraplength=880).pack(fill="x", padx=16, pady=(4, 12))

    def menage_complet(self):
        self.menage_etape = 1
        self.libere_session = 0
        corps = self.nouvel_ecran(T("✨ Ménage complet"))
        c = carte(corps)
        ligne_info(c, "📸", T("Photos"), T("Doublons, rafales, photos ratées, captures"))
        ligne_info(c, "🧹", T("Fichiers"), T("Caches, fichiers inutiles, doublons de fichiers"))
        ligne_info(c, "✉️", T("Mails"), T("Newsletters, gros mails, vieux mails"))
        GrosBouton(corps, T("🔍 Commencer"), self._menage_1, U.VERT, taille=20).pack(fill="x", pady=(14, 0), ipady=8)
        tk.Label(corps, text=T("Tu peux arrêter à tout moment : rien n'est jeté sans ton accord."), bg=U.FOND,
                 fg=U.GRIS, font=police(11)).pack(pady=(8, 0))

    # ------------------------------------------------------------------ fais tout pour moi (2.3.13, comme sur l'Android)

    def fais_tout(self):
        """Seul le sans-risque part tout seul : caches du navigateur et de Windows, fichiers temporaires oubliés (à la corbeille).
        Tes photos, documents, mails, doublons et « Ma liste protégée » ne sont jamais touchés."""
        self.libere_session = 0
        self.menage_etape = None
        self.lancer(T("⚡ Fais tout pour moi"), self._fais_tout_travail, (self.reglages,), self._fais_tout_fin, attente_fin=0.5)

    def _fais_tout_travail(self, t, reglages):
        out = {"caches": 0, "tmp": 0, "tmp_n": 0, "erreurs": 0}
        choix = S.mesurer_caches(t) or []
        if choix and not t.est_arrete():
            out["caches"] = S.vider_caches(t, choix) or 0
        groupes = S.chercher_inutiles(t, reglages) or []
        chemins = [f.chemin for g in groupes if g.cle == "tmp" for f in g.fichiers]
        if chemins and not t.est_arrete():
            n, octets, echecs = S.envoyer_corbeille(t, chemins, reglages)
            out.update(tmp=octets, tmp_n=n, erreurs=echecs)
        return out

    def _fais_tout_fin(self, t):
        r = t.resultat or {}
        libere = r.get("caches", 0) + r.get("tmp", 0)
        C.noter_libere(self.reglages, libere)
        self.libere_session = libere
        lignes = [T("🧊 Caches vidés : %1", fmt_octets(r.get("caches", 0))),
                  T("🧽 Fichiers temporaires mis à la corbeille : %1 (%2)", fmt_nombre(r.get("tmp_n", 0)), fmt_octets(r.get("tmp", 0)))]
        if r.get("erreurs"):
            lignes.append(T("⚠ %1 fichiers n'ont pas pu être mis à la corbeille.", fmt_nombre(r["erreurs"])))
        lignes.append(T("Rien d'autre n'a été touché : tes photos, documents, mails et doublons attendent ton choix."))
        lignes.append(T("Ce qui est dans « Ma liste protégée » n'a pas été touché."))
        self.resume(T("⚡ Fais tout pour moi : fait"), lignes, self.accueil)

    def _menage_1(self):
        self.menage_etape = 2
        self.caches(ensuite=self._menage_2, auto=True)

    def _menage_2(self):
        self.menage_etape = 3
        self.inutiles(ensuite=self._menage_3)

    def _menage_3(self):
        self.menage_etape = 3
        self.doublons(ensuite=self._menage_4)

    def _menage_4(self):
        self.menage_etape = 3
        self.photos(ensuite=self._menage_5, forcer=True)

    def _menage_5(self):
        self.menage_etape = 4
        self.abri(ensuite=self._menage_bilan, passer=True)

    def _menage_bilan(self):
        self.menage_etape = 5
        corps = self.nouvel_ecran(T("✨ Ménage complet"), retour=False)
        c = carte(corps)
        tk.Label(c, text="🎉 " + T("%1 libérés pendant ce ménage", fmt_octets(self.libere_session)), bg=U.CARTE, fg=U.VERT,
                 font=police(20, True)).pack(pady=8)
        total, libre = S.disque()
        tk.Label(c, text=T("%1 libres sur %2", fmt_octets(libre), fmt_octets(total)), bg=U.CARTE, fg=U.TEXTE, font=police(15)).pack()
        GrosBouton(c, T("✓ C'est bon"), self.accueil, U.VERT).pack(fill="x", pady=(14, 0))


def main():
    app = App()
    if "--test" in sys.argv:   # essai automatique : la fenêtre s'ouvre, s'affiche, puis se ferme
        app.update()
        sab = U.Sablier(app.zone, taille=170)       # le dessin du sablier doit marcher (sans filet de sécurité)
        sab.dessiner(0.4)
        sab._actif = False
        sab._rendre()
        ic = U.icone("📸", 40)
        print("sablier OK ; icônes en couleur :", "oui" if ic is not None else "non (texte gardé)")
        app.after(500, app.destroy)
    app.mainloop()


if __name__ == "__main__":
    main()
