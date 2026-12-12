# Velox Launcher v2.0.0

Un lanceur Android natif **ultra-léger, fluide à 120 Hz, sans boutons et moderne** (style Pixel / HyperOS), conçu spécifiquement pour le **Xiaomi Redmi Note 10 Pro (2021, 64 Go, AMOLED 120 Hz)** sous **Android 13 / MIUI 14.0.9**.

## Téléchargement direct (APK signé v2, ~2,5 Mo)

- **Velox Launcher v2.0.0** : https://github.com/Paulow78/VeloxLauncher/raw/main/dist/VeloxLauncher-v2.0.0-release.apk
- **Zéro permission sensible** : uniquement `EXPAND_STATUS_BAR` et `VIBRATE` (ni Internet, ni Accessibilité, ni `QUERY_ALL_PACKAGES`) pour éviter les faux positifs Play Protect.

## Nouveautés majeures v2.0.0

- **Navigation plein écran sans boutons (MIUI 14.0.9)** :
  - Mode immersif intégré (masque la barre de boutons sur l'accueil, le Hub et le tiroir) + **pilule gestuelle HyperOS** en bas.
  - Gestes complets dans le launcher : glisser haut / pilule = tiroir 120 Hz, glisser bas = notifications, glisser droite = **Velox Hub**, glisser bord gauche = retour, double-tap configurable.
  - **Assistant gestes globaux MIUI 14 sans root** : détection en direct de `force_fsg_nav_bar` et copie en 1 tap de la commande ADB/Shizuku (`adb shell settings put global force_fsg_nav_bar 1`).
- **Dossiers modernes 2×2** sur l'écran d'accueil : aperçu de 4 mini-icônes, renommage, ouverture modale animée avec flou GPU.
- **Panneau latéral Velox Hub** (100 % hors ligne) :
  - Tableau de bord Redmi Note 10 Pro avec barres de progression **Stockage 64 Go**, **RAM**, **température batterie (°C)** et **fréquence 120 Hz**.
  - Raccourcis système 1-tap (Wi-Fi, Bluetooth, Affichage 120 Hz, Stockage).
  - **Bloc-notes rapide** sauvegardé instantanément + bande d'applis fréquentes.
- **Tiroir 120 Hz enrichi** :
  - **Flou GPU natif Android 13** (`RenderEffect`).
  - **Catégories automatiques** (Toutes, Réseaux, Média, Outils, Jeux, Système).
  - **Calculatrice instantanée** directement dans la barre de recherche (`24*15`, `3,5×3`, `(12+8)/4` — tap pour copier).
  - **Raccourcis dynamiques Android 13** à l'appui long sur une icône + **renommage d'application**.
- **Personnalisation complète & AMOLED** :
  - 3 styles d'horloge (*Pixel Minimal*, *HyperOS Centré*, *Compact*), 3 tailles d'icônes, 3 niveaux d'assombrissement du fond, **Mode Noir Pur AMOLED (`#000000`)**, **Écran Veille AMOLED Noir Pur** au double-tap, et **icônes thématiques Material You Android 13**.
  - **Export / Import JSON** de la configuration via le presse-papiers.

## Garder les gestes sans boutons dans TOUTES les applis sur MIUI 14.0.9 (sans root)

Sur MIUI 14.0.9, Xiaomi désactive ses propres gestes dès qu'un lanceur tiers est actif. Pour obtenir une expérience 100 % sans boutons partout :

1. Installez **Velox Launcher v2.0.0** et définissez-le comme lanceur par défaut.
2. Installez un gestionnaire de gestes latéraux depuis le Play Store (ex. **UbikiTouch** ou **Edge Gestures**) pour Retour / Accueil / Récents dans vos autres applis.
3. Masquez définitivement la barre 3 boutons MIUI sans root via PC (ADB) ou **Shizuku / LADB** :
   ```bash
   adb shell settings put global force_fsg_nav_bar 1
   ```
   *(Pour rétablir les 3 boutons à tout moment : `adb shell settings put global force_fsg_nav_bar 0`.)*

## Compiler depuis les sources

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```
