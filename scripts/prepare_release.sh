#!/usr/bin/env bash
set +x
set -euo pipefail

if [[ $# != 2 && $# != 3 ]]; then
    echo "Usage: $0 UNSIGNED_APK OUTPUT_DIRECTORY [EXPECTED_TAG]" >&2
    exit 2
fi

: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}"
: "${DECKSY_KEYSTORE:?Set DECKSY_KEYSTORE to the signing keystore path}"
: "${DECKSY_KEY_ALIAS:?Set DECKSY_KEY_ALIAS}"
: "${DECKSY_STORE_PASSWORD:?Set DECKSY_STORE_PASSWORD}"
: "${DECKSY_KEY_PASSWORD:?Set DECKSY_KEY_PASSWORD}"
: "${DECKSY_CERT_SHA256:?Set DECKSY_CERT_SHA256 to the expected lowercase certificate digest}"

tools="$ANDROID_HOME/build-tools/36.0.0"
input_apk="$1"
output_dir="$2"
notes_dir="$(cd "$(dirname "$0")/../docs/releases" && pwd)"
badging="$("$tools/aapt2" dump badging "$input_apk")"
package_line="$(sed -n '1p' <<< "$badging")"
version="$(sed -n "s/^package: name='dev\.egermeister\.decksy' versionCode='[0-9][0-9]*' versionName='\([^']*\)'.*/\1/p" <<< "$package_line")"
if [[ ! "$version" =~ ^[1-9][0-9]{0,3}\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$ ]]; then
    echo "Expected a Decksy APK with a canonical release version." >&2
    exit 1
fi

tag="v$version"
if [[ $# == 3 && "$3" != "$tag" ]]; then
    echo "Release tag must be $tag to match the APK." >&2
    exit 1
fi
if [[ ! -s "$notes_dir/$tag.md" ]]; then
    echo "Missing release notes for $tag." >&2
    exit 1
fi

umask 077
work_dir="$(mktemp -d)"
trap 'rm -rf "$work_dir"' EXIT
apk="decksy-$tag.apk"

"$tools/zipalign" -P 16 -f 4 "$input_apk" "$work_dir/aligned.apk"
"$tools/apksigner" sign --ks "$DECKSY_KEYSTORE" --ks-key-alias "$DECKSY_KEY_ALIAS" \
    --ks-pass env:DECKSY_STORE_PASSWORD --key-pass env:DECKSY_KEY_PASSWORD \
    --v4-signing-enabled false --out "$work_dir/$apk" "$work_dir/aligned.apk"
"$tools/zipalign" -c -P 16 4 "$work_dir/$apk"
verification="$("$tools/apksigner" verify --print-certs -Werr "$work_dir/$apk")"
certificate="$(sed -n 's/^Signer #[0-9][0-9]* certificate SHA-256 digest: //p' <<< "$verification")"
if [[ "$certificate" != "$DECKSY_CERT_SHA256" ]]; then
    echo "APK signer does not match the expected release certificate." >&2
    exit 1
fi

(
    cd "$work_dir"
    shasum -a 256 "$apk" > SHA256SUMS
    shasum -a 256 -c SHA256SUMS
)
cp "$notes_dir/$tag.md" "$work_dir/release-notes.md"
mkdir -p "$output_dir"
cp "$work_dir/$apk" "$work_dir/SHA256SUMS" "$work_dir/release-notes.md" "$output_dir/"
