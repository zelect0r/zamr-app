# zelect0r's ZAMR App
![](./assets/banner.webp)

The companion app for the [**zamr**](https://github.com/zelect0r/zamr) module repository:
manage your Android root modules directly from your phone.

## Features

| Feature | Description |
| --- | --- |
| Install / Update | Install modules directly from the zamr repo (via `/data/adb/modules_update`) |
| Uninstall | Remove modules cleanly from the device |
| Enable / Disable | Toggle modules with or without uninstalling (`disable` flag) |
| WebUI | Show modules with their own `webroot` in an in-app WebView |
| Actions | Modules with `action.sh` get an action button; the output is displayed |
| Update detection | `versionCode` comparison between the repo index and the installed module |
| ZIP import | Install any module ZIP file from the device |
| Root managers | Automatic detection of **Magisk**, **KernelSU** and **APatch** |

## Download

📲 **ZAMR · Module Manager** – [Latest version on GitHub Releases](https://github.com/zelect0r/zamr-app/releases/latest)

The APK is built via GitHub Actions. Pushing a tag `v*` automatically creates a
release with the APK attached.

## Support

If you find the ZAMR app useful and want to support its development,
you can support me on Ko-fi.

[☕️ Support zelect0r/zamr on Ko-fi](https://ko-fi.com/zelect0r)

## Requirements

- Android 8 or newer (API 26+)
- A compatible root manager: Magisk, KernelSU or APatch
- Root access (`su`) for all module operations

## Safety

Root modules change system behavior. Create a full backup before installing and
read the instructions of the upstream project. Use at your own risk.

## Build

Requirements: JDK 17, Android SDK (compileSdk 35).

```bash
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

The release build is signed with the debug signing config for the first
distribution. For real distribution please configure your own keystore
(see `app/build.gradle.kts`).

## Project structure

```
app/src/main/java/dev/zelect0r/zamr/
├── MainActivity.kt          # Entry point, routing, dialogs
├── data/
│   ├── Model.kt             # Data model of json/modules.json
│   ├── Su.kt                # Root command execution (su)
│   ├── RootManager.kt       # Magisk/KernelSU/APatch detection
│   ├── RepoApi.kt           # Loading the repo index
│   ├── InstalledModule.kt   # Reading installed modules
│   ├── ModuleService.kt     # Install/Uninstall/Enable/Disable/Action/Reboot
│   └── WebUiServer.kt       # Local HTTP server for module webroot
└── ui/
    ├── Theme.kt             # Colors in zamr style
    ├── MainViewModel.kt     # State + operations
    ├── Screens.kt           # Tabs & lists
    ├── ModuleDetailScreen.kt
    ├── WebUiScreen.kt
    ├── InstallZipScreen.kt
    └── SettingsScreen.kt
```

## License

Apache-2.0.
