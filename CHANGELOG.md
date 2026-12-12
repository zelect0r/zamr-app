# Changelog

All notable changes to ZAMR are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.3.0] - 2026-12-12

### Added

- New **Home tab** (first tab): the zelect0r banner on top, root status
  (access, provider, version), device info (kernel, architecture, SELinux),
  module stats (installed, cumulative update counter, active/disabled),
  a storage usage bar (modules + app vs. total phone storage) and a support
  section with links to both repositories (ZAMR, ZAMRM Manager) and Ko-fi.
- **Third-party module updates** (optional, off by default): modules outside
  the ZAMR repository are checked via their own `updateJson` feed. The toggle
  lives in Settings under "Module update notifications" together with a
  warning note; external updates are also included in background update checks
  and batch updates.
- The About section now shows the open-source notice and the same support links
  as the Home tab.

### Changed

- Support texts use a single hyphen instead of a long dash.
- Screenshots were refreshed; the Home tab is now the first screenshot.

## [0.2.1] - 2026-12-12

### Fixed

- The top-bar title reads "zelect0r's Android Modules Repository Manager" (plural
  "Modules") in all locales.
- The top-bar title typography is larger: "zelect0r's" is now `headlineSmall`, the
  subtitle uses `titleSmall` in bold.
- The language list in Settings is now alphabetically ordered in the source list
  (matching the existing runtime sorting by display name).

## [0.2.0] - 2026-12-12

### Added

- ZIP imports are verified against the repository feed: SHA-256 of the archive is
  checked against the newest version when available, followed by the compatibility
  check (API level, ABI, conflicts); third-party archives are skipped with a hint.
- Downloads (modules and app updates) can resume: interrupted transfers continue
  from the last byte using HTTP Range requests; the download progress stays correct.
- Saving a log file shows a confirmation toast; exports are timestamped
  (`zamr-log-<date>-<source>.txt`).
- The language list in Settings is now sorted alphabetically.

### Changed

- The package ID is now `dev.zelect0r.zamrm` (was `dev.zelect0r.zamr`).
  This is a new installation: it cannot be applied as an in-app update over
  v0.1.18 and earlier — install the new version manually, then remove the old
  app. Afterwards the in-app updater works as usual (same signature).

## [0.1.18] - 2026-12-12

### Added

- Links in rendered module readmes are now clickable and open in an external browser.
- Configurable background check interval (1/2/3/4/6/8/12 hours, 1–6 days, 1/2 weeks, 1 month; default 6 hours).
- Wi-Fi-only toggle for background checks (unmetered network constraint, default on).
- Widget accent background option (use the accent color as the widget background instead of the banner).
- Explicit English language entry in the in-app language selector.
- Six new Material palette accent colors (24 total) with a dropdown color picker in Settings.
- Strong, theme-independent red for destructive buttons; differentiated borders for installed repo cards.
- Narrow right-aligned settings dropdowns (fixed width, same distance from the screen's right edge).

### Fixed

- ANR ("wait or force close") when installing very large modules (hash and ZIP checks moved off the main thread).
- Install terminal now auto-scrolls to the newest output while running.
- Bottom navigation labels stay on a single line.

## [0.1.17] - 2026-12-12

### Added

- A "Recently viewed" row on the Repo tab lists the last modules you opened
  (max. 10, persisted); it can be toggled off in Settings and is included in
  the Settings export/import.
- Accessibility audit test coverage: every actionable node across the Repo,
  Installed and Settings tabs must expose an accessible name.

### Changed

- Module matching is stricter: name normalization uses ASCII letters/digits
  only, and pairing falls back to the exact folder id, then a unique
  versionCode. Ambiguous names never pair.
- The "Installed first" sorting groups rows as installed repo modules,
  third-party modules, then everything else — each group alphabetically.
- Long module names are ellipsized so the status chips (active/disabled,
  third-party, update) stay visible on the card.

### Fixed

- Settings accent-color swatches and switches (Material You, widget accent,
  module-update notifications) now expose accessible names and selection state
  for screen readers.

## [0.1.16] - 2026-12-11

### Added

- Modules that are installed but not listed in the repo feed get a "Third-party"
  chip on their card (also when they have a `module.prop`).

### Fixed

- Module matching now normalizes names to ASCII letters/digits only; names that
  normalize to nothing (pure symbols, e.g. math-bold styling) are excluded, so
  stylized foreign modules are no longer paired with a feed module (e.g.
  AutoSystemBoost could be mistaken for Integrity Box).
- The Repo tab's "Installed first" sorting groups rows as: installed repo
  modules, then third-party modules, then the rest — each group alphabetically.

## [0.1.15] - 2026-12-11

### Added

- Deep links: `zamr://module/<id>` (e.g. `zamr://module/stevenblock`) opens the
  module detail screen directly from a browser or any other app.
- Regenerated the baseline profile for the current app build (faster cold start).

## [0.1.14] - 2026-12-11

### Fixed

- Large module downloads (e.g. the OP camera module) no longer freeze the UI:
  SHA-256 verification and ZIP inspection now run off the main thread (fixes a
  recurring "Wait / Force close" ANR dialog).
- The install terminal auto-scrolls to the newest output while a module is
  installing.

### Added

- Optional accent-colored widget background (Settings → Appearance) replacing
  the banner; text and icons automatically switch to a contrasting color.
- "English" is now an explicit choice in the in-app language selector.

## [0.1.13] - 2026-12-11

### Added

- Home-screen widgets (full-size and 1×1 mini) showing installed module counts and
  available updates; widgets refresh in the background and can open the app on the
  Updates tab.
- "Update now" action on module-update notifications that directly updates all
  outdated modules.
- Backup & restore: module list export (JSON), full module backup/restore
  (`tar.gz`), and app settings export/import (JSON).
- Readme images are now loaded and rendered inline (Coil), including SVG badges.
- Certificate pinning extended to the GitHub hosts used for releases and readmes.
- Compatibility warnings for module `depends=` entries that reference missing modules.
- Fullscreen screenshot gallery with swipe navigation and a page counter.
- Settings are grouped into clear sections (Appearance, Tools, Backup & transfer,
  Root status).
- Installed modules in the Repo tab are outlined with a 1 px accent border.

## [0.1.12] - 2026-12-11

### Fixed

- Module installs on APatch devices now use the APatch CLI (`apd module install`)
  instead of dropping the ZIP into `/data/adb/modules_update`, which APatch does
  not process. Updates are now actually applied on APatch devices; Magisk and
  KernelSU keep the previous `modules_update` path.
- Modules could stay flagged as "update available" forever even after installing
  the newest release: the update check used the first `versions` entry
  (highest versionCode), which is not necessarily the newest release. The latest
  version is now picked by timestamp, and modules without a `versionCode` in
  their `module.prop` fall back to a version-string comparison instead of being
  treated as permanently outdated.

## [0.1.11] - 2026-12-10

### Fixed

- Interactive install session could report failure even when the install succeeded:
  the exit code is now read via `waitFor` (with a timeout) instead of relying on
  the output stream EOF, which raced with the process teardown.

## [0.1.10] - 2026-12-10

### Fixed

- Module installs/reinstalls failed on devices where the root pre-check output
  used a slightly different format; the check is now tolerant and the install
  shell itself verifies root and reports `ROOT_UID` / `INSTALL_OK`.

## [0.1.9] - 2026-12-10

### Added

- Interactive install terminal: module installs run in the terminal with live
  output and an input field for installers that require interactive answers.

## [0.1.8] - 2026-12-10

### Added

- 22 UI translations plus an in-app language selector (System default + 22 languages).
- Fullscreen screenshot viewer on the module detail screen.
- GitHub Pages landing page (https://zelect0r.github.io/zamr-app/).
- Quick Settings tile showing the count of available module updates; tapping it
  opens the app on the Updates tab.
- Settings export/import as JSON (filter URL, theme, language, update settings).
- Splash screen (official Android 12+ SplashScreen API) with the ZAMR foreground icon.
- Themed (monochrome) launcher icons for Android 13+.
- UI smoke tests via Robolectric on the JVM (part of the required CI `check` job).
- More unit tests (format helpers, log-level parsing, hashes, compatibility checks).
- CI checks (unit tests, lint, debug build) required on `main`; Dependabot updates.

### Changed

- Network security config forbids cleartext traffic except `127.0.0.1`/`localhost`
  (WebUI server).
- Feed TLS connections are pinned to `zelect0r.github.io` (SPKI SHA-256).
- Removed `READ/WRITE_EXTERNAL_STORAGE` permissions — module export/backup use the
  Storage Access Framework (no runtime storage access needed).
- Regenerated the baseline profile; upgraded commonmark, WorkManager, uiautomator
  and profileinstaller dependencies.

### Fixed

- Kotlin compiler warnings cleaned up across data and ui modules.
- Quick settings tile read the repo index from `OpResult.value` (not `output`).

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
