# Permitted vehicle work

## Asset work

Asset work includes MQO and LOD models, textures and paint overlays, vehicle and weapon definition TXT files (including ammunition, seats, and cameras), localization, recipes supported by the existing asset systems, item icons, existing configuration parameters, and animation definitions supported by the runtime.

Treat requests to add, modify, remodel, or optimize vehicles as asset work unless the user explicitly requests runtime code changes. During asset work:

- Do not modify Java source, Gradle files, or dependencies.
- Do not modify the MQO renderer, loader, or shared vehicle systems during asset work. Correct asset defects in the affected assets.
- Do not introduce configuration parameters that require runtime code changes or change existing gameplay mechanics.
- Do not modify development tools unless explicitly requested.

### Asset-only validation

Use static asset inspection and existing standalone model preview tools. Do not compile, build, package, remap, or launch Minecraft during asset-only tasks. Do not create temporary files, test worlds, clients, servers, or custom validation infrastructure. Keep investigation notes in the task response.

Runtime testing requires an explicit user request. For asset-only work, the user performs in-game testing and provides development feedback. Report behavior that static inspection cannot confirm as unverified. Do not claim runtime behavior based on source inspection. Keep validation within the requested scope.

Read runtime source as needed to understand asset capabilities. Reading source does not authorize changing it. Report unsupported functionality and obtain explicit authorization before implementing a runtime feature.

**Adding a vehicle does not authorize modifying the underlying vehicle code.**

### Vehicle registration and configuration checks

- Give every new vehicle a valid `DisplayName` and an English localization entry under its registered `item.mcheli:<id>.name` key. Follow the existing item registration and display name conventions. Check that locale overrides use the expected key and case, and that each localization key is unique within its locale.
- Inspect functional vehicles of the same type before creating a definition. Match the requirements of that vehicle type, including its seats, running gear, and any drivetrain or special equipment it uses.
- Verify that every referenced model part, texture, and weapon exists and resolves through the runtime. Complete static asset and configuration validation against the current parser before finishing a vehicle addition.
- Startup definition loading must isolate parse and validation failures per resource, log the resource path and line, and continue publishing valid definitions; runtime reloads must remain transactional so one malformed weapon or item cannot suppress unrelated registrations.
- Correct invalid vehicle assets at their source. Change Java only when the Java implementation has a confirmed defect and the work is authorized under the runtime code rules below.

## Development tooling

Development tooling includes utilities for asset creation, model editing, indexing, previewing, conversion, vehicle definition generation, and inspection. Keep tooling outside the Minecraft runtime and its dependencies outside the distributed mod. Do not modify runtime Java during tooling work unless explicitly authorized.

## Runtime code work

Modify runtime code only when the user explicitly requests a new feature, mechanic, system, or code correction. Limit changes to the requested functionality. Reuse existing systems where possible, avoid unrelated rewrites, and preserve Java 8 and Forge 1.7.10 compatibility. Asset creation does not authorize a redesign of existing code.

- Fix defects in the existing gameplay system first. Preserve configuration semantics and balance during unrelated fixes. Never add gameplay parameters as workarounds for defects. Require an explicit request for new damage, armor, or penetration calculations.
- Use established design requirements for gameplay values and formulas, including conversions between gameplay properties. Report a limitation when the existing architecture cannot support a request.

For the M1150 MICLIC, use the [line-charge configuration reference](docs/vehicle-config-reference.md#line-charge-weapons). Treat the photo as a visual reference for overlapping fireballs and dense smoke. Tune deployment distances and blast strengths in Minecraft units. Keep the inert lead-in and launcher clearance sufficient for the configured blast, and preserve server-side terrain permissions and optional HBM mine removal.

### Entity DataWatcher and synchronization rules

- Before assigning a DataWatcher ID or merging changes that add synchronized fields, audit the complete entity hierarchy, including vanilla parents, subclasses, helpers, and mixins.
- Register each slot exactly once per entity instance. Keep IDs and data types identical on client and server. Check nullable registrations because Minecraft 1.7.10 can overwrite an occupied slot through `addObjectByDataType`.
- Respect the Minecraft 1.7.10 ID range of 0–31 and the metadata encoding, including the reserved terminator byte. Use an existing synchronization mechanism if no suitable slot remains.
- Keep DataWatcher IDs, Forge entity registration IDs, runtime entity IDs, and packet IDs distinct. Never suppress duplicate registration exceptions.

### Development mod compatibility

`dependencies.gradle` loads every JAR in `devmods` through `rfg.deobf`. Keep the UniMixins
0.3.1 runtime JAR in `devmods`; the matching convention-plugin dependency is excluded from
runtime to prevent duplicate Mixin bootstrap.

BetterSprinting 2.3.0's `TransformerEntityPlayerSP` replaces the vanilla
`MovementInput.updatePlayerMoveState()` call in `EntityPlayerSP.onLivingUpdate()` with
`LivingUpdate.injectOnLivingUpdate(EntityPlayerSP)`. Combatives 1.2.2.1 adds a required Mixin
injection after the vanilla call, so it finds zero sites with BetterSprinting installed. The
vanilla target and Combatives refmap are otherwise valid; this is a coremod transformation
conflict, not a bad Minecraft mapping or an MCHeli Mixin collision.

When both mods are in `devmods`, the build generates a development-only Combatives copy and
rewrites that one refmap target to BetterSprinting's replacement call. Keep the injection
required, leave the original external JAR untouched, and do not package the generated copy.
The general `devmods` file-tree loading must continue to include external JARs automatically.

## Mixed work

When the user explicitly requests both asset and runtime changes, identify each set of changes and keep both within scope. Use existing functionality before introducing new functionality. Without authorization for runtime code changes, default to asset-only work.

# Drafting Table and NEI

- Assign each new military vehicle a Drafting Table era using the represented variant's service introduction date. Reuse a verified `TechYear` or document a `DraftingEra` override. Use Unclassified for civilian, agricultural, and construction vehicles. Follow the War Thunder+ approach of documented vehicle variants and gameplay abstractions suited to Minecraft.
- Assign every new craftable item a `DraftingCategory` or place it in an established ammunition category directory. Follow the [Drafting Table configuration reference](docs/vehicle-config-reference.md#drafting-table-navigation).
- Validate recipe outputs and ingredients against the item registry before exposing them to the Drafting Table. Log invalid definitions with their source and preserve other valid recipes from the same pack.
- Make all registered crafting recipes discoverable through optional, client-side NEI integration, including recipes for custom crafting stations. Show the actual station and keep its crafting restrictions enforced.
- Use the station's existing recipe registry for result and ingredient lookups so new recipes appear automatically. Never register a second crafting recipe for NEI.
- Keep existing content packs usable through the All, Unclassified, and Miscellaneous filters. Use browsing categories, name search, scalable controls, and bounded selections to keep large catalogs accessible and stable. Drafting Table eras are browsing filters.

# Vehicle gameplay philosophy

- Follow War Thunder+ gameplay design. Prioritize runtime stability, accessible controls, consistent gameplay, and realistic vehicle capabilities. Add simulation detail when it benefits play.
- Follow established vehicle control conventions. A single player in the primary seat of a conventional tank must be able to drive, aim, traverse the turret, and operate the primary weapon and its ammunition selections. Use established Abrams and Leopard 2 definitions as references.
- Keep additional crew positions as optional gameplay functions, including independent secondary mounts and useful views. Preserve established specialized designs and vehicle-specific mechanical limits. Obtain explicit approval before making crew separation mandatory.

# Mandatory vehicle research standards

Historical and engineering accuracy govern all vehicle development. Before assigning values for a new vehicle or revising an existing configuration, research the actual vehicle's variant, production period, and equipment fit. Apply the same research to modeling decisions. Cover vehicle dimensions and weight, armor thickness and protection, engine performance and mobility (including maximum forward and reverse speeds), fuel capacity, crew layout, weapon designations and cartridge specifications, ammunition capacity and types, magazine and belt capacity, reload speed, gun elevation and depression, turret rotation speed and traverse limits, equipment configurations, historical introduction dates, and variant-specific differences.

Use the highest-priority reliable source that applies to the specific variant and specification. Follow this order from highest to lowest priority.

1. Official manufacturer specifications and technical manuals.
2. Military documentation, government publications, and historical records.
3. Museum documentation and preserved vehicle research.
4. Reliable technical publications and historical reference books.
5. Wikipedia and other reference databases with verifiable citations.
6. War Thunder Wiki and other game-derived reference sources.

Use reliable real-world specifications to establish actual vehicle performance and resolve conflicts with game statistics. When a reliable real-world specification is unavailable, use War Thunder vehicle statistics as a gameplay reference. Use stock Realistic Battles statistics by default. Use Arcade Battles or fully upgraded statistics only if the project defines a different standard. If War Thunder lacks the exact vehicle, check mechanically similar vehicles and explain why the comparison applies to the value being researched.

Use comparable MCHeli Overdrive vehicles to maintain gameplay balance. Verify any copied statistic against evidence for the target variant. Existing configuration values serve as balance references and require independent verification before they can support a historical claim. Estimate a value only when reliable specifications and suitable references are unavailable. Base the estimate on relevant mechanical evidence. Age, nationality, weight, or broad vehicle category alone are insufficient.

For significant researched configuration values you add or change, put concise source comments beside the relevant values in the affected vehicle or weapon definitions. Name the source and include a page, table, section, or link where available. Identify whether each value comes from a verified real-world specification, a game statistic, a comparable vehicle, or an estimate. Name the variant used for a comparison and explain the basis for an estimate. For conversions, record the documented value and units where applicable, follow established MCHeli Overdrive units and configuration conventions, and label deliberate gameplay abstractions.

## Configuration defaults and applicability

For every new vehicle and configuration revision, review all relevant settings, including fields omitted from the definition. Inspect each inherited default and trace which runtime system uses it. Set an explicit value when the default gives incorrect behavior for the vehicle. Review omissions in templates independently and omit settings the vehicle has no use for.

`EntityWidth` and `EntityHeight` pertain to the player. Never derive these values from real-world vehicle dimensions or model geometry. Use the following values in every new vehicle definition unless the vehicle requires a specific exception. Apply the same standard when revising these fields.

```ini
;ENTITY WIDTH AND HEIGHT PERTAIN TO THE PLAYER.
EntityWidth = 1
EntityHeight = 1
```

Use `BoundingBox` entries to define the vehicle's collision and damage geometry.

### Ground vehicle steering

Use `SteeringType` for the represented variant's actual steering mechanism. Choose `Wheeled` for steered wheels or pivoting track modules, `Articulated` for a frame hinge, `Skid` for side-speed steering, `ClutchBrake` for an inner-side reduction or brake, and `Neutral` when the sides can counter-rotate. Conventional wheeled steering needs movement to change heading. Wheeled vehicles with differential side drives can pivot or neutral-steer when their transmission supports it.

A pivot turn keeps the inner side stationary and moves the outer side. Neutral steering turns around the vehicle center with the sides moving in opposite directions. A vehicle can pivot from rest by engaging one side even if its gearbox cannot counter-rotate in neutral. Use `PivotTurnThrottle = 0` for these stationary capabilities and keep a positive threshold for differential steering that requires rolling. Verify the mechanism and capability for the specific variant. Aim for realistic steering that remains practical on uneven Minecraft terrain and in confined spaces. Add simulation detail only where it improves maneuverability or conveys a meaningful difference between vehicles.

# Civilian wheeled suspension and terrain traversal

- Inspect the wheel groups in the assembled MQO at neutral ride height. For the measured tire path, enable `CivilianCarGrip` and set `SetWheelPos = halfTrack, treadY, axleZ1, axleZ2, ...` in model-local blocks. X is mirrored, Y is the tire's lowest point at neutral ride height, and +Z is forward. Use a representative half-track where the two axles differ slightly. Check each center and preserve the full wheelbase. Set `SuspensionTireSize = radius, width` from the modeled tires, including the model's scale. `CarWheelRadius` continues to describe the nominal tire for engine RPM and gearing.
- Treat `AddPartWheel` as the rendered rotation pivot. The renderer matches it to the nearest physical wheel in X/Z and interpolates its travel independently. A visible wheel can touch or overlap a surface while its configured tread has no contact. Tire grip and suspension load require current block-shape contact within suspension travel. Terrain preview can guide pitch before the wheel arrives.
- Measure static clearance from the neutral tread plane to the lowest fixed underbody geometry. Check bumpers, approach and departure angles, and breakover at the wheelbase midpoint at full compression. Set `SuspensionChassisFloor` from the measured lower face of the central body when the default movement collider extends below the model. Check the existing compound body boxes separately. Keep player `EntityWidth` and `EntityHeight`, armor factors, and wheel contact geometry independent.
- `SuspensionTravel` is total vertical movement in blocks. Half the travel is available on each side of the neutral pose. Use variant-appropriate rates and verify stable stationary support with the modeled center of mass, including when only one axle or one side carries load. Use the following gameplay starting points with a 1:1 model and adjust for the represented vehicle.

| Classification | Ground clearance | Total travel (blocks) | Terrain characteristics |
| --- | --- | ---: | --- |
| Dedicated off-road vehicle | High | 0.30–0.40 | Rough terrain with substantial articulation |
| Pickup truck | Medium to high | 0.26–0.34 | Rough terrain within approach and departure clearance |
| Conventional SUV | Medium to high | 0.24–0.32 | Uneven terrain with moderate articulation |
| Performance SUV | Medium | 0.20–0.25 | Moderate uneven terrain with firmer suspension |
| Passenger sedan | Low to medium | 0.22–0.28 | Gentle unpaved terrain with limited breakover clearance |
| Sports car | Low | 0.18–0.23 | Gradual transitions and reduced underbody clearance |
| Supercar | Very low | 0.15–0.18 | Shallow approach and breakover angles |

- Civilian ground vehicles must have a minimum effective `StepHeight` of `1.0`, including when a definition omits it or supplies a lower value. Higher values may be used for capable off-road vehicles. Playable Minecraft terrain traversal takes priority over strict real-world ground clearance. The suspension and collision solver must support straight and diagonal travel over one-block elevation changes, including when one wheel reaches the step before the others. Keep wheel compression and traction tied to actual contact. A raised move must sweep the chassis and tire bump stops and settle against terrain or at wheel support. Check taller walls, low headroom, and gaps as well as ascents and descents over full blocks, slabs, and stairs.
- Validate significant ground vehicle physics changes with the production mod in a normal terrain-generated Minecraft world. Include representative wheelbases, clearance and drivetrains on natural hills, uneven ground, block edges, and diagonal approaches. Controlled obstacles can isolate a regression. Superflat testing alone is insufficient for suspension validation.
- Assign `DriveType` to match the represented driven axles. FWD and RWD transmit torque through the configured driven axle when it has contact. AWD and engaged 4WD can transmit torque through either axle independently. The drivetrain has no selectable transfer-case mode. Preserve the existing engine, steering, braking and reverse controls unless separately requested.
- Common causes of stalls include copying inboard legacy probes, putting the neutral tread at the visible hub, mixing nominal and model-scale radius, setting the step allowance below one terrain block, and leaving a generic center collider below the actual frame. Read the parser and check the accepted collision pose before tuning propulsion. Retain the established handling of tracked and legacy vehicles.

## Semitrailer loading and terrain traversal

- Give every `FifthWheel` tractor at least `StepHeight = 1.0`. For semitrailers, keep `TrailerAxle` at the center of the axle group for articulation and put every axle row in `SetWheelPos` at its neutral tread height. Use the modeled half-track and tire radius. Sample block collision surfaces on both sides of each row for pitch and roll. Keep the kingpin aligned with the fifth wheel during terrain adjustment and check the trailer frame, tires, and secured cargo against obstructions. Check diagonal steps, shallow trenches, low headroom, and approaches in forward and reverse when runtime validation is authorized.
- Stage cargo on the ground beyond the loading end. Choose `AddRack` entry coordinates and a horizontal range that leave room for the full cargo footprint and small terrain-height differences. Put the rack itself at the center of the usable deck surface. Size `TrailerCargo` from the supported running gear and load envelope, allowing documented crawler-shoe overhang. Keep cargo class, weight, and dimension limits independent of `EntityWidth` and `EntityHeight`. Preserve the original cargo entity and saved rack link. For unloads, find solid support across the footprint and check the complete exit pose before dismounting the cargo. See [Semitrailers](docs/vehicle-config/tanks.md#semitrailers).

# Armored vehicle configuration standards

- Use the developer's [original MCH design notes](https://docs.google.com/document/d/1wP-D80ekNj4ffkPDH3FNNgTSrpMfKVsLFk5IBiFDyyw/edit) and the [current armor and hitbox reference](docs/vehicle-config/base.md#armor-and-hit-zones).
- For every ordinary hull or fixed-superstructure `BoundingBox`, divide `ArmorMinDamage` by the represented region's nominal armor thickness in millimeters. Record the region, thickness, calculation, and source beside the box. Label estimates and state the basis. Reserve factors above 1 for documented gameplay vulnerabilities.
- Use the weakest represented ordinary region as the starting point for `ArmorMinDamage`. Default `ArmorDamageFactor` to 1 for conventional tanks and start ordinary WWI armored cars at 0.8. Account for the resulting damage threshold and preserve documented exceptions. Treat `ArmorMaxDamage` as an incoming damage cap.
- Use maximum credible effective armor as a guide for heavily armored vehicle HP. Start below 100 mm of effective protection at 100 HP, then compare established vehicles and justify deviations. Keep effective protection estimates distinct from nominal plate measurements.
- Use `AddTurretHitBox = turret:weaponN, x, y, z, width, height, depth, factor` for armor on each rotating weapon assembly. `weaponN` identifies the yaw-carrying root in the rendered model and uses its configured pivot and weapon station. Use the same assembly key in `AddComponentHitBox` for turret-mounted components. See [armor and hit zones](docs/vehicle-config/base.md#armor-and-hit-zones).
- Measure the assembled MQO at neutral traverse. Fit separate cheek, side, bustle, roof, and mantlet regions where their geometry and protection warrant separate volumes. Use `ArmorMinDamage / nominal armor thickness in mm` for each region. Record the thickness, calculation, and source. Label gameplay estimates and explain their basis. Leave gun barrels, antennas, and unarmored fittings clear. Meet at region boundaries, remove overlapping static turret boxes, and keep hull, fixed casemate, and track boxes in their existing frames.
- Assign `DamageCategory` from the documented ammunition type and keep the exact designation. Use the existing armor and damage settings to resolve armor impacts.
- Define [explosive reactive armor](docs/vehicle-config/base.md#explosive-reactive-armor) only for modeled reactive armor on a documented variant. Give each independent bank a stable component ID, fitted exterior hitboxes, and its own model section on the matching hull or turret assembly. Preserve underlying armor geometry and UV mapping. Set protection and replacement costs as gameplay values.
- Use the present [fuel](docs/vehicle-config/base.md#fuel-consumption) and [crawler track](docs/vehicle-config/tanks.md#crawler-track-configuration) references. The original notes' fuel and speed experiments, projectile heuristics, and old packaging are historical. Per-face armor modifiers and alternate seat or turret behaviors are unfinished ideas.

## Vehicle damage components and track repair

- Use [vehicle damage components](docs/vehicle-config/base.md#vehicle-damage-components) only for vehicles that explicitly define them. Keep ordinary armor volumes and damage-only volumes separate. Use stable component IDs across revisions and give boxes the same ID only when they represent the same HP pool.
- Route projectile and wrench targeting through the selected impact region. Use the shared server-owned health, saved data, and entity metadata for every component type. Inspect component boxes through their configured hull, turret or joint motion before tuning damage.
- Treat damageable vehicle components as modules. A projectile with remaining piercing capability damages an intersected functional module and continues along the same movement segment without spending piercing on that module. Ignore destroyed module volumes in projectile collision and restore them when repaired.
- Resolve projectile contacts front to back, including blocks, unrelated entities, additional modules, and any intersected hull or turret. Apply each module hit and direct structural hit at most once per projectile. Keep existing penetration rules for structural, composite, spaced, reactive, and other dedicated protective armor. Preserve a valid continuation across a movement tick boundary while the projectile is still inside the struck structure. Keep physical collision separate from module damage state.
- Resolve valid ERA activation and consumption before underlying armor penetration. Successful armor protection must not prevent ERA consumption.
- For [optic damage](docs/vehicle-config/base.md#optic-damage), fit hitboxes to identifiable optic geometry and bind each pool to the crew seat and existing camera or weapon selection it serves. Use the model's hull or rotating weapon root as appropriate. Keep unrelated views and third-person access available, and preserve each station's existing night vision and thermal capabilities. Document gameplay durability and check damage, destruction, and wrench recovery on each distinct view.
- For [gun breech damage](docs/vehicle-config/base.md#gun-breech-damage), assign one stable component ID to each physical gun mechanism. Put the same `breech=<id>` suffix on every `AddWeapon` or `AddTurretWeapon` row that fires that mechanism. Give independently operable guns their own IDs, including alternating twin mounts, and keep the barrel-to-ID order consistent across ammunition choices. A rotary cannon with one shared mechanism uses one pool.
- Fit breech boxes to the neutral receiver or its accessible gun opening and bind them to the root that carries the gun through traverse. Check that surrounding armor and hull regions leave a reachable damage and wrench zone. Explain gameplay estimates for HP, damage scaling and cycle delay. Test ammo switching, partial damage, holds on destroyed guns, other stations, and recovery using the server firing and wrench paths.
- Give every new applicable armored vehicle [ammunition racks](docs/vehicle-config/base.md#ammunition-racks). Give each independent rack a stable component ID, a reachable volume fitted to the assembled hull or turret model, and ordered `AddAmmoRackStorage` rows bound to exact weapon station names. Allocate existing `MaxAmmo` without changing it. Document gameplay allocations and leave ambiguous storage unassigned.
- Derive rack occupancy from the server's loaded and reserve rounds. Use the existing armor and component damage paths to resolve the first valid damaging projectile hit on an occupied rack. Detonate or vent deterministically at any rack or hull HP. An occupied rack also reacts when other valid damage takes it to zero HP. Resolve ordered component contacts before finalizing ordinary hull destruction. Destroying a rack removes its rounds and capacity. Use the full configured `ExplosionSizeByCrash` for unprotected rack detonation and set catastrophic destruction before callbacks run.
- Give applicable new vehicles [protected ammunition compartments](docs/vehicle-config/base.md#protected-ammunition-compartments) with blowout panels when the represented variant and model support them. Give each compartment a stable ID, explicit rack membership and independent panel geometry. Preserve model UVs and unrelated racks and components. Venting removes the affected ammunition, destroys the member racks, applies configured residual damage and localized fire, and locks their storage until repaired. The vehicle remains operational when its resulting hull and component health permit it. Lethal residual damage produces an ordinary wreck. A successful vent never causes a catastrophic blast or turret ejection. Add a design-specific exception only when credible documentation establishes its applicability.
- Give compatible new tanks [turret ejection](docs/vehicle-config/tanks.md#turret-ejection). Use a genuine `$turret` section and a configured `weapon0` assembly. Catastrophic destruction ejects the turret. Verify attached and detached renders, in-flight and landed observation, distant snapshots, and saved wrecks when runtime validation is authorized.

- Opt in with at least one valid `AddTrackHitBox` per side of a tracked vehicle. Positive model-local X is the driver's left, and negative X is the driver's right. Use `AddTrackHitBox = x, y, z, width, height, depth, damageFactor` in blocks. Fit the volumes to the assembled running gear and keep protective hull and skirt geometry in hull boxes. Wheeled vehicles omit track hitboxes.
- Set `TrackArmorThickness` in millimeters for new legacy-format track pairs. Each side has one HP per millimeter. Use the represented track material thickness and record its source or gameplay estimate. Use modeled shoe width to fit the hitboxes. Existing definitions can use `TrackMaxHP` as a fallback.
- Keep hit regions local to the impact. Apply damage restrictions and the track factor before mutating the selected track. Track HP is server-owned, persisted independently, and synchronized to observers. Keep the stable IDs left_track and right_track when moving a tank to explicit component syntax. Migrate old per-side HP independently and seed both sides from old shared values when a save has no side information.
- Use the common propulsion and wrench paths. A destroyed side stops powered straight travel and its animation. Only a suitable drivetrain can pivot on one failed side. Two failed sides stop powered turning. Leave towing, gravity, racks, engine operation, and attachments governed by their own systems. The wrench repairs the targeted side independently of the hull and shows the existing repair popup. See [Track health and repair](docs/vehicle-config/tanks.md#track-health-and-repair).

- Keep TestMode damage diagnostics server-authored. Record the projectile's actual spawn, launch direction, traveled segments, intersections and termination. Show typed component geometry, health, ammunition occupancy and the most recent projectile contact, including penetration, rejected damage, detonation, venting, catastrophic destruction and turret ejection.

## Ground engine and radiator damage

- Use the [ground engine configuration](docs/vehicle-config/tanks.md#ground-engine-and-radiator-damage). Verify the represented variant's engine count, cooling type, rated power distribution, and radiator circuits. Give each physical engine and repairable radiator a stable component ID. Use radiator pools for liquid-cooled engines and use the air profile for engines that cool without a coolant radiator.
- Fit reachable chassis-local zones around the measured engine access panels and radiator openings. Preserve hull armor and collision boxes. Verify that a projectile and the wrench select each individual zone through the assembled model's damage geometry.
- Use the actual drivetrain and cooling links. Independent engines contribute their configured shares of rated power, and a damaged radiator affects only its associated engines. Bind the mower only where the modeled engine supplies its PTO. Keep weapons and other equipment under their existing operating rules.
- Document HP, heat rates, power penalties, and wear as gameplay values. Check that healthy engines can sustain intended duty, damaged radiators raise temperatures under load, and reducing demand restores cooling. Check forward, reverse, applicable powered steering, single-track pivots, coasting, waterboarding, repairs, and save/reload in the supported runtime.

## Turret rotation and seat input

- Use horizontal turret traverse in War Thunder stock Realistic Battles as the standard gameplay reference for `CameraRotationSpeed`, following the research rules above for variant selection and attribution. Round the reference to the nearest integer to follow MCHeli Overdrive configuration conventions. Distinguish manually operated turrets, powered turrets, limited-traverse casemate mounts, and anti-aircraft turrets when selecting a reference. Justify each value for its mount and avoid assigning the same value to unrelated vehicles as a placeholder.
- `CameraRotationSpeed` defaults to `1000`. With the normal weapon multiplier, this permits nearly unrestricted player aiming input where the clamp applies. The tank's `setAngles` method clamps both horizontal and vertical mouse deltas using the configured value, the processed time step, and the active weapon's `CameraRotationSpeedPitch` multiplier. Describe the field as an aiming input clamp and reserve degrees per second for the cited traverse statistic unless the runtime conversion is verified. `MobilityYawOnGround` scales hull steering on the ground. [Vehicle defaults](src/main/java/mcheli/aircraft/MCH_BaseVehicleInfo.java) · [Tank input and steering](src/main/java/mcheli/tank/MCH_EntityTank.java)
- Before assigning `CameraRotationSpeed`, check the configured seat order, the main weapon's seat assignment and any primary-seat fallback, and the input path that handles that seat. The primary rider mounts the vehicle directly and normally aims through `MCH_EntityTank.setAngles`. Fixed aim or rotation overrides can replace mouse-driven rotation. A player riding a passenger `MCH_EntitySeat` uses a separate client branch that calls `player.setAngles` directly. That branch applies the weapon's pitch multiplier and honors fixed-seat aiming, while bypassing the vehicle's `CameraRotationSpeed` clamp. This limitation applies to player input. NPC and ground crew aiming have separate paths that can use `CameraRotationSpeed`. [Seat and weapon assignments](src/main/java/mcheli/aircraft/MCH_EntityBaseVehicle.java) · [Client input](src/main/java/mcheli/MCH_ClientCommonTickHandler.java) · [NPC gunner](src/main/java/mcheli/mob/MCH_EntityGunner.java) · [Ground crew aiming](src/main/java/mcheli/compat/MCH_GroundCrewWeapons.java)
- Determine applicability from the configured operator of the mount. For example, the Renault FT gives the primary operator access to its cannon when the optional gunner seat is empty. The T-34 Model 1941 assigns its main gun to the primary seat and its hull machine gun to a passenger. Apply the aiming clamp to a primary operator where appropriate. Limiting passenger turret rotation requires a separate runtime code change. [Renault FT](src/main/resources/assets/mcheli/tanks/renault_ft.txt) · [T-34 Model 1941](src/main/resources/assets/mcheli/tanks/t-34-1941.txt)

### Existing MCHeli Overdrive gameplay values

| Vehicle | `CameraRotationSpeed` |
| --- | ---: |
| [T-55](src/main/resources/assets/mcheli/tanks/t55.txt) | 6 |
| [T-62](src/main/resources/assets/mcheli/tanks/t62.txt) | 10 |
| [T-72A](src/main/resources/assets/mcheli/tanks/t-72b.txt) | 12 |
| [T-72B3](src/main/resources/assets/mcheli/tanks/t72b3real.txt) | 24 |
| [M1A2 Abrams SEPv3](src/main/resources/assets/mcheli/tanks/m1a2.txt) | 25 |
| [Gepard](src/main/resources/assets/mcheli/tanks/gepard.txt) | 54 |

# Required vehicle toolkit workflow

Use the [vehicle development toolkit](README.md#vehicle-development-toolkit) for future vehicle work wherever its functions apply.

1. Search the asset index for compatible geometry and existing asset references.
2. Research the requested vehicle and variant using the mandatory source hierarchy. Inspect actual reference images of the represented variant.
3. Select an appropriate existing base model when available.
4. Modify the relevant geometry through the toolkit.
5. Reuse compatible textures and vehicle definitions.
6. Render the assembled model.
7. Inspect the preview against the references.
8. Correct the identified defects and repeat the relevant checks.
9. Export the completed assets and complete the checks allowed under [asset-only validation](#asset-only-validation).

Use toolkit operations instead of manually writing thousands of MQO vertices or creating one-off scripts that duplicate existing functions. Edit individual components when the rest of a model already meets the requirements. Consult the index before repeating repository-wide asset searches.

All vehicle modeling standards below remain mandatory. Valid geometry and successful asset loading do not establish visual accuracy.

# Vehicle modeling standards

### Reference-driven quality gate

- Model reconstruction requires calibrated, variant-matched orthographic references. A documented overall length or bounds match alone is not evidence of visual accuracy.
- Orthographic reference images must have a stated calibration method, units, view, source, license, and variant match. `verified` requires semantic review of the actual vehicle silhouette and components.
- Geometry recipes may derive explicit component profiles, cross-sections, attachment points, and alignment constraints only from supplied reference data. Missing points, views, or dimensions must be reported; the toolkit must not synthesize, estimate, or disguise them as historical geometry.
- Preserve donor bodies, UV seams, textures, running gear, pivots, weapon assemblies, camera-related groups, and unrelated components. Reconstruct only the explicitly selected object or section.
- Detailed plates, recesses, curves, grilles, hatches, suspension, track, and weapon mounts are modeled components, not substitutes for generic hull boxes or cylinders. Use actual loop geometry and consistent MQO winding.
- Comparison previews must use the same camera frame and scale where possible and may overlay only catalogued orthographic references. Overlay, contour, and silhouette reports are review candidates; they do not establish variant identity or historical correctness.
- Reject disconnected islands, unintended floating geometry, coincident duplicate surfaces, invalid UVs, and degenerate or inverted faces. Preserve deliberate openings and visible interior surfaces.
- A reconstruction remains incomplete until reference coverage, component alignment, moving pivots, texture/UV preservation, and static model quality checks are reported. Runtime fitting and firing behavior remain unverified until independently tested in game.

### Automated blueprint acquisition

- Future vehicle research is tracked under `research/vehicles/` and `research/blueprints/<internal_id>/`. The external workspace remains the source for restricted or unknown-license originals and caches.
- Store the master vehicle database and roster in `research/vehicles/`. Keep manifests, reference packages, sheet-region definitions, and production recipes with the exact vehicle internal ID.
- Track reference URLs and stable local/reference IDs for external images. Do not copy a reference into the repository unless redistribution rights are explicitly approved.
- Reconcile manifests with deleted, rejected, and duplicate images. Rejected hashes and source URLs must remain a persistent exclusion so acquisition does not repeat them.
- Repository research files must use relative paths. Machine-specific absolute paths belong only in external workspace mappings and must not enter Git.
- `.gitignore` excludes caches, intermediate processing, temporary downloads, duplicate acquisition folders, and generated comparison intermediates.

- Start acquisition by exact database `internal_id`. Resolve the historical designation, variant aliases, existing source URLs, dimensions, and visual reference pages from the external research database.
- Use public, configurable providers only: public APIs, museum/archive pages, database-listed pages, and explicitly accessible image/PDF sources. Never bypass authentication, CAPTCHA, paywalls, or access restrictions.
- Cache searches and original image downloads externally; resume from the vehicle manifest and cache rather than repeating completed work.
- Reject duplicates, corrupted files, irrelevant matches, and images below the toolkit resolution threshold. Preserve originals and processed contours separately.
- Classify view and image type mechanically. Historical photographs and perspective/isometric images are not orthographic drawings and must never receive a calibrated orthographic scale.
- Calibration may use only reliable dimensions or visible scale markings. Store the method and confidence; dimensions conflicting between sources remain unverified.
- Each acquired image requires source URL, page URL, attribution/rights information, variant match, view guess, image type, confidence, and verification status. Unknown licenses remain `unknown`.
- Generate recipe-compatible reference packages, but leave profiles and attachments empty until semantic reference review supplies them. Missing or unverified data blocks geometry inference.

Use [asset-only validation](#asset-only-validation) for all asset-only model, configuration, and animation checks. Leave checks that require a live game to the user and report them as unverified.

## References and established assets

- Inherit compatible assemblies as a unit when modeling derivatives. Copy a chassis with its crawler links, road wheels, drive sprockets, idlers, return rollers, and matching track paths, link spacing and direction, wheel pivots, and animation settings. Fit the assembly to the target hull and confirm the correct wheel count, track contact, and loop closure.
- Preserve model groups referenced by vehicle animation, weapon assemblies, and component definitions during recipe execution. Reject generated assets with unresolved references or unintended removal of required running gear; allow explicitly requested component removal only when no remaining definition references it. Report removed, replaced, and preserved groups, and leave donor assets unchanged.
- Copy compatible turret components together, including the shell, armor modules, equipment, and bustle fittings. Preserve their UV mapping and compatible texture regions when copying or moving geometry. Adapt an existing component first when it needs a different shape or fit. Create geometry when no suitable component exists.
- When creating a derivative vehicle, reuse existing model geometry for components shared with its parent vehicle. When an existing component has a suitable shape, adapt that component before creating replacement geometry. Do not reconstruct established vehicle architecture from primitive shapes without a valid reason.
- Inspect each affected vehicle independently. Compare the complete model against photographs, drawings, or preserved examples of the represented variant. Treat reported defects as a starting point and inspect related and recently added vehicles for the same problems.
- Use established high-quality MCHeli Overdrive models as visual benchmarks. Before changing an existing model, inspect the original and compare any replacement with both the original geometry and real-world references. Preserve accurate geometry and restore it if a replacement reduces visual accuracy. Never simplify established geometry solely to make procedural generation easier.
- Identify every vehicle that uses a shared model, texture, or other asset before overwriting it. Preserve established visual quality when deriving new variants. Process related vehicles together, sharing accurate platform geometry and depicting documented variant differences with the appropriate exterior parts. Preserve vehicle IDs and saved-world compatibility when consolidating assets.

## Model geometry

- Check every new or modified model, including affected LODs and moving parts, for inverted faces. Inspect MQO face winding and normal direction so exterior surfaces render from outside the vehicle and interior surfaces render from the positions where players can see them.
- Correct the affected geometry. Do not disable face culling or duplicate faces to conceal incorrect winding. Provide correctly oriented interior surfaces where visible.
- Check for unintended holes, overlapping or disconnected geometry, and floating parts. Preserve intentional openings and interior geometry.
- Reuse compatible existing vehicle geometry where possible. Preserve the established MCHeli Overdrive low-poly style.

## Vehicle glazing and interiors

- Use the [Nissan Skyline GT-R R32 model](src/main/resources/assets/mcheli/models/tanks/bnr32.mqo) and [definition](src/main/resources/assets/mcheli/tanks/bnr32.txt) as the moving-window reference. Its separate `$canopy1` window and associated assemblies use matching pivots, axes, and signed opening angles. Use the [Dodge Challenger model](src/main/resources/assets/mcheli/models/tanks/challenger.mqo) as a reference for separately modeled opaque door panels, dashboard, and glazing. Inspect the actual groups and atlas of a functional reference before authoring glazing for a new vehicle.
- Separate translucent panes from opaque frames, pillars, door skins, door liners, and cockpit structure. Keep opaque animated door geometry in its door assembly so it draws with solid surfaces and follows the door. Model visible interior door faces with inward-facing normals and adequate coverage from the windshield, opposite windows, and occupied seats.
- Keep fixed glazing within the rendered `$body` section or an established fixed-glass group that the vehicle renderer draws. Bind each moving pane to its door or canopy using an existing animated group convention. For separate `$canopyN` groups, match the door's `AddPartCanopy` pivot, axis, signed opening angle, or `AddPartSlideCanopy` translation. Preserve the pane's alignment with the frame at closed, open, and intermediate poses.
- Give glass and solid trim appropriate material assignments and UVs on every atlas and paint variant. MQO material labels and editor opacity describe the asset in the editor. The vehicle renderer determines transparency from the bound texture's alpha, including when two surfaces share the same MQO material. Use fractional alpha for glass, opaque texels for solid trim, and binary alpha where a cutout is intended.
- Use consistent winding for every triangle after MQO triangulation. Face exterior shells and the outside of panes outward, and orient visible cabin surfaces toward the cabin. Use one surface for a thin pane. Seat its perimeter inside the surrounding trim, and remove coincident and overlapping copies of the pane.
- Before completing a new vehicle or glazing revision, statically inspect UV alpha, winding, frame and pillar seams, opaque interiors, animation group bindings and their LOD equivalents. Check visibility along sightlines through the windshield and across the cabin, including toward the opposite windows and interior door panels. Apply [asset-only validation](#asset-only-validation) to civilian and military vehicles, construction equipment, aircraft, and helicopters.

## Vehicle scale

- Model ground vehicles at 1:1 scale using documented dimensions for the represented variant. Preserve full scale even for unusually large vehicles.
- Keep model dimensions, track paths and wheel positions, seats, cameras, and collision geometry aligned at the same scale. Fit `BoundingBox` entries to the model using the existing collision rules.
- Preserve the established scale of unrelated vehicle categories.

## Camera placement

- Place third-person cameras outside the hull and turret. Compare each position and its intended sightline with the actual model. Check the relevant turret traverse and elevation range for clipping and obstruction.
- Measure camera positions in model-local blocks from the assembled MQO. +Y is up and +Z is forward. For an external main-gun view, center X over the turret ring and gun centerline where they coincide, set Z over the ring for clearance throughout traverse, and set Y to clear the roof, optics, and barrel through the configured pitch range. Check the sightline along the neutral weapon direction and at its movement limits. Fit the camera to the geometry and leave `EntityWidth` and `EntityHeight` independent.
- When the primary rider both drives and aims the main gun, use `CameraPosition = x, y, z, true` for the combined view. The fourth field keeps the primary custom camera active outside gunner mode. The first seat uses this setting even when declared with `AddGunnerSeat`. For centered examples, the [T-64B](src/main/resources/assets/mcheli/tanks/t64b.txt) uses `CameraPosition = 0.0, 3.5, 0, true` over its turret pivot and the [Leopard 2A4](src/main/resources/assets/mcheli/tanks/leopard2a4.txt) uses `CameraPosition = 0.00, 3.43955, 1.00, true` on its forward centerline. Measure each model before choosing coordinates.
- With separate driver and gunner seats, use `CameraPosition` for the primary driver view and fields four through six (`camX, camY, camZ`) of the passenger gunner's `AddGunnerSeat` for its own view. Keep the first three fields as the seat coordinates. The optional tenth field controls whether the position follows the turret. Keep hull-mounted viewpoints hull-relative. The parser supports gunner camera coordinates through the seat definition and has no `GunnerCameraPosition` key.
- The [M1A2 Abrams SEPv3](src/main/resources/assets/mcheli/tanks/m1a2.txt) uses `CameraPosition = -1.00, 3.00, 0.90, true` for its combined primary station and `AddGunnerSeat = -0.55, 1.00, -0.96, -0.846, 3.60, 0.373, false, -90, 90, true` for its independent commander camera. Its offset primary view belongs to that model. For a separate main gunner, the [Renault FT](src/main/resources/assets/mcheli/tanks/renault_ft.txt) uses `CameraPosition = 0, 2.10508, 0.26, true` for the driver and `AddGunnerSeat = 0, 0.88508, 0.26, 0, 1.84508, 0.26, false, -45, 25, false` for the cannon operator.
- Preserve intentional first-person interior views and dedicated gunner, commander, driver, and weapon sight positions.

## Exterior quality and verification

- Match the level of geometric detail across the major components. Pair detailed chassis with equally detailed turrets and superstructures. Use sufficient geometry for complex curved and cast surfaces, and check silhouette, dimensions, and the proportions of individual components against the references. Use low-poly modeling to optimize accurate shapes.
- Check mounts, pivots, and clearances in the available standalone poses. Verify that intended wheel and track contact surfaces align with the preview ground plane. Check the represented variant's suspension, rigging, and exterior fittings where applicable.
- For every tracked vehicle, measure both sides against the full swept geometry of the rendered links, including their width, thickness, and rotation around the entire configured path. Keep the inner faces of side skirts outboard of the links and maintain positive clearance from fenders, mudguards, brackets, and adjacent hull surfaces through any configured steering or suspension travel. Preserve intended running gear contact and support the skirts with fenders or mounts that clear the belt. Check front, rear, underside, and close-up side previews and record the minimum clearance.
- Use consistent textures and materials across compatible surfaces. Align camouflage where it is intended to continue across panels. Correct stretched UVs, incorrect texture mapping, and material mismatches.
- Complete reference research, geometry, textures, and model-dependent configuration for each family before moving to the next. Reconstruct geometry when cosmetic corrections cannot resolve proportion, silhouette, or recognition defects.
- Judge the complete assembled model from representative angles in the existing standalone preview tools. Check how it sits on the ground, how its materials read together, and its silhouette at a scale comparable to normal play distances. Successful parsing, loading, or spawning does not establish visual accuracy. Follow [asset-only validation](#asset-only-validation) and report remaining defects, missing references, and unverified runtime behavior.

## Vehicle weapon configuration standards

- Research the represented variant and each fitted weapon station before changing a definition. Cross-check published designations, cartridge dimensions, feed sizes, stowage, and compatible cannon ammunition against manuals, manufacturer or museum records, and reliable references using the mandatory source hierarchy.
- Name machine guns `<Caliber>x<CaseLength>mm<OptionalCaseSuffix> <WeaponDesignation> Machine Gun`. Use lowercase `x`, retain suffixes such as `R`, and keep useful mount or load labels such as `(Coaxial)`, `(RWS)`, and `[API-T]`. Keep internal weapon identifiers stable when correcting display names.
- Set `Explosion`, `ExplosionBlock`, and `ExplosionInWater` to zero for conventional machine gun rounds, including armor-piercing, tracer, and conventional incendiary loads. Retain explosive behavior only for documented explosive ammunition. Identify the weapon and round from their definitions because `MachineGun1` and `MachineGun2` also implement cannons and autocannons.
- Set `Round` to the actual feed size and `MaxAmmo` to total ammunition assigned to that station or ammunition type, including the loaded feed. Match `SuppliedNum` and reload timing to comparable project weapons. Allocate a shared supply once across the stations that draw from it.
- Use the Abrams configurations, particularly the six allocations totaling 42 rounds on the M1A2, as examples of how to distribute the variant's total cannon capacity across period-appropriate ammunition models. Use documented loads and ready-rack or autoloader capacities when available. Cite the source and mark estimated allocations in the affected definitions.
- Inspect all active firing, animation, and shared-definition references before changing a weapon. Use a vehicle-specific definition when a shared definition cannot represent both variants. Keep existing weapon slots in order for saved ammunition and append new ammunition selections.
- Bind cannon recoil only to the ammunition definitions for that cannon. Inspect firing and recoil bindings so the coaxial and roof machine guns can fire independently without moving the cannon barrel. Check the display-name and localization definitions used by the weapon HUD, vehicle tooltips, and creative search. Confirm firing behavior and the resulting display names in-game when runtime testing is explicitly requested.

### Tank gun loading and fatigue

- For an automatically loaded tank gun, leave `HeatCount` and `MaxHeatCount` at zero across its ammunition selections. Use the firing and reload timings to represent the loading mechanism. Independently mounted machine guns can still use heat for their own firing behavior.
- For a manually loaded tank gun, use positive `HeatCount` and `MaxHeatCount` to model loader fatigue during sustained fire. Tune the pair for shell weight and handling using comparable guns. The Sherman and Abrams families illustrate different fatigue settings. Cite the comparison and describe the values as gameplay tuning.
- Set `Delay` for the shot interval and `ReloadTime` for the feed reload, both in ticks. Match each to the configured loading cycle and keep timing consistent across ammunition for the same gun unless the load requires a different cycle. Use `Round = 1` where the configuration reloads after each shot. Use the assigned ready feed for multi-round configurations. The T-72B3M and Type 90 illustrate the two approaches.

### Tank and armored fighting vehicle weapon groups

- Set `Group = maingun` in every applicable primary gun weapon definition. All ammunition types fired through the same gun, including gun-launched missiles, must share its group. Switching ammunition must respect the firing delay and reload from the last shot.
- Give independently fired guns separate groups. The Mark V uses `maingun_port` and `maingun_starboard` for its two sponson guns. A linked mount that already alternates barrels from one trigger can share a group across its ammunition selections.
- Keep coaxial and roof machine guns, spotting rifles, and separately mounted secondary weapons out of the main gun group.
- Audit group declarations, weapon definitions shared by other vehicles, and actual mount and seat assignments whenever adding or modifying a tank or armored fighting vehicle. Use the M1A2 Abrams and K1 family as references for a shared cannon and independent secondary weapons.

### Ammunition standards

- Format ammunition display names as `Designation - Ammunition Type`. Examples include `3BM15 - APFSDS`, `3BM22 - APFSDS`, `3BK18M - HEAT-FS`, and `3OF26 - HE-FS`. Use the specific designation when available. For combined cannon and ammunition names, follow the established `Gun Name [Designation - Ammunition Type]` format. Retain the mounted machine-gun naming convention and keep definition IDs stable.
- Research compatibility with the exact vehicle, gun, and production variant. Inspect existing ammunition definitions before creating one and reuse them where compatible. Use public technical references and War Thunder vehicle and ammunition specifications where available, following the mandatory research source hierarchy.
- Give future vehicles compatible dedicated ammunition for every finite reloadable weapon or payload. Use `Item = count, modid:item[, metadata]` in the weapon definition. Put iron, gunpowder, and other crafting materials in the ammunition recipe. Use an existing dedicated item when the cartridge or payload, load, and feed or launcher are compatible. Caliber alone is insufficient. Keep incompatible chamberings, special feeds, and distinct load types separate, and share one item ID across compatible vehicles and mounts.
- Place new ammunition definitions under `assets/mcheli/item/ammunition/` by category. Include an English display name and tooltip, reuse a matching 64×64 ammunition icon where practical, and give the item a Drafting Table recipe with `DraftingTableOnly = true`. Preserve previously registered ammunition IDs. Cite the basis for compatibility beside any assignment that relies on a researched specification.
- Treat the weapon's `Item` lines as one complete package per `SuppliedNum` increment. Preserve quantities and metadata of separately required payloads, including native mine items and optional modded components. Check that the vehicle GUI and NEI show the same complete package that automatic cargo loaders consume. Keep survival ammunition loaders cargo-backed.
- Check penetration, projectile velocity, reload time, damage, explosive power, and ammunition capacity against comparable MCHeli Overdrive configurations and established gameplay balance. Preserve existing units and the mapping between documented specifications and weapon configuration values. Label estimates and their basis, and use comparable in-game ammunition when reliable data is unavailable.
- Set `DamageCategory` from the actual load. Use `Kinetic` for conventional AP and sabot rounds, `ChemicalEnergy` for shaped-charge rounds, and `Explosive` for conventional HE. Use comparable definitions for direct damage, piercing and blast values. Check the projectile construction before carrying over an unusual effect, such as the small blast on the Sherman's M61 APCBC.
- Use general blast terminology from the [UN SaferGuard glossary, IATG 01.40](https://data.unsaferguard.org/iatg/en/IATG-01.40-Glossary-terms-definitions-abbreviations-IATG-V.3.pdf#page=9). Keep estimated effects within the established in-game damage system. Use comparable in-game explosive values when filler information is unavailable. Do not invent real explosive compositions or translate real blast calculations directly into Minecraft block-destruction values.

## Construction equipment controls and HUD

- Research the represented machine's operating controls using the mandatory source hierarchy. Use ISO as the default for conventional hydraulic excavators. Assign loaders, dozers, backhoes, cranes, drills, bucket-wheel excavators, pavers and agricultural implements according to their own control principles. Cite the reference and identify any gameplay simplification.
- Define vehicle-specific banks with `ConstructionControls` and describe each assigned direction with `ConstructionDirections`. Keep driving, camera and attachment controls separately bindable. Every essential function must work with a keyboard. Reserve mode switches and continuous machine functions for contextual buttons. Use separate banks only when the operator needs another set of functions.
- Use the shared simultaneous joint input, server-side bounds and terrain permissions. Keep machine-specific limits, pose persistence and automatic joint ownership. Apply model-local pivots and cutting edges at model scale. Opt in to expanded coordinates only for models that require them.
- Render both sticks from the input sent to the server. Show the operating mode, actual bindings, available movements and any configured physical input. Keep fuel, health, travel, cargo and interlock information where it applies. Show only supported functions and place controls away from the work view.
- For drills, keep boom positioning, feed and the stabilizer interlock distinct. For bucket-wheel excavators, keep slew and boom lift independent of the cutting drive. For tractors with towed implements, resolve the HUD and input from the selected implement. Follow the [construction equipment configuration reference](docs/vehicle-config/tanks.md#construction-equipment).

## Crewed aircraft interiors

- Give every crewed aircraft a modeled and textured cockpit, including its floor, walls, and visible framing. Model pilot and copilot seats as applicable, visible instrument panels and flight controls, and relevant center and side consoles. Align the interior with the canopy and windows so the cockpit is visible through the glazing.
- Align player seats and cameras with the interior. Check the configured camera path and surface clearances in the model. Apply [asset-only validation](#asset-only-validation) to occupied views and in-game camera motion.
- Model accessible or visible passenger and cargo areas to match the represented configuration. Include applicable passenger seating, cargo space, floors, walls, ceilings, bulkheads, doors, and loading ramps. Preserve existing door and ramp animations and verify the fit in both open and closed positions.
- Match the interior detail of comparable established aircraft. Reuse compatible geometry across variants. Use geometry for major structures and textures for small instruments and surface details. Limit geometry for components that players cannot see. These crewed interior requirements apply only to crewed aircraft.
