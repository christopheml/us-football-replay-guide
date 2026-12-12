# NFL Must Watch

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

## Intégration continue

- `ci.yml` exécute les tests `:core` et `:composeApp`, compile `:cli`, assemble `:androidApp:assembleDebug` et vérifie le formatage (`spotlessCheck`) à chaque push et chaque PR.
- `build-apk.yml` publie l'APK release en artefact à chaque merge sur `main`.
