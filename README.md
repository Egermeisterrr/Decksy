# Decksy

Decksy is an offline Android flashcard app for Russian speakers learning English. The bundled deck contains 1,000 everyday English words and phrases with Russian translations and example sentences. The app interface is in English.

**Android 10 or later** · [GitHub Releases](https://github.com/Egermeisterrr/Decksy/releases)

## Screenshots

| Home | Flashcards | Session results |
| --- | --- | --- |
| ![Home in light theme showing daily progress, streak, and deck coverage](docs/qa/d08/home-light.png) | ![Card back in light theme showing the translation, an example, and rating buttons](docs/qa/d08/training-light.png) | ![Results in light theme showing that the daily goal was reached](docs/qa/d08/results-light.png) |
| ![Home in dark theme showing daily progress, streak, and deck coverage](docs/qa/d08/home-dark.png) | ![Card back in dark theme showing the translation, an example, and rating buttons](docs/qa/d08/training-dark.png) | ![Results in dark theme showing that the daily goal was reached](docs/qa/d08/results-dark.png) |

## What you can do

- **Learn and review in short sessions.** Sessions draw from new words and reviews that are due. Flip a card to reveal its Russian translation and an English example. Rate it **Again**, **Hard**, or **Got it** to adjust when it returns.
- **Tailor the deck to what you know.** Mark a word as already known to remove it from future sessions. Undo is available after marking it. If you leave mid-session, you can resume on the next unanswered card.
- **See how practice adds up.** Choose a daily goal of 10, 20, 30, 50, or 100 cards. Home shows today's count, completed days and streak, and how much of the deck you've seen. Session results show the rating breakdown and how the session contributed to the daily goal.
- **Listen and set a routine.** Use automatic pronunciation or tap to hear a word again with an installed offline English voice. Set an optional daily reminder and choose a light, dark, or system theme.

The first version ships one English-to-Russian deck. Custom decks, imports and Russian-to-English practice are in the [backlog](docs/BACKLOG.md).

## Technology stack

| Area | Technologies and role |
| --- | --- |
| Android and UI | Kotlin, Jetpack Compose and Material 3. Navigation 3 manages destinations and restores navigation state. ViewModels expose immutable screen state through Kotlin coroutines and StateFlow. |
| Study logic | A pure Kotlin/JVM domain module handles session selection, spaced repetition, session results and streaks. Injected time and randomness make the rules testable. |
| Local storage | Room stores the deck, card progress, session history and daily totals. Preferences DataStore stores goals, theme, pronunciation and reminder settings. Kotlinx Serialization reads the bundled JSON deck. |
| Android integration | Hilt supplies dependencies. Android TextToSpeech plays words using an installed offline voice. AlarmManager and local notifications power opt-in reminders. |
| Build and verification | Gradle Kotlin DSL and a version catalog manage the build. KSP generates code for Room and Hilt. JUnit, Compose UI tests and Espresso cover behavior. Detekt, ktlint and Android Lint run in GitHub Actions. |
