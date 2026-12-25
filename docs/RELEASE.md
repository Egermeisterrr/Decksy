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

The read-only build job passes the unsigned, optimized APK and its build SHA to the signing job through an artifact from the same run. The signing job uses Android SDK Build Tools 36.0.0 to align and sign the APK. The script verifies APK alignment, Android signature and certificate fingerprint, then verifies the checksum it writes to `SHA256SUMS`. Signing credentials are passed through environment variables. The keystore is used only during the signing step and is removed when that step exits. [Android APK signing](https://developer.android.com/tools/apksigner)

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
3. Download the APK and `SHA256SUMS` from the unpublished draft. Set `RELEASE_TAG` to the tag shown in that draft. For the first release, use `v1.0.0`. Run these checks from the directory containing the downloads.

   ```sh
   RELEASE_TAG=v1.0.0
   shasum -a 256 -c SHA256SUMS
   apksigner verify --print-certs -Werr "decksy-$RELEASE_TAG.apk"
   ```

   Compare the certificate fingerprint with the owner-held release certificate. Verify a fresh install and, once there is a previous release with that certificate, install the candidate over the previous APK on a verified virtual Android device and check study progress.
4. In the same shell, use a current checkout to resolve the remote tag.

   ```sh
   git ls-remote origin "refs/tags/$RELEASE_TAG" "refs/tags/$RELEASE_TAG^{}"
   ```

   Compare the build SHA printed in the draft notes with the SHA on the `^{}` line for an annotated tag, or the tag ref SHA for a lightweight tag. After reviewing the notes and attachments, the owner publishes the draft in GitHub Releases.

## Recover from a failed run

- Rerun with the same tag if the tagged commit is correct and the failure was external to it, such as a transient runner or network error, or an incorrect signing secret. A rerun uses the original commit. If the unsigned artifact expired, rerun all jobs to rebuild it.
- If the fix requires a source change, such as adding missing release notes or correcting an APK version that disagrees with the tag, prepare a corrected commit on `main` with a higher version in `app/build.gradle.kts` and matching `docs/releases/v<new version>.md` notes. Push a new matching tag and leave the old tag in place.
- If a draft already exists, review its notes and attachments before retrying. The workflow preserves existing releases and leaves draft publication to the owner. [GitHub CLI release creation](https://cli.github.com/manual/gh_release_create)
