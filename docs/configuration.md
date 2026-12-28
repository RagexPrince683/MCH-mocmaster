# Configuration Reference

## Active radar control

**Toggle active radar** in Minecraft Controls toggles pilot-controlled active radar and defaults to **P**, because **R** is already the
vehicle GUI control. Passengers cannot toggle radar. Vehicles without configured equipment reject
the control. The shared vehicle control HUD displays `Radar ON` or `Radar OFF` from the synchronized
vehicle state alongside the currently configured radar key; the line remains available while
radar is off so the pilot or valid remote controller can turn it back on. Disabling radar removes the
vehicle's RWR emission but leaves passive RWR enabled.

Open **MCHeli Settings** from the vehicle inventory or the Forge Mods screen. You can also bind
**Open MCHeli settings** in Minecraft Controls. The six settings categories are General, Camera,
HUD, Graphics, Gameplay, and Advanced. Settings are staged until **Apply** or **Done**. **Cancel**
discards edits since the last save. Category and full resets also stage changes for review.
After clicking a slider, use the left and right arrows to fine-tune its value.

Use **Options → Controls** for keybindings, or open it using the shortcut in MCHeli Settings.
On first client startup with the new controls, each valid old `Key...` entry in `config/mcheli.cfg`
is imported when the corresponding native entry does not already exist. Valid mouse codes and
explicitly unbound actions carry over. A successful save records migration in
`config/mcheli-keybindings-migrated`. Minecraft then loads and saves the bindings in the
instance's `options.txt`. Native Controls flags duplicate physical keys even when vehicle contexts
are mutually exclusive. For example, vehicle movement and vanilla movement intentionally use the
same defaults.

Vehicle- or definition-specific settings and server rules still use `config/mcheli.cfg` and the
existing content pack files. Gameplay displays the synchronized rules for the current world.
The player's HUD marker preference is independent of server permission. A server that turns off
entity markers overrides all clients' marker preferences.

In **HUD → Edit HUD Layout**, ride or control a vehicle to preview its HUD. Drag to move elements,
use the wheel to resize, and right-click to add or remove an element from the selection. Drag a box
from empty space to select several elements. Hold Shift to add the box or Control to toggle it.
Arrow keys nudge the selection. Hold Shift for larger steps. Tab hides or shows the toolbar.
**Done** saves the layout separately
from the settings screen. **Reset Selected** and **Reset Layout** stage the default positions and
scales for the selection or the profiles shown during that edit.

## Editing workflow

1. Start the game/server once.
2. Stop the game/server.
3. Edit `config/mcheli.cfg`.
4. Restart, or use `/mcheli reconfig` for server-side reloadable settings.

Client preferences exposed in MCHeli Settings can be changed and applied during play.

## Value formats

- Booleans use `true` or `false`.
- Block/material lists are comma-separated names.
- `HitMarkColor` uses `Alpha, Red, Green, Blue`, each clamped to 0-255.
- `CommandPermission` uses `commandName:Player1, Player2`.
- Damage factors use either a plain multiplier such as `1.0` or a multiplier with an entity-class filter, depending on the existing config format.
- Tank and turret fall damage is server-side vehicle behavior, not a separate config key: impacts above three effective blocks use the vehicle fall damage source and scale from current health, configured gravity/gravity-in-water, downward acceleration, and landing speed.

## General options

| Option | Default | Notes |
| --- | --- | --- |
| `TestMode` | `false` | Development/test toggle. |
| `EnableCommand` | `true` | Enables `/mcheli` subcommands. |
| `EnableNEIHandler` | `true` | `true` registers the MCHeli vehicle ammunition recipe and usage handler in NotEnoughItems; `false` prevents the handler from registering. Changing NEI registration requires a client restart and is not applied by `/mcheli reconfig`. |
| `PlaceableOnSpongeOnly` | `false` | Restricts vehicle placement to sponge blocks. |
| `ItemDamage` | `true` | Enables item damage behavior for applicable MCHeli items. |
| `ItemFuel` | `true` | Enables fuel item behavior. |
| `AutoRepairHP` | `0.0` | Global auto-repair HP value/threshold. |
| `AutoRepairEnabled` | `false` | Auto-repair feature toggle. The source contains a commented older initialization and an active generated-config entry. |
| `Explosion_DestroyBlock` | `true` | Allows explosions to destroy blocks. |
| `Explosion_FlamingBlock` | `true` | Allows explosions to create flaming blocks. |
| `PiercingBlockHardnessLimit` | `10.0` | Stops a piercing projectile when the impacted block's hardness is greater than or equal to this limit. Negative hardness always stops piercing. This check does not control block destruction. |
| `PiercingBlockBlastResistanceLimit` | `100.0` | Stops a piercing projectile when the impacted block's blast resistance is greater than or equal to this limit. The hardness and blast-resistance limits use OR logic, so either one can stop the projectile. |
| `DebugPiercingBlocks` | `false` | Logs each server-side resistance check for a piercing projectile, including weapon and block details, resistance values, remaining `Piercing`, and the `PASS` or `STOP` result. |
| `BulletBreakableBlocks` | `glass_pane, stained_glass_pane, tallgrass, double_plant, yellow_flower, red_flower, vine, wheat, reeds, waterlily` | Blocks bullets can break. |
| `Collision_DestroyBlock` | `true` | Allows collision block destruction. |
| `Collision_Car_BreakableBlock` | `double_plant, glass_pane,stained_glass_pane` | Car/vehicle collision breakable block list. |
| `Collision_Car_BreakableMaterial` | `cactus, cake, gourd, leaves, vine, plants` | Car/vehicle collision breakable material list. |
| `Collision_Tank_BreakableBlock` | `nether_brick_fence` | Tank collision breakable block list. |
| `Collision_Tank_BreakableMaterial` | `cactus, cake, carpet, circuits, glass, gourd, leaves, vine, wood, plants` | Tank collision breakable material list. |
| `Collision_EntityDamage` | `true` | Enables ordinary entity collision damage. For ground vehicle impacts, it controls damage received by vehicles outside `WeightType = Tank`. |
| `Collision_EntityTankDamage` | `false` | Allows vehicles with `WeightType = Tank` to receive direct damage in ground vehicle impacts. |
| `InfinityAmmo` | `false` | Unlimited ammunition. |
| `InfinityFuel` | `false` | Unlimited fuel. |
| `DismountAll` | `false` | Dismount behavior toggle. |
| `MountMinecartHeli` | `true` | Allows helicopters to mount/interact with minecarts where supported. |
| `MountMinecartPlane` | `true` | Allows planes to mount/interact with minecarts where supported. |
| `MountMinecartShip` | `false` | Allows ships to mount/interact with minecarts where supported. |
| `MountMinecartVehicle` | `false` | Allows vehicles to mount/interact with minecarts where supported. |
| `MountMinecartTank` | `true` | Allows tanks to mount/interact with minecarts where supported. |
| `PreventingBroken` | `false` | Prevents breakage behavior where implemented. |
| `DropItemInCreativeMode` | `false` | Allows item drops in creative mode for applicable actions. |
| `BreakableOnlyPickaxe` | `false` | Restricts breakability to pickaxe behavior where implemented. |
| `AllHeliSpeed` | `1.5` | Global helicopter speed scalar; clamped between 0 and 1000. |
| `AllPlaneSpeed` | `1000.0` | Global plane speed scalar/clamp value; clamped between 0 and 1000. Plane config speeds use `(mph / 1000) * 1.74` before this scalar is applied. AA-missile launch speed uses the matching normalized scale, `AllPlaneSpeed / 1000 * 1.74`, so the default makes AA missiles 1.74 times their configured `Acceleration`. |
| `NewFlightGravity` | `0.008` | Global per-tick downward acceleration for new-flight-model aircraft; individual vehicle configs can override with `NewFlightGravity`, `FlightGravity`, or `GravityOverride`. |
| `AllShipSpeed` | `2.0` | Global ship speed scalar; clamped between 0 and 1000. |
| `AllTankSpeed` | `1.0` | Global tank speed scalar; clamped between 0 and 1000. |
| `HurtResistantTime` | `0.0` | Hurt resistance timing; clamped from 0 to 10000. |
| `StingerLockRange` | `4988.0` | Lock range for Stinger-style light weapons. |
| `delayrangeloader` | `5` | Advanced loader timing option. Exact gameplay effect needs code-level tracing. |
| `bombletloader` | `10` | Advanced bomblet loader option. Exact gameplay effect needs code-level tracing. |
| `wrenchdropitem` | `false` | Wrench drop-item behavior toggle. |
| `placetimer` | `60` | Survival-mode vehicle hold-to-deploy timer; Creative placement is instant. |
| `RangeFinderSpotDist` | `400` | Retained legacy spot distance; inactive while entity spotting is disabled. |
| `RangeFinderSpotTime` | `15` | Retained legacy spot duration; inactive while entity spotting is disabled. |
| `RangeFinderConsume` | `true` | Retained legacy spotting consumption setting; inactive while entity spotting is disabled. |
| `EnablePutRackInFlying` | `true` | Allows rack operations during flight. |
| `EnableDebugBoundingBox` | `false` | Enables debug bounding boxes. Can be toggled in memory with `/mcheli showboundingbox`. |
| `InvertMouse` | `false` | Inverts aircraft mouse controls. |
| `MouseSensitivity` | `30.0` | MCHeli mouse sensitivity. |
| `ZoomSensitivityEffect` | `100.0` | Client-side MCHeli mouse-input zoom reduction, valid from `0` to `100`. `0` keeps the old sensitivity behavior, while `100` scales sensitivity fully against optical magnification; intermediate values blend the two behaviors. It applies to vehicle cameras (including seats, turrets, and UAV control), GLTDs, scoped light weapons, and the rangefinder without modifying vanilla Minecraft sensitivity. |
| `MouseControlStickModeHeli` | `false` | Enables stick-style mouse mode for helicopters. |
| `MouseControlStickModePlane` | `false` | Enables stick-style mouse mode for planes. |
| `MouseControlFlightSimMode` | `true` | Flight-sim mouse mode (`Yaw:key, Roll=mouse` per source comment). |
| `AutoThrottleDownHeli` | `true` | Auto-throttle-down behavior for helicopters. |
| `AutoThrottleDownPlane` | `false` | Auto-throttle-down behavior for planes. |
| `AutoThrottleDownShip` | `false` | Auto-throttle-down behavior for ships. |
| `AutoThrottleDownTank` | `false` | Auto-throttle-down behavior for tanks. |
| `SwitchWeaponWithMouseWheel` | `true` | Allows mouse-wheel weapon switching. |
| `LWeaponAutoFire` | `false` | Auto-fire behavior for light weapons. |
| `ArtilleryRangeModifier` | `1.0` | Multiplies launch speed only for weapon text files with `UseGlobalArtilleryRangeModifier = true`. Values below `0.01` are clamped to `0.01`; `1.0` keeps original range. |
| `EnableHandheld` | `true` | Enables crafting recipes for hand-held weapons and their ammunition (`Stinger`, `Javelin`, and `RPG`). Set to `false` to prevent those recipes from registering. |
| `DisableItemRender` | `1` | Valid range noted in source: `0 ~ 3`; `1` recommended. |
| `Override3DItemIcon` | `false` | Global 3D vehicle item icon override. `true` forces 3D item icons off; `false` allows per-vehicle `Enable3DItemIcon` settings. |
| `Heli3DItemIconScale` | `0.3` | Global scale multiplier for helicopter 3D item icons. |
| `Plane3DItemIconScale` | `0.1` | Global scale multiplier for plane 3D item icons. |
| `Ship3DItemIconScale` | `0.1` | Global scale multiplier for ship 3D item icons. |
| `Tank3DItemIconScale` | `0.3` | Global scale multiplier for tank 3D item icons. |
| `Turret3DItemIconScale` | `0.3` | Global scale multiplier for turret/static vehicle 3D item icons. |
| `DebugVehicleIconCache` | `false` | Logs concise lifecycle/write events plus aggregate cache, VBO preparation, capture, timing, failure, and queue diagnostics. |
| `HideKeybind` | `false` | Hides keybind display/help where implemented. |
| `RenderDistanceWeight` | `1000.0` | Render-distance weight for mod rendering. |
| `EnableVehicleLODSync` | `true` | Server switch for render-only vehicle synchronization, independent of client graphics. |
| `VehicleLODSyncDistance` | `4096.0` | Server snapshot radius in blocks (1–60,000), also capped by `AircraftLODFarDistance`. Only already loaded vehicles are considered. |
| `VehicleLODMaxVehicles` | `128` | Nearest eligible vehicles per observer (1–512). |
| `VehicleLODUpdateTicks` | `5` | Server moving-pose interval (2–40 ticks). Unchanged poses use a 200-tick recovery keyframe; membership heartbeats are separate. |
| `VehicleLODDistanceUpdates` | `true` | Use four times the base interval beyond 1,024 blocks. |
| `VehicleLODChunkBudget` | `64` | Server-wide cap (0–128) on already-loaded observed vehicle chunks retained across dimensions. Each dimension also obeys its Forge ticket depth. Zero disables retention. Does not discover saved vehicles or load a launch-to-target corridor. Leases end when no observer selects the vehicle, synchronization is disabled, the world unloads, or the server stops. |
| `EnableAircraftLODRender` | `true` | Enables client-only far-distance model displays for aircraft, tanks, turrets, and ships. |
| `AircraftLODStartDistance` | `140.0` | Distance where tracked vehicles switch to cheaper model-only rendering, with the existing hysteresis around the transition. |
| `AircraftLODFarDistance` | `60000.0` | Hard maximum detection range for render-only vehicle snapshots. Values are capped at 60,000 blocks. |
| `AircraftLODVisibilityDistance` | `60000.0` | Clear-air reference distance where Koschmieder contrast transmission reaches approximately two percent; values are capped at 60,000 blocks. |
| `AircraftLODRainVisibilityMultiplier` | `0.70` | Multiplier applied to atmospheric visibility distance in rain. |
| `AircraftLODThunderVisibilityMultiplier` | `0.45` | Multiplier applied to atmospheric visibility distance in thunder. |
| `AircraftLODThermalContrastExponent` | `0.35` | Raises atmospheric transmission to this exponent in thermal mode, improving contrast without extending the hard range. |
| `AircraftLODOpticalMinPixels` | `0.75` | Subpixel optical detection threshold, capped at one pixel for culling; geometry retains its physical dimensions. |
| `AircraftLODThermalMinPixels` | `0.35` | Subpixel thermal detection threshold, capped at one pixel for culling; geometry retains its physical dimensions. |
| `DebugVehicleLODVisibility` | `false` | Client snapshot decisions include UUID, range, projection, alpha and rejection reason, with at most eight messages/second and unchanged decisions repeated after five seconds. Global failures and server synchronization/retention diagnostics are limited to one message/second per logger. A submitted depth-tested draw does not certify that any fragment survived terrain occlusion. |
| `MobRenderDistanceWeight` | `10.0` | Mob render-distance weight; clamped to 0.1-100. |
| `CreativeTabIconItem` | `fuel` | Icon item for general tab. |
| `CreativeTabIconHeli` | `ah-64` | Icon item for helicopter tab. |
| `CreativeTabIconPlane` | `f22a` | Icon item for plane tab. |
| `CreativeTabIconShip` | `project1204` | Icon item for ship tab. |
| `CreativeTabIconTank` | `merkava_mk4` | Icon item for tank tab. |
| `CreativeTabIconVehicle` | `mk15` | Icon item for vehicle tab. |
| `DisableShader` | `false` | Disables shader usage where implemented. |
| `DefaultExplosionParticle` | `false` | Uses default explosion particles where implemented. |
| `AliveTimeOfCartridge` | `200` | Cartridge casing lifetime. |
| `HitMarkColor` | `255, 255, 0, 0` | ARGB hit marker color. |
| `SmoothShading` | `true` | Smooth model shading toggle. |
| `EnableModEntityRender` | `true` | Enables mod entity rendering. |
| `DisableRenderLivingSpecials` | `true` | Disables living-special rendering such as nameplate-related render hooks. |
| `DisplayHUDThirdPerson` | `false` | Shows HUD in third person where supported. |
| `DisableThirdPersonCameraDistChange` | `false` | Prevents MCHeli third-person camera-distance changes. |
| `EnableReplaceTextureManager` | `true` | Texture manager replacement hook. |
| `DisplayEntityMarker` | `true` | Server permission for displaying entity markers. |
| `ShowEntityMarkers` | `true` | Client preference to show entity markers when allowed by the server. On first load it inherits the old `DisplayEntityMarker` value. |
| `EntityMarkerSize` | `10.0` | Entity marker size; minimum corrected to 0. |
| `BlockMarkerSize` | `10.0` | Block marker size; minimum corrected to 0. |
| `ReplaceRenderViewEntity` | `true` | Replaces render-view entity for MCHeli camera behavior. |
| `ItemRecipe_*` | See generated config/source defaults | Recipe strings for core MCHeli items. |
| `MultiThreadedModelLoading` | `true` | Enables threaded model loading on the client. |

Piercing block resistance is checked independently of block destruction and therefore still applies when the server's `mobGriefing` game rule is `false`; existing destruction behavior continues to decide whether the block remains intact. The feature only changes the impacted projectile instance's remaining penetration distance when a limit stops it. It does not change the integer type, parser, or meaning of existing weapon `Piercing` values.

Snapshot visibility uses the active projection matrix, so scopes and other FOV magnification increase projected target size naturally. Magnification does not change real distance or atmospheric transmission. Thermal vision lowers the projected-size threshold and improves contrast, but it never extends `AircraftLODFarDistance`. Snapshot rendering retains depth testing against rendered Minecraft terrain and structures, plus distant terrain depth when supported Distant Horizons is active. Terrain absent from both rendered depth buffers cannot occlude this render-only data.

The hard LOD limit uses full three-dimensional distance: vertical separation counts exactly like horizontal separation, and a vehicle at 60,000 blocks or farther is not rendered. The snapshot system does not increase Forge's 200-block entity registration ceiling (the actual range is also capped by server view distance) and does not load distant chunks; it only reports eligible vehicles from chunks the server has already loaded. The existing optical and thermal minimum-pixel options can enlarge subpixel models up to a one-pixel apparent footprint. Set either minimum to `0` for natural apparent size in that mode; a sufficiently small distant vehicle may then occupy no visible pixel.

### Ground vehicle impact damage

The server uses horizontal closing speed along the blocked movement axis at contact. It uses velocity from before movement resolution clears the blocked component and applies the two collision damage settings independently to each vehicle. `Collision_DestroyBlock` still controls terrain breakage separately.

Direct ground vehicle damage starts above 0.18 blocks per tick of closing speed. Each vehicle takes 50 times the square of its estimated speed loss in blocks per tick before the usual hull armor and damage modifiers. The other vehicle's share of the combined `Weight`, including fitted workshop attachments, determines that speed loss. If either weight is unavailable or zero, the vehicles split the speed loss evenly. An impact that exhausts the remaining hull HP causes catastrophic destruction and uses `ExplosionSizeByCrash` for the crash blast. A value of zero suppresses the blast.

## Vehicle content-pack keys

### Agricultural attachments

Select an agricultural attachment with the normal weapon selection controls, then hold the vehicle's use-weapon control. Planters and plows work beneath their mounts. Fly the DJI Phantom Farming UAV low enough for its attachment to reach the soil.

On the Generic Tractor, **Plow Field** tills exposed dirt or grass, sets moisture to 7, and restores moisture under existing crops. **Plow and Plant** also takes the first seed compatible with the prepared soil from the tractor's 27-slot cargo chest. Sneak and interact with the tractor to open the chest. Compatible seeds include wheat, melon and pumpkin seeds, carrots, potatoes, and modded items implementing Forge `IPlantable` whose crops can be placed and supported by farmland. Planting uses the crop and starting metadata returned by the item. The HUD shows the selected seed and its remaining count or a warning when no compatible seeds are loaded. Tilling and hydration continue with an empty seed supply. Normal farmland moisture ticks still apply.

The John Deere 8RX 410 carries the DR18 as part of the vehicle. To raise or fold it, use **H** for equipment mode and **X** to select the lift or either wing. **B** raises the planter or folds the selected wing, and **Z** lowers it or unfolds the wing. The planter starts lowered and unfolded.

Load the 54-slot cargo chest with compatible seeds, then hold the use-weapon control for **Plow and Plant** while driving forward. The planter sweeps a 13.716-block swath based on its 18 rows at 30-inch spacing. Each block column is visited once per held pass. Raising the planter or folding either wing pauses soil work. The HUD shows the deployment state, selected seed, and remaining supply. The tractor still tills and hydrates when cargo runs out of seeds.

On the John Deere S770, select **Harvest Crops** and hold the use-weapon control while driving forward with the header lowered. The rotating reel indicates active harvesting. The 620F header cuts and replants ripe wheat, carrots, potatoes, nether wart, and compatible modded crops across its 6.096-block cutter bar. The combine replants with one matching seed or plantable crop from its drops, using the 54-slot cargo chest as a backup seed supply. The remaining drops go into cargo and the soil stays in place. A ripe crop stays standing when a seed is unavailable, planting is blocked, or the remaining drops cannot fit. The HUD shows header or harvesting status, occupied slots, and a cargo-full warning.

Use **Numpad 0** to enter equipment mode. Right-stick fore/aft lowers and raises the header, and right-stick left/right stows and deploys the outlet. Hold **G** with the outlet deployed to discharge cargo in slot order. Align its outlet over a lowered, accessible dump bed to transfer cargo. If there is no eligible bed under the outlet, cargo drops at the spout. Change these bindings under **MCHeli Construction Equipment** in Minecraft's Controls menu. See [construction equipment layouts](vehicle-config/tanks.md#joystick-layouts).

| Weapon key | Agricultural behavior |
| --- | --- |
| `Type` | `AgriculturalPlanter` plants wheat on farmland with air above. `AgriculturalPlow` tills exposed dirt or grass. `AgriculturalPlowPlanter` tills, hydrates and plants from cargo. `AgriculturalHarvester` collects ripe crop drops into cargo and replants the crop. `AgriculturalMower` cuts lawn vegetation and discharges drops beside the deck. |
| `DispenseItem` | Set to `wheat_seeds` for the standalone planter and a hoe such as `wooden_hoe` for either plow. For the combined attachment the hoe configures the working tool used by protection hooks. Seeds come from cargo. |
| `HydrateFarmland` | Optional for `AgriculturalPlow`, defaults to `false`. Enables moisture 7 on new or existing farmland. `AgriculturalPlowPlanter` always hydrates. |
| `DispenseRange` | Working width of a planter or plow in block columns across the vehicle's heading. Values above 16 are capped at 16. A joint-mounted planter uses its `ConstructionTool` width up to this cap. Harvesters use the cutter dimensions in `ConstructionTool`. |
| `Delay` | Minimum ticks between fixed plow and planter attempts, including misses. For a joint-mounted planter, controls renew the held pass at this interval while the server processes the swath each tick within its work budget. |
| `HarvestCrop` | Optional and repeatable for harvesters. Specify a Forge crop block's namespaced registry ID and exact mature metadata (0–15), for example `HarvestCrop = example:barley, 5`. Compatible `BlockCrops` subclasses use their growth check when no mature metadata is specified. Modded crops must have standard Forge `getDrops` behavior and a seed or plantable product that supplies the same single-block crop and its starting metadata through `IPlantable`. The soil must support that seed. |
| `Item`, `SuppliedNum`, `Round`, `MaxAmmo` | Use the existing rearm and reload rules for standalone tools. The standalone planter spends one round per placed crop, and a finite standalone plow spends one round per successful operation. The combined tool, harvester, and mower use no weapon ammunition. |

To equip another agricultural vehicle, add `AddWeapon = tr_plow_planter, -0.08, 0.12, -2.68, 1.0, 0.0`, adjust the coordinates to its implement, and set `InventorySize` to a positive multiple of nine for the cargo chest. Use `tr_plow_planter.txt` as a template for a different width or delay.

Each standalone plow or planter attempt changes at most one block. The combined tool works across its configured strip and can prepare the soil and place a crop in each column. Fixed plows and planters search up to four blocks below their mount. Joint-mounted planters use the block reached by the swept edge or the block immediately below it. The server skips protected ground and columns without the chunks needed for the edit. Agricultural attachments share a budget of 64 column checks and 16 write attempts per world tick.

Hold the use-weapon control to run the S100's **Mow Grass** attachment while stopped or driving in either direction. It cuts tall grass, ferns, their double-height variants, and single-block vanilla flowers. The server sweeps the cutting deck across the path traveled, honors block protection and `doTileDrops`, and discharges normal drops through the side chute. The mower uses the tank's fuel supply while the blades run, including when stopped. Mower-equipped tanks skip wheel trampling and destructive collision effects.

For a custom mower, mount one `AgriculturalMower` weapon on the pilot's tank at the center of the deck, at blade height. Set `MowerDeckSize = width, length` to the full local X and Z dimensions in blocks (width 0.1 to 16 and length 0.1 to 4). Set `MowerOutlet = x, y, z` to the chute exit as an offset from the weapon mount. Put the exit beyond half the deck width on either side. Use `AddPartRotWeapon` with axis `0, 1, 0` and the spindle pivot for each animated blade.

For a custom harvester, mount an `AgriculturalHarvester` weapon at the cutter and enable construction equipment. Set `ConstructionTool = harvest, headerJoint, x, y, z, minAngle, maxAngle, width, 0` using the cutter center in the rest pose and its full width along model X. Set `ConstructionHarvester = reelJoint, augerJoint, outletX, outletY, outletZ, minAngle, maxAngle` using the folded outlet coordinates and the allowed unloading angles. Define the reel as a continuous child joint of the header and the auger as a separate root joint. Use a chest-compatible `InventorySize`. The server sweeps the posed cutter between vehicle positions, checks only loaded terrain the edge touches, and applies Forge break and harvest events before capturing drops.

Craft the field equipment at the Drafting Table. Sneak and interact with each machine to open its cargo. Use **H** for equipment mode, **X** to choose a joint, and **B** / **Z** to advance or reverse that joint. Hold the use-weapon control to run the selected field operation.

| Equipment | Field operation | Cargo |
| --- | --- | --- |
| John Deere R4045 | Unfold both three-section booms and lower the boom to fertilize immature farmland crops across 36.576 blocks. Uses the normal Forge bone meal behavior. | 36 slots for bone meal and supplies |
| John Deere 2680H | Tow behind the Fastrac. Lower the disk frame and unfold its wings to till exposed grass and dirt. | 9 utility slots |
| John Deere 1590 | Tow behind the Fastrac. Close the seed lid and lower the openers to sow wheat, melon, pumpkin, carrots, potatoes, and compatible Forge seeds into prepared farmland. | 27 slots for seeds |
| John Deere W260 | Cut grass, ferns, and flowers with the 500R mower. **Collect forage** stores the output. The weapon-mode control switches to **Leave windrow**, which lays wheat forage in a row behind the header. | 27 slots for collected forage |
| John Deere 560M | Tow behind the Fastrac. Close the bale gate and run the pickup to collect W260 windrows or load wheat manually. The baler uses nine wheat per vanilla hay bale. | 27 slots for wheat and bales |
| GRIMME REXOR 6300 | Lower the six-row lifting head and drive forward to collect ripe beets supplied by Et Futurum Requiem. In vanilla 1.7.10, carrots serve as a root-crop substitute. | 54 slots for drops |
| GRIMME VARITRON 470 | Lower the four-row lifting head and drive forward to collect ripe vanilla potatoes. | 54 slots for drops |
| JCB Fastrac 8330 | Carry farm supplies or drive a chain-towed implement. | 36 cargo slots |

To hitch an implement, place it behind the Fastrac. Interact with the implement first and the tractor second using a chain, then select **Operate Towed Implement** from the driver's seat. The equipment keys address the attached implement while that tool is selected. Load and unload the implement through its own cargo inventory. The GRIMME harvesters lift and store the whole crop without reseeding. Extend the unloading conveyor and hold **G** to discharge, using the same outlet and receiver rules as the S770.

For content packs, use `ConstructionTool = agriculture, …` with an `AgriculturalSprayer` or a passive `AgriculturalCultivator`, `AgriculturalDrill`, or `AgriculturalBaler`. Mount `AgriculturalTow` on the tractor. `HarvestOnlyListedCrops = true` restricts a harvester to the exact registry names and mature metadata in its `HarvestCrop` entries. `HarvestReplant = false` lets the same tool harvest all drops without a replanting seed. `MowerCollectForage = true` gives a mower the forage modes and permits a centerline `MowerOutlet`. Use `ModeNum = 2` to enable the mode switch.

### Construction drills

The Sandvik DT1132i excavates ordinary full rock, metal, and wood blocks into its 54-slot cargo chest. Select and deploy the stabilizers before drilling. Each boom can be aimed and started individually. The server works from each angled drill tip, takes longer on harder blocks, and respects Forge break and harvest events. Drilling needs loaded terrain, `mobGriefing` enabled, and room for any drops. Use the [construction equipment configuration and controls](vehicle-config/tanks.md#construction-equipment) for joint syntax, multiple tool definitions, and the DT1132i keybinds.

## Weapon artillery range opt-in

Place the following key in an individual weapon text file to opt that weapon into the global launch-speed multiplier:

```text
UseGlobalArtilleryRangeModifier = true
```

The weapon-key default is `false`, so existing weapon files and explicitly disabled weapons retain their original speed and range. `ArtilleryRangeModifier = 1.0` also preserves the original range. `DisplayMortarDistance` controls only whether the HUD displays an impact distance; it neither classifies a weapon as artillery nor controls modifier eligibility. This is a per-weapon opt-in, not a per-vehicle setting, so one vehicle can combine a modified artillery weapon with an unchanged secondary weapon.

Mortar and rocket launcher HUDs show the predicted horizontal distance from the muzzle in blocks. The display treats one block as one meter. The prediction follows the selected barrel, current elevation, and loaded terrain. It reports the carrier's release point for timed deployments. The range is unavailable when terrain along the path is unloaded or sustained guidance determines the flight path. Projectile spread and moving entities can change the actual result.

## Weapon damage factors

Weapon text files use comma-separated `DamageFactor = type, multiplier` entries. The existing `tank`, `plane`, `vehicle`, `heli`/`helicopter`, `ship`, and `player` types are supported. `other` and `others` select non-player, non-villager living entities:

```text
DamageFactor = player, 20.0
DamageFactor = other, 3.0
```

Players and villagers use `player`. Other living entities use `other` when it is present and fall back to `player` when it is absent. Explicit aircraft and vehicle factors take priority and apply to subclasses. Nonliving entities have a factor of `1.0` unless an explicit class factor applies.

### Projectile damage category

Set `DamageCategory` in a weapon definition. The default is `Legacy`. Values are case-insensitive.

| Category | Bundled gameplay use |
| --- | --- |
| `Kinetic` | AP, APC, APCBC, APDS, APFSDS and the direct impact from APHE-family rounds. |
| `ChemicalEnergy` | HEAT, HEAT-FS and documented shaped-charge multipurpose rounds. |
| `Explosive` | HE, HE fragmentation and HESH. HESH uses the game's existing explosive behavior. |
| `Other` | Canister, smoke, practice or specialized rounds with distinct gameplay behavior. |
| `Legacy` | Default for definitions without a category. |

The weapon's stable definition ID selects its category. Display names and translations are for presentation. Direct-hit ERA uses the category to choose the bank's protection. `Power` supplies base damage and `Piercing` supplies the existing continuation count. The vehicle's armor settings and the struck hit-zone factor determine whether the direct hit has damage left to reach internal modules. [Vehicle armor and hit zones](vehicle-config/base.md#armor-and-hit-zones)

```ini
DamageCategory = Kinetic
```

## Vehicle item display and payload

Vehicle `.txt` definitions can opt individual items into or out of 3D item rendering and tune their own size after the global type scale is applied:

| Key | Default | Notes |
| --- | --- | --- |
| `Enable3DItemIcon` | `true` | Per-vehicle toggle. Set `false` to keep that vehicle on the normal flat item icon even when the global override allows 3D icons. |
| `ItemIconScaleFactor` | `1.0` | Per-vehicle 3D item icon scale multiplier, clamped to `0.01` through `100.0`. Alias: `3DItemIconScaleFactor`. |
| `MaximumExternalPayloadCapacity` | `0` | Maximum total vehicle weight, in pounds, that this vehicle can lift/tow with a chain or carry across all occupied configured racks. Rack mounting subtracts already-mounted vehicle `Weight` plus the incoming vehicle `Weight`; the remaining capacity is never allowed below zero. A value of `0` prevents chain-towing or rack-carrying other configured vehicles by default. Non-zero values are shown on the vehicle item tooltip as max payload. |
| `Weight` | `50000` | Vehicle weight, in pounds, used when another vehicle attempts to chain-tow it or mount it on a rack. Non-zero values are shown on the vehicle item tooltip. |
| `Float` | `false` | Allows a vehicle to float on water. Enabled floating is shown on the vehicle item tooltip for plane, helicopter, tank, and turret/static-vehicle items. |

## Hidden/advanced options initialized in source

These are initialized but not all are written through the active `General` array in the inspected source:

| Option | Default | Notes |
| --- | --- | --- |
| `Collision_Car_NoBreakBlock` | `torch` | Car collision no-break block list. Initialized and used by correction logic, but not written in the current `General` array. |
| `Collision_Tank_NoBreakBlock` | `torch, glowstone` | Tank collision no-break block list. Initialized and used by correction logic, but not written in the current `General` array. |
| `DespawnCount` | `25` | Initialized but not written in the current `General` array. |
| `HitBoxDelayTick` | `0` | Initialized but not written in the current `General` array. |
| `EnableRotationLimit` | `false` | Initialized but not written in the current `General` array. |
| `PitchLimitMax` | `10` | Initialized but not written in the current `General` array. |
| `PitchLimitMin` | `-10` | Initialized but not written in the current `General` array. |
| `RollLimit` | `35` | Initialized but not written in the current `General` array. |
| `RangeOfGunner_VsMonster_Horizontal` | `80` | Initialized but not written in the current `General` array. |
| `RangeOfGunner_VsMonster_Vertical` | `160` | Initialized but not written in the current `General` array. |
| `RangeOfGunner_VsPlayer_Horizontal` | `200` | Initialized but not written in the current `General` array. |
| `RangeOfGunner_VsPlayer_Vertical` | `300` | Initialized but not written in the current `General` array. |
| `FixVehicleAtPlacedPoint` | `true` | Initialized but not written in the current `General` array. |
| `KillPassengersWhenDestroyed` | `false` | Initialized but not written in the current `General` array. |

## Damage and ignored projectile entries

The generated config includes damage factor entries for:

```text
DamageVsEntity
DamageVsLiving
DamageVsPlayer
DamageVsMCHeliAircraft
DamageVsMCHeliTank
DamageVsMCHeliVehicle
DamageVsMCHeliOther
DamageMCHeliAircraftByExternal
DamageMCHeliTankByExternal
DamageMCHeliVehicleByExternal
DamageMCHeliOtherByExternal
```

If no entries are present, the code adds default `1.0` multipliers.

`IgnoreBulletHit` defaults are added when the list is empty:

```text
IgnoreBulletHit = flansmod.common.guns.EntityBullet
IgnoreBulletHit = flansmod.common.guns.EntityGrenade
```


### New-flight plane third-person chase camera

These options are client-side visual/readability settings for pilots flying planes that use the new flight/new mobility system. They do not change flight physics, stall behavior, pitch authority, throttle behavior, weapons, targeting, HUD rendering, or aircraft balance. Legacy aircraft, first-person view, helicopters, tanks, turrets, ships, passengers, and gunners keep the existing camera path unless the gated new-plane third-person pilot conditions are met.

The standard chase camera is intentionally stable: it stays behind the aircraft with configurable distance, aircraft-size scaling, speed distance scaling, collision avoidance, pitch readability, aircraft-below-center framing, and conservative roll influence. It does **not** automatically move focus based on throttle, steering input, turn rate, sideslip, or velocity direction. Situational camera movement comes from held player actions only when the matching control option is enabled:

* **Free Look** (`KeyFreeLook`, default Left Control): by default this remains the original toggle action, including in regular third person, so the view does not snap back when the key is released. Enabling **Hold Free Look** in the controls menu changes it to a held action that turns off on key release.
* **Hold Plane Look Ahead** (`KeyPlaneLookAhead`, default Left Alt): while held, the camera focus blends forward along the aircraft facing direction while the camera remains behind the aircraft at normal chase distance. Releasing the key smoothly returns to centered framing.
* **Interaction:** the new third-person chase camera no longer consumes freelook mouse movement for a custom orbit path, so freelook uses the shared aircraft freelook state instead of injecting camera-orbit deltas into flight controls. While free look is active, plane pilots can still use **A/D** to turn the aircraft in both regular controls and mouse flight-sim mode.

Recommended bindings: keep **Free Look** on a comfortable key such as Left Control, enable **Hold Free Look** only if you prefer hold-to-use behavior, and bind **Plane Look Ahead** to Left Alt, a thumb mouse button, or another hold key that can be pressed briefly during target tracking.

| Config key | Default | Purpose | Practical range |
| --- | ---: | --- | --- |
| `EnableNewPlaneThirdPersonCamera` | `false` | Enables the smooth chase camera only for third-person pilot view in new-flight planes. | `true`/`false` |
| `EnableSpeedBasedCameraDistance` | `false` | Optional speed distance scaling. Disabled by default to prevent zoom breathing with throttle/speed changes. | keep `false`; use only for small capped effects |
| `EnableNewPlaneCameraCollision` | `false` | Allows block ray tracing to shorten the camera when terrain/buildings/trees/hangars obstruct the view. | `true`/`false` |
| `EnablePlaneLookAhead` | `false` | Enables held Plane Look Ahead. This is player-initiated only, never automatic velocity/turn prediction. | `true`/`false` |
| `EnableHoldFreelook` | `false` | Enables hold-to-use Free Look globally; disabled preserves the original toggle behavior. | `true`/`false` |
| `EnableNewPlaneCameraRollInfluence` | `false` | Allows limited aircraft roll to affect the camera horizon. | `true`/`false` |
| `PlaneChaseBaseDistance` | `15.0` | Stable base chase distance in blocks before aircraft-size bonus and optional speed bonus. | default `15`; tune with wider FOV before large distance swings |
| `PlaneChaseMinDistance` | `13.0` | Minimum camera distance from the smoothed focus after scale handling, high enough to keep tails framed during slowdown. | `12`-`18` for normal chase |
| `PlaneChaseMaxDistance` | `21.0` | Maximum normal camera distance after scale and optional speed bonus. The full range is not used unless speed scaling is enabled. | `20`+ if very large aircraft need it |
| `NewPlaneCameraDebugDistance` | `0.0` | `DebugFlightControl`-only distance override for proof testing; `0` disables. Keep normal tuning in the non-debug keys. | `0` or `30`-`80` |
| `NewPlaneCameraDebugAbovePlane` | `false` | `DebugFlightControl`-only hard proof mode that places the dummy above the plane. | debug only |
| `NewPlaneCameraHeight` | `4.0` | Vertical camera offset above the combat focus. | `2`-`8`; large aircraft may prefer `6`-`12` |
| `NewPlaneCameraSideOffset` | `0.0` | Optional left/right offset for off-center chase views. | `-4`-`4` |
| `PlaneChaseSpeedDistanceScale` | `2.0` | Extra chase distance per block/tick of aircraft speed when speed scaling is explicitly enabled. | keep low; pair with `PlaneChaseSpeedDistanceMaxBonus` |
| `PlaneChaseSpeedDistanceMaxBonus` | `3.0` | Caps optional speed-based extra distance so acceleration cannot cause aggressive zoom. | `2`-`5` |
| `EnablePlaneChaseFOVOverride` | `false` | Enables the new chase-camera-only FOV override. | `true` |
| `PlaneChaseFOV` | `95.0` | Target FOV for new-flight third-person plane chase. | `85`-`105` |
| `PlaneChaseFreelookFOV` | `95.0` | Optional FOV while hold-freelook orbit is active. | usually match `PlaneChaseFOV` |
| `PlaneChaseFOVSmoothing` | `0.25` | Smoothly blends FOV entering/exiting chase and freelook. | `0.15`-`0.35` |
| `NewPlaneCameraSizeDistanceScale` | `1.25` | Extra chase distance per block of aircraft bounding-box size so larger aircraft frame comfortably. | fighters `0.5`-`1.5`, bombers `1.5`-`3.0` |
| `PlaneChaseFocusVerticalOffset` | `2.5` | Raises the chase focus above the aircraft so the aircraft sits below screen center and forward airspace remains visible. | `1`-`5` fighters/props, `3`-`8` large aircraft |
| `PlaneChaseScreenVerticalBias` | `4.0` | Raises the aim/framing point above the focus, keeping the crosshair/screen center out of the plane model. | `2`-`7`; reduce if the camera feels detached |
| `PlaneLookAheadDistance` | `12.0` | Held look-ahead focus distance along aircraft facing direction. The camera remains behind the aircraft. | `6`-`24` |
| `PlaneLookAheadSmoothing` | `0.35` | How quickly held Plane Look Ahead blends forward. | `0.20`-`0.55` |
| `PlaneLookAheadReturnSmoothing` | `0.25` | How quickly focus returns to centered chase framing after look-ahead release. | `0.15`-`0.45` |
| `FreelookReturnSmoothing` | `0.28` | How quickly released hold-freelook orbit offsets return to rear chase view. | `0.18`-`0.45` |
| `PlaneFreelookOrbitSensitivity` | `0.15` | Mouse sensitivity multiplier for hold-freelook target orbit yaw/pitch around the aircraft. | `0.08`-`0.30` |
| `PlaneFreelookYawSmoothing` | `0.28` | Smooths rendered freelook yaw separately from raw mouse target yaw. | `0.25`-`0.35` |
| `PlaneFreelookPitchSmoothing` | `0.28` | Smooths rendered freelook pitch separately from raw mouse target pitch. | `0.25`-`0.35` |
| `PlaneFreelookReturnSmoothing` | `0.18` | Smoothly blends raw and rendered orbit offsets back to rear chase after release. | `0.15`-`0.25` |
| `PlaneFreelookMaxPitchUp` | `75.0` | Clamps upward orbit pitch to prevent flips. | `60`-`80` |
| `PlaneFreelookMaxPitchDown` | `65.0` | Clamps downward orbit pitch to prevent flips. | `50`-`75` |
| `NewPlaneCameraPositionSmoothing` | `0.34` | How quickly camera position follows the desired chase point; higher values are snappier. | dogfight `0.28`-`0.50` |
| `NewPlaneCameraYawSmoothing` | `0.42` | How quickly normal chase yaw follows the aircraft-centered focus when freelook is not active. | `0.30`-`0.60` |
| `NewPlaneCameraPitchSmoothing` | `0.34` | How quickly normal chase pitch follows climbs/dives. | `0.24`-`0.50` |
| `NewPlaneCameraDistanceSmoothing` | `0.25` | How quickly speed/size/collision distance changes are restored or shortened. | `0.18`-`0.40` |
| `NewPlaneCameraFocusSmoothing` | `0.38` | How quickly the focus moves when held Plane Look Ahead is pressed/released. | `0.25`-`0.55` |
| `NewPlaneCameraPitchInfluenceSmoothing` | `0.30` | Smooths pitch influence so steep climbs/dives are readable without snapping above/below the aircraft. | `0.20`-`0.45` |
| `PlaneChasePitchInfluence` | `0.25` | Conservative pitch inheritance so the horizon feels more stable than the aircraft. | `0.15`-`0.35` |
| `NewPlaneCameraRollInfluence` | `0.12` | Conservative camera roll coupling; `0.0` keeps horizon stable and `1.0` fully rolls with the plane. | `0.0`-`0.15` for stable horizon |
| `PlaneChaseHorizonStabilization` | `true` | Documents/enables the stabilized chase-camera attitude profile. | `true` |
| `NewPlaneCameraCollision` | `false` | Deprecated compatibility alias for collision; enable with `EnableNewPlaneCameraCollision=true` for legacy config compatibility. | `true`/`false` |

Tuning guidance:

* **Fighters:** start around `PlaneChaseBaseDistance=14`-`24`, `PlaneChaseFocusVerticalOffset=2`-`4`, `PlaneChaseScreenVerticalBias=3`-`5`, `PlaneChaseSpeedDistanceScale=8`-`16`, `PlaneLookAheadDistance=10`-`16`, and keep roll influence near `0.10`-`0.18`.
* **Bombers / large aircraft:** use `PlaneChaseBaseDistance=24`-`45`, higher `NewPlaneCameraSizeDistanceScale`, a taller `NewPlaneCameraHeight`, and `PlaneChaseFocusVerticalOffset=4`-`8` so the full aircraft fits below center.
* **Jets:** use a higher max distance (`90`-`130+`), default-or-higher follow distance (`15`-`35`), and moderate held look-ahead (`12`-`24`) for target tracking without automatic drift.
* **Slow props:** keep distance lower (`12`-`22`), use modest screen bias (`2`-`4`), and keep speed scaling modest so the camera remains responsive while still framing the aircraft.


## New-flight plane mouse aim controls (currently in development)

Mouse aim is currently in development as a control foundation for fixed-wing planes using `UseNewMobilitySystem = true` only. It is disabled by default and does not affect legacy aircraft. When enabled globally, pilots can toggle it in a qualifying new-flight plane with `KeyPlaneMouseAim`; the mouse moves a separate desired aim yaw/pitch and the aircraft nose chases that aim through the existing new-flight authority, stall, energy, pitch-suppression, damping, and rotation-limit path. Advanced lead HUD polish is intentionally left for a later pass. Plane CCIP, where enabled by the aircraft ballistic computer, is a static ballistic bomb-impact pipper projected from the aircraft body frame and does not follow player freelook or mouse aim. If the predicted impact lies beyond currently loaded terrain or the ballistic trace cannot find a terrain collision during steep dives, extreme pitch angles, or high speed, CCIP continues to display by using a synthetic estimated impact based on aircraft altitude, motion/orientation-derived release velocity, bomb gravity, and acceleration; loaded real-terrain collisions still take priority and the debug overlay reports fallback state. In first-person pilot gunner mode, `KeyBombReticleMode` toggles a bomber sight that uses the same ballistic prediction, forces the first-person gunner camera yaw and pitch to the predicted impact point, locking vertical freelook to the calculated impact angle, and only appears while viewing from the gunner camera. The bomber-sight reticle is rendered as a local camera sight at screen center during this mode, so distant impact/focus points do not cull the sight itself. The bomber sight camera snap is first-person-only and remains active through short temporary unloaded-chunk or prediction gaps by reusing a recent bomber-sight impact or deriving a forward/down camera target; this fallback does not change CCIP reticle rendering or normal third-person CCIP behavior. Vehicle configs can set `EnableBombSight = false` to disable that bombsight on gunships or other non-bomber aircraft while leaving gunner mode and the normal CCIP ballistic computer behavior intact. When the bomber sight keybind hint is visible in third person, it reports `Bomb sight: OFF Third Person` to make the first-person-only requirement explicit.

This first implementation uses global client config keys. Per-plane mouse-aim overrides are not wired yet, so pack authors should tune conservatively.

| Key | Default | Notes |
| --- | --- | --- |
| `EnableMouseAimControls` | `false` | Master enable for the active-development mode; new-flight-model planes only. |
| `KeyPlaneMouseAim` | `49` | Toggle key while piloting a qualifying new-flight plane (N by default). |
| `KeyBombReticleMode` | `37` | Toggle first-person gunner bomber sight for bomb-capable planes (K by default); shown in the in-game key binding list. |
| `MouseAimSensitivity` | `0.18` | Scales raw mouse movement into desired aim yaw/pitch changes. |
| `MouseAimSmoothing` | `0.30` | Smooths desired aim motion to reduce jitter without snapping. |
| `MouseAimMaxPitchUp` | `70.0` | Nose-up aim clamp in degrees. |
| `MouseAimMaxPitchDown` | `55.0` | Nose-down aim clamp in degrees. |
| `MouseAimYawResponse` | `0.85` | Converts yaw error into yaw command before normal authority limits. |
| `MouseAimPitchResponse` | `0.85` | Converts pitch error into pitch command before normal authority limits. |
| `MouseAimAutoBankStrength` | `1.10` | Converts lateral aim error into coordinated auto-bank demand. |
| `MouseAimAutoBankMaxRoll` | `65.0` | Maximum target roll angle for auto-bank. |
| `MouseAimCenteringStrength` | `0.18` | Roll damping/leveling strength as the aim point returns toward center. |
| `MouseAimDebug` | `false` | Emits mouse-aim telemetry in the existing flight-control debug line even when `DebugFlightControl` is off. |
| `EnablePlaneMouseAimReticle` | `false` | Dedicated Forge overlay renderer draws the custom mouse-aim cursor and distinct plane/nose reticle while mouse aim is active. |
| `HideVanillaCrosshairInPlaneMouseAim` | `false` | Hides the vanilla Minecraft screen-center crosshair only in qualifying plane mouse-aim mode. |
| `PlaneMouseAimReticleTexture` | `textures/gui/plane_crosshair.png` | Texture path for the mouse aim cursor; the simple line fallback remains visible over it. |
| `PlaneMouseAimReticleScale` | `1.0` | Scales the mouse aim cursor. |
| `PlaneMouseAimReticleOpacity` | `0.90` | Mouse aim cursor opacity. |
| `PlaneNoseReticleScale` | `0.85` | Scales the plane/nose reticle drawn at screen center for the initial aligned-camera implementation. |
| `PlaneNoseReticleOpacity` | `0.70` | Plane/nose reticle opacity. |
| `PlaneMouseAimMaxScreenRadius` | `0.42` | Safe screen radius, as a fraction of the smaller screen dimension, that clamps the cursor on screen. |
| `PlaneMouseAimYawVisualRange` | `45.0` | Yaw error in degrees that maps to the configured safe screen radius. |
| `PlaneMouseAimReticleDebug` | `false` | Draws/logs reticle screen positions, aim angles/errors, and vanilla-crosshair suppression state. |

The custom cursor is required because the vanilla Minecraft crosshair is locked to screen center and would otherwise represent the plane/nose reticle, not the desired mouse-follow aim point. Mouse aim never directly sets aircraft rotation. It only generates pitch/yaw/roll commands that continue through the same new-flight control-authority, compressibility, unsupported-climb, stall, and angular-velocity integration code as other plane controls, so slow, stalled, damaged, or authority-limited aircraft may lag or fail to follow the cursor. Manual roll input is added to auto-bank in a predictable way, so roll keys remain available for corrections.

## Resource and fuel compatibility

With HBM or Ragex's Nuclear Tech fork (`hbm`) loaded, all configured recipes producing
MCHeli aluminum, steel or depleted uranium are disabled, including external-to-MCHeli
conversion recipes. The items stay registered and existing stacks remain valid MCHeli
inputs. Without that provider, aluminum and depleted uranium keep their standalone recipes;
steel is produced in the Blast Furnace. Other vanilla
material recipes and coal-fuel crafting/refilling remain available with or without tech mods.
Synthetic resource items (`item.ingot_steel`, `item.ingot_aluminum`, `plastic`, `rubber`,
`du`, `lap`, `map`, and `hap`) do not publish their generic OreDictionary declarations.
They therefore cannot stand in for processed tech-mod resources. Other addon items keep
their declared OreDictionary behavior.

Recipes referencing these eight MCHeli items also accept real external equivalents through
private `mcheliInput_*` ingredient keys. HBM/RTM registry items are resolved explicitly,
followed by other valid OreDictionary inputs in a stable order. The local fallback remains
an accepted input. Armor categories accept suitable external plates locally without claiming
that steel, stainless steel, weapon steel, Saturnite and DuraSteel are globally interchangeable.
The external depleted-uranium substitute is a whole U-238 ingot, rather than waste or a nugget.
Material resolution happens at startup; restart after changing the installed mod set.

### Vehicle steel production and casting

The Blast Furnace (`mcheli:blast_furnace`) and Steel Foundry (`mcheli:steel_foundry`)
are native multiblock machines using the original full-size machine models. They do
not require factions, claims, prestige, Xenofactions, electricity or RF. Right-click
the controller or any occupied machine section to open the controller inventory.
Their fixed processing values are independent of vehicle fuel settings. NEI pages
use the existing `EnableNEIHandler` setting and are optional.

Placement faces toward the player, with the controller one block behind the
clicked placement point. The Blast Furnace occupies a 3×3 base and five blocks of
height, with an open central shaft above its controller (41 occupied cells). Build
a 3×3 foundation of blocks with solid top faces or hoppers beneath it. Removing
support stops processing and resets its current timer until support is restored.
The foundry occupies a rotated 3×5 base and four blocks of height (60 occupied cells);
its model retains the original scaffold/crucible overhang beyond that block volume.
Leave room around and above it for the visible model and pouring animation.
All occupied cells must be loaded, replaceable, free of tile entities and entities,
and editable by the player. Failed placement consumes no machine item. Sections
have the original full-cell collision and selection bounds; the furnace shaft is open.

Craft the Blast Furnace with stone bricks around two iron ingots above a furnace
(`BIB / BIB / BFB`). Craft the foundry with iron, a bucket, four steel ingots,
a furnace and a stone slab (`IBI / SFS / SDS`, where B is the bucket and D the slab).
The foundry recipe accepts the same legitimate steel providers as vehicle recipes.

- **Blast Furnace:** insert iron ingots or iron ore in its three input slots and coal
  or charcoal in its fuel slot. Equivalent `ingotIron`/`oreIron` inputs are accepted.
  One iron becomes one steel in 300 loaded server ticks. Coal/charcoal supplies four
  operations; a coal block supplies 36, equivalent to its nine coal. Up to 256 fuel
  operations can be stored. Hoppers on any machine section insert iron from above, fuel from the sides,
  and extract steel from the three output slots below. Invalid/blocked processing
  resets its current timer without consuming iron or stored fuel.
- **Steel Foundry:** insert MCHeli steel or a legitimate external steel ingot above,
  and coal/charcoal at the sides. Each ingot melts in 21 loaded server ticks; one coal
  melts four ingots. The internal reservoir holds 32 ingots and exposes no fluid API.
  Choose a built-in reusable cast with the arrows. No mold item is consumed or needed.
  Casting takes 100 ticks and consumes steel only when the output can be delivered.
  Changing the cast or blocking the output resets casting progress. Extract below;
  the foundry also pushes output into a compatible inventory below every eight ticks.
  Components and external armor plates cannot be melted back into steel.

| Cast output (existing item ID) | Steel ingots | Used for |
| --- | ---: | --- |
| Grate (`mcheli:grate`) | 3 | Engine assemblies |
| Large spring (`mcheli:largespring`) | 3 | Engine/suspension assemblies |
| Light armor plate (`mcheli:lap`) | 5 | Chassis, armor and hull assemblies |
| Light ship hull (`mcheli:shiphull1`) | 15 | Ship crafting |
| Basic mechanic parts (`mcheli:basicmechanicparts`) | 4 | Engines, upgraded mechanics and aircraft |
| Steel rims (`mcheli:rims`) | 3 | Wheels and tank tracks |
| Tank track piece (`mcheli:tanktrackpiece`) | 2 | Tank tracks |

These seven parts have no crafting or conversion recipes; addon definitions cannot
restore those recipes. Combine them at a crafting table or the Drafting Table using
the existing recipes for engines, chassis, wheels, tracks and other larger assemblies.
Existing external armor substitutes remain valid *ingredients* through private
compatibility keys, without creating MCHeli armor or steel conversion outputs.
The foundry can also cast one stored steel ingot back into the existing private
`mcheli:item.ingot_steel` item in standalone packs. Direct crafting of steel is disabled.
No firearm barrels, small gun springs, receivers, ammunition, missiles or weapon casts
are registered by these machines.

With HBM/RTM installed, the Blast Furnace performs no production and consumes no
inputs or fuel. Obtain real steel from that provider and cast vehicle parts in the
foundry; its steel-ingot recovery cast is also disabled. MCHeli steel and armor remain
private materials with no generic OreDictionary export. Other mods must not export
these private items into generic material keys.

Machine inventories, stored fuel/steel/heat, both processing timers, the selected
cast and each section's controller link are saved in native MCHeli tile NBT. Unloaded
machines pause; a normal save/restart resumes a valid process. Breaking the controller
or any section removes the full footprint and drops the controller inventory once.
Survival breaking returns one machine item; creative breaking returns none. Breaking
loses stored heat, fuel and molten steel. Unloaded edge sections remove themselves
when their saved controller is confirmed absent on load; cleanup never force-loads
chunks. Client animation is visual-only; production and cast selection remain server-owned.
Earlier single-block MCHeli machines retain their saved inventory and process data,
but must be emptied, broken and placed again to form the new footprint. They do not
process while unformed. No automatic expansion overwrites surrounding world blocks.
Existing MCHeli material/component item IDs are preserved. XF machines and old XF
tile data are not converted or reassigned automatically.

### Petroleum fuel

Ragex's Nuclear Tech fork and HBM use the same `hbm` mod ID and registry namespace; they are
alternative providers, rather than two mods that can be loaded together. Integration is
optional and uses the provider's native fluid-container registry, including its canisters,
tanks and barrels. Numeric fluid metadata is resolved from that registry, not hardcoded.

To refill a can, right-click a partly empty MCHeli fuel can with a supported full petroleum
container in your inventory. One container is consumed, its empty is returned, and all
converted fuel remains in the can, including surplus beyond the legacy 600-unit gauge.
Vehicles consume that reserve automatically. A finite `GasPump` support vehicle can instead
consume the same full containers from cargo and retain the converted charge in its service
reserve. Empty-container overflow is dropped. Coal/charcoal refilling and coal-block service
retain their original values: 100, 75 and 900 units respectively.

Native combustion-energy ratios determine petroleum conversion, normalized to **6,000 MCH
fuel units per 1,000 mB of diesel**. Low-grade oils receive a 0.25 suitability factor,
medium-grade and gaseous products 0.5, high-grade fuels 1, and aviation-grade fuels 2.
This makes processed bulk fuels much more efficient than coal. A 16,000 mB diesel barrel
provides 96,000 units. RTM fluid-trait configuration changes also affect these ratios after
restart. Crude/hot oil, bitumen, lubricants and ungraded chemical intermediates remain
processing inputs; exotic fuels are not accepted by this petroleum integration.

Supported families include heavy/heating/reclaimed oils, petroil, naphtha, light oil,
diesel, gasoline, kerosene, reformate, xylene, refinery gas, petroleum gas, LPG, coal-derived
fuel, and processed biofuel/alcohol/syngas alternatives. Available desulfurized, cracked,
vacuum, reformed and leaded variants use their own native energy values. Only audited
products with an actual combustion grade and a registered returnable container are accepted.
There is no pipe connection or reverse MCHeli-fuel-to-native-fluid conversion: retaining
coal refilling must never let a repaired MCHeli can create real petroleum.

Identical fuel cans stack to **16**, including empties and matching partially filled cans.
Fuel level and reserve must match before cans merge. Right-click refilling separates one
can from a stack; each vehicle fuel slot equips one can, including when shift-clicking a
stack. The normal iron-and-coal can recipe remains configurable through `ItemRecipe_Fuel`;
an additional five-iron empty-can recipe is available while that recipe setting is enabled.

## Key config defaults

| Option | Default code | Default input |
| --- | --- | --- |
| `KeyUp` | `17` | W |
| `KeyDown` | `31` | S |
| `KeySubmarineAscend` | `200` | Up Arrow |
| `KeySubmarineDescend` | `208` | Down Arrow |
| `KeyRight` | `32` | D |
| `KeyLeft` | `30` | A |
| `KeySwitchGunner` | `35` | H |
| `KeySwitchHovering` | `57` | Space |
| `KeySwitchWeapon1` | `-98` | Middle Click |
| `KeySwitchWeapon2` | `34` | G |
| `KeySwitchWeaponMode` | `45` | X |
| `KeyZoom` | `44` | Z |
| `KeyCameraMode` | `46` | C |
| `KeyUnmountMob` | `21` | Y |
| `KeyFlare` | `47` | V |
| `KeyExtra` | `33` | F |
| `KeyCameraDistanceUp` | `201` | Page Up |
| `KeyCameraDistanceDown` | `209` | Page Down |
| `KeyFreeLook` | `29` | Left Control |
| `KeyPlaneLookAhead` | `56` | Left Alt |
| `KeyPlaneMouseAim` | `49` | N |
| `KeyBombReticleMode` | `37` | K |
| `KeyGUI` | `19` | R |
| `KeyGearUpDown` | `48` | B |
| `KeyPutToRack` | `36` | J |
| `KeyDownFromRack` | `22` | U |
| `KeyScoreboard` | `38` | L |
| `KeyMultiplayManager` | `50` | M |
| `KeyChaff` | `47` | V |
| `KeyMaintenance` | `47` | V |
| `KeyAPS` | `47` | V |
| `KeyUseWeapon` | `-99` | Right Click |
| `KeyAttack` | `-100` | Left Click |
| `KeyCurrentWeaponLock` | `-100` | Left Click |
| `KeyVehicleLock` | `24` | O |

`KeyEjectHeli` is initialized with `54` (Right Shift), but it is not included in the current `KeyConfig` array and therefore is not written with the generated key config.

### Gunner sight

Press semicolon to toggle **Gunner sight** while controlling a supported turret-mounted gun or straight-firing rocket. Rebind it in Minecraft Controls under MCHeli's view controls. Use the existing **Zoom** binding while the sight is active. The sight follows the selected barrel's launch position and unspread aim. The reticle represents the bore direction, and fired rounds retain their dispersion and drop. Toggle again to return to the previous view. Dismounting, losing the station, or selecting an unsupported weapon closes the sight.

## Item and block IDs

The source still initializes legacy numeric IDs for core items/blocks, including fuel, GLTD, chain, parachute, container, UAV stations, drafting table, wrench, rangefinder, Stinger/Javelin/RPG shared IDs, and Drafting Table block IDs. In modern Forge 1.7.10 modpacks, prefer resolving conflicts through generated config and registry names rather than hand-editing unless you know your pack's ID map.

## New plane third-person chase camera defaults

The new-flight-model plane chase camera is tuned around a stable follow distance instead of aggressive speed zoom. Its default base distance is 15 blocks, with the normal distance range held near 13-21 blocks before aircraft-size and collision handling. Speed-based distance scaling is disabled by default (`EnableSpeedBasedCameraDistance = false`); if enabled, keep `PlaneChaseSpeedDistanceScale` low and cap `PlaneChaseSpeedDistanceMaxBonus` around 2-5 blocks.

Plane camera tuning is exposed in the in-game MCHeli options opened from the aircraft `R` key menu: choose **MOD Options**, then **Render Settings**, then **Plane Camera** to adjust distance, FOV, speed bonus, freelook smoothing, and pitch/roll influence without restarting.

For awareness, prefer stable distance plus a wider FOV rather than large dynamic distance swings. `EnablePlaneChaseFOVOverride` is disabled by default for public testing; when manually enabled it uses `PlaneChaseFOV = 95`. Recommended chase FOV values are 85-105. `PlaneChaseFreelookFOV` defaults to the same value, and `PlaneChaseFOVSmoothing` blends the override when entering, freelooking, or leaving the camera.

Hold-freelook is hold-to-orbit: mouse input changes raw orbit yaw/pitch targets, while `PlaneFreelookYawSmoothing` and `PlaneFreelookPitchSmoothing` smooth the rendered orbit. `PlaneFreelookReturnSmoothing` controls the blend back to rear chase after release. Recommended starting values are sensitivity 0.15, yaw/pitch smoothing around 0.18-0.28, return smoothing around 0.12-0.22, max pitch up around 75 degrees, and max pitch down around 65 degrees. Freelook should feel smooth and camera-like, not raw or jittery.
# Vehicle access lock key

`KeyVehicleLock` appears as **Door Lock** in the Controls menu and defaults to
LWJGL key code `24` (**O**). While directly riding
the pilot seat, press it to ask the server to lock or unlock vehicle entry.
The server, not the client key binding, decides whether the request is allowed.
When locked, the server rejects vehicle and passenger-seat boarding for every
player, including the owner and operators, and rejects seat changes. Riders can
still dismount. The server unlocks a vehicle when its last rider leaves, including
after loading an empty vehicle. Unlocking restores normal entry behavior.

## Remote vehicle control

`RemoteControlRange` defaults to 64 blocks and accepts 8–128. The server measures the distance from the operator to a radio-controlled target in the same dimension. The target must be loaded and tracked by the client. Remote control does not load chunks.

Bind **Remote Vehicle Control** in Minecraft Controls to open the handheld or onboard console. It defaults to backslash. **Vehicle Exit** disconnects the link and restores the previous view.

Small UAVs with `FiberOpticCableLength` use a fiber link when operated with the Handheld RC Controller. Attach within six blocks with a clear path between the controller and UAV. The server charges the initial span and then the distance the UAV travels in any direction. Returning toward the controller does not wind the cable back in. Solid terrain crossing the straight cable, unavailable endpoints, or an empty reel break the connection. Reattach from nearby to start a fresh reel. Fiber uses its own cable budget independently of radio range. The HUD shows the remaining length, and nearby clients can see the cable while both endpoints are tracked. Station and onboard control keep their existing behavior.

# Model-derived vehicle inventory icons

Vehicles with `Enable3DItemIcon = true` use the real model as a one-time icon producer. MC Heli
first checks for a matching shipped PNG under `assets/mcheli/textures/icons/`, then checks the
persistent `.minecraft/cache/mcheli/icons/` cache. A miss queues a 128×128 transparent framebuffer
capture using the vehicle texture, texture repair, and skin overlay. Composition uses class-specific
plane, helicopter, ground, ship, or fallback angles and occupancy targets. A deliberately wide
orthographic preview measures the rendered alpha silhouette; a second render then scales and visually
centers that silhouette with a class-specific safety margin. If the final silhouette breaches its
margin, one smaller corrective render is made before caching. The per-type scale options retain their
relative adjustment around their historical defaults, and `itemIconScaleFactor` remains a per-vehicle
multiplier; edge safety always takes precedence over enlargement.

Inventory, creative-tab, and NEI callbacks only request work or draw the ready textured quad. While
resolution or capture is pending—or after a session failure—Forge uses the normal authored item
sprite. Requests are deduplicated in a bounded lightweight resolve backlog and serviced by the FML
render-tick handler. The backlog admits at most one job per render tick to the eight-slot resolver
worker queue; temporary saturation remains pending and retries instead of becoming an icon failure. On
a cache miss, MC Heli reuses the model already held by the vehicle info or parses the body model on
the bounded worker when normal equipped/world rendering has not initialized it yet. Texture repair is
never initiated solely for an inventory icon; an existing repaired texture is reused, otherwise the
authored base texture is warmed before capture. Any required OBJ/MQO VBO upload is limited to a
0.75 ms/2,048-vertex render-frame budget. Capture passes are paced at least 350 ms apart.
Source hashing, cache reads, silhouette measurement, and PNG compression run on bounded background
workers. OpenGL preparation, rendering, and dynamic-texture upload remain on the render thread.
Supported drivers use reusable double-buffered pixel buffer objects and sync fences so framebuffer
readback completes across frames without blocking; older drivers retain the synchronous 128×128
fallback. Equipped, dropped, and world/entity rendering remain live.

Content hashes for the definition, model, base texture, optional overlay, renderer schema, dimensions,
scales, and texture-repair settings form the compact cache name. Resource reload releases dynamic
textures and reevaluates these hashes without deleting valid disk PNGs or discarding already-queued
immutable writes. Disk saves encode and verify a sibling `.tmp` file, replace the final PNG with a
non-atomic fallback where required, and verify the final file before recording success. Submitted
writes use a non-daemon worker with a bounded shutdown drain; an invalid PNG is removed and
regenerated. Start a development client with
`-Dmcheli.bakeIcons=true` to walk registered vehicle items through this same generator and export
ship-ready files below `cache/mcheli/icons/export/assets/mcheli/textures/icons/`. Set
`DebugVehicleIconCache = true` for concise lifecycle/write events plus periodic VBO, capture, cache,
failure, timing, and queue-depth diagnostics. Timings report average and worst request resolution,
model loading/texture residency, per-frame VBO preparation, framebuffer creation/bind/clear, state
setup, texture bind, base/overlay draw, capture restore, synchronous `glReadPixels`, asynchronous PBO
issue/completion latency, pixel copy/processing, final texture allocation/upload, and READY latency
separately. Request-source counters distinguish `handleRenderType` from `renderItem`. If normal vehicle rendering
initiates texture repair, its image load, UV coverage, repair, UV correction/VBO invalidation, and
repaired-texture upload timings are logged separately. The option is disabled by default.
The periodic cache report also includes resolver submissions, deferred admissions, genuine resolver
failures, resolver/capture backlog sizes and high-water marks, and duplicate requests avoided.

## Technology tiers

MC Heli's independent progression settings are written to `config/mcheli_tech.cfg`. The system is disabled by default so existing worlds and packs retain their former behavior. `enabled` turns enforcement on, `operatorBypass` and `creativeBypass` control non-progression access, and `tierMaximumYears` defines eleven strictly increasing inclusive year ceilings for tiers `0.0` through `5.0`.

The current unlocked tier is saved with the world and synchronized to connected clients. Vehicle definitions lacking both technology fields remain unrestricted; malformed metadata is logged and ignored.

Distant vehicle deltas require corresponding updated MCHeli clients and servers. Existing packet IDs and the legacy snapshot encoding remain intact. Displays never spawn client entities or load server chunks. Unsupported DH depth interfaces withhold the distant pass to preserve terrain occlusion. See [LOD ownership](vehicle-lod-moving-part-audit.md#transport-and-render-ownership).

## Laser ranging and extended ordnance range

Bind **Laser range / set elevation** under **Options → Controls → MCHeli**. It is unbound by default. Press once while operating a vehicle weapon to lase an entity surface or terrain point. Supported gun and rocket mounts set the operator's pitch to a low-arc elevation solution within the mount's pitch limits. Other weapon types return range only. This is a one-shot height adjustment without target lead; subsequent mouse movement remains in control. Weapon authors can disable adjustment with `LaserRangefinding = false`.

Confirmed returns use server geometry and straight-line (slant) metres from the sight/sensor. The handheld rangefinder uses the same server path, rounding only its final HUD reading. The mortar instrument remains horizontal impact range; it now uses the muzzle, native discrete physics and actual hit coordinates instead of an offset origin and downsampled trajectory. Its descending same-launch-height fallback remains; an unloaded segment produces an unavailable prediction. Projectile displacement is a separate limit.

Distant Horizons is optional. Available DH terrain data can yield an **EST** / **~** point when Minecraft terrain is missing. A single worker reads its terrain repository with a per-query cache; it never generates Minecraft chunks. The beam intersects the returned LOD column instead of measuring to its bottom. If the server has the estimated endpoint loaded, it checks nearby real geometry and can report an exact endpoint distance despite missing intermediate chunks. This does not certify visibility across the gap. DH data may be stale or approximate and never authorizes entity locks, collision or damage. Missing data produces no invented return.

While using the rangefinder or a terrain-marking pod, a read-only depth query can also use DH's visible surface. It samples one pixel at most four times/second and unprojects it with that frame's DH projection, depth convention and camera transform. Results expire after 300 ms and must match the current sight ray before use. The query owns its framebuffer and restores bindings; it never clears, renders into or changes DH's terrain depth. Repository queries remain available when current rendered depth is unavailable. Estimated point-marker distances carry a `~` prefix. Point HUD submission runs independently of particle frustum culling, preserving distant marker display and stored world coordinates.

The rangefinder's **Mark Point** mode and terrain-capable targeting pods use these same world-space sensor coordinates and the existing point-marker display. Entity spotting is temporarily disabled throughout the mod pending a gameplay rework, including handheld spotting, entity-targeting pods and sonar contact markers. Servers reject handheld spotting before consuming durability, and clients ignore spotted-entity notifications from older servers. The rangefinder stays in **Mark Point** mode; zoom, ranging, terrain points, friendly-team indicators, sonar damage, vehicle LODs and missile lock-ons retain their existing behavior. Legacy spotting settings and packet IDs remain reserved for compatibility; configuration cannot re-enable spotting. Explicit marks take priority over periodic range requests; at most one mark waits behind an active DH query. A DH estimate must be finite, forward, within the sensor range and within four metres of the current server sight ray. Known nearer server geometry wins. Team notifications stay in the sender's dimension. An accepted estimate remains an estimated visual designation, never a server-verified block or missile entity lock.

### Server settings in mcheli.cfg

| Setting | Default | Meaning |
| --- | --- | --- |
| `RangeFinderMaxRange` | `8192` | Handheld/vehicle ranging distance, clamped to 1–8192 metres. |
| `delayrangeloader` | `6` | Minimum signed weapon-definition `Delay` permitted to chunk-load, including explicit `EnableChunkLoader` opt-ins. A value of 20 excludes Delay 5 and allows Delay 20 when otherwise eligible. Zero permits nonnegative delays; negative thresholds use a literal signed comparison. |
| `MaxChunkloadingProjectiles` | `64` | Maximum admitted projectile tickets across server worlds; 0 disables new loading, hard maximum 200. Existing tickets finish normally if this admission limit is reduced. |
| `ProjectileChunkBudget` | `25` | Rolling chunks per projectile, clamped to 1–64 and limited further by Forge's ticket depth/quota. |

Automatic loading retains gravity-affected artillery eligibility, excluding child bomblets and the existing large-cluster category. Other ordnance, including zero-gravity missiles and manually guided TOWs, requires `EnableChunkLoader = true`. **Every path must pass `delayrangeloader`.** A changed delay rule releases a now-ineligible ticket on its next update. This setting selects permission; it does not alter firing rate.

The rolling footprint contains the current position, the entire next movement segment and a narrow collision halo; chunks behind it are released. It never loads the complete launch-to-target corridor. Over-budget movement, unavailable tickets and disabled loading cannot grant permission to cross missing terrain: flight ends safely at an unknown path. Forge's separate mod-wide ticket quota can reduce capacity further. Terrain generation and total ordnance still cost resources; these limits are bounds, not a performance guarantee.

### Weapon-definition options

| Option | Default | Meaning |
| --- | --- | --- |
| `ExtendedRangeTargeting` | `false` | Legacy accepted option. Existing mounted and handheld AA/AT seekers now always use server-managed acquisition at their existing ranges, so shipped weapons can acquire snapshot vehicles without opting into a second targeting path. Does not add homing to other weapons. |
| `MaxLockOnRange` | Existing value, normally 300 | Initial acquisition metres; accepted maximum is now 8192. |
| `MaxEngagementRange` | `0` | Completed-lock retention and launch range; zero inherits acquisition range. |
| `LockTime` | Existing value | Acquisition ticks, with existing target-stealth adjustment. |
| `MaxGuidanceDistance` | `0` | Explicit guidance/control distance up to 16384 metres. Zero retains AA/AT 1850 m and TV/wire 1200 m cutoffs; laser point acquisition retains 1500 m. |
| `MaxTravelDistance` | `5820` | Horizontal displacement from launch, up to 65536 m; independent of later launcher movement. This is not accumulated path length. |
| `MaxProjectileTicks` | `12000` | Maximum entity age: ten minutes at 20 TPS; accepted range 1–72000 ticks. Existing `TimeFuse` can expire earlier. |
| `Gravity` | By projectile type | Vertical acceleration in air, in blocks per tick squared. Negative values pull down. Zero is valid for guided flight and effects. |
| `GravityInWater` | By projectile type | Vertical acceleration while submerged, in the same units. Positive values provide upward acceleration. |
| `TimeFuse` | `0` | Number of flight ticks before the timed effect. Zero disables this timer. A projectile can still activate on impact or proximity. |
| `DelayFuse` | `0` | Ticks after the first solid block contact before the delayed effect. A positive value selects the delayed block-contact path and uses `Bound` for bounce. Zero keeps the normal collision path. |
| `EnableChunkLoader` | `false` | Opts into bounded loading, subject to Delay and server/Forge limits. |
| `LaserRangefinding` | `true` | Allows one-shot elevation adjustment for supported gun/rocket implementations. |

At 20 TPS, 20 ticks equal one second. Range and lifetime limits also apply to timed projectiles. A projectile that reaches one of those limits is removed without triggering a fuse. `TimeFuse` uses the projectile's timeout effect. For an explosive round this is an air or water burst according to its configured explosion values.

The air and water gravity defaults are `-0.02452` for bombs, `-0.03` for dispensed items, and `0` for other types. Explicit values take precedence anywhere in the definition. The movement multiplier on fast gun and rocket projectiles no longer scales vertical acceleration. To retain a pre-change arc in a custom definition, multiply its old gravity by its old movement multiplier at the reference launch speed. For affected projectiles above launch speed `4`, that multiplier was launch speed divided by `4`.

An example range extension for an existing entity-seeking missile is:

```text
MaxLockOnRange = 6000
MaxEngagementRange = 6500
MaxGuidanceDistance = 8192
MaxTravelDistance = 10000
EnableChunkLoader = true
```

Its existing `Delay` must also meet the server threshold. `PassiveRadar`, `PassiveRadarLockOutCount`, `ActiveRadar`, `ScanInterval`, `TickEndHoming`, seeker angles, domain/water restrictions, countermeasures and custom checkers retain their roles. Complete locks need continuing operator requests and current server visibility. Lost requests expire authorization; reacquisition restarts the timer. Passive radar uses its configured loss timer and needs continuing illumination. Fire-and-forget guidance does not depend on launcher survival, and AT top attack uses launch altitude.

Ground NPC operators use a weapon's explicit `MaxEngagementRange` or `MaxTravelDistance`, subject to native projectile and seeker limits. Older direct-fire definitions without explicit range fields use the server configuration `GroundCrewMachineGunRange` (144 blocks), `GroundCrewAutocannonRange` (320 blocks), or `GroundCrewHeavyWeaponRange` (480 blocks). These settings affect NPC decisions. Projectile flight and player controls retain their native limits. Crew direct fire checks the exposed hull section and the current mount trajectory. Ground NPC routing and deployment use the native footprint and passenger clearance.

Bradley TOW definitions `bradbgm71a` and `bradbgm71a2` use manual TV/wire control. `MaxGuidanceDistance`, `MaxTravelDistance` and `EnableChunkLoader` extend their control/flight without adding homing. Existing content definitions retain their range defaults until configured. Acquisition cannot target unloaded entities. Block-position designations can remain meaningful without loaded entities, but collision always uses the live server world.

Only the selected validated target is sent to its operator, at a throttled cadence, without creating distant gameplay entities on the client. Requests coalesce and seekers share an index of loaded entities. Vanilla tracking/render distances are unchanged. New sensor packets require corresponding updated clients and servers and matching weapon definitions; established packet discriminators are preserved.

Snapshot UUIDs are selection hints. The server resolves the real vehicle and validates dimension, live state, target domain, range, sight cone including physical bounds, terrain visibility, stealth, countermeasures and weapon checkers. Launches use the completed server lock session and persistent identity; recycled client entity IDs cannot transfer a lock. Existing handheld seekers retain their established 4,988 m acquisition setting, while vehicle seekers use their weapon definition. Guidance and travel limits remain separate. Active radar can seed a validated prelaunch target or use its existing autonomous launch/search behavior; semi-active radar requires continuing operator illumination. Unknown intervening server terrain rejects a combat lock: retained vehicle chunks do not make an unloaded sight corridor authoritative. Projectile chunk loading remains controlled by the separate settings above.

Player-controlled AA/AT launches derive their origin and native muzzle transform from the server's vehicle or eye position. Handheld launch packets likewise use the server eye position; submitted packet coordinates cannot relocate a missile.

The optional UUID tails preserve readable older sensor payloads and all established packet IDs. Coordinated client/server updates are required for the new marking action and combat-lock behavior; mixed-version combat targeting is not supported. Vehicle snapshots keep their existing wire encoding.

New projectile saves retain motion, launch origin, fuses, damage/piercing, owner/target identities and supported point-guidance state. References reconnect only to matching loaded entities. Older saves lack enough projectile state to restore and retain their former discard-on-load behavior. Continuous-control authorization is not restored after restart; operators must reacquire/re-designate.

### Repeatable validation procedure

Use disposable Java 8 / Forge 1.7.10 worlds with music at 0%, fixed seeds and matching content. Repeat in an integrated server and a dedicated server with two clients; use a low client render distance for long-range checks.

1. Align a sensor ray with known block faces at 100, 500, 1000, 2000, 5000 and 8192 metres. Compare against the actual eye/camera origin and entity bounding-box entry points. Repeat at negative/large coordinates, while moving, zoomed, from alternate camera/seat positions and turret headings. Remove a middle chunk and confirm no invented exact return. For DH, visit/cache the terrain first, leave its Minecraft chunk unloaded, and check the estimate indicator and loaded-endpoint refinement.
2. Fire each supported projectile family into a corridor with no player near the path. Record server positions, age, motion, bounded ticket footprint and release after impact/expiry/interception. Check negative chunk boundaries, a one-block high-speed collision, moving-entity damage, zero-gravity missiles, falling bombs and multiple simultaneous shots. Repeat with loading disabled, quota exhausted and movement beyond the chunk budget. Adjust Delay below, equal to and above the configured threshold.
3. Acquire eligible targets inside and beyond normal client tracking. Verify target restrictions, stealth, acquisition duration, engagement range, terrain occlusion, target/launcher movement, invalid IDs, lock loss, reacquisition and operator/weapon changes. Compare passive-radar loss timing, independent fire-and-forget flight and manually controlled TOW range without adding homing.
4. Press the laser key against entities and block positions at different elevations. Verify supported mounts stay within their elevation limits and the actual fired projectile crosses the designated height. Unsupported mounts should report range only. Check unavailable and DH-estimated returns, camera changes and no target lead.
5. Save/restart and reconnect with ordnance in flight; check restored motion/fuses/ownership and fresh authorization for continuous control. Measure server tick times and bytes/packets separately during undebugged simultaneous-flight/lock runs. Debugger pauses cannot establish ordinary performance or complete mouse-driven gameplay acceptance.

### Projectile cover

With `ProjectilePassThroughLightCover` enabled by default, MCHeli projectiles travel through glass, glass panes, leaves, and vegetation. Optics and AI direct-fire planning use the same light-cover policy. Solid cover still uses the block collision shape. Direct-fire planning accounts for the selected projectile's piercing budget and the configured hardness and blast resistance thresholds. `BulletBreakableBlocks` names blocks that native projectiles can destroy, including explicitly configured panes. Set `ProjectilePassThroughLightCover` to false to restore the older projectile obstruction policy. Glass remains optically transparent.
