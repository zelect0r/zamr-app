# zelect0r's ZAMR App
![](./assets/banner.webp)

The companion app for the [**zamr**](https://github.com/zelect0r/zamr) module repository:
manage your Android root modules directly from your phone.

## Features

| Feature | Beschreibung |
| --- | --- |
| Installieren / Aktualisieren | Module direkt aus dem zamr-Repo installieren (via `/data/adb/modules_update`) |
| Deinstallieren | Module sauber vom Gerät entfernen |
| Aktivieren / Deaktivieren | Module ohne Deinstallation an-/ausschalten (`disable`-Flag) |
| WebUI | Module mit eigenem `webroot` direkt in der App in einer WebView anzeigen |
| Aktionen | Module mit `action.sh` bekommen einen Aktions-Button; die Ausgabe wird angezeigt |
| Update-Erkennung | `versionCode`-Vergleich zwischen Repo-Index und installiertem Modul |
| ZIP-Import | Beliebige Modul-ZIP-Dateien vom Gerät installieren |
| Root-Manager | Automatische Erkennung von **Magisk**, **KernelSU** und **APatch** |

## Download

📲 **ZAMR · Modul-Manager** – [Aktuelle Version auf GitHub Releases](https://github.com/zelect0r/zamr-app/releases/latest)

Die APK wird über GitHub Actions gebaut. Bei einem Tag `v*` wird automatisch ein
Release mit angehängter APK erstellt.

## Support

Wenn du die ZAMR App nützlich findest und die Entwicklung unterstützen möchtest,
kannst du mich auf Ko-fi unterstützen.

[☕️ Support zelect0r/zamr auf Ko-fi](https://ko-fi.com/zelect0r)

## Requirements

- Android 8 oder neuer (API 26+)
- Ein kompatibler Root-Manager: Magisk, KernelSU oder APatch
- Root-Zugriff (`su`) für alle Modul-Operationen

## Safety

Root-Module verändern das Systemverhalten. Erstelle vor der Installation ein
vollständiges Backup und lies die Hinweise des Upstream-Projekts. Nutzung auf
eigene Gefahr.

## Build

Voraussetzungen: JDK 17, Android SDK (compileSdk 35).

```bash
./gradlew assembleRelease
# Ausgabe: app/build/outputs/apk/release/app-release.apk
```

Der Release-Build ist für die erste Verteilung mit der Debug-Signierung signiert.
Für echte Verteilung bitte einen eigenen Keystore konfigurieren
(siehe `app/build.gradle.kts`).

## Projektstruktur

```
app/src/main/java/dev/zelect0r/zamr/
├── MainActivity.kt          # Einstieg, Routing, Dialoge
├── data/
│   ├── Model.kt             # Datenmodell von json/modules.json
│   ├── Su.kt                # root-Kommandoausführung (su)
│   ├── RootManager.kt       # Erkennung Magisk/KernelSU/APatch
│   ├── RepoApi.kt           # Laden des Repo-Index
│   ├── InstalledModule.kt   # Lesen installierter Module
│   ├── ModuleService.kt     # Install/Uninstall/Enable/Disable/Aktion/Reboot
│   └── WebUiServer.kt       # lokaler HTTP-Server für Modul-Webroot
└── ui/
    ├── Theme.kt             # Farben im zamr-Stil
    ├── MainViewModel.kt     # Zustand + Operationen
    ├── Screens.kt           # Tabs & Listen
    ├── ModuleDetailScreen.kt
    ├── WebUiScreen.kt
    ├── InstallZipScreen.kt
    └── SettingsScreen.kt
```

## License

Apache-2.0.
