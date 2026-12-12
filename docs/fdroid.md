# F-Droid publishing

This app is eligible for F-Droid: it is Apache-2.0, uses only free/open-source
dependencies (AndroidX, kotlinx, NanoHTTPD, commonmark) and contains no Google
services. F-Droid builds from tagged commits and signs with its own key, so the
app's in-app updater (which installs GitHub releases signed with the private
keystore) will not work on F-Droid builds — that is expected and acceptable for
F-Droid users.

## Metadata

Submit a merge request to the [F-Droid Data repo](https://gitlab.com/fdroid/fdroiddata)
with a file `metadata/dev.zelect0r.zamr.yml`:

```yaml
Categories:
  - System
License: Apache-2.0
WebSite: https://github.com/zelect0r/zamr-app
SourceCode: https://github.com/zelect0r/zamr-app
IssueTracker: https://github.com/zelect0r/zamr-app/issues
Changelog: https://github.com/zelect0r/zamr-app/releases

AutoName: ZAMR
Summary: Manage root modules from the zamr repository
Description: |
  ZAMR is a module manager for Magisk, KernelSU and APatch. It lets you
  browse the zamr module repository, install/update/uninstall modules,
  run module WebUIs and actions, back up module data, view logs, and
  more — all from your phone with root access.

RepoType: git
Repo: https://github.com/zelect0r/zamr-app.git

Builds:
  - versionName: 0.1.18
    versionCode: 19
    commit: v0.1.18
    gradle:
      - yes
```

Notes:

- `gradle: yes` builds the `app` module from the repository root (the top-level
  Gradle project assembles the Android application).
- Keep `versionCode`/`versionName` in sync with `app/build.gradle.kts` for each
  new release tag.
- R8 resource shrinking is enabled for release builds; you can check the APK
  with `fdroid check` before submitting.
- The app requests root (`su`) and creates a reboot prompt; F-Droid will list it
  under the "Root" anti-feature category automatically.

## Local verification

```bash
# optional: use fdroidserver to lint metadata
fdroid lint metadata/dev.zelect0r.zamr.yml
```
