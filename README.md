# AnomalySMP

A Paper PvP plugin with nine evolving Anomalies: **VOID**, **VOLTAGE**, **AIR**, **PYRO**, **FROST**, **EARTH**, **NATURE**, **LIGHT**, and **LUCK**.

## Requirements

- Paper 1.21.11
- Java 21
- Maven 3.9+ to build
- Vault is declared as an optional soft dependency. The plugin can load without Vault installed.

## Build

Run from the repository root:

```bash
mvn --batch-mode clean package
```

The packaged plugin is `target/AnomalySMP.jar`.

GitHub Actions builds pull requests and pushes to `main`. Download the `AnomalySMP-plugin` artifact from a successful **Build AnomalySMP** run and place `AnomalySMP.jar` in the Paper server's `plugins` directory.

## Controls

Hold the Anomaly item that matches your assigned Anomaly. Its identity is verified using its PersistentDataContainer, not its display name.

| Slot | Required hand | Input | Unlock |
|---|---|---|---|
| 1 | Main hand | Left Click (air, block, or player) | Stage 1 |
| 2 | Main hand | Right Click (air or block) | Stage 2 for the default second ability |
| 3 | Offhand | Right Click (air or block) | Stage 3 only |

- Put the Anomaly item in your offhand with the F-key hand swap or by clicking the offhand inventory slot.
- One click triggers one cast. A short two-tick debounce prevents duplicate click packets or events from casting twice.
- Left-clicking a block with the Anomaly item cancels the interaction so the block is not broken.
- Main-hand right-click uses slot 2. An offhand event never activates slot 2.
- Slot 3 only activates from an offhand right-click while the matching Anomaly item is in the offhand and the player is Stage 3.
- If the Anomaly is in the main hand and a different item is in the offhand, the offhand event does nothing.
- No sneaking or Shift key is required.

**Minecraft offhand limitation:** Minecraft may not send the offhand interaction event when the main-hand interaction with an interactable block (such as a chest, door, or button) takes priority. If that happens, slot 3 will not activate from that click. Use a right-click in the air or on a non-interactable surface instead.

Anomaly items are protected from normal drops, container transfers, crafting grids, item-frame and armor-stand placement/removal, hopper pickup/movement, dispenser movement, and inventory swapping out of the offhand. They are restored to their previous inventory slot after death and respawn. Moving the item from the main hand into the offhand is permitted.

## Player commands

| Command | Description |
|---|---|
| `/anomaly roll` | Run the Anomaly roller |
| `/anomaly abilities` | Show your Anomaly, stage, current slot assignments, and exact controls |
| `/anomaly progress` | Show kills needed for the next stage and deaths until regression |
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
| `/anomaly give <player> <anomaly>` | Assign VOID, VOLTAGE, AIR, PYRO, FROST, EARTH, NATURE, LIGHT, or LUCK |
| `/anomaly random <player>` | Assign a random Anomaly |
| `/anomaly rollall` | Start rolls for eligible online players |
| `/anomaly setstage <player> <1-3>` | Set a player's stage |
| `/anomaly ability <player> <slot> <ability>` | Set a player's ability in slot 1, 2, or 3 |
| `/anomaly upgrader <player> <2|3>` | Give a Stage 2 or Stage 3 Upgrader |
| `/anomaly rerolltoken <player>` | Give a Reroll Token |
| `/anomaly giveitem <player> <item>` | Give FRAGMENT, CRYSTAL, CORE, REROLL, UPGRADER_2, or UPGRADER_3 |
| `/anomaly cooldown <player> <seconds>` | Set all supported ability cooldowns; use 0 to clear them |
| `/anomaly reset <player>` | Reset Anomaly progression |
| `/anomaly trader spawn` | Spawn the protected Trader at your location |
| `/anomaly trader remove` | Remove the Trader while keeping its saved location |
| `/anomaly trader respawn` | Restore the Trader at its saved location |
| `/anomaly reload` | Reload configuration and restore missing default keys |

Ability slot numbers always map to the inputs in the Controls table: **1 = main-hand left-click, 2 = main-hand right-click, 3 = offhand right-click**. The selected ability must belong to the player's Anomaly and be unlocked at the player's current stage. Slot 3 cannot be assigned before Stage 3.

## Anomalies

**LUCK** is fully registered in the anomaly pool, roller, admin assignment, matching item, and ability system. Its abilities use vanilla particles and sounds; no new resource-pack model is required.

The default slot assignments are shown below. Administrators can use `/anomaly ability` to assign another unlocked ability belonging to that Anomaly to a slot.

| Anomaly | Stage 1 — Slot 1 | Stage 2 — Slot 2 | Stage 3 — Slot 3 |
|---|---|---|---|
| **VOID** | Void Collapse | Void Step | Void Domain |
| **VOLTAGE** | Lightning Strike | Flash Dash (Stage 2) → Thunder Dash (Stage 3) | Godstrike (Stage 3) |
| **AIR** | Air Dash | Gale Burst | Tempest Slam |
| **PYRO** | Flame Burst | Magma Eruption | Meteor Crash |
| **FROST** | Rimebrand | Crystal Arsenal | Glacial Cataclysm |
| **EARTH** | Stoneguard | Faultline | Titan's Grasp |
| **NATURE** | Seed of Ruin | Verdant Sanctuary | Apex Bloom |
| **LIGHT** | Solar Flash (Revelation) | Heaven's Judgment (Radiant Sanctuary) | Divine Nova (Divine Reversal) |
| **LUCK** | Loaded Shot | Fate's Gamble | Jackpot |

### Ability behavior

- **VOID**
  - **Void Collapse:** Locks onto the player you are looking at, deals heavy damage to them and nearby enemies in its configured radius, and knocks the target back.
  - **Void Step:** Teleports to a safe, clear position within its range and releases a damaging pulse at the destination.
  - **Void Domain:** Builds a temporary black-concrete arena around the caster. Enemies still inside when it seals are trapped for 20 seconds and take seal damage; the caster, trusted players, and creative/spectator players are excluded. It refuses unloaded chunks and tile-entity blocks; original blocks are restored when the domain ends, its caster leaves/dies, or the plugin shuts down. A recovery snapshot restores blocks after a server crash.
- **VOLTAGE**
  - **Lightning Strike:** Stage 1 stores one shot, Stage 2 stores two, and Stage 3 stores three. Each click fires exactly one bolt; the cooldown starts after the last shot.
  - **Flash Dash:** A fast forward dash that damages each player it hits once.
  - **Thunderstorm:** Calls multiple visual lightning strikes over the targeted area and damages players in its radius.
  - **Thunder Dash:** A stronger, longer dash that damages each player it hits once.
  - **Godstrike:** Charges a storm and unleashes a rapid lightning barrage around the caster.
- **AIR**
  - **Air Dash:** Dashes in the direction of the camera, damages players contacted along the path, and stops before unsafe blocks.
  - **Gale Burst:** Releases a radial wind blast that damages and launches nearby enemies.
  - **Tempest Slam:** Launches the caster, dives toward the ground, then creates a damaging landing shockwave.
- **PYRO**
  - **Flame Burst:** Fires a focused flame wave that damages and ignites the player directly in its path.
  - **Magma Eruption:** Erupts a damaging ring of magma and fire at the targeted location.
  - **Meteor Crash:** Creates a large fiery impact with damage, knockback, and burning.
- **FROST**
  - **Frostbite (Rimebrand):** Fires a chilling mark that damages and slows the targeted player; repeated hits build stacks until the mark shatters for additional damage.
  - **Crystal Prison (Crystal Arsenal):** Fires tracking crystal shots that damage and briefly slow the target.
  - **Absolute Zero (Glacial Cataclysm):** Creates a warning ring followed by seven icy impact zones that freeze and slow enemies caught in them.
- **EARTH**
  - **Stoneguard:** Activates damage reduction and a close-range impact pulse.
  - **Faultline:** Sends a ground fissure forward, damaging each player it reaches once.
  - **Titan's Grasp:** Slams the targeted area with a heavy earth burst.
- **NATURE**
  - **Seed of Ruin:** Sends repeated thorn strikes into enemies in the targeted area.
  - **Verdant Sanctuary:** Heals the caster and mutually trusted allies in its radius, with an initial thorn pulse against enemies.
  - **Apex Bloom:** Repeatedly sends thorn strikes into enemies in range.
- **LIGHT**
  - **Solar Flash (Revelation):** Blinds and reveals nearby enemies, then detonates a focused golden flash.
  - **Heaven's Judgment (Radiant Sanctuary):** Calls golden light pillars down onto enemies around the caster while granting Resistance to the caster and mutually trusted allies.
  - **Divine Nova (Divine Reversal):** Converts stored incoming damage into an absorption shield for the caster and allies, then releases a large golden nova that damages enemies.

Ability damage is scaled against the target's armor, armor toughness, Protection enchantments, and Resistance to aim for at least **1.5 hearts at Stage 1, 2 hearts at Stage 2, and 3 hearts at Stage 3** after those reductions. Stronger configured hits remain stronger; shields, absorption, invulnerability frames, and server-side combat plugins can still affect the final result.

### Additional VOLTAGE abilities

At Stage 3, VOLTAGE's main-hand right-click defaults to **Thunder Dash**. VOLTAGE also contains **Thunderstorm** and the Stage 2 **Lightning Strike+** compatibility ability; these are valid slot-assignment choices when unlocked. Lightning Strike itself grants one shot per cast at Stage 1, two at Stage 2, and three at Stage 3; each click fires one strike, and the cooldown begins after the final shot in that stage's set.

## Passives

- **VOID**
  - Stage 1: 15% knockback resistance.
  - Stage 2: Heal on a player kill, up to the configured cap.
  - Stage 3: Chance to add Dark Matter bonus damage to attacks.
- **VOLTAGE**
  - Stage 1: Consecutive hits build movement-speed stacks.
  - Stage 2: Arc Shield periodically reduces incoming damage and shocks an attacker.
  - Stage 3: Chance for ability damage to trigger Overload bonus damage.
- **AIR**
  - Stage 1: Double jump and fall-damage immunity.
  - Stage 2: Reduced projectile damage; a sufficiently high landing triggers a landing burst.
  - Stage 3: Knockback resistance.
- **PYRO**
  - Stage 1: Fire, lava, hot-floor, and campfire damage immunity.
  - Stage 2: Increased Anomaly ability damage.
  - Stage 3: Chance for direct attacks to ignite the target.
- **FROST**
  - Freeze immunity. Frostbite marks and slows a target; repeated hits shatter the mark.
- **EARTH**
  - 15% knockback resistance. Stoneguard provides its active defensive effect.
  - Netherforged Armor transforms equipped diamond armor at 2 hearts or less for 60 seconds (120-second cooldown), then restores the original armor data.
- **NATURE**
  - Regeneration while injured.
  - Living Roots: attackers have a chance to be briefly slowed and wrapped in leaf/vine particles when they hit the Nature wielder.
- **LUCK**
  - Loaded Shot: fires a golden shot that can ricochet through up to three enemies.
  - Fate's Gamble: creates a golden roulette zone; each of its three random outcomes damages enemies.
  - Jackpot: a rotating golden wheel effect calls repeated lightning hits and ends in a damaging shockwave.
  - Lucky Dodge: an 8% chance to completely avoid an incoming player-caused hit, including melee, projectiles, and Anomaly ability damage; 4-second internal cooldown.
  - Stage 2: Lucky Break gives attacks a 15% chance to deal bonus damage.
  - Stage 3: Seven's Favor gives Anomaly ability hits a 15% chance to trigger extra damage and a golden burst.
- **LIGHT**
  - Stage 1: Blindness immunity.
  - Stage 2: Solar Protection triggers Resistance when health falls to 5 hearts or less (60-second cooldown).
  - Stage 3: Second Dawn prevents a lethal hit, restores 2 hearts, and grants brief Resistance and Absorption (180-second cooldown).
  - Divine Nova also converts stored incoming damage into an absorption shield when activated.
- **LUCK**
  - Lucky Dodge: an 8% chance to completely avoid an incoming player-caused hit, including melee, projectiles, and Anomaly ability damage; 4-second internal cooldown.
  - Stage 2: Lucky Break gives attacks a 15% chance to deal bonus damage.
  - Stage 3: Seven's Favor gives Anomaly ability hits a 15% chance to trigger extra damage and a golden burst.
  - Jackpot calls repeated lightning hits and ends with a large golden shockwave.

## Progression and persistence

- Stage 2 and Stage 3 unlock at the configured total-kill thresholds or by using the corresponding Upgrader.
- Deaths use a separate regression counter; kills reduce that counter.
- Stage passives stack as players evolve. Abilities above the current stage are unavailable.
- Ability cooldowns, lightning-shot progress, slot assignments, progression, trust alliances, pending trust requests, and pending rerolls are saved.
- Player data, trust/Trader state, and Void Domain recovery snapshots are written using temporary files and atomic replacement where the filesystem supports it.

## Trader and crafting

The protected Anomaly Trader is spawned with `/anomaly trader spawn`. Its saved location is restored across restarts. The Trader GUI offers Reroll Tokens, Anomaly Fragments, Void Crystals, and Ancient Cores. Upgraders are crafted from Trader materials; kill thresholds also evolve players automatically.

Custom materials and Anomaly items are identified by PersistentDataContainer data, not by display name. Stage 2 and Stage 3 Upgraders use the custom crafting recipes configured in `config.yml`.

## Configuration

After the first server start, edit `plugins/AnomalySMP/config.yml`. Configuration includes:

- Available Anomalies and progression thresholds.
- Ability cooldowns, ranges, damage, and other existing ability settings.
- Passive values, Trader settings, recipes, and trust settings.
- `settings.effects.particles-enabled` to turn particles on or off.
- `settings.effects.particle-density` to scale particle density.
- `settings.effects.sounds-enabled` to turn effect sounds on or off.

Use `/anomaly reload` after editing. Missing keys are restored from the packaged defaults.
