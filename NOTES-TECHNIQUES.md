# TakoLogs Android

Version Android native de TakoLogs (Kotlin + Jetpack Compose). C'est un portage de l'app iOS (`ios/`, version 50.0) : même format de journal, même serveur, même modèle de courbes, mêmes données de substances.

- Package : `com.takohelp.takologs` · version 50.1 (code 5010)
- Android 8.0 (API 26) et plus · cible API 35
- Français par défaut, anglais si le téléphone n'est pas en français

## Compiler

Il faut le JDK 17 et le SDK Android (API 37.1). Indique le SDK dans `android/local.properties` (`sdk.dir=…`) ou `ANDROID_HOME`.

```bash
cd android
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk (R8, ~3 Mo)
./gradlew testDebugUnitTest      # tests unitaires + captures d'écran (Robolectric)
./gradlew recordRoborazziDebug   # régénère les captures dans app/build/outputs/roborazzi/
```

**Signature :** pour l'instant la version release est signée avec la clé de debug, pour pouvoir l'installer directement (sideload). Avant le Play Store : crée une clé (`keytool -genkeypair -v -keystore takologs.jks -alias takologs -keyalg RSA -keysize 4096 -validity 10000`), garde-la **hors du dépôt** et remplace `signingConfig` dans `app/build.gradle.kts`. Ne perds jamais cette clé : les mises à jour en dépendent.

## Organisation

| Dossier | Contenu |
|---|---|
| `core/` | Données et logique sans interface : modèles (`Models.kt`), journal JSON + fusion de synchro (`JournalStore.kt`), catalogue et interactions (`Catalog.kt`), courbes (`Curve.kt`, même formule que `CurveMath` iOS), pharmacie et sevrage (`CareStores.kt`), compte / synchro / TakoAI (`Network.kt`), réglages (`Prefs.kt`) |
| `notify/` | Notification « Session en cours » (équivalent Android de la Live Activity), rappels de médicaments et de session, relance après redémarrage |
| `ui/` | Thème (Josefin Sans, palettes calculées depuis la teinte comme sur iOS), composants partagés, `Root.kt` (navigation, liens profonds) |
| `ui/screens/` | Un fichier par zone : accueil, logs, session, ajout de prise, note/point, substances, TakoAI, stats, pharmacie/sevrage/tolérance/ressources, réglages/compte |
| `assets/` | `substances.json`, `categories.json`, `alerts.json`, `resources.json`, `rdrTips.json`, `changelog.json` copiés de `ios/TakoLogs/Resources` |

Une seule source de vérité : le nom, l'emoji et la couleur d'une substance viennent partout de `Prefs.displayName/emoji/colorHex` (courbes, listes, notification, stats).

## Compatibilité avec iOS et le site

- **Journal** : même JSON (`experiences`, `tolerance`, `deleted`), lu de façon tolérante (nombres en texte, dates avec ou sans millisecondes). Les champs iOS inconnus d'Android (photos, audios, rythme cardiaque, pièces jointes des notes) sont **conservés** à la réécriture.
- **Synchro** : `auth-api.php` + `journal-api.php` (jeton Bearer). Même règle qu'iOS : la modification la plus récente gagne, une modification locale faite après la dernière synchro n'est jamais écrasée, les suppressions sont gardées.
- **Import** : export TakoLogs (JSON) et export PsychonautWiki Journal (substances perso comprises).
- **TakoAI** : `ai-send.php` ; la clé de l'IA reste sur le serveur.

## Vie privée

- Tout est stocké dans l'espace privé de l'app ; **sauvegarde Android désactivée** (`allowBackup=false`, règles d'extraction qui excluent tout).
- Jeton de session dans `EncryptedSharedPreferences` (Keystore Android).
- TakoAI ne reçoit un résumé du journal que si l'interrupteur « Utiliser mon journal » est activé (désactivé par défaut). Les actions de l'IA (ajouter une prise, créer une session) demandent toujours une confirmation ; la suppression par l'IA est refusée.

## Différences avec iOS

| iOS | Android |
|---|---|
| Live Activity / Dynamic Island | Notification permanente avec chrono et boutons Prise / Note / Point |
| Widgets | Pas fait (à prévoir : Glance) |
| App Intents / Siri | Raccourcis par appui long sur l'icône + liens `takologs://…` |
| HealthKit (rythme cardiaque) | Indisponible ; les données existantes sont conservées |
| Pièces jointes photo / audio | Conservées mais pas affichées |
| Apple Watch | — |

## Tests

- `core/CoreTest.kt` : lecture tolérante d'un journal iOS, aller-retour sans perte, règles de fusion, valeurs de courbe identiques à iOS, formats ISO, normalisation des voies.
- `ui/ScreenshotTest.kt` : rendu des écrans principaux avec des données de démo (accueil, logs, session, substances, fiche, TakoAI, Plus, sevrage, pharmacie, stats, ajout de prise).
