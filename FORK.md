# Déployer un fork

Lors d'un fork du dépôt, trois éléments sont à configurer pour publier votre propre flux de données et vos APK signés.

## 1. Activer GitHub Pages et la génération des données

Le flux JSON statique consommé par l'application est généré depuis [nflverse](https://github.com/nflverse/nflverse-data) par le workflow `.github/workflows/publish-data.yml` et hébergé sur GitHub Pages.

1. Dans l'onglet **Actions** de votre fork, activez les workflows GitHub Actions (désactivés par défaut sur un fork, notamment pour les exécutions planifiées par `cron`).
2. Dans **Settings → Pages → Build and deployment**, sélectionnez **Source: GitHub Actions**.
3. Dans **Actions → Publish NFL data feed**, cliquez sur **Run workflow** pour générer et publier immédiatement les données de la saison en cours (les mises à jour suivantes se feront automatiquement selon le planning `cron`).

## 2. Pointer l'application vers l'URL GitHub Pages du fork

Modifiez la constante `DEFAULT_BASE_URL` dans `core/src/commonMain/kotlin/com/usfootballreplayguide/core/data/remote/NflverseFeedApi.kt` :

```kotlin
const val DEFAULT_BASE_URL =
    "https://<votre-utilisateur>.github.io/<votre-depot>/data"
```

## 3. Signer les APK release (GitHub Actions ou en local)

Sans configuration de signature, `./gradlew :androidApp:assembleRelease` produit un APK non signé (`androidApp-release-unsigned.apk`).

1. **Générer un keystore privé** (à ne jamais commiter ; `*.jks` et `*.keystore` sont dans `.gitignore`) :

```bash
keytool -genkeypair -v \
  -keystore release.keystore \
  -alias us-football-replay-guide \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

2. **Signer en local** (via variables d'environnement ou propriétés Gradle `-P...`) :

```bash
ANDROID_KEYSTORE_PATH=/chemin/vers/release.keystore \
ANDROID_KEYSTORE_PASSWORD=... \
ANDROID_KEY_ALIAS=us-football-replay-guide \
ANDROID_KEY_PASSWORD=... \
./gradlew :androidApp:assembleRelease
```

L'APK signé est généré dans `androidApp/build/outputs/apk/release/androidApp-release.apk`.

3. **Signer via GitHub Actions** (`.github/workflows/build-apk.yml` compile les APK sur `main` et publie une GitHub Release signée à chaque tag `v*`) :
   - Encoder le keystore en base64 (`base64 -w 0 release.keystore` sous Linux, `base64 -i release.keystore | tr -d '\n'` sous macOS).
   - Ajouter les 4 secrets dans **Settings → Secrets and variables → Actions** :
     - `ANDROID_KEYSTORE_BASE64` : contenu base64 du keystore
     - `ANDROID_KEYSTORE_PASSWORD` : mot de passe du keystore
     - `ANDROID_KEY_ALIAS` : alias de la clé (ex. `us-football-replay-guide`)
     - `ANDROID_KEY_PASSWORD` : mot de passe de la clé (identique à `ANDROID_KEYSTORE_PASSWORD` pour un keystore PKCS12 standard)
