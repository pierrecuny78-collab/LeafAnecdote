# LeafAnecdote

Application Android de récits et d’anecdotes.

- Création d’histoires classées par type.
- Bibliothèque locale persistante.
- Partage et suppression des récits.
- Fonctionnement hors ligne.

GitHub Actions compile l’APK debug.

## Version 0.2.0
- 120 anecdotes intégrées en 12 catégories, anecdote du jour, hasard, quiz vrai/faux.
- Recherche, catégories, favoris, récents, tout visible dès l'entrée.
- Tes récits (ancien format `entries` relu exactement), catégories personnelles, édition, partage.
- Export/import JSON sans écraser, thèmes, taille de texte, journal de crash, mode sûr.
- Interface Android native sans dépendance externe (stabilité d'ouverture).

## Version 0.3.0 (deuxième passe)
- 192 anecdotes intégrées en 18 catégories (+72 : Musique, Cinéma, Nourriture,
  Technologie, Nature, Transports et renforts partout).
- À lire plus tard, déjà lues avec progression, tri (A→Z, catégorie, longueur,
  pas encore lues), recherche sans accents, liste paginée.
- Quiz vrai/faux et quiz « devine la catégorie », séries et meilleure série.
- Lecture : précédente/suivante dans la catégorie ; éditeur avec compteur et amorces ;
  renommer ses catégories. Mode calme, densité compacte, animations légères.
- Export/import JSON v3 fusionné (anciens formats toujours relus, récits intacts).
