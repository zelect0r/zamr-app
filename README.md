## zamrm - zelect0r's Android Modules Repository Manager

![](./assets/zelect0r-banner.png)

The companion app for the [**zamr**](https://github.com/zelect0r/zamr) module repository:
manage your Android root modules directly from your phone.

## Features

| Feature | Description |
| --- | --- |
| Install / Update | Install or update modules directly from the zamr repo (via `/data/adb/modules_update`) |
| Home tab | Overview: zelect0r banner, root status (provider, version), device info (kernel, architecture, SELinux), module stats (installed, cumulative update counter, active/disabled), a storage usage bar and support links to both repositories and Ko-fi |
| Third-party updates | Optional checker (off by default) for modules outside the zamr repo via their own `updateJson` feed; toggle in Settings with a warning note |
| Re-install | Re-install the module from the module detail screen (repo or local ZIP) |
| Uninstall | Remove modules cleanly, with confirmation and a reboot prompt |
| Enable / Disable | Toggle modules with or without uninstalling (`disable` flag) |
| WebUI | Show modules with their own `webroot` in an in-app WebView |
| Built-in WebUI | Modules without a `webroot` (e.g. Vector / Zygisk Next) get a built-in manager screen |
| Actions | Modules with `action.sh` get an action button; the output is displayed |
| Update detection | `versionCode` comparison between the repo index and the installed module |
| ZIP import | Install any module ZIP file from the device |
| Root managers | Automatic detection of **Magisk**, **KernelSU** and **APatch** |
| Tab swipe | Swipe left/right to switch between Home, Repo, Installed, Updates and Settings |
| Search | Live filter for the Repo and Installed lists |
| Recently viewed | A row of recently viewed modules at the top of the Repo tab; can be disabled in Settings |
| Pull-to-refresh | Refresh Repo, Installed and Updates by pulling down |
| Installed first | The Repo tab lists installed modules first (repo modules, then third-party modules), each group alphabetically; long module names are ellipsized so status chips stay visible |
| Category filter | Filter the Repo list by module category |
| Sorting | Installed first, name, most recent or size |
| Multi-select | Long-press a card (or use the checklist icon) for batch install/update, enable/disable and uninstall |
| Install progress | A per-module progress bar in the list; a reboot prompt follows an install |
| Module details | Size, install date, license, API level, permissions, changelog, version history and readme with clickable links (opened in an external browser) |
| Backup / Export | Save the installed module list as JSON or back up module data as `tar.gz` |
| Safe mode | Disable all modules at once from Settings, with confirmation; after a reboot a boot-count guard restores all modules automatically unless deactivated |
| Bootloop protection | While safe mode is active, the app counts boots via a boot receiver and re-enables all modules after 3 boots |
| Logs | View Magisk / KernelSU / APatch and module logs in the app |
| Offline cache | The last repo index is cached and shown when there is no connection |
| Verified feed | The repo index carries an RSA/SHA-256 signature that the app verifies before accepting network or cached data |
| Material You | Optional dynamic colors derived from the wallpaper (Android 12+) |
| Background updates | Checks GitHub on a configurable schedule (1 h – 1 month, Wi-Fi-only option) and notifies about new app and module releases |
| In-app updates | Checks GitHub Releases on a configurable interval (default 6 h, and on demand in Settings), shows the changelog, downloads the APK and installs it directly |
| Quick Settings tile | Android Quick Settings tile showing the count of available module updates; tapping it opens the app on the Updates tab |
| Widgets | Home-screen widgets (full-size and 1×1 mini) with module counts and available updates; they refresh in the background |
| Restore | Re-import a module backup (`tar.gz`) or app settings (JSON) from a file |
| Update now | Module-update notifications carry an action that directly updates all outdated modules |
| Screenshot gallery | Fullscreen image viewer with swipe navigation for module screenshots |
| Verified downloads | Module ZIPs are checked against their published SHA-256 hash; app updates must match the release digest and the app's signing certificate |
| Compatibility check | Before installing, the module's min/max API level, ABI (32/64-bit), conflicts and props are validated against your device |
| Verified ZIP imports | Archives imported via the ZIP importer are verified against the feed (SHA-256 + compatibility check) before install |
| Resumable downloads | Interrupted module/app downloads continue from the last byte (HTTP Range requests) |
| Startup optimization | A baseline profile is compiled into the APK, cutting cold-start time noticeably |
| Splash screen | Official Android 12+ splash screen with the zamrm icon |
| Certificate pinning | The feed connection pins the TLS key of `zelect0r.github.io` |
| Themed icons | Monochrome launcher icon variant for themed icons (Android 13+) |
| 22 languages | Fully translated UI (System + 22 languages, in-app selector) |
| Accessibility | Touch targets and semantics are audited so screen readers announce cards, buttons, switches and progress across all tabs |
| Scrollbar | Accent-colored scrollbar in all lists that fades out shortly after scrolling stops |
| Themes | Light, Dark, AMOLED and 24 accent colors (including Black, White and Material palette colors) |

The WebUI layer mirrors the official KernelSU / APatch implementation: pages are
served verbatim over a synthetic `https://mui.kernelsu.org` origin via a
`WebViewAssetLoader`, and a native `ksu` bridge exposes the exact KernelSU API
(`exec`, `spawn`, `io`, `pm`, `toast`, …). Layout fixes (scroll-trap, `vh`
units, collapsed containers, oversized headers) are applied generically at
page-load time.

## Download

📲 **zamrm - zelect0r's Android Modules Repository Manager** – [Latest version on GitHub Releases](https://github.com/zelect0r/zamrm/releases/latest)

🖥️ **Landing page** – [zelect0r.github.io/zamr/app](https://zelect0r.github.io/zamr/app/)
(hosted by the [zamr feed repository](https://github.com/zelect0r/zamr))

📄 **Changelog** – [CHANGELOG.md](CHANGELOG.md)

Latest release: **v0.3.0** · The APK is built via GitHub Actions. Pushing a tag
`v*` automatically creates a release with the APK attached. The app can also
update itself: it checks the latest GitHub release (automatically at most every
6 hours, or via **Settings → App updates**), verifies the downloaded APK's
SHA-256 digest and signature, shows the changelog, downloads the APK and
launches the system installer.

## Screenshots

> Captured on a OnePlus 8T (dark theme). New captures should follow the naming
> and checklist in [`docs/screenshots/README.md`](docs/screenshots/README.md).

| Home |
| --- |
| ![Home](screenshots/00-home_tab_zamrm.png) |

| First start | Root method | Appearance |
| --- | --- | --- |
| ![First start](screenshots/01-first_start.png) | ![Root method](screenshots/02-root_method.png) | ![Appearance](screenshots/03-appearance.png) |

| Settings: colors | Settings: language & safe mode | Settings: backup & root |
| --- | --- | --- |
| ![Colors](screenshots/04-settings_colors.png) | ![Language & safe mode](screenshots/05-settings_language-safe_mode.png) | ![Backup & root](screenshots/06-settings_backup_root.png) |

| Settings: app updates | Settings: update interval | Settings: about |
| --- | --- | --- |
| ![App updates](screenshots/07-settings_app_updater.png) | ![Update interval](screenshots/08-settings_updater_interval.png) | ![About](screenshots/09-settings_about.png) |

| Updates | Installed modules | Detail: installed module |
| --- | --- | --- |
| ![Updates](screenshots/10-updates.png) | ![Installed modules](screenshots/11-installes_modules.png) | ![Detail installed](screenshots/12-detail_card_installed_module.png) |

| Detail: links & readme | WebUI | Disable module |
| --- | --- | --- |
| ![Links & readme](screenshots/13-detail_card_links-readme.png) | ![WebUI](screenshots/14-webui.png) | ![Disable](screenshots/15-disable_module.png) |

| Multi-uninstall | Installed: third-party | Repo |
| --- | --- | --- |
| ![Multi-uninstall](screenshots/16-multi_uninstall.png) | ![Third-party](screenshots/17-installed_third_party.png) | ![Repo](screenshots/18-repo.png) |

| Repo: not installed | Repo multi-select | Install third-party |
| --- | --- | --- |
| ![Not installed](screenshots/19-repo_non_installed.png) | ![Multi install](screenshots/20-repo_multi_install.png) | ![Install third-party](screenshots/21-install_third_party.png) |

| Repo filter | Widgets |
| --- | --- |
| ![Filter](screenshots/22-repo_filter.png) | ![Widgets](screenshots/23-widgets-standard_and_accent_color.png) |

## Support

If you find the zamrm app useful and want to support its development,
you can support me on Ko-fi.

[☕️ Support zelect0r/zamr on Ko-fi](https://ko-fi.com/zelect0r)

## Requirements

- Android 8 or newer (API 26+)
- A compatible root manager: Magisk, KernelSU or APatch
- Root access (`su`) for all module operations

## Safety

Root modules change system behavior. Create a full backup before installing and
read the instructions of the upstream project. Use at your own risk.

## Privacy

zamrm collects no usage data and contains no analytics, telemetry, or ad SDKs.
The app only connects to these hosts:

- **Your configured module repository** (default `https://zelect0r.github.io/zamr`)
  to fetch `json/modules.json` and its signature `json/modules.sig` — both are
  signature-verified, and the connection is TLS-pinned to the GitHub Pages key.
- **api.github.com** for the in-app update check (`releases/latest`) and the
  APK download from `github.com` release assets.
- **raw.githubusercontent.com** when you open a module's readme or screenshots.
- **127.0.0.1 (loopback)** for the local WebUI server — never exposed remotely.

Runtime permissions: `INTERNET`, `REQUEST_INSTALL_PACKAGES` (in-app updater),
`POST_NOTIFICATIONS` (update notifications, Android 13+), and
`RECEIVE_BOOT_COMPLETED` (safe-mode boot count). No storage permissions are
requested — backup/export use the system file picker (SAF).

## Build

Requirements: JDK 17, Android SDK (compileSdk 35).

```bash
JAVA_HOME=<path-to-jdk17> ./gradlew --no-daemon assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
JAVA_HOME=<path-to-jdk17> ./gradlew --no-daemon assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
JAVA_HOME=<path-to-jdk17> ./gradlew --no-daemon testDebugUnitTest
# Macrobenchmark / baseline profile (requires a connected device)
JAVA_HOME=<path-to-jdk17> ./gradlew --no-daemon :macrobenchmark:connectedCheck
```

The macrobenchmark module measures cold app startup (StartupTimingMetric) and
can generate a baseline profile. Copy the produced `baseline-prof.txt` from
`macrobenchmark/build/outputs/connected_android_test_additional_output/` to
`app/src/main/res/baseline-prof.txt` to ship it with the app.

UI smoke tests (`app/src/test/java/dev/zelect0r/zamr/UiSmokeTest.kt`)
run on the JVM via Robolectric as part of `testDebugUnitTest` (and therefore in
the required CI `check` job). They do not need a device or emulator; GitHub-hosted
runners cannot boot an emulator reliably (no KVM).

Signing:

- **Debug builds** use the placeholder keystore `keystore/zamr-debug.jks`
  (alias `zamr`, password `zamrdebug`), committed for reproducible local builds.
- **Release builds** in CI are signed with a private keystore supplied through
  GitHub secrets: `ZAMR_KEYSTORE_B64` (base64 of the `.jks`), `ZAMR_KEYSTORE_PASSWORD`,
  and optional `ZAMR_KEY_ALIAS`. Locally without those secrets, `assembleRelease`
  falls back to the placeholder keystore.
- The in-app updater installs downloaded releases only when the signature matches
  the installed app. Releases signed with the private keystore cannot be installed
  over older placeholder-signed builds — those need a one-time manual install.

## Project structure

```
app/src/main/java/dev/zelect0r/zamr/
├── MainActivity.kt          # Entry point, routing, dialogs
├── data/
│   ├── Model.kt             # Data model of json/modules.json
│   ├── Su.kt                # Root command execution (su)
│   ├── RootManager.kt       # Magisk/KernelSU/APatch detection
│   ├── RepoApi.kt           # Loading the repo index (with offline cache)
│   ├── FeedVerifier.kt      # RSA/SHA-256 signature check of the feed
│   ├── InstalledModule.kt   # Reading installed modules (size, install date)
│   ├── ModuleService.kt     # Install/Uninstall/Enable/Disable/Action/Reboot
│   ├── ModuleLogs.kt        # Discovering and reading system/module logs
│   ├── ModuleUpdates.kt     # Pure logic for detecting outdated installed modules
│   ├── DownloadRanges.kt    # Parses HTTP Content-Range headers for resume
│   ├── SafeModeGuard.kt     # Safe-mode marker + boot count guard
│   ├── BootReceiver.kt      # Re-enables modules after boot in safe mode
│   ├── QuickSettingsTile.kt # Quick settings tile with update count
│   ├── KsuBridge.kt         # Native ksu bridge for module WebUIs
│   ├── WebUiServer.kt       # Local HTTP server for module webroot
│   ├── WebUiAssetLoader.kt  # KernelSU-style WebViewAssetLoader
│   ├── UpdateWorker.kt      # 6-hour background update check + notification
│   └── AppUpdate.kt         # GitHub release check + APK metadata
└── ui/
    ├── Theme.kt             # Light/Dark/AMOLED, Material You + 24 accent colors
    ├── MainViewModel.kt     # State + operations
    ├── Screens.kt           # Tabs (pager), lists, search, filters, selection
    ├── ModuleDetailScreen.kt
    ├── LogsScreen.kt        # Log source picker and monospace viewer
    ├── WebUiScreen.kt       # WebView + layout-fix injection
    ├── WebThemeCss.kt       # Material 3 tokens for internal/colors.css
    ├── FadingAccentScrollbar.kt # Fading accent scrollbar for lists
    ├── AppUpdateDialog.kt   # Update dialog with download progress
    ├── InstallZipScreen.kt
    ├── TerminalScreen.kt
    └── SettingsScreen.kt
app/src/main/assets/webui/vector/   # Built-in WebUI for Vector / Zygisk Next
app/src/main/res/raw/feed_public.pem # Public key of the signed feed
macrobenchmark/src/main/java/dev/zelect0r/zamr/macrobenchmark/
└── StartupBenchmarkTest.kt   # Startup timing + baseline profile generation
```

## License

Apache-2.0.

Copyright © 2026 zelect0r. All rights reserved.
