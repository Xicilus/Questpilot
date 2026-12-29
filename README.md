# QuestPilot

A Windows desktop app that automates Discord Quests — watch videos, do quests, and earn Orbs automatically, on a schedule, without keeping Discord open.

QuestPilot is a desktop port of the idea behind [Quest Mate](https://github.com/mineygg/quest-mate) by **mineygg** — huge credit to them for the original mobile app and the quest-automation concept. This version reimplements it for PC using Kotlin, Compose Multiplatform, and JavaFX.

## Credits

- **Idea & original app:** [mineygg](https://github.com/mineygg/quest-mate) — Quest Mate for Android
- **Desktop port:** [xicilus](https://github.com/xicilus)

> **Unofficial.** Not affiliated with, endorsed by, or sponsored by Discord Inc. Use at your own risk — automating quests may violate Discord's Terms of Service and can get accounts flagged. Prefer a small/burner account.

## Features

- **Automatic quest runs** — connects to Discord's gateway like the official desktop client, finds your active quests, and completes them with human-like pacing
- **Scheduled runs** — set an interval (e.g. every 3 days) with randomized timing
- **Embedded Discord sign-in** — log in through Discord's real page inside the app, or paste a token manually (stored AES-GCM encrypted, only ever sent to Discord)
- **System tray notifications** for run results
- **Dark / Light / System theme**
- **Webhook notifications** (optional)

## Requirements

- Windows 10/11 x64
- For the installer: nothing — it bundles its own Java runtime
- For building from source: JDK 17+

## Install

Download `QuestPilot-<version>.exe` from [Releases](../../releases) and run it — per-user install, no admin rights needed. A Start Menu shortcut is created automatically.

### Discord app companion (optional)

`QuestPilot-Companion-Setup.exe` (same release page) hooks the **official Discord desktop app** instead of running standalone: it runs quests on whichever account Discord is currently signed into, follows account switches automatically, and adds a small QuestPilot button inside Discord's header. Run the exe once, fully quit and reopen Discord, and you're done. Run it again with `/uninstall` to remove it. Requires Discord stable, PTB, or Canary — it won't touch other client mods (Vencord, BetterDiscord, etc.).

## Build from source

```powershell
git clone https://github.com/xicilus/questpilot.git
cd questmate
.\gradlew.bat packageDistributionForCurrentOS
```

The installer lands in `build\compose\binaries\main\exe\`. To just run it during development:

```powershell
.\gradlew.bat run
```

## How it works

QuestPilot impersonates the official Discord **desktop client** end-to-end (user agent, super-properties, gateway identify properties, ETF + zstd transport) so Discord sees normal desktop traffic. Quest steps are paced randomly (10–20s gaps, ~7–9.5s progress steps, 30s heartbeats) and scheduled runs get ±15% timing jitter.

Your token is stored encrypted locally in `%APPDATA%\QuestMate` and is only sent to Discord's servers.

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE). This is a modified version of [Quest Mate](https://github.com/mineygg/quest-mate); original copyright (C) 2026 mineygg. See [notices](src/main/resources/notices.txt) for third-party licenses.
