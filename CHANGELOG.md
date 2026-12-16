# Changelog

All notable changes to ISDM (Internet Supreme Download Manager by Don PELY).
Releases live at <https://github.com/yourbossdonpely/isdm/releases>.

## [Unreleased]

## [v10.3.0-isdm] - 2026-12-16 — port fix, denser glass, window memory

### Fixed

- **False "another program is using port 8597" errors are gone.** A second launch
  while the first instance is still starting up (port bound but not yet serving)
  now waits for it and hands over instead of reporting the port taken; a quick
  restart after quit rebinds cleanly; a genuinely foreign holder still fails fast
  with the same message. (Port 8597 itself stays fixed: the browser extensions
  hardcode it, so a silent fallback port would break browser integration.)
- **Glass is denser:** the frosted panel material went from 82% to 90% opacity in
  both themes, so text reads over any desktop while the frosted tint survives.
- **The main window reopens as it was left:** minimized state is now remembered
  and restored to the taskbar (v1 geometry files still read, with minimized
  off); maximized and monitor memory fixed for fresh profiles (defaults are
  seeded, so an immediate maximize is kept); and showing the window — second
  launch, tray, dock — now restores a minimized window instead of leaving it
  minimized.
- **Dead code removed:** the uncalled queue-submenu builders, the empty popup-menu
  stub, and the unused download-selection property in the main window, plus a
  dead parameter in the single-instance probe connection.

## [v10.2.0-isdm] - 2026-12-13 — frameless dialogs, live theme, curved list card

### Added

- **Frameless frosted-glass main window:** no legacy OS title bar. The window is
  transparent with the translucent panel inset inside it (24px corners), macOS
  traffic-light buttons (close/minimize/zoom, with hover glyphs) top-left beside
  the bold title; drag the header to move, double-click to zoom, resize from any
  edge or corner. Platforms without per-pixel translucency keep the old frame.
- **Instant light/dark switching:** the top-bar Light/Dark pill (and Settings >
  Theme) now applies immediately in the running app — no restart prompt. The
  saved config still decides the theme at startup.
- **Curved download-list card:** the white list box clips to 18px rounded corners
  that follow the window's edges instead of poking square over the glass.
- **Every dialog is frameless glass too:** Settings, New Download, About, and all
  other windows carry the same traffic-light title bar (top-left) and frosted
  panel; the legacy accent band is gone. Close/minimize/zoom keep each window's
  own semantics.

### Fixed

- **Toolbar labels can no longer clip:** pill buttons are sized from the measured
  label text plus icon and padding (recomputed when the theme/fonts change), and
  the window's minimum width follows the toolbar's measured minimums — full
  “New/Clear/Sort/Settings” labels at minimum width and at 150% UI scale.
- **Selected download row is unmistakable:** deeper selection tint in both
  themes, a 4px accent bar, and a bold title on the selected row.
- **Sidebar scrolls invisibly:** no scrollbar in the sidebar panel (mouse wheel
  still scrolls), per the design system's primary-panel rule.

## [v10.1.0-isdm] - 2026-12-12 — glass redesign, filling progress, theme toggle

### Added

- **Glass redesign:** frosted light/dark themes translated from the NetMonitor
  theme-design tokens (vendored in `docs/theme-design/`): translucent-style panel
  surfaces, white cards, blue as the down/primary color (progress included), pill
  toolbar buttons and search field, and the retro gold top band removed from the
  main window.
- **Progress fills up where the words are:** in the download list the
  “Downloading %” status now carries a blue fill that grows behind the text,
  and the progress window’s ring fills as a wedge behind its percentage.
- **Light/Dark toggle in the top bar**, right after Settings: one click saves
  the opposite mode and offers an immediate restart into it (theme changes
  apply at startup, as Settings already notes).

### Fixed

- **Toolbar buttons no longer clip:** New/Clear/Sort/Settings keep their full
  label width (the search field shrinks first) and the main window has a
  minimum width, so “New” and “Clear” always read in full.
- **Glass toolbar pills are visible buttons:** the toolbar renders pill buttons
  with readable outlines in both themes (the previous `JToolBar` styling left
  them as bare text), and the dark sidebar/list selection is the intended blue
  tint instead of a saturated purple (FlatLaf hex order corrected).
- **Status text no longer vanishes at the fill edge:** the filled half of
  “Downloading %” is drawn with the clip reset between text halves, so every
  letter stays readable across the fill boundary in both themes.
- **Empty list invites the next action:** a fresh profile now reads
  “No downloads — click New to add one” instead of only naming the problem.

## [v10.0.1-isdm] - 2026-12-10 — update checker fix, self-update flow

### Fixed

- **Ranged answers are validated:** a 206 whose `Content-Range` start/end does
  not match the requested range (or runs past the stated total) is refused
  instead of writing the wrong bytes at a chunk's offset.
- **Gzip answers are decompressed:** a whole-file gzip-encoded answer (which
  OkHttp would not transparently decode because our requests carry `Range`)
  now arrives as the decoded file instead of raw compressed bytes.
- **Update check no longer reports a false "up to date".** When GitHub's API
  refused the check (its unauthenticated rate limit rejects shared IPs for
  hours), the checker now falls back to the latest-release redirect and
  synthesizes this machine's installer URL; if both paths fail, the manual
  check says so instead of claiming the app is current.
- **Self-update flow:** a found update now downloads itself in the background
  with a full-width loading bar at the bottom of the window, then asks to
  restart and install. The download is verified against the release's
  `SHA256SUMS.txt` (the checksums URL was previously dropped before download).
- The window re-checks for updates daily while it stays open (in addition to
  the startup check); a tucked-away banner stays tucked for that version.

## [v10.0.0-isdm] - 2026-12-10 — 10.0.0

### Added

- **New-download preflight:** the HTTP dialog probes the server with a one-byte
  range request and shows the size (when stated) and whether resume is
  supported; a probed size also feeds the destination free-space check.
- **Copy diagnostics** (Settings > Advanced): a version/platform/download-count
  summary for bug reports — no URLs, cookies or headers by construction.
- **Expired-link refresh at zero progress:** a captured link that expired
  before the first byte now refreshes from its source link and starts, instead
  of failing immediately.
- **ffmpeg preflight:** the video dialog now stops with guidance when ffmpeg
  muxing is on but the configured executable is missing, instead of failing
  after the download.
- The download-complete window now says when a checksum is available to verify.

### Fixed

- **Download progress can no longer exceed 100%.** A bounded 206 answer no
  longer has its part length mistaken for the whole-file total, chunked
  (no-length) answers stop at the expected chunk bound instead of counting
  extra bytes, a cleanly-ended short answer retries the rest by range, and
  every reported percentage is clamped to 0–100.
- **Main toolbar spacing:** New / Clear / Sort / Settings and the search/menu
  controls are now separated by 12 scaled pixels instead of 5, and the
  icon-only menu button and search field have tooltip/accessible names.
- **Download-list failures are no longer silent:** save failures are always
  logged, and load failures are logged when a list file exists.

## [v9.2.4-isdm] - 2026-12-03 — Installer docs

- Documents the installer as it exists (wizard pages, per-user and
  per-machine scope, firewall option). No code changes: the binaries
  match v9.2.3.

## [v9.2.3-isdm] - 2026-12-02 — Menu labels

- **Menus showed raw keys.** 24 labels had no English text (`MENU_FILE`, `MENU_DOWNLOAD`,
  `MENU_TOOLS`, `MENU_HELP`, the items under them, and `DESC_Q_TITLE`), so the menu bar and the
  File/Download/Tools/Help menus drew `MENU_ADD_URL` instead of "Add URL" and so on. Every locale
  inherited the hole; the English values are now in `lang/en.txt`.
- Installer: the wizard is Welcome → Licence → folder → firewall → Ready → Finish. The page that
  offered to remove a decade-old Microsoft Store build is gone, together with its detection and
  removal custom action.
- Documentation and build scripts brought in line with the source tree.

## [v9.2.2-isdm] - 2026-12-02 — size and progress on servers that send none

- **The total size is now read from `Content-Range`.** A chunked answer carries no `Content-Length`,
  and the downloader used to keep the size unknown for the whole transfer: the row and the ring sat at
  0% while the byte count climbed, and the file still finished. Ranged answers (`bytes a-b/<total>`,
  including the `bytes */<total>` of a 416) now state the whole size, which drives the percentage, the
  ETA and the bar.
- **When no header has a size, one range probe asks for it.** After the first answer with neither
  `Content-Length` nor `Content-Range`, ISDM sends a single `Range: bytes=0-0` request and reads the
  total from its headers (the 1-byte body is dropped). The stream itself is untouched; the size reaches
  the record through a new `ProgressInfo.size`, so the bar stops sweeping and starts counting.
- **Progress is honest while the size is unknown.** The ring sweeps for as long as the download runs
  (it used to key off the speed, which is 0 for the first second), the window title shows `[ … ]`
  instead of a fake `0%`, and the row shows the bytes and speed it does know.
- **A chunked server that supports ranges is now split** like any other sized download: the size that
  comes from `Content-Range` makes that safe, where before it had to stay one stream.
- **A resume reports its size again.** `init` is saved with the state, so a resumed download used to
  skip its first report; the first answer of every session now reaches the manager with the name and
  size it states.
- Tests: `ContentRangeTest` (parser), `TestHttpUnknownSize` (a chunked server with ranges gets a
  percentage that moves; one with neither completes with the size unknown), and
  `TestHttpSegmentedDownload.unknownSizeWithRanges_learnsTheSizeAndSplits`.

## [v9.2.1-isdm] - 2026-12-02 — Copyright holder corrected everywhere

- Every source file header now reads `// Copyright (C) 2026 Don PELY` with
  `// SPDX-License-Identifier: GPL-3.0-or-later`; 274 Kotlin files still carried
  a stale header on their first line.
- Installer metadata fixed to match: the macOS bundle copyright
  (`NSHumanReadableCopyright`), the Windows publisher/vendor, and the
  Flatpak/AppStream developer name (was "ISDM contributors").

## [v9.2.0-isdm] - 2026-12-02 — CI, signing, accessibility, licence

- Engine version 9.1.0 (`app-version.json`).
- Full troubleshooting guides for all 12 download errors, linked from the
  app's "How to fix this" button (`docs/help/errors/`).
- Smoother progress display for downloads with unknown total size
  (indeterminate bar/ring, no stuck percentage).
- README and build guide refreshed for v0.4.0.

Added:

- Insights: a **Failed** stat card and **Export CSV** of the whole history
  (`Insights.failures`, `Insights.toCsv`).
- Intel Mac DMG built by CI (`desktop-macos-intel` job, `macos-15-intel`).
- Pull-request CI: the full Maven suite runs on every PR (`pr-tests.yml`).
- `scripts/release-check.sh`: fails when a tag disagrees with `currentVersion`,
  and writes `SHA256SUMS.txt` with `--checksums`.
- `source/packaging/tools/translation-audit.sh`: coverage report per language.
- Docs: `SECURITY.md`, `CONTRIBUTING.md`, `docs/SIGNING.md`, `docs/SMOKETEST.md`,
  `docs/ACCESSIBILITY.md`, `docs/batch-downloader.md`, `docs/torrent.md`,
  `docs/TRANSMUXER-PARITY.md`, plus rewritten `PACKAGING.md`/`APPCDS.md` and
  `docs/class-list-recording.md`.

Changed:

- Accessibility: new `ISDM.accentText` (`#7A5E00` light, `#E8B923` dark) carries
  gold **text** — the bright `#C9A227` was only 2.24:1 on light surfaces. Fills,
  bands and icons keep the bright gold. Measured in `docs/ACCESSIBILITY.md`.
- Icon-only download-row buttons now have tooltips and accessible names, so
  hover text and screen readers agree.
- Stale doc citations in the build scripts and `isdm.wxs` now point at files
  that exist.

Licensing:

- ISDM is **GPL-3.0-or-later, Copyright (C) 2026 Don PELY** everywhere it is
  stated: `LICENSE`, `ATTRIBUTION.md`, `README.md`, the About dialog, the Maven
  POMs, the Linux copyright file and the Flatpak metadata.
- The browser extensions are GPL-3.0-or-later too (store listing guidance
  updated to say so).
- No permissive-licence notice remains for ISDM: the older notice block is
  gone, and the unused vendored Bootstrap/jQuery assets under `source/docs/`
  were deleted. `ATTRIBUTION.md` states GPL-3.0-or-later for ISDM's own source.
- `fonts/fa-LICENSE.txt` is now the SIL OFL 1.1 text alone, the licence that
  covers the one Font Awesome file ISDM ships (`fa-brands-400.ttf`).
- Third-party libraries and fonts keep their own licences (Apache-2.0, OFL);
  they are used by ISDM, not part of it.

Signing (prepared, switches on with secrets — `docs/SIGNING.md`):

- macOS: the DMG is signed with a Developer ID identity, submitted to Apple's
  notary service with an App Store Connect API key, `stapler`-stapled and checked
  with `spctl` on both architectures. Without secrets the build stays ad-hoc
  signed exactly as before.
- Windows: `build-bundle.ps1` signs the MSI and the launcher with SignTool when
  `ISDM_SIGN_PFX` is set; a manual-dispatch CI job builds and signs the MSI with
  Azure Artifact Signing (formerly Trusted Signing).
- Both paths are skipped, with a notice, while the secrets are absent.

Housekeeping:

- Removed the stale `isdm.zip`/`isdmb4.zip`/`isdmold.zip` archives, the leftover
  WiX cache, the personal icon files and the empty `source;C/` folder from the
  working tree.

## [v0.4.0-isdm] - 2026-11-30 — Insights and in-app updates

Added:

- Download Insights dashboard: lifetime totals, live speed, 14-day bars,
  category donut, biggest files.
- In-app updates: new releases download inside the app, verify against
  SHA256SUMS, then restart to install — no GitHub trip needed.
- Modern folder picker in the Windows installer destination step.
- Bigger Windows icons that fill their canvas like other apps.
- Both browser extension builds (`isdm-chrome.zip`, `isdm-firefox.zip`)
  ship on the release; one-click install from Settings → Browsers.

Fixed:

- Dead extension links and the broken sidebar support link.
- Orphaned `TestContentRangeTotal` left behind by the Content-Range revert — it
  made the suite red on `main`.
- Installers now carry the full license text.

Branding:

- App display name is now "Internet Supreme Download Manager by Don PELY".

## [v0.3.0-isdm] - 2026-11-29 — System Monitor preview

Added:

- System Monitor: processes, memory, and performance pages, each with
  its own accent colors (menu).
- Gold primary buttons, gold progress bars everywhere, themed dialog
  titles.
- CI attaches the macOS DMG to releases automatically.

Fixed:

- Flaky-test race in crash-safe storage reads.

## [v0.2.0-isdm] - 2026-11-29 — Full installer set

Added:

- macOS (Apple Silicon) DMG, built by a new CI job on a Mac runner:
  ad-hoc signed, `isdm-app://` + `magnet:` schemes and `.torrent`
  files registered, trimmed runtime.
- Linux x86_64 packages: `.deb`, `.rpm`, Arch, `.tar.gz`, `.flatpak`.
- Gold icon everywhere, including the DMG and the Windows `.ico`.

Fixed:

- Speed limiter now holds the requested KB/s on multi-segment downloads
  instead of running up to 2x faster.
- Full suite green on Windows for the first time: 1,326 tests,
  0 failures.

## [v0.1.0-isdm] - 2026-11-28 — Gold preview

Added:

- Champagne Gold (light) and Black Gold (dark) themes; gold selection
  cards, category-hue file tiles, recolored toolbar.
- Gold bands on the main window, download/progress/complete dialogs,
  and notifications; new gold app icon set.
- First System Monitor (processes, memory, performance pages in menu).
- Desktop focus: Windows, macOS, Linux (mobile removed).
- Windows `.exe` + `.msi`, Linux `.deb`, portable jar.

License: GPL-3.0-or-later (see `LICENSE` and `ATTRIBUTION.md`).

## Known issues

- Installers are **unsigned**: Windows shows "Unknown publisher", and
  the macOS DMGs are ad-hoc signed only (first launch needs right-click
  → Open). The signing pipeline is wired on both platforms and switches on
  as soon as the Developer ID / Azure Artifact Signing secrets exist (see
  `docs/SIGNING.md`).
- Browser extensions are not in the Chrome/Firefox stores yet: install
  from Settings → Browsers, or load the release zips by hand (Firefox
  needs Developer Edition or Nightly until the store listing ships).
- Linux packages are unsigned.
