# Shared/base vehicle config values

Applies to planes, helicopters, tanks, turret/static weapons, ships, and any other subclass of `MCH_BaseVehicleInfo`. These keys are inherited by vehicle-specific parsers, so a plane config can use both the shared keys here and the plane-only keys in `planes.md`.

## Omission and compatibility rules

- All shared values are optional, but a vehicle must end up with at least one seat. UAV-style configs can rely on `UAV`, `NewUAV`, or `TargetDrone` to create a hidden seat during validation.
- If a key is omitted, the constructor default in the main reference is used.
- Legacy lowercase keys (`displayname`, `itemid`, `speed`, `throttleupdown`, etc.) are still accepted.
- Several visual keys are repeatable and attach to the most recently created parent part, such as weapon children, pylon children, or turret children.

## Identity, recipes, textures

| Key | Type | Default | Notes |
|---|---|---:|---|
| `displayname` | string | config name | Main translated/untranslated display name. |
| `adddisplayname` | `lang, text` | none | Adds a localized display name entry. |
| `Category` | string | `zzz` | Uppercased; commas/semicolons/colons become dots and spaces are removed. |
| `itemid` | int[0..65535] | 0 | Legacy compatibility id. |
| `addtexture` | string | config name | Adds a lowercase texture variant. |
| `addrecipe` / `addshapelessrecipe` | recipe | none | Recipe definitions consumed by the base info manager. |

### Vehicle workshop

Sneak and right-click a placed vehicle with the existing wrench to open its workshop. Use the arrows to preview a livery or throttle profile, drag the vehicle to rotate it, then select **Apply**. The workshop uses the vehicle's registered texture and its available `AddTexture` variants. A livery needs a matching PNG in the vehicle's texture directory on both the server and client. The preview and live livery changes retain the vehicle's existing paint layers.

Vehicles using `CivilianCarDrivetrain = true` also offer Factory, Smooth, and Direct throttle response. Smooth uses 55% of the configured `CarThrottleResponse` when building throttle. Direct uses 160%, capped at a response of 1.0 per tick. These are gameplay presets. Throttle release uses the configured response in every profile.

The existing wrench is the only item required. The server checks proximity, ownership, team access, technology access, and the selected vehicle's compatibility before applying the edit. Installed liveries and throttle profiles survive world saves and packing the vehicle into an item.

**Parts and tuning** is available on the Skyline GT-R R32, R33 and R34, Dodge Challenger R/T, Ford F-150 XLT and Ram 1500. Click a row to cycle its available choices. Installed parts use the same save, packing and tracking paths as the throttle profiles.

- Silver alloy and graphite rim faces reuse the factory wheels and their animation. Road tires increase grip on firm surfaces and lose grip on loose ground. The pickups also offer all-terrain tires with the opposite tradeoff. Tire selection keeps the factory wheel size.
- Comfort suspension uses 85% of the factory spring rate and 90% of its damping. Sport uses 120% and 115%. Both keep the configured travel and collision geometry.
- The Street tune multiplies available drive force by 1.12. The road cars also offer a Sport tune at 1.22. Normal gearing, tire grip, and engine damage still limit delivered force.
- Trim delete removes the factory spoiler on the three Skylines and the side steps on the pickups. This is a visual option.

Pack authors can opt a four-wheel `Category = C` car with civilian drivetrain, tire contact, wheeled steering and functional suspension into these cosmetic and mechanical presets with `WorkshopWheelFace`. Measure its positive face offset from the rendered wheel pivot to just beyond the outboard face in model blocks. Use `WorkshopAllTerrain = true` for pickup-style fitment. Optional `WorkshopBodyGroups` accepts comma-separated existing MQO groups inside the `$body` section. Use only removable trim groups and check their geometry in the assembled model. The presets are gameplay values.

#### Military external attachments

On an eligible military ground vehicle, open **External attachment** in the wrench workshop. One package can occupy the mount. Park and empty the vehicle before changing the package, and leave the mount clear of blocks and entities.

| Vehicle | Compatible attachment |
| --- | --- |
| StuG III Ausf. G | Rear deck cope cage |
| Jagdpanzer 38(t) Hetzer | Casemate side armor |
| Sturmtiger | Aft deck protective shell |
| M1A2 TUSK II | Factory ARAT side ERA, removable and reinstallable |

Each package adds its configured mass to payload checks and changes the tank's available drive force and speed cap. The cage, plates and shell add local armor and collision volumes. The TUSK II package reuses its existing side banks, including spent-bank visibility, activation and wrench replacement costs. Removing and reinstalling a bank keeps its health. Older TUSK II saves load with the factory package fitted.

`WorkshopAttachment = id, addedWeightLb, mobility[, hullEraBankId, ...]` registers a package on that definition. Up to three packages may share the mount. `WorkshopAttachmentBox = id, x, y, z, width, height, depth, damageFactor` adds a hull-local panel rendered from the same geometry that handles collision and armor. Panels use model blocks and the existing local damage factor. ERA references must resolve to existing hull banks with their own models and hit regions. `WorkshopAttachmentDefault = id` sets the initial package for new and older vehicles. An omitted default leaves the mount empty. Package dimensions are fitted to the in-game model and the performance values are gameplay tuning.

## Seats, camera, HUD

| Key | Type | Default | Notes |
|---|---|---:|---|
| `AddSeat` | `x,y,z[,rotYaw,rotPitch,...]` | none | Adds a normal seat. At least one seat is required unless a UAV flag creates one. A vehicle can define up to 500 combined seats and racks. |
| `AddGunnerSeat` | list | none | Adds a gunner seat. |
| `AddFixRotSeat` | list | none | Adds a fixed-rotation seat. |
| `ExclusionSeat` | seat ids | none | One-based seat ids; parser stores zero-based exclusions. |
| `HUD` | HUD names | family default | Client-side; clears previous HUD list and loads named HUDs. |
| `cameraposition` | `x,y,z[,alwaysCameraView[,yaw,pitch]]` or `x,y,z,alwaysCameraView,hull` | auto `0,0,0` | Field 4 sets `alwaysCameraView`. Use `hull` in field 5 to keep the camera position fixed to the chassis even when the seat rotates with a turret. |
| `camerazoom` | int[1..10] | family default | Base default 1; plane/heli/tank/ship use 8. |
| `CameraRotationSpeed` | float[0..10000] | 1000 | Camera-part rotation speed. |
| `DefaultFreelook` | boolean | false | Enables freelook by default. |
| `ThirdPersonDist` | float[4..100] | 4 | Third-person camera distance. |
| `UnmountPosition` | vec3 | vanilla/MCHeli default | Custom dismount point. |

## Movement and shared flight/ground physics

| Key | Type/range | Default | Practical tuning notes |
|---|---:|---:|---|
| `speed` | float[0..family max] | 0.1 | Family global multipliers are applied during validation. Plane/tank max is 4, ship max is 1.8; opted-in civilian car tanks accept 8. Car `Speed` is a final safety cap; force/drag/gearing determine road performance. |
| `MotionFactor` | float[0..1] | 0.96; plane constructor 0.97 | Per-tick horizontal damping after acceleration. Opted-in car engines use `CarDrag` instead. Higher legacy values retain more speed. |
| `gravity` | float[-50..50] | -0.04 | Vertical acceleration in air. |
| `gravityinwater` | float[-50..50] | -0.04 | Vertical acceleration while in water. |
| `NewFlightGravity` / `FlightGravity` / `GravityOverride` | float[0..1] | global `NewFlightGravity` | Per-vehicle downward acceleration override for new-flight-model aircraft only. Omit to use the global config default. |
| `float` | boolean | false | Enables floating/water behavior. |
| `floatoffset` | float | 0 | Parser stores the negative of the supplied value. |
| `FlightCeiling` | float[32..37650] | 9100 | Soft ceiling. Lift fades instead of hard-clamping altitude. |
| `FlightCeilingRange` | float[1..128] | 24 | Vertical fade band below `FlightCeiling`. Larger values make the ceiling less abrupt. |
| `MobilityYaw` / `MobilityPitch` / `MobilityRoll` | float[0..100] | 1 | Axis control multipliers. Planes feed these into the newer damped angular-rate model. |
| `MobilityYawOnGround` | float[0..100] | 1 | Ground yaw multiplier. |
| `MinRotationPitch` / `MaxRotationPitch` | float | family default | Setting either key enables pitch limiting. |
| `MinRotationRoll` / `MaxRotationRoll` | float | family default | Setting either key enables roll limiting. |
| `throttleupdown` | float[0..3] | 1 | Pilot throttle step multiplier. |
| `ThrottleUpDownOnEntity` | float[0..100000] | 2 | Throttle multiplier when moving on a carried/ridden entity. |
| `EnableBack` | boolean | false | Enables reverse throttle/backing behavior. |
| `ThrottleDownFactor` | float[0..10] | 1 | Legacy tank reverse throttle buildup: `0.0025 * ThrottleUpDown * ThrottleDownFactor` per tick. Opted-in car engines use it as a reverse drive-force multiplier. Does not set reverse top speed or change forward braking. See [tank reverse controls](tanks.md#civilian-car-reverse-controls). |
| `PivotTurnThrottle` | float[0..1] | 0 | On differential-steered tanks, zero permits the configured stationary turn and positive values require rolling. On planes and ships, steering below the threshold can raise throttle automatically. See [ground steering](tanks.md#ground-steering). |
| `CanMoveOnGround` / `CanRotOnGround` | boolean | true | Gates ground movement/yaw. |
| `ongroundpitch` | float[-90..90] | 0 | Parser stores the negative value. |
| `OnGroundPitchFactor` / `OnGroundRollFactor` | float[0..180] | 0 | Ground alignment helpers. |

### Ceiling formula

```text
ceilingLift = clamp((FlightCeiling - altitude) / max(1, FlightCeilingRange), 0, 1)
if ceilingLift < 1:
    upward motion is damped
    vehicle receives extra sink proportional to (1 - ceilingLift)
```

Planes use a sink of `0.012 * (1 - ceilingLift)` away from the runway; helicopters use `0.014 * (1 - ceilingLift)`.

For fixed-wing planes using `useNewMobilitySystem = true`, this gravity value is the weight side of the lift/weight calculation documented in `planes.md`; valid wing lift is still limited by airspeed, velocity-derived AoA, stall lift loss, takeoff/climb headroom suppression while stalled, thrust-to-weight during vertical climb, and pitch-break stall behavior rather than by pitch attitude alone. Legacy planes and non-fixed-wing vehicles continue to use their family-specific gravity behavior.

## Health, damage, resources, support

| Key | Type/range | Default | Notes |
|---|---:|---:|---|
| `maxhp` | int[1..100000] | 50 | Vehicle health. |
| `damagefactor` | float[0..1] | 0.2 | Global incoming damage multiplier. |
| `SubmergedDamageHeight` | float[-1000..1000] | 0 | Height threshold for submerged damage behavior. |
| `ArmorDamageFactor` | float[0..10000] | 1 | Vehicle-wide hull damage multiplier. |
| `ArmorMinDamage` / `ArmorMaxDamage` | float[0..1000000] | 0 / 100000 | Flat reduction after multipliers and incoming damage cap before multipliers, respectively. |
| `ExplosionSizeByCrash` | int[0..100] | 5 | Crash explosion size. A catastrophic ammunition rack uses this value for both entity damage and block destruction. |
| `EngineShutdownThreshold` | int[0..100] | 20 | Legacy ground propulsion shuts down below this hull-health percentage. [Configured ground propulsion engines](tanks.md#ground-engine-and-radiator-damage) use component health. For non-floating tanks, planes, and helicopters submerged by `SubmergedDamageHeight`, this threshold still caps waterboarding hull damage and throttle is forced to 0 while waterlogged. |
| `MaxFuel` | int[0..100000000] | 0 | Capacity; zero effectively disables fuel limit. |
| `FuelConsumption` | float[0..10000] | 1 | Throttle-scaled fuel use. See [fuel consumption](#fuel-consumption). |
| `FuelSupplyRange` / `AmmoSupplyRange` | float[0..1000] | 0 | Fuel and ammunition support radii, respectively. |
| `GasPump` | boolean | false | Makes fuel support finite and cargo-backed. Requires `InventorySize > 0`; accepts coal (100 units), charcoal (75), coal blocks (900), the full charge/reserve in `MCH_ItemFuel` cans, and supported native HBM/RTM petroleum containers. Empties are returned to cargo, with overflow dropped. |
| `AmmoLoader` | boolean | false | Makes ammunition support finite and consumes each weapon's complete [ammunition package](../vehicle-config-reference.md#vehicle-ammunition) from cargo. Requires `InventorySize > 0`. |
| `ForceY` | boolean | false | Restricts finite gas-pump and ammo-loader service to vehicles on the same block Y level. |
| `RepairOtherVehicles` | `range[,value]` | `0,10` | Support repair radius and repair value. |
| `inventorysize` | int[0..54] | 0 | Inventory slots. |
| `regeneration` | boolean | false | Enables regeneration flag used by vehicle logic. |

`FuelSupplyRange` controls gas-pump range and `AmmoSupplyRange` controls ammo-loader range. A vehicle may enable both services. Legacy vehicles that set only either range remain infinite suppliers for compatibility. Example finite support vehicle:

```text
InventorySize = 27
FuelSupplyRange = 4
GasPump = true
AmmoSupplyRange = 4
AmmoLoader = true
ForceY = true
```

### Armor and hit zones

Research the exact variant against manuals, government or military records, museums, then technical references. Record the represented region, nominal thickness in millimeters, and source beside every armored box. Label estimates and explain the basis. Use game data only as an attributed fallback. For layered armor, identify whether the number is a physical stack thickness or an estimated gameplay proxy. Keep geometric line-of-sight thickness and threat-specific protection estimates separate from nominal plate thickness.

```ini
; Example region with 300 mm nominal armor: 15 / 300 = 0.05
ArmorMinDamage = 15
BoundingBox = 0, 1, 2, 2.5, 1, 0.7, 0.05
```

The mandatory calculation for hull and fixed-superstructure regions is `ArmorMinDamage / nominal regional armor thickness in mm`. Use the weakest represented ordinary region as the starting point for `ArmorMinDamage`. In `MCH_BaseVehicleInfo.applyHullArmor`, incoming damage is capped at `ArmorMaxDamage`. For factors at or below 1, the result is `cappedDamage * boxFactor * ArmorDamageFactor - ArmorMinDamage`. With a positive armor minimum and the standard formula, the pre-cap damage needed to reach zero is `thickness / ArmorDamageFactor`. The example reaches zero at 300 with multiplier 1 and at 375 with multiplier 0.8. A cap below this threshold can prevent any positive damage. For a factor above 1, the runtime skips the initial box multiplier and applies the factor only to a positive result after the hull multiplier and flat reduction. Reserve that path for deliberate, documented vulnerability exceptions.

Conventional tanks default to `ArmorDamageFactor = 1`. Ordinary WWI armored cars start at 0.8. Preserve documented vehicle-specific exceptions. Use maximum credible effective protection to guide heavily armored vehicle `MaxHp`. Below 100 mm effective protection, start at 100 HP and use established comparables to justify adjustments. Keep `ArmorMaxDamage` at its default or documented vehicle-specific cap.

The supported formats are:

- `x, y, z, width, height`
- `x, y, z, width, height, damageFactor`
- `x, y, z, width, height, depth, damageFactor`
- `x, y, z, width, height, damageFactor, topDamageFactor, bottomDamageFactor`

XYZ is the local center. Width, height, and depth are full sizes in blocks. Forms without depth have a square footprint. The five-value form defaults to factor 1.

The eight-value form selects a single factor using the entry face of the oriented box. Hits on local +Y use `topDamageFactor`, hits on local -Y use `bottomDamageFactor`, and side hits use `damageFactor`. When the collision provides no entry face, such as a ray starting inside the box, the ordinary factor applies.

Fit separate front, middle, rear, and casemate volumes to the hull and fixed superstructures. Step sloped and curved surfaces with smaller boxes. Different factors should meet at region boundaries with minimal overlap. The closest ray intercept wins, and coincident faces can leave the primary or earlier box in control.

Use `AddTurretHitBox = assembly, x, y, z, width, height, depth[, damageFactor]` for rotating turret armor. Centers use model-local blocks in the neutral pose, measured from the vehicle origin. Dimensions specify the full positive sizes. The factor defaults to 1. These volumes take part in damage queries and the hitbox overlay. Physical movement and deck collision use the existing hull `BoundingBox` entries.

`turret:weaponN` follows a specific rendered weapon root. Count root `AddPartWeapon` and `AddPartTurretWeapon` entries in model order starting at zero and include any rotating or missile root entries when counting. `AddPartWeaponChild` entries belong to their parent. Pick the root that carries the armor shell. It uses the first weapon token on that root, including its `@station` suffix if present. The hull position and yaw, pitch, and roll establish the outer frame. Within that frame, a turret-mounted root inherits the shared transform around `TurretPosition` and applies its station's local pivot and aim, including root elevation if enabled. A hull-mounted root uses its own pivot directly in the hull frame. Use `turret` for an assembly driven solely by the shared main aiming yaw around `TurretPosition`. The box samples current simulation angles. Recoil translation and spinning barrels are visual effects outside the hitbox pose.

```ini
AddTurretHitBox = turret:weapon0, 0, 2.15, 0.8, 2.8, 0.85, 1.4, 0.08
AddTurretHitBox = turret:weapon0, 0, 2.15, -0.9, 2.8, 0.85, 2.0, 0.20
AddTurretHitBox = turret:weapon2, -0.8, 3.2, -0.4, 0.6, 0.45, 0.5, 0.8
```

Fit armor regions to the assembled MQO and keep barrels, antennas, and external fittings clear. Use `ArmorMinDamage / nominal armor thickness in mm` for each region. For layered armor use the nominal physical stack. Record the source and calculation beside each box and explain any gameplay estimate. Match neighboring boxes at their boundaries, remove the replaced static turret boxes, and preserve fixed casemate and track volumes. Inspect the armor at neutral and traversed poses with `/mcheli showboundingbox true`. [M1A2 Abrams example](../../src/main/resources/assets/mcheli/tanks/m1a2.txt) · [Leopard 2A4 example](../../src/main/resources/assets/mcheli/tanks/leopard2a4.txt) · [Track boxes](tanks.md#crawler-track-configuration)

#### Explosive reactive armor

Give each replaceable ERA bank a stable component ID. Use `AddERA = id, kineticProtection, chemicalProtection[, itemId, count]` to define its flat protection against direct damage. Each value accepts 0 through 1,000,000. Zero disables activation for that category. Give the same ID one or more `AddComponentHitBox` rows and an `AddERAModel = id, assembly, era_group` row for each associated MQO section.

```ini
AddERA = era_left_skirt, 4, 19, minecraft:iron_ingot, 2
AddComponentHitBox = era_left_skirt, hull, 1.8, 0.8, 0, 0.16, 0.5, 1.4
AddERAModel = era_left_skirt, hull, era_left_skirt
```

Use a separate `$body` section and place each bank's geometry in a unique `$era_...` section. Omit the leading dollar sign in `AddERAModel`. Bind hull groups to `hull` and turret groups to the yaw-carrying `turret:weaponN` root. Each hitbox assembly needs a corresponding model group. Place the ERA boxes in front of the underlying armor, which retains its normal geometry and damage values. The grouped model is shared across vehicles, with one readiness state per vehicle and bank.

An active bank triggers once on a valid direct projectile contact with positive damage and configured protection for the projectile's category. Contacts resolve front to back, including projectiles without a piercing count. When a bank overlaps the incoming half of its own armor volume, resolve the bank before that backing armor. The bank emits local particles and sound, changes to spent, and disappears on clients even if the backing armor stops the projectile. Apply the bank's configured flat deduction through the existing armor calculation.

An MCHeli explosion can spend an exposed bank if the damage at the bank reaches its blast threshold. Terrain and intervening structural armor screen the bank. Spent banks provide no reactive protection and can still be replaced through the configured repair path. Append `blastThreshold=damage` to either form of `AddERA` to override the default of 20 damage. Use zero to disable blast damage to that bank. Blast damage adds no projectile protection.

Aim the wrench at the spent bank to see its replacement requirement and reinstall it. Omit both cost fields for wrench-only replacement, or specify a registered item ID and 1–64 items. The wrench takes materials from the player's main inventory in survival and bypasses the cost in creative. Spent banks remain inspectable and retain their state across world saves and definition reloads. The same component HP drives local rendering and distant snapshots. [T-72B3 turret example](../../src/main/resources/assets/mcheli/tanks/t72b3real.txt) · [M1A2 TUSK II hull example](../../src/main/resources/assets/mcheli/tanks/m1a2tusk.txt)

The [original developer notes](https://docs.google.com/document/d/1wP-D80ekNj4ffkPDH3FNNgTSrpMfKVsLFk5IBiFDyyw/edit) establish the regional formula and durability philosophy. Historical material includes experimental fuel and speed conversions, projectile and explosion heuristics, and old workspace and add-on packaging procedures. Separate top and bottom hit factors, seat lean, and speculative animation workarounds were proposals. Use the current parser and runtime references for supported fields.

### Vehicle damage components

Use `AddComponent` to give one vehicle an independent HP pool. Use `AddComponentHitBox` to route direct hits to that pool. Several boxes can reference one ID, and each box can use a different assembly or damage factor. Place the boxes where an incoming ray can reach them. Native projectiles with remaining `Piercing` can continue after hitting exterior modules, including tracks. Each module takes at most one direct hit from the projectile and uses none of its piercing count. For hull and turret hits, the existing armor calculation determines whether the shot can reach internal modules, including on later movement ticks inside the struck structure. Destroyed modules remain available for wrench targeting and are skipped by projectiles. With turret armor or paired track boxes, the nominal primary box acts as a fallback when the ray misses the authored regions.

| Key | Format | Notes |
|---|---|---|
| `AddComponent` | `id, type, maxHP[, damageFactor[, wrenchHP[, typeOption]]]` | IDs use 1–32 lowercase letters, digits, underscores or hyphens. Input is case-insensitive. Maximum HP is 1–1,000,000. Damage factor defaults to 1. Wrench HP defaults to 10 per use interval. Set it to 0 to disable wrench repair for this component. The optional sixth field is a cycle penalty for `breech`. The loader accepts and ignores the obsolete sixth field for `ammo_rack`. Up to 64 components per vehicle. |
| `AddComponentHitBox` | `id, assembly, x, y, z, width, height, depth[, damageFactor]` | Use the model-local center and full positive sizes, in blocks, in the assembly's neutral pose. The box factor defaults to 1. Boxes may reference components declared later in the file. |

`GENERIC` provides intact, damaged and destroyed states. `TRACK` uses the same states and disables track-dependent driving when any configured track reaches zero HP. Repairing that track above zero restores its contribution. Tanks with hull regions for left_track (+X) and right_track (-X) also support independent track HUD, animation and single-track pivot behavior where the drivetrain permits it. Ordinary hull armor uses the existing `BoundingBox` keys.

The `engine` and `radiator` types are supported by tank-family definitions. Link each engine to a power and thermal profile and link applicable liquid-cooled engines to their radiator components. Configured engine and radiator pools use the same damage, health synchronization, and wrench popup described here. See [Ground engine and radiator damage](tanks.md#ground-engine-and-radiator-damage).

`hull` follows the chassis. `turret` and `turret:weaponN` use the turret poses described above. `joint:<name>` follows a tank-family construction joint and its parent joints, including linear motion.

```ini
AddComponent = left_track, track, 100, 1, 10
AddComponent = right_track, track, 100, 1, 10
AddComponentHitBox = left_track, hull, 1.4, 0.3, 1.0, 0.55, 0.6, 2.0
AddComponentHitBox = left_track, hull, 1.4, 0.3, -1.0, 0.55, 0.6, 2.0
AddComponentHitBox = right_track, hull, -1.4, 0.3, 0, 0.55, 0.6, 4.0
```

A localized hit uses incoming direct damage after external damage scaling, multiplied by the component and box factors. Both factors allow 0–10,000. Positive damage rounds down with a minimum of 1 HP. Component hits bypass the hull armor formula and keep any excess damage within the component hit. Impacts without a selected zone use the hull path. Explosions can select a track using its distance from the blast origin on tanks with paired track hitboxes.

Aim the wrench at a box to see that component's health in the existing repair popup. Hold use to restore its configured HP every 20 ticks, with normal wrench durability and sound on successful repair. Aim at ordinary hull geometry to repair the hull.

### Burnt-out wrecks

Vehicles lost to ordinary damage burn for the configured `DespawnCount` interval, then leave a persistent wreck. A wreck retains the hull and attached turret geometry in a static pose. It has no seats, controls, weapons, or vehicle inventory. Cargo drops when the burning vehicle is removed, using the existing inventory rules.

Aim the wrench at the wreck and hold use. Each successful work interval releases one component and uses one point of wrench durability. Salvage comes from the vehicle's crafting ingredients, up to three components, with one iron ingot when there are no eligible ingredients. The wreck is removed when the last component is recovered. Any remaining salvage stays with the wreck across chunk unloads and restarts.

Catastrophic ammunition explosions retain their existing blast and turret-ejection behavior. Target drone cleanup, scripted self-destruction, live vehicle pickup, and vehicles already burning in older saves retain their existing drop and removal paths.

Server saves and entity metadata identify component health by ID. A config reload preserves current HP for retained IDs, clamps it when the maximum drops, starts new IDs at full HP and drops removed IDs. Paired track IDs retain their saved HP if their hitboxes are temporarily disabled. Keep the IDs stable when reordering definitions or moving boxes. See the [legacy track format](tanks.md#track-health-and-repair) for old packs and saves.

New runtime behavior can adjust damage in `modifyComponentDamage` and react to damage, destruction or recovery in `onComponentHealthChanged`. Both hooks run on the server. Read the component's current state to apply persistent effects after a save load or config reload.

#### Optic damage

Declare an `optic` component with `AddComponent`, give it at least one `AddComponentHitBox`, and bind it to a view with `AddOpticView`. Use `hull` for a chassis-mounted viewer and `turret:weaponN` for an optic carried by a rotating weapon root. Geometry follows the same neutral model-space conventions as other component boxes.

| Field | Applies to |
|---|---|
| `AddOpticView = id, seat[, camera[, weapon]]` | One selection of an optic by an occupant. Repeat the line to bind the same HP pool to multiple selections. |
| `seat` | Zero-based crew seat in definition order. Seat 0 is the primary rider. The seat numbers at the end of weapon mount definitions are one-based. |
| `camera` | Zero-based `CameraPosition` in definition order. Use a numbered camera for seat 0. Use `*` or omit it to match the seat's existing camera assignment, including passenger cameras declared with the seat. |
| `weapon` | Optional weapon-set name from `AddWeapon` or `AddTurretWeapon`, including the `@station` suffix when used. Use `*` or omit it to match any selection. The named set must be usable from the bound seat. |

When several bindings match, the combination of camera and weapon takes precedence, followed by weapon, camera, and seat. Duplicate selectors are invalid. An unbound view keeps its ordinary behavior.

```ini
AddComponent = primary_sight, optic, 35, 1, 10
AddComponentHitBox = primary_sight, turret:weapon0, 0.6, 2.4, 0.8, 0.4, 0.3, 0.3
AddOpticView = primary_sight, 0, 0
```

| Optic HP | Effect on the bound view |
|---|---|
| Full | Configured zoom and vision modes. |
| Between zero and full | Maximum zoom drops to half of `CameraZoom`, rounded down with a minimum of 1×. The occupant sees a damage warning. |
| Zero | Zoom drops to 1×, the first-person view goes dark, and equipped night vision and thermal vision return to normal mode. The occupant sees a destruction warning. |

Other crew seats and usable alternate cameras remain available. Third-person viewing, weapon controls, and TV-guided missile cameras retain their own behavior. Optical components use the vehicle's existing vision-mode availability and shader support. When changing views, use the camera or weapon selection controls for that station. An optic warning reflects the selected view.

Target the optic with a wrench to see its HP and restore it. Any positive HP restores the view and its existing vision-mode choices. Full HP restores full zoom. The shared component system saves and synchronizes optic HP. Pack authors can localize the popup and HUD name with `mcheli.component.<id>`.

The bundled M1A2 SEPv3 uses camera 0 for the gunner and camera 1 for the driver. Seat 1 uses the CROWS optic with `abramsm2_rws` and the commander's viewer with its existing observation weapon selections. The LAV-25 binds its turret sight to seat 0's existing camera.

#### Gun breech damage

Declare a `breech` component for each physical cannon mechanism. Give it an `AddComponentHitBox` and append `, breech=<id>` after the existing fields on each `AddWeapon` or `AddTurretWeapon` row that uses it. The suffix follows any muzzle pivot coordinates. It belongs to the vehicle mount, so the same weapon definition can use different breeches on different mounts or vehicles.

See [weapon orientation and muzzle pivots](#weapon-orientation-and-muzzle-pivots) for fields 2–19 and the distinction between a weapon's own traverse and its parent turret.

Use `hull` for a rigid hull mount and `turret:weaponN` for a rotating weapon root that lists the bound weapon selections. The shared `turret` frame can serve legacy `AddTurretWeapon` mounts. Fit each hitbox in model-local blocks at neutral aim. For an enclosed breech, use a localized, reachable gun opening and account for its protection in the component damage factor. Aim a ray at that region to check that nearby armor volumes allow the hit and the wrench repair.

```ini
AddComponent = left_breech, breech, 48, 0.75, 10, 12
AddComponentHitBox = left_breech, turret:weapon0, 0.266, 2.23, 0.67, 0.40, 0.35, 0.92
AddComponent = right_breech, breech, 48, 0.75, 10, 12
AddComponentHitBox = right_breech, turret:weapon0, -0.266, 2.23, 0.67, 0.40, 0.35, 0.92

AddTurretWeapon = zsu57-ap, -0.266, 2.247, 1.13, 0, 0, true, 1, 0, -360, 360, -85, 5, breech=right_breech
AddTurretWeapon = zsu57-ap, 0.266, 2.247, 1.13, 0, 0, true, 1, 0, -360, 360, -85, 5, breech=left_breech
AddTurretWeapon = zsu57-he, -0.266, 2.247, 1.13, 0, 0, true, 1, 0, -360, 360, -85, 5, breech=right_breech
AddTurretWeapon = zsu57-he, 0.266, 2.247, 1.13, 0, 0, true, 1, 0, -360, 360, -85, 5, breech=left_breech
```

The four rows above represent two physical breeches. AP and HE share each side's health. An alternating weapon set searches for the next usable barrel when a breech is destroyed or still cycling. Other guns and seats retain their configured operation. APFSDS, HEAT, HE, canister, and other selections for a single cannon all use the same ID.

| Breech HP | Firing behavior |
|---|---|
| Full | Ordinary weapon timing. |
| Between zero and full | The next shot through the same breech can require extra cycling time. The delay is the previous shot's weapon interval plus the configured maximum extra ticks scaled by the fraction of HP missing, rounded up. The same delay applies across ammunition selections. |
| Zero | The mount rejects firing before creating a projectile or spending ammunition. |

`maxCyclePenalty` is the maximum extra delay in ticks, from 0 to 1200. It defaults to 0. Magazine reloads, weapon cooldown groups and firing permissions still apply. The server checks the breech for player, NPC, ground crew and UAV shots. The selected weapon's operator sees damaged or destroyed breeches and their HP on the HUD.

Target the breech region with the wrench to see the existing repair popup and restore its HP. Any positive HP restores firing with the remaining damage penalty. Full HP restores normal cycling. Component health saves and synchronizes by ID. Localize component names with `mcheli.component.<id>`.

| Bundled vehicles | Breech assignments |
|---|---|
| Abrams, Leopard 1 and 2, Strv 121 and 122, T-34, T-55, T-62, T-64, T-72, T-80U, T-90, and Hetzer | One main gun pool for the fitted cannon and all ammunition fired through it, including gun-launched missiles where fitted. |
| M3 Lee | Independent pools for the 37 mm turret gun and 75 mm sponson gun. |
| LAV-25, LAV III, Bradley, and BMP-2 | One pool for the turret autocannon. |
| BMP-3 | The 100 mm gun and its gun-launched missile share one pool. The 30 mm autocannon uses its own. |
| ZSU-57-2 and Gepard | Independent left and right breeches shared across the corresponding barrel rows of each ammunition selection. |
| Apache variants and A-10 | One pool for the chin-mounted M230 or fixed GAU-8/A mechanism. |
| Ticonderoga | Independent pools for the forward and aft Mk 45 mounts and the aft Phalanx. The forward Phalanx receiver sits inside the modeled superstructure. |

#### Ammunition racks

Declare one `ammo_rack` component per independent rack. Give each rack at least one `AddComponentHitBox` and one `AddAmmoRackStorage = rackId, station, capacity` row. Use `hull`, `turret`, or the appropriate `turret:weaponN` frame in the vehicle's neutral model pose. Fit a reachable gameplay zone and use the component and box damage factors to represent its protection. The wrench targets it through the same component hitbox.

Use the exact weapon station identifier from an `AddWeapon` or `AddTurretWeapon` row, including any `@station` suffix. A station identifier must resolve to one ammunition pool. Use separate rows to allocate several selectable ammunition pools to one rack. Each capacity is a number of rounds from 1 to 32767. Keep the sum for each station within the weapon's `MaxAmmo`. If the sum exceeds `MaxAmmo`, earlier rows allocate their slots first and later rows use whatever capacity remains. Capacity left unassigned remains available outside the racks.

```ini
AddComponent = ready_rack, ammo_rack, 36, 0.7, 10
AddComponent = reserve_rack, ammo_rack, 48, 0.6, 10
AddComponentHitBox = ready_rack, turret:weapon0, 0, 2.1, -0.75, 1.2, 0.5, 0.6
AddComponentHitBox = reserve_rack, hull, 0, 0.9, -1.7, 1.4, 0.5, 0.65
AddAmmoRackStorage = ready_rack, example_cannon, 10
AddAmmoRackStorage = reserve_rack, example_cannon, 20
```

Occupancy uses the station's current loaded and reserve rounds together. The earliest usable rack fills first and empties last. Unassigned storage fills after the racks and empties before them. Firing, resupply and removal change that total. Reloading only transfers rounds between the magazine and reserve. Saves use the existing weapon counts and component HP, and derive occupancy from them after load.

The first valid damaging projectile hit on an occupied rack triggers its configured event at any rack or hull HP. The existing armor rules determine which internal hitboxes the projectile can reach. Ordinary destruction waits for reachable rack contacts from the same impact. Other valid damage also triggers the event if it takes an occupied rack to zero HP. A destroyed rack loses its rounds and capacity and stops intercepting projectiles. An empty rack can take damage and lose capacity. The wrench restores ordinary rack capacity when HP becomes positive, and normal supply supplies replacement rounds.

A detonation in an ordinary rack destroys the vehicle and uses the full `ExplosionSizeByCrash` for one blast at the rack. Normal terrain explosion rules apply, and `0` disables the blast. Nearby clients receive the existing explosion effect. [Compatible tanks can eject the turret](tanks.md#turret-ejection).

##### Protected ammunition compartments

One vehicle can define several independent compartments. Give each a stable ID, one or more existing `ammo_rack` components and at least one panel. A rack can belong to one compartment. Racks without a compartment use the ordinary detonation path.

```ini
AddProtectedAmmoCompartment = bustle, 80, 160, ready_rack
AddBlowoutPanel = bustle, blowout_bustle_roof, turret:weapon0, 0, 2.65, -0.75, 0, 1, 0
AddCompartmentResidualDamage = bustle, main_breech, 12
```

| Key | Fields |
| --- | --- |
| `AddProtectedAmmoCompartment` | Compartment ID, residual hull HP loss (1–100000), burn duration in server ticks (1–1200), then one or more rack IDs. |
| `AddBlowoutPanel` | Compartment ID, unique model group name starting with `blowout_`, assembly, emitter X/Y/Z in model-local blocks, and nonzero direction X/Y/Z. The assembly is `hull` or a yaw-carrying `turret:weaponN` root. Turret panels follow traverse and stay level with the turret shell as the gun elevates. Repeat for separate panels. |
| `AddCompartmentResidualDamage` | Compartment ID, existing non-ammunition component ID, and direct HP loss (1–100000). Optional. Use one row per affected component. |

Use an MQO with a separate `$body` section. Place panel geometry in its own `$blowout_...` section and use the group name without the leading `$` in the definition. Move existing cover geometry out of its hull or turret section to avoid drawing it twice. Preserve the atlas mapping and any backing geometry. The renderer hides opened panels on the tracked vehicle and its distant snapshot. Vehicles with panels use their main model for distant rendering so panel visibility stays consistent.

When an occupied member rack detonates, the compartment vents immediately at any hull HP. The server consumes the loaded and reserve rounds assigned to all member racks, destroys those racks, opens their panels for observers and starts the configured flame and smoke effects. It applies the configured direct hull and component losses once. Unrelated storage and equipment stay available. The vehicle remains operational while its resulting hull and component health permit it. Lethal residual damage produces an ordinary wreck. Successful venting uses the local effects and residual damage only. An independent, unprotected rack can still cause catastrophic destruction. Use a separate protected compartment only when the documented variant and the existing panel geometry support it.

The server saves the remaining fire time, opened-panel state and rack and component HP. The wrench can repair a vented compartment's rack hitboxes once the fire ends. Restore all member racks to full HP to close the panels and reopen their storage. Other damaged components use their own repair rules. Recover ammunition through normal resupply.

##### TestMode damage display

With TestMode enabled, look at a vehicle or occupy a seat to inspect its damage components. The overlay shows component ID, type, current and maximum HP, state, assembly, rack rounds and capacity, and protected compartment membership. Thick magenta outlines mark intact racks and dashed outlines mark destroyed ones. The firing player sees up to eight recent server trajectories in green, the first contact in orange, and outlines of the resolved hitboxes at impact in violet. The HUD records the launch position and direction, processed contacts, armor and module damage, ammunition occupancy, ERA, venting and the reason the projectile stopped. Use PgUp and PgDn to inspect more contact details. A trace stays visible for five seconds after its last update.

### Fuel consumption

`MaxFuel` is capacity in game fuel units. In `MCH_EntityBaseVehicle.updateFuel`, an eligible server-side vehicle accumulates `min(max(driveThrottle, accessoryThrottle) * 1.4, 1) * FuelConsumption * getFuelConsumptionFactor()` once per 20 ticks. The accumulator retains fractional fuel between deductions. Normal consumption pauses while fuel is being supplied, and `MaxFuel = 0` disables the capacity limit. Use this behavior and established vehicle definitions to tune fuel and range.

## Sensors, countermeasures, UAV flags

Active radar is enabled by default only for equipped vehicles. `HasRadar false` disables it even
when older radar keys exist; otherwise an explicit `RadarType` or `EnableEntityRadar true` preserves
existing pack behavior. With no active-radar declaration, a vehicle never emits an RWR signature.
`RWRType` is a passive receiver and does not imply radar equipment. Passive RWR continues operating
while active radar is off; switching radar off clears contacts and removes the vehicle's emission.

| Key | Type | Default | Notes |
|---|---|---:|---|
| `HasRadar` | boolean | inferred | Explicit capability override; takes precedence over all inferred values. |
| `RadarType` | enum | `EARLY_AA` | Explicit presence implies radar equipment; invalid values fall back to `MODERN_AA`. The default alone does not imply equipment. |
| `RWRType` | enum | `NONE` | Invalid values fall back to `NONE`; set `DIGITAL` to enable the current RWR display. |

| `LWR` | boolean | false | Controls the tank laser warning alert sound. Tanks play the warning only when this is `true`; it is separate from `RWRType`, flares, chaff, APS, and smoke launchers. |
| `NameOnModernAARadar`, `NameOnEarlyAARadar`, `NameOnModernASRadar`, `NameOnEarlyASRadar` | string | `?` | Radar labels. |
| `Stealth` | float[0..1] | 0 | Visibility modifier. |
| `UAV`, `SmallUAV`, `NewUAV`, `NewSmallUAV`, `TargetDrone` | boolean | false | UAV/NewUAV force camera view and add a hidden seat when needed. UAV vehicle items skip normal hold-to-deploy placement: large UAVs tell players to use a UAV Station, while small UAVs tell players to use a UAV Station or Portable UAV Controller. `TargetDrone` also sets `UAV`. |
| `OnboardUAVControl` | boolean | false | Enables the remote console in the first passenger seat when that seat is configured with `AddGunnerSeat` and another player occupies the pilot seat. The AH-64E enables this setting. |
| `HandheldUAVRecovery` | boolean | false | Lets the owner pack a landed, disconnected small UAV into inventory with its paired handheld controller. The UAV needs an empty onboard inventory and no station link, riders, tow connection, or cargo racks. Recovery uses the standard vehicle item format and its fuel and damage settings. The RC Goblin and CH-47 Radicon enable recovery. |
| `FiberOpticCableLength` | integer, blocks | `0` | Enables fiber optic control through the Handheld RC Controller for a pilotable `SmallUAV` or `NewSmallUAV`. Use `0` for radio or `8`–`128` for a cable. The RC Goblin uses a 96-block reel. A positive value applies to new handheld connections. |
| `enablegunnermode`, `concurrentgunnermode`, `enablenightvision`, `enableentityradar`, `EnableEjectionSeat`, `EnableParachuting` | boolean | false | Shared feature toggles. Parachuting is disabled if repelling hooks exist. |
| `HasBombSight` / `EnableBombSight` / `EnableBomberSight` | boolean | true | Enables the first-person pilot gunner bombsight toggle when ballistic prediction is available. Set false for gunships or other aircraft that should keep gunner mode without a bombsight. |
| `FlareType` | int list[1..10] | none | Enables flares when at least one type is present. |
| `FlareOption` | vec3 | default flare position | Flare spawn position. |
| `HasChaff`, `HasMaintenance`, `HasAPS` | flag | absent object | Value text is ignored; presence creates the subsystem object. `HasAPS` enables the server-owned hard-kill APS. |
| `APSUseTime`, `APSWaitTime`, `APSRange`, `APSAmmo` | int | reload 0..10000, arming 0..10000, range 1..128, ammo -1..1024 | APS reload ticks after an interception, arming delay, detection range, and charge capacity. `APSAmmo = -1` (the compatibility default) is unlimited, zero is empty, and positive values are finite. |

APS only considers native MCHeli projectile entities. Weapon definitions may set `APSInterceptable = true` or `false`; when omitted, guided AA/AS/AT/TV missiles and rockets are interceptable, while bombs, guns/cannon shells, marker rockets, dispensers, bomblets, and torpedoes are not. Flares and chaff are never projectile candidates.

`APSRange` is a radius in blocks from the vehicle position. The server checks terrain line of sight and uses configured vehicle hit regions to predict direct hits. A projectile that crosses into range between scans can be intercepted before vehicle impact. The system excludes its own vehicle's projectiles, including after a save reload. Each successful interception spends one finite charge and starts the configured reload. A ready system can intercept at most once per tick, including with a zero reload setting. A wreck or a vehicle without enabled APS cannot intercept.

## Visual and attachment keys

Visual keys do not usually affect physics unless explicitly noted.

- Weapons: `AddWeapon`, `AddTurretWeapon`, `AddPartWeapon`, `AddPartRotWeapon`, `AddPartTurretWeapon`, `AddPartTurretRotWeapon`, `AddPartWeaponChild`, `AddPartWeaponMissile`, `AddPartWeaponBay`, `AddPartSlideWeaponBay`.
- Racks/hooks: `AddRack`, `RideRack`, `CanMountShip`, `MobDropOption`, `AddRepellingHook`.
- Ship rack eligibility: `CanMountShip = false` prevents this vehicle from mounting racks on ship entities, which is useful for oversized aircraft such as strategic bombers that should not land on carriers. The default is `true` for legacy content-pack compatibility. The bundled plane config references now set this key explicitly: large bombers, large transports, AWACS/tanker aircraft, and other oversized non-carrier aircraft use `false`, while carrier-suitable planes use `true`.
- External payload limits: `MaximumExternalPayloadCapacity` sets how much total vehicle weight this vehicle can chain-tow or carry across all occupied racks in pounds, and `Weight` sets this vehicle's own chain/rack payload weight in pounds. Rack mounting subtracts the weight of every already-mounted rack vehicle plus the incoming vehicle and rejects mounts that would make the remaining payload negative. Defaults are `0` lb capacity and `50000` lb weight, so vehicles cannot chain-lift or rack-carry other configured vehicles unless a payload capacity is explicitly configured. Rack paradrop fallback also uses `Weight`: vehicles over 34,800 lb exceed the cargo airdrop parachute limit and are released without spawning a paradrop parachute. Planes cannot use chains because chain towing is treated as cargo-hook transport.
- Part animation: `AddPartHatch`, `AddPartSlideHatch`, `AddPartCanopy`, `AddPartSlideCanopy`, `AddPartLG`, `AddPartLGRev`, `AddPartLGHatch`, `AddPartSlideRotLG`, `AddPartThrottle`, `AddPartRotation`, `AddPartLightHatch`.
- Ground visuals use `SetWheelPos`, `AddCrawlerTrack`, `AddTrackRoller`, `TrackRollerRot`, `AddPartWheel`, `PartWheelRot`, and `AddPartSteeringWheel`. A crawler path may end with `steer/pivotX/pivotY/pivotZ/maxDegrees`. This turns the belt and optional `$crawler_trackN_frame` MQO group around the specified knuckle with the existing wheel steering input. `N` is the zero-based path index. Configure the vehicle handling separately using its tank keys.
- Effects/sound/render: `AddParticleSplash`, `particlesscale`, `EnableSeaSurfaceParticle`, `Sound`, `SoundRange`, `SoundVolume`, `SoundPitch`, `hideentity`, `SmoothShading`, `AddSearchLight`, `AddFixedSearchLight`, `AddSteeringSearchLight`, `RotorSpeed`.

### Weapon display names

The weapon definition's `DisplayName` supplies the weapon and selected ammunition name. Use an explicit label when two installations would otherwise display the same name. In the vehicle definition, set `WeaponStationLabel = bismarck_15cm@port_fore, Port Fore` to display `(Port Fore)` after the weapon name. Use the exact ID from `AddWeapon` or `AddTurretWeapon`, including any `@station` suffix. Declare at most one label per ID and reuse it for all barrels attached to that selection.

Keep existing station IDs and their references when migrating a content pack. Use `WeaponStationLabel` for any positional text players previously saw from the station ID. With no explicit label, the HUD and vehicle weapon selector use the weapon's `DisplayName` by itself.

#### Weapon orientation and muzzle pivots

For `AddWeapon` and `AddTurretWeapon`, field 9 is the neutral heading in degrees. Model +Z is 0°, model −Z is ±180°, and positive yaw turns toward model −X. Fields 10–11 are traverse offsets from that heading. Use `0, 0` for a fixed heading or `-360, 360` for unrestricted traverse. Fields 12–13 limit elevation in the barrel's own frame, with positive pitch pointing down. Fields 5–6 add firing yaw and pitch. Set them to zero for a barrel aligned with its configured neutral pose.

Put the neutral bore exit in fields 2–4, the traverse pivot in 14–16, and the elevation trunnion in 17–19, all in model-local blocks. A single pivot serves both axes. A bare `AddWeapon` row accepts a single pivot when the neutral heading is nonzero, or both pivot triples at any heading. A named station or `AddTurretWeapon` also accepts one pivot at 0°. A nonzero neutral heading or an explicit pair of pivots uses the full hull transform. With calibrated pivots, these mounts fire from the bore exit. Legacy forward rows with a single pivot keep their original launch behavior.

Use `AddWeapon` with `AddPartWeapon` for hull-relative mounts, including independent turrets. Use `AddTurretWeapon` with `AddPartTurretWeapon` when the parent turret carries the weapon. Give each independent installation its own station and matching model part. For a camera attached to the parent turret, set the gunner seat's turret-follow field. Keep the camera position, pivots, and barrel in the same neutral pose.

## Minimal shared skeleton

```ini
displayname = Example Vehicle
Category = EXAMPLE
addtexture = example_vehicle
AddSeat = 0.0, 1.0, 0.0
HUD = none
maxhp = 50
speed = 0.1
```
