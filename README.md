# US Football Replay Guide

Application Android (Kotlin + Jetpack Compose) qui répond à une question :
**est-ce que ce match valait le coup d'être regardé en replay ?** — sans jamais révéler le résultat.

- Le calendrier de la saison, sans aucun score ni bilan d'équipe affiché sur les matchs terminés tant qu'on ne le demande pas.
- Un verdict **Action Scoring** pour chaque match terminé : **À voir ★ / ★★ / ★★★** (match condensé 40 min), **Highlights uniquement** (résumé 6 min) ou **À zapper**.
- Une notification le matin listant les matchs de la veille qui méritent d'être vus, sans spoiler.

## Le verdict (Action Scoring)

Le calcul part du déroulé réel du match (play-by-play, statistiques joueurs et probabilité de victoire [nflverse](https://github.com/nflverse/nflverse-data)) :

- **Actions positives à rendements décroissants** : touchdowns, touchdowns défensifs/retours, safeties, turnovers, arrêts et conversions longues sur 4e tentative, actions explosives (20–29 et 30+ yds), sacks, passes défendues, field goals de 50+ yds et performances individuelles marquantes.
- **Pénalités linéaires au-delà d'une franchise par équipe** : excès de punts (>3/équipe) et de fautes acceptées (>4/équipe).
- **Multiplicateur de suspense** : pondère le maintien du suspense dans le 4e quart-temps, l'écart final, les changements de leader, les remontées, les fins de match serrées et les prolongations.
- **Plafonnement des matchs à sens unique** : un blowout reste plafonné à *Highlights uniquement* même s'il contient beaucoup d'actions.

Verdicts exposés :

- `À voir ★★★` / `À voir ★★` / `À voir ★` — match complet ou condensé 40 minutes
- `Highlights uniquement` — résumé 6 minutes
- `À zapper` — dispensable

## Sans spoiler

- Les scores, bilans d'équipe, indicateurs de prolongation et détails de la **semaine en cours** et de la **semaine précédente** sont masqués par défaut jusqu'à révélation manuelle ; les journées plus anciennes sont affichées automatiquement.
- Avant révélation, seuls le match et son verdict (`À voir ★..★★★`, `Highlights uniquement`, `À zapper`) sont visibles — y compris dans les listes, la notification du matin et la ligne de commande.
- Les valeurs numériques, le détail du scoring, les statistiques marquantes, les bilans d'équipe sur les matchs terminés et les indicateurs de prolongation restent masqués jusqu'à la révélation.

## Architecture

```
core/          logique partagée pure Kotlin, sans API Android : modèle, Action Scoring, client flux nflverse
composeApp/    interface Jetpack Compose, ViewModels, cache local et notifications Android
androidApp/    coquille d'application Android (manifest, ressources, packaging APK)
cli/           ligne de commande : verdicts de la semaine en cours ou d'une semaine donnée
data_pipeline/ générateur Python qui transforme les datasets nflverse en JSON statiques par semaine
```

Les données NFL proviennent de [nflverse](https://github.com/nflverse/nflverse-data) (sous licence [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/)). Un workflow GitHub Actions (`publish-data.yml`) extrait les `GameInsights` de la saison en cours et publie des fichiers JSON légers (~5–15 Ko par semaine) sur GitHub Pages (`https://christopheml.github.io/us-football-replay-guide/data/`), sans commiter de données dans Git. L'application Android et le CLI ne téléchargent qu'un fichier JSON par semaine et calculent l'ActionScore localement dans `:core`.

Pour activer la publication sur GitHub Pages, configurer une fois dans le dépôt : *Settings → Pages → Build and deployment → Source: GitHub Actions*, puis lancer `Publish NFL data feed` (ou attendre le cron).

## Lancer le projet

```bash
# Tests du générateur de flux Python (nflverse)
python3 -m unittest discover -s data_pipeline/tests -v

# Génération locale du flux statique (nécessite `pip install -r data_pipeline/requirements.txt`)
python3 -m data_pipeline.generate --output site

# Tests de la logique partagée et compilation du CLI, sans SDK Android
./gradlew -PskipAndroidApp=true :core:jvmTest :cli:compileKotlin

# Application Android (debug / release minifié R8)
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease

# Verdicts de la semaine en cours dans le terminal, sans spoiler
./gradlew :cli:run

# Autre semaine de saison régulière et/ou affichage des scores et du détail
./gradlew :cli:run --args="--week 3"
./gradlew :cli:run --args="--week 3 --spoilers"

# Formatage du code (ktlint, style IntelliJ IDEA) et en-têtes de licence GPL v3 (.kt, .gradle.kts, .py)
./gradlew spotlessApply
./gradlew spotlessCheck
```

Le build demande un JDK 26 et le SDK Android, référencé par `sdk.dir` dans `local.properties`.
Sous WSL, ce chemin doit être un chemin Linux : celui qu'écrit un Android Studio côté Windows fait
échouer Gradle.

## Débogage sans fil (`mise.toml`)

Deux tâches [mise](https://mise.jdx.dev/) facilitent le déploiement sur un téléphone Android via le débogage sans fil :

```bash
# Appairer puis connecter un appareil (invite interactive si les arguments sont omis)
mise run wifi-pair [IP:PAIR_PORT] [CODE] [CONNECT_PORT]

# Compiler, installer et lancer l'APK debug sur l'appareil connecté
mise run wifi-debug [IP:PORT]

# Si plusieurs appareils adb sont connectés, cibler un appareil précis :
ANDROID_SERIAL=<serial> mise run wifi-debug
```

## Signature de l'APK release

Sans configuration de signature, `./gradlew :androidApp:assembleRelease` produit un APK non signé (`androidApp-release-unsigned.apk`). Pour signer un APK release (localement ou via GitHub Actions) :

1. **Générer un keystore** (à conserver en lieu sûr et à ne jamais commiter ; `*.jks` et `*.keystore` sont ignorés par Git) :

```bash
keytool -genkeypair -v \
  -keystore release.keystore \
  -alias us-football-replay-guide \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

2. **Encoder le keystore en base64** pour GitHub Actions :

```bash
# Linux
base64 -w 0 release.keystore

# macOS
base64 -i release.keystore | tr -d '\n'
```

3. **Configurer les 4 secrets GitHub Actions** dans *Settings → Secrets and variables → Actions* :
   - `ANDROID_KEYSTORE_BASE64` : contenu base64 du fichier keystore
   - `ANDROID_KEYSTORE_PASSWORD` : mot de passe du keystore
   - `ANDROID_KEY_ALIAS` : alias de la clé (ex. `us-football-replay-guide`)
   - `ANDROID_KEY_PASSWORD` : mot de passe de la clé (identique à `ANDROID_KEYSTORE_PASSWORD` pour un keystore PKCS12 généré par un `keytool` récent)

4. **Signer localement** en définissant les 4 variables d'environnement (ou propriétés Gradle `-P...`) :

```bash
ANDROID_KEYSTORE_PATH=/chemin/vers/release.keystore \
ANDROID_KEYSTORE_PASSWORD=... \
ANDROID_KEY_ALIAS=us-football-replay-guide \
ANDROID_KEY_PASSWORD=... \
./gradlew :androidApp:assembleRelease
```

## Intégration continue

- `ci.yml` exécute les tests Python `data_pipeline`, les tests `:core` et `:composeApp`, compile `:cli`, assemble `:androidApp:assembleDebug` et vérifie le formatage (`spotlessCheck`) à chaque push et chaque PR.
- `publish-data.yml` génère le flux JSON statique de la saison en cours depuis `nflverse` et le déploie sur GitHub Pages (crons calés sur les créneaux de matchs NFL + déclenchement manuel `workflow_dispatch`).
- `build-apk.yml` compile les APK debug et release sur `main` (et via `workflow_dispatch`), signe l'APK release lorsque les secrets sont configurés (sinon produit un artefact non signé), et publie une GitHub Release avec l'APK signé sur les tags `v*`.

## Licence

Ce projet est distribué sous licence **GNU General Public License v3.0 ou ultérieure (`GPL-3.0-or-later`)** — voir [LICENSE](LICENSE).

Les en-têtes de licence sont appliqués et vérifiés automatiquement par Spotless (`./gradlew spotlessApply` / `./gradlew spotlessCheck`) sur tous les fichiers sources Kotlin, Gradle Kotlin DSL et Python.

Les données NFL consommées par le pipeline proviennent de [nflverse](https://github.com/nflverse/nflverse-data) et sont distribuées sous licence [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/).
