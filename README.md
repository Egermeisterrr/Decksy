# Decksy

Decksy is an offline Android flashcard app for Russian speakers learning English. The app interface is in English and requires Android 10 or later.

[GitHub Releases](https://github.com/Egermeisterrr/Decksy/releases) · [![Verify](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/Egermeisterrr/Decksy/actions/workflows/verify.yml)

| Home | Flashcards | Results |
| --- | --- | --- |
| ![Daily progress, streak, and deck coverage in light theme](docs/qa/d08/home-light.png) | ![Card back with translation, example, and ratings in light theme](docs/qa/d08/training-light.png) | ![Completed session and daily goal reached in light theme](docs/qa/d08/results-light.png) |

<details>
<summary>Dark theme</summary>

| Home | Flashcards | Results |
| --- | --- | --- |
| ![Daily progress, streak, and deck coverage in dark theme](docs/qa/d08/home-dark.png) | ![Card back with translation, example, and ratings in dark theme](docs/qa/d08/training-dark.png) | ![Completed session and daily goal reached in dark theme](docs/qa/d08/results-dark.png) |

</details>

## Features

- **Offline vocabulary.** Study 1,000 bundled English words and phrases. Flip a card to reveal its Russian translation and an English example.
- **Short sessions.** Practice up to 10 distinct cards at a time. Home previews how many will be new and how many will be reviews.
- **Spaced repetition.** Rate a card **Again**, **Hard**, or **Got it** to determine when it comes up for review.
- **Already known.** Exclude a familiar word from future sessions. Use **Undo** to restore the most recent exclusion while the prompt is visible.
- **Resume where you left off.** Return to the same session and pick up at the next unanswered card.
- **Session results.** See the rating breakdown, already-known count and daily goal status. Return Home or start another session.
- **Deck coverage.** See how many distinct cards you have rated or marked as known, along with the percentage of the deck they represent.
- **Daily goal and streak.** Choose 10, 20, 30, 50, or 100 cards per day. Track your count and completed days. The streak counts consecutive days on which you reached your goal and resets after a missed day.
- **Pronunciation.** Hear the English word automatically or replay it on demand with an installed offline English voice.
- **Reminders.** Opt in to a local notification around your chosen time if you still have cards to do for the day.
- **Themes.** Choose Light, Dark or System.

Future ideas are in the [backlog](docs/BACKLOG.md).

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
