# ISDM publicity kit

Ready-to-post copy for the v9.2.4 launch. The maintainer posts these
by hand (this repo has no dev.to/X/Reddit credentials, and those
sites need a logged-in human click anyway).

## 1. dev.to article (paste whole, front matter included)

```markdown
---
title: "ISDM: the download manager I always wanted — segmented, resumable, gold"
published: false
tags: showdev, opensource, productivity, java
cover_image: https://raw.githubusercontent.com/yourbossdonpely/isdm/main/branding/isdm-gold-icon.jpg
---

Browsers treat downloads as an afterthought: one slow connection, no
resume when it breaks, and good luck saving a video. So I built the
download manager I always wanted — and it's free and open source.

**[ISDM — Internet Supreme Download Manager by Don PELY](https://github.com/yourbossdonpely/isdm)**

## What it does

- **Segmented downloads** — every file splits across parallel
  connections, so one slow lane never caps your speed.
- **Resume everything** — dead connections, expired links, restarts.
  ISDM picks up where it stopped instead of starting over.
- **Video grabber** — HLS and DASH streams saved as plain MP4 files,
  plus torrents and magnet links.
- **Browser extensions** — Chrome and Firefox send downloads and
  videos straight to the app over local-only `127.0.0.1`.
- **Manager stuff** — scheduler, queues, categories, batch downloads,
  checksum verify, proxy + auth.
- **System Monitor** — processes, memory, and performance pages.
- **Insights dashboard** — lifetime totals, speed charts, biggest
  files, category breakdowns.
- **In-app updates** — new releases download and install inside the
  app. No updater that phones home; it just reads the GitHub releases.

All of it in a gold-on-black UI, on **Windows, macOS, and Linux**.

## Private by design

No accounts. No analytics. No tracking. Your download list never
leaves your machine. GPL-3.0 licensed, free and open forever.

## Try it

Grab an installer (MSI, DMG, deb/rpm/Arch/tarball/Flatpak):

**[github.com/yourbossdonpely/isdm/releases](https://github.com/yourbossdonpely/isdm/releases)**

Stars, issues, and ideas are all welcome. What should a download
manager do that none of them do today? Tell me in the comments. 👇
```

## 2. X/Twitter launch thread (post 1, then 2–5 as replies; links counted as 23 chars)

```text
1/ I built the download manager I always wanted: multi-connection
speed, video grabber, torrents, browser extensions. Free, open
source, no accounts, no ads. Meet ISDM by Don PELY.
https://github.com/yourbossdonpely/isdm

2/ It splits every file across parallel connections, resumes dead
downloads, refreshes expired links, and saves HLS/DASH videos as
plain MP4s. The stuff browsers never bothered to do.

3/ Plus a built-in System Monitor, an Insights dashboard with speed
charts, scheduler + queues, and in-app updates. All in a
gold-on-black UI. Windows, macOS, Linux.

4/ 100% local: no analytics, no tracking, your data never leaves
your machine. GPL-3.0 — free and open forever.

5/ Grab an installer (MSI, DMG, deb/rpm/Flatpak):
https://github.com/yourbossdonpely/isdm/releases
Stars + feedback welcome. What should v10 do next?
```

## 3. Reddit (read each sub's self-promo rules first; r/software works best as a text post)

```text
Title: ISDM — free, open-source download manager for Win/Mac/Linux
(segmented downloads, video grabber, torrents)

Body: I maintain ISDM (Internet Supreme Download Manager),
a free GPL-3.0 download manager for Windows, macOS and Linux:

- Multi-connection segmented downloads with resume + expired-link refresh
- HLS/DASH video grabber (saves as MP4), torrents/magnets
- Chrome/Firefox extensions over local-only 127.0.0.1
- Scheduler, queues, batch, checksums, proxy+auth
- System Monitor + Insights dashboard, in-app updates
- No accounts, no analytics, everything stays on your machine

Installers: https://github.com/yourbossdonpely/isdm/releases
Source: https://github.com/yourbossdonpely/isdm

Happy to answer questions — and curious what your must-have
download-manager feature is.
```

Good fits: r/software, r/opensource, r/DataHoarder (lead with batch
+ resume + checksums), r/linuxapps / r/macapps (lead with native
packages). One sub per day max; reply to comments.

## 4. Hacker News (Show HN, weekday morning US time)

```text
Title: Show HN: ISDM – open-source download manager (Win/Mac/Linux)

First comment: Hi HN, I maintain ISDM, a GPL-3.0 download manager:
segmented+resumable downloads, HLS/DASH→MP4, torrents, browser
extensions, scheduler/queues, system monitor, insights dashboard.
Java/Kotlin + FlatLaf UI, jpackage installers (MSI, DMG, deb/rpm/
Flatpak), in-app updates from GitHub releases.
Try it: https://github.com/yourbossdonpely/isdm/releases
Happy to answer anything about the engine (multi-connection resume,
AppCDS-packaged JVM bundles, per-platform installers).
```
