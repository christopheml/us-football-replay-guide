# US Football Replay Guide

Application mobile Android qui répond à une question : **est-ce que ce match valait le coup d'être regardé en replay ?**, sans révéler le résultat du match. Elle se destine principalement au public européen qui regarde le football américain via un abonnement qui propose tous les matchs de la saison.

Pour chaque match terminé, elle donne un verdict : 
- `À voir ★★★` / `À voir ★★` / `À voir ★` pour les matchs qui valent le coup d'être vus en entier (match complet ou condensé avec tous les plays).
- `Highlights uniquement` pour les matchs spectaculaires mais moins intéressants.
- `À zapper` pour les moins bons matchs.

Les matchs sont affichés dans une vue calendrier qui montre la saison en cours semaine par semaine, ainsi qu'un top des meilleurs matchs des 8 derniers jours. Une notification configurable le matin permet d'être averti des meilleurs matchs de la journée/nuit précédente.

Les scores et le détail des matchs ne sont affichés qu'à la demande pour les matchs de la semaine en cours et de la semaine précédente et sont toujours affichés pour les matchs plus anciens, pour éviter de se spolier un résultat.

## Calcul du score

Le calcul part du déroulé réel du match (play-by-play, statistiques joueurs et probabilité de victoire [nflverse](https://github.com/nflverse/nflverse-data)) :

- **Actions positives à rendements décroissants** : touchdowns, touchdowns défensifs/retours, safeties, turnovers, arrêts et conversions longues sur 4e tentative, actions explosives (20–29 et 30+ yds), sacks, passes défendues, field goals de 50+ yds et performances individuelles marquantes.
- **Pénalités linéaires au-delà d'une franchise par équipe** : excès de punts (>3/équipe) et de fautes acceptées (>4/équipe).
- **Multiplicateur de suspense** : pondère le maintien du suspense dans le 4e quart-temps, l'écart final, les changements de leader, les remontées, les fins de match serrées et les prolongations.
- **Plafonnement des matchs à sens unique** : un blowout reste plafonné à `Highlights uniquement` même s'il contient beaucoup d'actions positives.

## Installation

Les APK signés sont publiés sur la page des [GitHub Releases](https://github.com/christopheml/us-football-replay-guide/releases).

- **Installation directe / mises à jour automatiques avec [Obtainium](https://github.com/ImranR98/Obtainium)** : téléchargez l'APK depuis la dernière release, ou ajoutez l'URL du dépôt (`https://github.com/christopheml/us-football-replay-guide`) dans Obtainium pour recevoir les mises à jour automatiquement.
- **Alternative via `adb` (ordinateur)** : Google prévoyant de restreindre l'installation directe d'APK hors développeurs vérifiés sur Android certifié, il reste possible d'installer l'APK téléchargé depuis un ordinateur avec le débogage USB (ou sans fil) activé :

```bash
adb install us-football-replay-guide-*.apk
```

## Développement

Prérequis : JDK 26 et SDK Android (`sdk.dir` dans `local.properties`).

```bash
# Compiler l'application (debug / release)
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease

# Lancer les tests et vérifier le formatage / en-têtes GPL v3
python3 -m unittest discover -s data_pipeline/tests -v
./gradlew :core:jvmTest :composeApp:testAndroidHostTest spotlessCheck

# Déployer et déboguer sans fil sur un téléphone Android (via mise)
mise run wifi-pair   # appairage initial (débogage sans fil Android)
mise run wifi-debug  # compile, installe et lance l'APK debug
```

Pour déployer votre propre instance sur un fork (GitHub Pages, génération des données et signature des APK), voir [FORK.md](FORK.md).

## Licence

Ce projet est distribué sous licence **GNU General Public License v3.0 ou ultérieure (`GPL-3.0-or-later`)** — voir [LICENSE](LICENSE).

Les données NFL proviennent de [nflverse](https://github.com/nflverse/nflverse-data) et sont distribuées sous licence [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/).
