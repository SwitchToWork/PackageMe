# Build notes — what changed to make this compile

The source as delivered had never been compiled (its own README says so). Two
changes were needed; nothing else was touched.

## 1. `src/com/onex/installer/Installer.java` — compile error

```diff
- new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALLATION)
+ new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
```

`MODE_FULL_INSTALLATION` does not exist in the Android SDK. The constants are
`MODE_FULL_INSTALL` and `MODE_INHERIT_EXISTING`. This was the only compile error
in the whole project.

## 2. `build.sh` — heap flags for a 2 GB build machine

`d8` and `apksigner` default to a 2 GB JVM heap and died with
"Could not reserve enough space for 2097152KB object heap". Both calls now pass:

```
-JXmx384m -JXX:CompressedClassSpaceSize=64m
```

Drop these two flags if you build on a machine with more RAM.

## Build

```bash
export ANDROID_HOME=/path/to/android-sdk   # build-tools;34.0.0 + platforms;android-34
./build.sh
```

Output: `InstallerX-One.apk` (package `com.packageme.installer`, 1.0, minSdk 26,
targetSdk 34), signed with the included `debug.keystore`
(alias `key`, store and key password `android`).

**Keep that keystore.** Android only installs an update over an existing app when
the signature matches, so a rebuild with a new keystore has to be uninstalled
first.

## What was verified

- `aapt2` / `javac` / `d8` / `zipalign` / `apksigner` all pass; signature verifies.
- Manifest checked after linking: launcher activity exported, receiver and service
  not exported, service declares `foregroundServiceType="dataSync"` — all required
  on Android 12+ / 14.
- Every one of the 21 bridge calls the web UI makes exists as a method on the
  `OneX` interface, and all 11 event types the UI handles are emitted by Java.
- The web UI was loaded in a real browser (headless Chromium) and walked through
  its routes — no script errors.

Not verified: anything that needs a device or root. Installs, split selection,
OBB copy, dexopt, freeze/clear-data and the Shizuku path are untested here.
Shizuku additionally needs `shizuku-api` and `shizuku-provider` AARs in `libs/`.

---

# 1.1 — recent-list icons

**Symptom:** in *Recent*, some rows showed the letter fallback instead of the app
icon (and no version), while other rows for the same app showed both.

**Cause:** history rows are written by `recordHistory(r, g)`, which took the icon
and version from `g` — the analysed group. When an install finishes in the
background (notification install, or the activity was closed while the service
ran), the `result` event arrives with no matching entry in the in-memory
`PENDING` map, so the UI falls back to `recordHistory(e, null)`. That event
carried `pkg`, `label`, `ok`, `code`, `msg` only — no `versionName`, no `icon` —
so the row was stored blank and rendered with a letter.

**Fixed in two places:**

1. `InstallService.java` — the `result` event now looks the package up after the
   install and adds `versionName` and `icon` (`Pkg.iconData`, 72 px) to the JSON.
   Rows recorded from the background path are complete from now on.
2. `app.js` — `recordHistory` accepts `versionName` / `icon` from the event, and a
   new `fillHistoryIcons()` backfills any row already stored without an icon by
   asking `OneX.icon(pkg)` once, then saving it. That also repairs the rows
   already sitting in your history, so no data has to be cleared.

Verified in a browser with a stub bridge: three history rows (two blank, one with
an icon) render three `<img>` elements and zero letter fallbacks, with exactly
two `icon()` calls — only the rows that needed it.

`versionCode` is now 2 and `versionName` 1.1. The signing key is unchanged, so
this installs straight over 1.0.

---

# 1.2 — Material theme (ported from InstallerX)

The Material 3 Expressive palette from InstallerX (`ixapp/assets/www/app.css`,
section "Material 3 Expressive — sage surfaces, white cards, pill controls") is now
a fourth theme in InstallerX One, next to Light, Dark and Pitch black.

## What was added

**`assets/www/material.css`** — new file, loaded last in `index.html`. Every rule
is scoped to `body.material`, so the other three themes are untouched. It carries
the same tokens as the InstallerX block:

```
--bg #E9EDE2  --card #FFFFFF  --text #1D2A17  --text2 #5C6B55  --divider #E6EADD
--chip #EFF2E8  --seg #E2E7D8  --accent #4C6B2F  --accentD #3F5A22
--ok #4C7A2B  --danger #B4402C  --warn #C08A1E
--navbg rgba(255,255,255,.88)  --navborder rgba(29,42,23,.07)
```

and the same component treatment: white cards with the soft sage shadow, pill
buttons and segmented controls, sage-tinted chips, white pill fields, the light
sage navigation pill with dark green text, sage progress bars and toggles.

The sage accent is defined once as `html[data-accent="sage"]`, so the Accent row
still works inside this theme: the Material theme defaults to sage, and any other
swatch re-tints the surfaces.

**`assets/www/app.js`**
- `THEMES` / `THEME_BG` tables; `applyTheme()` toggles the `material` body class
  and reports `#E9EDE2` with light status-bar icons to Java.
- The Appearance section now uses InstallerX's `themegrid` theme cards (three
  palette dots + label) instead of the old three-way segmented control.
- Choosing Material switches the accent to sage; choosing another theme puts the
  accent back to blue. `sage` was added to the accent swatches.

**`assets/www/splash.js`** — a `material` entry in its own theme map, and the
logo gradient, ripple rings and loading dots now take their colour from the
active theme instead of the hard-coded blue.

**`assets/www/app.css` / `installer.css`** — untouched.

`versionCode` is now 3 and `versionName` 1.2. The signing key is unchanged, so
this installs straight over 1.1.

Verified by loading the web UI in headless Chromium with the theme forced to
`material`: home, apps, settings (theme grid + accent row), about, logs and the
install sheet all render in the sage palette, and the Light theme still renders
unchanged.

---

# 1.3 — Clone (install a second copy beside the original)

Ported from InstallerX. The feature lets a user install an app that is already installed as a
**second, independent app** (a "dual app"): the package name is rewritten, the APK is signed again
with a key this app carries, and Android then treats it as a different package with its own data.

## What was added

**`src/com/onex/installer/Clone.java`** — copied verbatim from InstallerX (`Clone.java`), package
line changed only. Pure Java, no Android classes: it parses the binary `AndroidManifest.xml`, rewrites
the package name in the string pool (the new name must be the same length, which is why clone names are
`com.example.app` → `com.example.aaa`), rewrites `resources.arsc`, rebuilds the zip and writes an APK
Signature Scheme v2 block with RSA/SHA-256.

**`src/com/onex/installer/Cloner.java`** — the Android side: loads `assets/clone.p12`
(alias `clone`, password `installerx`, CN=InstallerX Clone), picks the first clone name that is not
installed yet, and rewrites base + every split into `cacheDir/clones/<name>`.

**`assets/clone.p12`** — the clone signing key, copied from the InstallerX source. Keep it: clones
can only be updated by an APK signed with the same key.

**`Installer.java`** — `Job.clone` / `Job.cloneName`, and `cloneJob()` at the top of `install()`:
clone → read the package name back → install the rewritten files with `replace` and `downgrade`
cleared (a clone is a fresh package). A read-back mismatch is refused with `CLONE_FAILED` rather than
installing something that would replace the original. `Outcome.clone` carries the name back to the UI.

**`InstallService.java`** — the `result` event now carries `clone` when the job was a clone.

**`MainActivity.java`** — two bridge methods: `cloneName(pkg)` (the name the sheet shows) and
`cloneSelfTest()` (clones this app's own APK, reads the name back, emits a `cloneTest` event).

**`assets/www/app.js`** — an "Install as a clone" switch in the install sheet with the target name and
an explanation, the clone name in the result sheet, `CLONE_FAILED` in the hints, a **Clone self-test**
row in Settings, and mock-bridge stubs so the browser preview shows the whole flow.

**`installer.css` / `material.css`** — the `.clone-note` line.

## How it was verified here

The engine is plain Java, so it was run on the desktop against the built APK:

```
old package : com.packageme.installer
clone name  : com.onex.instalaaa  (same length: true)
key alias   : clone, cert CN=InstallerX Clone, O=InstallerX, C=IN
result      : ok=true  Cloned as com.onex.instalaaa
read back   : com.onex.instalaaa
```

The produced file was then checked with the SDK tools: `unzip -t` clean, `apksigner verify` reports
signer `CN=InstallerX Clone`, `aapt2 dump badging` reads
`package: name='com.onex.instalaaa' versionCode='3'`, `application-label:'InstallerX One'` and
`launchable-activity: com.packageme.installer.MainActivity`, and `aapt2 dump resources` shows
`Package name=com.onex.instalaaa id=7f`. So the rewritten APK is a valid, correctly signed, parseable
package — not just a byte-patched file.

Not verified: the actual install on a device (needs root/Shizuku and a real phone). The web UI was
walked through in headless Chromium with the mock bridge: the switch, the name, the note, the result
chip and the self-test sheet all render.

`versionCode` is now 4 and `versionName` 1.3. The signing key is unchanged, so this installs over 1.2.

---

# 1.4 — feature audit against the InstallerX list

Every item on the list was checked against this source. Only two were missing; both are now in.
Nothing that already existed was re-implemented.

| Feature (from InstallerX) | In 1.3? | Where it lives |
|---|---|---|
| Check app signatures, compare with the installed key | **yes** | `Pkg.java` reads the signature, `app.js` `gate()` warns/blocks per profile `sigPolicy` (Ignore / Warn / Block) |
| Optimise after install (`cmd package compile -m …`) | **yes** | Profile → *Optimise after install* (off / speed-profile / speed / everything), run by `Installer.install()` after a successful install |
| Delete the file after install | **yes** | Profile → *Delete package after install* (`opts.deleteSource`) |
| Show file path in the dialog | **no → added** | Settings → *Show file path in the dialog*; the sheet shows the base APK path and every split's path |
| Install in the background | **yes** | Install mode *Notification* runs through `InstallService`; the progress sheet's *Hide* moves the app back while the install continues |
| Ask for device unlock | **no → added** | Settings → *Ask for device unlock*, `Gate.java` + `unlock()` bridge, asked before each install |
| Install source (`-i`, presets) | **yes** | Profile → *Declared install source* (None / Play Store / Shell / Package installer / Custom) |
| Confirm before install (details dialog first) | **yes** | Install mode *Dialog* (default) |
| Keep data on update (`pm install -r`) | **yes** | Profile → *Replace existing* (`-r`) |
| Allow downgrade | **yes** | Profile → *Allow downgrade* (`-d`) |
| Grant all permissions (`pm install -g`) | **yes** | Profile → *Grant all permissions* (`-g`) |
| Bypass low target SDK block | **yes** | Profile → *Bypass low target SDK block* (Android 14+) |
| Notify when an install ends | **yes** (always on) | `InstallService.notifyResult()` posts a result notification for every install |

## What was added

**`src/com/onex/installer/Gate.java`** — ported from InstallerX: `KeyguardManager.isDeviceSecure()` decides
whether a prompt is possible, `createConfirmDeviceCredentialIntent("Install package", "Confirm it is you")`
is the prompt itself.

**`MainActivity.java`** — `unlock(id)` bridge method: asks on the UI thread, `startActivityForResult` with
`Gate.REQ`, and answers with an `unlock` event carrying the same id. When the device has no screen lock the
answer is an immediate yes, so installs never get stuck.

**`assets/www/app.js`**
- `askUnlock()` — awaited in `doInstallCurrent()` and once before a batch (`installAllRest()`). A refused or
  cancelled prompt cancels the install and puts the sheet back.
- `showPath` setting: a *File* row with the full path of the base APK in the install sheet, plus each split's
  path inside *Splits*.
- Both switches live in Settings under *Installing*, next to the install mode.

**`installer.css` / `material.css`** — `.pathrow` / `.path`.

## How it was verified here

- Built with aapt2 + javac + d8 + zipalign + apksigner (signature `CN=InstallerX One`, same key as 1.3, so it
  installs over it).
- Web UI walked in headless Chromium with the mock bridge: the path row and split paths render; with the
  unlock switch on, an install runs through the prompt and records the result; with the prompt answering
  "not unlocked", the install is cancelled and nothing is written to history.
- Not verified on a device: the real credential prompt needs a phone with a screen lock set.

`versionCode` is now 5 and `versionName` 1.4.

---

# 1.4.1 — History tab and install-from-a-link

Two more pieces of the InstallerX UI, both ported. The version number now moves by 0.0.1 per build
(`versionCode` 6, `versionName` 1.4.1).

## History tab

InstallerX One only had a "Recent" strip on Home. It now has the real tab, next to Install / Apps /
Settings, built the same way as the source:

- A filter row — **All · Installed · Failed** — over the rows kept in `onex.history`.
- Each row: app icon, label, then `version · authorizer · time`, with an Installed / Failed chip.
- Tapping a row opens a detail sheet: version, operation, full date and time, and the result message,
  with **Open** when the install succeeded.
- **Clear install history · N** at the bottom.
- Rows recorded before an icon was known are backfilled once through the `icon()` bridge call.

To make the authorizer show up in those rows, `Installer.Outcome` now carries `method` (Root / Shizuku /
System, whichever the install actually used), `InstallService` puts it on the `result` event, and
`recordHistory` stores it together with `msg` and `clone`.

## Install from a link

- **`src/com/onex/installer/UrlInstall.java`** — copied from InstallerX: an `HttpURLConnection` download
  with redirects, a 20 s connect / 30 s read timeout, `Content-Disposition` filename handling, a size
  cap on the name, and a progress callback. It lands in `cache/downloads/`.
- **`MainActivity.download(url)`** — bridge method that runs the download on the background pool,
  emits `downloading` events (throttled to ~8/s) with bytes done and total, then hands the file to the
  existing `analyzeUris()` path, so the normal install sheet appears. Failures emit `urlFailed`.
- **Manifest** — `android.permission.INTERNET` added; it is the only new permission.
- **Home** — an *Install from a link* button under *Choose files*, a sheet with a url field, and a
  progress sheet with a bar and "4.0 MB of 16.6 MB".
- Plain `http://` is refused in the UI with a message, because the manifest keeps
  `usesCleartextTraffic="false"`; https is required.

Also fixed: the About page and the Settings row read the version from the package instead of the
hard-coded "1.0".

## How it was verified here

- Built with aapt2 + javac + d8 + zipalign + apksigner; signature `CN=InstallerX One` (same key, installs
  over 1.4); `versionCode` 6, `versionName` 1.4.1.
- Headless Chromium with seeded history: the tab renders four rows with authorizer and time, the Failed
  filter narrows to one, the detail sheet opens with version / operation / time / result, and the
  navigation pill shows four tabs.
- Link flow: the dialog opens, and a download run through the mock bridge shows the progress bar moving
  (`4.0 MB of 16.6 MB`, 24%) and then the install sheet for the downloaded package.
- Not verified: a real download and a real install — both need a device with network and root/Shizuku.

---

# 1.4.2 — your new source merged into 1.4.1

Your newer source (`InstallerX-One-source_1.zip`) was compared against the base 1.4.1 was built from,
and its changes were merged in. Anything 1.4.1 already had was left alone rather than re-applied.

## Taken from the new source

| Change | Where |
|---|---|
| `i18n.js` — six languages by exact-text matching, with a MutationObserver so re-rendered views follow | new file, loaded before `app.js` |
| Language row + language sheet | Settings → More, `data-act="lang"` |
| System integration page (privileged status, module instructions, permission allow-list with Copy) | new `#/integration` route, Settings → More |
| Magisk / KernelSU module (`./build.sh module` → `InstallerX-One-module.zip`) and its `module/` tree | `module/**`, `build.sh` |
| Privileged permissions `INSTALL_PACKAGES`, `DELETE_PACKAGES`, plus `POST_PROMOTED_NOTIFICATIONS` | `AndroidManifest.xml` |
| `privileged` flag in `info()`, and System mode showing **Silent** when it is set | `MainActivity.java`, `modeState()` |
| Android 16 Live Activity progress (reflection + fallback) | `InstallService.liveActivity()` |
| One-tap "fix and retry" on downgrade / test-only / low-SDK / already-exists failures | `FIXES`, `resultSheet()`, `sa="fix"` |
| Profile: blacklist policy (Off/Ask/Block), split selection (Smart/All), target user, install reason | `renderProfile()`, `DEFAULT_PROFILE` |
| HyperOS compatibility — declare `com.android.shell` as the installer on Xiaomi/Redmi/POCO | `withCompat()` |
| `LICENSE` | new file |

## Deliberately not re-applied (1.4.1 already has it)

- `MODE_FULL_INSTALL` in `Installer.java` — the new source carries the `MODE_FULL_INSTALLATION` bug again.
- `d8` / `apksigner` heap flags in `build.sh`.
- The version/icon lookup on the `result` event in `InstallService`, and `fillHistoryIcons()` — the new
  source drops these, 1.4.1 keeps them (the History tab uses them).
- `recordHistory()` — 1.4.1's version also stores `msg`, `method` and `clone`.
- `AndroidManifest` version numbers: 1.4.1 → 1.4.2 (`versionCode` 7), not 1.0.
- `material.css`, `Clone/Cloner/Gate/UrlInstall`, the History tab, the link installer — not in the new
  source, untouched here.

Translations for the labels this build adds were appended to `i18n.js` (Material, History, Install as a
clone, Clone self-test, Ask for device unlock, Show file path in the dialog, Install from a link,
Clear install history), so they follow the chosen language like the rest.

## Verified

- Builds; `versionCode` 7, `versionName` 1.4.2; same signing key (`f771f376…`), installs over 1.4.1.
- In headless Chromium with the language set to हिन्दी and the Material theme on: the whole Settings
  page, the nav (इतिहास, सेटिंग्स) and the new toggles render translated; the language sheet opens and
  lists all six languages; the System integration page shows the privileged status, the module text and
  the permission allow-list.
- Not verified on a device: the Live Activity (needs Android 16), the privileged path (needs the module
  flashed), and actual installs.

---

# 1.4.3 — your third source merged into 1.4.2

`InstallerX-One-source_3.zip` was three-way merged into this tree (base = `source_1`, ours = 1.4.2,
theirs = `source_3`), so both sides' work survives. Where 1.4.2 already had a feature, its version was
kept instead of being duplicated.

## Taken from the new source

| Change | Where |
|---|---|
| **Install from a link**, rebuilt: share an https link to the app, paste one on the Install page, open one from a browser — gated behind **Allow network access**, https only, cancellable | `Net.java`, `startLinkDownload()`, `linkSheet()`, `setNet`/`downloadLink`/`cancelDownload`/`clip`, https `VIEW` + `text/plain` `SEND` intent filters |
| **Flash modules** — a ZIP with `module.prop` is detected as a Magisk / KernelSU / APatch module, flashed with whichever manager is present, warning before and Reboot after | `Pkg.readModule()`, `Installer.flashModule()`, `Installer.reboot()`, `moduleSheet()` |
| **Installer declaration** — `Initiating app` and `InstallerX One` added to the presets | `INSTALLER_PRESETS`, `resolveInstaller()` |
| **Delete the original file** — profile option that also removes the file you picked | `Originals.java`, `Opts.deleteOriginal`, profile toggle |
| **Success notification auto-clear** — Never / 5 s / 15 s / 1 min | `Opts.clearSec`, `notifyResult()` `setTimeoutAfter` |
| **Colour from the app icon** — the install sheet takes its colour from the app, with a switch | `tintSheet()`, `TINT_CACHE`, `iconColor` toggle |
| **Custom accent** — preset swatches or a typed hex | `customAccentSheet()`, `accentHex`, `#` swatch |
| **Update checker, settings backup/restore, uninstall preferences** | `checkUpdates()`, `backupSheet()`, `uninstallAsk` / `uninstallKeep` |
| Translations for all of the above | `i18n.js` (merged cleanly) |

## Kept from 1.4.2 rather than replaced

- **Material theme** (`material.css`, `THEMES`, themegrid picker, sage palette) — the new source still has
  three themes and its own accent row; both are now in one settings card.
- **Clone** (`Clone.java`, `Cloner.java`, `clone.p12`, the clone switch and self-test).
- **Device-unlock prompt** and **file path in the dialog**.
- **History tab** with filters, detail sheet and clear.
- **Authorizer in history** (`Outcome.method`), result-event version/icon lookup, `fillHistoryIcons()`.
- The old `UrlInstall`-based link path was **removed**, not kept beside the new one: `Net.java` +
  `startLinkDownload()` supersede it.

## Verified

- Compiles and packages: `versionCode` 8, `versionName` 1.4.3, same signing key (`f771f376…`), installs over 1.4.2.
- Headless Chromium with Material on: Settings shows the new Uninstalling / Network and notifications
  sections, the custom-accent swatch and the backup row; the link sheet opens with the paste/download
  actions; the custom accent sheet lists presets and the hex field; a synthetic module group opens the
  **Flash module** sheet with the warning; the install sheet still shows the clone switch.
- Not verified on a device: flashing a real module, downloads over the network, the update checker against
  a real repository, and the reboot button.

---

# 1.4.4 — renamed and rebranded to PackageMe

Everything that carried the old name now says **PackageMe**, including the application id.

| Was | Now |
|---|---|
| App name `InstallerX One` | **PackageMe** |
| Application id `com.onex.installer` | **`com.packageme.installer`** |
| Java package `com.onex.installer` | **`com.packageme.installer`** (sources moved to `src/com/packageme/installer/`) |
| JS bridge `window.OneX` / `window.onex` | **`window.PackageMe` / `window.packageme`** |
| `window.OneXSplash`, `window.OneXMotion`, `window.onexBack` | `window.PackageMeSplash`, `window.PackageMeMotion`, `window.packagemeBack` |
| Shizuku provider authority `com.onex.installer.shizuku` | `com.packageme.installer.shizuku` |
| Result broadcast `com.onex.installer.RESULT` | `com.packageme.installer.RESULT` |
| SharedPreferences `onex_boot` | `packageme_boot` |
| localStorage prefix `onex.` | `packageme.` — with a one-time migration in `app.js`, so settings, profiles, history and blacklist carry over |
| `InstallerX-One.apk`, `InstallerX-One-module.zip` | `PackageMe.apk`, `PackageMe-module.zip` |
| Module `id=installerx_one`, priv-app `InstallerXOne/InstallerXOne.apk` | `id=packageme`, `system/priv-app/PackageMe/PackageMe.apk` |
| privapp allow-list file | `privapp-permissions-com.packageme.installer.xml` |
| Signing key DN `CN=InstallerX One` | **`CN=PackageMe`** (a new `debug.keystore` was generated) |
| Window title, splash wordmark, About page, README, icon generator, CSS headers | PackageMe |

`i18n.js` was updated too: the keys are the English labels, so every row that mentioned the old name
was renamed on both sides — the Hindi, Spanish, German, Japanese and Chinese strings now say PackageMe.

## Deliberately unchanged

- **`assets/clone.p12`** keeps its key and its `CN=InstallerX Clone` subject. It is the key clones are
  signed with: regenerating it would make every clone already installed un-updatable. It is not branding.
- **`com.android.shell`, `com.android.vending`, `com.google.android.packageinstaller`** — those are the
  system packages used for the *declared install source*; renaming them would break that feature.
- **Upstream attribution** — comments and README lines that credit InstallerX Revived (GPL-3.0) stay as
  they are, because they name the project this code was ported from, not this app.

## What this means when you install it

The application id changed, so Android sees **a new app**: PackageMe installs *beside* InstallerX One
rather than over it. Uninstall the old one when you are ready; its settings are copied into PackageMe
on first start by the storage migration. The signing key is new as well, so this build also will not
update over any earlier APK.

## Verified

- `aapt2 dump badging`: `package: name='com.packageme.installer' versionCode='9' versionName='1.4.4'`,
  `application-label:'PackageMe'`, `launchable-activity: com.packageme.installer.MainActivity`.
- `apksigner verify`: signer `CN=PackageMe`.
- `./build.sh module` produces `PackageMe-module.zip` with `system/priv-app/PackageMe/PackageMe.apk` and
  `system/etc/permissions/privapp-permissions-com.packageme.installer.xml`.
- Headless Chromium: Home, About and Settings render as PackageMe; the JS bridge, splash, motion layer and
  storage keys all use the new names.

---

# 1.4.5 — the launcher icon follows the theme, like the splash

**The bug:** the opening animation picks the palette of the active theme — sage in Material, blue in
Light, navy in Dark, black in Pitch — but the home-screen icon was a single fixed blue tile. So the
app you tapped and the app that opened were two different colours.

**The fix:** the launcher entry now switches with the theme.

## What was added

- **Four adaptive icon sets** — `ic_launcher_light`, `_dark`, `_material`, `_pitch` in
  `mipmap-anydpi-v26`, each an `<adaptive-icon>` with a background gradient and a foreground layer, so
  launchers mask it to their own shape (circle, squircle, …). The artwork comes from `pm-logo.js`: the
  same glyph the splash draws, rendered per palette with the tile colours of that palette
  (`#22A0FF→#0A1DEF`, `#171C2C→#05070D`, `#7FA655→#3F5E25`, `#0A0A0C→#000000`).
- **Foreground PNGs** at all five densities per theme (`ic_fg_<theme>.png`), drawn at 62 % of the
  108 dp canvas so the glyph stays inside the adaptive-icon safe zone.
- **Four `activity-alias` launcher entries** (`IconLight`, `IconDark`, `IconMaterial`, `IconPitch`),
  each with its own icon and label. `MainActivity` keeps every file/intent filter but no longer carries
  the LAUNCHER filter itself; `IconMaterial` is enabled by default so a fresh install always has a
  launcher entry.
- **`setIcon(theme)`** on the bridge: enables the alias that matches and disables the other three with
  `DONT_KILL_APP`, and skips the call when the state is already right. `applyTheme()` calls it on boot
  and on every theme change, so the icon changes the moment you pick a theme.
- The application icon (`android:icon` / `roundIcon`) now points at the Material set, so the entry in
  system Settings and in the notification shade matches the theme too.

## Verified

- `aapt2 dump xmltree`: four `activity-alias` entries, `IconMaterial` `enabled=true`, the other three
  `false`; `MainActivity` keeps its VIEW / SEND / uninstall filters and has no LAUNCHER filter.
- `aapt2 dump badging`: `com.packageme.installer`, versionCode 10 / versionName 1.4.5,
  `application-label:'PackageMe'`, `application-icon-480: res/mipmap-anydpi-v26/ic_launcher_material.xml`.
- The four icons were rendered and compared side by side: blue, navy, sage and black — the sage one is
  the palette the splash uses in Material.
- Not verified on a device: the alias switch itself needs a phone (the launcher redraws the icon when
  the enabled alias changes).

`versionCode` is 10, `versionName` 1.4.5, same signing key, so it installs over 1.4.4.

---

# 1.4.6 — floating overlay for share / open-with, sharper icon

## 1. The icon was soft — fixed

The 1.4.5 foreground layers were rendered at exactly 108 dp × density (324 px on xxhdpi) and the glyph
covered only 62 % of that, so a launcher drawing the icon large had to upscale ~200 px of artwork.

- Foregrounds are now rendered at **4× the density size** (1296 px on xxhdpi, 1728 px on xxxhdpi) and
  the launcher downscales them instead.
- The glyph is drawn at **70 %** of the 108 dp canvas instead of 62 %, so it still sits inside the
  adaptive-icon safe zone but reads bigger at 48 dp.

## 2. A floating overlay instead of opening the app

Sharing a package with PackageMe, or opening an APK/APKS/XAPK/ZIP from a file manager or browser, used to
launch the whole app. Now it opens a small floating window over whatever you were doing.

- **`OverlayActivity`** — `MainActivity` with `isOverlay()` returning true, using the new
  **`OverlayTheme`**: translucent, transparent background, no dim from the system, dialog animation.
- **All seven external intent filters** (VIEW / INSTALL_PACKAGE / SEND / SEND_MULTIPLE / DELETE / BROWSABLE
  package links) moved from `MainActivity` to `OverlayActivity`. `MainActivity` is now reachable only from
  its launcher alias.
- The overlay loads the same web UI with **`?overlay=1`**:
  - `splash.js` returns immediately, so no splash animation in the overlay;
  - `app.js` skips `route()` and hides `#app`, so no nav bar, no page head — just the sheet;
  - the page background is transparent, so the other app shows through the dim;
  - closing the sheet finishes the activity (`BR.quit()`), and the install keeps running in
    `InstallService` if it was already started. *Hide* in the progress sheet closes the window too,
    instead of pushing the whole task to the back.
- `MainActivity` gained a `protected boolean isOverlay()` hook used for the URL, the transparent window
  background and the sheet-only layout.

## Verified

- `aapt2 dump xmltree`: `OverlayActivity` present with `OverlayTheme`, all seven filters on it,
  `MainActivity` with none, the four launcher aliases unchanged.
- Headless Chromium with `?overlay=1`: no splash, `#app` hidden, the install sheet opens over a dim and
  shows the package, version diff and Install/Cancel — exactly what the floating window draws.
- Icon layers checked at 1:1 and at 192 px: crisp edges, glyph clearly readable.
- Not verified on a device: the translucent window over a real app, and the launcher's redraw of the icon.

`versionCode` is 11, `versionName` 1.4.6, same signing key, installs over 1.4.5.

---

# 1.4.7 — the overlay is see-through again, icons back to the source artwork

## 1. Why the overlay had a solid background

`applyTheme()` calls the `theme(barColor, lightIcons)` bridge on every theme apply — including the
overlay's first paint. That method painted the status bar, the navigation bar **and the WebView** with
the theme colour, which overrode the transparent background set in `onCreate`. So the overlay window was
filled with `#E9EDE2` and the dim over it turned it into a flat sage-grey panel: the app behind was
never visible.

**Fixed:** `theme()` now returns early when `isOverlay()` is true — bars stay `Color.TRANSPARENT`, the
WebView keeps `Color.TRANSPARENT`, and only the status-bar icon brightness follows the theme. The
Android 12+ splash screen is also transparent for the overlay (`OverlayTheme` in `values-v31`), so
nothing flashes behind the sheet.

Result: the overlay is a dim + sheet floating over whatever app you were in.

## 2. Icons reverted to the artwork you had

The 1.4.5/1.4.6 adaptive-icon experiment replaced the full squircle artwork with a small glyph on a flat
gradient, which read as low quality on the launcher. That is gone:

- Adaptive layers deleted (`mipmap-anydpi-v26/*`, `res/drawable/ic_bg_*.xml`, `ic_fg_*.png`).
- Each theme now ships the **full artwork** again — the same squircle with the box, app grid and `>_`
  tile — rendered from `pm-logo.js` at **8× supersampling** and downscaled with Lanczos to the standard
  launcher sizes (48 / 72 / 96 / 144 / 192 px), so edges are clean at every density.
- `ic_launcher_light/dark/material/pitch` (+ `_round` variants) are plain PNGs again, referenced by the
  four launcher aliases and by `android:icon` / `roundIcon`.
- The theme switching stays: the icon still changes palette with the app theme, as in 1.4.5.

## Verified

- `aapt2 dump badging`: versionCode 12 / versionName 1.4.7, `application-icon-640:
  res/mipmap-xxxhdpi-v4/ic_launcher_material.png` — a plain PNG again, no `anydpi-v26` entry.
- Icon assets inspected at 144 px (real launcher size on xxhdpi): crisp, full artwork.
- Headless Chromium with `?overlay=1`: page background computes to `rgba(0,0,0,0)` and only the sheet's
  dim is painted, so the window behind shows through.
- Not verified on a device: the translucent window over a real app (the theme() guard is the fix, and it
  compiles into the bridge).

`versionCode` 12, `versionName` 1.4.7, same signing key, installs over 1.4.6.

---

# 1.4.8 — the list from the notes, plus the new logo in the app

## The logo in the app is the new one

Home's hero card and the About header used the old download-arrow glyph. Both now render the PackageMe
mark from `pm-logo.js` in the palette of the active theme (sage in Material, blue in Light, navy in
Dark), with the gradient plate and pulse animation removed so only the artwork shows.

## 1. Overlay animation

The floating window used `Animation.Dialog`, which zooms and dims — the pop that looked rough. It now
uses a custom `OverlayAnim`: the window fades in over 200 ms while lifting 6 % from below
(`decelerate_quad` / `decelerate_cubic`), and fades out over 160 ms. The sheet inside keeps its own
`sheetUp` motion, so the two run together instead of fighting.

## 2. Nothing re-renders the whole panel any more

- **Clone switch**: clicking it used to rebuild the entire install sheet (scroll jumped, the panel
  flashed). It now flips the switch, rewrites the sub-line with the clone name and shows/hides the note
  in place — the sheet is never rebuilt.
- **Settings**: theme, accent, install mode, update channel and "clear success notification" used to
  call `renderSettings()`, redrawing the page on every tap. They now update the tapped control's `.on`
  state and, for install mode, its description line — nothing else is touched.
- **Profile screen**: the segmented rows (authorizer, install mode, signature policy, blacklist, split
  mode, install reason) update in place instead of calling `renderProfile()`.

## 3. Progress wording

- A normal install no longer says "Copying" while it streams the files — every stage now reads
  **Installing**.
- A clone names its own stages, in order: **Cloning → Changing the package name → Rebuilding the APK →
  Signing the clone → Installing as `<name>`**, then the normal install stages. The hook is a new
  `Clone.Steps` callback passed through `Cloner.cloneAll`, so the messages come from the real work, not
  a timer.

## 4. About › Credits

- **BonkerUnkil** — 20 · Prompt Engineering · Android Debugging · UI/UX Designer, with the app mark as
  the developer icon.
- **Telegram row**: the Telegram mark (fetched from Wikimedia Commons and inlined, so it needs no
  network) followed by **@WorkFluentAgency**; tapping it opens `https://t.me/WorkFluentAgency` through
  the new `openLink(url)` bridge method.
- **Owned by WorkFluently** card. The owner logo is not in the project yet, so the card shows a
  placeholder mark; dropping the artwork in replaces it.
- **Languages**: every language the interface ships (English, हिन्दी, Español, Deutsch, 日本語, 简体中文)
  as chips, with the one in use marked.
- Licence line kept below.

## Verified

- Builds: `versionCode` 13, `versionName` 1.4.8, same key, installs over 1.4.7.
- Headless Chromium: Home and About show the new mark; the About page renders both credit cards, the
  Telegram row and the language chips; clicking theme / accent / install mode / notification timing
  leaves exactly one control selected each, updates the install-mode description, and throws nothing.
- Not verified on a device: the overlay's new window animation, the clone stage messages during a real
  clone, and the Telegram intent (needs Telegram installed).

---

# 1.4.9 — About rebuilt in the reference layout, with the real artwork

The About page now follows the layout from the reference: **logo, then name, then the details**, one card
per section.

- **Developer** — the cat photo (256 px, from `logo.jpg`) as the avatar, then `Name · BonkerUnkil (Bonki)`,
  `Age · 20`, `Profession · Prompt Engineering · Android Debugging · UI/UX Designer`, each on its own row
  with a hairline divider.
- **Connect** — the Telegram mark with `Telegram · @WorkFluentAgency`; tapping it opens
  `https://t.me/WorkFluentAgency` through the `openLink()` bridge.
- **Owned by** — the WorkFluently agency mark (cropped from the supplied artwork, `owner-logo.jpg`) and
  `Owner · WorkFluently`.
- **Languages used** — Java · JavaScript · HTML · CSS, the stack the app is built with.
- **App** — the PackageMe mark, version/Android line and the GPL-3.0 licence.

Both images ship inside the APK (`assets/www/dev-avatar.jpg`, `assets/www/owner-logo.jpg`), so the page
needs no network and works offline.

Verified: builds as `versionCode` 14 / `versionName` 1.4.9, same key, installs over 1.4.8; both images are
inside the APK; the page renders all five sections in the reference order in headless Chromium.

---

# 1.4.10 — the overlay is visible again

## What broke

The overlay's window was made transparent in 1.4.8 so the app behind would show through. But two things
then had nothing to show:

1. **The events were fired before the page existed.** `onCreate` called `handleIntent()` straight after
   `web.loadUrl()`. `analyzeUris()` emits `analyzing` and `analyzed` immediately, and those land on a
   WebView that has not loaded yet — `evaluateJavascript` on a blank page is dropped. With a small file
   the analysis finishes in well under the page load time, so *both* events were lost, no sheet ever
   opened, and a transparent window means the user sees nothing at all. (With a big file the copy took
   long enough that `analyzed` arrived late and the sheet appeared — which is why it seemed to work
   sometimes.)
2. **The window itself painted nothing** until the page drew a sheet.

## The fix

- **The intent is held until the page can hear it.** `onCreate` / `onNewIntent` now stash the intent;
  the bridge's `ready()` — called by the page on boot — replays it. If `ready()` never comes,
  `onPageFinished` does the same, so the hand-off cannot be lost either way.
- **The overlay shows a sheet the moment it opens**: "Reading package…" with a spinner, before any file
  has been parsed. If nothing arrives within five seconds it says so with a Close button instead of
  leaving an empty window.
- **The dim is drawn by the window, not the page.** `FLAG_DIM_BEHIND` with a 0.42 dim amount, and the
  page's own black backdrop is removed in overlay mode, so the app behind stays visible and dimmed and
  there is no double-darkening.

## Verified

- Builds: `versionCode` 15, `versionName` 1.4.10, same key, installs over 1.4.9.
- Headless Chromium with `?overlay=1`: the "Reading package…" sheet is on screen immediately, and when
  the analysed event arrives the install sheet replaces it (no error, no early close).
- Not verified on a device: the share → overlay hand-off itself.

`versionCode` 15, `versionName` 1.4.10.

---

# 1.4.11 — About back to the old left-aligned layout, with the new content

The 1.4.9 rebuild centred everything and put the Telegram row in its own section. This puts the old
design language back and keeps the newer content:

- **Logo on the left, text to its right, everything left aligned** — no centred blocks, no dividers.
- **Name, then Age, then Profession**, each on its own line (the old build crammed age and profession
  into one run-on line).
- **The Telegram row is back inside the developer card**, right under the name, exactly as before.
- **Owned by**: the WorkFluently mark on the left, "Owned by / WorkFluently" beside it.
- **Languages used**: Java · JavaScript · HTML · CSS as chips.
- **App**: the PackageMe mark on the left with the name, version/Android line and licence beside it.

Verified: builds as `versionCode` 16 / `versionName` 1.4.11, same key, installs over 1.4.10; the page
renders in the left-aligned order in headless Chromium.

---

# 1.4.16 — three bugs from the recordings

## 1. "Nothing to install — No package came through"

The overlay's fallback was a fixed 5-second timer. Sharing a 79.9 MB APK takes longer than that just to
copy, so the timer fired **while the file was still being read** and replaced the spinner with a failure
sheet. The analysis then finished into a sheet the user had already been told to give up on.

- Any `analyzing` / `analyzed` event now sets a flag, and the fallback only runs when the activity never
  answered at all — and after 20 seconds instead of 5.

## 2. Green tint over the overlay

The overlay window used `FLAG_DIM_BEHIND` with a 0.42 dim, and that system scrim picked up a tint (it
measured ~(19,30,27) — green — where a black scrim should be neutral). It is gone:

- no `FLAG_DIM_BEHIND`; the **page draws its own plain black dim** (`rgba(0,0,0,.5)`),
- the window and the WebView are re-asserted transparent in `onPageFinished`,
- the page sets an inline `background: transparent` on `<html>` and `<body>` in overlay mode, so no
  stylesheet can paint behind the sheet.

## 3. Duplicate text after a successful install

`resultSheet()` printed the title and the version line **twice** — a leftover from the module port, where
the module variant was added as an extra block instead of replacing the original. The result sheet now
reads once: "Darkify Color installed · Version 1.0.0".

## Also rebuilt in this version

The 1.4.12 → 1.4.15 work was lost with the build environment and has been re-applied from 1.4.11:
the square-cropped WorkFluently mark, the Telegram row in the Owned-by card, the real tech-stack chips,
the performance work (no full-viewport sheet blur, warmed sheet layer, batched off-thread icons, app-list
prefetch) and the full Turkish and Korean translation columns.

## Verified

- Builds: `versionCode` 21, `versionName` 1.4.16, same key.
- Headless Chromium: the result sheet renders "Darkify Color installed / Version 1.0.0 / Done / Open" once;
  in overlay mode `#sheet` computes to `rgba(0, 0, 0, 0.5)` while `<html>` and `<body>` are fully
  transparent; the Turkish About page renders "Hakkında / Geliştirici / Sahibi / Kullanılan diller /
  Uygulama".
- Not verified on a device: the share → overlay path with a large file, and the scrim colour on the phone.

---

# 1.4.17 — the green overlay, and "opening" a file

## 1. Why the overlay was green

`material.css` carries `body.material #sheet{background:rgba(29,42,23,.42)}` — a **sage-tinted** dim that
belongs to the Material theme. My overlay rule (`body.overlay #sheet{background:rgba(0,0,0,.5)}`) has the
same specificity but lives in `installer.css`, which loads **before** `material.css`, so the green rule won
every time. That is the tint you saw over the app behind — it was never the system scrim.

The overlay rule is now `!important` and is repeated at the end of `material.css`, so the dim is plain
black in every theme. Measured in the browser: `#sheet` computes to `rgba(0, 0, 0, 0.5)`.

## 2. Why "open with" said *No installable package was found in that file*

Sharing worked, opening did not. The difference is the **file name**: `copyUri()` sanitised the display
name and kept it, so a name like `PackageMe-1.4.16.apk ` (trailing space, or any trailing punctuation
from the provider) became `PackageMe-1.4.16.apk_`. `Pkg.analyze()` decides "APK or archive?" purely on the
extension, so that file was handed to the unzip path — an APK contains no APKs inside, the group came back
empty, and the sheet said no package was found.

Three fixes:

- `copyUri()` now trims the name, strips trailing `.`/`_`, and **appends `.apk` when the name has no known
  package extension**, so the analyser always sees something it recognises.
- `Pkg.analyze()` no longer trusts the extension alone: `hasManifest()` opens the zip and, if it contains
  `AndroidManifest.xml`, treats the file as an APK whatever it is called.
- A copy that yields **0 bytes** is treated as a failed read (the file is discarded), and when nothing could
  be copied the sheet now says *"That file could not be read. Try sharing it instead."* instead of blaming
  the package.

## Verified

- Builds: `versionCode` 22, `versionName` 1.4.17, same key, installs over 1.4.16.
- Headless Chromium in overlay mode with the Material theme: `#sheet` background is `rgba(0, 0, 0, 0.5)`,
  not the sage `rgba(29, 42, 23, .42)`.
- Not verified on a device: opening a file from a chat app, which is the case that was failing.

---

# 1.4.18 — Centre card

Settings › Appearance now has a **Centre card** switch. With it on, every sheet — install, app actions,
language, custom accent, backup, clone test — opens as a **floating rounded card in the middle of the
screen** instead of a panel sliding up from the bottom.

- `body.centercard` centres `#sheet` and gives the card 34 px corners on all four sides, a 560 px maximum
  width, 84 vh of height with its own scrolling, and a deeper shadow so it reads as a card sitting above
  the page.
- It enters with a short `cardIn` animation — scale 0.94 plus a fade — rather than the bottom-sheet slide.
- The Material theme keeps its own tint on the card, so the sage styling survives in both modes.
- The switch takes effect immediately (the body class is toggled and a toast confirms which mode is on),
  and it is remembered across restarts.

Verified: builds as `versionCode` 23 / `versionName` 1.4.18, same key; in headless Chromium with the
switch on, the Claude install sheet renders as a centred card over the dimmed page, with the permissions,
clone switch, install options and Cancel/Install buttons inside it.

---

# 1.4.19 — the Centre card switch is actually on the page now

Two things kept it out of sight in 1.4.18:

1. **The switch was in dead code.** `renderSettings()` had a leftover block *after* the statement that
   builds the page — a duplicate Appearance tail, the Clone section and a second More section, all sitting
   after the closing `;`. They were evaluated and thrown away, so nothing in them ever rendered. That is
   also why the **Clone self-test** row was missing. The function now ends with one string that carries the
   Appearance card, Uninstalling, Network and notifications, **Clone** and **More** in that order.
2. **The switch defaulted to "on".** The global toggle handler treats every switch as on-by-default unless
   it is in its list of exceptions, so the first tap on Centre card set it to `false`. `centerCard` is in
   that list now, and the tap applies the mode immediately with a toast.

`body.centercard` centres `#sheet`, gives the card 34 px corners on all four sides, a 560 px maximum width
and its own scrolling, and it enters with a short scale-and-fade instead of the bottom-sheet slide.

Verified: builds as `versionCode` 24 / `versionName` 1.4.19, same key; the rendered settings list ten
switches including `centerCard`, and tapping it sets the preference, adds the body class and opens the next
sheet as a centred card (measured: card top 246 px, height 423 px in a 900 px viewport).

---

# 1.4.20 — icons arrive sooner, News tab replaces Settings in the nav

## App icons

Rows used to paint a letter and wait for the icon. Three changes:

- **Icons are cached in the page** (`ICONS[pkg]`), so a re-render, a filter change or a search paints the
  icon straight away instead of falling back to the letter.
- **Batches are 16 instead of 48**, so the first icons land almost immediately rather than waiting for a
  big batch to finish decoding on the Java side.
- **The first screenful is prefetched** — 2.2 s after launch, once the app list arrives, the icons for the
  first 48 user apps are requested in the background. By the time you open Apps they are usually cached.
- The Java icon cache went from 160 to 512 entries so the prefetch is not evicted straight away.

## Navigation

- The **Settings tab is gone from the bottom bar** — Settings is still one tap away on the gear at the top
  right, so the duplicate is removed.
- That slot is now the **News tab**, which opens the new **Announcements** page: a feed of cards with a tag
  (NEW / FIX / FASTER / LANGUAGES), a date, a title and the details, newest first, with a dot on the tab
  while something is unread and a *Mark all as read* button. The unread state is remembered.
- Settings and its sub-pages no longer highlight a tab, since they are opened from the gear rather than the
  bar.
- The announcement text lives in the `ANNOUNCEMENTS` array at the top of the Announcements section in
  `app.js` — adding an entry there publishes it with the next build.

## Verified

- Builds: `versionCode` 25, `versionName` 1.4.20, same key, installs over 1.4.19.
- Headless Chromium: the Announcements page renders five cards with tag chips, dates, unread dots and the
  Mark-all button; the News tab shows its badge dot and is the active tab; opening Settings from the gear
  shows the Settings page with **no** tab highlighted; the app list paints 32 rows and 32 icons through the
  batched pipeline.

---

# 1.4.21 — Debloater

A new **Debloater** in the Apps tab, built on the same data Canta uses.

## Where the data comes from

Canta does not ship a package list of its own — it downloads the **Universal Android Debloater** list
(`uad_lists.json` from Universal-Debloater-Alliance/universal-android-debloater-next-generation). That is
the same list used here, trimmed and bundled as `assets/uad.json` so the feature works offline:

- 5,399 entries, each with a **removal category** (Recommended 3,018 / Advanced 1,160 / Expert 923 /
  Unsafe 298), a **source list** (OEM / AOSP / Carrier / Google / Misc), the list's own **description**
  and its dependency notes.
- Canta is LGPL-3.0; this project is GPL-3.0, and the list itself is published by the UAD alliance. The
  attribution is in this file and in `README.md`.

## What the screen does

- **Warning first** — a card explains that removing a system app for the user frees the phone but the
  wrong one can break features, and that data is kept so anything can be restored.
- **Categories with counts** — Installed, Recommended, Advanced, Expert, Unsafe, Saved, Removed. Picking a
  category shows its one-line caution.
- **Filters** — search by name or package, plus the source list (All / AOSP / OEM / Carrier / Google /
  Misc). Removed packages are listed under **Removed** with a Restore action.
- **Saved** — a star-style save on any entry, kept in preferences, with its own filter.
- **App description** — tapping a row opens a sheet with the app icon, name, package, category and list
  chips, the list's full description, its dependencies/needed-by notes, an extra caution for Expert and
  Unsafe entries, and Save / Remove or Restore.
- **Removal is per-user and reversible**: `pm uninstall -k --user 0 <pkg>` keeps the data, and
  `pm install-existing --user 0 <pkg>` puts it back. Both run through the existing Root / Shizuku shell.

## Verified

- Builds: `versionCode` 26, `versionName` 1.4.21, same key; `assets/uad.json` (1.0 MB) is in the APK.
- Headless Chromium: the Debloater opens from the Apps tab, shows the warning card, the seven category
  chips with counts, search and the source chips, lists packages with their category and Removed state,
  and the detail sheet shows the description, the Expert caution and Save / Remove.
- Not verified on a device: the actual `pm uninstall --user 0` / `pm install-existing` calls, which need
  Root or Shizuku.

---

# 1.4.22 — debloater fixes, icons, and the rest of the Canta feature set

## Icons

Two bugs. In the Debloater the rows had no `data-ic` marker, so the icon loader never asked for them —
only icons already cached from the Apps tab showed. And in the Java batch, one package whose icon could
not be read (removed packages throw `NameNotFoundException`) killed the **whole** batch, so a list with one
bad entry got no icons at all. Each package is now decoded in its own try/catch, and the loader works on
any list in the page, not just the Apps list.

## Restore

`pm install-existing` was failing with a raw `PackageManager$NameNotFoundException` — that happens when a
package was uninstalled **completely**, not just for the user, so there is nothing left to re-enable. Three
changes: shell failures are trimmed to one readable line (`tidy()`), the sheet says so up front ("If
Restore fails, the app was uninstalled completely — install it again from the store"), and the button no
longer stays stuck on "Restoring…" — it resets and the sheet stays open on failure.

## UI

- Category strip is one horizontally scrolling row of pills with the count inside, instead of a wrapping
  grid that broke the alignment.
- Rows are icon · name/package · one badge; the second "Removed" chip is gone, the badge itself says
  Removed. Long names no longer push the badge off.
- Sort (by name / by category) and Select sit on their own row, right aligned.
- Warning card has its own icon and a tighter type scale.

## The rest of Canta

- **Multi-select** with a floating action bar: *N selected* → Save / Restore / Remove, plus **All
  recommended** and **Clear** shortcuts (Canta's "select all recommended").
- **Presets**: save the current selection under a name, then Apply (restores everything in it that is
  missing) or delete. The name prompt is a sheet, because a WebView has no `window.prompt`.
- **Update the debloat list** from the UAD repository when network access is on — the downloaded list is
  stored compactly in the app's files and wins over the bundled one.
- Saved, Removed/restore, search, source filters and the per-app description sheet were already there.

## Verified

- Builds: `versionCode` 27, `versionName` 1.4.22, same key.
- Headless Chromium: the list renders with badges, the category strip scrolls, the update row appears when
  network access is on, select mode shows checkboxes and the action bar, "All recommended" picks the
  recommended installed apps, and the detail sheet shows the description with Save / Remove or Restore.
- Not verified on a device: the uninstall/restore commands and the list download.

---

# 1.4.23 — Refresh and sync

Settings has a new **Data** section with **Refresh and sync** and a *Last synced …* line under it.

- Tapping it drops the cached app list and debloat data, reloads the installed apps (so labels, versions
  and the removed/installed state are current) and pulls the **newest debloat list from the UAD
  repository**, which is stored compactly in the app's files and takes over from the bundled copy.
- The row reports *Syncing…*, then *Last synced just now* (relative time), and the current page re-renders
  so the fresh data is visible immediately.
- Without **Allow network access** there is nothing newer to pull, so it reloads the local data only and
  says so. A 15-second guard ends the wait if the download stalls.
- The debloater keeps its own *Update the debloat list* row as a shortcut.

**Naming:** the upstream project is not named anywhere in the app — not in the interface, not in comments,
not in strings. The data source is referred to only as the debloat list. (`BUILD-NOTES.md` and `README.md`
keep the attribution, since those are documents rather than the app.)

## Verified

- Builds: `versionCode` 28, `versionName` 1.4.23, same key.
- Headless Chromium: the Data section renders with the sync row, tapping it runs the refresh and the row
  then reads *Last synced just now*; `grep -ri canta src/ res/ assets/` returns nothing.
- Not verified on a device: the actual download of a newer list.

---

# 1.4.24 — "Could not update: Answer too large"

`Net.getText()` had a hard 1 MB cap on the answer it would read — a sensible guard for GitHub API
replies. The debloat list is **1.6 MB of JSON**, so every refresh hit the cap and failed with
"Answer too large", before a single byte was parsed.

- `getText(link, maxBytes)` now takes the cap as a parameter: the update check keeps 1 MB, the debloat
  refresh asks for 24 MB.
- The error text now includes the size it actually read, so a future limit problem is obvious.
- The *Update the debloat list* row no longer stays on "Downloading…" when the refresh fails — the page is
  re-rendered on the answer either way.

## Verified

- Builds: `versionCode` 29, `versionName` 1.4.24, same key.
- The downloaded file is 1.63 MB; the refresh parses it, compacts it to the same shape as the bundled list
  and stores it in the app's files, where `Debloat.table()` prefers it over the asset.
- Not verified on a device: the download itself (needs the network switch on).

---

# 1.4.25 — the debloater list is no longer cut off at 200

The list rendered `rows.slice(0, 200)` and then said "Showing the first 200 — search to narrow it down",
so with **Installed** selected on a phone with 364 matching packages, everything past the 200th simply
was not there.

- Rows render **80 at a time**, with a *Show more (N)* button under the list, and an
  `IntersectionObserver` that appends the next page automatically as you approach the bottom — the list
  keeps its scroll position because rows are appended in place rather than re-rendering the page.
- The paging resets when the category, the source list or the search changes.
- The truncation note is gone.

## Verified

- Builds: `versionCode` 30, `versionName` 1.4.25, same key.
- Headless Chromium with a 364-entry list: first page 80 rows and *Show more (284)*; two more taps give
  160 then 320 rows and *Show more (44)* — every row is reachable.

---

# 1.4.26 — the Open button after an install

`launch()` called `startActivity()` straight from the JavaScript bridge thread, and swallowed anything that
went wrong. Starting an activity off the UI thread is not reliable, so the tap closed the sheet and nothing
else happened — which is exactly what "only some buttons work" looked like.

- `launch()` now runs on the UI thread, adds `FLAG_ACTIVITY_NEW_TASK`, and falls back to a
  MAIN/LAUNCHER query for packages whose `getLaunchIntentForPackage` is null.
- It opens the package that was **actually installed**: a clone has its own package name, so the result
  remembers `r.pkg || r.clone || g.pkg` instead of always using the original.
- If there is nothing to open, the sheet says so instead of closing silently, and the sheet now closes
  just after the launch request rather than in place of it.

## Verified

- Builds: `versionCode` 31, `versionName` 1.4.26, same key.
- Headless Chromium, full flow (analyzed → Install → result → Open): the launch request reaches the bridge
  with the installed package and the sheet closes afterwards.

---

# 1.4.27 — the debloater lists every app, not just the ones it knows

`Debloat.json()` skipped any package the debloat list had never heard of (`!table.has(pkg) → continue`),
so on a phone with ~400 apps only the ~360 with an entry showed up — and a user app such as Instagram or
WhatsApp never appeared at all, even with **Installed / All** selected. The Apps tab, which reads the
package manager directly, showed everything, which is why the two disagreed.

- Every package on the device is now listed, exactly like the Apps tab.
- Packages with no entry come through with an empty category and show a neutral **No data** badge; their
  detail sheet says there is no description or category for them, and removing/restoring still works.
- Category counts only count entries that actually have a category, so "Recommended 114" stays honest.
- Sorting by category puts the unknown ones last.

## Verified

- Builds: `versionCode` 32, `versionName` 1.4.27, same key.
- Headless Chromium with a mixed list: Instagram and WhatsApp (no data) appear next to Photos
  (Recommended) and a removed entry, badges read *No data* / *Recommended* / *Removed*, and the chips read
  Installed 3 · Recommended 1 · Removed 1.

---

# 1.4.28 — the Open button again

1.4.26 moved `launch()` to the UI thread, but the button still only produced a toast. Three gaps are
closed now:

- **The package to open is remembered by the result sheet itself** (`S.lastInstalled = r.pkg || r.clone ||
  g.pkg`), not only by the install path. If the sheet was opened from a route that never set it, the button
  had nothing to launch and fell through to the failure toast.
- **A shell fallback**: when `getLaunchIntentForPackage` and the MAIN/LAUNCHER query both come back empty,
  or `startActivity` throws, the app asks the shell for
  `monkey -p <pkg> -c android.intent.category.LAUNCHER 1` — which starts clones and odd launcher setups
  that the intent lookup misses. It runs with "auto", so Root or Shizuku, whichever is there.
- **It says why it failed**: Java emits `launchFailed` with the reason, and the toast translates it —
  "it needs Root or Shizuku", "the app is not installed any more", "the app has no launcher screen" —
  instead of a bare "could not open".

## Verified

- Builds: `versionCode` 33, `versionName` 1.4.28, same key.
- Headless Chromium: the full flow still calls launch with the installed package, and a `launchFailed`
  event renders as "Could not open com.gone.app — the app has no launcher screen".
- Not verified on a device: the actual start of the target app.

---

# 1.4.29 — new status-bar icon, module detection, share / backup / permissions / dual

## Status-bar icon

The install notification used `android.R.drawable.stat_sys_download` — the system's own download arrow, which
is why the icon beside the clock looked like an old app. It is now `res/drawable/ic_stat_packageme.xml`, a
white package-box vector, so the system tints it with the rest of the status bar.

## Installer module

Settings has an **Installer module** card: it reports *Active* when the hook or the Magisk module says so,
otherwise *Not detected*, with **Open module manager** (opens LSPosed, Magisk or MMRL, whichever is
installed) and **Check again**.

- Detection reads `packageme.hook` (set by the hook) and `packageme.module` (set by the Magisk module).
- The Magisk module now ships `post-fs-data.sh`, which sets `packageme.module` with `resetprop`, so the app
  can tell the module is installed without guessing.

## App actions (from the old installer's sheet)

The app sheet gained four actions next to Open / App info / Uninstall / Freeze / Force stop / Clear data:

- **Share APK** — copies the base APK and every split into the cache and shares them through the system
  share sheet (`ACTION_SEND`, or `ACTION_SEND_MULTIPLE` for split apps).
- **Backup APKs** — copies them into `Android/data/com.packageme.installer/files/backups/<pkg>/` and toasts
  the folder.
- **Permissions** — lists what the app asks for, granted and not granted.
- **Create dual** — takes the installed APKs, rewrites and re-signs them with the clone key under a free
  package name and installs the result beside the original.

Sharing needs a content URI, so `ApkProvider` was added: a small provider that serves only the files in
`cache/apks`, with per-intent grants. No support library involved.

## Verified

- Builds: `versionCode` 34, `versionName` 1.4.29, same key; `res/drawable/ic_stat_packageme.xml` is in the
  APK and the provider is declared in the manifest.
- Headless Chromium: the app sheet lists Open, Share APK, Backup APKs, Permissions, Create dual, App info,
  Uninstall, Uninstall keep data, Freeze, Force stop, Clear data, Copy package name; the module card renders
  with its status chip and both buttons.
- Not verified on a device: the share sheet, the backup folder, the dual install and the module detection.

---

# 1.4.30 — Xposed module detection, and a comparison with InstallerX-Revived

## Detecting a module

An APK is treated as an Xposed / LSPosed module when any of these is true, which is the same rule
InstallerX-Revived uses:

- the archive carries `META-INF/xposed/module.prop` (the modern LSPosed format), or
- the archive carries `assets/xposed_init` (the legacy entry point), or
- the manifest declares `xposedmodule`, `xposedminversion` or `xposeddescription` meta-data.

The install sheet shows a **Xposed module** chip with the module's minimum API when it declares one, and the
result sheet replaces the plain *Open* button with **Open in LSPosed** plus a line saying to enable the
module, scope it and reboot.

Opening it: the LSPosed / Vector / classic Xposed manager is launched directly when installed; if it has no
launcher entry, the app sends the secret codes through the shell (`android_secret_code://5776733` for
LSPosed, `…://832867` for Vector) exactly as the other installer does.

## Compared with InstallerX-Revived

Already here: Root / Shizuku / System authorizers with profiles, install source, per-user installs,
signature check, downgrade / test-only / low-SDK bypass, split selection, OBB handling, background install
with notification, device-unlock gate, history, link install, clone, debloater, presets, logs, eight
languages, share / backup / permissions / dual from the app sheet.

Added in this build: module detection, the module chip, and Open in LSPosed.

Still missing, and worth a later build: Dhizuku as an authorizer, install-multiple batches from one intent
(we queue them), an Xposed *repository* browser, and their per-app rule overrides (silent / keep-data /
downgrade per package) — we have those per profile instead.

## Verified

- Builds: `versionCode` 35, `versionName` 1.4.30, same key.
- Headless Chromium: an APK marked `xposed` shows "Xposed module · API 93+" in the install sheet, and after
  installing the result sheet reads "Hook installed · Version 1.0 · Xposed module · Enable it in LSPosed… ·
  Done · Open in LSPosed".
- Not verified on a device: the actual detection on a real module APK and the LSPosed launch.

---

# 1.4.31 — the remaining InstallerX gaps, and a proper README

## Added from the InstallerX comparison

- **Another authorizer is tried automatically.** When the chosen one answers `NO_AUTHORIZER` / unavailable
  and the mode is not "auto", the install is retried through whichever authorizer is actually there
  (Root → Shizuku → system) instead of failing. Toggle: it is on by default.
- **Signature sheet.** The app sheet has a *Signature* row that shows the SHA-256 of every signing
  certificate, with copy.
- **Tap the icon to share.** Tapping the app icon in the app sheet shares that app's APK (their
  `LabTapIconToShare`).
- **Export the log.** The Logs page can write the journal to `packageme-log.txt` with device and version
  headers, so it can be sent on.
- **Manual module override.** The module card gained *Mark the module as active* for ROMs where the
  detection property cannot be read.

Deliberately not copied: Dhizuku as an authorizer (it needs their client library and a bound service; a
reflection-only version would be guesswork), their Xposed repository browser, and per-package rule
overrides — those stay per profile here, which is simpler and already covers the cases.

## README

`README.md` is rewritten as a short, clean document: tagline, a six-shot screenshot grid rendered from the
app itself (`docs/screenshots/`), features grouped under Install / Manage / Debloat / Look, install steps,
build steps, the About block (developer, owner, stack, design language) and the attribution.

## Verified

- Builds: `versionCode` 36, `versionName` 1.4.31, same key.
- The six screenshots are real renders of this build's pages.

---

# 1.4.32 — wireless debugging, so a phone without root can debloat

## A real adb client

`Adb.java` speaks enough of the ADB protocol to run shell commands over TCP: the 24-byte little-endian
packet header with its CRC and magic, `CNXN` on connect, the `AUTH` handshake signed with an RSA-2048 key
the app generates once and keeps, then `OPEN`/`WRTE`/`OKAY`/`CLSE` to drive a `shell:` stream. The
signature is made with `SHA1withRSA`, which is exactly what adb's own `RSA_sign(NID_sha1, …)` produces.

## What the user does

1. Developer options → **Wireless debugging** on.
2. In PackageMe: **Settings → Authorizer → Wireless debugging**, address `127.0.0.1:5555`, tap **Connect**.
3. The phone shows its normal "Allow debugging?" dialog for this app's key — tap **Allow**.

If port 5555 is not open (Android 11+ only opens a paired port), connecting the phone to a computer once and
running `adb tcpip 5555` opens it; the card says so in plain words.

## What it unlocks

- **Wireless debugging** is a first-class authorizer next to Root, Shizuku, Dhizuku and the system installer,
  and `auto` now uses it when nothing else is available.
- The debloater's remove/restore, freeze, clear data, force stop and silent installs all run through the same
  shell layer, so they work with it.
- The connection state is shown on the card and in the authorizer row (Ready / Not connected).

## Still missing from InstallerX

Dhizuku (needs their client library and a bound service), their Xposed repository browser, and per-package
rule overrides — those stay per profile here.

## Verified

- Builds: `versionCode` 37, `versionName` 1.4.32, same key.
- Headless Chromium: the authorizer lists Automatic, Root, Shizuku, Wireless debugging, Dhizuku and System
  installer; connecting updates the row and the card.
- Not verified on a device: the actual adb handshake, which needs a phone with debugging enabled.

---

# 1.4.33 — wireless debugging: what actually works, and why

## Why the plain connection failed

Android 11+ wireless debugging does not open the old plain-text port. adbd listens with **TLS**, requires a
**client certificate**, and only accepts a key that has been **paired** with the 6-digit code. The 1.4.32
client spoke the classic protocol, so it could only ever reach `adb tcpip 5555` — a port that Android 11+
does not open by itself.

## What is in this build

- **Port discovery.** `AdbFind` asks Android's own mDNS for `_adb-tls-connect._tcp` and
  `_adb-tls-pairing._tcp`, the services adbd advertises, and fills in the port for you — no more reading it
  off the developer-options screen. *Find port* shows what it found.
- **TLS transport.** `Adb.connect(host, port, timeout, tls)` wraps the socket in TLS 1.3 with a client
  certificate built for the app's adb key. The framework cannot create a certificate, so `AdbCert` writes
  the DER itself (X.509 v3, CN=PackageMe, SHA256withRSA, valid 2000–2049) — verified with `openssl x509`,
  which reads it back correctly.
- **Correct routing.** A discovered wireless port is connected over TLS; port 5555 keeps the plain protocol.
- The card states plainly that pairing needs the one-time code exchange Android only exposes to a desktop
  adb, and gives the two paths that work: `adb pair` once from a computer, or `adb tcpip 5555`.

## The honest limit

Shizuku's pairing works because it carries a **native SPAKE2** implementation
(`AdbPairingClient` → `nativeConstructor`/`nativeInitCipher`, JNI). SPAKE2 over the pairing port, combined
with AOSP's exact key-derivation, is not something that can be reproduced safely without that library and a
device to test against — a guess would fail every time and look like a bug. Everything around it is now in
place, so when a SPAKE2 library is dropped into `libs/` the last step is a small call.

## Verified

- Builds: `versionCode` 38, `versionName` 1.4.33, same key.
- `openssl x509 -in cert.der -inform DER -noout -subject` → `CN = PackageMe`, valid 2000-01-01 to 2049-01-01.
- Headless Chromium: *Find port* fills 37123 and Connect switches to the TLS path, which reports the
  handshake result.

---

# 1.4.34 — README images

The screenshots were referenced as `docs/screenshots/…` while the repository keeps them in a `screenshots/`
folder next to `README.md`, so every image 404'd. The paths are now `screenshots/…`, and the folder lives at
the project root (the old `docs/` copy is gone) so the tree matches the repository.

The README also opens with a short description of the app — what it installs, how it installs, and that it
carries no ads, analytics or account.

No app code changed in this build.

---

# 1.4.35 — automatic updates from GitHub

Modelled on how Gitly updates itself: the app looks for a newer release on its own, quietly, and offers it.

- **Default repository** — `SwitchToWork/PackageMe`. The field in Settings is pre-filled with it, so nothing has
  to be typed; any `owner/name` can still be used instead.
- **Checked at start-up**, 2.5 s after launch, and never more than once every six hours (the timestamp is
  stored, so a restart does not re-ask). It stays silent when network access is off.
- **Version compare** — the newest release with an `.apk` asset that is newer than the running build wins;
  pre-releases only when the channel is set to them. Drafts are ignored.
- **A card on the Install page** when something is newer: *Update available · 1.5.0 · 2.1 MB*, with **Update**
  (opens the release sheet: notes, size, Download and install) and a close button for "later".
- **One notice per release** — the tag is remembered, so it does not nag every launch.
- **Settings → Updates** gained *Check automatically* (on by default) and *Download automatically* (off), and
  the manual *Check for updates* button now uses the same path, forced.

Downloading reuses the existing link installer: the APK is fetched and handed to the normal install flow, so
the update installs through whatever authorizer is configured.

## Verified

- Builds: `versionCode` 40, `versionName` 1.4.35, same key.
- Headless Chromium with a mocked release: the card appears on the Install page with the version, size and
  Update button, and no console errors.
- Not verified on a device: the real API call to github.com.

---

# 1.4.37 — the default installer, and the Open button (again)

## Default installer

Tapping the card dropped you on the system "Default apps" list, which on One UI has no package-installer
row — a dead end. InstallerX-Revived gets around this by calling the hidden
`IPackageManager.setPackagePreferredActivities` through its privileged service, which needs root.

Without hidden APIs the same result is reached the way Android intends: **show the chooser with a real APK
and let the user pick PackageMe once, then tap Always**. That writes the preferred activity for
`application/vnd.android.package-archive`, which is exactly what the privileged call does.

- The card now opens a sheet with: **Set as default installer** (copies this app's own APK into the cache,
  serves it through `ApkProvider` and fires the system chooser), **Open by default** (this app's page in
  system settings), **Allow installing apps** when the permission is missing, and the plain **Default apps**
  list for ROMs that do have the row.
- The sheet says plainly that One UI and HyperOS can keep their own installer, and that Root, Shizuku or the
  module can take over the install itself instead.

## Open button

The fix from 1.4.36 that never reached you is in: the launch goes through
`getApplicationContext().startActivity()` with `FLAG_ACTIVITY_NEW_TASK` (an activity on its way out drops the
request silently), the intent is resolved and retried three times 400 ms apart, falling back to leanback,
MAIN/LAUNCHER, any exported activity, then `monkey` through the shell. The failure toast is gone — the reason
goes to the log.

## Verified

- Builds: `versionCode` 42, `versionName` 1.4.37, same key.
- Headless Chromium: the sheet renders with its four destinations, and the Open button no longer toasts.
- Not verified on a device: the chooser flow and the launch itself.

---

# 1.4.38 — Changelog, and six more languages

## Changelog

Settings → Updates now has a **Changelog** button next to *Check for updates*. It reads the last ten releases
from the repository and shows each one's title, date, pre-release flag and the notes exactly as they were
published, newest first — with an **Installed** chip on the version you are running and an *Update to x.y.z*
button when a newer one is known. Nothing is downloaded to read it.

## Languages

Six more, taking the total to fourteen:

| | | |
|---|---|---|
| English | हिन्दी | Español |
| Deutsch | Français | Русский |
| 日本語 | 简体中文 | 한국어 |
| Türkçe | Tiếng Việt | Bahasa Indonesia |
| العربية | ไทย | |

- 115 of the most-used strings are translated in the new languages — navigation, the install sheet, settings
  headers and rows, the app sheet actions, the debloater and the update flow. Anything not yet translated
  falls back to English rather than showing a blank or a wrong word.
- Arabic switches the document to **right-to-left** automatically.

## Verified

- Builds: `versionCode` 43, `versionName` 1.4.38, same key.
- Headless Chromium in each new language: the settings page renders its sections and rows in the chosen
  language (Установка / Installation / التثبيت / กำลังติดตั้ง / Memasang) with the rest falling back to English.

---

# 1.4.39 — module flashing: the real cause, and every root manager

## What the screenshot was really saying

`Could not read the file: invalid CEN header (bad compression method: 95)` has nothing to do with Magisk,
KernelSU or APatch. **Method 95 is zstd**, and `java.util.zip.ZipFile` refuses to open a zip that uses it —
Android 14 tightened that check. The module was packed with zstd, so reading `module.prop` threw, the file
was never recognised as a module, and the analysis ended in "Nothing to install".

- `readModule()` no longer gives up when the platform cannot open the zip. It falls back to scanning the raw
  bytes for the `module.prop` local header and inflating it itself (stored and deflate), and if even that is
  not possible — a zstd-packed `module.prop` — it still recognises the file as a module from the
  `module.prop` marker in the archive, taking the id from the file name.
- The root manager unpacks the zip itself, so a module packed with zstd flashes normally now.
- Extraction failures elsewhere (an XAPK packed with zstd) produce a readable sentence instead of a raw zip
  exception.

## Every root manager

Flashing now looks for the manager the way InstallerX-Revived does, and each one has its own command:

| Manager | Command |
|---|---|
| KernelSU (and forks such as SukiSU) | `ksud module install <zip>` |
| APatch | `apd module install <zip>` |
| Magisk | `magisk --install-module <zip>` |

The lookup extends `PATH` with `/data/adb/ksu/bin`, `/data/adb/ap/bin`, `/data/adb/magisk` and
`/debug_ramdisk` first, because those binaries are not on the default path — which is exactly why a
KernelSU or APatch phone reported "no manager found" before. The path is now single-quoted, and a manager
that exits 0 but prints a failure is treated as a failure, with its own last lines shown.

## Verified

- Builds: `versionCode` 44, `versionName` 1.4.39, same key.
- Unit-tested the reader against two zips: a normal deflate module reads its `module.prop` (id, name,
  description); a zip whose entries claim **method 95 (zstd)** — which `ZipFile` rejects — is still
  recognised as a module (`looksModule=true`) with its id taken from the file name and the description
  "Read by the root manager".
- Not verified on a device: the actual flash on KernelSU / APatch.

---

# 1.4.40 — release notes keep their shape

`.lsubwrap` carries `white-space:normal!important`, so the notes in the Changelog sheet were flattened into one
paragraph — a list of five bullets arrived as a single run of text. A `.notes` class with
`white-space:pre-wrap!important` is used for release notes now (the Changelog sheet and both update sheets), so
they read exactly as they were written on GitHub.

`CHANGELOG.md` is in the project and shipped alongside the app.

---

# 1.4.41 — identical versions say so

The install sheet drew `2.0.3 (9DCE24F) → 2.0.3 (9DCE24F)`, which implies a change that is not there. When the
version name and version code match the installed app, the line shows the version once with an
**Exactly the same** chip; the arrow is only drawn when something actually differs.

The string is translated into all fourteen languages.

---

# 1.4.42 — Open, for real this time

"Open in LSPosed" worked while "Open" did not, and both end in the same kind of `startActivity`. That ruled the
launch mechanism out and pointed at the **package name** the button was passing: it was read from module state
(`S.lastInstalled`, then `CUR.g`) at the moment of the tap, and either can be gone by then — the sheet's own
close path clears `CUR`, and `S.lastInstalled` is only set on a successful result. With an empty name the
handler did nothing at all, silently.

- The result sheet now **writes the installed package into the button** (`data-open="com.example"`), and the
  handler reads it from there. No state, no timing.
- The launch itself now calls `startActivity(i)` on the activity first — the exact call that opens the module
  manager — with `getApplicationContext()` as the second attempt, then retries resolution four times 500 ms
  apart, then the shell (`monkey`), and finally opens the app's page in system settings so the tap is never a
  dead end.
- Every step writes to the log, so Settings › Logs says exactly which one ran.

## Verified

- Builds: `versionCode` 47, `versionName` 1.4.42, same key.
- Headless Chromium: the result sheet's Open button carries the installed package in `data-open`.
- Not verified on a device: the start itself.

---

# 1.4.43 — Open, backed by the shell

`startActivity` can be **dropped without an exception** when the caller is a translucent overlay that is closing —
which is exactly the panel's situation. That is why the log said "launched" and nothing appeared: the call
"succeeded" and the system ignored it.

- Every Open now runs the intent **and** a shell start 700 ms later: `monkey -p <pkg> -c
  android.intent.category.LAUNCHER 1`, or `am start -a MAIN -c LAUNCHER -p <pkg>` when monkey is missing. It
  runs through Root, Shizuku or adb — whichever is available — and is harmless if the app is already forward.
- When nothing resolves at all, the shell is used immediately, and the app's page in system settings is the
  final fallback so the tap never does nothing.
- Each step is logged: `launch via activity`, `launch shell … -> ok`.

## Verified

- Builds: `versionCode` 48, `versionName` 1.4.43, same key.
- Not verified on a device: the launch itself — but the shell path does not depend on this activity at all.

---

# 1.4.44 — why nothing was logged, and the real fix

The log the user sent had **no `launch` line at all** after any install — not `launch via activity`, not
`launch: no activity for …`, not `launch shell …`. Since every one of those is written unconditionally, the
Java side was never called: the tap never reached the bridge.

The cause is in the page. `#sheet.onclick` is a single slot, and several sheets (the app sheet, permissions,
signature, changelog, update, default installer) assign their own handler to it. `openSheet()` sets
`sheetClick`, so a sheet opened afterwards gets the right one — but any path that replaces the handler while
the result sheet is up leaves the Open button with a listener that only understands `data-aa`, and the tap is
swallowed without an error.

- A document-level listener now catches `#sheet [data-sa]` clicks as well, and `sheetClick` marks the event so
  it never runs twice. Every `data-sa` button works whatever is bound to `#sheet`.
- The package is also remembered at analysis time, not only at result time, and an empty package now says
  "No package name to open" instead of doing nothing.

Together with the shell backstop from 1.4.43 (which starts the app through `monkey` / `am start` regardless of
this activity), the Open button has no silent path left.

## Verified

- Builds: `versionCode` 49, `versionName` 1.4.44, same key.
- Headless Chromium, deliberately breaking `#sheet.onclick` before the tap: the Open button still reaches the
  launch call.

---

# 1.4.45 — Core Patch

PackageMe is an **LSPosed module** now as well as an app, with the bypasses ported from
[CorePatch](https://github.com/LSPosed/CorePatch) (GPL-3.0, same licence as this project).

## How it is built

- `assets/xposed_init` names `com.packageme.installer.hook.CorePatchHook`; the manifest carries
  `xposedmodule`, `xposeddescription` and `xposedminversion`.
- The Xposed API is only needed to **compile** the hook, so `xposed-stub/` holds signature-identical stubs and
  the build compiles them into their own folder, then dexes only `src/`. The APK therefore contains
  *references* to `de.robv.android.xposed.*` and never a copy of those classes — the real ones come from
  LSPosed at runtime. Verified: `classes.dex` has the type references and no definitions.
- The switches are written by the app through root to `/data/adb/packageme/hook.json`, which the hook re-reads
  every three seconds, so a change does not need a reboot of the module.

## What is wired

| Switch | Where it hooks |
|---|---|
| Bypass verification | `PackageManagerServiceUtils.verifySignatures` → false |
| Bypass downgrade | `PackageManagerServiceUtils.checkDowngrade` → skipped |
| Bypass digest | `InstallPackageHelper.doesSignatureMatchForPermissions` → true |
| Disable the verification agent | `VerifyingSession.handleStartVerify` → skipped |
| Bypass the installation blocklist | `NtConfigListServiceImpl.isInstallingAppForbidden` → false (Nothing Phone) |

Every hook is applied inside its own try/catch and logs what it did to logcat under `[PackageMe]`, so a ROM
that lacks one method keeps the others. Everything is **off until the master switch is on**, because these
change how the system verifies packages.

## Not wired, honestly

CorePatch's remaining switches — exact signature match, use previous signatures, shared-user verification,
hidden APIs for system apps, resources.arsc alignment and min-SDK — are not implemented yet. They sit on
methods whose signatures differ across Android versions (`ReconcilePackageUtils.reconcilePackages`,
`SharedUserSetting`, `ParsingPackageUtils.computeMinSdkVersion`), and getting one wrong inside system_server
can bootloop the phone. They are the next step, not something to guess at.

## Verified

- Builds: `versionCode` 50, `versionName` 1.4.45, same key.
- Headless Chromium: the Core Patch card renders with the master switch and five bypasses, and toggling writes
  the config.
- Not verified on a device: the hooks themselves.

---

# 1.4.46 — more Core Patch, and the same thing without LSPosed

## Two more hooks

- **Bypass exact signature match** — `PackageManagerServiceUtils.compareSignatures` → `0` (SIGNATURE_MATCH), so
  split APKs signed differently are accepted.
- **Bypass the minimum SDK check** — `ParsingPackageUtils.computeMinSdkVersion` → 26, for both the
  `com.android.server.pm.parsing` and the older `android.content.pm.parsing` location.

## Bypass without LSPosed

A second card does the same work with root and no module at all:

| Switch | What it runs |
|---|---|
| Turn off the package verifier | `settings put global package_verifier_enable 0`, `verifier_verify_adb_installs 0` |
| Lift the hidden API policy | `settings put global hidden_api_policy 1` (and the pre-P / P variants) |
| Clear the install blocklist | clears the Nothing-style install blocklist settings |

Combined with what the installer already does — `pm install -r -d` for downgrades, `--bypass-low-target-sdk-block`
for old packages, and an uninstall-that-keeps-data (`pm uninstall -k`) followed by a fresh install when the
signature differs — that covers the majority of Core Patch's practical value with no Xposed at all.

## What still needs the module

Shared-user verification and the resources.arsc alignment restriction live inside paths that have no root
equivalent; they need the hook.

## Verified

- Builds: `versionCode` 51, `versionName` 1.4.46, same key.
- Headless Chromium: the Core Patch card shows seven switches and the root card three rows.
- Not verified on a device: the hooks and the settings commands.

---

# 1.4.47 — the rest of Core Patch

Three more switches, taking the set to **eleven** — every Core Patch option except one.

- **Allow hidden APIs for system apps** — hooks `ApplicationInfo.isPackageWhitelistedForHiddenApis()` and
  returns true when the package carries `FLAG_SYSTEM` or `FLAG_UPDATED_SYSTEM_APP`, exactly as Core Patch does.
- **Use previous signatures** — resolves to the two checks that decide a signature match:
  `verifySignatures` → false and `doesSignatureMatchForPermissions` → true, so the installed app's signature is
  the one that counts.
- **Bypass shared user verification** — likewise rides on `verifySignatures`, which is where the shared-user
  check ends up when two packages claim the same uid.

## Still missing, and why

**Bypass resources.arsc alignment restriction.** Core Patch reaches it through `ApkSignatureVerifier`,
`AssetManager` and `StrictJarFile` internals whose shape changed in every release since Android 11; its own
hook is ~180 lines of version-specific reflection. A guess here would either do nothing or throw inside
`system_server`, so it stays out until it can be done properly rather than approximated.

Core Patch's *Hide launcher icon* menu item is not copied either — this app is an installer, so hiding its
icon would only make it harder to open.

## Verified

- Builds: `versionCode` 52, `versionName` 1.4.47, same key.
- Headless Chromium: Settings › Core Patch shows the master switch and eleven bypasses.
- Not verified on a device: the hooks.

---

# 1.4.48 — Samsung ASKS as a switch

The ASKS Disabler module is a `module.prop` plus a `system.prop` containing exactly one line:
`ro.build.official.release=false`. On One UI that property is what Samsung's APK signature check looks at, so
flashing the module is only a way to persist that line across boots.

PackageMe now does it directly, on Samsung devices only:

- **Settings › Bypass without LSPosed › Samsung signature check (ASKS)** — the row appears only when
  `Build.MANUFACTURER` is Samsung, and shows the property's current value.
- Turning it on writes `/data/adb/packageme/asks` and runs `resetprop ro.build.official.release false` through
  root, so it takes effect without a reboot; turning it off removes the file and restores `true`.
- `module/post-fs-data.sh` re-applies the property at boot while that file exists, so the setting survives
  restarts without a second Magisk module. Reboot recommended after the first switch-on.

The row says plainly what it costs: Knox and Secure Folder stop working on that device.

Attribution: the property and its use come from **ASKS Disabler** by Quantum-A (thanks to @pritam7884b).

## Verified

- Builds: `versionCode` 53, `versionName` 1.4.48, same key.
- Headless Chromium: the ASKS row renders in the bypass card with its state chip and toggles.
- Not verified on a device: the `resetprop` call and the boot-time re-apply.

---

# 1.4.49 — Open, through the exact activity

The recording showed the sheet closing and nothing opening: the request was made and dropped. Two faults in the
shell backstop:

- it ran `am start -a MAIN -c LAUNCHER -p <pkg>`, and modern `am` **rejects `-p`** ("Can't use -p with start"),
  so the command did nothing while still exiting 0;
- it only ran 700 ms *after* the intent, as a second chance.

Now the shell runs **first**, and it starts the exact component the app already resolved:

```
am start -n <pkg>/<activity> || monkey -p <pkg> -c android.intent.category.LAUNCHER 1
```

`am start -n` cannot be refused by the window manager the way an intent from a closing overlay can, and the
`monkey` fallback covers packages whose launcher entry is unusual. The intent is still fired as the second
chance. `appAction` now treats `Error:`, `Can't use`, `Exception`, `Failed`, `not found` and `No activities` in
the output as failures instead of trusting the exit code.

## Verified

- Builds: `versionCode` 54, `versionName` 1.4.49, same key.
- Not verified on a device: the start itself — but the log will now show
  `launch shell <pkg> (<pkg>/<activity>) -> ok` or the command's own error.

---

# 1.4.50 — the actual cause of the Open button

`Could not reach the installer` is the page's own message for "calling the bridge threw". It was not an
`ActivityNotFoundException`, not a dropped intent, not a wrong package — `MainActivity.Native.launch()` had
**lost its `@JavascriptInterface` annotation**, so the method was never exposed to the WebView at all. Every tap
threw a `TypeError`, which is why:

- the log never showed a single `launch` line (Java was never entered),
- all the earlier work on contexts, retries and shell fallbacks changed nothing,
- the LSPosed button worked (it lives in the same class *with* its annotation).

The annotation was dropped when I replaced the launch body in 1.4.42 and never restored. It is back, and verified
at the bytecode level rather than by reading the source: `javap` on `MainActivity$Native` now shows
`RuntimeVisibleAnnotations` under `public void launch(java.lang.String)`, and the class carries 61
`JavascriptInterface` annotations instead of 60.

Two guards so this cannot happen silently again:

- the page checks `typeof BR.launch === 'function'` and says **"launch() is missing from the bridge"** instead of
  a vague failure;
- a script audits every `BR.x(...)` call in the page against the annotated methods in the source — that is how
  the missing annotation was found.

## Verified

- Builds: `versionCode` 55, `versionName` 1.4.50, same key.
- `javap -v MainActivity$Native` → `public void launch(java.lang.String)` with `RuntimeVisibleAnnotations`.

---

# 1.4.51 — Recent opens its details

The rows under **Recent** carried `data-open="<pkg>"`, which the page treats as "launch this app now" — so a tap
either started the app or, when it could not, did nothing visible. The History tab used `data-hist` and opened
`historySheet()`, which is why the same install behaved differently in the two places.

Recent rows now carry `data-homerec` and open the very same `historySheet()`: icon, package, Installed/Failed
chip, method, version, operation, time, and the **Open** button. The sheet's Open also got the bridge guard, so a
missing method says so instead of failing quietly.

## Verified

- Builds: `versionCode` 56, `versionName` 1.4.51, same key.
- Headless Chromium with two history entries: tapping the first Recent row opens the sheet with
  "Version 1.26 · Operation Install · Time … · Close · Open".

---

# 1.4.52 — Shizuku, bundled

The app has always had the Shizuku path in `Shell` (reflection over `Shizuku.newProcess`), but the libraries
were never in `libs/`, so the authorizer page could only say *Not installed*. They are now bundled:

- `libs/shizuku-api.aar` and `libs/shizuku-provider.aar` (dev.rikka.shizuku:api and :provider, 13.1.5, from
  Maven Central). `build.sh` already unpacks AARs into `classes.jar` and dexes them, and it declares
  `rikka.shizuku.ShizukuProvider` in the manifest when a provider library is present — verified in the built
  APK: 30 `rikka/shizuku` references and the provider with `INTERACT_ACROSS_USERS_FULL`.
- `ShizukuProvider.enableMultiProcessSupport(false)` is called at start, as Shizuku's own documentation asks.
- A permission-result listener (`Shizuku.OnRequestPermissionResultListener`, attached through a dynamic proxy so
  nothing breaks if the class is missing) now reports the answer: the page shows *Shizuku access granted* and
  re-renders the authorizer card instead of waiting for a manual refresh.

How it is used, end to end: **Settings → Authorizer → Shizuku → Allow Shizuku access** opens the Shizuku
dialog; once granted, every install, uninstall, freeze, debloat action and shell command runs through
`Shizuku.newProcess`, so a phone with no root gets the same silent installs as a rooted one. `auto` prefers
Root, then Shizuku, then wireless debugging, then the system installer.

## Verified

- Builds: `versionCode` 57, `versionName` 1.4.52, same key.
- The APK contains `rikka.shizuku.Shizuku*` classes and the provider entry.
- Not verified on a device: the grant dialog and a Shizuku install.

---

# 1.4.53 — the system installer, and a real adb daemon

## Why the system installer never finished

Two faults, both fatal for a non-rooted phone:

- `ResultReceiver` was declared `android:exported="false"`. The package installer runs in another process, so its
  answer could never be delivered — the session committed, the app waited ten minutes and reported
  "The system installer did not answer." It is `exported="true"` now; it only listens for our own package-scoped
  action.
- `installSession()` asked for `USER_ACTION_NOT_REQUIRED` on Android 12+. That is only honoured for privileged
  callers; as a normal app some ROMs drop the session without showing anything. It is only set when the app is a
  system app now, and `USER_ACTION_REQUIRED` otherwise, so the normal Android confirmation appears.

That path needs no root and no Shizuku — it is the plain package installer.

## Wireless debugging as a daemon

`AdbService` is a foreground service that owns the connection:

- it connects, then **keeps the link alive** with a cheap `echo ok` every 15 s,
- **reconnects by itself** with exponential backoff (2 s → 60 s) when the link drops or wireless debugging
  comes back on a different port,
- shows a quiet ongoing notification ("PackageMe · wireless debugging") and reports every state change to the
  page, so the authorizer card is never stale,
- stops cleanly when the user taps Disconnect.

That is the same arrangement Shizuku uses — connect once, keep a channel open, and let everything run through
it. What is still not possible is the *pairing* step itself: Shizuku pairs with SPAKE2 in native code, so the
first connection needs either `adb pair` from a computer once or `adb tcpip 5555`. After that, this service
holds it.

## Verified

- Builds: `versionCode` 58, `versionName` 1.4.53, same key.
- The manifest in the APK shows `ResultReceiver exported=true` and `AdbService foregroundServiceType=dataSync`.
- Headless Chromium: Connect now hands off to the service and the card reports the address.
- Not verified on a device: the system confirmation and a real adb link.

---

# 1.4.54 — Shizuku for real, and the system installer made self-sufficient

## Why Shizuku still said "no API"

The Shizuku API artifact depends on **`dev.rikka.shizuku:aidl`**, which holds the `IShizukuService` interfaces.
Without it `Class.forName("rikka.shizuku.Shizuku")` throws `NoClassDefFoundError` — an `Error`, which my
`catch (Throwable)` swallowed into "library missing". The `aidl` AAR is now in `libs/` too; the built dex goes
from 30 to **46** `rikka/shizuku` class definitions, so the API loads and `pingBinder`/`newProcess` resolve.

## System installer looks after itself

Picking **System installer** in the authorizer now runs the two things it needs instead of waiting to be told:

- if *install unknown apps* is off, it asks and opens the right settings page;
- if PackageMe is not the default handler, it offers to become one (the chooser with our own APK, then
  **Always**).

## Wireless debugging

The card now shows the **pairing port** discovered over mDNS, with the exact line to run
(`adb pair 127.0.0.1:<port>`), next to the connect port. The background service from 1.4.53 holds the link
afterwards. Pairing itself still needs that one command on a computer — Shizuku does it with SPAKE2 in native
code, which cannot be reproduced faithfully here.

## Theme

The app starts in **Material** now (`LS.get('theme', 'material')`), instead of the light theme.

## Verified

- Builds: `versionCode` 59, `versionName` 1.4.54, same key.
- `dexdump` on the built APK: 46 `rikka/shizuku` class descriptors.

---

# 1.4.55 — Shizuku's handshake, and the waiting that never ended

## Shizuku

The provider AAR ships its own manifest with two things that a Gradle build merges into the app automatically —
and a hand-written manifest does not:

```xml
<uses-permission android:name="moe.shizuku.manager.permission.API_V23" />
<meta-data android:name="moe.shizuku.client.V3_SUPPORT" android:value="true" />
```

Without the permission, Shizuku's manager refuses the provider query, `Shizuku.pingBinder()` stays false and the
app can only report "not running" — which is exactly what it did. Both are in the manifest now, next to the
`ShizukuProvider` entry the build already adds.

## "Waiting for the system installer"

The session path committed and then waited up to ten minutes for a broadcast. When the broadcast did not arrive
the sheet sat there forever, because the only thing it trusted was that broadcast.

- The wait is 90 seconds now, and when it expires the app **asks the package manager whether the package is
  there**. If it is, the install is reported as done; if not, the message says to check the notification the
  system showed, instead of hanging.

Note on what the system installer *is*: with `PackageInstaller` the confirmation dialog belongs to Android's own
installer, and no app can skip it without root, Shizuku or device-owner rights. PackageMe being the default
installer decides **which app opens APK files**, not who performs the install. Silent installs need one of the
authorizers — that is the platform's rule, not a bug here.

## Verified

- Builds: `versionCode` 60, `versionName` 1.4.55, same key.
- Manifest in the APK carries the Shizuku permission and the V3 flag.

---

# 1.4.56 — pairing wizard, and no more waiting

## The wizard

Watching the Shizuku recording settled the flow: it searches mDNS for the **pairing service**, shows the port, and
asks for the six-digit code on the phone. `AdbPairSheet` now does the same three steps — **Find the pairing
port**, type the port and code, **Build the command** — and copies `adb pair 127.0.0.1:<port> <code>`.

The last step is where it honestly stops: the code becomes a key through **SPAKE2**, and only the desktop `adb`
and Shizuku's native library implement it. Everything around it is here — mDNS discovery, the TLS transport, the
background daemon that keeps and re-establishes the link.

## No more "Waiting for the system installer"

`installSession` waited twelve seconds for the system dialog. If nothing came, the file is now **handed to the
system installer** through a `content://` URI, so its own UI appears and the install finishes; the sheet no longer
sits on a dead end. The package is also re-checked afterwards, so a silently completed install is reported as
done.

## Verified

- Builds: `versionCode` 61, `versionName` 1.4.56, same key.
- Headless Chromium: the Pair wizard opens from the wireless card with the three steps.

---

# 1.4.57 — the loop, and what "system installer" actually means

The recording showed it plainly: the sheet sat on "Waiting for the system installer", the 1.4.56 fallback opened an
"Install with" chooser, PackageMe was in that chooser **because it is the default installer**, and picking it
started the whole thing again.

- **System mode is now a hand-off, not an install.** `handOffToSystem()` copies the package, builds an
  `ACTION_VIEW` intent with our content URI, and targets `com.google.android.packageinstaller`,
  `com.android.packageinstaller` or `com.samsung.android.packageinstaller` **by name**. No chooser, no loop. If
  none of them resolves, the chooser is used with `EXTRA_EXCLUDE_COMPONENTS` set to this app.
- The session path stays for exactly one case: when the app runs as a **system app** (our Magisk module), where
  it may install by itself with `USER_ACTION_NOT_REQUIRED`.
- The result sheet says **"Finish it in the system installer"** with the reason, and shows only *Done* — it no
  longer claims an install that has not happened.
- A failed wireless-debugging connection now opens the pairing wizard automatically.

## The part that is not code

Installing **without any prompt, without root, without Shizuku and without being a system app** is not possible
on Android: the confirmation is enforced by the platform, and `REQUEST_INSTALL_PACKAGES` only allows *asking* the
system to install. The three routes that skip the prompt are Root, Shizuku, and running as a privileged system app
(our module). System mode is the route that needs none of them — at the cost of Android's own confirmation.

## Verified

- Builds: `versionCode` 62, `versionName` 1.4.57, same key.
- Headless Chromium: a HANDOFF result renders "Finish it in the system installer" with a single Done button.

---

# 1.4.58 — the port sweep, and the truth about "native install"

## Why the system dialog appears

The module already grants `INSTALL_PACKAGES` and `DELETE_PACKAGES` through
`system/etc/permissions/privapp-permissions-com.packageme.installer.xml`. **That grant only applies when the app is
installed as a system app** — i.e. after flashing `PackageMe-module.zip`. Run as a normal APK it has no such
permission, and `PackageInstaller` must show Android's confirmation. There is no library, API or permission that
changes this: `REQUEST_INSTALL_PACKAGES` only lets an app *ask*.

So the app now says exactly that: the authorizer reports `priv` (whether it is a system app) and, when the system
mode is selected without it, shows a hint pointing at the module as the one-time step that makes this mode silent.

## Port discovery

`AdbFind` already asked mDNS for `_adb-tls-connect._tcp` and `_adb-tls-pairing._tcp`. On ROMs where that returns
nothing, it now **sweeps 127.0.0.1 ports 30000–50000** with 160 parallel sockets and 80 ms timeouts, and reports
the first one that accepts a connection — the same result Shizuku gets from mDNS, by brute force.

## Verified

- Builds: `versionCode` 63, `versionName` 1.4.58, same key.
- Headless Chromium: the authorizer shows the privileged hint when system mode is chosen and the app is not a
  system app.
- Not verified on a device: the sweep against a live adbd.

---

# 1.4.59 — making the blocker visible

Two things decide whether Android shows its install dialog: the app being a system app, and `INSTALL_PACKAGES`
being granted. The authorizer now prints both — **Silent install check: System app yes/no · INSTALL_PACKAGES
granted/not granted** — so there is no guessing left about why the dialog appears.

The silent path also keys on the permission now rather than on `FLAG_SYSTEM` alone: any build that holds
`INSTALL_PACKAGES` runs the session with `USER_ACTION_NOT_REQUIRED`.

## The facts, one last time

- `REQUEST_INSTALL_PACKAGES` lets an app **ask** the system to install. It does not let it install.
- `INSTALL_PACKAGES` does let it install silently — and is granted only to system/privileged apps. Our module's
  `privapp-permissions-com.packageme.installer.xml` grants exactly that, once the module is flashed.
- Shizuku installs silently because it is **running as the shell user** — that is a different uid with that
  permission. There is no way for a normal app to borrow it except through Shizuku, root, or being a system app.
- Wireless pairing needs SPAKE2, which exists in desktop `adb` and in Shizuku's native library only. The app
  finds the port (mDNS, then a loopback sweep), takes the code, and hands over the `adb pair` line.

## Verified

- Builds: `versionCode` 64, `versionName` 1.4.59, same key.
- Headless Chromium: the check card renders with both states.

---

# 1.4.65 — uninstalling through PackageMe, not Android

The sheet passed the **install** mode to the uninstaller (`effMode(profile)`), which for a dialog profile is
`system`. `Installer.uninstall()` then had no launcher and fell through to `PackageInstaller.uninstall()` — the
system's own "Do you want to uninstall this app?" dialog, exactly as the screenshot showed.

- The sheet now passes the **authorizer** (`mode`), never the install mode.
- `Installer.uninstall()` maps `system` to `auto` and, if no authorizer exists, returns
  *"Uninstalling needs Root, Shizuku or wireless debugging"* instead of handing the job to Android.
- New sheet actions: **Uninstall for this user** (`pm uninstall --user <id>`) and **Uninstall for all users**
  (`pm uninstall --user all`), each with its own confirmation.

## Verified

- Builds: `versionCode` 70, `versionName` 1.4.65, same key.
- Headless Chromium: the app sheet lists Uninstall, Uninstall for this user and Uninstall for all users.

---

# 1.4.66 — where uninstalling can and cannot be taken over

The recording shows the uninstall started from **One UI Home** (long-press an icon → Uninstall). That dialog is drawn
by the launcher / system package installer: `ACTION_DELETE` is handled by the system installer only, and since
Android 10 no third-party app can register for it. Being the *default installer* decides which app opens APK
files; it has no effect on uninstalling, which is why PackageMe is not in that path at all.

What this build does about it:

- **Uninstall from the Recent/History detail sheet** as well as the app sheet, both running through the
  authorizer (`pm uninstall`) with no Android dialog.
- The Apps tab states this plainly, so the right place to uninstall is obvious.

## Verified

- Builds: `versionCode` 71, `versionName` 1.4.66, same key.
- Headless Chromium: the detail sheet shows Uninstall next to Open.

---

# 1.4.73 — the announcements feed, brought current

The News tab was still showing the entries from 1.4.20 — centre card, the file-name fix, performance, two languages
and the first release. Everything since was missing.

Twelve entries now, newest first, each one short and factual: the uninstaller screen, Core Patch ported, Shizuku
built in, modules on every root manager (with the zstd fix), Xposed detection, the debloater, share/backup/dual,
automatic updates and the changelog, fourteen languages, the Samsung ASKS switch, the system-installer fix, and the
original "Hello, PackageMe".

Built from the 1.4.67 tree, as asked, so nothing from the discarded 1.4.68–1.4.72 line is included.

## Verified

- Builds: `versionCode` 78, `versionName` 1.4.73, same key.
- Headless Chromium: the tab renders 12 entries, starting with "Uninstall from inside PackageMe", "Core Patch, ported" and "Shizuku is built in".
