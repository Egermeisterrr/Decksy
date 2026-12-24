# Build and verification

Use JDK 25 to launch the Gradle 9.6.0 wrapper. CI uses Eclipse Temurin 25. Set `JAVA_HOME` to an installed JDK 25 locally. The Android and JVM modules target JVM bytecode level 11. Install Android SDK Platform 37.0 and Build Tools 36.0.0. Set `ANDROID_HOME` or use the Android Studio-generated `local.properties`.

Open the repository root as a Gradle project in Android Studio. Gradle and `.editorconfig` hold the shared build and formatting settings. The `.idea` directory stays local so Gradle sync, SDK selection and device selection do not create Git changes. Put deliberately shared IDE run configurations in `.run` and review them for machine-specific paths before committing.

```sh
sdkmanager --install 'platforms;android-37.0' 'build-tools;36.0.0'
./gradlew clean
./gradlew --continue test detekt ktlintCheck lintDebug :app:assembleDebug
python3 scripts/validate_dictionary.py
python3 -m unittest discover -s scripts
```

The dictionary check needs Python 3.9 or newer and uses the standard library. Pass a file path to validate another candidate. Version 1 retains the approved count and distributions; newer versions may change editorial counts but retain card validation. Content versions must be integers from 1 through 2147483647, matching Kotlin Int. An out-of-range or non-integer base version cannot establish an installed-version floor, so a runtime-compatible repair can replace an asset Android could never import. `scripts/dictionary_versions.json` pins the approved v1 content digest (including IDs and array order). Never replace an approved digest to permit a content edit: increase the deck version instead. CI also compares the candidate with the dictionary at the PR base or the previous main revision and rejects same-version content changes and version downgrades. To run that comparison locally:

```sh
git show origin/main:data/src/main/assets/decksy_everyday_english.json > /tmp/decksy-previous.json
python3 scripts/validate_dictionary.py --baseline /tmp/decksy-previous.json
```

| Check | Local reports or outputs |
|---|---|
| JVM tests | Module `build/reports/tests/` and `build/test-results/` |
| detekt | Module `build/reports/detekt/` |
| ktlint | `build/reports/ktlint/` in checked projects |
| Android Lint | Android module `build/reports/lint-results-debug.html` |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |

Detekt and ktlint inspect checked-in Kotlin sources. Android Lint runs for the app and both Android libraries. Generated build output is outside the static source checks. Fix findings at the source. When a rule needs an exception, scope it to the relevant declaration and explain why in code. Keep the checks free of baselines.

On an Android Emulator, select its verified virtual serial with `ANDROID_SERIAL` and run `./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest :presentation:connectedDebugAndroidTest --no-parallel`. The data tests use isolated Room databases for import, restart, validation, rollback and update checks, plus training plans, duplicate/concurrent intents, midnight and zone changes, goal snapshots, cancellation, exclusion Undo and daily credit beyond the goal. Training tests also cover delayed callbacks across Undo and repository restarts, retained session content after dictionary retirement, ordered active-session lookup and migration from the exported v1 schema. Pure repetition, selection and streak tests run with `:domain:test`. The app shell test exercises the production Hilt binding and packaged asset, onboarding, every goal, theme changes, recreation and Back. The reminder integration test uses an injected fixed clock with the real AlarmManager and NotificationManager, checking cancellation, goal suppression, stale occurrences and durable duplicate suppression. Home JVM tests cover daily totals, goal snapshots, Monday-first completion dots, coverage rounding, midnight, zone changes, resume, duplicate starts, cancellation and retry. Home Compose tests cover 10/20, 13/20 and 30/20, all-seen, empty, loading and error states in both themes. The launch suite also checks a persisted unfinished plan across Activity recreation and training-route return in both themes. Pure reminder tests cover denied permission, empty content, missed delivery and DST. Preferences DataStore tests run with `:data:testDebugUnitTest` using temporary files.

Training JVM tests cover stale and duplicate ratings, write failure and cancellation, final-slot exclusion Undo after model recreation, saved autoplay claims, continuation deduplication, result headings and midnight day attribution. Training Compose checks cover front/back accessibility, independent speaker taps, pastel ratings and 10/20, 20/20 and 30/20 summaries in both themes. An injected speech player checks delayed initialization, skipping obsolete slots, unavailable manual playback alongside an active exclusion Undo, message visibility after scrolling with large text, continued grading and disposal without changing system speech services. Additional regression checks cover outgoing speaker gating during animation, queued Undo/dismissal, retained rating errors during dismissal, retry after failed dismissal and isolated first-import setup for the final-slot scenario. The launch suite also exercises final-slot Undo, Results recreation, continuation and return Home through the production repository. UI tests save training and results PNGs in the test application's cache for review. Actual TTS availability and process-death checks still require a virtual Android runtime; simulator rendering does not establish speech fidelity.

## Hosted checks and review

The [Verify workflow](../.github/workflows/verify.yml) runs **Android checks** and **Dictionary checks** on PRs into `main` and on pushes to `main`. PR jobs can restore the Gradle cache. Only `main` jobs save to it. Reports are kept for seven days, and successful `main` pushes retain the debug APK for 14 days. The APK uses standard debug signing. [Dependabot](../.github/dependabot.yml) groups weekly Gradle and Actions updates. Verify its first scheduled runs after the config reaches the default branch.

Use the [PR template](../.github/pull_request_template.md). CodeRabbit loads the [path instructions](../.coderabbit/instructions/) and uses the [V3 declaration](../.coderabbit.yaml) with inheritance enabled when the configuration source selects this revision. Confirm the selected revision and applied configuration in CodeRabbit's review details on a matching change. Request `@coderabbitai full review` when automatic review is skipped. Use `@coderabbitai review --preview-config` to test an unmerged configuration on a trusted draft PR. [CodeRabbit configuration verification](https://docs.coderabbit.ai/configuration/guides/validate-and-test)

## Owner verification of main protection

After both Linux CI jobs report on a real PR, the repository owner performs these checks in GitHub:

1. Require a PR, **Android checks** and **Dictionary checks**, and resolved review conversations for `main`. Require zero approving reviews.
2. Verify there are no bypass actors and force pushes and deletion are blocked. Allow squash as the PR merge method for `main`. Keep auto-merge disabled and enable automatic deletion of merged head branches.
3. Use an open, merge-ready PR with a failing required check and confirm that GitHub blocks merging. Restore the passing check without merging the test change. Record the observed configuration and checks in the issue.

The repository owner performs the final squash merge. The workflow and this checklist do not change GitHub repository settings.

## Testing environments

1. Start with JVM tests, static checks and builds when these cover the change.
2. Prefer experimental Google Android CLI apksim for runtime scenarios confirmed compatible with the installed version: app launch, screenshots, UI smoke checks and local storage. Existing Compose instrumentation may fail in the simulator even when rendering works (for example, Espresso input API incompatibility); run that suite on the emulator without changing or disabling it. Inspect `ANDROID_CLI_APKSIM=1 android --no-metrics apksim -- help` before use; commands and fidelity can change. Record the CLI version, APK revision, environment, exact checks and results. Do not infer support from a successful launch.
3. Use an Android Emulator for unsupported or unconfirmed behavior, permissions, notifications, alarms, background execution, lifecycle/process recreation, TTS, other Android versions and release regression. Reproduce suspected simulator defects there before changing application code. Existing required instrumented checks remain required; do not skip or weaken tests for apksim.
4. Physical devices are excluded from development verification. Report scenarios that cannot be checked with available virtual tools.

Use a named persistent apksim instance for storage checks. In ADB mode select a dedicated loopback port to avoid emulator serial collisions. Always pass `adb -s <virtual-serial>`; scope Gradle connected tests with `ANDROID_SERIAL=<virtual-serial>` and confirm the target is virtual first. Run one Android environment and one heavy build at a time. Stop only instances started for the task.

Keep machine paths, AVD names, memory settings, logs and measurements outside Git. Prefer existing local launcher commands where configured. Do not change application code or dependencies to accommodate the simulator. Android Studio device selection, debugger support and Logcat must be verified separately; ADB visibility alone does not establish full IDE compatibility.

Official installation and general CLI documentation: [Android CLI](https://developer.android.com/cli). Simulator limitations reported by others are leads for verification, not Decksy test results.

## Review follow-up verification

Feature Compose suites live in presentation/androidTest. App instrumentation retains the production launch/navigation and reminder integration suites. Compile all three instrumentation variants locally when changing boundaries. CI instrumentation policy is unchanged.

Run ./gradlew :app:assembleRelease to verify optimized unsigned release assembly without publication. Dependency-update advisories from Lint are reviewed separately from source correctness warnings. Current pinned versions remain unless a specific compatibility fix requires a change. The unused lifecycle-runtime-ktx and ui-graphics aliases were removed. The resolved dependency graph can use newer transitive versions than catalog minimum declarations.

Preview rendering is checked manually by the owner after Gradle sync. Debug tooling is included in presentation. If Studio reports unresolved generated R references or InternalSerializationApi while forced Kotlin compilation passes, inspect Gradle sync, selected variant and Kotlin/plugin model before changing source opt-ins. DeckDecoder uses public serialization APIs with generated serializers. A running Studio connection is required to reproduce IDE-only diagnostics.
