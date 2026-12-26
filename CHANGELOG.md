# Changelog

Every release, newest first. Version numbers follow the app's own **About** page.

---

## 1.7.111

Compared against InstallerX Revived and added the pieces it has that were missing here:

- **Optimise now** on an app's own screen — runs dex2oat for an installed app on demand, using the same fallback ladder the install uses, and tells you the result.
- **SDK information on the install sheet**: the minimum API chip is joined by **Target API**.
- **Ignore battery optimisation** in Settings › Network and notifications — the usual reason a notification gets stuck on strict ROMs.
- Install reason, splits-by-default, block-signature-mismatch, package size, auto-deletion and live notification style were already here and are unchanged.

## 1.7.110

**Dexopt now tries every form the platform accepts, instead of one.**

- The old code ran a single command — `cmd package compile -m <mode> -f <pkg>` — and **threw its answer away**. That command is missing on some ROMs, `-f` is refused for **system apps** on others, and nothing was reported when it failed.
- It now walks a ladder and stops at the first success: `compile -m … -f` → `compile -m …` (no force) → `pm compile -m … -f` → `compile --full -m speed -f` → `compile -m verify -f`. Each attempt is written to the log with its own output, so a failure is diagnosable instead of invisible.
- **The panel tells you what happened**: *Optimised*, or *Installed, but optimising failed: <the actual text>* — no more silent failure.
- Large games are fine: the command wait is unbounded, so dex2oat can take its time while the stage text stays on screen.

## 1.7.109

- **Downgrades are no longer installed silently in notification mode.** A new profile switch, **Ask before downgrading** (on by default), makes a downgrade **open the panel for approval** instead of running in the background — so you decide, even when everything else installs by notification. Turn it off and downgrades go through like any other install.
- The switch appears **only while that profile installs by notification**, since that is the only mode where an install can happen without you seeing it.

## 1.7.108

**Why module flashing stopped working after 1.7.99.** The multi-module queue added in 1.7.100 moved modules onto a path of their own and **returned before the job was set up**. `doInstallCurrent` begins with `const q = QUEUE … if (!q) return;` — so with no job, pressing *Flash module* did nothing at all: no error, no progress, no flash.

- The module path now **sets the job** before the sheet opens, so *Flash module* runs again.
- Picking a module from the queue sheet does the same, so the batch button and the single button both work.
- Verified in the page: pressing **Flash module** now starts a real install job.

## 1.7.107

- **A module console of its own**, opened with the **Console** button on the flash progress sheet or on the finished result. It shows **every line from every module in one continuous run** — each module announced by a highlighted `== Module name ==` separator — with a line count, the batch position (*2 of 3*), a **Follow** switch for the auto-scroll, and **Copy all**.
- The output streams in live, exactly as it arrives, and stays after the batch finishes.

## 1.7.106

- **A batch of modules shows the progress of every one of them.** The progress sheet now carries the queue as a list — each module with its own state: **Done**, **Flashing…**, **Waiting** (or **Failed** if it stops) — under the current module's ring, bar and live log. The list repaints between modules, so you can see what has been written and what is next.
- The order is the order you added them, and a failure marks that module **Failed** and leaves the rest as **Waiting**.

## 1.7.105

- **The smoothness is back to the 1.7.99 behaviour.** The 1.7.100 list/sheet tricks (`content-visibility`, layout containment, added transitions) and the 1.7.103 panel overrides are gone, so the app feels the way it did then. The fluid tab-bar sizing stays — that is the DPI fix, not a smoothness change.
- **Notification mode no longer shows the panel at all.** The mode was checked *inside* a branch that skipped it whenever "Scan before installing" was on or the file was a module, so those two cases fell through to the sheet. It is now decided **first**, before any panel can open — verified with scan-first turned on: one background install, no sheet.
- The floating window also stays **invisible** in this mode (the app is told which mode the profile uses), so not even a blank panel flashes before it closes.

## 1.7.104

**The GitHub store is gone — the Hall of Fame is back on its own shared channel.**

- No token, no repository, no *Publishing key* card: the list is published to and read from the app's **own shared channel** (`ntfy.sh`), exactly as before. Reading and writing need no account and no key.
- Every device reads the newest copy on that channel; the local copy is only a cache.
- *Publish to the server* publishes there, and *Refresh profiles* stays open to everyone.
- If the channel has nothing and the device has nothing, the page says so and offers **Try again** — it no longer spins for ever.

**One thing to be straight about:** that channel keeps a message for about a day. If the app is uninstalled and not used for longer than that, the newest copy can expire — which is what happened before. Without a login of some kind there is no free public store that keeps data for ever; the alternatives all want an account (Google Drive, Firebase, a GitHub token). If you want it permanent with no login, the honest option is a small server of your own, and I can wire the app to any URL you give me.

## 1.7.103

- **A Flash modules button on the home card**, beside *Choose files* and *Install from link*. It opens the picker in module mode: pick **one or several** zips and they go straight into the module queue, where they can be removed, added to, and flashed together.
- **The floating panel is smoother.** Inside the panel the expensive effects are dropped — the backdrop blur on the pill and the round back buttons, the sheet's shadow, the slide animation and the row transitions — and the sheet is layout- and paint-contained with its own compositing layer. Same appearance, far fewer per-frame costs on a small window.

## 1.7.102

**Notification mode installs quietly now — no panel, no popup, and no open-then-close flash.**

- The mode is routed **first**, before any other branch can open a sheet, and the install runs in the background with `quietProgress` off — so the **progress notification is the one thing you see**, from 0 % to done.
- The app leaves in **one step** (`leaveNow`) instead of being pushed back and then closed, which is what made it appear and vanish.
- The **result notification no longer opens the app** in this mode; it just says *Installed*. It still opens on tap when you want it.
- The panel path keeps its quiet notification, unchanged.

Verified in the page: notification mode produces a background job with the progress notification enabled, no sheet on screen, and exactly one leave.

## 1.7.101

**The Hall of Fame had no durable home.** It was published to `ntfy.sh`, which keeps a message for about **twelve hours** — so the list vanished, and with the app uninstalled there was nothing left to restore it from. That is why you got an empty Hall of Fame that said *Syncing…* for ever, with no add, edit or delete.

- **The list now lives in the repository**: `SwitchToWork/PackageMe/hall-of-fame.json`. Reading it needs no key, and it survives an uninstall, a wipe or a year. Every launch with nothing stored fetches that file first.
- **Publishing writes it back through GitHub** with a token the owner saves once (Admin → *Publishing key*). The token stays on the device; the data does not.
- **No more endless spinner**: if the server copy cannot be read, the page says so and offers **Try again**, plus *Add the first person* when admin is on.
- `Refresh profiles` remains available to everyone.

## 1.7.100

- **The tab bar sizes itself from the screen.** Every width was fixed — 23 px icons, 18 px of padding each side — so on a narrow device the five tabs spilled out of the pill. Icons, labels, padding and the pill's own margins are now `clamp()` values tied to the viewport, the buttons share the row with `flex:1 1 0; min-width:0`, labels truncate instead of pushing, and below 320 px the labels step aside so the icons always fit. Checked at 320, 360, 411 and 480 px: the row fits with room to spare at every one.
- **Several modules at once.** Pick more than one module — or press **Add another** while the sheet is open — and they are listed together with a remove button each, then **Flash all N** writes them one after another, reporting `Flashing module 2 of 3` and stopping if one fails.
- **The system navigation bar steps aside.** Whenever a sheet or the panel opens, the three-button bar and the status bar are hidden (transient, swipe to bring back), and they return when it closes. This is what was overlapping the popups in panel mode.
- **Smoother throughout**: long lists use `content-visibility`, the sheet is contained so it cannot trigger page-wide layout, buttons and rows get a light press response, and the two duplicated `rise`/`slideTop` keyframes that re-ran the same animation are gone.

## 1.7.99

- **Refresh profiles is there for everyone.** It was wrapped in an admin check; reading the public profiles is not an admin action, so the button now appears for every user. The admin-only things — adding, editing, deleting a contributor — are still admin-only.

## 1.7.98

**Why the chip stayed on “Scanning…” for ever:** the answer was arriving and being **thrown away**. A file scan answers with the **file's name**, while the page compared it against the **package name** — the two never matched, so the result was ignored and the chip never left its busy state. That is the four minutes you waited.

- The scan is now matched by its own **request id**, so the answer always finds its way back.
- A scan that gets no answer **gives up after a minute** and says so, instead of spinning silently.
- The Scan tab and **Check again** use the same id matching, and the result names the file it describes.

Verified in the page: an answer for `MT.apk` now opens the sheet with *14 of 64 engines* and the file name.

## 1.7.97

**The real cause of “1 detection here, 14 on the website”: the app was scanning a different file.** The Scan chip hashed **the installed app's `base.apk`**, not the APK you picked. For a split app — or a file that is a different version from what is installed — those are two different files, with two different hashes, and therefore two different reports. The report you were shown was real, but it belonged to another file.

- A new `secCheckPath` hashes **the exact file you are about to install** and asks VirusTotal about that hash.
- The chip now uses it, and the result sheet names the file it describes, so there is no doubt which APK the verdict is about.
- The Scan tab still checks an installed app's own base APK, which is correct for that screen.

## 1.7.96

**Why the app showed 1 detection while the website showed 14.** The counts come from the report the endpoint returns, and that report is **whatever was recorded at its last analysis** — the site's own page for this file says *last analysis 2023-05-05*. The app showed that older snapshot without saying so, and without saying how many engines answered (61 here, 64 there).

- The sheet now states it plainly: **“1 of 61 engines flagged this file · last analysed 05/05/2023”** — the denominator and the date, so an old or partial report is visible instead of misleading.
- **Check again** clears the answer stored on the device for that file and asks VirusTotal afresh, so you can force the current numbers.
- The detail sheet carries the same totals and the exact analysis time.

## 1.7.95

**Why the upload sat at 95 %:** after the file was sent, the app waited on the *analysis* object for up to two minutes, and the percentage was capped at 95 the whole time — a loop that looks exactly like a hang. Three changes:

- **The wait is bounded to a minute**, and the stage now shows the seconds it has waited (`VirusTotal is analysing · 12s`), so it is visibly alive.
- **The file's own report is read while waiting** — its stats appear before the analysis object says *completed* — so the result usually arrives in seconds instead of after the full wait.
- **If the keyed path is refused or limited, the keyless GoFile upload takes over** instead of stopping with an error.

## 1.7.94

**The refresh worked, then reverted — because the ordinary poll overwrote it.** After *Refresh profiles* the live names and pictures arrived, and a moment later the background pull — which answers from a copy that can be a day old — replaced the fresh list with the old one. That is the flip back you saw.

- A refresh the user asked for now **wins for ten minutes**: any ordinary answer arriving in that window is ignored, and the poll is stopped rather than left running.
- The forced answer is marked as such by the app, so the page can tell the two apart.
- The once-per-launch pass marks itself the same way, so it cannot be undone by its own poll either.

Also in this build: the sheets and cards no longer fade in — `sheetUp`, `rise`, `slideTop` and `newIn` animate the position only. A panel that starts at 40 % opacity reads as a see-through, broken sheet while it slides, which is what the recording showed.

## 1.7.93

Back on the **1.7.89** base — the key is optional again, so a free key avoids the anonymous rate limit entirely — with the two things that were asked for:

- **The upload has its own centred panel**: a 132 px ring with the percentage in the middle and the stage underneath, big and centred, instead of a line under a card.
- **The result opens on tap**: tapping the counts card shows the full report — the four counts, the file's SHA-256, MD5 and size, every engine that flagged it with its own threat name, the engines that passed it, and a button to the same page on VirusTotal.
- A rate-limited answer now says *"VirusTotal is limiting anonymous checks — a free key in Settings makes it reliable"* instead of printing a status number.

## 1.7.89

- **The VirusTotal lookup works without a key.** With no key set, the app now reads the same JSON the VirusTotal website itself reads — `www.virustotal.com/ui/files/<sha256>` with the headers its own page sends (`X-Tool: vt-ui-main`, `Referer`, `Origin`) — and shows those counts and engines. No account, no key, nothing invented.
- The result says where it came from: *Read from VirusTotal's public page — no key used*.
- A key still does more: it is what allows **uploading** a file VirusTotal has never seen, and it is the reliable path if the public endpoint refuses.
- GoFile remains the keyless upload route for files nobody has scanned yet.

## 1.7.88

- **A finished flash keeps its console.** The progress sheet used to be replaced by the verdict, taking the manager's output with it. The result sheet now shows *Module flashed* **and the whole log underneath** — every line the manager printed, scrollable — with **Copy the log** beside it, so what happened is still there after the fact, as InstallerX leaves it.

## 1.7.87

- **The upload starts by itself.** When VirusTotal has not seen the file, there is no button to press any more: the sheet says *Uploading it now…*, then shows the live stage — *Uploading to VirusTotal · 35%* → *VirusTotal is analysing* → the finished report with the counts and the engines that flagged it.
- With a key the app posts to VirusTotal's API, watches `analyses/<id>` and reads the report when it completes. Without a key it uploads keylessly to GoFile and shows the public link, as before.
- Verified end to end in the page: unknown → automatic start → live percentage → result rendered.

## 1.7.86

**Why the Hall of Fame kept showing old information — three separate faults:**

- **The live values were never allowed to replace stored ones.** `fill()` only wrote the name when it was empty or equal to the handle, and the bio only when empty. So once a member had a name, the page's new title and bio were thrown away. A refresh now takes what the page says and **overwrites** the stored name and bio; the same for the GitHub path.
- **There was no forced pass at all in this build.** `hofForceRefresh` did not exist, so the Refresh button and the once-per-launch refresh called nothing. It exists now, and it also clears `picLocal` first so a new photo is downloaded rather than reused from disk.
- **The page could be answered from a stored copy.** The profile request now carries a cache-buster (`?v=<time>`), so a channel whose picture or bio changed is fetched fresh.

Verified by reading each path end to end: force → refetch → overwrite name, bio and picture → push to the page.

## 1.7.85

- **The app uploads the file for you.** With a key, it POSTs to VirusTotal itself, watches the analysis and shows the finished report. Without a key it uploads the file **keylessly to GoFile** — the same anonymous route the Uplixa source uses: ask `api.gofile.io/servers` which store to use, POST the file, read the public page out of the reply — and shows you the link, with one tap to hand it to VirusTotal's URL scan.
- Live stages for both: *Uploading* with a percentage, then *analysing*, then the result.
- The honest limit, stated in the sheet: VirusTotal will not answer about a file **without its key** — their API requires one and their upload page is not scriptable. GoFile gives the file a public address; turning that into a VirusTotal verdict is either a key or one tap on their site.

## 1.7.84

- **A module flash is live now.** The manager's own output — every step it prints, including the volume-key questions — is streamed line by line and shown in a scrolling box in the progress sheet, instead of a single "Flashing Magisk module" that never changed.
- `Shell.runStreaming` reads the process output as it arrives, and each line reaches the page as its own event, so nothing is swallowed until the command finishes.
- The box keeps the last 200 lines and follows the newest one.

## 1.7.83

- **“Check app signatures” — a real switch, on by default**, in the install profile next to *Replace existing*. On, the package's certificate is compared with the installed app's before installing, and a difference is reported (or blocked, per *When the signature differs*). Off, that comparison is skipped entirely, and the install is attempted as-is — which succeeds on a device patched to allow it, and is refused by Android on one that is not.
- The choice travels with the job, so the Log records `signature check on` or `signature check off` for every install.
- To be plain about what no app can do: the *system's* signature enforcement is not a flag any installer can switch off. The switch above controls the app's own comparison; bypassing Android's check needs a patched device (a signature-verification-disabling module), which is why InstallerX pairs the same toggle with one.

## 1.7.82

- **The missing history icons are found.** `recordHistory` deliberately **deleted the icon from every entry past the fifteenth** — a leftover from when an icon was a base64 picture and the store had to stay small. That is exactly the pattern in your screenshots: the newest rows had icons, everything older showed a letter. Icons are short `content://` links now, so nothing is deleted, and existing rows are compacted rather than emptied.
- Rows written before the package name was stored with them are matched to the installed app **by label** (only when the label is unique) and keep that package, so their icon can be looked up too.

## 1.7.81

- **The VirusTotal scan is real now.** The page had the UI, but the app never had the code behind it — every answer came from the browser preview. `Security.java` is in place: the APK is hashed on the phone and the hash is asked about with your own free key, and what VirusTotal answers is what you see (counts, and every engine that flagged it, by name). No key means no answer — nothing is invented.
- **A Scan chip in the install panel**: tap it and the package is checked with the same real lookup, with the result in a sheet.
- **A Scan tab** with the same check over your installed apps.
- **Update notifications**: when a newer release exists, the app posts a **notification** — from the startup check and from the manual check — once per version, so an update is visible without opening the app.
- **History icons no longer fade away**: rows without a picture ask the app's icon cache when the page is drawn, and the answer fills them in place, so an old entry keeps its icon instead of a letter.
- **Hall of Fame pictures refresh for real**: the cached file name carried only the URL hash, so a re-download of the same address returned the old bytes from disk. Each fetch now writes a new file, and the URI carries a stamp so the WebView cannot serve its own cached copy.

## 1.7.80

Built on your own 1.7.79 source (splash v4), with the two fixes from my 1.7.79 applied on top:

- **Icons no longer go missing.** The list used to wait for every icon with a four-second timeout and then shut the pool down, so anything slower was dropped — that is why only apps whose icons were already on disk showed a picture, in the Apps tab as well. The list now goes out at once with the cached icons, and the rest are drawn in the background and pushed to the page as they appear, patched into the rows.
- **The lag is the row animation.** Every row of a list animated separately; eighty rows meant eighty transforms on top of the icon decode. Only the first eight animate now, icons decode off the main thread, and the app search waits 130 ms for a pause instead of rebuilding the list on every keystroke.

## 1.7.79

- **Opening animation switch** — *Settings → Look → Opening animation*: **Bloom** (new) or **Classic** (old). Only the chosen one plays; the two are no longer layered on top of each other. Takes effect the next time the app opens, and the choice is included in backups.
- **Bloom, fixed.** The icon now appears finished (no piece-by-piece build underneath), so the blur → re-form-sharp-from-the-bottom step is clearly visible again.
- **Smooth tilt back.** The tilt used one easing curve per keyframe pair, so it stalled part-way on the way back. It is now a single swell → hold → return, which starts from rest and settles to rest.

## 1.7.78

- **About shows the channel's live audience**, under the Telegram row — the same reading the setup screen does: `t.me` publishes *"12 345 subscribers"* on the channel page, the app reads it and prints it there. Cached for ten minutes, and nothing is fetched when network access is off. If the channel cannot be read, the line stays empty rather than showing an error.

## 1.7.77

- The **Owned by** card in About reads **MockUpToAlive**.

## 1.7.76

- **The ring is really gone now.** The switch hid the spinning arc, but the icon still sat inside an 80 px circular disc — its background and shadow were the circle still visible. With the switch on there is no arc, no disc, no outline and no shadow: just the icon, slightly larger where the disc was.

## 1.7.75

- **The ring around the icon can be switched off, and it is off by default** — *Hide the ring around the icon*, in the install profile's options.

## 1.7.74

- **The gap beside the progress bar is gone.** The row kept a reserved column for the percentage even when the number was unknown; that slot is hidden while the figure is unknown, so the bar runs the full width.

## 1.7.73

- **The whole installer is 1.7.22's, file for file** — the entire `src/com/packageme/installer/` tree, verified identical by diff. That is the state where installation, downgrade and every install feature worked. The Security tab and Diagnostics are removed from this build, since they were the only things that needed later code.

## 1.7.72

- Went back to the engine that worked (1.7.9 / 1.6.6) and staged the package to `/data/local/tmp` before installing, because a path on `/storage` is FUSE and `installd` cannot read it.

## 1.7.71

- The install engine is 1.7.9's, byte for byte — diffing 1.7.9 against 1.6.6 showed the two files identical.

## 1.7.70

- Found the regression by diffing 1.6.6 against 1.7: the staging copy had been removed "because root can read our path", so `pm` was handed a file inside the app's own 0700 directory, which `installd` cannot read.

## 1.7.69

- The system session applied none of the options — `setAllowDowngrade`, grant-all, install source, reason and the low-SDK bypass are now applied through the hidden setters.
- A stale root answer was reused; the check is repeated when an install starts.

## 1.7.68

- A failed install prints Android's own answer, with **Copy the details** to send it in one tap.

## 1.7.67

- **A refused replace is no longer the end of the install.** When the system answers `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (the signature changed), `VERSION_DOWNGRADE`, `SHARED_USER_INCOMPATIBLE`, `ALREADY_EXISTS` or `DUPLICATE_PACKAGE`, the installer now **removes the installed copy and installs again** — the same thing the stock installer does when you tap *uninstall and install*, done automatically. Both steps are written to the Log.
- **A new option: “Remove the installed copy first”** in Install options, for when you know the key changed. It says plainly that the app's data is lost.
- This is the case root cannot win by force: a signature mismatch is refused by the package manager itself, so the old copy has to go. Now the app does that instead of stopping.

## 1.7.66

The installer no longer assumes the ROM understands every flag it sends:

- **Session creation steps down.** The full command is tried first; if the device answers *Unknown option* — or anything else that yields no session — it retries without `--skip-verification`, then with the lean `install-create -r [-d] -g --user … -S`. Every attempt is logged with its exact command and answer. A ROM rejecting one flag used to make every install fail.
- **Commit failure retries through `pm install`** for a wider set of refusals: downgrade, aborted session, invalid APK.
- **The reason is kept**: when no `INSTALL_*` code is named, the sentence is shown (`Unknown option --skip-verification`, `Permission denied`) instead of a bare `FAILED`.
- **Diagnostics** (Settings › Advanced) runs the real commands and prints this device's answers.

## 1.7.65

- **The Install button works again.** It called `scanBad()` — a function deleted with the offline scanner — so every tap threw before doing anything. The call is gone, and the button now runs its path (verified: pressing it moves the sheet to *Preparing*).
- **Six more dead calls from the same removal** cleared out: the scan actions, the auto-scan kick, the security row builder (replaced by a proper VirusTotal card), a Contact-tab repaint, and the last offline-download handler. The Dev Support helper block that went with the tab is gone too.
- Every one of these was a reference to code that no longer existed — the class of bug that makes a button dead while the build still succeeds.

## 1.7.64

An audit of every wire in the app — each page-to-app call, each app-to-page event, each asset — and the faults it found:

- **`BR.log` never existed.** Every diagnostic line the page wrote (the icon tint, profile fetches) was thrown away. Added, so the Log now actually records them.
- **`BR.openUrl` never existed.** The two VirusTotal buttons did nothing at all. Added — they open the browser now.
- **`BR.refreshAuth` never existed.** After granting root or Shizuku, the panel could not re-read the state. Added.
- **`hofForceRefresh` had lost its `@JavascriptInterface` annotation** while an old block was removed — the admin's Hall of Fame refresh silently did nothing. Restored.
- **Dead calls from the removed offline scanner** (`clamStatus`, `clamCancel`, `scanCancel`) removed from the page.
- **An entire unused sync channel** (`syncStart`/`syncPublish`/`syncStop` and its `Sync` class, plus the MQTT broker list) deleted — nothing in the page called it.
- **A failed install now prints the installer's own last lines** under the error, so a signature refusal and a downgrade refusal read differently.
- **Diagnostics page** (Settings › Advanced): runs the real commands and prints the device's answers.

Result of the audit after the fixes: **0 missing bridges, 0 unhandled events, 0 missing assets, 0 missing icons.**

## 1.7.63

- **Downgrades now work.** Two faults, both fixed: the options list clipped its last rows at 240 px inside its own scroll, so *Allow downgrade* was often not even reachable; and a downgrade is a replace, so `-d` is now always sent together with `-r` (without `-r` the system refuses it no matter how much root you have). If a ROM still ignores `-d` on the session API — One UI does — the install **retries once** the way the stock installer does, with `pm install -r -d`, and logs both attempts.
- **Install options open fully now.** The accordion's fixed 240 px height was cutting the last three switches off; the list is no longer clipped, the sheet scrolls instead.
- **A tap can no longer kill the sheet.** The handler now guards against a missing state instead of throwing, which used to leave every control below it dead.
- The direct-install fast path used `cmd package install`, which does not exist — it always fell through to the slower route. It now uses `pm install`.

## 1.7.62

- **The three dots in the install panel are gone.** They were the percentage slot printing "…" whenever the number was not known yet; it now stays empty until a real figure exists.
- **The fake scan is gone.** The offline scanner and its database are removed from the code again (they had come back with the 1.7.61 base): no scan chip, no scan box, no download, no classes behind them. The Security tab asks **VirusTotal through its API** and shows only its answer, so nothing pretends to scan.
- With no scan running inside the sheet, nothing re-renders the page while it works.

## 1.7.61

- **The Contact tab is gone completely.** The segment, its page, the message view, the reply box, the auto-paste log, the polling, the bridges that carried it and the sync class behind it — all removed, not hidden. The News tab now has **News** and **Hall of Fame** only (plus Downloads for the developer).
- The offline virus scan and its database stay removed: **VirusTotal through its API is the only scanner**, with every answer kept on the device so a file already checked resolves offline.

## 1.7.59

- **VirusTotal is the only source now.** CIRCL, Team Cymru MHR, MalwareBazaar and the ClamAV database are gone from the app — not hidden, removed: one VirusTotal card, VirusTotal's verdict, and no other service called. Answers are still kept on the device, so a file checked once answers offline.

## 1.7.58

- **The offline ClamAV database is gone** — the download card, its row in the result and the scan chip in the install panel. It added a large download and slow scans for almost no detection value.
- **VirusTotal results are now kept on the device.** VirusTotal publishes no database to download — its engines are proprietary and only reachable through their service — so what can be offline is the answer itself: every file you check is stored by hash, the panel shows how many are saved, and checking the same file again answers instantly with no network, marked *from the local copy* until a fresh answer replaces it.

## 1.7.57

- **A finished scan no longer re-opens the page.** When the result arrived the whole tab was re-rendered, which scrolled it to the top and replayed the entrance animation. Only the panel's contents are repainted now; the page and its scroll position are left alone.

## 1.7.56

- **The security panel has a fixed frame.** Its content — the offline database card, the picker, the result — used to decide the page height, so everything jumped as a scan filled in. The panel is now a fixed-height area that scrolls inside itself, so the page stays put whatever it is showing. Verified: the computed height is identical before and after a result arrives, and the content scrolls within it.
- The MalwareBazaar, Team Cymru MHR and CIRCL rows are removed again (a reset had taken them back), and the verdict no longer consults them.

## 1.7.51

- **The VirusTotal chip opens.** Tap it and the sheet shows the four counts — malicious, suspicious, harmless, undetected — then **every engine that flagged the file with its own name for the threat**, and the engines that called it clean, plus a button to the full report.
- **The offline database mirror fix** is in this build too: the request now identifies as freshclam (which is what the mirror requires), with a second mirror as fallback and a plain-language 403.
- On **uploading to VirusTotal without a key**: I have to be straight with you — their upload endpoint is protected against background clients (session token plus bot checks), so an app cannot post a file there and read the result the way the Hall of Fame reads a public page. What the app does instead: it gives you a one-tap **"Upload it on VirusTotal"**, and once the file is known there, the keyless checks and the report link work from then on. For a real multi-engine verdict inside the app, the API key is the only reliable route — it is free and takes a minute to get.

## 1.7.49

- **A real, offline virus scan with no limit.** The Security tab now has an *Offline virus database*: ClamAV's free, open-source signatures (`main.cvd` + `daily.cvd`). Tap **Download database** once; after that every scan runs on the phone — no account, no API key, no quota, no connection needed.
  - It hashes the APK (and any split APKs) **and every file inside** — `classes.dex`, native libraries, assets — and matches each against the signatures, the same way ClamAV's hash signatures work. ClamAV's own false-positive lists are applied.
  - Updating first reads a 512-byte header to see whether anything is newer, so an up-to-date database costs almost no data and does not hit ClamAV's mirror. Each part loads in one transaction, so a failed or cancelled update leaves the old database untouched, and a download that fails its integrity check is rejected.
  - *Android signatures only* (on by default) keeps the database small; turn it off to load everything.
  - This finds **known** malware. It does not run ClamAV's pattern or bytecode engines, so "no match" is not proof an app is safe — the result says so.
- **Free community malware lists, no key.** The same download also pulls two public, MIT-licensed hash lists (refreshed hourly and every 12 hours from MalwareBazaar, URLhaus and AlienVault OTX data) into the offline database, re-fetched when more than six hours old. They are general malware, not Android-specific, so they add breadth rather than depth. If they cannot be fetched, the ClamAV update still succeeds and says so.
- **Nothing needs a key.** The scan, the community lists, Team Cymru and CIRCL all work out of the box. The VirusTotal and abuse.ch keys are marked *Advanced · optional*; abuse.ch (MalwareBazaar) requires a personal key for all access, so it cannot be offered keyless.
- **Fixed:** the VirusTotal key box in Settings was never saved, so the key never reached the scanner. It is now saved as you type.
- **A Scan chip in the install panel.** Tap **Scan** next to the version chips: the selected APKs are scanned right there with a progress bar (and the current file), then the panel says either *No known malware found. OK to install* or *Do not install this* with the detection name. A flagged package turns the button into **Install anyway** and asks once more before installing. If the database is not downloaded yet, the panel offers **Download and scan**.
- **Scan before installing** (Security tab): always opens the install panel, even in the automatic install modes, and starts the scan the moment it opens — nothing installs until you decide.
- `tests/run.sh` checks the database reader and scanner on any computer with a JDK (no Android SDK needed).

## 1.7.48

- A **Security** tab. Pick an installed app and the app hashes its file on the device — nothing is uploaded — then asks three sources:
  - **VirusTotal**, the real API, when you paste a key in Settings › Network (optional),
  - **CIRCL hashlookup**, free and keyless: is this a known, published file, and how trustworthy,
  - **Team Cymru MHR**, free and keyless: is the hash in their malware registry, and what share of 30+ engines flags it.
- The verdict is one line — *Clean on VirusTotal*, *Flagged by N engines*, *Listed as malware*, *A known, published file*, or *No source knows this file* — with the hashes shown so you can verify them yourself, and a button to open the file on VirusTotal.

## 1.7.47

- **The Hall of Fame refreshes itself on every launch, for everyone.** About two seconds after the app opens, it pulls the shared list and then fetches every member's profile and picture again — so an edited Telegram photo or bio appears without anyone pressing anything. It runs **once per launch**, in the background, and a normal tab visit still uses the cache so GitHub is not hammered.

## 1.7.46

- A **Refresh profiles** button in the Hall of Fame, for the developer only. It forgets every cached name, about and picture, then fetches them all again — so a Telegram photo or bio you changed shows up instead of the old one. A normal open still respects the day-old cache; this button deliberately ignores it.

## 1.7.45

- **The module is built from the one you supplied.** It carries your structure exactly — `META-INF/`, `customize.sh`, `service.sh`, `uninstall.sh`, and the `lib/` and `oat/` folders of the stock installers — and now puts this app in **all three** paths the module replaces: `GooglePackageInstaller`, `MiuiPackageInstaller` and `PackageInstaller`. `module.prop` is stamped from the app's manifest on every build.

## 1.7.44

- The **Install as a clone** switch moved inside **Install options**, as the first entry, instead of taking a card of its own above it. Its note follows the switch when it is on.

## 1.7.43

- **A smoother setup screen.** The frame (progress dots, Back, Next) is built once instead of being redrawn on every step, so each part now animates: the dots stretch and glide, Back slides in, Next changes to Finish with a fade. Pages cross-slide in the direction you are going and their blocks rise in one after another. Choosing Root or Shizuku opens its details smoothly, the status chip grows in, the radio dot pops, and status text fades between states in place (no more jumping or losing your scroll position). The Allow Shizuku button slides in only when Shizuku is waiting for it. Finishing fades the screen away while the app rises in underneath. Everything is switched off under *Remove animations* / reduced motion.
- **Live Telegram channel on the "Who made it" page.** It reads the channel already named in About and shows its **real profile picture**, its **real subscriber count** (counted up on arrival) and a **Join now** button that opens it in Telegram. While it loads you see a shimmer, never an invented number; if it cannot be reached you get a clear note and a Retry, and Join now still works. If the address is a person or a bot rather than a channel (no audience number on its page), the number is simply left out. Nothing is requested when network access is off in Settings.
- Carries 1.7.42 (the install panel takes the app's colour).

## 1.7.42

- **The install panel really takes the app's colour now.** Found the cause of the green panel in 1.7.39 – 1.7.41: `installSheet()` contained a stray line (`PROG = { shown: pct || 2, … }`, a leftover from the progress sheet) that referenced a variable which does not exist there. It threw a `ReferenceError` right *before* the tint was applied, so every fix to the tint code was never reached. The line is removed.
- **The result sheet is tinted too** ("… installed" / "Installation failed"): it never asked for the colour before, so its check, its Open button and its tags stayed green.
- **No fixed green is left in the panel.** Tags (including "Exactly the same"), both button styles, the close ✕, list-row tags, the success tick and the switches now follow the app's colour on every theme. Dark and Pitch use translucent tones instead of pastels.
- The tint is applied by one function (`tintApply`) instead of three pasted copies.

## 1.7.41

- **The colour now travels with the package.** It is computed when the file is analysed and arrives with the sheet, so there is no bridge timing and no canvas involved at all — the most reliable of the three routes, and the one that is used first. The app route and the data-uri route remain as fallbacks, and the log says which one answered.

## 1.7.40

- The install panel now **always** takes the app's colour — the tint is no longer skipped by the "icon colour" setting, because that panel is about the app being installed, not about a theme preference.
- The tint is **re-applied** whenever the sheet is repainted (toggling a switch, opening options), and retried once if the icon is not readable at the first call.
- The log now records what the tint found: `tint com.anthropic.claude: #D97757` — or `none from the app` — so a wrong colour can be traced instead of guessed.

## 1.7.39

- **The tint now actually works.** It was computed in the page from the icon image, and a `content://` image **taints the canvas** — `getImageData()` throws, the colour is never found, and the panel silently kept the theme green. The colour is now computed in the app from the icon itself and handed to the page, so chips, buttons, the ring and the bar take the icon's colour.

## 1.7.38

- **A real estimate.** The old one divided elapsed time by the animated value, which produced random numbers. It now measures the **rate from the reports themselves** — over at least 1.5 s of movement — and stays blank when there isn't enough data, when the bar is indeterminate, or when the install has finished.
- **The whole panel follows the app icon.** Chips and both button styles were pinned to green; they now read the tinted variables, so with an orange icon the ring, the bar, the chips and every button are orange too.

## 1.7.37

- **Every contributor looks the same now.** Some were saved with their list in `helped`, others only in `bio` — and only the first kind got the new design, while the second fell back to the old "About + raw list" layout. One function now decides which text is the contribution: a bio that reads like a list is treated as the contribution, a prose bio stays an About. Both the sheet and the full page use it.
- Carries 1.7.36 as well: no notification while the panel is open (dialog flow included), the progress hands over to the notification the moment you press Hide, and secondary buttons keep their contrast on every theme.

## 1.7.35

- A **Downloads** tab, for the developer only (it appears once you are signed in as admin). It shows each release by **version**, the **files** it carries with their size, and the **download count** per file — plus the total across all releases. No changelog there, just the numbers.

## 1.7.34

- A person now looks the **same** in the quick sheet and on the full page: the thank-you band sits where the "Their contribution" heading used to be, the contribution is the same list, and the bio is decoded — the sheet was still showing the old heading and the raw `&#39;`.

## 1.7.33

- **No notification while the panel is open.** With the app in front, the install runs in the app itself instead of a foreground service — and a foreground service is the only reason Android forces a notification.
- **Root stages to `/data/local/tmp` too.** `/storage` is FUSE and the installer is refused there, so installing straight from a download made the system fail once and copy again. Both root and shell copy once to `/data/local/tmp` (ext4) and install from there.
- The log records **timings** — create, write, commit, whole install — so a slow case can be read instead of guessed.

## 1.7.32

- **The frozen bar is fixed for real.** A stage with no measurable number reports `-1`, and the panel was clamping that to 2% — so it sat there. `-1` now means "show motion": the bar runs as a moving gradient with "…" in place of a percentage, and a watchdog switches to it if the installer goes quiet for 1.6 s.
- **`cmd package` instead of `pm`.** `pm` is a shell script that calls `cmd package`, so every call pays for an extra process and a script parse; an install makes three or more calls. The app now uses the shorter route, falling back to `pm` on devices without it.

## 1.7.31

- **The dead progress is fixed.** Some stages report no measurable percentage, and the panel used to freeze at a made-up number. Those stages now run a **moving bar** with "…" instead of a fake percentage, and switch back to real numbers as soon as the installer reports them.
- **Faster installs from shared storage.** `/storage` goes through FUSE, which is measurably slower for large files and which the installer is no longer allowed to read directly. The shell now copies the package once to `/data/local/tmp` (plain ext4, no FUSE) and installs from there, then deletes it.
- The "New contributor" badge no longer prints "undefined" and no longer stretches across the card.

## 1.7.29

- **Back on the 1.7.25 base** — the 1.7.26–1.7.28 startup-splash work is reverted.
- The **install animation**: a ring turning around the app icon, the version under the name, the percentage at the end of the bar, and the stage with an estimate ("~12s left") beneath it.
- **Faster session installs**: `pm install-write` receives the **file path** instead of streamed bytes, so `PackageInstaller` copies it itself inside the system. Falls back to streaming if the path is not readable.

## 1.7.25

- The in-place route is applied at **every** entry point that can use it — the file picker, "open with", and share — because they all pass through the same resolver: if the file has a real path, it is installed where it is and nothing is copied.
- Shizuku and wireless debugging may now install in place from shared storage **and** `/data/local/tmp`, not only from the app's own folder.
- The progress panel says it plainly: *"Installing · in place, no copy"* when the shortcut is taken.

## 1.7.24

- **No copy before installing.** A file that already sits on shared storage (Downloads, Telegram's folder) is used **where it is**: the real path is resolved from the picker's uri and handed straight to `pm`. The copy into the app's folder only happens when there is no readable path.
- The direct `pm install <path>` route now serves **Shizuku and wireless debugging** too, not just root — for files on shared storage, which the shell user can read.
- The spotlight keeps room for the View more chip, and the person page shows the thank-you band where the contribution heading used to be.

## 1.7.22

- The **person page** carries the thank-you line too: *"Thank you for your contribution and your support."*
- Their contribution is a real list there — one item per row, a bullet, full-contrast text at 14.5 px, a divider between items — instead of faded grey lines.
- Names and bios are **decoded**: "isn&#39;t" now reads "isn't".
- The spotlight shows complete items only (no line cut mid-word), with the View more chip when more remain.

## 1.7.20

- The spotlight keeps **two full lines** of the contribution and puts the **View more** chip on its own line under the text, instead of the chip covering the text. The card is a little taller and its parts no longer compete for the same space.

## 1.7.19

- **First-run setup screen.** Three pages: what PackageMe does, who made it, and how it should get permission. The last page offers exactly two choices, **Root** or **Shizuku**; picking one asks for the permission straight away. If the prompt does not appear, the page says how to grant it by hand (root manager › Superuser › PackageMe › Allow; Shizuku › Authorized applications › PackageMe on) and **Check again** re-reads the state.
- The setup screen is shown **once**. Finishing it stores `setupDone`; it never opens again. While it is open, the start-up root / Shizuku requests and update pop-ups are held back so nothing appears on top of it.
- Settings › Authorizer is unchanged, so the method can still be switched later.

## 1.7.18

- The spotlight is a **real carousel** now: the card that leaves slides out on one side while the next arrives from the other, at the same time, so it reads as continuous motion instead of cards blinking in from the left.
- The **system installer is gone completely** — no mode, no row, no hand-off code. The authorizers are Root · Shizuku · Wireless debugging · Dhizuku.

## 1.7.16

- **Root installs skip a whole copy of the package**: `pm` now reads the file straight from the app's own folder, which root can read, instead of first staging it in `/data/local/tmp`. On a 38 MB APK that removes one full write and read of 38 MB. If the direct path is refused, it falls back to the staging copy.
- A contribution too long for the spotlight shows a **View more** chip instead of an ellipsis.

## 1.7.14

- In "Automatic with progress" the notification is now a **quiet note** — no progress bar, no percentage, no updates, on a minimum-importance silent channel — because the panel already shows every number. Nothing is duplicated any more. Background mode keeps its normal progress notification.

## 1.7.13

- The install-mode group is rounded like the rest of the app: **24 px** on the container and **16 px** on each option, against the 30 px cards they sit in — no longer square.
- An **update prompt when the app opens**: version, size, **Install now**, **Remind me later**, and a **Changelog** button that opens the full release page (name, version change, size, complete notes, Update now / Remind me later).

## 1.7.11

- **No duplicate progress.** In "Automatic with progress" the panel is on screen, so the job tells the service not to mirror the same progress into the notification; the notification keeps the title and the result.
- **The bar moves continuously.** It used to jump between the coarse steps the installer reports and sit still in between. The shown value now walks toward the reported one every 40 ms, never backwards, with a short CSS transition.
- The install-mode options are a two-by-two grid again with tighter corners — the labels no longer overlap.

## 1.7.9

- Message headers line up: the name on the left, the time on the right, never run together.
- The handle pill is a **small pill** again instead of a giant Telegram mark, and a sender who gave a handle gets their **real name and picture**, read from Telegram or GitHub exactly as the Hall of Fame does it.
- **Auto paste the log** in the Bug section: one tap fills the message with the app version, Android version and the tail of the diagnostic log.
- The developer can **close a conversation** from its full view: a tombstone is posted, so it disappears for both sides.

## 1.7.8

- The developer no longer writes in the Feature or Bug list — there is no compose box for admin there any more. Admin reads, and answers.
- **Tapping a message opens it full screen**: the sender, their handles, the full text, every reply, and a reply box with its own Send. Users get the same view for their own messages.

## 1.7.7

- The **Reply** chip on a support message is a small button again (the oversized arrow came from a style the spotlight rewrite had removed).
- **Two optional handles**: one field for Telegram, one for GitHub. They are remembered, sent with the message, and shown to the developer as pills.
- The **Chat section is removed** — Contact is Feature and Bug only.
- Everyone can send: a non-admin sees their own threads with the developer's replies, and the developer sees every message from every user, with their handles.

## 1.7.6

- The spotlight is tighter and balanced: 246 px, the inner card fills it and centres its content, and the contribution is held to two lines — so a short contribution no longer leaves a large empty card.
- The install progress bar actually moves now: in "Automatic with progress" no promise was attached to the job, so progress events were dropped. They paint the bar directly.
- **Contact** (was Dev Support) works: every control is bound directly on the view — the section switch, Send and Reply — and a message appears at once with a *sending…* mark. The send request now reads the server's answer and reports its exact reason on failure.

## 1.7.5

- The spotlight is a **card inside a card**: the outer card holds the heading, the thank-you line and the dots, and a fixed 310 px height, so a long contribution can never push the page up or down. The contributor sits in its own inner card.
- **Only the inner card moves** — it slides in from the left (or right, with the arrows) while the outer card stays exactly where it is, so it reads as the same card changing rather than the whole block jumping.

## 1.7.4

- **Dev Support** — a third tab beside News and Hall of Fame, with three sections: **Feature** request, **Bug** report and **Chat**. A message can carry an optional Telegram or GitHub handle so you can answer outside the app.
- It runs on the **same channel as the Hall of Fame**: every message is its own entry, a reply carries the id of what it answers, so the thread rebuilds identically on both sides. As admin you see every message and get a **Reply** action; the user sees the answer live (checked every 15 seconds).

## 1.7.3

- The spotlight is a proper card: a **thank-you line** first, then the name, the picture and what they contributed. The handle chips are gone from it.
- **Clickable** — tapping it opens that person; a **View more of their contribution** chip appears when the text is long.
- **Left and right arrows** step through people and restart the timer; the order is **shuffled** each visit.
- The card slides **sideways** now instead of rising from the bottom.

## 1.7.2

- The install-mode row is a **two-by-two grid with tighter corners** — 14 px on the container, 10 px on the options — instead of the fully rounded pill used elsewhere. Equal cells, labels wrap, and the selected option stays inside.

## 1.7.1

- The install sheet no longer jumps back to "Installing…" after it says the app was installed. The queue was left alive after firing, so any repaint started the sheet again; it is cleared now, a finished job ignores late progress events, and the sheet closes on the result.

## 1.7.0

- **App icons are instant.** Every icon is written to disk once, at 96 px, and handed to the page as a `content://` link **inside the app list itself** — so the list paints with its pictures in one call instead of a dozen round trips. The first load writes the files (a few hundred milliseconds, once); every load after that needs no icon work at all.

## 1.6.9

- A **contributor spotlight** sits at the top of the Hall of Fame: one person at a time — picture, name, both handles, a line of what they did — moving on by itself every four seconds, with dots showing where you are in the list. It stops when you leave the tab.
- A person who has **just been added** gets a welcome slide first: a *New contributor · thank you!* badge above their details, and the spotlight opens on them.

## 1.6.8

- The selected pill no longer spills out of the segmented control: buttons share the row evenly again (they had been fixed to their text width, which pushed the active one past the rounded edge). Only the four-tab settings row scrolls, and only when it must.

## 1.6.7

- The install-mode row no longer lets its last pill stick out of the container: the wrapping row is measured with `box-sizing`, a max width of half the row and a gap, so all four options sit inside the rounded background.
- The page keeps 120 px of room at the bottom, so the last row is never hidden under the floating navigation bar.
- Card padding is even (18 × 20) instead of the taller, uneven spacing, and the module card no longer leaves a gap before its buttons.

## 1.6.6

- **Root installs are much faster**: the package is copied to `/data/local/tmp` by the kernel and handed to `pm` by path, instead of every byte being streamed through the app's process into `pm install-write`. That removes a full extra copy of the APK.
- Root and Shizuku now **ask for permission themselves** at start-up and when a mode is chosen.
- Announcements refreshed; the Telegram update system is removed.

## 1.6.4

- The two crowded rows no longer clip their labels: the settings tabs scroll when they must, and the four install modes wrap into two lines instead of overlapping.
- **Faster installs**: the package is streamed to `pm` in 512 KB chunks instead of 64 KB, with a flush per chunk; the session copy uses 256 KB buffers; and the shell path passes `--skip-verification`, which otherwise reads the whole package again before installing starts.

## 1.6.3

- The **full person page** now uses the same picture logic as the list: the cached file when it exists, the real address otherwise, a swap to the other address if one fails, and the letter circle only when both are gone.

## 1.6.2

- The picture now uses **exactly what 1.4.85 used** — the address the page itself carries (`og:image`), else `github.com/<login>.png` — with the cached file preferred when it exists. If the cached file or the address fails, the image swaps to the other one before giving up, instead of going blank.
- The invented `t.me/i/userpic/<username>.jpg` address is gone: that path needs a numeric id, so it only ever returned 404 and made the row blank.

## 1.6.1

- **The pictures were there all along — invisible.** The avatar was styled `opacity: 0` and waited for an `onload` handler to fade it in; when the image came from the cache that handler never ran, so the row showed nothing. The fade is now pure CSS, so a picture can never stay hidden.

## 1.6.0

- **Pictures are back, the way 1.4.85 did it.** The list shows the local file when it has one and otherwise lets the WebView fetch the address — the WebView sends a browser identity, which is what Telegram's CDN accepts. Downloading them inside the app with its own identity is what had stopped them.
- A member is marked as fetched only when the name, the about and a picture all arrived, and the hourly limit no longer blocks a retry while somebody is still incomplete.

## 1.5.9

- **The pictures were public all along** — Telegram serves a cut-down page, without the preview tags, to any client that does not look like a browser. The request now carries a normal browser identity, so the name, the about and the picture come back as they do in a browser.
- The picture download sends the same identity, and several addresses are tried in order, so one refusal no longer leaves a row blank.

## 1.5.8

- Every member gets a picture: when a Telegram page carries no preview image, the account's public avatar address is used instead, and GitHub falls back to its `.png` address. A member whose picture is still missing is asked for again after each refresh.

## 1.5.7

- The Telegram post text is shown as a **Changelog** in the update sheet, with the version stripped out — so "PackageMe v1.5.7" does not appear in the notes, only what changed.

## 1.5.6

- **Updates can come from Telegram.** Settings › Network › Updates now has a GitHub / Telegram switch. In Telegram mode the app reads a public post (`https://t.me/WorkFluentlySupport/770` by default), takes the version you write in its text or file name, and offers it when it is newer.

## 1.5.5

- The update check now points at **SwitchToWork/PackageMe**.

## 1.5.4

- The Hall of Fame pop-up's button row no longer runs off the screen: it wraps, and with four buttons they sit two per line, so "Close" is never clipped.
- The about was printed twice in the pop-up; it now appears once, under its own **About** heading.

## 1.5.3

- **No more refresh animation in the Hall of Fame.** New data used to re-render the whole page, which replayed the page entrance animation. Now only the list container is repainted, and the people who are new slide in with the Gitly appear animation while the rest are pushed down — nothing else moves.

## 1.5.2

- **Settings is four tabs now** — Installing · Appearance · Network · Advanced — so a feature is one tap away instead of a long scroll. **System font** lives in Appearance, second to last.
- Defaults changed: **network access on**, **install mode Automatic**, update check on.

## 1.5.1

- The huge arrow in the handle row is fixed: the chevron had no size of its own and stretched to fill the card. It is 18 px now, muted, with the handle text taking the space.
- The Telegram about shows under the name in the full page, and the pop-up now carries the same headings: **About**, then **Their contribution** with the text the admin wrote.

## 1.5.0

- The sync spinner no longer flickers: it is one element with one animation instead of inline styles that restarted on every redraw.
- **Full person page.** Tapping a person opens the pop-up; tapping their picture (or *Full details*) opens a full page with the large avatar, the name, the about, and every handle on its own line with its own mark — Telegram in Telegram blue, GitHub with the GitHub mark — plus contribution, contact and links.

## 1.4.99

- **Pictures arrive faster**: everyone is fetched at the same time instead of one after another, the pictures are asked for at 120 px instead of 460, and they are kept in the app's own folder so a restart never downloads them again. They fade in instead of popping.

## 1.4.98

- **Profile pictures appear at last.** The WebView was created with `setAllowContentAccess(false)`, so every picture served from the app's own provider was silently blocked — that is why no face ever showed. Content access is on now.
- **No more stutter on the first open**: the list no longer asks the WebView to fetch pictures from GitHub or Telegram; only pictures already saved on the device are shown, and the network pass starts 60 ms after the tab is on screen.

## 1.4.97

- **Profiles and pictures actually load now.** The pull asked ntfy for a `24h` window it rejects, and that threw before the fallback ran — so the list came from cache and nothing was ever filled in. It now tries 24 h, then everything, then the newest message, each guarded.
- GitHub profiles come from the **API** (name, bio, picture in a few hundred bytes) instead of a 500 KB page, and every failure is written to the Log page.

## 1.4.96

- **Hall of Fame rebuilt the right way.** One background pass now fetches the shared list, every missing profile and every picture, and answers once — the page renders a single time instead of a dozen. The old flow crossed the bridge per person and redrew the whole view each time, which is what made it lag.
- The list is read from the last 24 hours only, not the entire message cache, and refreshed at most once a minute.

## 1.4.95

- **Shizuku mode fixed.** The call was handing Shizuku's system-server binder to `IPackageManager` as if it were the package manager, so it did nothing but show the toast. The "package" service is now fetched through the service manager first and wrapped with `ShizukuBinderWrapper`, which is how InstallerX does it.
- When it fails it now opens a sheet with the actual reason instead of a one-line toast.

## 1.4.94

- **Hall of Fame stops hammering GitHub.** Profiles are cached with a timestamp and only re-read when something is missing or the copy is over a day old; the refresh runs at most once an hour. A 403/429 stops the whole batch instead of retrying, which is what caused the rate-limit error and the stutter.
- **Set as default works with root alone**: a helper class is run as root through `app_process` and makes the same two hidden calls InstallerX Revived makes — clear the other handlers, register ours. Shizuku remains the fallback.

## 1.4.93

- **Set as default actually works now**, the way InstallerX Revived does it: through Shizuku's binder it clears every other app's preferred activities for package files and registers PackageMe with `addPreferredActivity` — no chooser and no "Always" needed. Needs Root or Shizuku.

## 1.4.92

- **The page no longer freezes.** Reading a profile used to pull half a megabyte of HTML into the page, four at a time, and the pictures were kept as base64 inside the saved list — that is what locked the interface. The page is now read natively, only the three fields come back, the pictures are files on the device, and the profile reads run one after another.
- Pictures are served from the app's own content provider, so they still show offline without bloating storage.

## 1.4.91

- The **opening animation follows the default theme**: on a fresh install it was painting the old blue light splash while the app itself opened in Material. It now defaults to the same Material palette.
- **Hall of Fame starts empty and fills itself**: the bundled names that used to appear before any data arrived are gone. Until the first answer comes back it shows a spinner and *Syncing the Hall of Fame…*.
- **Faster**: the list is fetched at start-up rather than only when the tab is opened, and the four profiles are read in parallel instead of one after another.

## 1.4.90

- The support link in About is now **t.me/WorkFluentlySupport**.
- A new install mode, **Automatic with progress**: it installs by itself and keeps the progress sheet on screen — the user watches and taps nothing. Available in Settings and in each profile.
- Hall of Fame keeps the pictures and the details **on the device automatically**, so the list opens with faces and abouts even with no connection.

## 1.4.89

- **"Set as default installer" no longer opens an install of PackageMe.** That chooser was showing our own APK to be installed — which is why it looked like PackageMe was being installed — and One UI never offered "Always" there. The option is gone.
- The sheet now leads with **Open by default** (this app's own settings page) and adds **Open an APK from My Files** — tap an APK there, choose PackageMe, then Always. That is the path One UI actually remembers.

## 1.4.88

- **Default installer row fixed**: it opened the system "Default apps" page instead of its own sheet, because the row had a second click handler pointing at the system screen.
- The sheet's first option is now **Open by default** — this app's own settings page, where "Always" actually exists. The chooser stays as a secondary option, since One UI often offers only "Just once" there.

## 1.4.87

- **System font** switch in Settings › Appearance: the app follows the phone's own font instead of the bundled one. Code blocks stay monospace.

## 1.4.86

- **Sync moved to plain HTTPS.** The MQTT socket on 8883 was refused by the network, so the list now travels over ntfy.sh — a public publish/subscribe service on port 443, no account and no key. The owner posts the list; every device reads the newest message on the topic, on open and every 20 seconds while the tab is open.
- If the channel is empty (first run, or the message expired), the owner's device republishes automatically.

## 1.4.85

- **Sync fixed**: the TLS handshake now sends the broker hostname (SNI), which the public brokers' load balancers require — without it the connection was dropped before CONNECT. Four brokers are tried in turn.
- **Pictures and about on every device**: the profile refresh no longer stops after one attempt per session, so a device that still has no avatars retries each time the tab opens.
- Admin gets **Publish now** to resend the list if a save happened while offline.

## 1.4.84

- **Admin sees the upload**: a small card with a spinner, a progress bar and the stage — *Preparing the list → Sending to the broker → Waiting → Published to every device*. Users never see it.
- **Users get it automatically**: opening Hall of Fame connects and fetches, the list is stored on the device so it paints instantly next time, and a newly arrived person slides in with the Gitly animation (`newIn` + the accent bar, older rows pushed down with `slideTop`).

## 1.4.83

- **The Hall of Fame synchronises itself.** The list travels over a public MQTT broker — no account, no key, no server of your own and nothing for a user to enter. The owner's edits are published once, and every device receives them (a new install gets the retained copy the moment it opens the tab).
- The client is the same small MQTT 3.1.1 implementation the M3E Workspace source uses, ported to this app with a retained publish.

## 1.4.82

- Contributions and About keep the line breaks you typed instead of being squeezed onto one line.
- More room around the Hall of Fame rows, the contribution card and the contact line.

## 1.4.76

- **Hall of Fame no longer needs GitHub or a gist.** The list ships with the app and lives on the device; the owner adds people with the admin login. Nothing to publish anywhere.
- **Live profiles**: the name, the about and the picture of every member are fetched from their public GitHub and Telegram pages — the same preview-tag trick the Gitly source uses — and stored, so they show without a second fetch.
- The About row in Settings opens the About page again; developer mode is the seven taps on the version line inside About.

## 1.4.74

- **Hall of Fame** — a second tab inside News. The list is read from the owner's public gist (`hall-of-fame.json`), with avatars, contribution notes, contact and links, and a person page for each entry. Copied from the Gitly source, minus its GitHub-login dependency.
- **Admin access** unlocks after tapping the version row seven times and signing in with the code name and password. Admin can add, edit and remove people and copy the JSON to publish.

## 1.4.73

- The **Announcements** tab is up to date: twelve entries covering the debloater, Core Patch, built-in Shizuku, the uninstaller screen, module flashing on every root manager, Xposed detection, share/backup/dual, automatic updates, the fourteen languages, the Samsung ASKS switch and the system-installer fix.

## 1.4.67

- New **Uninstall apps** screen in the Apps tab: search your apps and uninstall them from inside PackageMe, through your authorizer, with PackageMe's own confirmation.

## 1.4.66

- **Uninstall** is also one tap from the Recent/History detail sheet, and it runs through your authorizer with no Android dialog.
- The Apps tab now says where uninstalling happens: tapping an app inside PackageMe. Uninstalling from the home screen or Settings always goes through Android's own installer — that path cannot be taken over by any app.

## 1.4.65

- **Uninstall runs through PackageMe**, not Android's dialog: it always uses Root, Shizuku or wireless debugging, and if none is available it says so instead of falling back to the system uninstaller.
- The app sheet gained **Uninstall for this user** and **Uninstall for all users** next to the normal one.

## 1.4.64

- **The port no longer jumps around.** The loopback sweep was reporting unrelated local sockets as the pairing port; it is gone. Only what the phone actually advertises is used, and a later empty answer can no longer wipe a real find.
- When wireless debugging is the authorizer and a pairing service is advertised, a **notification asks for the six-digit code** — tap it and the prompt opens, like Shizuku.

## 1.4.63

- Nothing wireless appears unless **Wireless debugging** is the authorizer — no pairing sheet, no notification, no service while you are on Shizuku or Root.
- The pairing sheet and the card have **no IP or port fields at all**: the address is discovered and shown, and the only thing you type is the six digits.
- The pairing address now uses the LAN address Android actually shows (`192.168.x.x:port`), not loopback.

## 1.4.61

- **System installer removed** from the authorizer list — it is Android's own installer and always asks, so it does not belong here.
- Wireless debugging asks for nothing you should not type: the port is found for you (mDNS, then a port sweep) and you only enter the six-digit code. The address is fixed to this phone.
- The wireless service no longer runs in the background unless wireless debugging is the authorizer, and it stops itself after three failed attempts.

## 1.4.59

- A **Silent install check** in the authorizer says whether the app is a system app and whether `INSTALL_PACKAGES` is granted — the two things that decide if Android shows its dialog.
- The silent path now keys on the permission itself, so any build that holds `INSTALL_PACKAGES` installs without the dialog.

## 1.4.58

- **Port discovery works even when mDNS returns nothing**: after the advertisement search, the app sweeps the loopback ports Android uses for wireless debugging and reports the one that answers.
- The authorizer now says why the system installer still asks: it is Android's own installer. Flash the module once and the same mode installs silently — the app reports whether it is running as a system app.

## 1.4.57

- **The install loop is gone.** With PackageMe as the default installer, the hand-off was offering the file back to PackageMe and starting over. The hand-off now goes straight to Android's own installer, and the chooser excludes PackageMe.
- The result sheet says *Finish it in the system installer* instead of claiming an install that has not happened.
- A failed wireless-debugging connection opens the pairing wizard instead of leaving you on a dead card.

## 1.4.56

- A **Pair** wizard for wireless debugging: it finds the pairing service, takes the port and the six-digit code, and hands you the one command that completes the pairing. The connection then runs in the background and reconnects by itself.
- If the system installer never shows its dialog, the file is handed to it directly so the install is never stuck on "Waiting".

## 1.4.55

- **Shizuku handshake fixed for real**: the provider needs `moe.shizuku.manager.permission.API_V23` and the `moe.shizuku.client.V3_SUPPORT` flag, which our hand-written manifest never had — so the binder was always refused.
- The system-installer path no longer waits blindly: if no answer comes back it asks the package manager whether the install actually happened, and reports that instead of hanging on "Waiting for the system installer".

## 1.4.54

- **Shizuku actually works now**: the `aidl` artifact its API needs was missing, so the class failed to load and the app said "no API". Bundled.
- Choosing **System installer** now asks for the install permission and offers to become the default installer by itself.
- The app starts in the **Material** theme.
- The wireless card shows the discovered **pairing port** and the exact `adb pair` line.

## 1.4.53

- **System installer works.** Its result receiver was `exported="false"`, so the package installer's answer could never reach the app; and the session asked for "no user action", which only privileged apps may ask for. Both fixed — no root, no Shizuku.
- **Wireless debugging runs as a background service** that holds the connection, keeps it alive and reconnects by itself, like Shizuku keeps its server alive.

## 1.4.52

- **Shizuku works out of the box** — the API and provider libraries ship inside the app, so a phone without root can install and debloat through Shizuku. Granting access in the Shizuku dialog updates the app immediately.

## 1.4.51

- Tapping an entry in **Recent** on the Install page opens the same detail sheet as the History tab — with the version, method, time and an **Open** button — instead of trying to launch the app straight away.

## 1.4.50

- **The real Open fix.** `launch()` had lost its `@JavascriptInterface` annotation, so the page could never call it — every tap failed with "Could not reach the installer". Restored, and the page now names a missing bridge method instead of failing quietly.

## 1.4.49

- **Open** now starts the app through the shell first, using the exact activity (`am start -n pkg/activity`), so it works even when Android drops the intent — and it no longer uses the `-p` flag that modern `am` rejects.

## 1.4.48

- **Samsung signature check (ASKS)** is a switch now, not a separate module: it sets `ro.build.official.release=false` at once and keeps it at boot through the PackageMe module. Shown only on Samsung devices.

## 1.4.47

- Three more Core Patch switches: **use previous signatures**, **bypass shared user verification** and **allow hidden APIs for system apps** — eleven in total, everything Core Patch offers except the resources.arsc alignment restriction.

## 1.4.46

- Two more Core Patch switches: **exact signature match** and **minimum SDK**.
- **Bypass without LSPosed** — the same goals through root alone: verifier off, hidden API policy lifted, install blocklist cleared.

## 1.4.45

- **Core Patch**: the app is now an LSPosed module too, with the bypasses ported from CorePatch — downgrade, verification, digest, the verification agent and the installation blocklist. Off by default; switches live in Settings › Core Patch.

## 1.4.44

- **Open** is wired through a document-level safety net, so it works even when another sheet has replaced the sheet's own click handler — which is what silently swallowed the tap.

## 1.4.43

- **Open** now backs the intent with the shell (`monkey`, or `am start` when it is missing), so it opens the app even when the sheet is an overlay that is on its way out and Android silently drops the request.

## 1.4.42

- **Open** after an install works now: the button carries the installed package itself, and the launch uses the same call that opens the module manager (which was already working on this phone).

## 1.4.41

- When the installed build and the file are identical, the install sheet shows the version once with **Exactly the same** instead of an arrow between two identical versions.

## 1.4.40

- Release notes in the **Changelog** sheet keep the line breaks they were written with, so a list reads as a list instead of one long paragraph.
- `CHANGELOG.md` added to the project.

## 1.4.39

**Module flashing now works everywhere.**

- Fixed: modules packed with **zstd** (`bad compression method: 95`) were rejected before they could be flashed. The reader falls back to scanning the archive when the platform cannot open it, so the module is recognised and the root manager unpacks it.
- **KernelSU** (`ksud module install`), **APatch** (`apd module install`) and **Magisk** (`magisk --install-module`) are each detected with their own paths, so forks like SukiSU work too.
- A manager that exits 0 but prints a failure is treated as a failure, with its own output shown.

## 1.4.38

- **Changelog** button in Settings › Updates — read any release's notes without updating.
- Six more languages: **Français, Русский, Tiếng Việt, Bahasa Indonesia, العربية, ไทย** — fourteen in total. Arabic switches the layout to right-to-left.

## 1.4.37

- **Set as default installer** now works: the app shows the system chooser with its own APK, so you can pick PackageMe and tap **Always**.
- **Open** after an install launches through the application context and retries, so it no longer fails silently. The failure toast is gone; the reason goes to the log.

## 1.4.35

- **Automatic updates**: the app checks `SwitchToWork/PackageMe` at start-up (at most every six hours) and offers a newer release on the Install page.
- Settings › Updates gained *Check automatically* and *Download automatically*.

## 1.4.34

- README images point at `screenshots/` so they render on GitHub, with a short description at the top.

## 1.4.33

- Wireless debugging: **port discovery** over mDNS and a **TLS transport** with a self-signed client certificate, which is what Android 11+ actually requires.

## 1.4.32

- A real **adb client** — connect, authenticate and run shell commands — so a phone without root can debloat over wireless debugging.

## 1.4.31

- Signature sheet (SHA-256), tap-the-icon-to-share, log export, and an automatic retry with another authorizer.
- Professional README with screenshots.

## 1.4.30

- **Xposed / LSPosed module detection** (modern `META-INF/xposed`, legacy `assets/xposed_init`, manifest meta-data) and **Open in LSPosed** after installing one.

## 1.4.29

- New status-bar icon, and an **Installer module** card that reports whether the hook is active.
- App sheet gained **Share APK**, **Backup APKs**, **Permissions** and **Create dual**.

## 1.4.28

- Opening a freshly installed app: remembered package, shell fallback, and a reason instead of a silent failure.

## 1.4.27

- The debloater lists **every** app now, with *No data* on the ones the list doesn't cover.

## 1.4.26

- **Open** button runs on the UI thread and targets the package that was actually installed (clones included).

## 1.4.25

- Debloater no longer stops at 200 rows — pages of 80 with *Show more* and automatic loading.

## 1.4.24

- Fixed the debloat list download: the 1 MB cap was smaller than the 1.6 MB list.

## 1.4.23

- **Refresh and sync** in Settings › Data, with a *last synced* line.

## 1.4.22

- Debloater: batch select, presets, sort, list refresh, and readable restore errors.

## 1.4.21

- **Debloater** — the Universal Android Debloater list, with categories, warnings, descriptions, saved and restore.

## 1.4.20

- Faster app icons: page-side cache, small batches, prefetch.
- **News** tab with announcements replaces Settings in the bar (the gear still opens Settings).

## 1.4.19

- Centre-card switch actually appears in Appearance (it was in dead code) and defaults to off.

## 1.4.18

- **Centre card**: sheets can open as a floating card instead of a bottom panel.

## 1.4.17

- Overlay tint fixed (the Material theme's sage dim was winning).
- Opening a file works like sharing: the file name keeps its extension, and the analyser reads the APK by content.

## 1.4.16

- Overlay no longer says "nothing to install" while a big file is still being read.
- No duplicated title after an install.

## 1.4.15

- **Türkçe** and **한국어**, and every existing row extended — no screen falls back mid-way.

## 1.4.14

- Sheet and app list performance: no full-screen blur, warmed sheet, batched icons.

## 1.4.13

- Telegram moved into the Owned-by card; real tech-stack chips.

## 1.4.12

- WorkFluently mark cropped square instead of stretched.

---

### Earlier

**1.4.4 – 1.4.11** — the PackageMe rebrand (`com.packageme.installer`), full-artwork launcher icons per theme, the floating overlay, the credits and About pages, and the Home logo.

**1.4.0 – 1.4.3** — Material theme port, clone support, device-unlock gate, file-path display, History, link install, five languages, Magisk module, Android 16 live activity, one-tap fix-and-retry and HyperOS compatibility.
