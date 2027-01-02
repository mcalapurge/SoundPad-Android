#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
key=${1:?Supply the absolute path to the release keystore}
alias_name=${2:-soundpad}
test -f "$key" || { echo "Keystore not found" >&2; exit 1; }
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true)}
signer=${APKSIGNER:-"$sdk/build-tools/36.0.0/apksigner"}
test -x "$signer" || { echo "Set APKSIGNER to the SDK apksigner executable" >&2; exit 1; }
./gradlew :app:assembleRelease
dir=app/build/outputs/apk/release
tmp=$(mktemp -d "$dir/sign.XXXXXXXX")
trap 'rm -f "$tmp/signed.apk" "$tmp/signed.apk.idsig"; rmdir "$tmp"' EXIT
"$signer" sign --ks "$key" --ks-key-alias "$alias_name" --v4-signing-enabled false --out "$tmp/signed.apk" "$dir/app-release-unsigned.apk"
"$signer" verify --verbose --print-certs "$tmp/signed.apk"
mv "$tmp/signed.apk" "$dir/SoundPad-signed.apk"
echo "Verified $dir/SoundPad-signed.apk"
