# UprisingCore – Player Gameplay Systems

Java 21 · Paper 1.20.4 · Maven · package `com.uprisingmc.core` (new code lives in `com.uprisingmc.core.features`).

All new data is stored in **separate files**; existing `playerdata/*.yml`, `shop.yml`, `config.yml`, kits, etc. are never rewritten
(legacy `features.yml` daily/bounty/coin-history data is imported once, then left untouched).

## Data files (plugins/UprisingCore/)
| File | Content |
|---|---|
| `playerfeatures/<uuid>.yml` | stats, achievements, titles, kill effects, daily streak, missions, pass XP/claims, bonus vaults, queued items |
| `transactions/<uuid>.yml` | coin transaction history (last N entries) |
| `vaults/<uuid>.yml` | vault contents (Base64 item data) |
| `clans.yml`, `bounties.yml`, `crate-locations.yml` | clans, active bounties, placed crates |
| `trade-escrow.yml` | items currently held by an active trade (returned automatically after a crash) |
| `gameplay.yml, crates.yml, missions.yml, achievements.yml, titles.yml, killeffects.yml, seasonpass.yml` | configuration |

All writes are atomic (temp file + move) and ordered through one IO thread (`AsyncIO`).

## Systems → classes
| # | System | Classes |
|---|---|---|
| 1 | Profiles | `ProfileManager`, `ProfileGui` |
| 2 | Bounties | `BountyManager` |
| 3/4/5 | Crates, rarities, keys, shop keys | `CrateManager`, `CratePreviewGui`, `CrateAnimationGui`; shop: `ShopItem.crateKey`, `ShopManager`, `ShopGUI` |
| 6 | Leaderboards | `LeaderboardManager`, `LeaderboardGui` |
| 7 | Daily rewards | `DailyManager`, `DailyGui` |
| 8 | /pay | `PayCommand` |
| 9 | Kill effects | `KillEffectManager`, `KillEffectsGui` |
| 10 | Vaults | `VaultManager`, `VaultMenuGui` |
| 11 | Achievements | `AchievementManager`, `AchievementsGui` |
| 12 | Clans | `ClanManager` |
| 13 | Titles | `TitleManager`, `TitlesGui` |
| 14 | Missions | `MissionManager`, `MissionsGui` |
| 15 | Combat tag | existing `CombatManager` + `CombatRestrictions` |
| 16 | Trading | `TradeManager`, `TradeSession`, `TradeGui` |
| 17 | Transaction history | `LedgerManager`, `TxType`, `TransactionsGui`, `TransactionsCommand`, hooks in `EconomyManager` |
| 18 | Seasonal pass | `PassManager`, `PassGui` |

Shared infrastructure: `GameplayConfig`, `AsyncIO`, `FeatureStore`, `PlayerFeatures`, `Stat`, `ProgressManager` (stat hub that drives
missions / achievements / pass XP), `Reward`, `RewardService`, `Cosmetic`, `CosmeticProvider`, `CosmeticGui`, `FeatureGui`,
`FeatureGuiListener` (cancels + validates every click/drag in gameplay GUIs), `GameplayListener` (join/quit, `/claimitems`), `Msg`, `ItemParser`.

## Commands
`/profile [player]` · `/bounty <player> <amount>|list|check` · `/crate list|preview|keys|give|giveall|set|remove|reload` · `/leaderboard [category]` ·
`/daily [claim]` · `/pay <player> <amount>` · `/killeffects [give|take]` · `/vault [n]` (`/pv`, admin `/pv <player> <n>`) · `/achievements` ·
`/clan …`, `/cc` · `/titles [select|clear|give|take]` · `/missions [daily|weekly|season]` · `/trade <player>|accept|deny|cancel` ·
`/coinhistory [player]` · `/pass` and `/pass admin addxp|setxp|settier|info|reset|ectier|reload` · `/claimitems`

`/pay /bounty /daily /profile /leaderboard` existed in `CoreFeatures`; they now run through the new managers and were removed from
`CoreFeatures` (reports and `/ucadmin` are untouched).

## Permissions (new)
`uprisingcore.crate.use`(true) `.crate.admin` `.crate.admin.give` · `uprisingcore.vault.use`(true) `.vault.admin` `.vault.<1-10>` (grants N vaults) ·
`uprisingcore.trade` · `uprisingcore.clan` `.clan.admin` · `uprisingcore.titles` `.titles.admin` · `uprisingcore.killeffects` `.killeffects.admin` ·
`uprisingcore.achievements` · `uprisingcore.missions` · `uprisingcore.pass` `.pass.premium`(false) `.pass.admin` `.pass.enderchest.bypass`(false, not in the wildcard) ·
`uprisingcore.transactions` `.transactions.others`. Existing: `pay bounty daily profile leaderboard` plus `uprisingcore.bypass.combat`.

## Ender Chest rule
* No `/enderchest` command is registered; other plugins' `enderchest/echest/ec…` commands are blocked (`seasonpass.yml → enderchest.blocked-commands`).
* `InventoryOpenEvent` for ENDER_CHEST is cancelled unless the player's pass tier ≥ `enderchest.required-tier` (or their best tier ever, if `keep-across-seasons`).
* Admin sets the tier in `seasonpass.yml` or live with `/pass admin ectier <n>`.
* Staff inspection of another player's chest still works with the existing `uprisingcore.staff.echest`.

## Anti-duplication design
* **Crates:** prize rolled + space checked before the key is touched; key removed from a verified slot; prize paid the same tick; animation is cosmetic; crate blocks protected from break/explosion/pistons; keys can't be placed.
* **Trading:** offered items leave the inventory into server-side escrow (mirrored to disk); all clicks are cancelled and re-implemented; any offer change resets ready/confirm; final swap re-validates coins and space and happens in one tick; every exit path returns items.
* **Vaults:** one `Inventory` instance per vault no matter how many viewers; saved on close/quit/every 5 s while changed/shutdown; optional blocked materials; no use in combat/trade.
* **Rewards (daily, missions, achievements, pass, bounty, clan bank):** claimed-flag/balance is saved *before* the payout.
* Items that don't fit are queued persistently (`/claimitems`), never dropped.

## Known limitations
* A hard server crash can still lose up to the last ~5 s of vault changes / 30 s of non-critical stat updates (critical claims are saved immediately).
* Leaderboards for coins/kills/etc. refresh every `leaderboards.refresh-seconds`.
* Premium pass track is permission based (`uprisingcore.pass.premium`); there is no built-in payment flow for it.
* Crate keys are stackable and identical per crate (no per-key serial), so a duplication bug in *another* plugin could duplicate keys.
