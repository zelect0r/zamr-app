# Contributing

Thanks for taking the time to contribute to ZAMR!

## How to help

- **Report bugs** — open an issue with the steps to reproduce, the root manager
  (Magisk / KernelSU / APatch) and its version, and the ZAMR version.
- **Request features** — describe the use case and why the current behavior is
  insufficient.
- **Fix bugs / implement features** — fork, create a branch, implement, test,
  and open a pull request.

## Development setup

- Android Studio (or command line) with JDK 17 and the Android SDK (platform 35
  is used for compilation).
- Build debug APK: `JAVA_HOME=<jdk17> ./gradlew --no-daemon assembleDebug`
- Run unit tests: `JAVA_HOME=<jdk17> ./gradlew --no-daemon testDebugUnitTest`
- Release build: `JAVA_HOME=<jdk17> ./gradlew --no-daemon assembleRelease`

## Code style and conventions

- **Language:** everything in this repository must be English — UI strings,
  comments, KDoc, README, and commit messages.
- Follow the existing architecture: `data/` for models and I/O, `ui/` for
  Compose screens and state holders. Keep the view model as the single source of
  truth for UI state.
- Compose screens must not read `vm.state.value` directly; collect the state
  with `collectAsState()` and pass plain values down as parameters.
- Destructive actions (uninstall, disable, reinstall, reboot) always need a
  confirmation dialog.
- Match the existing Material 3 style and use theme tokens instead of hard-coded
  colors.

## Signing and release

- **Debug builds** use the placeholder keystore `keystore/zamr-debug.jks`
  (alias `zamr`, password `zamrdebug`), committed for reproducible local builds.
- **Release builds** in CI are signed with a private keystore supplied through
  GitHub secrets: `ZAMR_KEYSTORE_B64` (base64 of the `.jks`), `ZAMR_KEYSTORE_PASSWORD`,
  and optional `ZAMR_KEY_ALIAS`. Locally without those secrets, `assembleRelease`
  falls back to the placeholder keystore.
- The in-app updater installs downloaded releases only when the signature matches
  the installed app. Releases signed with the private keystore cannot be installed
  over placeholder-signed builds (v0.1.3 and earlier) — those need a one-time
  manual install.
- Releases are published by the GitHub Actions workflow
  `.github/workflows/release-apk.yml` when a `v*` tag is pushed.
- Before tagging: bump `versionCode` and `versionName` in
  `app/build.gradle.kts`.

## Testing

- Unit tests live in `app/src/test/` (JUnit 4). Cover pure logic: version
  comparison, hash parsing, module compatibility checks, and the update check.
- UI smoke tests also live in `app/src/test/` and run on the JVM via
  Robolectric as part of `testDebugUnitTest` — no device or emulator needed.
- Device verification is manual. The maintainer verifies on a rooted device
  (OnePlus 8T) before each release.
