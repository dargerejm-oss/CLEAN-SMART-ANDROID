"""Ajoute de nouveaux textes traduits dans les 16 langues, sans casser la numerotation existante.

Entree : un fichier .py qui definit LANGUES (liste des codes, ex. ["en", "es", ...]) et TEXTES (liste de tuples :
         (texte francais, traduction dans l'ordre de LANGUES...)).
Effet :  cles.json recoit les nouveaux textes (ordre trie), les fichiers langues/<code>.txt sont renumerotes,
         TrEn.kt recoit l'anglais, puis gen_langues.py refait les tables de l'appli.

usage : python store/i18n/ajouter_textes.py chemin/vers/textes.py
"""
import json, os, runpy, subprocess, sys

ICI = os.path.dirname(os.path.abspath(__file__))
RACINE = os.path.normpath(os.path.join(ICI, "..", ".."))
LANG = os.path.join(ICI, "langues")
TREN = os.path.join(RACINE, "app", "src", "main", "java", "com", "jmdargere", "cleansmart", "TrEn.kt")

d = runpy.run_path(sys.argv[1])
codes, textes = d["LANGUES"], d["TEXTES"]
for t in textes:
    assert len(t) == len(codes) + 1, ("nombre de traductions", t[0])

anciennes = json.load(open(os.path.join(LANG, "cles.json"), encoding="utf-8"))
nouvelles = sorted(set(anciennes) | {t[0] for t in textes})
place = {k: i for i, k in enumerate(nouvelles)}

for code in codes:
    if code == "en":
        continue
    f = os.path.join(LANG, code + ".txt")
    lignes = {}
    for l in open(f, encoding="utf-8").read().split("\n"):
        if not l.strip():
            continue
        num, _, tr = l.partition("\t")
        lignes[place[anciennes[int(num)]]] = tr
    for t in textes:
        lignes[place[t[0]]] = t[1 + codes.index(code)].replace("\n", "\\n")
    open(f, "w", encoding="utf-8", newline="\n").write("\n".join(f"{n}\t{lignes[n]}" for n in sorted(lignes)) + "\n")

json.dump(nouvelles, open(os.path.join(LANG, "cles.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=0)


def kt(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("$", "\\$")


src = open(TREN, encoding="utf-8").read()
fin = src.rindex("    } }")
ajout = "".join(f'        put("{kt(t[0])}", "{kt(t[1 + codes.index("en")])}")\n' for t in textes if f'put("{kt(t[0])}",' not in src)
open(TREN, "w", encoding="utf-8", newline="\n").write(src[:fin] + ajout + src[fin:])

print(f"{len(nouvelles) - len(anciennes)} nouveaux textes, {len(nouvelles)} en tout")
sys.exit(subprocess.call([sys.executable, os.path.join(ICI, "gen_langues.py")]))
