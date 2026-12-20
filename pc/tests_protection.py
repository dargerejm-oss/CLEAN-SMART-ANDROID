# -*- coding: utf-8 -*-
"""Vérifie la protection sans lancer l'interface (pas besoin de tkinter) : python tests_protection.py"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cs_core import est_protege
from cs_scan import IMPORTANT, est_important
from cs_core import liste_perso

ECHECS = []


def verifier(condition, texte):
    if not condition:
        ECHECS.append(texte)


# fichiers : tous les PDF sont protégés, les autres non
verifier(est_protege({}, "/home/u/Downloads/billet.pdf"), "PDF doit être protégé")
verifier(est_protege({}, "/home/u/Downloads/CONTRAT.PDF"), "PDF en majuscules doit être protégé")
verifier(not est_protege({}, "/home/u/Downloads/photo.jpg"), "une photo ne doit pas être protégée par défaut")
verifier(est_protege({"proteger_pdf": True}, "/home/u/x.pdf"), "option PDF activée")
verifier(not est_protege({"proteger_pdf": False}, "/home/u/x.pdf"), "option PDF coupée : le PDF n'est plus protégé")
verifier(est_protege({"proteges": ["/home/u/Documents"]}, "/home/u/Documents/a.txt"), "dossier protégé")

# mails : ce qui doit être protégé
a_proteger = [
    ("Assistance Air France", "Votre billet électronique"),
    ("Ryanair", "Votre carte d'embarquement"),
    ("DGFIP", "Avis d'impôt sur le revenu"),
    ("CPAM", "Remboursement de soins"),
    ("Caisse d'épargne", "Virement reçu"),
    ("Mutuelle MAIF", "Attestation d'assurance"),
    ("Doctolib", "Rappel de rendez-vous"),
    ("Service client Orange", "Votre facture de mai"),
    ("Booking.com", "Réservation confirmée"),
    ("Service Public", "Votre dossier"),
]
for de, sujet in a_proteger:
    verifier(IMPORTANT.search(de + " " + sujet) is not None, "mail à protéger non reconnu : %s / %s" % (de, sujet))

# mails : ce qui ne doit pas être protégé (newsletters ordinaires)
pas_proteger = [("Boutique Mode", "Soldes : -50 % sur les robes"), ("Blog Cuisine", "Nouvelle recette de tarte")]
for de, sujet in pas_proteger:
    verifier(IMPORTANT.search(de + " " + sujet) is None, "mail normal protégé à tort : %s / %s" % (de, sujet))

if ECHECS:
    print("ÉCHECS :")
    for e in ECHECS:
        print(" -", e)
    sys.exit(1)

# 2.3.8 : « Ma liste protégée » s'ajoute à la liste de base, sans la remplacer
perso = liste_perso({"mots_proteges": ["  Club Photo "], "expediteurs_proteges": ["Jean Durand"]})
verifier(perso["mots"] == ["Club Photo"], "mots perso nettoyés")
verifier(est_important("club.photo@x.fr", "Club Photo : cotisation", perso), "mot perso non reconnu")
verifier(est_important("Jean Durand <a@b.fr>", "Bonjour", perso), "expéditeur perso non reconnu")
verifier(not est_important("newsletter@shop.fr", "Promo du jour", perso), "mail normal protégé à tort avec liste perso")
verifier(est_important("service-public@x.fr", "Avis", perso), "liste de base perdue avec liste perso")
verifier(not est_important("newsletter@shop.fr", "Promo", liste_perso({})), "liste vide protège à tort")
verifier(est_protege({"proteger_pdf": False, "proteges": ["/d"]}, "/d/x.pdf"), "dossier protégé ignoré")
print("OK : %d vérifications de protection réussies" % (len(a_proteger) + len(pas_proteger) + 13))
