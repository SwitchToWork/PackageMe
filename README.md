<div align="center">

# PackageMe

**A lightweight package installer for Android — small, fast, and free of the usual clutter.**

It opens APK, APKS, APKM, XAPK and ZIP files, installs them silently through Root, Shizuku, wireless
debugging or the system installer, and stays out of the way while it does. No ads, no analytics, no
account — just the install, a debloater, and the few tools you actually reach for.

Root · Shizuku · Wireless debugging · System · Android 8+

</div>

---

## Screenshots

| Install | Install sheet | Apps |
|:--:|:--:|:--:|
| <img src="screenshots/home.png" width="200"> | <img src="screenshots/install.png" width="200"> | <img src="screenshots/apps.png" width="200"> |

| Debloater | Settings | About |
|:--:|:--:|:--:|
| <img src="screenshots/debloater.png" width="200"> | <img src="screenshots/settings.png" width="200"> | <img src="screenshots/about.png" width="200"> |

---

## Features

**Install**
- APK, APKS, APKM, XAPK and ZIP — split APKs and OBB are handled
- Root, Shizuku, wireless debugging (adb) or the system installer, with named profiles
- Install from a link, from any app, or from a file
- Signature check, downgrade, test-only and low-SDK bypass
- Silent installs in the background with a progress notification
- Screen-lock confirmation before installing
- Detects Xposed / LSPosed modules and opens LSPosed for them

**Manage**
- App list with icons, search and filters
- Open, share APK, back up APKs, permissions, signature, freeze, clear data, clone
- Install any app as a dual (clone) beside the original
- History of everything the installer did, with logs

**Security**
- Offline virus scan with ClamAV's free signature database — no key, no quota, works without a connection
- Hashes the APK and every file inside it; optional MalwareBazaar, Team Cymru, CIRCL and VirusTotal lookups

**Debloat**
- The Universal Android Debloater list, bundled and updatable
- Categories, warnings and the list's own description per app
- Save apps, save presets, restore anything removed

**Look**
- Light, dark and pitch black, plus a Material theme
- Centre-card or bottom-sheet sheets
- Eight languages: English, हिन्दी, Español, Deutsch, 日本語, 简体中文, Türkçe, 한국어

---

## Install

1. Install `PackageMe-<version>.apk`.
2. Open **Settings → Authorizer** and pick **Root**, **Shizuku**, **Wireless debugging** or **System**.
3. For silent installs without root, flash `PackageMe-<version>-module.zip` in Magisk / KernelSU.

---

## Build

PackageMe is a native Kotlin app — Jetpack Compose, Material 3, and Pebble's design system
(OneGitSans type scale, sage palette, 28dp cards, pill controls, floating bottom bar).

```bash
./gradlew :app:assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17+ and Android SDK platform 37.2 with build-tools 37.

---

## About

**Developer** — BonkerUnkil · Prompt Engineering, Android Debugging, UI/UX Design
**Owned by** — WorkFluently · [@WorkFluentAgency](https://t.me/WorkFluentAgency)
**Built with** — Java · Shell · JavaScript · HTML · CSS · XML · Python
**Design language** — Gitly

Built on the shoulders of **InstallerX Revived** and **InstallerX** by Rosan (GPL-3.0).
Debloat data: the Universal Android Debloater list, by the Universal-Debloater-Alliance.

---

## Licence

GPL-3.0. See [LICENSE](LICENSE).
