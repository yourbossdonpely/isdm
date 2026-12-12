# ISDM v10.0.0 — first stable gold release

Goal (from README): first STABLE gold release with **signed installers** for
Windows, macOS and Linux. This file tracks the work; check items off as they land.
(Why 10 and not 1.0.0: versions must stay above everything already shipped —
the updater and the extensions both compare numerically — so the stable line
continues at 10. See "Version story".)

## Where v0.4.0 left us

- Tag `v0.4.0-isdm` published with: isdm-app.jar + sha256, macOS DMG
  (built + auto-attached by CI), all 5 Linux packages, Windows MSI.
  (v0.1.0–v0.3.0 stay as history.)
- Full suite green: 1,345 tests, 0 failures (core 786, capture 75,
  manager 44, app 440). The torrent-timing flake was root-caused
  (AtomicIO read/write race) and fixed.
- Shipped since v0.3.0: System Monitor (processes, memory, performance),
  per-page accents, gold primary buttons/bars/titles, CI release attach.
- CHANGELOG.md and PACKAGING.md now exist (Dec 2026). Still missing:
  installer signing anywhere (see below).

## Version story

Single source of truth: `currentVersion` in
`source/isdm-app/src/main/resources/app-version.json` (now `10.1.0`). It feeds
the DMG name, deb/rpm/Arch versions, the Windows kit, the MSI `Version`,
the About dialog, the torrent peer-id, and the extension handshake.

Rules (learned the hard way — two systems compare this numerically):
- Stay on the 9.x line and keep climbing: tags `v9.x[.y][-suffix]` with a
  matching `currentVersion`. Anything at or below an installed version never
  triggers an update, so versions only ever go up from `9.0.12`.
- Never drop below `9.0.9`: both shipped extensions warn when the app reports
  older, and installed extensions can't be updated in place.
- A `-suffix` on the tag marks pre-releases (shown with the badge); the bare
  `v9.x` / `v10.0.0` tag is the stable one.
- Maven poms say `0.0.1-SNAPSHOT` (jar file names only; harmless, align never).

At release time: set `currentVersion` to the release (e.g. `9.1.0`), tag to
match (e.g. `v9.1.0-isdm` for a preview), push tag.

## Workstreams

### 1. Stabilize (agent + user)

- [x] Fix or quarantine the flaky `DownloadManagerTorrentTest` timing test.
- [x] Full suite green on a clean checkout (all 4 modules).
- [ ] Manual GUI smoke pass (user, ~15 min): launch, new HTTP download,
      video dialog, torrent window + tabs, stream dialog tabs, settings tabs,
      System Monitor 3 tabs, light + dark theme, restart (config persists).
      **The checklist is now written: `docs/SMOKETEST.md`.** Still needs a human
      at the app.
- [x] `CHANGELOG.md`: exists with v0.1.0–v0.4.0, `Unreleased` and known issues
      (the stable-entry rewrite happens when the stable tag is cut).
- [x] Decide: recover or rewrite the missing PACKAGING.md — rewritten at repo root (never in history; reconstructed from the scripts).
- [x] Fix download progress exceeding 100%: regression tests first, then the
      root-cause fix (total-size selection, bounded no-length reads) plus
      0..100 clamps in `ProgressTracker`/manager. Evidence and plan:
      `docs/HANDOFF-2026-12-10.md`. Fix and push only — **no release/tag**
      unless the user re-asks. (Done 2026-12-10: `Content-Range` total wins on
      206s, short bounded/no-length answers retry the rest by range, exact
      chunk-completion check, clamped percentages; see `TestProgressTracker`
      and `TestHttpUnknownSize`.)
- [x] Widen the main toolbar spacing (New/Clear/Sort et al. sat 5 scaled px
      apart in `AppToolBar.kt`; now 12 scaled px). Narrow-window/HiDPI still
      worth a visual check in the smoke pass.
- [x] Audit the six `//TODO: Check errors` in `DownloadsDB.kt` so `AtomicIO`
      load/save failures are surfaced, not dropped. (Done 2026-12-10: saves
      always log failures; loads log when a file exists, silent on first run.)

### 2. Sign installers (needs user accounts + secrets — agent cannot do this part)

- [x] macOS: **wired** in `release.yml` — certificate import into a temporary
      keychain, Developer ID signing (hardened runtime + timestamp), DMG signed,
      `notarytool submit --wait`, `stapler staple`/`validate`, `spctl` check, on
      both arm64 and Intel. Secrets: `MAC_CERT_P12`, `MAC_CERT_PASSWORD`,
      `AC_API_KEY_ID`, `AC_API_ISSUER_ID`, `AC_API_KEY_P8`. Skipped with a notice
      while they are absent. Steps: `docs/SIGNING.md` §1.
- [ ] macOS: create the Apple Developer Program account and the five secrets
      (user), then run a dispatch build and confirm `source=Notarized Developer ID`.
- [x] Windows: signing story researched and **wired both ways** —
      `build-bundle.ps1` signs the MSI + launcher with SignTool when
      `ISDM_SIGN_PFX` is set (local builds), and `release.yml`'s
      `desktop-windows` job (manual dispatch) signs with Azure Artifact Signing.
      Costs: $9.99/mo Basic, paid Azure subscription, individuals US/CA only.
      SignPath Foundation is the free OSS alternative.
- [ ] Windows: choose Artifact Signing vs SignPath Foundation and add the
      account/secrets (user). See `docs/SIGNING.md` §2.
- [ ] Linux (optional): GPG-sign debs/rpms, publish the public key.
      (Local Docker build proven.)

### 3. Release mechanics

- [x] `release.yml` attaches the DMG to the tag's release (proven on v0.3.0).
- [x] Windows/Linux CI jobs, or keep the proven manual builds (document which):
      **kept manual** by maintainer decision, documented in `PACKAGING.md` §0 and
      in the `release.yml` header. Only macOS is CI-built.
- [x] Intel Mac DMG: `desktop-macos-intel` job added on `macos-15-intel` with
      `fetch-jdk.sh mac-x64`.
- [x] Keep `app-version.json` `updateCheckUrl` pointing at this repo's releases
      (`yourbossdonpely/ISDM`; GitHub owner/repo lookups are case-insensitive).
- [x] Tag/version drift guard: `scripts/release-check.sh <tag>` fails when the
      tag's numeric core and `currentVersion` disagree.
- [x] `SHA256SUMS.txt` automation: `scripts/release-check.sh --checksums <dir>`.

### 4. Improvement backlog (logged 2026-12-10; detail in `docs/HANDOFF-2026-12-10.md`)

Validate current behavior before building each item — some may already partly
exist. The over-100% fix, toolbar spacing, and `DownloadsDB` audit are tracked
in workstream 1 above; signing, the smoke pass, and Linux GPG in workstreams
1–2. Everything new from the 2026-12-10 brainstorm is listed here:

Reliability:

- [x] New-download preflight: size known/unknown, range support, destination
      free space/writability, ffmpeg/yt-dlp readiness, in plain language.
      (Done 2026-12-10 for HTTP: one-byte probe on address focus-loss/show,
      result line in the dialog, probed size feeds the free-space check.)
- [x] One-click diagnostics bundle (local-only; no cookies/secrets) for bug
      reports: version, status codes, relevant headers, chunk map, retries.
      (Done 2026-12-10: Settings > Advanced > Copy diagnostics — version,
      platform, download counts, log files; no URLs/cookies by construction.)
- [ ] Server-compatibility test matrix: 200 vs bounded/unbounded 206,
      chunked/no-length, `Content-Range: */total` (416), signed-URL redirects,
      gzip, pause/resume at chunk boundaries. (Ongoing; added 2026-12-10:
      bounded-first total, overshoot past chunk bounds, wrong-`Content-Range`
      refusal, gzip whole-file decompression.)
- [x] Surface completion verification in the UI; offer repair/retry instead of
      publishing a mismatched file. (Verify button + checksum window already
      existed; the complete window now also says when a checksum is available.)
- [x] Batch: “retry failed items only” with per-item error text (check
      `BatchFilesView` first — `failedFiles` is already tracked).
      (Verified already built: row-menu Retry failed items, manager
      `retryFailedFiles`, covered by `DownloadManagerBatchTest`.)

Polish and parity:

- [x] Captured-media link refresh parity, if tracing `CapturedVideoTracker`
      shows a gap vs the HTTP `LinkRefresher`. (Gap found and fixed 2026-12-10:
      a link expired before the first byte now refreshes from its source link
      instead of failing; see `DownloadManagerRefreshLinkTest`.)
- [x] FFmpeg/tool preflight in the video dialog (`NewVideoDownloadWindow`
      TODO) with an actionable message. (Done: missing configured ffmpeg now
      stops the dialog with guidance instead of failing after the download.)
- [x] Main-toolbar accessible names/tooltips audit (after the spacing fix),
      matching what the download-row buttons already have. (Done 2026-12-10:
      text buttons already carry their labels; the icon-only menu button and
      the search field now have explicit tooltip/accessible names.)
- [x] Profile EDT/progress cadence before any “smoothness” timing change;
      progress updates are ~1/second by design. (Audited 2026-12-10: events
      arrive ~1/second per download by design and the window update is one
      record lookup plus label formatting — no hotspot found, no change.)
- [x] Verify the `DownloadManager` filename/ext TODO and the `CoreUtils`
      attachment-filename TODO; fix only if reproduced. (Verified deliberate:
      a kept user name's extension is never replaced — `TestMimeTypes` — and
      attachment names are already handled by `HeaderUtils.getFileName`.)

Distribution follow-ups:

- [ ] After Chrome/Firefox listings are live (see `docs/STORE-SUBMISSION.md`;
      retake the stale pre-gold screenshot first), point the in-app install
      buttons and update banner at the store URLs.

## Checklist (release day, in order)

1. [x] `currentVersion` → next version, commit, tag to match, push tag.
       (10.0.0 / `v10.0.0-isdm`, 2026-12-10.)
2. [x] CI macOS DMG green; Windows MSI + Linux packages built.
3. [ ] All three installers signed (macOS notarized + stapled).
       (Still pending user accounts/secrets; 10.0.0 shipped unsigned.)
4. [ ] Smoke-install each package on its OS; verify version + update check.
5. [x] Attach all assets + SHA256SUMS.txt (hash the exact release bytes); publish.
       (11 assets; MSI checksum re-verified from the live release.)
6. [ ] Announce (README/SUPPORT channels).
