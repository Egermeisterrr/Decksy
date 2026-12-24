# Release delivery

`app/build.gradle.kts` defines the release version. A canonical `major.minor.patch` version produces `major × 1,000,000 + minor × 1,000 + patch` as Android's version code. Use a higher version for each new release and add matching notes in `docs/releases/v<version>.md`. The app ID and signing certificate must stay the same for in-place upgrades.

## Configure signing

The owner creates the `release-signing` GitHub Actions environment before pushing a release tag. Restrict its deployment refs to `v*` **tags**. Restrict creation, modification and deletion of matching tags to the owner via repository rules. Configure environment approval where available if another reviewer is required. Keep an offline backup of the release keystore and its recovery credentials. [GitHub environment settings](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)

Set these values on the `release-signing` environment:

| Type | Name | Value |
| --- | --- | --- |
| Secret | `DECKSY_KEYSTORE_BASE64` | Base64-encoded release keystore |
| Secret | `DECKSY_STORE_PASSWORD` | Keystore password |
| Secret | `DECKSY_KEY_PASSWORD` | Signing key password |
| Variable | `DECKSY_KEY_ALIAS` | Alias of the release signing key |
| Variable | `DECKSY_CERT_SHA256` | Lowercase SHA-256 of the DER-encoded signing certificate, without separators |

Gradle builds an unsigned, optimized release. The packaging script aligns and signs it with Android SDK Build Tools 36.0.0. The script verifies APK alignment, Android signature and certificate fingerprint, then verifies the checksum it writes to `SHA256SUMS`. Signing credentials are passed through environment variables. The keystore is used only during the signing step and is removed when that step exits. [Android APK signing](https://developer.android.com/tools/apksigner)

## Rehearse

Once the workflow is on the default branch, run **Prepare Android release** manually in Actions. This uses a fresh temporary signing key and uploads a `decksy-rehearsal` artifact containing the APK, checksum and notes. It requires no release signing credentials and creates no GitHub release.

For an in-place upgrade rehearsal, build an older unsigned APK and the candidate, then sign both with the same temporary key using Build Tools 36.0.0. Use the lower version code for the older APK. On a verified virtual Android device, install the older APK, finish onboarding and record a few answers. Install the candidate with `adb -s "$VIRTUAL_SERIAL" install -r path/to/candidate.apk`. Relaunch and verify the preferences, daily count and unfinished session. Use the same rehearsal key for both APKs within one test. Each manual workflow run generates a fresh key.

## Prepare and review a release

1. Confirm the release commit passed Verify on `main`. Review the version, release notes and repository protection settings.
2. As owner, create and push the matching annotated tag from that commit. For the first release the tag is `v1.0.0`. The workflow accepts an owner-pushed tag on `main` history and checks the tag against the APK.
3. Download the `decksy-release` artifact or the unpublished draft's attachments. Run `shasum -a 256 -c SHA256SUMS` from the directory with the APK. Inspect the certificate using `apksigner verify --print-certs -Werr decksy-v1.0.0.apk` and compare it with the owner-held release certificate. Verify a fresh install and, once there is a previous release with that certificate, install the candidate over the previous APK on a verified virtual Android device and check study progress.
4. Review the draft notes and the attached APK and checksum. The owner publishes the draft in GitHub Releases after verification, then updates the public README with the published APK link.

If a run fails before draft creation, rerun it after correcting the cause. If a draft already exists, inspect it and its attachments in GitHub before preparing a replacement. The workflow never overwrites an existing release or publishes a draft. [GitHub CLI release creation](https://cli.github.com/manual/gh_release_create)
