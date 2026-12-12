# NFL Must Watch

Application Android (Kotlin Multiplatform + Compose Multiplatform) qui répond à une question :
**est-ce que ce match valait le coup d'être regardé ?** — sans jamais révéler le résultat.

- Le calendrier de la saison, sans aucun score affiché tant qu'on ne le demande pas.
- Une note d'intérêt de 0 à 100 pour chaque match terminé.
- Une notification le matin listant les matchs de la veille qui méritent d'être vus.

## La note

Elle part du déroulé réel du match (box score et play-by-play) et combine plusieurs familles de
critères : suspense, points marqués, grosses actions, défense, performances individuelles et enjeu.
Le suspense est celui qui pèse le plus.

Aucune statistique isolée ne peut faire exploser la note, et une donnée absente est ignorée plutôt
que comptée comme un zéro. La note se lit en quatre paliers, de « à ne pas manquer » à « zappable ».

## Sans spoiler

- Le résultat est séparé du reste du match : l'interface affiche un match et sa note sans jamais
  toucher au score.
- Une note se lit à deux niveaux. Le premier, la valeur et son palier, dit qu'un match était bon,
  jamais qui l'a gagné : c'est tout ce qu'affichent les listes, la notification et la ligne de
  commande.
- Le second, le détail par critère et les raisons de la note, raconte le déroulé du match : il
  n'apparaît qu'avec le résultat.

## Architecture

```
core/        logique partagée, sans API Android : modèle, calcul de la note, données
composeApp/  interface Compose partagée entre Android et iOS
androidApp/  coquille d'application Android
cli/         ligne de commande : les notes de la semaine en cours
```

Les données viennent de l'API publique d'ESPN, sans clé mais non documentée.

## Lancer le projet

```bash
# Tests de la logique partagée, sans SDK Android
./gradlew -PskipAndroidApp=true :core:jvmTest

# Application Android
./gradlew :androidApp:assembleDebug

# Notes de la semaine en cours dans le terminal, sans spoiler
# (--args="--spoilers" ajoute les scores et le détail des notes,
#  --args="--week 3" affiche une autre semaine de la saison régulière)
./gradlew :cli:run

# Formatage du code (ktlint, style IntelliJ IDEA)
./gradlew spotlessApply
```

Le build demande un JDK 26 et le SDK Android, référencé par `sdk.dir` dans `local.properties`.
Sous WSL, ce chemin doit être un chemin Linux : celui qu'écrit un Android Studio côté Windows fait
échouer Gradle.

Les cibles iOS compilent, mais seule l'app Android est livrée.

## Intégration continue

- `ci.yml` lance les tests de la logique partagée et vérifie le formatage à chaque push et chaque PR.
- `build-apk.yml` publie l'APK de debug en artefact à chaque merge sur `main`.
