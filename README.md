<p align="center">
  <img src="branding/isdm-gold-icon.png" height="140" alt="ISDM logo — gold down-arrow"/>
</p>

<h1 align="center">Internet Supreme Download Manager by Don PELY (ISDM)</h1>

<p align="center">
  <b>Fast, resumable downloads in a frosted-glass macOS-style UI — free and open-source forever.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/yourbossdonpely/isdm?style=flat-square" alt="Latest release"/>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux-gold?style=flat-square" alt="Platforms"/>
  <img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="GPL-3.0"/>
  <img src="https://img.shields.io/badge/UI-frosted%20glass-1D1D1F?style=flat-square" alt="Frosted glass UI"/>
  <img src="https://img.shields.io/badge/Java-25-ED8B00?style=flat-square" alt="Java 25"/>
  <img src="https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=flat-square" alt="Kotlin 2.3"/>
  <img src="https://img.shields.io/badge/Maven-3-C71A36?style=flat-square" alt="Maven 3"/>
</p>

<p align="center">
  <img src="docs/screenshots/main-light.png" alt="ISDM download list, light theme"/>
</p>

> **Status:** v10.3.0 published — starts without false port-8597 scares, denser
> frosted glass readable over any wallpaper, and the window reopens exactly as
> left (maximized, monitor, minimized). Frameless traffic-light windows on every
> screen, instant light/dark switching (no restart).
> Installers remain unsigned for now (see `docs/SIGNING.md`).
> Desktop only (Windows / macOS / Linux); mobile was removed from scope.
> Next: signed installers ([plan](docs/V1-RELEASE-PLAN.md),
> [signing steps](docs/SIGNING.md)).

## What is ISDM?

ISDM is a desktop download manager for **Windows, macOS, and Linux**:

- Multi-connection segmented downloads, resume, refresh expired links
- Video grabber: HLS / DASH to MP4, torrents / magnet links, batch + bulk social downloads
- Browser integration (Chrome / Firefox / Edge / Brave) over local-only `127.0.0.1`
- Scheduler, queues, categories, checksum verify, antivirus hook, proxy + auth
- **Frosted-glass UI:** frameless translucent windows with macOS traffic-light title bars (close/minimize/zoom), pill toolbar with a Light/Dark toggle that applies instantly, progress filling behind the status words, and a clearly highlighted selected row — in light and dark glass themes
- System Monitor: processes, memory, and performance pages, each with its own accent colors
- Insights dashboard: lifetime totals, speed charts, biggest files, category breakdowns, failed count, CSV export
- In-app updates: new releases download and install inside the app, no GitHub trip needed
- Self-updating Video download: yt-dlp is kept current in the background (once a day)

GPL does not mean "no one can sell it" — it means anyone who distributes it must also share source under the same license. That keeps ISDM free and open forever.

## Screenshots

The download list in light glass — frameless window, traffic lights top-left, wide pill toolbar:

![ISDM download list, light theme](docs/screenshots/main-light.png)

The same window in dark glass:

![ISDM download list, dark theme](docs/screenshots/main-dark.png)

Settings — every window carries the same traffic-light glass title bar:

![ISDM Settings](docs/screenshots/settings.png)

New download — address, file name, destination, segments:

![ISDM New download dialog](docs/screenshots/new-download.png)

Insights — lifetime totals, live speed, last-14-days bars, category donut, biggest files:

![ISDM Insights dashboard](docs/screenshots/insights.png)

## Icon

Gold rounded-square, black interior, gold down-arrow with sparkles. Used for app, installers, and README.

- `branding/isdm-gold-icon.png` — canonical (JPG alongside for README/docs)
- `assets/icons/isdm-gold-icon.jpg` — app copy
- `isdm-icon.jpg` — original upload, kept for history

## Layout

```
isdm/
  source/          # the app (isdm-app, isdm-core, isdm-manager, isdm-capture, browser-extension, packaging)
  branding/        # gold icon + theme specs
  docs/            # plans, signing, accessibility, smoke test, help pages
  scripts/         # release-check.sh (tag/version guard, checksums), contrast.sh
  assets/icons/
  README.md LICENSE ATTRIBUTION.md CHANGELOG.md PACKAGING.md APPCDS.md
```

## Docs map

| File | What it covers |
|---|---|
| [`docs/V1-RELEASE-PLAN.md`](docs/V1-RELEASE-PLAN.md) | what's left before the stable release |
| [`docs/HANDOFF-2026-12-10.md`](docs/HANDOFF-2026-12-10.md) | session handoff: current state, the toolbar + over-100% investigations, pending fixes, feature backlog |
| [`docs/100X.md`](docs/100X.md) | 100x Engineer Skill setup: vendored submodule, install, invocation, updates |
| [`docs/SIGNING.md`](docs/SIGNING.md) | installer signing: current state + steps |
| [`docs/SMOKETEST.md`](docs/SMOKETEST.md) | the 15-minute manual pass before a tag |
| [`docs/ACCESSIBILITY.md`](docs/ACCESSIBILITY.md) | measured contrast, keyboard, screen readers |
| [`docs/BUNDLE-SIZE.md`](docs/BUNDLE-SIZE.md) | what is inside an installer, and why |
| [`PACKAGING.md`](PACKAGING.md) | build scripts, runtimes, MSI/macOS/Linux packaging |
| [`APPCDS.md`](APPCDS.md) | class-data archives: recording, dumping, verifying |
| [`guide/app-build.md`](guide/app-build.md) | running build log |
| [`CHANGELOG.md`](CHANGELOG.md) | release history |
| [`docs/STORE-SUBMISSION.md`](docs/STORE-SUBMISSION.md) | browser-store click-list |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) · [`SECURITY.md`](SECURITY.md) | how to help, how to report |

## Glass UI

The UI follows the vendored design system in [`docs/theme-design/`](docs/theme-design/DESIGN-SYSTEM.md)
(NetMonitor's macOS frosted-glass tokens): frameless translucent windows with 24px corners,
82%-opacity panel material, white cards, blue `#0A84FF` as the down/primary color, pill controls,
and traffic-light title bars. The gold survives as the brand icon and legacy theme specs in
`branding/`; the shipped themes live in
`source/isdm-app/src/main/resources/isdm/app/themes/FlatMacLightLaf.properties` and
`FlatMacDarkLaf.properties`. Theme switching is instant (toolbar pill or Settings); screenshots
above are real captures of this build (sources in `docs/screenshots/`).

## Build from source

Requirements: JDK 25 (Maven toolchain) + Maven.

```bash
# 1. Point Maven at JDK 25
cp source/packaging/toolchains.sample.xml ~/.m2/toolchains.xml   # then edit jdkHome

# 2. Build (fat jar)
mvn -q -pl source/isdm-app -am package -f source/pom.xml

# 3. Run
java -jar source/isdm-app/target/isdm-app.jar
```

Packaging scripts (Windows / Linux / Flatpak / macOS) live in `source/packaging/`.
Before tagging: `bash scripts/release-check.sh <tag>` (fails when the tag and
`currentVersion` disagree), and `bash scripts/release-check.sh --checksums build/dist`
to write `SHA256SUMS.txt` for the exact files you upload.

## Development rule: everything goes through 100x (solo)

**Standing rule for this repository (maintainer decision, 2026-12-10): no code is
written or changed outside the [100x Engineer Skill](docs/100X.md) workflow**
(vendored at `tools/100x-engineer-skill`). Nothing gets built without going
through the 100x system.

- Every change — feature, fix, or refactor — runs as a 100x run in **solo
  mode**: the model in the chat builds, verifies, and judges its own work in
  writing. No subagents, helpers, or second judge models.
- Per run: `100x init`, then immediately `100x run set mode solo` (one-way for
  the run). Challenges are written before fixes; `100x finish` must accept the
  run before the change counts as done.
- Evidence over claims: tests, renders/screenshots for UI work, and the
  challenge files are the record. "Done" without evidence is not done, and
  agent changes that bypassed the run do not get merged.

## Build log (for humans + AI)

Every build, icon swap, packaging command, tag, and release is logged in [`guide/app-build.md`](guide/app-build.md).
Read that file first before touching any build/packaging work, and append to it every time you build.

## Releases

Latest `v10.3.0-isdm`: https://github.com/yourbossdonpely/isdm/releases/tag/v10.3.0-isdm
(Full set: Windows `.msi`, macOS `.dmg` for Apple Silicon and Intel — both built by CI,
Linux `.deb` / `.rpm` / Arch / `.tar.gz` / `.flatpak`, `SHA256SUMS.txt`, Chrome + Firefox
extension zips. The portable `isdm-app.jar` is also attached: it is an *advanced* option
for anyone who already has JDK 25, not an installer — use the installers above.)

Earlier milestones: `v0.1.0-isdm` (first preview, gold look), `v0.2.0-isdm` (first full installer set), `v0.3.0-isdm` (System Monitor preview), `v0.4.0-isdm` (Insights + in-app updates), then the `v9.2.x-isdm` line (signing pipeline, progress fixes, menu labels).

Release plan:

- Signed installers for the stable line (spec: [`docs/V1-RELEASE-PLAN.md`](docs/V1-RELEASE-PLAN.md))
- Tags + GitHub Releases with notes, images, checksums

## Contributing + lawful use

- Use ISDM only for content you own or are authorized to download. No DRM circumvention.
- No analytics, no accounts. Data stays on your machine.
- Issues / ideas welcome. Code PRs: keep the gold theme keys (`ISDM.*`) and run existing tests.

## License

**GPL-3.0-or-later**, Copyright (C) 2026 **Don PELY** — the owner and author of ISDM.
See [`LICENSE`](LICENSE) for the full text and [`ATTRIBUTION.md`](ATTRIBUTION.md) for
third-party components.

Anyone distributing ISDM or a modified version must also publish the source under
GPL-3.0. That is what keeps ISDM free and open forever; it does not stop anyone
from selling it.

<p align="center">Made for downloaders who like gold.</p>
