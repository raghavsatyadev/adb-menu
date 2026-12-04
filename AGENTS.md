# AGENTS.md — adb-menu

Project-specific rules and commands. Shared cross-project rules live in `../AGENTS.md` (not repeated here).

## Overview

- **IntelliJ IDEA / Android Studio plugin** ("ADB Menu", plugin ID `io.github.raghavsatyadev.adbidea`, group `io.github.raghavsatyadev`).
- Single-module Kotlin JVM Gradle project (`build.gradle.kts`, JDK 21, IntelliJ Platform Gradle Plugin `2.20.1`).
- Provides one-click ADB actions via tool window, Quick Operations popup, Find Action, and Tools > Android > ADB Menu; supports native Android/CMP, Flutter, and React Native root projects.

## Fork etiquette

- Maintained fork of `pbreault/adb-idea` (`origin` = `raghavsatyadev/adb-menu`, `upstream` = `pbreault/adb-idea`, default branch `master`).
- **Never push to `upstream`.**
- Follow upstream code conventions and package/file layout; do not split upstream files solely for the 500-line rule.

## Build, run, and verify

Use `--no-configuration-cache` for `build`, `buildPlugin`, and `publishPlugin` (matches CI):

- Run sandbox IDE (Android Studio Canary by default, `-Xmx4096m`):
  `./gradlew runIde`
- Run against a local IDE installation (`runLocalIde` is an alias for `runIde`):
  `./gradlew runIde -PlocalIdePath="C:\path\to\Android Studio"`
- Build installable plugin ZIP (`build/distributions/adb-menu-<version>.zip`):
  `./gradlew buildPlugin --no-configuration-cache`
- Full compile + existing unit tests + plugin build (CI check):
  `./gradlew build --no-configuration-cache`
- IntelliJ Platform plugin verification:
  `./gradlew verifyPlugin`
- Existing unit tests (`src/test/kotlin/...`, JUnit 4 + Mockito + Truth — keep passing; no new unit tests unless asked):
  `./gradlew test`
- Preview last 5 changelog entries (Markdown + HTML; incompatible with configuration cache):
  `./gradlew printLastChanges --no-configuration-cache`

## Testing against Android Studio / IntelliJ versions

Configured in `gradle.properties` (override via `-P<prop>=<val>`):

- `idePath`: `Canary` (default) or `Stable` — selects `canaryIdeVersion` / `stableIdeVersion` and `*IntelliJMinSupport`.
- `ideOverride`: `IA` (Android Studio, default), `IC` (IntelliJ Community), or `IU` (IntelliJ Ultimate).
- Check against a specific Studio Canary version (same as `.github/workflows/check-studio-compatibility.yml`):
  `./gradlew build -PcanaryIdeVersion=<version> --no-configuration-cache`
- Look up current Android Studio versions and IntelliJ min-support build numbers with `./list-studio-versions.sh` (requires `curl` and `xmlstarlet`).

## Gotchas

- `kotlin.stdlib.default.dependency=false`: Kotlin stdlib is supplied by the host IDE platform. Keep the Kotlin Gradle plugin version aligned with the bundled IDE Kotlin version.
- Adding a new ADB action: declare it in `src/main/resources/META-INF/plugin.xml` (inside `AndroidToolsGroup`), implement an `AdbAction` subclass, and wire it into `QuickListAction.kt` (and the tool window if shown there).
- Releases run via `.github/workflows/release.yml` (`workflow_dispatch`): reads the newest version from `CHANGELOG.md`, tags the commit (consumed by `reckon`), uploads the ZIP to GitHub Releases, and runs `publishPlugin` when `PUBLISH_TOKEN` is set.
