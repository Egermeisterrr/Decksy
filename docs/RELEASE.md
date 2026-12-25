# Release delivery

`app/build.gradle.kts` defines the release version. A canonical `major.minor.patch` version produces `major × 1,000,000 + minor × 1,000 + patch` as Android's version code. Use a higher version for each new release and add matching notes in `docs/releases/v<version>.md`. The app ID and signing certificate must stay the same for in-place upgrades.

## Configure signing

The owner creates the `release-signing` GitHub Actions environment before pushing a release tag. Restrict its deployment refs to `v*` **tags**. Configure environment approval where available if another reviewer is required. Keep an offline backup of the release keystore and its recovery credentials. [GitHub environment settings](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)

Set these values on the `release-signing` environment:

| Type | Name | Value |
| --- | --- | --- |
| Secret | `DECKSY_KEYSTORE_BASE64` | Base64-encoded release keystore |
| Secret | `DECKSY_STORE_PASSWORD` | Keystore password |
| Secret | `DECKSY_KEY_PASSWORD` | Signing key password |
| Variable | `DECKSY_KEY_ALIAS` | Alias of the release signing key |
| Variable | `DECKSY_CERT_SHA256` | Lowercase SHA-256 of the DER-encoded signing certificate, without separators |

Gradle builds an unsigned, optimized release. The packaging script aligns and signs it with Android SDK Build Tools 36.0.0. The script verifies APK alignment, Android signature and certificate fingerprint, then verifies the checksum it writes to `SHA256SUMS`. Signing credentials are passed through environment variables. The keystore is used only during the signing step and is removed when that step exits. [Android APK signing](https://developer.android.com/tools/apksigner)

## Protect release tags

1. Open **Settings → Rules → Rulesets** and choose **New tag ruleset**.
2. Set enforcement to **Active** and add `v*` as an include pattern for tags.
3. Enable **Restrict updates** and **Restrict deletions**. Keep the bypass list empty so published or pending tags cannot be moved or deleted through this ruleset.
4. To restrict who can create tags, use a separate active tag ruleset for `v*` with **Restrict creations** and an owner-controlled bypass. Keep the update and deletion rules in the ruleset with no bypass.

The workflow checks the current tag on `origin` immediately before draft creation. The ruleset also protects the tag between that check and publication. [GitHub tag rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/creating-rulesets-for-a-repository)

## Rehearse

Once the workflow is on the default branch, run **Prepare Android release** manually in Actions. This uses a fresh temporary signing key and uploads a `decksy-rehearsal` artifact containing the APK, checksum and notes. It requires no release signing credentials and creates no GitHub release.

For an in-place upgrade rehearsal, build an older unsigned APK and the candidate, then sign both with the same temporary key using Build Tools 36.0.0. Use the lower version code for the older APK. On a verified virtual Android device, install the older APK, finish onboarding and record a few answers. Install the candidate with `adb -s "$VIRTUAL_SERIAL" install -r path/to/candidate.apk`. Relaunch and verify the preferences, daily count and unfinished session. Use the same rehearsal key for both APKs within one test. Each manual workflow run generates a fresh key.

## Prepare and review a release

1. Confirm the release commit passed Verify on `main`. Review the version, release notes and repository protection settings.
2. As owner, create and push the matching annotated tag from that commit. For the first release the tag is `v1.0.0`. The workflow accepts an owner-pushed tag on `main` history and checks the tag against the APK version. It records the build commit and compares it with the current tag on `origin`. For an annotated tag it compares the commit the tag points to. A mismatch stops the workflow before draft creation.
3. Download the APK and `SHA256SUMS` from the unpublished draft. The production job attaches these files directly to the draft. Run `shasum -a 256 -c SHA256SUMS` from the directory with the APK. Inspect the certificate using `apksigner verify --print-certs -Werr decksy-v1.0.0.apk` and compare it with the owner-held release certificate. Verify a fresh install and, once there is a previous release with that certificate, install the candidate over the previous APK on a verified virtual Android device and check study progress.
4. Compare the build SHA printed in the draft notes with the commit that the remote tag points to. From a current checkout, run `git ls-remote origin refs/tags/v1.0.0 "refs/tags/v1.0.0^{}"` and use the SHA on the `^{}` line for an annotated tag, or the tag ref SHA for a lightweight tag. After reviewing the notes and attachments, the owner publishes the draft in GitHub Releases.

If a run fails before draft creation, rerun it after correcting the cause. If a draft already exists, inspect it and its attachments in GitHub before preparing a replacement. The workflow never overwrites an existing release or publishes a draft. [GitHub CLI release creation](https://cli.github.com/manual/gh_release_create)
