#!/usr/bin/env bash
# Sign a prebuilt direct Orqen APK. Never generate/rotate a signing key here.
set -euo pipefail
umask 077
root="$(cd "$(dirname "$0")/.." && pwd)"
in="${1:?Usage: sign-orqen-release.sh unsigned.apk signed.apk}"
out="${2:?Usage: sign-orqen-release.sh unsigned.apk signed.apk}"
: "${ANDROID_HOME:?Set ANDROID_HOME to the verified Android SDK}"
bt="${ORQEN_BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}"
keys="${ORQEN_SIGNING_DIR:-$root/.signing}"
keystore="$keys/orqen-main-39.p12"
password="$keys/orqen-main-39.password"
alias=orqen-main-39
test -f "$in" && test ! -e "$out" && test ! -L "$out"
if [[ ! -f "$keystore" || ! -f "$password" || -L "$keystore" || -L "$password" ]]; then
    echo 'Restore the original private .signing/ backup. Do not generate a replacement key.' >&2
    exit 1
fi
expected="$(cat "$root/docs/build/manual-signing-fingerprint.txt")"
[[ "$expected" =~ ^[0-9a-f]{64}$ ]]
actual="$(keytool -exportcert -alias "$alias" -keystore "$keystore" -storetype PKCS12 -storepass:file "$password" | sha256sum | cut -d ' ' -f 1)"
if [[ "$actual" != "$expected" ]]; then
    echo 'Signing certificate does not match the pinned Orqen direct-release certificate.' >&2
    exit 1
fi
stage="$(mktemp -d)"
trap 'rm -rf -- "$stage"' EXIT
"$bt/aapt" dump badging "$in" > "$stage/input.txt"
grep -Fq "package: name='com.orqen.harness'" "$stage/input.txt"
"$bt/zipalign" -f -P 16 4 "$in" "$stage/aligned.apk"
"$bt/apksigner" sign --ks "$keystore" --ks-key-alias "$alias" --ks-pass "file:$password" \
    --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
    --v4-signing-enabled false --out "$stage/signed.apk" "$stage/aligned.apk"
"$bt/zipalign" -c -P 16 4 "$stage/signed.apk"
"$bt/apksigner" verify --print-certs "$stage/signed.apk" > "$stage/cert.txt"
"$bt/apksigner" verify --min-sdk-version 21 --verbose "$stage/signed.apk" > "$stage/schemes.txt"
[[ "$(awk '/Signer #1 certificate SHA-256 digest:/ { print $NF; exit }' "$stage/cert.txt")" == "$expected" ]]
for scheme in 1 2 3; do
    grep -Eq "^Verified using v${scheme} scheme .*: true" "$stage/schemes.txt"
done
# Exclusive creation: do not overwrite an existing output, even if it arrived mid-build.
(set -C; cat "$stage/signed.apk" > "$out")
cmp -s "$stage/signed.apk" "$out"
sha256sum "$out"
