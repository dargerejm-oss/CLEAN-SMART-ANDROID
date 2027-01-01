# Consignes pour Claude — CLEAN SMART

> **RÈGLE N° 1 : ÉCRIRE UNIQUEMENT EN FRANÇAIS**, y compris les messages pendant le travail.

## L'appli
- Android natif : **Kotlin + Jetpack Compose** (pas de WebView). Package `com.jmdargere.cleansmart`, minSdk 30.
- Doit rester **très simple** pour les clients : un gros bouton « Analyser », quelques cartes, un bouton « Nettoyer ».
  Les outils en plus vont dans la carte repliée « Plus d'outils » ; les options restent courtes et expliquées.
- Ne publier (git push) qu'à la fin d'un lot de travail, quand l'utilisateur le demande.
- Jamais de suppression directe : photos → corbeille Android (`MediaStore.createTrashRequest`),
  mails → corbeille du compte (IMAP MOVE), contacts → export .vcf avant suppression si la sauvegarde est active.
- Code : `data/` (moteur : MediaScanner, MailCleaner, ContactsCleaner, Backup, Settings), `AppViewModel.kt`, `ui/` (écrans).

## Version 2.3 : accueil en 3 blocs, analyse plus rapide
- 2.4.6 : « 🔋 Pour que ça reste allumé » (`ui/ResterAllume.kt`, ouvert depuis « Vider les caches ») : sur Xiaomi, le service d'accessibilité est arrêté pour la batterie (« Ce service ne fonctionne pas ») ; boutons vers Démarrage automatique, Batterie et Accessibilité (repli : fiche de l'appli), cadenas expliqué. Pages Xiaomi NON vérifiées sur un téléphone.
- 2.4.5 : le mode « tout seul » des caches ne repasse JAMAIS à la main (`vm.cachesSeul`) : appli ratée = sautée et listée à la fin (`cachesRatees`), arrêt seulement si les 4 premières ratent sans une réussite ; service démarré directement (`CacheAccessibility.enMarche.commencer`), service coché mais arrêté détecté (`CacheAuto.pret`), départ automatique au retour d'Accessibilité ; le pas à pas à la main n'est plus qu'un petit lien.
- 2.4.4 : « ⚡ Vider tout seul » (caches), essayé avec succès sur le Xiaomi de l'utilisateur. Service d'accessibilité `data/CacheAccessibility.kt` + `data/CacheAuto.kt` (libellés lus dans les réglages du téléphone, listes de secours), `res/xml/accessibility_cache.xml`. Android habituel : Stockage › Vider le cache. Xiaomi (`com.miui.securitycenter`) : « Effacer les données » (ouvre un menu) › « Vider le cache » › OK seulement si le titre est « Vider le cache ? » ; jamais « Effacer toutes les données ». Retour par la touche Retour ; 2 échecs de suite = arrêt (`CacheAuto.abandon`) et page décrite dans le journal du rapport. Non essayé sur d'autres marques. « Vider les caches » toujours visible : accueil › Plus d'outils, et bilan du Ménage complet. Page promo publique : artifact « Clean Smart » (copie dans `store/promo/clean_smart_promo.html`).
- 2.4.0 : ménage plus complet, sans nouvel écran. `data/Inutiles.kt` : groupe sûr « Journaux Xiaomi » (`MIUI/debug_log`) ; groupes « à décider » (jamais cochés, corbeille Clean Smart 7 jours) : enregistrements d'écran, corbeille de la Galerie Xiaomi (`MIUI/Gallery/cloud/.trashBin`, chemins NON vérifiés sur un téléphone, jamais `.secretAlbum`), paires RAW+JPEG (2 listes, `sansPartenaire` garde toujours un des deux), 30 plus gros fichiers hors photos/vidéos (≥ 100 Mo). `MediaScanner.messagerie` : médias LINE, Telegram, Instagram, TikTok, Facebook, Messenger, Snapchat, Viber, WeChat en plus de WhatsApp (catégorie « Médias des messageries », corbeille Android). `data/Applis.kt` : `Appli.preinstallee` + onglet « 🏭 Livrées avec le téléphone » (jamais ouvertes ; bouton vers la page d'Android pour « Désactiver »). Textes traduits dans les 16 langues par Claude (`store/i18n/textes_2_4_0.py`, `textes_2_4_0b.py`) : à faire relire par un locuteur si possible. Mode d'emploi refait en 16 langues (142 textes : « Médias des messageries » + 2 étapes de plus dans « Téléphone »), fiche « Nouveautés » (`NouveautesDialog`) et `store/nouveautes.json` mis à jour. PDF fabriqués sous Linux (Liberation Sans + Noto Color Emoji à la place de Segoe : aspect un peu différent). Non compilé en local : vérifier le build GitHub.
- 2.3.23 : bouton « 👁️ Lire » sur chaque ligne de la liste « à relire avant de jeter » (`MailRevueDialog`, `ui/MailsPlus.kt`) : ouvre `LireMail` (`ui/Abri.kt`, lecture seule, sans marquer « lu ») avant la corbeille, pour gros mails, vieux mails, newsletters… ; pas pour le spam (autre dossier) ; 1 texte (`store/i18n/textes_2_3_23.py`). Non compilé en local.
- 2.3.22 : suppression des fiches de contacts par l'adresse de chaque fiche (`ContentUris.withAppendedId(Contacts.CONTENT_URI, id)`) : l'ancienne suppression par « _id=? » sur `Contacts.CONTENT_URI` pouvait ne rien supprimer sans erreur (cause probable du bouton rouge « Voir et choisir » qui ne faisait rien, NON vérifiée sur un téléphone) ; si 0 fiche est supprimée, l'appli le dit (« Android n'a supprimé aucune fiche… ») au lieu de « ✅ 0 fiche supprimée » ; 1 texte (`store/i18n/textes_2_3_22.py`).
- 2.3.21 : le bouton Corbeille de « Newsletters et pubs » ne répondait plus « Aucun mail à jeter ici » alors que la carte comptait des mails : `MailResult.newsUids` (UID des newsletters jetables relevés par le scan, jamais les expéditeurs importants) est utilisé par `vm.trashNewsletters` ; les compteurs newsletters / gros mails / vieux mails ne comptent plus les mails des expéditeurs importants (jamais jetés). Non compilé en local : vérifier le build GitHub, puis sur un téléphone.
- 2.3.20 : mode d'emploi à jour dans les 16 langues (PDF) : « Où part ma place ? », « Le conseil sous l'anneau » (accueil) et section « Contacts » (Plus d'outils › Photos) ; 11 textes de plus (`store/manuel/textes/<code>.txt`, numéros décalés : 141 textes).
  Fabrication sous Linux possible : `CS_FONTS=<dossier avec segoeui.ttf, segoeuib.ttf, seguisb.ttf, seguiemj.ttf ou équivalents (Liberation Sans, Noto Color Emoji)> python store/manuel/make_manual.py` (FR/EN), puis `python store/manuel/manuel_langues.py` (14 autres, `google-chrome` sans fenêtre ; sous Windows : Edge). Les traductions des 11 nouveaux textes sont de Claude : à faire relire par un locuteur si possible.
- 2.3.19 : contacts « Voir et choisir » (`ui/ContactsChoix.kt`) : numéros sans nom et noms sans numéro ni mail, choisis fiche par fiche, supprimés seulement après accord (.vcf d'abord) ; 37 textes (`store/i18n/textes_2_3_19.py`).
- 2.3.18 : le bouton du bas des écrans plein écran ne passe plus sous les boutons de navigation d'Android.
- 2.3.17 : conseil touchable sous l'anneau de santé (`MonTelephone(ouvrirSante)`, `vm.ActionSante`) : « +10 points : choisis un dossier de sauvegarde » ouvre le bon écran puis propose le suivant.
- 2.3.16 : (1) « 📊 Où part ma place ? » : `data/Place.kt` (`Place.mesurer` : `StorageStatsManager.queryExternalStatsForUser` + `queryStatsForUser` avec l'accès aux données d'utilisation ;
  sans lui, seulement photos et vidéos par MediaStore) + `ui/Place.kt` (`Ecran.PLACE` : anneau + une barre par famille, la plus grosse d'abord ; chaque ligne ouvre l'outil qui nettoie : photos, applis, caches, fichiers inutiles) ;
  lien sous la note de santé de l'accueil (`MonTelephone(openPlace)`), lecture seule, `vm.chargerPlace()`. (2) Contacts (`data/ContactsCleaner.kt`) : en plus des doublons exacts, `proches` (même numéro, noms différents)
  à RÉUNIR par `AggregationExceptions.TYPE_KEEP_TOGETHER` (rien n'est supprimé, « Séparer » dans Contacts d'Android), `vides` (ni nom, ni numéro, ni mail, aucune donnée : seules fiches supprimables, .vcf d'abord),
  `sansNom` et `sansCoordonnees` seulement listés + bouton « Ouvrir mes contacts ». Carte dans la section CONTACTS de `ui/App.kt` ; `vm.reunirContacts()`, `vm.supprimerContactsVides()`.
  Idée venue d'une appli concurrente (tableau de stockage) ; rien copié. 41 textes (`store/i18n/textes_2_3_16.py`, `_16b.py`). Non compilé en local : vérifier le build GitHub, puis sur un téléphone.
- 2.3.14 (suite) : (1) « 👯 Doublons de fichiers » dans `data/Inutiles.kt` (documents, musiques, archives ≥ 20 Ko identiques : taille → MD5 des 64 premiers Ko → MD5 complet, un exemplaire gardé, `sur=false`, corbeille Clean Smart 7 jours, 90 s maximum) ;
  (2) sauvegarde vers un cloud : `Backup.cloud(tree)` reconnaît OneDrive/Dropbox/Google Drive/Nextcloud d'après l'autorité du dossier choisi (sélecteur Android) ; seulement un texte d'explication à l'étape 4 (`vm.backupCloud()`), PAS de code d'envoi propre ; Google Drive n'expose pas toujours un dossier inscriptible : à vérifier sur un téléphone ;
  (3) « 📈 Mon historique » : `data/Historique.kt` (totaux par mois, prefs « historique », alimenté par `addFreed` et `Night`) + `ui/Historique.kt` (`HistoriqueDialog`, 6 barres) ouvert depuis `MonTelephone`. 11 textes de plus (`store/i18n/textes_2_3_14b.py`), 5 de plus au mode d'emploi.
- 2.3.14 : « 🧊 Vider les caches" (Facebook, WhatsApp, Chrome…). Android interdit de vider le cache des autres applis : `data/Caches.kt` MESURE
  (`StorageStatsManager`, avec « Accès aux données d'utilisation », applis lançables y compris celles livrées avec le téléphone, cache ≥ 50 Mo),
  `ui/Caches.kt` (écran `Ecran.CACHES`) emmène appli par appli sur sa page Android (Stockage › Vider le cache), remesure au retour (`vm.cachesRetour`,
  ON_RESUME ≥ 1,2 s après l'ouverture), ouvre la suivante toute seule après 2,5 s, bilan « Place libre : A → B ».
  Entrées : écran Téléphone (`Inutiles`, `openCaches`), BONUS bleu dans le Bilan du Ménage complet (jamais dans « Fais tout pour moi », jamais dans l'étape 2 :
  elle demande 2 touches par appli), bouton « 🧊 Caches » du widget (`Widget.OUVRIR_CACHES`) et notification du rappel (`Night.notify(..., ouvrirCaches)`).
  Rappel du mois (`Night`, notif 9) si le total des caches dépasse 1 Go ; `Caches.noter` garde la taille juste après un vidage, d'où « Revenu : +X en N jours »
  (`CacheAppli.regonfle`). Nouveau groupe « 💬 Vieux fichiers de messagerie » dans `data/Inutiles.kt` (notes vocales, audios, documents WhatsApp/Telegram > 6 mois,
  corbeille Clean Smart 7 jours ; les photos/vidéos restent dans « Médias WhatsApp »). 44 textes (`store/i18n/textes_2_3_14.py`), mode d'emploi refait dans les 16 langues
  (4 textes de plus : `store/manuel`). Pas d'emoji au milieu d'une étape du manuel. Non compilé en local : vérifier le build GitHub, puis sur un téléphone.
  Pour Google Play : MANAGE_EXTERNAL_STORAGE, REQUEST_INSTALL_PACKAGES et PACKAGE_USAGE_STATS demandent une justification ; la mise à jour par l'appli n'est pas permise sur Play.
- 2.3.13 : (1) journal de bord `data/JournalMail.kt` (`files/journal_clean_smart.txt` : temps par mail et soucis, JAMAIS d'objet ni de contenu) ;
  (2) « Envoyer le rapport à l'auteur » (Options › Réglages avancés, `Contact.rapport`) : mail déjà rempli avec version, téléphone, place et les 60 dernières lignes du journal ;
  (3) sauvegarde des mails « reprise » (`ReprisMails` : uid déjà copiés mémorisés par compte + dossier, oubliés après 7 jours ou quand tout est fini, index.html mis à jour tous les 50 mails) ;
  (4) `forEachMail` rend des `Saute(uid, objet)` ; `vm.mailSautes` + `vm.mailReessayer()` ; `CarteSautes` (ui/Aide.kt) sous l'étape mails de l'accueil, du Ménage guidé et de « Sauver des mails » ;
  (5) « Quoi de neuf » dans le bandeau orange : `store/nouveautes.json` (fr/en) est mis dans `version.json` par le workflow (jq), lu par `MiseAJour.notes` ;
  (6) alerte rouge si un mail important (`aGarder`) est sauté (`vm.mailSautesImportants`) ; (7) petit « ❓ » dans la barre du haut (`AideDialog`, `texteAide`) ;
  (8) fiche « Nouveautés » (`NouveautesDialog`) une seule fois après une mise à jour (pref `accueil.nouveautes`, jamais sur une installation neuve).
  Pour la prochaine version : changer le texte de `NouveautesDialog` et `store/nouveautes.json`. Non compilé en local : vérifier le build GitHub, puis sur un téléphone.
- 2.3.12 : (1) mails beaucoup plus rapides : JavaMail lisait par morceaux de 16 Ko (`mail.imaps.fetchsize` = 256 Ko dans `connect()`).
  (2) sablier vivant : `BusyDialog` lui donne l'horloge de l'écran (`withFrameMillis`, indépendante des animations coupées par le
  téléphone et du pourcentage) ; `Sablier(horloge = …)` dessine des grains qui tombent et un léger balancement.
  (3) petit tableau d'activité sous la barre (`TableauActivite` : dernière nouvelle, données traitées, vitesse, point vert qui clignote),
  alimenté par `data/Activite.kt` (octets lus/copiés, remis à zéro dans `run()`) et `Busy.maj`.
  (4) « 👁️ Voir ce qu'il y a dedans » avant de vider une corbeille : `CorbeilleVue` + `LigneCorbeille` (Components.kt), bouton « Voir » sur la
  ligne de l'accueil, dans la confirmation « Vider la corbeille ? » (`Confirm.voir`), dans la carte orange « Bientôt effacées » et dans
  « Corbeille Clean Smart » (`Inutiles.contenuCorbeille`). Non compilé en local : à vérifier sur le build GitHub, puis sur un téléphone.
- 2.3.11 : sauvegarde des mails importants qui ne bloque plus (étape 4 du Ménage complet, « Sauvegarde des mails » choisis).
  `Backup.saveMail` télécharge le mail UNE seule fois (fichier temporaire, puis `SharedFileInputStream`) au lieu d'une fois + une par
  pièce jointe ; les noms de fichiers déjà présents sont lus une fois par dossier (`nomsDans`, `nouveauLot()`), car `DocumentFile.findFile`
  relit tout le dossier à chaque appel (très lent sur clé USB / carte SD avec des milliers de PDF).
  `MailCleaner.forEachMail` affiche le nom du mail en cours, saute un mail qui dépasse `DELAI_MAIL_S` (240 s) ou que la messagerie
  n'envoie pas, se reconnecte, et retourne la liste des mails sautés (dite à la fin par `texteSautes`). Non compilé en local
  (pas d'Android SDK dans l'environnement de Claude) : à vérifier sur le build GitHub puis sur un vrai téléphone.
- 2.3.9 : sablier qui ne reste plus figé. Pendant « Fais tout pour moi », un seul départ (`chaineDebut`) et un seul état
  (`EtatSablier`, gardé dans le ViewModel, `vm.etatPour`) pour toutes les étapes : plus de remise à zéro entre deux étapes.
  Étape silencieuse : le % continue doucement (au moins 0,15 %/s, limite +1 % toutes les 4 s, 6 % au plus) ; sans nouvelle
  depuis 8 s, le temps restant affiche « calcul… ». `progress()` ne jette plus une valeur différente de la dernière affichée.
  Non testé sur l'émulateur (il se fermait tout seul) : à vérifier sur un vrai téléphone.
- 2.3.7 : Options › Réglages avancés › « Revoir ce que j'ai gardé » (`vm.oublierGardes`) : efface la mémoire des photos et expéditeurs gardés.
- 2.3.6 : tri des photos en mosaïque par défaut (`ui/Mosaique.kt`, toucher = à jeter, appui long = en grand ; « Voir une par une »),
  « ⚡ Fais tout pour moi » à l'étape 1 (`vm.pcAuto`, `parcoursAutoSuite` : sans-risque nettoyé, personnel gardé SANS le noter, bilan),
  « Tout garder » aussi pour les expéditeurs (`vm.mailATrier`, `files/expediteurs_gardes_tri.txt`),
  alerte 5 jours avant l'effacement définitif de la corbeille Android (`data/SuiviCorbeille.kt` : notification de nuit + carte orange
  sur l'accueil « Les remettre / Laisser partir »), sauvegarde avant de jeter RELUE photo par photo (`backup.alreadySaved`),
  même lien « Passer cette étape › » en bas des étapes 2 à 4.
- 2.3.5 : « ✋ Tout garder, ne rien trier » dans le tri des photos (`vm.swipeToutGarder`) et à l'étape 3 du Ménage complet
  (`vm.photosToutGarder`) ; les photos gardées au tri sont notées dans `files/photos_gardees_tri.txt` et ne sont plus reproposées.
- Accueil (`Accueil` dans `ui/App.kt`) : carte « mon téléphone » (`MonTelephone` : note de santé dans le cercle + place libre),
  un seul gros bouton vert (`GrosBouton`, dit ce qu'il va faire), « Plus d'outils » replié (Photos, Téléphone, Mails, sauvegarde,
  Google/iCloud, mode d'emploi). Annuler / vider la corbeille sur une petite ligne seulement si utile.
- `MediaScanner.Memoire` : empreintes, netteté, yeux fermés gardés dans `files/mesures_photos.txt` (clé + taille + date) ;
  une 2e analyse ne mesure que les nouvelles photos.
- Sablier (`BusyDialog`) : temps restant d'après la vitesse récente, lissé ; l'avancement affiché glisse entre deux nouvelles (2.3.1).
- Mode d'emploi refait en 2.3.2 (accueil 3 blocs + Ménage complet en 5 écrans), 103 textes ; l'écran propose les 16 langues.
  Pas d'emoji au milieu d'une étape dans make_manual.py (reportlab les dessine en carrés).

## Version 2.2 : Ménage complet en 5 écrans (`ui/Parcours.kt`, `vm.parcours*`)
- La tuile verte de l'accueil (et le widget, la note de santé) ouvre le parcours : 1 Je regarde tout (rien n'est touché)
  → 2 Sans risque, vert (fichiers inutiles sûrs + photos sûres + pubs/newsletters/notifications/doublons + spam, un seul bouton)
  → 3 À toi, orange (le personnel : photos douteuses, expéditeurs inconnus, en glissant) → 4 À l'abri → 5 Bilan.
- Règle mails changée (accord de l'utilisateur) : les mails SANS RISQUE et le spam partent sans relecture (corbeille du
  compte, 30 jours ; « Voir » permet d'en garder). Les mails personnels passent toujours par le tri. Jamais les importants.
- Bilan : « Annuler le ménage d'aujourd'hui » remet les photos (liste `pcPhotos`) et les mails (Message-ID, `MailCleaner.restoreIds`).
- Accueil : feu vert/orange (`FeuMenage`). Ménage du dimanche : aussi pubs, newsletters, doublons.
- Mise à jour : l'appli télécharge l'APK et l'installe elle-même (`MiseAJour.telecharger/installer`, PackageInstaller,
  REQUEST_INSTALL_PACKAGES) ; repli sur le navigateur si ça échoue.
- Nouveaux textes : les ajouter dans un fichier comme `store/i18n/textes_2_2.py` puis `python store/i18n/ajouter_textes.py <fichier>`
  (renumérote les langues, ajoute l'anglais dans TrEn.kt, refait les tables).
- Tester sur l'émulateur sans la vraie clé : clé de test jetable (KEYSTORE_FILE/KEYSTORE_PASSWORD) + ANDROID_HOME ;
  il faut alors désinstaller l'appli de l'émulateur (signature différente).

## Version 2.1 : 16 langues
- Langues (`Tr.CODES`) : fr en es pt de it th hi zh ar id ja ko tr vi el. Option Langue : 0 = comme le téléphone, sinon 1 + index.
  Arabe = écran de droite à gauche (`Tr.rtl`). Repli : langue → anglais (`TrEn.kt`) → français.
- Tables `app/src/main/assets/i18n/<code>.txt` générées par `python store/i18n/gen_langues.py` à partir de
  `store/i18n/langues/cles.json` (textes français numérotés) et `langues/<code>.txt` (« numéro<TAB>traduction »).
  Nouveau texte : l'ajouter à cles.json (ordre trié) et dans chaque fichier de langue, sinon il s'affiche en anglais.
- Mode d'emploi : FR/EN par `store/manuel/make_manual.py` ; les 14 autres par `store/manuel/manuel_langues.py`
  (textes dans `store/manuel/textes/<code>.txt`, numérotation = `manuel_langues.py numeros`, PDF imprimé par Edge).
- Mise à jour : vérifiée à chaque retour dans l'appli (au plus toutes les 10 min ; avant 2.2.2 : 3 h, la nouvelle version restait invisible).
- 2.1.1 : les APK publiés sont des « release » allégés (R8 + `app/proguard-rules.pro`, seulement ARM) : 28 Mo au lieu de 80.
  Après un changement de bibliothèque, tester l'APK sur l'émulateur (AVD Medium_Phone_API_37.0) avant de publier.

## Version 2.0 (publiée en apk-33)
- Accueil : tuile verte « Ménage complet » (photos → téléphone → mails) + 3 portes : 📸 Photos (`Ecran.PHOTOS`),
  🧹 Téléphone (`ui/Inutiles.kt`, `data/Inutiles.kt`), ✉️ Mails. Quitter Google/iCloud dans une carte plus discrète.
- Google/iCloud : mode « Tout automatique » (`data/AutoGoogle.kt`, service de premier plan, surveille Download, MANAGE_EXTERNAL_STORAGE),
  « Libérer Google » bloqué tant que la copie n'est pas complète, « Vérifier le disque », rappel tous les 2 mois (Night).
- Rafales : yeux fermés écartés (ML Kit face-detection, `data/Yeux.kt`). Sablier repris de Nettoyage Pro (`Sablier`).
- Mails : rien ne part sans la liste à relire (`MailRevueDialog`, `vm.mailVoir`), règles par expéditeur toujours jeter /
  toujours garder / me prévenir (`data/Regles.kt`, alertes toutes les 15 min), boîte protégée « Protégés/Banque… Famille »
  (Gmail = libellé, autres = déplacé), Spam vers la corbeille, bilan téléphone / boîte mail.
- Aussi : gestionnaire d'applis (`data/Applis.kt`, `ui/Applis.kt`, accès aux données d'utilisation), note de santé 0-100
  (`vm.sante`, `ui/Sante.kt`), ménage automatique du dimanche (option `sundayClean`, `Night.menageDuDimanche`), Options
  simplifiées (3 cartes + « Réglages avancés » replié), photos du ménage sûr visibles avant de jeter (`PhotoRevueDialog`),
  iCloud renommé « Récupérer mes photos iCloud (ancien iPhone) ».
- Version PC à part : `Documents/CLEAN_SMART_PC` (Python/Tkinter → .exe, publiée en pc-1.3).

## Version 1.8
- Interface en anglais : les textes restent en français dans le code, enveloppés dans `Tr.t("...", args)` (`Tr.kt`) ;
  dictionnaire `TrEn.kt` généré. Pour un nouveau texte : `python store/i18n/i18n.py extract . cles.json`, ajouter la
  traduction dans `store/i18n/en.py`, puis `python store/i18n/gen_tren.py store/i18n/en.py cles.json app/src/main/java/com/jmdargere/cleansmart/TrEn.kt`
  (et `i18n.py apply .` pour envelopper les nouveaux textes). Option Langue : auto / français / anglais.
- Widget (`Widget.kt`, place libre + bouton Ménage), mode démonstration (`data/Demo.kt`, actions simulées),
  « Quitter iCloud Photos » (même moteur `GoogleExport` avec `SourceExport.ICLOUD`, dates du « Photo Details.csv »).

## Version 1.7
- Google Photos = un seul tableau de bord (circuit animé, jauge, 5 étapes repliables, liste des fichiers 001…,
  modèle de la page Takeout, notification de fin de fichier, fichier déjà fait détecté).
- Moteur Google : 1 seule lecture via la table des matières (commons-compress), repli pas à pas si ZIP incomplet,
  noms gardés en mémoire, morceaux de 1 Mo, netteté calculée en parallèle. Sauvegarde normale accélérée aussi.
- Accueil de bienvenue (4 pages) au 1er lancement ; mise à jour en un geste (`data/MiseAJour.kt` + `version.json` publié
  par le workflow, vérifié 1 fois par jour, bandeau orange sur l'accueil).
- À faire ensuite (demandé « fais tout ») : interface anglaise, « Quitter iCloud Photos », mode démo, widget.

## Version 1.6 : onglet « Quitter Google Photos » (`data/GoogleExport.kt`, `ui/GooglePhotos.kt`)
- Google n'autorise plus la lecture de toute la photothèque par une appli : on passe par Google Takeout (ZIP de 2 Go).
- 7 écrans : bienvenue, place nécessaire, disque, export Takeout, traitement ZIP par ZIP, rapport, libérer (manuel).
- Range par année (`Google Photos/AAAA/AAAA-MM-JJ_nom`), dates depuis les .json Google (sinon EXIF), doublons par MD5,
  rafales (15 s + dHash) : la plus nette gardée, chaque copie relue et comparée, Gmail .mbox → `Mails Gmail/AAAA` + PDF + index.html.
- Sécurités : vérifs avant (téléphone ≥ 300 Mo, place disque ≥ taille ZIP, disque accessible, batterie), vidéos copiées
  directement sur le disque, empreintes mémorisées une par une (reprise sans doublon), arrêt propre si plein, ZIP abîmé détecté,
  écran gardé allumé, ZIP supprimable seulement si tout est vérifié, écran « Si ça bloque ».
- Idées proposées non faites : interface anglaise, « Quitter iCloud Photos », mode démo, widget, yeux fermés, vérif mensuelle.

## Version 1.5
- Interface claire comme Mail Simple / Photo Simple : bandeau bleu, grandes tuiles de couleur, sablier avec
  temps passé / restant / %, bandeau vert « TERMINÉ ».
- Ménage guidé photos (4 étapes : ménage sûr, vérifier en glissant, sauvegarder SEULEMENT les bonnes + « Mes meilleures »,
  libérer) et Ménage guidé mails (ménage sûr, tri par expéditeur, mettre l'important à l'abri, libérer) + « Se désabonner ».
- La sauvegarde (manuelle et de nuit) ne copie jamais les doublons, rafales en trop, ratées, captures.
- « Sauvegarder avant de supprimer » désactivé par défaut.

## Fonctions (version 1.3)
- Photos : doublons, rafales, ratées (floues/sombres/claires/petites, sévérité réglable), captures, grosses vidéos,
  WhatsApp, plus gros fichiers, tri rapide (glisser), corbeille (vider), « J'ai fait une bêtise », envoyer, protéger
  (= favori Android), compression vidéo 720p (Media3), PDF souvenir, « Libérer la place » (photos > N mois déjà sauvegardées).
- Nuit (`data/Night.kt`, WorkManager) : sauvegarde auto, alerte < 1 Go, rapport du mois.
- Mails : newsletters, gros, vieux, doublons ; importants jamais touchés (`MailTri`) ; factures/colis/voyages (lecture
  seule) ; quota ; remettre depuis la corbeille ; sauvegarde de mails choisis + archive `CleanSmart/Mails/index.html`.
- Reprend l'esprit de Mail Simple et Photo Simple : l'essentiel à l'écran, le reste dans « Plus d'outils ».
- Pas encore repris : yeux fermés, RAW+JPEG, rapatrier une autre boîte, mail attendu, expéditeurs bloqués la nuit,
  sauvegarde Wi-Fi vers le PC (SMB).

## Mode d'emploi
- PDF intégrés FR + EN dans `app/src/main/assets/`, affichés dans l'appli (écran `ui/Manual.kt`).
- Pour les modifier : éditer `store/manuel/make_manual.py` puis `python store/manuel/make_manual.py`.

## Publication
- GitHub construit l'APK et l'AAB à chaque envoi (`.github/workflows/build.yml`).
- Clé de signature privée dans les secrets GitHub `KEYSTORE_B64` et `KEYSTORE_PASSWORD` (jamais dans le dépôt).
- Augmenter `versionCode` et `versionName` dans `app/build.gradle` à chaque nouvelle version.
- Deux versions (flavors Gradle) : `complet` → CLEAN_SMART.apk et `essai` (30 jours, `data/Essai.kt`) → CLEAN_SMART_TEST_30_JOURS.apk.
- Liens : https://github.com/dargerejm-oss/CLEAN-SMART-ANDROID/releases/latest/download/CLEAN_SMART.apk
  et https://github.com/dargerejm-oss/CLEAN-SMART-ANDROID/releases/latest/download/CLEAN_SMART_TEST_30_JOURS.apk

## Style des réponses
- Expliquer simplement, sans jargon ; l'utilisateur teste sur son téléphone Android.
