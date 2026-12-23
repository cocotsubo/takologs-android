# TakoLogs — Lot 11 (15/12/2026) : version Android 50.0

Branche `android/v1`. Statut : **À tester sur un vrai téléphone** (compilé, tests automatiques passés, pas d'émulateur disponible pour l'essai manuel).

## Ce qui a été fait
- Nouvelle app Android native dans `android/` (Kotlin, Jetpack Compose), parité fonctionnelle avec l'app iOS 50.0 — voir `android/README.md`.
- Écrans : onboarding, accueil (session en cours avec chrono et courbe, alertes d'interaction, actions rapides, prochain médicament, dernières sessions, alertes labo, conseil RdR du jour, blocs masquables), logs (recherche, filtres), session (courbes par substance, doses, échelle de Shulgin, timeline, notes, partage, suppression), ajout / modification de prise (guides de dose, avertissements, confirmation des doses fortes), note et « faire un point » (symptômes, carte d'urgence), substances (recherche, catégories, favoris, fiches, substances personnalisées, surnom/emoji/couleur), TakoAI, statistiques et rapport pour un médecin, pharmacie, sevrage, tolérance, ressources et urgences, réglages, compte et synchro.
- Notifications : « Session en cours » permanente (Prise / Note / Point), rappels de médicaments avec bouton « Pris » et alerte de stock bas, rappels de note / de point pendant une session (délais réglables).
- Raccourcis d'icône et liens `takologs://add|current|note|checkin|new|stats|pharmacy|session/<id>`.

## Tâches Notion traitées par ce lot
| Tâche | Où | Preuve |
|---|---|---|
| Version Android | `android/` | APK debug + release compilés, 8 tests passés, 0 erreur lint |
| Pharmacie : ajout, modification, suppression, persistance | `CareStores.kt`, `CareScreens.kt` | Capture `09-pharmacie` ; à tester sur appareil (rappels) |
| Tolérance : espace de suivi, jamais d'incitation à augmenter | `CareScreens.kt` (`ToleranceScreen`) | Texte sur les limites affiché en tête |
| Notifications personnalisées pendant une session | `notify/Notifications.kt`, Réglages | Délais réglables ; à tester sur appareil |
| TakoAI : permission explicite pour les données du journal | `ChatScreen.kt` | Interrupteur désactivé par défaut ; aucune donnée envoyée sans lui |
| TakoAI : séparer faits / estimations / données perso, signaler les interactions sans garantir | `Network.kt` (prompt système), `ChatScreen.kt` | Prompt + confirmation de chaque action |
| Sevrage : calendrier de progression, journal quotidien, ressources, stats, rappel médical | `CareStores.kt`, `CareScreens.kt` | Capture `08-sevrage` |
| Liens réseaux sociaux | `MoreStats.kt` | Liens repris de l'app iOS ; à vérifier en les ouvrant |
| Mode sombre, réduction des animations, accessibilité de base | `Theme.kt`, Réglages | Thème clair/sombre/système, option « Réduire les animations » |

## Corrections pendant le lot
- Bouton flottant de la pharmacie en violet Material par défaut → couleurs du thème (`Theme.kt`, `primaryContainer`).
- R8 : règles `-dontwarn` pour Tink (`proguard-rules.pro`).
- Lint : `StateFlow.value` lu pendant la composition (`GoalDialog`), récepteur de démarrage qui acceptait n'importe quelle action (`BootReceiver`).

## Toujours bloqué (même raisons qu'au lot 10)
| Tâche | Ce qu'il faut |
|---|---|
| Social : partage en direct, contacts, invitations (lot 08) | Un serveur temps réel et des comptes |
| Alertes de résultats de labo (lot 09) | Une source de données (SINTES, Druglab…) et le droit de la réutiliser |
| Base d'interactions sourcée (lot 10) | Une source médicale vérifiée et sa licence |
| Indicateurs de charge des récepteurs | Non fait volontairement (pas de modèle validé) |
| Publication Play Store | Une clé de signature, une fiche Play Console, une politique de confidentialité |

## À tester sur un téléphone Android
1. Installer `app-release.apk`, créer une session, ajouter deux prises : la notification « Session en cours » doit apparaître avec le chrono.
2. Se connecter avec un compte existant → « Synchroniser » : les sessions iOS doivent apparaître, et une prise ajoutée sur Android doit apparaître sur iOS.
3. Pharmacie : ajouter un médicament avec un horaire dans 2 minutes → rappel, bouton « Pris », stock diminué.
4. Importer un export PsychonautWiki Journal.
5. Redémarrer le téléphone : les rappels doivent revenir.
