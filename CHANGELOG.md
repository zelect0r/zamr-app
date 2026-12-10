# Changelog

All notable changes to ZAMR are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Splash screen (official Android 12+ SplashScreen API) with the ZAMR foreground icon.
- `CHANGELOG.md` (this file).

### Changed

- Removed `READ/WRITE_EXTERNAL_STORAGE` permissions — module export/backup use the
  Storage Access Framework (no runtime storage access needed).
- Regenerated the baseline profile for the current code state.

## [0.1.7] - 2026-12-10

### Fixed

- Release-only startup crash (`NoSuchMethodException` for Room-generated
  `WorkDatabase_Impl` constructors stripped by R8) — keep rules added.
- Feed readme URLs pointing to non-existent `main` branches (now `master`).

### Added

- 22 UI translations (de, fr, es, it, pt, nl, pl, cs, tr, ru, uk, da, no, fi,
  sv, el, ar, hi, ja, ko, zh, in) selected automatically from the system locale.
- In-app language selector in Settings (system default + 22 languages).
- Fullscreen screenshot viewer on the module detail page.
- Network Security Config (cleartext only for `127.0.0.1`/`localhost` WebUI).
- Themed (monochrome) launcher icons for Android 13+.
- Accessibility fixes (content descriptions).
- Compose UI smoke tests and additional unit tests.
- GitHub Pages landing page and README screenshots.

## [0.1.6] - 2026-12-10

### Added

- Module update notifications in the background (optional, Settings toggle).
- "What's new" dialog after an in-app update.
- Markdown rendering of module readmes in the detail screen.

### Changed

- Toolchain upgrade: AGP 9.5.3, Gradle 9.9.4, Kotlin 2.5.0, updated CI actions.
- GitHub topics for both repositories.

> Note: v0.1.6 had the release-only startup crash fixed in v0.1.7.

## [0.1.5] - 2026-12-09

### Added

- Baseline profile for faster cold starts (macrobenchmark module).
- Private keystore signing for CI releases (GitHub secrets).

## [0.1.4] - 2026-12-09

### Added

- Feed signature verification (RSA/SHA-256) for the module index.
- Verified downloads: SHA-256 per module ZIP, APK digest + signer check.
- Compatibility checks before install (API/ABI/conflicts).
- Safe mode with bootloop protection (auto-restore after 3 boots).
- In-app updater hardening.
- R8 minification + resource shrinking for release builds.
- WebView hardening.
