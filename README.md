# Decksy

Decksy is an offline Android flashcard app for Russian speakers learning English. The app interface is in English and requires Android 10 or later.

[GitHub Releases](https://github.com/Egermeisterrr/Decksy/releases) · [Changelog](CHANGELOG.md) · [![Verify](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml)

| Home | Russian → English | Session results | Mistake review |
| --- | --- | --- | --- |
| ![Home with daily progress at 10 of 20 cards and the practice mode selector in light theme](docs/screenshots/v1.1.0/home-light-10.png) | ![Russian prompt with context and a first-letter hint in light theme](docs/screenshots/v1.1.0/practice-light-hint.png) | ![Session results at 10 of 20 cards with an Again row that opens review in light theme](docs/screenshots/v1.1.0/summary-light.png) | ![A card rated Again with its translation and example in light theme](docs/screenshots/v1.1.0/review-light.png) |

<details>
<summary>Dark theme</summary>

| Home | Russian → English | Session results | Mistake review |
| --- | --- | --- | --- |
| ![Home with daily progress at 10 of 20 cards and the practice mode selector in dark theme](docs/screenshots/v1.1.0/home-dark-10.png) | ![Russian prompt with context and a first-letter hint in dark theme](docs/screenshots/v1.1.0/practice-dark-hint.png) | ![Session results at 10 of 20 cards with an Again row that opens review in dark theme](docs/screenshots/v1.1.0/summary-dark.png) | ![A card rated Again with its translation and example in dark theme](docs/screenshots/v1.1.0/review-dark.png) |

</details>

## Features

- **Offline vocabulary.** Study 1,000 bundled English words and phrases. Flip a card to see the English term, Russian translation and an English example.
- **Practice directions.** Choose **EN → RU**, **RU → EN**, or **Mixed** on Home. Review schedules are separate for each direction. For Russian prompts, context helps distinguish similar translations, and **Hint** reveals the first letter of each English word.
- **Short sessions.** Practice up to 10 distinct cards at a time. Home previews how many will be new and how many will be reviews.
- **Spaced repetition.** Rate a card **Again**, **Hard**, or **Got it** to determine when it comes up for review.
- **Already known.** Exclude a familiar word from future sessions in the current direction. Use **Undo** to restore the most recent exclusion while the prompt is visible.
- **Resume where you left off.** Return to the same session and pick up at the next unanswered card.
- **Session results.** See the rating breakdown, already-known count and daily goal status. Tap a nonzero **Again** or **Hard** count to review those cards with their translation, example and audio. Return Home or start another session when ready.
- **Deck coverage.** See how many distinct cards you have rated or marked as known, along with the percentage of the deck they represent.
- **Daily goal and streak.** Choose 10, 20, 30, 50, or 100 cards per day. Track your count and completed days. The streak counts consecutive days on which you reached your goal and resets after a missed day.
- **Pronunciation.** Hear the English term automatically or replay it with an installed offline English voice. In **RU → EN**, pronunciation becomes available after you reveal the answer.
- **Reminders.** Opt in to a local notification around your chosen time if you still have cards to do for the day.
- **Settings.** Manage study preferences, choose Light, Dark or System under Appearance, and find the installed version under About.

Future ideas are in the [backlog](docs/BACKLOG.md).

## Personal decks and Android services

**Backup and transfer.** Decksy stores deck names, card text, examples, hints and study progress in the same database. Depending on your Android settings, the system may copy that database to cloud backups or another device. Deleting a deck in Decksy does not erase existing backups.

**Pronunciation.** Auto pronunciation is on by default for all decks. When the English term appears, Decksy passes it to your device’s text-to-speech engine for playback, including terms you write yourself. Turn off **Auto pronunciation** in Settings to use the speaker button only. Tapping the button still sends the term to the engine. Decksy selects a voice that reports offline support. The engine controls how it handles the text.

## Technology stack

| Area | Technologies and role |
| --- | --- |
| Android UI | Kotlin, Jetpack Compose and Material 3 render the screens. Navigation 3 manages destinations and restores navigation state. ViewModels expose immutable screen state through coroutines and StateFlow. |
| Study logic | Pure Kotlin/JVM rules handle session selection, spaced repetition, session results and streaks. |
| Local storage | Room stores the deck, card progress, sessions and daily totals. Preferences DataStore stores settings. Kotlinx Serialization reads the bundled JSON deck. |
| Platform integration | Hilt supplies dependencies. Android TextToSpeech plays words, and AlarmManager schedules local reminders. |
| Build and tests | Gradle Kotlin DSL and a version catalog manage the build. KSP generates code for Room and Hilt. JUnit, Compose UI tests and Espresso cover behavior. |

## Build & verification

The Verify workflow runs JVM unit tests, Detekt, ktlint, Android Lint and debug APK assembly. It also checks the bundled dictionary against its baseline and runs the dictionary validator's unit tests. See [Build and verification](docs/BUILD.md) for local setup and commands.
