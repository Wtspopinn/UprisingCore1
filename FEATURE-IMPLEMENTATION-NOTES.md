# UprisingCore update notes

This source update is based on the latest `UprisingCore1-AFK-WeaponShop-Fix` project. Existing player-data files and existing systems are preserved; new player-system data is stored separately in `plugins/UprisingCore/features.yml`.

## Implemented in this source

- `/pay <player> <amount>` — online player coin transfers with balance checks.
- `/bounty <player> <amount>` — place a coin bounty; a player killer receives it when the target is killed.
- `/daily` — configurable 24-hour coin reward (`features.daily-reward` in `config.yml`).
- `/profile [player]` — displays coins, bounty, kills, deaths, and highest killstreak.
- `/leaderboard [coins|kills]` — displays persistent coin and kill leaderboards.
- `/report <player> <reason>` and staff `/report close <id>` — persistent report intake and review status.
- `/ucadmin` — admin menu with report listing, basic live analytics, player-data save, and config reload.
- Coin-history records for transfers, daily rewards, and bounty placement/claim (last 100 entries per player).

## Explicit exclusions

- **Auction House is excluded and is not part of this project.**
- Tournaments are excluded.
- Ranked PvP / ELO is excluded.
- No universal `/enderchest` command is added. Ender Chest access is intended to be an unlockable Seasonal Pass reward only; that pass integration is not yet implemented in this source.

## Still not implemented

Crates and physical keys, Seasonal Pass and tier-gated Ender Chest unlocks, secure trading, missions, achievements, clans, player vaults, kill effects, custom titles, combat tag, and the full requested staff/admin suite (analytics, automated backups, broadcast manager, staff applications, audit/activity logs, staff GUI, staff notes, warning system, chat filter, alt alerts, and maintenance mode) remain unfinished. Do not treat this archive as the complete requested release.

## Build and safety status

The environment used to prepare this source did not have Maven available, so no JAR build or runtime test is claimed. Run the repository's GitHub Actions build before installing it. Back up the server and its `plugins/UprisingCore` folder before testing any update. Existing per-player YAML files are not migrated or replaced by this update.
