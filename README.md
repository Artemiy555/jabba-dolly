# JABBA Dolly — Forge 1.20.1

An unofficial port of the **Dolly** from **JABBA** (Just Another Better Barrel Attempt), in the form it had in
**GT: New Horizons** (Minecraft 1.7.10), to **Minecraft 1.20.1 / Forge 47.4+**.

The dolly picks up a chest, barrel, crate or drum **together with everything inside it** and puts it down somewhere
else. Only the dolly is ported, not the JABBA barrels. It was made for a GregTech modpack (Monifactory), so it ships
with ready-made rules for GregTech CEu, AE2, EnderIO, Sophisticated Storage and Functional Storage, and with harder
recipes when GregTech is installed. It works without any of these mods too.

## Items

| Item | ID | |
|---|---|---|
| Dolly | `jabbadolly:dolly` | Unlimited uses. Sneak + right-click in the air (empty) folds it. |
| Diamond Dolly | `jabbadolly:diamond_dolly` | 6 uses, can't be folded. The only dolly that can move spawners, if the server allows it. |
| Folded Dolly | `jabbadolly:folded_dolly` | Stacks to 64. Right-click it, or craft it on its own, to get a dolly back. |

**How to use:** right-click a container to load it, right-click a block face to put it down. The block is turned to
face you; look steeply up or down to place barrels and crates vertically. The tooltip shows what the dolly is carrying.

While you carry a loaded dolly you get Slowness II and Mining Fatigue II, as in the original. A dropped loaded dolly
does not despawn and survives fire, lava and explosions.

## Recipes

Without GregTech (original recipes):

```
Dolly              Diamond Dolly
. . I              . D .        I = iron ingot          P = any planks
. P I              G G G        D = an empty Dolly      G = diamond
I I I
```

With GregTech CEu installed, the same shapes use harder materials:

```
Dolly              Diamond Dolly
. . S              . D .        S = steel plate         P = any planks
. P S              N N N        D = an empty Dolly      N = nether star plate
S S S
```

Only an **empty** dolly is accepted in the Diamond Dolly recipe, so a loaded dolly can't be crafted away with its
contents. A Folded Dolly turns back into a Dolly with a shapeless recipe.

## What can be moved

Nothing is movable unless it is allowed. Checks, in order:

1. **Spawners:** only with a Diamond Dolly, and only if `diamondDollyCanMoveSpawners = true` (off by default).
2. **Denied:** `deniedBlocks`, `deniedBlockEntityClasses` or the tag `#jabbadolly:immovable`. Deny always wins.
3. **Allowed:** `allowedBlocks`, `allowedBlockEntityClasses` or the tag `#jabbadolly:movable`.
4. Anything else stays where it is.

Allowed by default:

- vanilla chests, trapped chests and barrels, Quark chests, AE2 sky stone chests;
- Sophisticated Storage chests and barrels;
- GregTech CEu crates and drums;
- Functional Storage drawers (wooden, framed, fluid, compacting), Ender Drawer and Armory Cabinet.

Denied by default:

- spawners, Lootr containers, portals, command, structure and jigsaw blocks;
- AE2 network blocks (cables, controller, drives, interfaces, pattern providers, crafting and spatial blocks);
- GregTech multiblock parts and controllers, multiblock tanks and tank valves;
- EnderIO conduits, CB Multipart;
- Sophisticated Storage controller, links and connectors; Functional Storage controllers and controller extensions.

Server admins can change this in `config/jabbadolly-common.toml` or with datapack block tags. Block entries can be a
block id, a glob with `*` (`gtceu:*_crate`) or a tag (`#forge:chests`). Class entries are checked against the block
entity and, for GregTech machines, against the machine itself.

## Anti-dupe and protection

- Everything runs on the server; automation (fake players) is refused.
- Picking up fires a block break event and putting down fires a block place event, so claim mods such as FTB Chunks,
  spawn protection and adventure mode all apply.
- A container can't be picked up while it is open, or while another player nearby has any container screen open.
- The block entity is removed before the block, so nothing spills or duplicates.
- Double chests: one half is taken as a single chest and the other half stays a single chest with its items.
  Modded double chests that share one inventory are refused while joined.
- If placing fails, the block is reverted and the contents stay in the dolly.
- Containers with more than 256 KiB of data are refused (`maxDataBytes`), because item data is sent to clients.

## Changes compared to the original

- Rewritten for the Forge 1.20.1 API.
- The hard-coded list of movable tile entity classes and the `BlacklistedTileEntiyClassNames` option became a full
  allow/deny config with block ids, globs, tags and class names, plus datapack tags.
- Default rules for GregTech CEu, AE2, EnderIO, Sophisticated Storage, Functional Storage, Quark and Lootr.
- GregTech recipes (steel plates, nether star plates) when GregTech CEu is installed.
- Rotation works with blocks that use a `facing`, `horizontal_facing` or `subfacing` property (Titanium-based mods
  such as Functional Storage), instead of per-mod rotation code.
- New checks: claims and protection, open containers, double chests, data size limit, revert on a failed placement.
- Spawner moving is a config option and is off by default.

Config options from the original kept their meaning: `diamondDollyEnabled` (was `diamondDollyActive`),
`disableDollyFolding` (was `disableDollyStacking`), `allowVerticalPlacement`. New ones: `diamondDollyCanMoveSpawners`,
`rotateToPlayer`, `slowness`, `slownessAmplifier`, `maxDataBytes`, `busyCheckRadius`, `cooldownTicks`.

## Installation

Put the jar in the `mods` folder on the **server and on every client**. Requires Minecraft 1.20.1 and Forge 47.4 or
newer. No other dependencies.

Build from source with `gradlew build` (Java 17); the jar is written to `build/libs`. `gradlew runGameTestServer` runs
the automated tests.

## Credits and license

- **JABBA** by **ProfMobius** and the JABBA Team (RazzleberryFox, taelnia):
  https://www.curseforge.com/minecraft/mc-mods/jabba
- **GTNewHorizons/Jabba**, the 1.7.10 version this port is based on, by the GT: New Horizons team:
  https://github.com/GTNewHorizons/Jabba
- The dolly textures are taken unchanged from GTNewHorizons/Jabba.

JABBA is licensed under **CC BY-NC-SA 4.0**, and so is this port (see [LICENSE.txt](LICENSE.txt)):
**non-commercial use only**, keep the credits, and share changes under the same license.
This port is not made or endorsed by the original authors. `FORGE-MDK-LICENSE.txt` covers the Forge MDK build files.
