# Consignes pour Claude — TICKET SMART

> **RÈGLE N° 1 : ÉCRIRE UNIQUEMENT EN FRANÇAIS**, y compris les messages pendant le travail.

## L'appli
- Android natif : **Kotlin + Jetpack Compose**, package `com.jmdargere.ticketsmart`, minSdk 30. Même esprit que Clean Smart et Scan Smart : bandeau bleu, gros boutons, très simple, on tutoie.
- Rôle : vérifier qu'on n'a pas payé plus cher que le prix affiché en rayon.
  1. Photos des étiquettes de prix en magasin (`Gemini.lireEtiquettes`).
  2. Photos du ticket de caisse (`Gemini.lireTicket`), plusieurs photos possibles pour un long ticket.
  3. `Gemini.apparier` associe lignes du ticket et étiquettes (repli local `Rapprocher.apparierLocal`).
  4. `Rapprocher.verifier` calcule les écarts. Les calculs ne sont JAMAIS faits par l'IA.
- Lecture par Gemini (clé gratuite Google AI Studio saisie dans les réglages, modèle `gemini-flash-latest`), car la lecture sur le téléphone ne sait pas lire le thaï. Thaïlande (฿) et France (€).
- Courses gardées dans `files/courses/*.json` (`data/Stockage.kt`). Aucune photo n'est gardée, seulement le texte lu.
- Code : `data/` (Modeles, Photos, Gemini, Rapprocher, Stockage), `AppViewModel.kt`, `ui/` (Theme, Composants, Ecrans).

## Version 1.6 : ticket thaï en français
- Résultat : nom français en grand, libellé d'origine en petit (`NomsArticle` ; l'inverse si l'appli est en thaï). Mode caisse et preuve : le thaï reste en premier.
- Écran `Ecran.TRADUCTION` (`ui/Traduction.kt`), bouton « Mon ticket en français » si le ticket contient du thaï. `Ticket.autres` = reste du ticket traduit
  (champ "autres" de `CONSIGNE_TICKET`, sans nom, téléphone ni numéro de carte). Anciens tickets : `Gemini.traduire` pour les articles sans nom français.

## Publication
- GitHub construit l'APK (`.github/workflows/build.yml`) : branche `claude/**` = préversion `test-N`, `main` = `apk-N`.
- Clé de signature dans les secrets GitHub `KEYSTORE_B64` et `KEYSTORE_PASSWORD` (alias `ticketsmart`), jamais dans le dépôt.
- Augmenter `versionCode` et `versionName` dans `app/build.gradle` à chaque version.
- Ne publier (git push sur `main`) que quand l'utilisateur le demande. Non compilé en local : vérifier le build GitHub, puis sur un téléphone.

## À faire ensuite (idées)
- Mise à jour depuis l'appli, plusieurs langues, sablier comme Clean Smart, scan du code-barres, comparaison entre magasins.

## Style des réponses
- Expliquer simplement, sans jargon ; l'utilisateur teste sur son téléphone Android.
