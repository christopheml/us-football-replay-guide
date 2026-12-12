# US Football Replay Guide

Application Android (Kotlin + Jetpack Compose) qui répond à une question :
**est-ce que ce match valait le coup d'être regardé en replay ?** — sans jamais révéler le résultat.

- Le calendrier de la saison, sans aucun score ni bilan d'équipe affiché sur les matchs terminés tant qu'on ne le demande pas.
- Un verdict **Action Scoring** pour chaque match terminé : **À voir ★ / ★★ / ★★★** (match condensé 40 min), **Highlights uniquement** (résumé 6 min) ou **À zapper**.
- Une notification le matin listant les matchs de la veille qui méritent d'être vus, sans spoiler.

## Le verdict (Action Scoring)

Le calcul part du déroulé réel du match (box score, play-by-play et probabilité de victoire ESPN) :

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
core/        logique partagée pure Kotlin, sans API Android : modèle, Action Scoring, client ESPN
composeApp/  interface Jetpack Compose, ViewModels, cache local et notifications Android
androidApp/  coquille d'application Android (manifest, ressources, packaging APK)
cli/         ligne de commande : verdicts de la semaine en cours ou d'une semaine donnée
```

Les données viennent de l'API publique d'ESPN (HTTPS uniquement, sans clé mais non documentée).

## Lancer le projet

```bash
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

# Formatage du code (ktlint, style IntelliJ IDEA)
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

- `ci.yml` exécute les tests `:core` et `:composeApp`, compile `:cli`, assemble `:androidApp:assembleDebug` et vérifie le formatage (`spotlessCheck`) à chaque push et chaque PR.
- `build-apk.yml` compile les APK debug et release sur `main` (et via `workflow_dispatch`), signe l'APK release lorsque les secrets sont configurés (sinon produit un artefact non signé), et publie une GitHub Release avec l'APK signé sur les tags `v*`.
