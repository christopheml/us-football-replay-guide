# Project Rules

## Git & Pull Requests
- The `main` branch is protected: never commit directly to `main` or push directly to `origin/main`.
- For any code or configuration change, create a dedicated branch from `main`, commit focused changes (one commit per logical change when applicable), push the branch, and open (or provide the link to open) a Pull Request into `main`.

## Code Style & License Headers
- The project is licensed under GNU GPL v3 (`GPL-3.0-or-later`).
- Every `.kt`, `.gradle.kts`, and `.py` file must include the SPDX GPL v3 header and comply with ktlint formatting. Run `./gradlew spotlessCheck` (or `./gradlew spotlessApply`) before committing.

## GitHub Actions
- Pin all GitHub Actions in `.github/workflows/*.yml` to their full 40-character commit SHA with a trailing `# vX.Y.Z` version comment, using Node.js 24-compatible major versions.
