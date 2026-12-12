# Velox Launcher

Un lanceur Android natif **ultra-léger, fluide à 120 Hz et moderne** (style Pixel / HyperOS léger), spécialement optimisé pour le **Xiaomi Redmi Note 10 Pro (2021, 64 Go, AMOLED 120 Hz)** sous **Android 13 / MIUI 14.0.9**.

## Points forts & Optimisations Redmi Note 10 Pro

- **Empreinte ultra-légère (64 Go friendly)** : Kotlin natif + Android Views + minification R8, zéro SDK publicitaire, zéro télémétrie réseau, APK minuscule (~2 Mo).
- **Fluidité 120 Hz constante** : `RecyclerView` avec `DiffUtil`, IDs stables, cache LRU d'icônes en mémoire (zéro I/O sur le thread UI), animations à ressort (`SpringAnimation`) et index alphabétique tactile A–Z avec retour haptique.
- **AMOLED Noir Pur & Material You (Android 13)** :
  - Mode verre dépoli transparent (fond d'écran visible) ou **Noir Pur `#000000` AMOLED** pour préserver l'autonomie.
  - Prise en charge de **Material You (`DynamicColors`)** et des **icônes thématiques monochromes Android 13**.
- **Widget intelligent intégré** : horloge, date localisée, niveau de batterie, **jauge stockage 64 Go** (alerte visuelle < 10 Go / < 5 Go) et RAM libre en temps réel.
- **Recherche instantanée d'applications** : insensible aux accents français (`tel` → *Téléphone*, `para` → *Paramètres*), recherche par acronyme (`ps` → *Play Store*), ouverture auto du clavier en option et **lancement instantané** lorsqu'un seul résultat correspond.
- **Gestes natifs MIUI-friendly** :
  - **Glisser vers le haut** : ouvre le tiroir d'applications 120 Hz.
  - **Glisser vers le bas** : abaisse le volet de notifications.
  - **Double-tap sur l'écran d'accueil** : verrouille l'écran via `GLOBAL_ACTION_LOCK_SCREEN` (conserve le déverrouillage par **empreinte latérale**).
  - **Appui long sur une icône** : épingler sur l'accueil, ajouter au dock (5 slots), masquer, infos appli ou désinstaller.
- **Assistant anti-kill MIUI 14 intégré** : raccourcis directs vers le lanceur par défaut, Accessibilité, Démarrage automatique MIUI (`SecurityCenter`) et Économiseur de batterie (`PowerKeeper` → *Pas de restrictions*).

> **Note concernant les gestes système sous MIUI 14.0.9** : Xiaomi verrouille les gestes de navigation plein écran au lanceur MIUI d'origine. Velox s'intègre proprement bord à bord avec la barre 3 boutons et compense grâce à ses propres gestes d'accueil.

## Installation sur Redmi Note 10 Pro

1. Téléchargez le fichier `VeloxLauncher-v1.0.0-release.apk` depuis la section **Releases** du dépôt.
2. Sur le téléphone, ouvrez l'APK et autorisez l'installation depuis la source (Navigateur / Fichiers).
3. Ouvrez **Velox Launcher**, puis appuyez sur l'icône d'engrenage (Paramètres) en bas à droite de la barre de recherche :
   - **Lanceur par défaut** → sélectionnez *Velox Launcher*.
   - **Gestes Double-Tap & Notifications** → activez le service d'accessibilité *Velox* (aucune donnée d'écran n'est lue).
   - **Démarrage automatique MIUI** → activez pour Velox.
   - **Économiseur de batterie MIUI** → sélectionnez **Pas de restrictions**.

## Compiler depuis les sources

Prérequis : JDK 17+ et Android SDK (API 34).

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

L'APK compilé se trouve dans `app/build/outputs/apk/release/`.
