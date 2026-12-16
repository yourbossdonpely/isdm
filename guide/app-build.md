# ISDM App Build Log

> **AI / maintainer note:** this file is the running log for **every build-related thing**:
> code changes, icon swaps, packaging commands, tags, releases, plans, and results.
> Read this file first before touching any build/packaging work, and append to it
> every time you build or change anything about the build. Short version is also
> in `README.md` ("Build log" section) which points here.

Desktop scope: **Windows, macOS, Linux only** (mobile removed).
Engine version comes from the jar's `app-version.json` (`currentVersion`, currently `10.3.0`).
Latest release tag: `v10.3.0-isdm` (published on GitHub; earlier: `v10.2.0-isdm`, `v10.1.0-isdm`, `v10.0.1-isdm`, `v10.0.0-isdm`, `v9.2.4-isdm`, `v9.2.3-isdm`, `v9.2.2-isdm`,
`v9.2.1-isdm`, `v9.2.0-isdm`, `v0.4.0-isdm`, `v0.3.0-isdm`, `v0.2.0-isdm`, `v0.1.0-isdm`).
Session handoff (state, decisions, and pending work from the 2026-12-10 investigation):
[`docs/HANDOFF-2026-12-10.md`](../docs/HANDOFF-2026-12-10.md).

## 2026-11-28 — Full read + first successful build (Windows host)
- Read: root `README.md`, `ATTRIBUTION.md`, `docs/GOLD-UI-PLAN.md`, `preview_gold.py`,
  `branding/isdm-gold-light.properties`, `branding/isdm-gold-dark.properties`,
  `branding/export_gold_icons.py`, `source/pom.xml`, `source/isdm-app/pom.xml`,
  `source/README.md`, themes `FlatMacLightLaf.properties` / `FlatMacDarkLaf.properties`,
  `AppTheme.kt`, `CategoryStyle.kt`, `RowWash.kt`, `NotificationPopup.kt`,
  `AppWindow.kt`, `AppMain.kt` (FlatLaf `registerCustomDefaultsSource("isdm.app.themes")`).
- Env: Windows 11 x64, Temurin JDK `25.0.5.1`, Maven `3.10.2`,
  `~/.m2/toolchains.xml` already points at `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`.
- Gold UI already committed: `981bc37, be48df8, 054a38f, c42764c, f2a9553`, cleanup `ede8ba1/ceb3de9`.
- Build (correct invocation from repo root, `-f source/pom.xml` means `-pl isdm-app`):
  `mvn -pl isdm-app -am package -f source/pom.xml -DskipTests` → **BUILD SUCCESS** (~44s).
- Output: `source/isdm-app/target/isdm-app.jar` (36M).

## 2026-11-28 — Windows installer (jpackage, WiX fight)
- `jpackage --type app-image` worked first try → `build/ISDM/` (ISDM.exe + app + runtime).
- `jpackage --type exe` first failed: `Can not find WiX tools`.
- Installed WiX via `dotnet tool install -g wix` (had to add nuget.org source first).
  WiX 7.0.1 installed but jpackage's `wix build -ext WixToolset.Util.wixext` failed with
  `WIX0144 extension could not be found`, plus WiX 7 OSMF EULA (`wix eula accept wix7`).
  Downgraded to WiX 5.0.2 (`dotnet tool install -g wix --version 5.0.2`,
  `wix extension add WixToolset.Util.wixext/5.0.2 WixToolset.UI.wixext/5.0.2`) — same WIX0144.
- Fix that worked: portable **WiX 3.14 binaries**
  (`wix314-binaries.zip` → `build/tools/wix3/`, `light.exe`/`candle.exe` on PATH,
  hide dotnet `wix.exe`). jpackage then detected `light.exe 3.14.1.8722` and built:
  `build/dist/ISDM-9.0.12.exe` (61M) with `--win-dir-chooser --win-menu --win-shortcut --win-per-user-install`.
  Lesson: on this machine, **use `build/tools/wix3` on PATH for jpackage, not dotnet wix**.
- JVM OOM workaround used for jpackage: `JDK_JAVA_OPTIONS="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xms128m -Xmx512m -XX:ReservedCodeCacheSize=64m"`.
- Windows portable: `Compress-Archive build/ISDM` → `ISDM-9.0.12-windows-x64-portable.zip` (59M).
- Universal (runs anywhere with Java 25): `isdm-app-9.0.12.jar` → `ISDM-9.0.12-portable.jar` (36M),
  `ISDM-9.0.12-universal-portable.zip` (14M, jar + README.txt).

## 2026-11-28 — Tags + GitHub release
- `git tag -a v0.1.0-isdm -m "ISDM v0.1.0-isdm: gold theme + Windows installer (9.0.12 engine)"`
  + `git push origin v0.1.0-isdm`.
- `gh release create` timed out uploading ~170M at once; retried per-file
  `gh release upload v0.1.0-isdm <file> --clobber` — all 4 succeeded.
- Cleaned up a duplicate draft release (same tag, kept ID `461853650`), then
  `gh release edit --title ... --notes ... --draft=false` → **published**:
  https://github.com/yourbossdonpely/isdm/releases/tag/v0.1.0-isdm
  Assets: `.exe`, `-windows-x64-portable.zip`, `-universal-portable.zip`, `-portable.jar`.

## 2026-11-28 — New app icon (`APP Icon.png`)
- User supplied `APP Icon.png` (1254×1254 RGBA, black bg, gold frame/arrow/starbursts) to kill the white background.
- Canonical now: `branding/isdm-gold-icon.png` (+ JPG regenerated on black).
- Regenerated: `assets/icons/isdm-gold-icon.{png,jpg}`,
  `source/isdm-app/src/main/resources/images/isdm-logo-{16,24,32,48,64,128,256,512}.png`,
  `source/packaging/icons/isdm.ico` (16,20,24,32,40,48,64,256),
  `source/packaging/icons/isdm.icns` (16–1024, for future Mac `jpackage --type dmg`).
- `branding/export_gold_icons.py`: `gold_master()` now prefers `branding/isdm-gold-icon.png`, JPG fallback.
- Rebuilt: `mvn -pl isdm-app -am package -f source/pom.xml -DskipTests` → SUCCESS, jar contains 8 new logos.
- Same master PNG is reserved for future Android/iOS.
- Rebuilt with the new icon: `cp source/isdm-app/target/isdm-app.jar build/jpackage-input/` then
  re-ran jpackage `--type exe` AND `--type msi` (WiX 3.14 portable, SerialGC flags) →
  `build/dist/ISDM-9.0.12.exe` + `build/dist/ISDM-9.0.12.msi` (61M each, 22:27, new-icon jar inside).
  (First MSI attempt failed: `--temp` dir must be empty/non-existent — removed it and retried.)

## 2026-11-28 — Release is installer-only (user: no .jar in releases)
- User: releases must be installers anyone can double-click — exe, dmg, deb (+ msi, linux/mac files).
  The `.jar` is a Java library file, not something phones/computers install — correct, it was only
  ever a stopgap until native installers exist.
- `jpackage --type msi` (WiX 3.14) → `ISDM-9.0.12.msi`; uploaded with `--clobber` (one file per
  command — combined 122M upload times out; singles fit in the window).
- Removed from release: `ISDM-9.0.12-portable.jar`, `ISDM-9.0.12-universal-portable.zip`,
  `ISDM-9.0.12-windows-x64-portable.zip` (`gh release delete-asset`).
- Release `v0.1.0-isdm` now = `ISDM-9.0.12.exe` + `ISDM-9.0.12.msi` only; notes rewritten
  (Windows now / macOS dmg + Linux deb next). Local `build/dist/` copies kept for reference.

## Linux (WSL available, Docker Desktop installed but daemon stopped)
- Native path: `source/packaging/build-linux.sh` (builds Docker image `isdm-linux-build:x64`,
  runs `packaging/linux/package.sh` → deb, rpm, archlinux, tar.gz, flatpak into `build/linux-<arch>/`).
- Tried on Windows host: fails — `failed to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine`.
- WSL distros present but stopped: `Ubuntu`, `Ubuntu-Virgin`, `Ubuntu-bsnapshot`, `docker-desktop`.
  `wsl -d Ubuntu` first failed: `Wsl/Service/E_UNEXPECTED`, `0x80070746`.
  Fixed with `wsl --shutdown` (no admin needed) → `wsl -d Ubuntu -- echo WSL-OK` prints `WSL-OK`.
- BUT this Ubuntu has **no Java/Maven** (`java: command not found`) and its `/mnt/c/` only
  shows `Users` (no `C:\dev`), so it cannot see the repo — automount looks broken/stale here.
  Also its docker CLI throws `paging file too small` plugin warnings (same memory pressure as
  the earlier jpackage OOM; fixed there with SerialGC flags).
- Decision: **don't build inside WSL**. Instead start **Docker Desktop (Windows)** and run
  `bash source/packaging/build-linux.sh --skip-build` from Git Bash on the host — it uses
  `docker build --platform linux/amd64` + `docker run -v "$PROJECT_ROOT:/src"`, so no WSL mount needed.
- Docker Desktop 4.100.1 **fails to start**: `docker version` → `Error response from daemon:
  Docker Desktop is unable to start` (tried twice, 60s apart; `Get-Process *docker*` empty).
  Docker Desktop UI reports: `wslexec: DockerDesktop/Wsl/CommandTimedOut: wsl.exe -l -v --all exit status 1`.
- Root cause is **WSL itself wedged**, not Docker: even plain `wsl --status` hangs (60s timeout).
  Services `vmcompute` + `WSLService` show Running, `wslservice.exe`/`vmmemWSL`/`wslhost` alive,
  but no `wsl.exe` call returns. `sc query LxssManager` → 1060 (Store-version WSL, different service model).
- Tried `Restart-Service WSLService -Force` (elevated, user approved) → service **refuses to stop**
  (hung in "stopping" until the elevation call itself timed out).
- FIX THAT WORKED (no reboot): elevated `taskkill /F /IM wslservice.exe` (PID 21916) → service
  process gone, WSL answers again: `wsl --list --verbose` lists distros, `wsl -d Ubuntu -- echo OK`
  prints OK. Same stuck PIDs (`vmmemWSL` 40144) prove the box never rebooted — the kill did it.
- Remaining WSL quirk: this Ubuntu's `/mnt/c/` still shows only `Users` (no `C:\dev`), so it still
  can't see the repo — suspect stale drvfs automount. If Linux build needs WSL, remount with
  `wsl -d Ubuntu -u root -- mount -t drvfs C: /mnt/c -o metadata`, or copy the repo into `\\wsl$\Ubuntu`.
  Preferred path stays Docker Desktop on the host (no WSL mount needed).
- WSL fix verified across turns: `wsl --list --verbose` answers, `wsl -d Ubuntu` AND
  `wsl -d docker-desktop` both run commands fine. So WSL is healthy; the `docker-desktop` distro
  boots. Docker Desktop via `Start-Process` exited silently twice, but launching
  `"C:/Program Files/Docker/Docker/Docker Desktop.exe" --log-level debug` directly in
  foreground held: `docker version` now shows `Server: Docker Desktop 4.100.1, Engine 29.9.3`.
- Linux build STARTED: `bash source/packaging/build-linux.sh --skip-build` in background
  (log: `build/tmp/linux-build.log`) → deb, rpm, archlinux, tar.gz, flatpak into `build/linux-x64/`.
- First attempts failed at the Docker image step: `failed to receive status: rpc error: code =
  Unavailable ... EOF`. Verbose rebuild showed ALL steps CACHED and export done — it dies only at
  `unpacking to docker.io/library/isdm-linux-build:x64`. Trivial `alpine` build works, so buildkit
  is fine; it chokes unpacking this ~1GB image (flatpak Platform inside).
- KEY FINDING: despite the error, `docker images` shows **`isdm-linux-build:x64` (1.02GB) present**.
  So skip the build and go straight to packaging: `docker run --rm --platform linux/amd64
  -v "C:/dev/appbuilddev/isdm/source:/src" -w /src isdm-linux-build:x64 packaging/linux/package.sh`
  in background (`build/tmp/linux-pkg.log`) → deb, rpm, archlinux, tar.gz, flatpak.
- After reboot: `wsl -d Ubuntu -- echo OK`, then start Docker Desktop, then
  `bash source/packaging/build-linux.sh --skip-build` from Git Bash.
- Linux/macOS status unchanged: native installers still need native hosts; universal portable jar
  (`ISDM-9.0.12-portable.jar`, Java 25) is the cross-platform fallback, already in `v0.1.0-isdm`.
- Fallback until then: universal portable jar works on Linux with Java 25.

## macOS
- `.dmg` **must** be built on a Mac: `jpackage --type dmg` (this machine is Windows; WSL/Linux cannot build it either).
- Future Mac command (from repo root, with new icon): jpackage with `--icon source/packaging/icons/isdm.icns --type dmg`.
- Fallback until then: universal portable jar works on macOS with Java 25.

## Commands cheat-sheet
```bash
# Build fat jar (repo root, Windows Git Bash)
mvn -pl isdm-app -am package -f source/pom.xml -DskipTests
# Windows app-image + installer (use WiX 3 portable!)
export PATH="/c/dev/appbuilddev/isdm/build/tools/wix3:$PATH"
export JDK_JAVA_OPTIONS="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xms128m -Xmx512m -XX:ReservedCodeCacheSize=64m"
jpackage --type app-image -i build/jpackage-input -n ISDM --main-class isdm.app.AppMain --main-jar isdm-app.jar --app-version 9.0.12 --vendor "ISDM" --icon source/packaging/icons/isdm.ico --dest build
jpackage --type exe -i build/jpackage-input -n ISDM --main-class isdm.app.AppMain --main-jar isdm-app.jar --app-version 9.0.12 --vendor "Internet Supreme Download Manager" --icon source/packaging/icons/isdm.ico --dest build/dist --win-dir-chooser --win-menu --win-shortcut --win-per-user-install
unset JDK_JAVA_OPTIONS
# Regenerate icons from canonical
python branding/export_gold_icons.py
# Linux (inside WSL Ubuntu, Docker running)
bash source/packaging/build-linux.sh --skip-build
# Release
git tag -a vX.Y.Z -m "..."; git push origin vX.Y.Z
gh release upload vX.Y.Z <file> --clobber   # one file per command (large uploads time out together)
gh release edit vX.Y.Z --draft=false
```

## 2026-11-29 — Full installer set rebuild (EXE + MSI + Linux, DMG prep)
- User: build EXE, MSI, DMG, DEB plus other Linux/Mac files.
- Fat jar: `mvn -pl isdm-app -am package -f source/pom.xml -DskipTests` → BUILD SUCCESS (~1m08s).
- Windows (WiX 3.14 portable + SerialGC flags, emptied `build/dist/*.exe|*.msi` first — jpackage fails on read-only existing files):
  `build/dist/ISDM-9.0.12.exe` (53M) + `build/dist/ISDM-9.0.12.msi` (52M), 00:06.
- Linux: first attempt exit 125 — `build-linux.sh` run without `MSYS2_ARG_CONV_EXCL='*'` mangles `-v/-w` paths under this Git Bash (`working directory '.../git/src' is invalid`). Retried with `export MSYS2_ARG_CONV_EXCL='*'` → exit 0:
  `isdm-app_9.0.12_amd64.deb` (72M), `isdm-app-9.0.12-1.x86_64.rpm` (72M),
  `isdm-app-9.0.12-1-x86_64.pkg.tar.zst` Arch (70M), `isdm-app-9.0.12-linux-x64.tar.gz` (71M),
  `isdm-app-9.0.12-linux-x64.flatpak` (60M). Copied to `build/dist/` with `ISDM-9.0.12.*` names.
- macOS DMG: **cannot build on Windows** — `jpackage --type dmg` only runs on a Mac. Ready for Mac host:
  icon `source/packaging/icons/isdm.icns` (1.1M, 16–1024), jar `source/isdm-app/target/isdm-app.jar`;
  on a Mac run jpackage `--type dmg --icon source/packaging/icons/isdm.icns` (same app/version/vendor flags as Windows).

## 2026-11-29 — macOS DMG moves to CI (GitHub macOS runner), no Mac needed
- Correction to the entry above: the missing piece was never "a Mac on this desk". jpackage's macOS
  requirement is real, but a GitHub-hosted macOS runner satisfies it — same as the MuseCodeIcon repo,
  whose universal DMG is built by CI and never touches the Windows PC.
- Added `.github/workflows/release.yml`, single job `desktop-macos` on `runs-on: macos-15` (arm64):
  checkout → `source/packaging/fetch-jdk.sh` (pinned Liberica 25.0.5.1+5, SHA-1 checked, JDK home
  exported as `JAVA_HOME`) → write `~/.m2/toolchains.xml` for the Java 25 compiler that
  `source/pom.xml`'s maven-toolchains-plugin selects → `bash source/packaging/build-bundle.sh --type dmg`
  → verify the sealed DMG (hdiutil verify, mount, codesign --verify --deep --strict, plist lint, scheme
  check) → upload artifact `isdm-macos-dmg`.
- It runs the repo script, not a bare jpackage call, so the DMG keeps everything the script sets up:
  jlink runtime, jar trimmed to mac natives, FlatLaf + torrent dylibs in `app/`, AppCDS archive
  (dumped natively on the runner), `isdm-app://` + `magnet:` + `.torrent` in Info.plist, ad-hoc re-sign.
  Output name: `source/build/dist/isdm-app-9.0.12-arm64.dmg`.
- Triggers: `push` of a `v*` tag, plus `workflow_dispatch` for a run on demand. The artifact is not
  attached to the release automatically (`gh release upload <tag> <file>` — one file per command).
- Intel Macs are a separate job, not a universal binary: `runs-on: macos-15-intel` (and
  `fetch-jdk.sh mac-x64`), GitHub's last x86_64 image, supported to ~Aug 2027. Not added yet.
- The ad-hoc build assembled by hand on this PC earlier (`build/dist/ISDM-9.0.12-arm64.dmg`, genisoimage
  + libdmg-hfsplus HFS hybrid) is **not** the release path — a Linux-made HFS image has no codesign step
  and no real Mac signing; ignore/delete it, take the CI artifact instead.

## 2026-11-29 — `v0.2.0-isdm` (Windows, macOS, Linux installers)
- Published 2026-11-29. Assets (8): `ISDM-9.0.12.exe`, `ISDM-9.0.12.msi`,
  `ISDM-9.0.12-arm64.dmg`, `ISDM-9.0.12.amd64.deb`, `ISDM-9.0.12.x86_64.rpm`,
  `ISDM-9.0.12-arch-x64.pkg.tar.zst`, `ISDM-9.0.12-linux-x64.tar.gz`,
  `ISDM-9.0.12-linux-x64.flatpak`. (Built in a parallel session; steps not in this log.)

## 2026-11-29 — `v0.3.0-isdm` (System Monitor preview)
- Published 2026-11-29. Full 12-asset set: MSI, CI-built `isdm-app-9.0.12-arm64.dmg`,
  jar + `isdm-app.jar.sha256`, 5 Linux packages, `SHA256SUMS.txt`,
  `isdm-chrome.zip` + `isdm-firefox.zip`.
- Headline: System Monitor (processes, memory, performance) with per-page accents.

## 2026-11-30 — `v0.4.0-isdm` (Insights and in-app updates)
- Published 2026-11-30. Same full 12-asset set as v0.3.0.
- Headline: Insights dashboard + in-app updater (releases download and install inside the app).
- Engine `currentVersion` is `9.1.0` (`source/isdm-app/src/main/resources/app-version.json`);
  installer file names still carry `9.0.12`.

## 2026-12-01 — PACKAGING.md rewritten (was never committed)
- `git log --all -- '*PACKAGING.md'` empty: recovery impossible, rewrote from the ~50 code/script citations.
- Root `PACKAGING.md`: sections 0-12 (build kits, runtime pins, MSI, macOS, Linux, per-user overrides,
  signing, versioning, ISDM 8, class-list recording); every cited section exists, stale §5.7 heap-file
  citation documented as removed.
- Also newly present: `CHANGELOG.md`, `docs/help/errors/` guides (moved there from `source/` where the app
  links). V1 plan checkboxes updated.

## 2026-12-01 — APPCDS.md rewritten (was never committed)
- Reconstructed from the build scripts' dump/verify blocks, the `java.vm.info` "sharing" check in AppMain,
  and the real `# isdm-jdk:` stamps in `packaging/cds/`. Sections 1-13; cited §§10, 12, 13 all resolve.
- Removed from PACKAGING.md's missing-docs appendix.

## 2026-12-01 — docs/class-list-recording.md written (was never committed)
- Reconstructed from record-all.sh, record-common.sh, record-{liberica,jbr}.sh, record-windows.ps1,
  RecordServer.java (session() keys) and RecordingSession.kt (19 steps). Cited §§0, 0.1, 3.1 all resolve.
- Removed from PACKAGING.md's missing-docs appendix.

## 2026-12-02 — Engineering batch: CI, signing, accessibility, Insights, licence
- **PR CI**: new `.github/workflows/pr-tests.yml` runs the full Maven suite on every
  pull request to `main` (windows-latest, Temurin 25, toolchains.xml, SerialGC
  `MAVEN_OPTS`, `-DskipTests=false`). Tags-only CI was how the SpeedLimiter and
  AtomicIO regressions reached release day.
- **Intel Mac DMG**: `release.yml` gained `desktop-macos-intel` (`macos-15-intel`,
  `fetch-jdk.sh mac-x64`, same build + verify + attach steps as arm64).
- **Signing (wired, secrets still needed)**: macOS jobs import a Developer ID
  `.p12` into a throwaway keychain and set `ISDM_MAC_SIGN_IDENTITY`;
  `build-bundle.sh` then signs with `--options runtime --timestamp` instead of
  ad-hoc. New step signs the **DMG**, `notarytool submit --wait`, `stapler
  staple`/`validate`, `spctl --assess` (fails unless `source=Notarized Developer
  ID`). Windows: `build-bundle.ps1` signs launcher + MSI with SignTool when
  `ISDM_SIGN_PFX` is set (after the BrowseDlg edit); a manual-dispatch
  `desktop-windows` job builds and signs the MSI with Azure Artifact Signing
  (formerly Trusted Signing). Details and prices: `docs/SIGNING.md`.
  Research: Azure Artifact Signing ~$9.99/mo (paid sub required, individuals
  US/CA only); SignPath Foundation free for OSS; Apple $99/yr, Account Holder
  creates Developer ID certs.
- **Tooling**: `scripts/release-check.sh` (tag vs `currentVersion` guard, plus
  `--checksums <dir>` to write `SHA256SUMS.txt`), `scripts/contrast.sh` (WCAG
  pairs), `source/packaging/tools/translation-audit.sh` (coverage per language).
- **Insights**: `Insights.failures()` + `Insights.toCsv()`; the window gained a
  Failed stat card and an Export CSV button. Tests: 2 new cases in
  `InsightsTest` (7 total).
- **yt-dlp auto-update**: new `ToolAutoUpdater` — at most once a day, on a
  daemon thread, updates *only* tools already in ISDM's `tools` folder (never a
  user-picked or system one), through `ToolInstaller` (hash + start check).
  Wired from `AppMain`. New `ToolAutoUpdaterTest` (4 tests).
- **Accessibility**: light-theme gold `#C9A227` measured 2.24:1 as text — new
  `ISDM.accentText` (`#7A5E00` light = 5.68:1, `#E8B923` dark = 10.14:1) now
  backs gold *text* (Insights stat value, live speed, sidebar support hover,
  About repo link). Icon-only download-row buttons got tooltips + accessible
  names. Written up in `docs/ACCESSIBILITY.md`.
- **Docs**: `SECURITY.md`, `CONTRIBUTING.md`, `docs/SIGNING.md`,
  `docs/SMOKETEST.md`, `docs/ACCESSIBILITY.md`, `docs/BUNDLE-SIZE.md` (measured:
  101 MB .app = 63 MB runtime + 37 MB app), `docs/batch-downloader.md`,
  `docs/torrent.md`, `docs/TRANSMUXER-PARITY.md`; stale `signpath.md` /
  `private-docs/...` citations redirected to files that exist.
- **Licence**: GPL-3.0-or-later, Copyright (C) 2026 Don PELY, stated in
  `LICENSE`, `ATTRIBUTION.md`, `README.md`, the About dialog, `source/pom.xml`,
  the Linux copyright file and Flatpak metadata; both extension zips now carry a
  GPL `LICENSE`. Older permissive notice removed; vendored Bootstrap/jQuery
  under `source/docs/` deleted (unused); `fonts/fa-LICENSE.txt` reduced to the
  SIL OFL text that covers the one Font Awesome file shipped.
- **Suite was red on `main`**: commit `9dd0a04` reverted the Content-Range
  feature but left `TestContentRangeTotal`, which called the deleted
  `getContentRangeTotal`. Deleted the orphan test (and the stale class in
  `target/`). Full suite afterwards: **1,353 tests, 0 failures** (core 786,
  capture 75, manager 44, app 448; 210 skipped, mostly live-network tests).
- **Housekeeping**: removed `isdm.zip`, `isdmb4.zip`, `isdmold.zip`, the
  `.wix/` cache and personal icon files, and the empty `source;C/` directory.

## 2026-12-02 — Release v9.2.0-isdm published
- `currentVersion` 9.1.0 → **9.2.0** (`app-version.json`) so the in-app updater
  sees this as newer than 9.1.0.
- Tag `v9.2.0-isdm` pushed; `scripts/release-check.sh v9.2.0-isdm` passed before
  the push (tag core == currentVersion).
- **Windows**: `mvn -pl isdm-app -am package` (jar 36 MB) then
  `build-bundle.ps1 -Type msi -Arch x64` with WiX 7.0.1 / JDK 25 →
  `isdm-9.2.0-x64.msi`. No `ISDM_SIGN_PFX`, so the script skipped signing and
  said so.
- **Linux**: `build-linux.sh --skip-build` in Docker (Azul JDK per
  `jdk.properties`) → `.deb` (75 MB), `.rpm` (75 MB), Arch `.pkg.tar.zst`
  (73 MB), `.tar.gz` (74 MB), `.flatpak` (62 MB). All five verified present.
- **macOS**: CI run [`46763165568`](https://github.com/yourbossdonpely/isdm/actions/runs/46763165568).
  The Intel job succeeded first try; the **arm64 job was cancelled with zero
  steps** after ~15 min in the queue (runner never assigned) — `gh run rerun
  --job` re-queued it and it completed successfully. Both DMGs attached by CI.
- **Assets on the release** (11): MSI, arm64 DMG, x64 DMG, .deb, .rpm, .zst,
  tar.gz, flatpak, chrome zip, firefox zip, `SHA256SUMS.txt` (generated with
  `release-check.sh --checksums` from the exact uploaded bytes, DMGs and zips
  downloaded back from the release first so the hashes match what users get).
- Release published (not a prerelease, marked latest):
  https://github.com/yourbossdonpely/isdm/releases/tag/v9.2.0-isdm
- Still unsigned: Windows MSI (no cert), macOS DMGs (ad-hoc), Linux packages.
  Signing switches on with the secrets in `docs/SIGNING.md`; nothing else to do
  in code.
- Lesson for the next release: a queued macOS job can be cancelled before it
  ever runs a step; re-running that single job is enough, no need to retag.

## 2026-12-02 — Windows MSI rebuilt and licence content verified
- Re-ran `build-bundle.ps1 -Type msi -Arch x64` (WiX 7.0.1, JDK 25) →
  `isdm-9.2.0-x64.msi` (65 MB). Rebuild, not a re-upload: the installer carries
  the same jar/module tree as the release.
- **Licence page (WiX `WixUILicenseRtf`)**: `source/packaging/windows/gpl-3.0.rtf`
  starts with `SPDX-License-Identifier: GPL-3.0-or-later`, then
  `Copyright (C) 2026 Don PELY`, the three GPL paragraphs, then the full GPL v3
  text. Verified **inside the built MSI bytes**: `Copyright (C) 2026 Don PELY`,
  `SPDX-License-Identifier: GPL-3.0-or-later` and `GNU GENERAL PUBLIC LICENSE`
  all present, and the permissive grant sentence ("Permission is hereby granted,
  free of charge…") is absent.
- **About dialog**: the class inside the packaged image says
  `© 2026 Don PELY · GPL-3.0-or-later`, confirmed by extracting
  `glob:**AboutDialog.class` from the image's `runtime/lib/modules` with
  `jimage extract` and grepping the class for `Don PELY` / `GPL-3.0-or-later`.
  The window title line is "Internet Supreme Download Manager by Don PELY 9.2.0".
- Because the rebuild changed the MSI bytes, `ISDM-9.2.0.msi` was re-uploaded
  with `--clobber` and `SHA256SUMS.txt` regenerated + re-uploaded so the
  published hashes match the published file (msi = `1b6e6315…f102d`).

## 2026-12-02 — Copyright holder corrected; release v9.2.1-isdm published

GPL-3.0 for Don PELY was already the declared licence (LICENSE, ATTRIBUTION,
README, About dialog, POMs, WiX licence RTF, Linux copyright, Flatpak
`project_license`). This pass fixed the places that still named another entity,
which made the shipped installers disagree with the licence files.
- **274 source files**: first line → `// Copyright (C) 2026 Don PELY` +
  `// SPDX-License-Identifier: GPL-3.0-or-later`.
  `mvn -pl isdm-app -am package` clean afterwards.
- **macOS bundle**: `build-bundle.sh` `COPYRIGHT` → `Copyright (C) 2026 Don PELY`
  (drives `NSHumanReadableCopyright` in Info.plist and the DMG metadata).
- **Windows**: `build-bundle.ps1` `$Vendor` → `Don PELY` (jpackage `--vendor`,
  the publisher shown in Apps & features).
- **Flatpak/AppStream**: `developer/name` and `developer_name` were
  "ISDM contributors" → `Don PELY`.
- Version 9.2.0 → **9.2.1** so the updater offers the corrected build.
- Verification inside the 9.2.1 MSI: `Copyright (C) 2026 Don PELY` present,
  `SPDX-License-Identifier: GPL-3.0-or-later` present, `GNU GENERAL PUBLIC
  LICENSE` present.
- Release published (not a prerelease, latest, 11 assets incl. `SHA256SUMS.txt`):
  https://github.com/yourbossdonpely/isdm/releases/tag/v9.2.1-isdm


## 2026-12-02 — Total size and progress on servers that send no Content-Length
Reported: on some sites the byte count climbs but the total is blank and the ring/percentage never
moves until the file is done. Cause: the segmented HTTP path took the file size from the response's
`Content-Length` only. A chunked answer has none, so `totalSize` stayed null for the whole transfer:
`ProgressTracker` skips the percentage when the size is null, `DbRecord.size` stayed 0, and the ring
looked frozen at 0%.
- **`ContentRange`** (new, `core/network/http`): parses `bytes a-b/<total>` and `bytes */<total>`.
  `HttpResponse.contentRangeTotal` exposes it, filled by the OkHttp client from the header.
- **`HttpChunkRetriever`** passes it in `ChunkConfirmedData`; `HttpDownloader` takes
  `contentLength ?: contentRangeTotal` as the total, so a server that answers `bytes=0-` with 206 but
  no length now gives a real percentage (the case behind the report).
- **Size probe**: with neither header, one `Range: bytes=0-0` request reads the total from its
  headers (1-byte body dropped, one attempt, daemon thread `isdm-size-probe`). The stream is not
  restarted or split; only `totalSize` and the single chunk's length are set.
- **`ProgressInfo.size`** (new): carries a size learned mid-download to `DownloadManager`, which fills
  `DbRecord.size` when it was 0 — that is what the row and the window plot.
- **UI**: `ProgressWindow` sweeps the ring while the download runs (was keyed off `speed > 0`, which is
  0 for the first second), and titles an unknown size `[ … ]` instead of `0%`. The row already showed
  an indeterminate bar for `size <= 0`.
- Tests: `ContentRangeTest` (4 cases) and `TestHttpUnknownSize` (chunked+ranges → size reaches the
  record and the percentage moves; chunked+no ranges → completes with the size unknown, 0% → 100% at
  the end). `TestDownloadHost` now records every progress report's size and percentage.
- Untestable here: the probe against a real CDN that only sizes bounded ranges; covered by the mock
  server contract (`Content-Range` on 206) instead.
- Follow-up after the first suite run (2 failures in `TestHttpSegmentedDownload`):
  - `unknownSize_neverSplits` encoded the old workaround ("the size is unknown, so keep one stream").
    With the size now coming from `Content-Range`, a chunked server that *does* range is a normal sized
    download: renamed to `unknownSizeWithRanges_learnsTheSizeAndSplits`, asserts the size reaches init
    and more than one connection is used, content intact.
  - `unknownSize_resumeGetsContentLength_completesAsSizedDownload` was a real bug I introduced:
    `context.init` is saved with the state, so a resumed transfer never reported its first answer, and
    the manager got no size. The report is now per session (`HttpTaskContext.initReported`, not saved)
    while the one-time setup still keys off `init`; the probed size is no longer saved for the same
    reason.
- Released as **v9.2.2** (`currentVersion` bumped, tag `v9.2.2-isdm`): MSI via WiX 7, five Linux
  packages in Docker, both DMGs from CI run 46783543215 (4m54s, both arches green first time).
- Disk: the flatpak step failed with `min-free-space-percent '3%' would be exceeded` (C: had 21 GB of
  704 GB; 3% is 21.1 GB). Cleared only regenerable output — old `build/dist` artifacts (all published on
  GitHub), old `source/build/dist` MSIs, `build/dist/universal`, and the Docker builder cache — which
  took free space to 23 GB, and the flatpak built. Worth watching: this machine is at 97% full, so the
  next flatpak build may need the same cleanup.

## 2026-12-03 — v9.2.4 (installer docs; binaries match v9.2.3)
- Gate: isdm-core suite green (788 run, 0 failures, 0 errors, 203 platform-skipped). First attempt exited 1
  with all 89 classes green — harness/JVM death, not a test failure; clean on re-run with full log.
- `currentVersion` 9.2.3 → 9.2.4, tag `v9.2.4-isdm`. CHANGELOG: v9.2.4 entry + known-issue line for the
  reported over-100% over-download (under diagnosis, fix follows with the user's log).
- Plan: MSI via WiX 7 + five Linux packages in Docker locally; both DMGs + extension zips from CI on the tag.
- Outcome: all 11 assets published. Flatpak beat the 3% free-space rule (C: 9.4 GB) by running
  `build-flatpak.sh` unmodified with its work dir on the container fs (`/tmp`, 946 GB free) and copying
  the bundle out — same script, identical output. CI arm64 job was cancelled twice while queued; a full
  `gh run rerun` rebuilt it green. `latest` needed ~10 min to settle after publish. Lesson: verify
  SHA256SUMS by re-downloading (a stale `$env:TEMP` copy nearly shipped), and use `curl.exe`, never the
  `curl` alias (PS 5.1 `Invoke-WebRequest` mangles redirect checks).

## 2026-12-10 — Catch-up, toolbar + over-100% investigation (no code changes, no release)

- Session start state: clean tree on `main` synced with `origin/main` at `0f92f08`;
  `currentVersion` 9.2.4, latest tag `v9.2.4-isdm`; post-tag commits were publicity
  docs/links only. `gh issue list --state open` returned no open issues.
- User reports: (1) top-bar **New / Clear / Sort** controls are too close together;
  (2) download progress can exceed 100% and must never do so. Full evidence, ranked
  hypotheses, the agreed test-first fix plan, and the feature backlog are recorded in
  [`docs/HANDOFF-2026-12-10.md`](../docs/HANDOFF-2026-12-10.md) — start there.
- Headline findings: toolbar separators are 5 scaled px (`AppToolBar.kt`); the
  single-file percentage in `ProgressTracker` is computed with no upper clamp and
  nothing downstream clamps it; two further leads need regression tests — total-size
  precedence on bounded 206s (`HttpDownloader.onChunkConnected` prefers the part
  `Content-Length` over the `Content-Range` total) and unbounded EOF reads in
  `HttpChunkRetriever.copyDataWithoutLength` when an expected bound is known.
- Baseline only (does not cover the oversized/bounded response shapes):
  isdm-core `TestHttpUnknownSize,TestHttpSegmentedDownload,TestHttpDownloadIntegrity,
  TestStreamingResumeProgress` — 35 run, 0 failures.
- Standing instruction recorded for the next session: fix both issues test-first,
  verify, commit and push — but **do not cut a release** (no version bump/tag/publish)
  unless the user re-asks. No product code was changed in this session.

## 2026-12-10 — Over-100% fix, toolbar spacing, DownloadsDB error logging (implemented)

- Test-first (RED watched before each production change):
  - `TestProgressTracker` (new): progress reported 120 and −25.
  - `TestHttpUnknownSize.boundedFirstResponse_totalComesFromContentRange`: the old
    total precedence published a truncated 100,000-byte file for a 400,000-byte file.
  - `TestHttpUnknownSize.chunkedResponseWithExtraBytes_stopsAtTheFileBound`: extra
    chunked bytes failed the download with `InternalError` (segments did not make up
    the file). Mock server gained `capResponseBytes`/`overshootBytes` plans for these.
  - `AppDBStoreTest` (2 new): corrupt list load and unwritable save produced no log.
- Fixes:
  - `Content-Range` total wins over a 206 part's `Content-Length`
    (`HttpDownloader.onChunkConnected`); a cleanly-ended short bounded answer now
    retries the remainder by range (`HttpChunkRetriever`); exact chunk completion
    (`downloaded == length`) required to publish.
  - `copyDataWithoutLength` stops at the known chunk bound (≤64 KB fills) and a short
    EOF retries by range when range support is known; over-length counts fail the chunk.
  - Every percentage producer clamped to 0..100 in `ProgressTracker`, again in
    `DownloadManager` (record, progress event, assemble, change-folder recompute).
  - `AppToolBar`: all gaps 5 → 12 scaled px (New/Clear/Delete/Sort/Settings/search/menu).
  - `DownloadsDB`: `reportSaveResult` logs every save failure; `reportLoadResult` logs
    load failures only when the list file exists (silent first run).
  - Toolbar accessibility: the icon-only menu button (`TOOL_MENU=Menu`) and the search
    field now carry tooltip/accessible names; `I8NTest`+`LanguageFilesTest` 17/17.
- GREEN: targeted tracker/unknown-size 7/7; broader HTTP set 46/46; `AppDBStoreTest` 4/4.
  Full suite (`mvn -f source/pom.xml -DskipTests=false test -B -o`): **1362 run,
  0 failures, 0 errors** (core 793, capture 75, manager 44, app 450; 210 platform-skipped).
- Docs: `CHANGELOG.md` Unreleased Fixed entries added and the over-100% known issue
  removed; to-do items ticked in `docs/V1-RELEASE-PLAN.md` and
  `docs/HANDOFF-2026-12-10.md`. No version bump, tag, or release (per standing instruction).

## 2026-12-10 — Backlog improvements batch 2 (preflight, diagnostics, refresh-at-start)

- Verified already built, no new code: batch "Retry failed items only"
  (`DownloadManager.retryFailedFiles` + row menu + `DownloadManagerBatchTest`);
  checksum Verify button/window on completion. Filename TODOs verified deliberate
  (`TestMimeTypes`: kept name's extension never replaced; attachment names already
  handled by `HeaderUtils.getFileName`) — manager TODO comment replaced with the contract.
  Smoothness audited: progress events arrive ~1 s/download by design, no EDT hotspot
  beyond one record lookup per update — no cadence change.
- New, test-first where testable:
  - Zero-byte link refresh: a source-linked download refused at 0 bytes
    (`InvalidResponse`) now refreshes from its source link once (claim-guarded)
    instead of failing. RED: `LinkExpired` never fired, status stayed ERROR.
    `DownloadManagerRefreshLinkTest.linkExpiredBeforeFirstByteIsRefreshedFromSourceLink` GREEN.
  - Diagnostics builder (`Diagnostics`) + Settings > Advanced "Copy diagnostics";
    `DiagnosticsTest` asserts version/counts/logs present and no URL/cookie content.
  - New-download preflight: one-byte range probe (off-EDT, focus-lost/show) showing
    size + resume support; probed size feeds the free-space check.
  - ffmpeg preflight in the video dialog; checksum-available note on completion.
- Verification: targeted Diagnostics+RefreshLink+I18N+LanguageFiles 22/22; full suite
  1,364 run, 0 failures (core 793, capture 75, manager 44, app 452; 210 skipped).
- Release: major bump 9.2.4 → **10.0.0**, tag `v10.0.0-isdm` (see next entry).

## 2026-12-10 — v10.0.0 released (11 assets, unsigned)

- `currentVersion` 9.2.4 → **10.0.0** (major bump per maintainer request), tag
  `v10.0.0-isdm`; `scripts/release-check.sh v10.0.0-isdm` OK. Full suite on the final
  code: 1,364 run, 0 failures (core 793, capture 75, manager 44, app 452).
- CI run 48480810958 (both macOS DMGs + Chrome/Firefox extension zips) green first try;
  it created the release as a draft prerelease and attached those 4 assets.
- Local builds: Windows MSI via `build-bundle.ps1 -Type msi` (WiX 7, Liberica pin,
  unsigned — no `ISDM_SIGN_PFX`); Linux deb/rpm/Arch/tar.gz/flatpak via
  `build-linux.sh -s` in Docker (image cached; the packaging steps are sequential, so
  Docker sat at ~106% CPU — one core busy by design, 24 available, no limit set).
- Staged all 10 files under their release names in `build/release-10.0.0/`,
  `release-check.sh --checksums` wrote `SHA256SUMS.txt` (10 entries), uploaded the six
  local installers + sums one file per `gh release upload`, then published the release
  (title set, notes from the changelog, `--draft=false --prerelease=false`):
  https://github.com/yourbossdonpely/isdm/releases/tag/v10.0.0-isdm
- Verified after publish by re-downloading `ISDM-10.0.0.msi` + `SHA256SUMS.txt` from the
  release: SHA-256 `96f5afe6…` matches. Assets (11): MSI, 5 Linux packages, arm64 + x64
  DMGs, `isdm-chrome.zip`, `isdm-firefox.zip`, `SHA256SUMS.txt`.
- Still open (user-side, unchanged): installer signing accounts/secrets, browser-store
  submissions, manual GUI smoke pass. Announce posts remain manual
  (`docs/PUBLICITY.md` / `docs/PUBLISH-LINKS.md`).

## 2026-12-10 — Update checker false "up to date" + self-update flow

- Report: Help > Check for updates on a 9.2.4 install said "You're up to date" with
  10.0.0 published. Reproduced root cause: `curl` to the releases API from this IP
  returns **403 API rate limit exceeded** (unauthenticated, shared IP);
  `fetchReleases` returned null and every null meant "up to date".
- Fix: `UpdateChecker` now returns a sealed `CheckOutcome` (Found / UpToDate /
  Failed). API failure falls back to the non-API `/releases/latest` redirect for its
  tag and synthesizes the standard asset names + a probed `SHA256SUMS.txt` URL.
  Manual check reports failure honestly; auto-check stays silent.
  `UpdateCheckFlowTest` covers API-found, fallback-found, fallback-current, both-down.
- Flow: `UpdatePanel.showUpdate` now auto-downloads the matching installer in the
  background with a full-width progress bar across the bottom banner (determinate
  when the size is known, sweeping otherwise, clamped 0–100), then offers
  "Restart to install" (confirm → passive installer / bundle replace / pkexec →
  relaunch). Re-checks no longer clobber an in-flight download or a ready installer,
  a dismissed version stays dismissed until a manual check, and `AppWindow` re-checks
  daily while open. Also fixed: the panel dropped `checksumsUrl` before download, so
  SHA-256 verification never actually ran from the UI.
- Release plumbing lesson: CI creates the release as a draft *prerelease*; publishing
  it with `gh release edit --prerelease=false` did **not** promote it to GitHub's
  "latest" (API and web redirect kept pointing at v9.2.4). Fixed live with
  `gh api -X PATCH repos/.../releases/<id> -f make_latest=true`; API latest now
  returns v10.0.0-isdm (web redirect follows when the edge cache catches up).
  Future releases: run that PATCH after publishing, or create the release manually
  as a non-prerelease draft before CI attaches to it.
- Verification: `UpdateCheckFlowTest` (5) + `UpdateInstallerTest` (7) green.
  Not yet released — ships with the next version bump when asked.

## 2026-12-10 — v10.0.1 released (update checker fix + self-update flow)

- Patch bump 10.0.0 → **10.0.1**, tag `v10.0.1-isdm`; release-check OK. Full suite on
  final code: 1,367 run, 0 failures (core 793, capture 75, manager 44, app 455).
- CI run 48574581175 (both DMGs + extension zips) green first try, attaching to its
  draft-prerelease release as usual.
- Local: MSI via `build-bundle.ps1 -Type msi` (first attempt died at the WiX check —
  `~/.dotnet/tools` was not on that shell's PATH; prepended it and built with
  `-SkipBuild` on the already-built jar). Linux five via `build-linux.sh -s` in Docker.
- Staged 10 files under release names in `build/release-10.0.1/`, generated
  `SHA256SUMS.txt` (10 entries), uploaded the six local installers + sums one file per
  `gh` call (single-stream uploads at ~70 MB each took a few minutes total), published
  with notes, then promoted with `gh api -X PATCH ... -f make_latest=true` (the 10.0.0
  lesson applied this time) — API latest now returns v10.0.1-isdm.
- Verified after publish by re-downloading the MSI + sums: SHA-256 `2b8365d9…` matches.
  Assets (11): MSI, 5 Linux packages, arm64 + x64 DMGs, both extension zips, sums.
  https://github.com/yourbossdonpely/isdm/releases/tag/v10.0.1-isdm
- Installed 10.0.0 apps pick this up through the (fixed) latest pointer and their own
  checker; 9.2.4 apps find it via the releases list whenever the API answers.
  Still open user-side: signing accounts, store submissions, smoke pass, announce posts.

## 2026-12-10 — Server matrix: Content-Range validation + gzip handling

- RED first: a 206 claiming `Content-Range` start+1000 downloaded successfully (wrong
  bytes trusted at the chunk offset); a gzip whole-file answer saved raw compressed
  bytes (file 113 bytes larger than the source). Mock server gained
  `rangeStartDelta` and `gzip` plans.
- Fix: `ContentRange.start/end` parsed and exposed as `HttpResponse.contentRangeStart/End`;
  `HttpChunkRetriever.connect` refuses a 206 whose start differs from the requested
  offset, whose end precedes its start, runs past the requested bounded end, or reaches
  the stated total (`InvalidResponse`). Shorter ends stay allowed (partial-answer retry).
- Fix: `HttpClientImpl` wraps a 200 `Content-Encoding: gzip` body in `GZIPInputStream`
  with unknown length (OkHttp skips transparent gzip when the request carries `Range`;
  206 ranged answers stay raw, as ranges address the encoded bytes).
- Stale TODO comments resolved: captured-video refresh is the manager's job (comment
  updated in `CapturedVideoTracker`); the dead `CoreUtils.deriveFileName` stub was
  removed in favour of `HeaderUtils.getFileName`.
- GREEN: `ContentRangeTest` 6 + the two new segmented tests; broader HTTP set
  (`TestHttpSegmentedDownload`, `TestHttpUnknownSize`, `TestHttpDownloadIntegrity`,
  `TestProgressTracker`) 46/46. Matrix item stays open (ongoing by design).

## 2026-12-10 — 100x solo verification run for the glass redesign

- Owner asked whether the redesign had really been run/tested through 100x. It had
  not (normal targeted tests only). Ran the mandated flow retroactively as a solo run:
  `100x init` + `100x run set mode solo`, brief in `.100x/project.md`, plan + build +
  properties challenges, three polish loops with judge/answers files.
- Built the jar and rendered the **real AppWindow** (throwaway profile via
  `-Disdm.data.dir`, theme preset through AppConfig) — screenshots in
  `.100x/shots/app-light.png`, `app-dark.png`, `app-empty.png`, inspected by eye.
- Screenshots caught real defects unit tests missed: toolbar pills invisible inside
  `JToolBar` (fixed: plain panel + roundRect pill buttons), dark selection rendered
  purple from RRGGBBAA hex order (fixed: `#0A84FF33`), 680px window minimum too narrow
  (raised to 880px). Fixes in `8b68110`; recaptures verified.
- Process note: a second-instance launch hands off to the already-running ISDM
  (single-instance port lock), so visual proof uses the harness-built window +
  `GlassUiRenderTest` renders rather than a second real launch. The running user's
  instance was never touched.
- Later rounds of the same solo run found two more screenshot-only defects:
  light-theme pill borders too faint to read as buttons (strengthened toward
  the contrast pole, `153b1af`) and an empty state that named the problem but
  no next action (now invites clicking New, `8933561`). Recaptures verified
  both (`app-light.png`, `app-empty.png`).
- `100x finish` gate used as the checklist (run facts, verify waivers in
  `verify/ledger.tsv`, matrix waiver for Swing/no-URL). **Outcome: accepted**
  — 5 of 5 judge rounds held, last word "ready to ship", asks 4 of 4 closed,
  must-not-break tests saved under `.100x/must-not-break/tests.txt`. Warnings
  it printed are expected on a solo Swing run: uncommitted-at-finish docs,
  no polish git tags, and verify waivers for the rendering-only UI files.

## 2026-12-12 — v10.1.0 released (glass redesign)

- Minor bump 10.0.1 → **10.1.0**, tag `v10.1.0-isdm` (commit `ca1ebc3`);
  `release-check.sh v10.1.0-isdm` OK.
- Tests on the final code, module by module: core 801, capture 75, manager 44,
  app 457 = **1,377 run, 0 failures**. Caveat recorded honestly: in a single
  full-reactor run `DownloadManagerTorrentTest` ("changes its file priorities
  at once", a 5s wait) timed out 3 times, while passing standalone as a class
  and as a module every time; manager code is untouched since 10.0.1, so this
  is a load-sensitive flake, not a regression. Watch it on the next release.
- CI run 49015868111 (both macOS DMGs + Chrome/Firefox zips) green, attached to
  its draft-prerelease release as usual. Local: MSI via `build-bundle.ps1
  -Type msi -SkipBuild` (WiX PATH prepended per the 10.0.1 lesson, unsigned —
  no `ISDM_SIGN_PFX`); Linux five via `build-linux.sh -s` in Docker
  (output lands in `source/build/linux-x64/`, not repo-root `build/`).
- Staged 10 files under release names in `build/release-10.1.0/` (CI assets
  downloaded back first), `SHA256SUMS.txt` generated with 10 entries, uploaded
  the six local installers + sums one file per `gh` call, published with
  changelog notes, promoted with `gh api -X PATCH ... -f make_latest=true`.
- Verified after publish by re-downloading the MSI + arm64 DMG + sums from the
  live release: MSI `39ff6098…`, DMG `599a820a…`, both match SHA256SUMS; API
  latest returns v10.1.0-isdm. Assets (11): MSI, 5 Linux packages, arm64 + x64
  DMGs, both extension zips, sums.
  https://github.com/yourbossdonpely/isdm/releases/tag/v10.1.0-isdm
- Still open user-side: signing accounts/secrets, store submissions, manual
  GUI smoke pass, announce posts.

## 2026-12-12 — Frameless macOS glass window + live theme switch (100x solo run, finished)

- Owner feedback on 10.1.0: toolbar text cut off, legacy top bar must go, macOS
  traffic-light window buttons where the old caption buttons were, real frosted
  glass, and no restart to switch theme. Mid-run additions: curved list-card
  corners and a clearer selected row. All of it ran as a 100x solo run
  (`100x finish` accepted: asks 6/6, ready to ship; evidence in `.100x/`).
- **Frameless glass** (`GlassWindow.kt`, commit `4d87a67`): undecorated
  per-pixel-transparent frame (probe-verified on Java 25/Windows 11:
  `PERPIXEL_TRANSPARENT` + `setShape` coexist), `GlassPanel` paints the 0.82-alpha
  material inset 6px at 24px radius with hairline border + fake shadow; content
  areas transparent so the desktop tints through. Platforms without per-pixel
  translucency fall back to the decorated frame untouched.
- **Traffic lights:** 12px red/yellow/green custom buttons top-left, glyphs on
  group hover, dimmed when unfocused, bold title beside them. Red dispatches
  `WINDOW_CLOSING` — the frame's default close op is `HIDE_ON_CLOSE` (JFrame
  default, unchanged), so red hides to the tray exactly like the old OS X button
  (verified: visible=false, app alive). Header drags (all descendants except the
  lights, glue included); double-click zooms; edges/corners resize via a global
  AWT listener with zones inside the shaped edge (the margin outside the shape
  is click-through) and a `src === frame` check (`windowForComponent(frame)` is
  null — found by debug prints).
- **Live theme:** `AppMain.applyThemeLive` (setupTheme + FlatLaf.updateUI +
  registered listeners). Toolbar toggle and Settings-save now apply instantly;
  refresh hooks cover pill styles/labels (`AppToolBar`), row titles/track/icons
  (`DownloadRowPanel.refreshTheme`, self-registered), sidebar border/labels/icons
  (`FilterListPanel.refreshTheme`). UI scale/language still restart.
- **Buttons:** pill margins 14px scaled sides; `fitButton` sizes min/pref width
  from measured text + icon + insets; window minimum = 190px sidebar + measured
  toolbar minimums + padding (896px at 100%, 1479px at 150% — labels full in
  both captures). List card is a `RoundedCardPanel` clipped at 18px; selected
  row = deeper tint tokens + 4px accent bar + bold title. Sidebar scrollbars
  hidden (`5b8b6bc`, wheel still scrolls).
- **Verification:** harness captures in `.100x/shots/glass-*.png` (light/dark/
  narrow/150%/selected/maximized/hover-crop/empty/settings-after-switch) over a
  saturated backdrop — pixel samples match the 82% mix exactly; Robot actions
  (right-edge 1100→1248, bottom 750→848, title drag +170/+70); traffic-light
  center-click runs the real close path. `GlassUiRenderTest` extended (traffic
  colors, measured minimums, card corner alpha) 2/2 both themes; targeted set
  29/29; module suites 1,377 run / 0 failures. Harness note: `accessibleContext`
  in Kotlin resolves to the raw field (null) — use `getAccessibleContext()`.
- Not released (owner did not ask this time). Still open: dialogs keep OS title
  bars (next consistency item), manual smoke pass, signing, store submissions.

## 2026-12-12 — Frameless dialogs everywhere + v10.2.0 released (100x solo run, finished)

- Owner asked for every remaining job: frameless dialogs, concentric polish
  (real macOS diagonal zoom glyphs, uniform pacing, centered title bar), README
  logo + five screenshots, everything committed, release published live.
  Ran as a 100x solo run (`100x finish` accepted, asks 6/6; commits `e5307c7`,
  `a01cc96`, bump `3707a43`).
- **Dialogs:** shared `GlassFrame.installDialog` at the end of all 26 window
  constructors (14 JFrame + 11 JDialog + HeaderEditDialog): content wrapped in
  the GlassPanel, traffic-light bar (yellow/green dimmed where the window type
  cannot minimize/zoom), accent band stripped, size grown by exactly the chrome
  delta (content area preserved — first attempt ballooned Settings to 1606px via
  max(window, preferred); fixed and recaptured at 812x564). Close dispatches
  `WINDOW_CLOSING` only, respecting each dialog's close op (incl.
  ClearDownloadsDialog's purge-time DO_NOTHING lock). Dynamic titles sync
  (Progress/Torrent windows, TempFolderCards swaps). Verified: captures
  (Settings/NewDownload/About/AddTorrent), modal drag +130/+65, open-dialog
  theme switch (dialog-switch-dark.png), suites green.
- **Polish (owner round 2):** GlassPanel border uniform 16px; list-card radius
  14px = window 24px − 10px gap (concentric); zoom glyphs are Apple's diagonal
  expand/contract arrows drawn as vectors (crisp at any DPI, no downloaded PNGs);
  lights/title explicitly center-aligned.
- **README:** logo first (transparent PNG, 140px), status/tagline/badges and the
  gold-plan section corrected to the glass reality, new Screenshots section with
  five fresh captures (`docs/screenshots/`: main light/dark, Settings, New
  Download, Insights over a clean gradient; System Monitor shot dropped for
  local paths).
- **Automated smoke equivalents (harness, this run):** launch + main window ✓,
  light/dark + live switch (incl. open Settings) ✓, settings save/persist via
  config + dialogswitch ✓, update check ("Already up to date") ✓, monitor +
  insights open ✓ (captures). Human-only items NOT done: double-click installed
  app launch, real network video/torrent/batch downloads — they stay on the
  owner's smoke pass (`docs/SMOKETEST.md` boxes left unticked, honestly).
- **Release:** minor bump 10.1.0 → **10.2.0**, tag `v10.2.0-isdm`;
  `release-check.sh` OK. Full suites on final code: **1,377 run, 0 failures**
  (core 801, capture 75, manager 44, app 457); targeted 29/29. CI run
  49040750494 (both DMGs + extension zips) green first try. Local MSI via
  `build-bundle.ps1 -Type msi -SkipBuild`; Linux five via `build-linux.sh -s`.
  Staged 10 files in `build/release-10.2.0/`, SHA256SUMS (10 entries), uploaded
  one-per-`gh`-call, published, promoted with `make_latest=true` — API latest
  returns v10.2.0-isdm. Verified by re-downloading MSI + arm64 DMG + sums:
  MSI `8feb8789…`, DMG `85e1893b…`, both match. Assets (11): MSI, 5 Linux
  packages, arm64 + x64 DMGs, both extension zips, sums.
  https://github.com/yourbossdonpely/isdm/releases/tag/v10.2.0-isdm
- Still open user-side (unchanged, need owner accounts): installer signing
  certs/secrets, Chrome/Firefox store submissions, human smoke pass items
  above, announce posts. Swing option-pane confirms stay decorated by design.

## 2026-12-10 — UI: filling progress, un-clipped toolbar, Light/Dark toggle

- Row progress: `DownloadRowPanel.StatusLabel` gained `progressFill` — while a download
  runs (sized, allocating, waiting, assembling, moving) its words sit on a track that
  fills gold to the percent; the glyphs are drawn twice, clipped at the fill edge
  (plain color ahead of the fill, black on the gold), so they stay readable in both
  themes. Unknown-size keeps the sweeping thin bar; Paused/Failed/Seeding pills win.
- Popup ring: `CircularProgress` now fills a translucent wedge inside the dashed ring
  behind the percentage (same sweep as the arc), and clamps its value to 0..100.
- Toolbar clipping root cause: the main window had no minimum size and the search
  field could not shrink. Fixes: tool buttons keep `minimumSize = preferredSize`
  (full label always), the search field's minimum drops to 80 scaled px, and
  `AppWindow` gets `minimumSize 680x400` before geometry restore.
- Light/Dark toggle: new `Light`/`Dark` button right after Settings (sun/moon icon,
  labeled with the mode it switches to, hidden in multi-select like Settings).
  Clicking saves the opposite explicit theme and asks to restart now; restart uses
  `AppLauncher.command()` + `AppExit` (themes apply at startup, as Settings notes).
- Verification: `ThemeResolveTest` + `I8NTest` + `LanguageFilesTest` 19/19 (app compiles
  clean). Visual check at narrow widths/high DPI still belongs to the manual smoke pass.
- Visual proof (`GlassUiRenderTest`, kept in the suite): renders the real toolbar, rows,
  and ring in both themes to `target/ui-check/*.png` and asserts pixels (blue fill behind
  the 46% words, unclipped New/Clear at 900px and ~640px). The first render caught a real
  bug the unit tests could not: `clipRect` intersects, so the black half of the split-color
  status text drew into an empty clip and vanished — fixed by resetting the clip between
  halves. Re-render verified by eye in both themes before committing.

## 2026-12-10 — Glass redesign from NetMonitor theme-design

- Source design language: `C:\dev\appbuilddev\netmonitor\theme-design` (frosted glass,
  Control-Center inspired). Vendored into `docs/theme-design/` (DESIGN-SYSTEM.md,
  tokens.css, README, screenshots) as the reference for future UI work.
- Translation to Swing/FlatLaf (panel translucency baked to solid equivalents):
  both theme property files rewritten on the glass tokens — panel #F2F2F5 / #242428,
  cards white/#2C2C2E, text #1D1D1F/#F5F5F7, secondary floor #55555C/#A1A1A6,
  primary/down blue #0A84FF (progress fill included), pink/green/red state accents,
  blue-tint selection. Gold branding survives only in the app icon.
- Toolbar: pill buttons (`arc: 999`) and pill search field; the main window's 3px
  gold top band removed. Dialogs keep their thin top accent, now blue via the token.
- Not done (needs undecorated-window work, out of scope here): true desktop
  translucency/blur and OS-shaped rounded frame corners. Visual check belongs to
  the manual smoke pass (screenshots in `docs/theme-design/screenshots/` are the target look).

## 2026-12-10 — 100x Engineer Skill brought into the project

- At the maintainer's request, the entire
  [100x-engineer-skill](https://github.com/DeadInternetStudios/100x-engineer-skill) repo
  (MIT) is vendored as a **git submodule at `tools/100x-engineer-skill`**, pinned to
  upstream `43be298`. Update path: `git submodule update --remote` + commit the pin.
- Machine setup run from this checkout (Git Bash; the WSL `bash` here has an old Node):
  `scripts/install.sh --force --also opencode`. It repointed the global skill junctions
  (`~/.agents/skills`, `~/.config/opencode/skills`) and the `100x` launchers
  (`~/.100x/bin`, `~/.local/bin`) from the `ssdcloner` checkout to this one — that
  checkout is untouched on disk and can repoint back by running its installer `--force`.
- `~/.local/bin` was already on the user PATH; `100x doctor`: **25 ok, 1 warn**
  (no judge model chosen yet — `@100x-setup` picks builder/judge models).
  Playwright 1.65.1 + Chromium already present under `~/.100x`. Node v22.23.4.
- Project plumbing: `.100x/` (run artifacts) git-ignored; usage/setup documented in
  `docs/100X.md` and linked from the README docs map. Invoke in OpenCode with `@100x`.
- Usage mode settled same day (owner): **solo** — the chat's own model builds and
  judges itself in writing, no helpers or second judge model. Every ISDM run does
  `100x init` then `100x run set mode solo` immediately; the doctor judge warning is
  expected/by design here. Recorded in `docs/100X.md`.

## 2026-12-16 — Port false-positive fix, denser glass, window memory (100x solo run)

- Owner reports: (1) starting ISDM says another program uses port 8597 and it
  "should use another port", with a request to find and stop the holder; (2) the
  glass is too transparent; (3) the window should reopen as left (full screen,
  monitor, minimized). Plus a bugs/dead-code sweep, fast, through 100x.
- **Port diagnosis (live, this PC):** `netstat -ano` + `Get-NetTCPConnection`
  showed **nothing on 8597** and no ISDM/Java process running — the port was
  free, so there was nothing to stop and nothing was killed. The error is a
  false positive with two real races: a second launch while the first is
  between `acquire()` (binds) and `serve()` (answers /sync) — the whole UI
  build sits in between (`AppContext.kt`) — probes silence and reports
  PortTaken; a quick restart after quit can fail the bind without
  `SO_REUSEADDR`. No fallback port: the extensions hardcode `127.0.0.1:8597`
  with no discovery, so running elsewhere would silently break browser
  integration (recorded decision; owner can override).
- **Port fix (`BrowserIntegration`, test-first):** the probe is now 3-way
  (`ISDM` / `FOREIGN` / `SILENT`): timeouts and refusals are silence (starting
  or dying instance), only definitive non-ISDM bytes or a fast hangup are
  foreign. `acquire()` loops with ~8s patience for silent holders (failing
  fast on foreign), rebinds every iteration, and `bind()` sets `reuseAddress`.
  RED watched (`startingInstanceThatIsSilentAtFirstIsHandedOverTo` got
  PortTaken); GREEN 7/7 incl. foreign-fast elapsed bound and bounded-patience
  (`silentPatienceMs` param, production default 8s).
- **Glass:** `ISDM.glass.panelBackground` D1 (82%) → E6 (90%) in both themes
  (content sits directly on the material — sidebar/list/split all transparent —
  so the material alpha is the one knob). `GlassUiRenderTest` gained a real
  `GlassPanel`-over-red swatch in both themes with an alpha pin (E6) and a
  ±4 mix assert; all four PNGs opened and eyeballed (dense but still tinting).
- **Window memory:** `SavedGeometry` gained `minimized` (format v2; v1 files
  still read with minimized off); `capture` logic extracted to the pure,
  tested `nextRecord`; `restore` seeds the defaults so an immediate
  maximize/minimize on a fresh profile is kept; `apply` restores ICONIFIED
  (after maximized, so both bits survive); `showAppWindow` now clears
  ICONIFIED (handover/tray/dock used to leave a minimized window minimized).
  New `WindowGeometryTest` (12) — compile-RED first, then GREEN; the existing
  `WindowPlacementTest` (12) kept verbatim with only the 2-line minimized
  adaptation (an interim rewrite that dropped its coverage was caught in
  review and reverted). Headed frame tests assume a display and never show a
  window (bounds/state apply unshown). The full suite ran against the interim
  placement file; production code is identical since, and the restored file
  re-ran 12/12 plus its ledger check green.
- **Bounded sweep (touched areas):** removed the uncalled queue-submenu
  builders, the comment-only popup-menu stub, the unused `selectedDownloads`
  property, and the dead `port` parameter of the probe connection. Full-repo
  sweep deferred to its own run.
- **Verification:** targeted 28/28 + GlassUiRenderTest 2/2; full suite on the
  final code (counts recorded at finish); ledger rows `single-instance-handover`
  / `window-geometry-memory` / `window-placement-rules` (sampled, via the
  JUnit commands) each with a hand-seeded failing run in `verify/red/`;
  `AppInstance.kt` waived as one-line wiring to the tested helper.
- Not released at that point (owner had not asked yet); released same night (see next
  entry) after the owner explicitly asked for commit + release.

## 2026-12-16 — v10.3.0 released (11 assets, unsigned)

- Minor bump 10.2.0 → **10.3.0**, tag `v10.3.0-isdm` (commit `b35ca19`);
  `release-check.sh v10.3.0-isdm` OK. Full suite on the final code: **1,383 run,
  0 failures** (core 795, capture 75, manager 44, app 469; 210 platform-skipped).
- CI run 49925280508 (both macOS DMGs + Chrome/Firefox extension zips) green first
  try, attaching to its draft-prerelease release as usual.
- Local builds: Windows MSI via `build-bundle.ps1 -Type msi -SkipBuild` (WiX 7.0.1
  prepended to PATH per the 10.0.1 lesson, unsigned — no `ISDM_SIGN_PFX`);
  Linux deb/rpm/Arch/tar.gz/flatpak via `build-linux.sh -s` in Docker (Engine
  29.10.2; Docker Desktop needed starting first — `Start-Process ...Docker
  Desktop.exe`, daemon answered after ~45s).
- Staged 10 files under release names in `build/release-10.3.0/` (CI assets
  downloaded back first), `SHA256SUMS.txt` generated with 10 entries, uploaded
  the six local installers + sums one file per `gh` call, published with
  changelog notes, promoted with `gh api -X PATCH ... -f make_latest=true` —
  API latest now returns v10.3.0-isdm.
- Verified after publish by re-downloading the MSI + arm64 DMG + sums from the
  live release into a fresh temp dir: MSI `691ba0fe…`, DMG `91bb329f…`, both
  match SHA256SUMS. Assets (11): MSI, 5 Linux packages, arm64 + x64 DMGs, both
  extension zips, sums.
  https://github.com/yourbossdonpely/isdm/releases/tag/v10.3.0-isdm
- Still open user-side: signing accounts/secrets, store submissions, manual GUI
  smoke items on the new installers, announce posts.
