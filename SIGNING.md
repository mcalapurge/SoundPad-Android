# Signing Android downloads

For direct APK distribution use one permanent signing key. If you already have a release key, reuse it. Otherwise create one once, outside the checkout, on a trusted computer.

```sh
mkdir -p "$HOME/.soundpad-signing"
chmod 700 "$HOME/.soundpad-signing"
keytool -genkeypair -keystore "$HOME/.soundpad-signing/release.p12" \
  -storetype PKCS12 -alias soundpad -keyalg RSA -keysize 3072 -validity 12000
```

Use a unique password from a password manager. Certificate details are public, so use a public publisher name. Keep a separate encrypted backup of the keystore and a recoverable copy of its password. Never upload the keystore. Record the SHA-256 certificate fingerprint from `keytool -list -v -keystore "$HOME/.soundpad-signing/release.p12"`.

For each release, increment versionCode and update versionName in app/build.gradle.kts. Run from the repository root on macOS or Linux with Android SDK build tools installed.

```sh
tools/sign-release.sh "$HOME/.soundpad-signing/release.p12"
```

Enter the password at the prompt. Check that the reported SHA-256 certificate fingerprint matches your record. Publish only `app/build/outputs/apk/release/SoundPad-signed.apk` after the script succeeds. For a different SDK build tools version set APKSIGNER to its apksigner executable.

## Moving from the debug-signed alpha

The new signer cannot update the old installation directly. Tell users to export each project including their autosave with Save to a file, verify the files outside the app and preserve any unused sample originals before uninstalling the alpha. Then install the new APK and reopen those files. Test this migration on a spare device first.
