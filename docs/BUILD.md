# Build and verification

Use JDK 25 to launch the Gradle 9.6.0 wrapper. CI uses Eclipse Temurin 25. Set `JAVA_HOME` to an installed JDK 25 locally. The Android and JVM modules target JVM bytecode level 11. Install Android SDK Platform 37.0 and Build Tools 36.0.0. Set `ANDROID_HOME` or use the Android Studio-generated `local.properties`.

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

On an emulator or device, run `./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest`. The data tests use isolated Room databases for import, restart, validation, rollback and update checks, plus training plans, duplicate/concurrent intents, midnight and zone changes, goal snapshots, cancellation, exclusion Undo and daily credit beyond the goal. Training tests also cover delayed callbacks across Undo and repository restarts, retained session content after dictionary retirement, ordered active-session lookup and migration from the exported v1 schema. Pure repetition, selection and streak tests run with `:domain:test`. The app launch test exercises the production Hilt binding and the packaged asset. Preferences DataStore tests run with `:data:testDebugUnitTest` using temporary files.

## Hosted checks and review

The [Verify workflow](../.github/workflows/verify.yml) runs **Android checks** and **Dictionary checks** on PRs into `main` and on pushes to `main`. PR jobs can restore the Gradle cache. Only `main` jobs save to it. Reports are kept for seven days, and successful `main` pushes retain the debug APK for 14 days. The APK uses standard debug signing. [Dependabot](../.github/dependabot.yml) groups weekly Gradle and Actions updates. Verify its first scheduled runs after the config reaches the default branch.

Use the [PR template](../.github/pull_request_template.md). CodeRabbit loads the [path instructions](../.coderabbit/instructions/) and uses the [V3 declaration](../.coderabbit.yaml) with inheritance enabled when the configuration source selects this revision. Confirm the selected revision and applied configuration in CodeRabbit's review details on a matching change. Request `@coderabbitai full review` when automatic review is skipped. Use `@coderabbitai review --preview-config` to test an unmerged configuration on a trusted draft PR. [CodeRabbit configuration verification](https://docs.coderabbit.ai/configuration/guides/validate-and-test)

## Owner verification of main protection

After both Linux CI jobs report on a real PR, the repository owner performs these checks in GitHub:

1. Require a PR, **Android checks** and **Dictionary checks**, and resolved review conversations for `main`. Require zero approving reviews.
2. Verify there are no bypass actors and force pushes and deletion are blocked. Allow squash as the PR merge method for `main`. Keep auto-merge disabled and enable automatic deletion of merged head branches.
3. Use an open, merge-ready PR with a failing required check and confirm that GitHub blocks merging. Restore the passing check without merging the test change. Record the observed configuration and checks in the issue.

The repository owner performs the final squash merge. The workflow and this checklist do not change GitHub repository settings.
