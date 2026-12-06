# 🎄 UprisingCore — Christmas-Themed SMP Core Plugin

A configurable Minecraft SMP core plugin for Paper 1.20.4+ (Java 21). Build and test the generated JAR on a backup server before replacing a live plugin.
Built with a consistent Christmas-themed GUI aesthetic, competitive PvP systems, and deep configurability.

---

## 📋 Features

| System | Details |
|---|---|
| **Economy** | Vault-compatible coin system, /coins top leaderboard, multiplier support |
| **Shop** | Multi-category paginated coin shop + separate villager-trade-style WeaponShop |
| **Kits** | GUI browser + in-game admin editor with live item editing |
| **Events** | KOTH, Double Coins, Kill Event — with auto-rotating scheduler |
| **Killstreaks** | Milestones at 5/10/15/20 kills, anti-abuse, coin bonuses, titles |
| **Screen Share** | Configured teleport location, freeze, flying-kick guard, auto-ban on disconnect, staff GUI |
| **Punishments** | Ban/TempBan/Unban/Kick with GUI management and confirmation dialogs |
| **Staff Tools** | Freeze, Vanish, Staff Chat, InvSee, EnderChest inspect |
| **Combat** | Anti-logout combat tagging with configurable punishments |
| **PlaceholderAPI** | 15+ `%uprisingcore_*%` placeholders for scoreboards/HUDs |

---

## 🔧 Requirements

| Requirement | Version |
|---|---|
| Java | 21+ |
| Paper / Spigot | 1.20.4 |
| **Vault** | Any (required) |
| An economy provider | EssentialsX Economy recommended |
| **LuckPerms** | Optional (any permissions plugin works) |
| **PlaceholderAPI** | Optional |

---

## 🏗️ Building from Source

### Prerequisites
- Maven 3.8+ installed
- Java 21 JDK

### Steps
```bash
git clone https://github.com/UprisingMC/UprisingCore.git
cd UprisingCore
mvn clean package -q
# Output: target/UprisingCore-1.0.0.jar
```

The maven-shade-plugin bundles all shaded dependencies automatically.
Vault, PlaceholderAPI, and Paper API are `provided` scope — supply them on the server, not in the jar.

---

## 📦 Installation

1. Download or build `UprisingCore-1.0.0.jar`
2. Place it in your server's `plugins/` folder
3. Install **Vault** and an economy plugin (e.g. EssentialsX)
4. Start the server — all config files are auto-generated in `plugins/UprisingCore/`
5. Optionally install **PlaceholderAPI** for scoreboard support

---

## 📁 File Structure

```
plugins/UprisingCore/
├── config.yml          ← General settings, PvP, spawn, modules
├── messages.yml        ← All player-facing messages (MiniMessage)
├── gui.yml             ← GUI titles, theme toggle, button labels
├── economy.yml         ← Currency name, starting balance, kill coins
├── shop.yml            ← All shop categories and items with prices
├── kits.yml            ← Kit definitions (auto-managed by /kits editor)
├── events.yml          ← KOTH, Double Coins, Kill Event settings
├── punishments.yml     ← Active bans and punishment history (auto-managed)
├── screenshare.yml     ← Chamber location, disconnect punishment settings
├── killstreaks.yml     ← Milestones, rewards, anti-abuse rules
├── playerdata/         ← Per-player YAML data files ({uuid}.yml)
├── events/             ← Reserved for future custom event configs
└── backups/            ← Reserved for future auto-backup system
```

---

## 🎮 Commands

### Player Commands
| Command | Description |
|---|---|
| `/coins` | View your balance |
| `/coins top` | View the top 10 richest players |
| `/kits` | Open the kits browser |
| `/kit <name>` | Claim a kit by ID |
| `/shop` | Open the shop |
| `/shop [category]` | Open a specific shop category |
| `/weaponshop` | Open the coin-based WeaponShop |
| `/afk` | Toggle AFK mode (1 coin per full minute) |
| `/clear` or `/ucclear` | Clear your inventory, armor, offhand, and cursor |

### Staff Commands
| Command | Permission | Description |
|---|---|---|
| `/ban <player> <reason>` | `uprisingcore.ban` | Permanently ban |
| `/tempban <player> <duration> <reason>` | `uprisingcore.tempban` | Temp ban (10m/1h/3d/perm) |
| `/unban <player>` | `uprisingcore.unban` | Unban a player |
| `/kick <player> [reason]` | `uprisingcore.kick` | Kick a player |
| `/freeze <player>` | `uprisingcore.freeze` | Freeze/unfreeze |
| `/vanish` | `uprisingcore.vanish` | Toggle vanish |
| `/staffchat [msg]` | `uprisingcore.staffchat` | Toggle/send staff chat |
| `/ss <player>` | `uprisingcore.screenshare` | Start screen share |
| `/ssgui` | `uprisingcore.screenshare` | SS management GUI |
| `/afk set` | `uprisingcore.afk.set` | Save the AFK destination |
| `/clear <player>` | `uprisingcore.clear.others` | Clear an online player inventory |
| `/weaponshop add/edit/remove/list/reload` | `uprisingcore.weaponshop.admin` | Manage custom coin trades |
| `/ucboard` | `uprisingcore.scoreboard.admin` | Edit the sidebar scoreboard |

### Admin Commands (`/uprisingcore` / `/uc`)
| Sub-command | Description |
|---|---|
| `/uc help` | Show all commands |
| `/uc reload` | Reload all configs |
| `/uc shop` | Open shop |
| `/uc kits` | Open kits GUI |
| `/uc bans` | Ban management GUI |
| `/uc screenshare` | SS management GUI |
| `/uc events` | Events management GUI |
| `/uc events start <id>` | Start a specific event |
| `/uc events stop` | Stop current event |
| `/uc events list` | List all events |
| `/uc koth setpos1` | Set KOTH capture zone corner 1 |
| `/uc koth setpos2` | Set KOTH capture zone corner 2 |
| `/uc invsee <player>` | Inspect player inventory |
| `/uc echest <player>` | Inspect ender chest |
| `/uc broadcast <msg>` | Server-wide announcement |
| `/kits editor` | Open the kit editor GUI |

| `/coins give/remove/set <player> <amt>` | Admin economy control |

---

## 🏆 PlaceholderAPI Placeholders

| Placeholder | Returns |
|---|---|
| `%uprisingcore_coins%` | Coin balance |
| `%uprisingcore_coins_formatted%` | "1,000 Coins" |
| `%uprisingcore_kills%` | Total kills |
| `%uprisingcore_deaths%` | Total deaths |
| `%uprisingcore_kdr%` | Kill/death ratio |
| `%uprisingcore_killstreak%` | Current killstreak |
| `%uprisingcore_highest_streak%` | All-time best killstreak |
| `%uprisingcore_playtime%` | Formatted playtime |
| `%uprisingcore_event_name%` | Running event name |
| `%uprisingcore_event_running%` | true / false |
| `%uprisingcore_event_time%` | MM:SS remaining |
| `%uprisingcore_coin_multiplier%` | Current multiplier (e.g. 2.0) |
| `%uprisingcore_combat_tagged%` | true / false |
| `%uprisingcore_combat_time%` | Seconds of combat tag remaining |
| `%uprisingcore_online_players%` | Online player count |

---

## 🔑 Key Permissions

| Node | Default | Description |
|---|---|---|
| `uprisingcore.*` | OP | All permissions |
| `uprisingcore.admin` | OP | Full admin access |
| `uprisingcore.shop` | Everyone | Use the shop |
| `uprisingcore.weaponshop` | Everyone | Use WeaponShop |
| `uprisingcore.weaponshop.admin` | OP | Manage WeaponShop trades |
| `uprisingcore.scoreboard.admin` | OP | Edit sidebar scoreboard |
| `uprisingcore.afk.set` | OP | Set AFK location |
| `uprisingcore.clear.others` | OP | Clear another player inventory |
| `uprisingcore.kits` | Everyone | Browse/claim kits |
| `uprisingcore.coins` | Everyone | View own balance |
| `uprisingcore.ban` | OP | Ban players |
| `uprisingcore.freeze` | OP | Freeze players |
| `uprisingcore.vanish` | OP | Vanish mode |
| `uprisingcore.vanish.see` | OP | See vanished staff |
| `uprisingcore.screenshare` | OP | Screen share tools |
| `uprisingcore.events.start` | OP | Start events |
| `uprisingcore.kits.editor` | OP | Edit kits in-game |
| `uprisingcore.kits.bypass.cooldown` | OP | Skip kit cooldowns |
| `uprisingcore.kit.vip` | — | Claim the VIP kit |

---

## ⚙️ First-Time Setup

### 1. Configure your economy provider
Ensure Vault and an economy plugin are installed before UprisingCore starts.

### 2. Set up the KOTH arena
```
/uc koth setpos1   ← stand at one corner of the capture zone
/uc koth setpos2   ← stand at the opposite corner
```

### 3. Set up the Screen Share location
```
/ssgui → "Set Screen Share Location"
(stand at the desired SS location, then click the button)
```
UprisingCore teleports the player to this location but does not place or remove blocks.

### 4. Customise kits in-game
```
/kits editor → Click a kit → Left-click to edit contents
```
Drag and drop any items into the inventory, then close to save.

### 5. Configure events
Events auto-rotate every 15–20 minutes by default.
Toggle the scheduler in `/uc events` or set `scheduler.enabled: false` in `events.yml`.

### 6. Add shop items
Edit `shop.yml` and run `/uc reload`, or the defaults provide a fully-stocked shop.

### 7. Configure WeaponShop trades
```
/weaponshop add starter_sword IRON_SWORD 1 125 <white>Iron Sword
/weaponshop edit starter_sword 150
/weaponshop remove starter_sword
/weaponshop list
```
Trades are saved in `plugins/UprisingCore/weaponshop.yml`.

---

## 🎄 Christmas GUI Theme

All GUIs use a consistent Christmas visual style:
- **Red stained glass pane** borders
- **Green stained glass pane** accents  
- **Gold** item highlights and text
- Christmas emoji decorators (🎄🎁🏆⚔)
- Confirm/Cancel dialogs before all destructive actions

Disable the Christmas theme by editing `gui.yml`:
```yaml
christmas-theme:
  enabled: false
  border-material: BLACK_STAINED_GLASS_PANE
```

---

## 📝 MiniMessage Formatting

All messages use [MiniMessage](https://docs.advntr.dev/minimessage/format.html) format.

**Common tags:**
```
<red>text</red>          → red text
<gold><bold>text</bold>  → bold gold text
<#FF5555>text            → custom hex colour
<gradient:red:blue>text  → gradient
<rainbow>text            → rainbow
```

---

## 🐛 Support & Contributing

For issues, feature requests, or contributions, open a GitHub issue or pull request.

**Discord:** discord.gg/uprising

## Added economy, AFK, scoreboard, and WeaponShop commands

- `/afk` toggles AFK mode. An administrator sets the destination with `/afk set`. Players earn **1 coin after each full minute** in AFK mode.
- `/clear` clears your inventory, armor, offhand, and cursor. `/clear <player>` clears an online player's inventory (permission required).
- `/weaponshop` opens the villager-trade-style coin shop. Admins can manage offers:
  - `/weaponshop add <id> <material> <amount> <price> [display name]`
  - `/weaponshop edit <id> <price>`
  - `/weaponshop edit <id> <material> <amount> <price> [display name]`
  - `/weaponshop remove <id>`
  - `/weaponshop list` and `/weaponshop reload`
- `/ucboard` edits the sidebar scoreboard. Use `/ucboard help` for commands. Scoreboard lines support `%player%`, `%coins%`, `%kills%`, `%deaths%`, `%online%`, and `%world%`.
- Player kills pay the configured 5 coins. Kill Event first place pays 100 coins; the other placements remain configurable in `events.yml`.
- The regular `/shop` continues to use Uprising coins. Both shops check inventory capacity before charging.

WeaponShop offers are stored in `plugins/UprisingCore/weaponshop.yml`; scoreboard settings are stored in `plugins/UprisingCore/scoreboard.yml`.
