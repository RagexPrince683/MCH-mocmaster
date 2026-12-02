# Getting Started with MC Helicopter Overdrive+

This guide explains the basic workflow for installing, finding, placing, and operating the mod's content.

## 1. Install the mod and assets

MC Helicopter Overdrive+ is code plus MCHeli-style content assets. The Java mod registers systems, items, commands, entities, and rendering; the content pack provides most vehicle definitions, models, textures, HUD files, sounds, and recipes.

Expected content folders include:

```text
assets/mcheli/hud
assets/mcheli/weapons
assets/mcheli/helicopters
assets/mcheli/planes
assets/mcheli/ships
assets/mcheli/tanks
assets/mcheli/vehicles
assets/mcheli/item
assets/mcheli/throwable
assets/mcheli/models
assets/mcheli/textures
assets/mcheli/sounds
assets/mcheli/sounds.json
```

In a normal Minecraft install, put UniMixins 0.3.1, the mod jar, and matching content in `mods/`.
In the development repository, put the UniMixins runtime jar in `devmods/`; the code expects editable
assets under `build/run/mods/mcheli/`.

## 2. Start the game once

The first launch creates `config/mcheli.cfg`. The mod writes the file back out with current defaults, command permission examples, damage multipliers, ignored projectile classes, and key configuration values.

## 3. Find content in creative mode

The mod creates several creative tabs:

- `MCHeliO Item`
- `MCHeliO Recipe Items`
- `MCHeliO Helicopters`
- `MCHeliO Planes`
- `MCHeliO Ships`
- `MCHeliO Tanks`
- `MCHeliO Vehicles`

If a tab is empty or an expected vehicle is missing, verify that the matching asset folder is installed and that the content definition loaded without errors.

## 4. Craft or place the Drafting Table

The mod registers a **Drafting Table** and a lit Drafting Table variant. The Drafting Table is the main recipe interface for MCHeli content when recipes are enabled.

Default Drafting Table recipe:

```text
"R  ", "PCP", "F F", R, redstone, C, crafting_table, P, planks, F, fence
```

Set `ItemRecipe_DraftingTable` in `mcheli.cfg` to change or disable the recipe according to the recipe parser behavior used by your pack.

## 5. Place and use vehicles

- Creative-mode players place non-UAV vehicles instantly after the normal placement checks. Survival-mode players retain the configured placement delay, except for vehicle types such as turrets whose item definitions already opt into instant placement.
- UAV vehicle items are not placed with the normal hold-to-deploy flow. Large UAVs must be placed and controlled from a UAV Station; small UAVs use a UAV Station or Portable UAV Controller when supported.
- If `PlaceableOnSpongeOnly = true`, vehicle placement is restricted to sponge blocks.
- Global speed scalars are controlled by `AllHeliSpeed`, `AllPlaneSpeed`, `AllShipSpeed`, and `AllTankSpeed`.
- Fuel and ammunition requirements are controlled by content definitions and global `InfinityFuel`/`InfinityAmmo` settings.

## 6. Default controls

Rebind MCHeli actions in Minecraft **Options → Controls**. The **Controls** shortcut in MCHeli
Settings opens the same screen. The main defaults are:

| Native action | Default |
| --- | --- |
| Throttle up / forward and throttle down / reverse | W / S |
| Steer left and steer right | A / D |
| Switch seat / mode | H |
| Hover / brake / eject, depending on the vehicle | Space |
| Fire vehicle weapon | Right click |
| Use handheld item or lock vehicle target | Left click |
| Previous weapon / next weapon | Middle click / G |
| Weapon mode / zoom out | X |
| Zoom / fold wings | Z |
| Change camera mode | C |
| Lock vehicle doors | O |
| Toggle active radar | P |
| Sneak (dismount while mounted) | Hold the Minecraft Sneak binding for three seconds. The HUD shows the remaining time. |
| Dismount / unload crew | Y |
| Flares, chaff, maintenance and active protection | V |
| Vehicle auxiliary | F |
| Free Look / Plane Look Ahead | Left Control / Left Alt |
| Open vehicle inventory | R |
| Landing gear | B |
| Load vehicle rack / unload vehicle rack | J / U |
| Team scoreboard / manage teams | L / M |

Open the vehicle inventory and select **MCHeli Settings** for camera, HUD, graphics, and other
preferences. Outside a vehicle, use the Forge Mods screen or assign **Open MCHeli settings**
in Controls. The settings shortcut starts unbound.

## 7. Useful first configuration changes

For survival-friendly servers:

```text
Explosion_DestroyBlock = false
Collision_DestroyBlock = false
InfinityAmmo = false
InfinityFuel = false
PlaceableOnSpongeOnly = true
```

For creative testing:

```text
InfinityAmmo = true
InfinityFuel = true
EnableDebugBoundingBox = true
```

## 8. Next steps

- Read [Configuration Reference](configuration.md) for defaults and server/client impact.
- Read [Command and Permission Reference](commands.md) before granting admin tools.
- Read [Server Administration Guide](server-administration.md) for safe server defaults.
