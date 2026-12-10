# AGENTS.md

Guidance for AI coding agents working in this repository.

## Project
ZAMR · Module Manager — a native Android app (Kotlin + Jetpack Compose, Material 3)
for managing root modules from the [zamr](https://github.com/zelect0r/zamr) repository.
Supports Magisk, KernelSU and APatch.

## Commands
- Build debug APK: `JAVA_HOME=<jdk17> ./gradlew --no-daemon assembleDebug`
- Build release APK: `JAVA_HOME=<jdk17> ./gradlew --no-daemon assembleRelease`
- APK output: `app/build/outputs/apk/<flavor>/app-<flavor>.apk`
- Install on device: `adb install -r app/build/outputs/apk/debug/app-debug.apk` then
  `adb shell am force-stop dev.zelect0r.zamr` + `adb shell am start -n dev.zelect0r.zamr/.MainActivity`

## Language
Everything in this repository must be English: UI strings, snackbars, comments,
KDoc, README, and commit messages.

## Architecture
- `data/Model.kt` — JSON models (`RepoIndex`, `RepoModule`, …), `RootStatus`, sealed `OpResult<T>`.
- `data/Su.kt` — `su` command execution via `ProcessBuilder`.
- `data/RootManager.kt` — root manager detection (`RootEnv`).
- `data/RepoApi.kt` — fetches `<base>/json/modules.json` over HTTP and caches the index at
  `cacheDir/repo_index.json`; on network failure it returns the cache with
  `OpResult.Success.output == RepoApi.CACHE_MARKER`.
- `data/InstalledModule.kt` — reads installed modules under `/data/adb/modules/*/module.prop`
  plus size (`du -sk`) and install timestamp (`stat -c %Y`; values before 2000 are hidden).
- `data/ModuleService.kt` — install/uninstall/enable/disable/actions/reboot via su.
- `data/ModuleLogs.kt` — discovers and reads Magisk/KernelSU/APatch and module log files.
- `data/KsuBridge.kt` — native `ksu` bridge for module WebUIs (exec/spawn/io/pm), mirroring KernelSU/APatch.
- `data/WebUiServer.kt` — NanoHTTPD server exposing module webroots at `http://127.0.0.1:<port>/<id>/`.
- `data/WebUiAssetLoader.kt` — KernelSU-style `WebViewAssetLoader` with synthetic `https://mui.kernelsu.org` origin.
- `ui/MainViewModel.kt` — state holder; routing; persistence via SharedPreferences (`zamr_prefs`);
  install progress, multi-select batch operations, backup/export, log viewer state, safe mode.
- `ui/Theme.kt` — Material 3 light/dark/AMOLED, Material You dynamic colors (API 31+),
  and 18 selectable accent color themes (`THEMES`).
- `ui/WebThemeCss.kt` — Material 3 token CSS served as `internal/colors.css` to WebUIs.
- `ui/WebUiScreen.kt` — WebView host; generic layout-fix injection at page-load (scroll-trap, vh, headers).
- `data/AppUpdate.kt` — in-app updater: fetches `releases/latest` from GitHub, picks the `.apk`
  asset, compares tags (`v0.1.1` → `0.1.1`) via `isNewer()`.
- `data/UpdateWorker.kt` — WorkManager periodic (6 h) background update check with a
  notification (`zamr_updates` channel, ID 4101); notifies once per version.
- `ui/AppUpdateDialog.kt` — Material 3 dialog for a found release: notes, size, download
  progress, Install button, link to the release page.
- `ui/FadingAccentScrollbar.kt` — hand-drawn vertical scrollbar (accent color, fades out ~400 ms
  after scrolling stops). Driven by `firstVisibleItemIndex` + `firstVisibleItemScrollOffset`
  (per-pixel) through `snapshotFlow`, with a short animation so the thumb glides smoothly.
  Always place it next to a `LazyColumn`, never inside its content scope (composables are
  not allowed there).
- `ui/Screens.kt` — tabs (pager), lists, cards, selection mode, category filters and sorting.
- `ui/ModuleDetailScreen.kt` — module detail with metadata, changelog, version history and readme.
- `ui/LogsScreen.kt` — log source chips and monospace log viewer.
- `ui/InstallZipScreen.kt`, `ui/SettingsScreen.kt`, `ui/TerminalScreen.kt` — further screens.
- `assets/webui/vector/` — built-in WebUI for modules without a webroot (Vector / Zygisk Next).

## Key behaviors
- Install copies the module ZIP to `/data/adb/modules_update/<id>.zip` and shows per-module
  download progress in the list (`installingModules` / `moduleProgress`). After finishing,
  a "Reboot now?" dialog appears (`rebootRequired`); install no longer opens the terminal.
- Multi-select: long-press a card or use the checklist icon, then batch install/update,
  enable/disable or uninstall from the bottom bar.
- Repo tab: category chips plus a sort menu (`RepoSort`: installed first, name, recent, size).
- The repo index is cached at `cacheDir/repo_index.json`; when offline the cached list is
  shown with an offline banner instead of an empty error state.
- Settings offers JSON list export, a module `tar.gz` backup, a safe-mode action that
  disables all modules after confirmation, and a "Module logs" entry (`Route.Logs`).
- `POST_NOTIFICATIONS` is requested on Android 13+; `UpdateWorker.ensureChannel` creates
  the notification channel before scheduling.
- Terminal output does not auto-scroll; users scroll manually.
- Settings persist the repo base URL, accent theme index and the Material You toggle
  (dynamic colors only on API 31+; AMOLED keeps a black background).
- Tabs are swipeable (HorizontalPager); Repo/Installed have live search; all tabs use pull-to-refresh.
- The Repo tab lists installed modules first (alphabetically), then the rest (alphabetically).
- Pull-to-refresh indicator is only shown while pulling (`distanceFraction > 0`) or while
  `loadingRepo` is true; never hard-code it visible.
- Composables must not read `vm.state.value` directly — that does not subscribe to changes
  and leaves stale values (e.g. a stuck refresh indicator). Use `collectAsState()` in the
  screen and pass plain state down as parameters (e.g. `InstalledList(isRefreshing = …)`).
- Destructive actions (uninstall, disable, reinstall, reboot) require confirmation dialogs.
- Re-install lives in the module detail screen (installed modules only), not in the list cards.
- In-app updater: auto-checks GitHub at most every 6 h (prefs key `update_check_ts`), plus a
  manual "Check for updates" in Settings. The APK is downloaded to `cacheDir/updates/` and
  installed via `FileProvider` (`<applicationId>.fileprovider`, `res/xml/file_paths.xml`),
  which needs `REQUEST_INSTALL_PACKAGES`. Debug builds use the placeholder keystore
  `keystore/zamr-debug.jks`; CI releases are signed with the private keystore from GitHub
  secrets (`ZAMR_KEYSTORE_B64`, `ZAMR_KEYSTORE_PASSWORD`, `ZAMR_KEY_ALIAS`).
- The in-app updater verifies the downloaded APK: its SHA-256 must match the release asset
  digest and its signing certificate must equal the installed app's certificate.

## Release process
- GitHub Actions workflow `.github/workflows/release-apk.yml` builds the release APK
  and creates a GitHub release when a tag `v*` is pushed.
- The job needs `permissions: contents: write` for the release step.
- Bump `versionCode` + `versionName` in `app/build.gradle.kts` before tagging.
- CI release builds are signed with a private keystore stored in GitHub secrets:
  `ZAMR_KEYSTORE_B64` (base64 of the `.jks`), `ZAMR_KEYSTORE_PASSWORD`, and optional
  `ZAMR_KEY_ALIAS` (default `zamr`). The keystore itself never enters the repository;
  a local copy with its passwords is kept outside the repo (`~/.keystores/`).
- Debug builds (and local release builds without secrets) use the placeholder keystore
  `keystore/zamr-debug.jks` (`signingConfigs.create("zamr")`, alias `zamr`,
  password `zamrdebug`). Do not remove it — local builds depend on it.
- Existing installs of v0.1.3 and earlier are signed with the placeholder keystore.
  The in-app updater only installs releases with the same signature, so the first
  private-key-signed release needs a manual (re)install on those devices.
- Latest release: `v0.1.3` (asset `zamr-app-v0.1.3.apk`), published by the workflow.

## Notes
- Do NOT commit `local.properties`, build outputs, or `.kotlin/` / `.gradle/` directories. 
- `DEFAULT_REPO_URL` points at `https://zelect0r.github.io/zamr`.
