# NFL Must Watch

Application Android (Kotlin Multiplatform + Compose Multiplatform) qui répond à une question :
**est-ce que ce match valait le coup d'être regardé ?** — sans jamais révéler le résultat.

- **Calendrier complet de la saison en cours**, matchs passés et à venir, **sans aucun score
  affiché** tant que vous ne le demandez pas.
- **Note d'intérêt de 0 à 100** calculée pour chaque match terminé à partir du déroulé réel du
  match (suspense, points, actions décisives, défense, performances individuelles, enjeu).
- **Notification le matin** listant les matchs de la veille qui méritent d'être vus, avec leur
  note et sans le moindre spoiler.

## Comment la note est calculée

Le moteur (`core/scoring/InterestScoreCalculator.kt`) part des faits objectifs du match extraits
du box score et du play-by-play, puis les pondère :

| Critère | Poids | Ce qu'il mesure |
| --- | ---: | --- |
| Suspense | 32 | excitement index (somme des variations de win probability), écart final, changements de leader, égalités, plus gros retard comblé, prolongation, match décidé dans les deux dernières minutes |
| Points | 18 | points totaux, touchdowns |
| Actions décisives | 18 | actions de 30+ yards, touchdowns de 40+ yards, touchdowns sur retour |
| Défense | 12 | sacks, turnovers |
| Performances | 12 | meilleur passer rating, nombre et qualité des lignes individuelles remarquables |
| Enjeu | 8 | playoffs, prime time, match de conférence, deux équipes au-dessus de 50 % |

Chaque signal est normalisé sur 0..1 avant pondération, donc aucune statistique isolée ne peut
faire exploser la note. Quand une donnée manque dans le flux, elle est **ignorée et le critère est
renormalisé** sur ce qui reste, au lieu d'être compté comme un zéro.

Les paliers : **≥ 78 à ne pas manquer**, **≥ 60 vaut le coup**, **≥ 40 correct**, sinon zappable.

## Comment le « sans spoiler » est garanti

- Le résultat d'un match vit dans un objet séparé (`Game.result`) : l'UI affiche une carte de match
  complète sans jamais avoir à toucher au score.
- Les raisons derrière une note sont typées (`HighlightKind`), et chacune sait si elle est
  *spoiler-safe*. « Prolongation », « 6 changements de leader », « fin serrée » le sont ; « 342 YDS,
  4 TD pour X » ne l'est pas et n'apparaît qu'après avoir révélé le match. Des tests le vérifient.
- Le digest matinal **supprime purement et simplement les scores** des matchs qu'il transporte :
  rien de ce qui arrive jusqu'à une notification ne peut spoiler.
- La note elle-même n'est pas un spoiler : elle dit que le match était bon, jamais qui a gagné.

## Architecture

```
core/          Kotlin Multiplatform (jvm + iOS), zéro API Android
  model/       Game, Team, GameResult (isolé), InterestScore, GameInsights
  scoring/     moteur de note et pondérations
  data/remote/ client ESPN (Ktor) + mappers scoreboard/summary
  data/        repository, cache, préférences
  domain/      calendrier NFL, digest matinal
composeApp/    Compose Multiplatform (Android + iOS)
  commonMain/  thème Material 3, écrans, ViewModels — tout l'UI est partagé
  androidMain/ Activity, DataStore, cache disque, WorkManager, notification
  iosMain/     point d'entrée UIViewController
androidApp/    coquille d'application Android : manifeste, icône, thème de lancement
```

`core` ne déclare volontairement pas de cible Android : il ne contient aucune API Android, et le
module applicatif consomme sa variante `jvm` via la règle de compatibilité `androidJvm ← jvm` de
Kotlin. C'est ce qui permet de lancer toute la logique en test sans SDK Android.

### Données

[API publique ESPN](https://site.api.espn.com/apis/site/v2/sports/football/nfl) (celle utilisée par
espn.com) : `scoreboard` pour le calendrier, `summary` pour le box score, les scoring plays, les
drives et la win probability. Pas de clé nécessaire, mais l'API n'est pas documentée : les DTO sont
tolérants (champs optionnels, scalaires string ou number, timestamps sans les secondes).

Noter un match coûte une requête ; une fois notée, une rencontre terminée ne change plus, donc le
résultat est mis en cache sur disque et n'est jamais recalculé.

## Lancer le projet

```bash
# Tests de la logique partagée — aucun SDK Android requis
./gradlew -PskipAndroidApp=true :core:jvmTest

# Application Android (nécessite le SDK Android, via Android Studio ou local.properties)
./gradlew :androidApp:assembleDebug
```

Le build tourne sur JDK 26 (Gradle 9.7, AGP 9.4). Ouvrir le dossier dans un Android Studio
compatible AGP 9.4 suffit pour lancer l'app sur un appareil. `local.properties` doit pointer sur le
SDK (`sdk.dir=...`), Android Studio le crée automatiquement. Sous WSL, le chemin doit être un
chemin Linux (`/home/.../Android/Sdk`) : un chemin Windows `\\wsl.localhost\...` écrit par un
Android Studio côté Windows fait échouer Gradle avec « SDK location not found ».

### iOS

Les cibles iOS sont configurées (`core` et `composeApp` produisent un framework `NflMustWatch`) et
l'UI Compose y tourne telle quelle via `MainViewController()`. Il manque le projet Xcode, un
stockage persistant des réglages et l'équivalent de WorkManager pour le digest : l'app livrée ici
est l'app Android.

## Intégration continue

Deux workflows GitHub Actions :

- `ci.yml` — les tests de la logique partagée, sur chaque push et chaque PR, sans SDK Android.
- `build-apk.yml` — assemble l'APK de debug à chaque merge sur `main` (et à la demande via
  *Run workflow*) et le publie en artefact du run, téléchargeable pendant 30 jours.

Pour une version signée, ajouter le keystore et son mot de passe en secrets du dépôt, un bloc
`signingConfigs` dans `androidApp/build.gradle.kts`, puis remplacer `assembleDebug` par
`assembleRelease` dans le workflow.

## Notification matinale

`DigestWorker` (WorkManager, une fois par jour à l'heure choisie) calcule les notes des matchs de la
veille, filtre selon le seuil réglé par l'utilisateur et poste une notification listant les
affiches et leurs notes. Un appui ouvre l'onglet « À voir ». L'heure (5 h–12 h) et le seuil
(30–90) se règlent dans les réglages, avec la permission `POST_NOTIFICATIONS` demandée au moment
où l'utilisateur active l'option.

## Versions

Les versions des dépendances sont centralisées dans `gradle/libs.versions.toml` : Kotlin 2.3.21,
Compose Multiplatform 1.12.0, Ktor 3.6.0, AGP 9.4.0.
