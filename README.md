# Decksy

[![Verify](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml)

Decksy is an offline Android flashcard app for Russian speakers learning English. It comes with 1,000 everyday English words and phrases with Russian translations. The interface is in English.

## Study with Decksy

- Study in short sessions that mix new words and due reviews. Rate each answer to schedule its next review, or mark the word as already known.
- Resume an unfinished session, track deck coverage and build a streak against a daily goal.
- Choose a light, dark or system theme. Enable a daily reminder and hear words with an installed offline English voice.

| Light | Dark |
| --- | --- |
| ![Decksy Home in light theme](docs/qa/d08/home-light.png) | ![Decksy Home in dark theme](docs/qa/d08/home-dark.png) |

## Install

Decksy requires Android 10 (API 29) or later. No signed APK is published yet. Published builds and their SHA-256 checksums will be available on [GitHub Releases](https://github.com/Egermeisterrr/Decksy/releases).

The first version uses one bundled English-to-Russian deck. Pronunciation depends on an installed offline voice. Android can delay reminders, and notification permission is required where Android prompts for it.

Custom decks, imports and Russian-to-English practice are deferred. See the [backlog](docs/BACKLOG.md).

## Build from source

Install Git, JDK 25, Android SDK command-line tools and Python 3.9+ for the dictionary checks. Set `JAVA_HOME` to JDK 25 and `ANDROID_HOME` to the SDK directory. Use the Gradle wrapper included in the repository.

```sh
git clone https://github.com/Egermeisterrr/Decksy.git
cd Decksy
sdkmanager --install 'platforms;android-37.0' 'build-tools;36.0.0' 'platform-tools'
./gradlew :app:assembleDebug
python3 scripts/validate_dictionary.py
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. See [Build and verification](docs/BUILD.md) for quality checks and virtual-device testing and [Release delivery](docs/RELEASE.md) for release preparation.

## Architecture

Decksy is written in Kotlin. `:app` wires Android components and Hilt. `:presentation` uses Jetpack Compose, Material 3 and Navigation 3. `:domain` owns the scheduling rules and repository contracts. `:data` uses Room for study progress and DataStore for preferences. See [Android architecture](docs/ARCHITECTURE.md).
