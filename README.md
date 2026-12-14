# AnomalySMP

A Paper PvP plugin with three evolving Anomalies: **VOID**, **VOLTAGE**, and **AIR**. The project targets Paper 1.21.11 and Java 21.

## Build and download

Requires Java 21 and Maven 3.9+:

```bash
mvn --batch-mode clean package
```

The output is `target/AnomalySMP.jar`.

GitHub Actions builds the plugin on pushes to `main`. To download the latest build:

1. Open the repository's **Actions** tab.
2. Open the latest **Build AnomalySMP** run with a successful status.
3. Download the `AnomalySMP-plugin` artifact.
4. Put `AnomalySMP.jar` in the Paper server's `plugins` folder and restart.

## Requirements

- Paper 1.21.11
- Java 21
- Vault and a compatible economy plugin for Trader purchases and Gold-priced upgrader crafting. Without Vault, the plugin remains usable, but those currency transactions are safely disabled.

## Player commands

| Command | Description |
|---|---|
| `/anomaly roll` | Run the Anomaly roller |
| `/anomaly abilities` | Show your current Anomaly stage and ability controls |
| `/anomaly progress` | Show kills needed for the next stage and deaths until regression |
Your Anomaly passives remain active regardless of where its Gem is stored in your inventory. Use Shift + Left Click for the first ability and Shift + Right Click for the second ability. For the third ability, place your matching Anomaly Gem in your offhand and right-click with an empty main hand. The Gem occupies the offhand slot while in use, so it cannot be used at the same time as a shield.
| `/anomaly trust <player>` | Send a mutual-trust request |
| `/anomaly trust accept <player>` | Accept a trust request |
| `/anomaly trust deny <player>` | Deny a trust request |
| `/anomaly trust remove <player>` | Remove mutual trust |
| `/anomaly trust list` | List trusted players |
| `/anomaly trust requests` | List pending requests |

## Administrator commands

All commands below require `anomaly.admin`.

| Command | Description |
|---|---|
| `/anomaly give <player> <VOID|VOLTAGE|AIR>` | Assign a specific Anomaly |
| `/anomaly random <player>` | Assign a random Anomaly |
| `/anomaly rollall` | Start rolls for eligible online players |
| `/anomaly setstage <player> <1-3>` | Set a player's stage |
| `/anomaly upgrader <player> <2|3>` | Give a Stage 2 or Stage 3 Upgrader |
| `/anomaly rerolltoken <player>` | Give a Reroll Token |
| `/anomaly giveitem <player> <item>` | Give FRAGMENT, CRYSTAL, CORE, REROLL, UPGRADER_2, UPGRADER_3, GEM_VOID, GEM_VOLTAGE, or GEM_AIR |
| `/anomaly ability <player> <slot> <ability>` | Set an equipped ability slot |
| `/anomaly cooldown <player> <seconds>` | Set all ability cooldowns; use 0 to reset them |
| `/anomaly reset <player>` | Reset Anomaly progression only |
| `/anomaly trader spawn` | Spawn the protected Trader at your location |
| `/anomaly trader remove` | Remove the Trader while keeping its saved location |
| `/anomaly trader respawn` | Restore the Trader at its saved location |
| `/anomaly reload` | Reload config and refresh configurable systems |

## Progression and abilities

- Stage 2 unlocks at the configured total-kill threshold or with a Stage 2 Upgrader.
- Stage 3 unlocks at the configured total-kill threshold or with a Stage 3 Upgrader.
- Deaths use a separate regression counter; kills reduce that counter.
- Stage passives stack as players evolve. Higher-stage abilities become unavailable if a player regresses below their required stage.
- Ability cooldowns are tracked individually and are not reset by changing equipped slots.
- Player progression, equipped slots, ability cooldowns, trust alliances, pending trust requests, and pending rerolls are saved.

## Ability list

| Anomaly | Stage | Active abilities |
|---|---:|---|
| VOID | 1 | Void Collapse (Shift + Left Click) |
| VOID | 2 | Void Collapse (Shift + Left Click), Void Step (Shift + Right Click) |
| VOID | 3 | Void Collapse (Shift + Left Click), Void Step (Shift + Right Click), Void Domain (Void Gem in offhand + Right Click) |
| VOLTAGE | 1 | Lightning Strike |
| VOLTAGE | 2 | Lightning Strike+, Flash Dash |
| VOLTAGE | 3 | Lightning Strike, Thunder Dash, Godstrike (Voltage Gem in offhand + Right Click) |
| AIR | 1 | Air Dash (Shift + Left Click) |
| AIR | 2 | Air Dash (Shift + Left Click), Gale Burst (Shift + Right Click) |
| AIR | 3 | Air Dash (Shift + Left Click), Gale Burst (Shift + Right Click), Tempest Slam (Air Gem in offhand + Right Click) |

VOID passives: Void Energy, Void Recovery, and Dark Matter. VOLTAGE passives: Static Charge, Arc Shield, and Overload. AIR passive: Double Jump.

## Permissions

- `anomaly.use` — player roller, ability, and trust commands (default: true).
- `anomaly.admin` — assignment, item, progression, cooldown, Trader, and reload commands (default: op).

## Trader and crafting

The Anomaly Trader is spawned with `/anomaly trader spawn`. Its protected purple-robed villager and saved location persist across restarts. The GUI sells Reroll Tokens, Anomaly Fragments, Void Crystals, and Ancient Cores. Upgraders are not sold by the Trader; they are crafted or earned through kills.

Custom materials are identified by PersistentDataContainer data, not by display name. Stage 2/3 Upgraders use the custom crafting recipes in `config.yml`, including the configured material counts and Gold costs.

## Configuration

After the first server start, edit `plugins/AnomalySMP/config.yml`. The configuration includes Anomaly availability, kill/death thresholds, ability cooldowns and values, passive values, Trader prices, crafting requirements, trust limits, and effect settings. Use `/anomaly reload` after editing.
