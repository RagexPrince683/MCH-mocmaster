2026-11-27 22:45 — Caterpillar AP1000F wheeled asphalt paver

Added the all-wheel-drive AP1000F with an adjustable SE60 V screed, independently folding hopper wings, and 27 cargo slots for paving supplies. Lower the screed in equipment mode and drive forward to lay compatible full rock blocks, preserving their block variants.

2026-11-27 22:45 — Sandvik DT1132i tunneling drill

Added the rear-steered DT1132i with three independently aimable drill booms, deployable stabilizers, and 54 cargo slots. Aim each head and advance the feed to excavate suitable rock and collect its drops. The equipment HUD shows drilling progress and cargo status. Construction definitions can now use larger joint hierarchies, linear joints, and multiple mounted tools.

2026-11-27 23:20 — John Deere 8RX 410 with DR18 planter

Added a craftable four-track tractor with a 54-slot cargo chest and an 18-row planter. Use the equipment controls to lift the planter and fold either wing for transport. Hold Plow and Plant with the planter deployed to till, hydrate, and sow compatible cargo seeds across the swath. The HUD shows the selected seed and remaining supply.

2026-11-27 23:38 — John Deere S100 lawn tractor

Added a craftable John Deere S100 with a 42-inch cutting deck. Hold Mow Grass while driving or parked to cut grass, ferns, and flowers while preserving the lawn beneath. The blades run on vehicle fuel and send normal plant drops out the side chute.

2026-11-28 17:03 — German battleship Bismarck

Added a craftable battleship with a walkable deck and separate crew stations for four main turrets, six secondary turrets, and five anti-aircraft mounts. The original model includes the stepped bridge, raked funnel, cranes and boat deck. Gunfire follows the traversing barrels, and distant views use a simplified silhouette with the same texture.

2026-11-28 17:07 — Lancaster, Flying Fortress, and Provider aircraft

Added the Avro Lancaster B Mk I and Boeing B-17F and B-17G Flying Fortresses. Each has four animated propellers, retractable main landing gear, crewed defensive stations, and working bomb bay doors linked to the bombardier’s selected load. The B-17G adds a chin turret and staggered waist stations.

Added the Fairchild C-123B, C-123K, UC-123B, and UC-123K Providers with rear cargo doors, passenger seats, and cargo storage. The K variants have auxiliary jet pods and boosted flight tuning. The UC variants trade cargo space for spray booms and a modeled tank, and use the existing in-game watering, seeding, and fertilizing dispensers.

2026-11-28 22:23 — Extend the native ground vehicle crew API

Call external ground crew controllers before native vehicle controls update. Expose native movement checks, steering and terrain clearance, and resolve weapon operation by indexed station. Support artillery elevation using the existing projectile predictor and AA/AT acquisition using server-validated seeker locks. NPC commands expire when the operating station loses its occupant or stops receiving orders.

2026-11-28 22:34 — Rework newly added vehicle models

Rebuilt the ground roster around matching MCHeli chassis where available. The CV90, T-72, BRDM-2, LAV, T-55, and T-62 derivatives reuse established running gear or hull geometry, with separate turrets and exterior fittings for each variant. The Type 63 combines a modified amphibious hull with the Chinese cast turret. Updated the affected animation pivots, sight lines, rolling gear, track paths, and collision dimensions to match the revised models.

Refined exterior geometry on the Little Birds, Apaches, Twin Huey, Choctaw, Eagle II, Hornets, Growler, and construction equipment. Added aircraft skin panels and cowl details to the Lancaster, Flying Fortresses, and Providers, and mapped Bismarck's planking and hull plating across its full and distant models. Updated the inventory icons and applicable distant construction models. Vehicle IDs, recipes, and equipment behavior are retained. The RQ-180 remains the existing visual approximation.

2026-11-29 01:57 — Report ground crew lock failures and preserve passenger recovery

Report rejected seeker locks separately from locks in progress so crews can switch to another compatible weapon. Notify the ground crew controller while independently saved passengers remain aboard after operators are lost.

Run native ground steering and suspension updates on the server for NPC drivers. They can turn along routed waypoints without a player client supplying the vehicle's heading.

Use configured hull protection and weapon damage when selecting ground crew targets. Crews pass over armored targets their available weapons are unlikely to damage and prefer rapid direct-fire guns against exposed infantry and soft vehicles.

2026-11-29 02:52 — Report attacks to ground crew integrations

Expose ground vehicle combat contacts and hull condition to registered server-side crew integrations. The integration can decide whether to seek cover or withdraw using native movement.

2026-11-29 03:25 — Share starting supplies with external ground crew deployments

Expose the native ground vehicle deployment supply routine for crew integrations staffing an already placed vehicle. It fills empty combat weapons and brings low fuel up to the standard deployment amount.

Expose the number of operating stations on each ground vehicle before placement. Ground deployment rejects unloaded footprints and parking surfaces with fire.

When an external driver requests a stop, apply the car drivetrain's service brake along with the parking brake.

2026-11-29 04:35 — Synchronize external ground crew weapon aim

Use native traverse rates, mount limits, and hull inclination for external ground operators. Synchronize each occupied station’s aim for connected clients and let crews scan without firing. Separate optical contact recognition from native shot obstruction, and sample wheel support and hull clearance for integration routes.

2026-12-02 02:25 — Restore the T-34 and reconstruct the ground roster

Restored the original T-34-85 model, body texture, and inventory icon. Reused its detailed hull and suspension for the 1940, 1941, and 1943 variants, with distinct turrets, fittings, and road-wheel details. Matched seat positions, animated pivots, track paths, and collision bounds to the restored geometry.

Ferdinand and Elefant now share a single chassis, casemate, and suspension asset with separate fittings and cupola geometry. Reworked the CV90 turrets and camouflage, including the Mjölner’s paired tubes and cradle. Updated the IS-3, T-10, Comet, Sheridan, PT-76, ZSU-57-2, StuG III, StuG IV, Sturmtiger, Cheonma-2, Pokpung-ho, and Songun-915. Also corrected front fender UVs on the T-55AD and Type 69-II and refined the Type 63 and LAV-AD exterior details. Aligned the tracks with level ground, including on the older Chonma-ho, T-72 Ural, T-72B, and T-72B3M. Existing vehicle IDs and recipes are retained.

2026-12-02 02:25 — Add visible bomber and Provider interiors

Updated the Lancaster B Mk I, B-17F and B-17G, and four C-123 and UC-123 variants with textured instruments, controls, consoles, interior panels, and transparent glazing. Opened the fuselage beneath the cockpit glazing, matched pilot cameras to the interiors, and preserved the separate moving bomb bay doors and Provider loading ramps. The B-17s and Providers share interior meshes within their respective families.

The C-47 and AC-47 use a shared instrument panel and flight control model fitted to their existing cockpits. Their crew stations and cabin layouts are retained.

2026-12-02 02:10 — Expose native ground driving maneuvers and station observations

Let crew integrations request a heading, forward or reverse travel, a stationary turn, or braking through the native controls. Expose chassis turning and reversing capabilities, terrain-only route sampling, and per-seat optical and weapon queries. Ground crew guns lead moving contacts using native projectile speed. Direct and indirect fire checks use the native projectile breakable-block rules, while guided weapons use native seeker locks.

2026-12-02 03:18 — Let external ground crews track without firing

Track a stored world position through the native station traverse and elevation limits. Idle stations scan their available arc at a pace based on the mount's traverse speed. Allow higher cruising requests within the native ground vehicle speed profile.


2026-12-02 10:32 — Expose native position orders for indirect-fire crews

Let crew integrations query compatible indirect-fire stations and their native ammunition, and aim and fire at a position with the normal ballistic, traverse, reload, and trigger code. Validate the native mount and its open-air footprint for template artillery placements.

2026-12-02 11:38 — Move bindings to Minecraft Controls and reorganize settings

Register vehicle, aircraft, weapon, camera, equipment, and multiplayer controls in Minecraft's
Controls menu. Import existing custom and unbound keys once, preserve live HUD key hints, and keep
shared defaults active in their vehicle contexts.

Group preferences into six settings categories with scrolling, tooltips, staged resets, and clear
Apply, Done, and Cancel actions. Give the HUD layout editor a responsive toolbar and its own preview,
save, and reset controls. Show synchronized world rules as read-only and keep the client marker
preference separate from server permission.

2026-12-02 19:03 — Reconstruct seven tank models and align their running gear

Adapt the T-55 chassis and four-wheel suspension for the open-topped ZSU-57-2,
and recover the Comet's stepped hull and cast turret from the established cruiser assets.
Give the Songun-915, Cheonma-2, IS-3, early T-10, and M551 Sheridan distinct hulls,
turrets, running gear, and exterior fittings. Update their textures, inventory art,
track paths, crew positions, animated pivots, and collision volumes. The existing
vehicle IDs and recipes continue to load these vehicles in saved worlds.

2026-12-02 19:51 — Add the vehicle development toolkit

Add an isolated Python tool for incremental vehicle asset search, targeted text MQO
edits, reusable mesh construction, reference checks, and dry-run variant export.
Add optional Blender previews, matched comparisons, and transparent inventory icons.
Document the required vehicle workflow and distinguish asset work, development tooling,
and explicitly authorized runtime changes in AGENTS.md.

2026-12-03 00:32 — Let ground crews fire on exposed vehicle hulls

Check the armor along the direct-fire aim line when the vehicle-wide estimate rejects a shot.
Crews can use their existing weapons against exposed hull faces while retaining the native firing checks.

2026-12-03 02:53 — Rework the M551 Sheridan turret and gun-launcher

Give the Sheridan a lower, faceted turret with a tapered bustle, a reshaped mantlet, and a short,
stepped M81 barrel without the enlarged muzzle or painted band. Refit the cupola, machine-gun
shield, antennas, and rear rack, and refresh the inventory icon from the revised model. The model
uses the existing turret traverse, gun elevation, recoil, and vehicle texture.

2026-12-03 03:46 — Fix live vehicle settings reloads

Validate replacement definitions before publication and rebuild weapon stations, selections,
and affected animation state on each side's game thread. Keep vehicles, occupants, cargo,
and compatible weapon state in place. Reject live seat, rack, and cargo layout changes.
Render turret parts safely when they have no matching weapon station.

2026-12-03 04:11 — Standardize armor and weapon mounts on recently added ground vehicles

Base health on peak armor protection and fit separate hit zones to hulls, turrets, and casemates.
Coaxial machine guns no longer drive cannon recoil, and the IS-3 cupola uses its matching DShK.
Correct ammunition stowage on several mounts and use pounds for the World War I vehicle weights.

2026-12-03 04:30 — Rebalance World War I armored vehicle durability

Restore class-based health for five WWI armored cars and four tanks. Armored cars
use the light armor damage multiplier, with lower health and weaker protection
for the open-topped Minerva. Use the BT light tanks as the Renault FT health
reference and give the A7V, Mark V, and Saint-Chamond larger hull health pools.
Retune frontal, side, rear, and raised hit zones while preserving the separate
track hitboxes.

2026-12-03 13:26 — Correct vehicle weapon names and ammunition loads

Show full machine gun cartridge names and remove erroneous explosions from ordinary rounds.
Correct ready belts and reserve stowage on the Sheridan, Soviet heavy tanks, and other vehicles.
Update cannon ammunition mixes for recently added armor, with variant-specific loads and
additional historical ammunition choices for the Comet, IS-3, PT-76B, and several early tanks.

2026-12-03 14:10 — Fit regional armor hitboxes to recently updated vehicles

Refit armored hulls, casemates, and turrets on 48 vehicles, including the early T-10
and open fighting compartments. Calculate ordinary regional damage factors from nominal
armor thickness, record sources and estimates in the definitions, and restore class-based
durability on lightly protected vehicles. Keep separate track damage volumes and existing
vehicle IDs. Document armor, durability, and placement standards alongside the current
fuel and crawler track settings.

2026-12-03 15:03 — Consolidate rotating turret armor hitboxes

Fit one compact, pivot-centered hitbox to each rotating turret affected by the
armor audit. Set its damage factor from the thickest documented physical turret
armor where available, with labeled estimates for undocumented variants. Retain
the audit's directional turret boxes as comments for future rotation support.

2026-12-03 02:59 — Use native ground-weapon reach and projectile trajectories

Ground crews accept native vehicle hulls, account for projectile drop and target movement, and use the live turret heading and station permissions. Explicit weapon ranges take precedence over configurable defaults for older content definitions. Native ammunition, flight, collision, and armor determine combat results.

2026-12-03 16:09 — Rebuild the Chonma-215, Songun-915, and Cheonma-2 models

Adapt T-62 and T-72 geometry for the six-wheel Chonma-215 and Songun-915.
Rebuild the seven-wheel Cheonma-2 hull using Abrams and K2 components and fit
rear slat armor to the October 2020 parade configuration. Refine the three
turrets, running gear, texture atlases, and inventory icons. Align the affected
hatch pivots and hull hitboxes with the rebuilt models while retaining existing
vehicle IDs, crawler animations, and armor damage factors.

2026-12-03 21:59 — Fit complete running gear and reshape the Cheonma-2 turret

Fit T-72 Ural running gear to the Chonma-215 and Songun-915 and M1 Abrams running
gear to the Cheonma-2. Reuse their link meshes and texture mapping, and fit the
track paths and roller pivots to the target hulls. Reshape the Cheonma-2
turret shell and armor panels around the October 2020 parade silhouette. Document
assembly and animation inheritance for derivative vehicles and the static
validation workflow for asset-only tasks.

2026-12-03 22:32 — Fit the lower hulls and match the finishes on three tanks

Refit the Pokpung-ho, Songun-915, and Cheonma-2 lower hulls to their existing
running gear and connect the wheels with donor-derived mounts. Keep the crawler
dimensions, track paths, and roller pivots intact. Correct the turret paint UVs,
match the reused panels to each vehicle's paint scheme, and carry donor surface
detail and weathering into the affected atlas regions.

2026-12-03 22:53 — Clear the crawler belts on three tracked vehicles

Move the Pokpung-ho, Songun-915, and Cheonma-2 side skirts outside their full
rendered track width. Extend their fender edges, lift the Songun-915 hull lip,
and refit the Cheonma-2 rear slat mounts. Preserve the existing belt paths,
running gear, and texture mapping. Require swept track clearance in the vehicle
modeling standards.

2026-12-03 23:14 — Repair the Songun-915 hull and crawler alignment

Remove the embedded donor fenders and duplicate hull surfaces. Refit the Songun fenders,
skirts, apron, and deck fittings around the Chonma-215 running gear and crawler paths.
Keep six road wheels per side, preserve the turret, and map the repaired hull and running
gear to the existing Songun texture atlas.

2026-12-04 00:36 ? Check occupied clearance and expose partial direct-fire solutions

Check native hull and seat space when placing ground vehicles and sampling routes. Reject damaging ground and low overhead obstacles. Ground crews try usable exposed portions of a target and verify the projectile path at the mount's current aim. Weapon selection keeps native weapon properties, traverse, load and reload limits.

2026-12-04 02:08 — Add five armored vehicles

Add the M24 Chaffee, SU-85, M3 Lee, Emerson-equipped LAV-AT, and K9 Thunder with vehicle models, textures, item icons, translated names, and Drafting Table recipes. Refit existing running gear and chassis where compatible. Give the Lee independent turret and hull gun stations, the LAV-AT a twin launcher, and the K9 separate conventional and extended-range ammunition stocks.

2026-12-04 02:07 — Add four civilian road vehicles

Add the 2021 Ford F-150 XLT SuperCrew, 2018 Jeep Grand Cherokee Trackhawk,
2008 Dodge Ram 1500 SLT Quad Cab, and 2024 Tesla Cybertruck AWD. Each has
a variant-specific low-poly cabin and body, animated doors and wheels, paint
options, an item icon, and a vehicle recipe. The pickups use the existing cargo
inventory and a hinged tailgate. The Trackhawk has a hinged liftgate.

Use the existing civilian grip, suspension, steering, and drivetrain settings.
The F-150 uses eight of its ten published ratios within the configuration
limit. The Cybertruck uses a single-speed AWD setup, visual rear countersteer,
and the existing unlimited-fuel option to represent electric power.

2026-12-04 02:06 — Add missile carriers, MaxxPro, and FMTV trucks and simplify HIMARS meshes

Add the M386 Honest John, M752 Lance, Dongfeng DF-17, and 9P78-1 Iskander-M
using existing launcher elevation, weapon bays, and craftable reload packs.
Add the M1224 MaxxPro with animated crew doors, rear ramp, suspension, and
roof M2HB. Add the M1083A1P2 cargo truck, M1079A1P2 utility van, and
M1089A1P2 wrecker with onboard storage and native chain towing on the wrecker.

Simplify small fittings on both M142 HIMARS variants and remove coincident
same-facing polygons while retaining the original texture atlases, animated
part names, and wheel geometry. The rocket-pod mesh goes from 7,830 vertices
and 12,852 faces to 5,999 vertices and 10,086 faces. The ATACMS mesh goes
from 8,145 vertices and 13,128 faces to 6,140 vertices and 10,114 faces.

2026-12-04 02:02 — Add the Ticonderoga, Gerald R. Ford, and Kiev

Add three craftable ships with textured hulls and decks, animated gun and missile mounts,
and dedicated distance models. Ford supports fixed-wing and rotorcraft racks, while Kiev
supports Yak-38s and helicopters. Both carriers use existing ship collision and assisted
rack launches. Aircraft elevators and Ford's recovery gear are represented on the models.



2026-12-04 04:07 — Use native weapon and ammunition choices for ground crews

Use seat and gun positions and hull hit zones to recognize exposed vehicles. Let crews select native weapons and firing modes, including supported wire-guided missiles, while honoring seat access, ammunition, shared gun groups and active reloads. Expose a vehicle capability estimate for GVCO crew pricing. Restore each turret pivot axis when translating rotating seats back to their world positions so occupied vehicles can clear level ground.

2026-12-04 14:26 — Share light-cover rules between visibility and projectile flight

Apply the same native flight trace to simulated fire eligibility and live projectiles, with configurable pass-through for glass and foliage. Retain configured block destruction and expose mounted weapon reload supplies for compatible loot tables.

2026-12-04 12:55 — Add the Crusader, Delta Dart, Nighthawk, and Me 262

Add Vought F8U-1, Convair F-106A Six Shooter, Douglas P-70, and Messerschmitt Me 262 A-1a and A-2a aircraft with textured crew stations, retractable landing gear, Drafting Table recipes, icons, and reload items.

Use the existing Extra key to raise the Crusader wing through the combat-flap system. Open the F-106 bay when either Super Falcon is selected. Share the Me 262 airframe and cockpit across the fighter and the fighter-bomber while fitting the A-2a with two SC 250s and the two lower MK 108 cannon.

2026-12-04 12:55 — Add the Boeing VC-25A and C-17 Globemaster III

Add the VC-25A in the SAM 28000 presidential livery and the C-17 in Joint Base Charleston
markings. Both aircraft have crew stations, passenger seating, cargo inventories, and
animated doors, landing gear, control surfaces, and engine fans. The C-17 uses the existing
hatch controls for its rear ramp and vehicle racks for loading and unloading compatible
cargo. Both aircraft are craftable at the Drafting Table.

2026-12-04 12:49 — Add the BelAZ 75710 and Bagger 288

Add the BelAZ mining dump truck and Bagger bucket-wheel excavator with textured MQO models, distance models, Drafting Table recipes, item icons, and English and Japanese names.

The BelAZ uses the existing AWD drivetrain, suspension, visual axle countersteer, and automatic dump-bed unloading. The Bagger uses a 1:8 model with twelve crawler belts, independent slew and boom controls, a rotating cutting edge that collects eligible terrain into cargo, and separately controlled conveyor drums. Each vehicle has 54 cargo slots.

2026-12-04 17:38 — Industrial joystick controls for construction equipment

Add simultaneous hydraulic controls for excavators, loaders, dozers, articulated haulers, and mining equipment. Switch excavators between ISO and SAE, and use remappable keyboard sticks, optional mouse input with a camera mode, or JInput axes with individual calibration. Vehicle definitions can assign joystick functions by joint name. Joint rates, limits, drilling interlocks, and work remain server-authoritative.

2026-12-04 17:40 — Add the Sd.Kfz. 302 and 303a Goliath tracked mines

Add the electric Sd.Kfz. 302 and gasoline Sd.Kfz. 303a with a shared chassis,
variant-specific hulls and running gear, animated crawler tracks, textures,
inventory icons, and Drafting Table recipes. Both use the existing small UAV
controls and self-destruct weapon. The electric variant uses the fuel-free
setting and the gasoline variant consumes standard vehicle fuel.

2026-12-04 17:41 — Align stationary vehicle running gear with the ground

Correct vehicle-specific stance errors in wheeled and tracked vehicles, construction equipment, helicopters, and fixed-wing aircraft. Move the affected assemblies, animation pivots, seats, cameras, and hit zones together. Keep crawler links in their local frame and align their belt paths with the chassis. Account for the different heights of track shoes at different stopped positions and for the existing spring equilibrium on civilian vehicles. Carry the corrected stance into their distance models where supplied.

Match the parked attitude to the deployed wheels on the Mirage IV, Su-24, Tu-22M3, and Victor B.2. Restore the QF-80's retractable tricycle gear using the compatible F-80 parts. Carry the model datum change into the water sample offset on the affected amphibious vehicles.

2024-12-04 17:42 — Repair drill and excavator terrain contact

Let drilling start when the bit is already touching or inside an eligible block, including ordinary wood blocks in buildings. Give every modeled Bagger 288 bucket lip a cutting edge. Share server-side permissions, Forge break and harvest events, cargo capacity checks, and hull protection across drills, buckets, and clearing blades. Route construction vehicle terrain work through attachments and preserve blocks whose drops cannot fit in cargo.

2026-12-04 17:43 — Add the Lockheed Martin SR-72 concept aircraft

Add the unarmed SR-72 reconnaissance UAV based on the 2013 Lockheed Martin illustrations. It has a textured low-poly airframe, retractable tricycle gear, animated elevons and rudder, a Drafting Table recipe, an item icon, and English and Japanese names.

The SR-72 uses the existing UAV Station and Portable UAV Controller, with night vision, surface radar, and terrain marking. Its configured level-flight limit is 5.2 on the existing aircraft speed scale. The definition records Mach 6 separately as the public design target.

2026-12-04 22:36 — Add handheld and onboard remote vehicle control

Craft a Drone Conversion Module to enable remote operation on a vehicle in place and a Handheld RC Controller to pair with it. Links use vehicle ownership and normal tracking, reserve unoccupied control stations, and reuse each vehicle's camera and input handling. The AH-64E gunner can operate a friendly UAV from the onboard console while the pilot flies the helicopter. Dedicated UAV stations retain their deployment and recovery workflow.

2026-12-05 16:45 — Add semitrucks and heavy equipment trailers

Add the Freightliner Cascadia, Kenworth T880, Talbert 55SA, Oshkosh M1070, and M1000 with textured models, moving parts, icons, and Drafting Table recipes. The new fifth-wheel couplings let compatible semitrailers articulate independently. Existing vehicle racks secure the original cargo entity, with trailer-specific footprint and weight checks and saved coupling and cargo links.

2026-12-05 16:44 — Add the Willys MB and South Korean K1 family

Add the open-top Willys MB with a nine-slot grille, animated wheels and steering, a rear spare, and separate windshield frame and glass sections on the existing fold control.

Add the K1 Type 88, K1E1, K1A1, and K1A2 on a shared six-wheel K1 hull. The 105 mm and 120 mm branches have distinct turret and gun geometry, mounted weapons, and ammunition allocations. The K1E1 and K1A2 add their respective modernization fittings. Each vehicle has a Drafting Table recipe, atlas, inventory icon, and localized names.

2026-12-05 16:41 — Deploy a visible MICLIC line charge

Give the M1150 a dedicated line-charge weapon that deploys from the modeled launcher tubes, settles along the terrain, and detonates in one synchronized pass before reload. Enable explicit removal of vanilla pressure plates and optional HBM landmines within the configured clearing strip. Weapon definitions can register additional compatible mine blocks and tune ordinary blast damage independently.

2026-12-05 04:47 — Repair vehicle face winding and moving glass

Fit the Elefant's round commander's cupola into the shared casemate roof and expose its opening when the hatch is raised. Correct inward-facing wheelhouse ends, cab panels, and other model surfaces, including affected aircraft control surfaces and distance models.

Give affected door, liftgate, and canopy glazing separate model groups that follow the original hinges or slides. Restore window transparency across the Starion's four paint schemes and the F-14's alternate liveries. Reduce opacity in the affected military cab glass and remove duplicate panes where they cover the same surface.

2026-12-05 16:40 — Clear ground-vehicle cameras and restore Bagger 288 scale

Clear obstructed ground-vehicle sight anchors and increase chase distances where the viewpoint can enter vehicle geometry. Add exterior camera positions to the M3 Lee and SU-85 while retaining their driver and gunner modes.

Restore the Bagger 288 and its distance model to 1:1, with matching crawler paths, crew and camera positions, and fixed-chassis collision geometry. The construction attachments stay at rest because their full-scale coordinates exceed the existing joint and tool limits.

2026-12-05 16:39 — Expand the agricultural equipment roster

Add the John Deere R4045, 2680H, 560M, W260 and 1590, the GRIMME REXOR 6300 and VARITRON 470, and the JCB Fastrac 8330 iCON with Drafting Table recipes, textured models, animated parts, item icons and cargo storage.

Reuse the shared agricultural tools and chain attachment for cultivation, seeding, spraying, forage collection and baling, and root-crop harvesting. The Fastrac driver can control the attached disk, drill or baler. The GRIMME harvesters collect crops without reseeding, with carrots available on the REXOR as a vanilla root-crop substitute.

2026-12-05 04:39 — Complete the K9 loadout and standardize ammunition names

Add proximity-fuzed HE, DPICM and smoke to the K9 Thunder through the existing ammunition selection. Allocate 48 cannon rounds across five loads, reuse the 155 mm projectile asset, and tune the gun and pintle reloads against comparable artillery. Keep the original weapon slot order for saved ammunition.

Give the Songun-915 and Cheonma-2 named 2A46-family gameplay equivalents and document the Chonma and Pokpung-ho equivalents. Correct T-72 and Type 69-II feed and reload settings and apply designation-first ammunition names across the affected vehicle families. Keep weapon IDs stable.

2026-12-05 17:13 — Repair construction and agricultural controls after merge

Apply simultaneous joint input to agricultural equipment and cycle manual joints on the selected implement. Validate both keyboard and multi-joint control packets against the server's operator and tow state so tractor drivers can adjust attached implements.

2026-12-05 17:29 — Fix ground vehicle placement and inventory tooltips

Give the trailer hitch its own entity metadata slot so it can coexist with seed supply. The collision interrupted ground vehicle construction during placement and caused NEI to replace vehicle tooltips with its unnamed fallback.

Repair vehicle name definitions and English localization keys across vehicle categories, preserving registered item identifiers.

2026-12-05 21:33 — Fix civilian tire contact and terrain traversal

Use model-scale tire positions and tread shapes for the audited wheeled vehicles. Check the
same tire contact for spring load and traction, include the bump stops in the chassis sweep,
and settle raised moves on reachable tire support. Fit chassis attitude to independent wheel
heights and preview reachable treads at the leading axle in either travel direction.

Fit central chassis clearance on the affected pickups, Trackhawk and Willys. Give the Ford
F-150, Ram 1500, Cybertruck, Hilux and Willys a single-block step allowance with clearance
and traction checks. Shorten road-car travel by class and align the MaxxPro contact with its
modeled tires. Legacy box anchors and crawler suspension remain supported.

2026-12-05 21:42 — Set a one-block step minimum for civilian wheeled vehicles

Raise step allowances below one block in the suspension audit and on the Cascadia and T880.
Keep the larger pickup settings and continue to check tire support and chassis clearance
when attempting a full-block ledge.

2026-12-05 22:00 — Fix vehicle glass occlusion and door interiors

Draw solid and cutout geometry before texture-alpha translucency on MQO and OBJ vehicles.
Sort translucent faces using their posed positions and retain depth testing with depth writes
disabled. Reuse retained model buffers for the near and distant world renderers.

Seat four civilian windshields against their pillar trim and remove the Cybertruck's extra
roof pane. Use one pane per moving window on eight truck cabs. Restore the QF-80 canopy to the
fixed body and remove duplicate Su-24 canopy faces.

2026-12-05 22:27 — Keep vehicle GUIs open for seated crew

Validate equipment and cargo access using the player's current vehicle or passenger seat.
This keeps the existing driver and passenger controls usable from distant crew stations
while retaining on-foot interaction ranges and the legacy UAV station service area.

2026-12-06 02:37 — Restore missing T-55AD model surfaces

Restore the hull side plates, turret fittings, and gun surfaces by remapping their wrapped
UVs to the original texels in the expanded camouflage atlas. Turn the inner faces of the
eight turret launcher tubes toward their openings while preserving their per-vertex UVs.

2026-12-05 22:36 — Add dual-stick construction controls and activate the Bagger 288

Display two live equipment sticks, mapped directions, current bindings and operating status
while retaining vehicle gauges and driving controls. Give pavers and agricultural equipment
dedicated banks and document the excavator, loader, dozer, drill, backhoe and crane layouts.

Load the Bagger's full-scale pivots and cutting edges. Slew and luff on separate sticks and
start the bucket wheel and conveyor drums with the contextual work key. Excavate into cargo
through the existing server-side cutting system.

2026-12-06 21:00 — Restore independent M1150 machine gun control

Attach the roof machine gun's aiming, firing and model parts to the fixed superstructure.
The assigned gunner controls yaw and pitch within the existing limits. Keep both passenger
viewpoints fixed to the hull so the driver's view cannot swing their positions.

2026-12-06 21:03 — Restore construction equipment mode with shared bindings

Give the equipment toggle priority over equipment-only bindings on the same key and route
the default weapon-mode key to the toggle when it is bound to X. Use the same availability
checks for keyboard input and the HUD. Show controls for chain-towed implements from the
towing operator's seat with implement control selected.

2026-12-06 21:21 — Resolve construction key conflicts in the active vehicle context

Keep saved bindings such as X usable alongside unrelated registered actions. Give the
equipment toggle and the selected machine's controls priority over other MCHeli shortcuts,
reserve active driving, braking, dismount and inventory input, and name the winning action
when it blocks an equipment binding.

2026-12-06 22:09 — Fix semitrailer cargo staging and terrain traversal

Use ground-level rack entries, a wider staging area, and specific cargo rejection messages. Center the original cargo entity on the deck, allow crawler shoe overhang within the supported load width, and find a supported exit near the ramp. Sample both sides of every trailer axle, keep the kingpin aligned during pitch and roll changes, and check the frame and cargo through ledge maneuvers. Set the minimum tractor step height to one block.

2026-12-06 22:53 — Extend and strengthen M1150 MICLIC deployment

Double deployment range, keep the visible cable attached to the firing tube, and cancel short deployments or blasts too close to the launcher. Detonate the armed line in one tick with stronger block and entity damage, overlapping fireballs, and dense smoke. Preserve terrain permissions and dedicated pressure-plate and optional HBM mine clearing.

2026-12-06 23:03 — Support operator skill and attribute explosive damage

Allow external ground crew controllers to provide direct-fire aim error within the native mount limits. Credit vehicle explosions to the firing operator and retain the source projectile on the damage event.

2026-12-07 02:46 — Fix civilian suspension and diagonal terrain travel

Enforce a one-block minimum step for powered civilian ground vehicles and preserve higher configured values. Sweep diagonal approaches directly, allow the chassis to carry load during a ledge transition, and use nearby terrain to guide pitch and roll while individual tires recover contact. Limit chassis-supported recovery to a slow collision-checked crawl. Apply drivetrain rev limiting per axle so a spinning airborne axle cannot cut drive to the axle on the ground.

2026-12-07 01:30 — Add optional ground crew weapon and supply policies

External crew integrations can restrict nuclear-classified weapons by operator, replenish depleted reserves before native reloads, and supply impact points using each indirect weapon's in-game coverage. GVCO uses these hooks for its own NPCs.

2026-12-11 22:57 — Expand the Swedish and French ground vehicle rosters

Add service vehicles with variant-specific crew, armor, weapons, and models. Reuse the Landsverk, Centurion, Leopard 2, and Panhard EBR chassis across their variants. The EBRs depict the lowered center wheels, and the Strv 103C has a fixed hull mount.

2026-12-11 22:56 — Add native landmines and vehicle mine deployment

Add ten craftable landmine blocks with configurable anti-personnel and anti-vehicle gameplay. Players can place the items directly. Direct vehicle mounts and six existing dispenser payloads deploy falling mines with server-side landing, placement and ownership. MICLIC clears native mines alongside supported optional HBM blocks. The Uragan anti-personnel payload now releases 32 mines per shot to limit block and entity load.

2026-12-11 22:44 — Share tank gun firing delays across ammunition types

Group ammunition for the M24 Chaffee and other missing main guns. Separate independently fired guns and secondary mounts where definitions shared a group. Use the fired round's delay and reload to block subsequent shots from its group while keeping ammunition supplies separate.

2026-12-11 22:43 — Fix Sandvik DT1132i excavation and drill status

Allow the drill to cut suitable soil, sand, gravel, clay, and other terrain within its existing hardness limit. Keep each boom armed through temporary interruptions, including opening vehicle cargo to make room, and allow minor vertical settling while the stabilizers are deployed and the suspension is supported. Show each boom's target block, drilling progress, and specific interlock or excavation status.

2026-12-12 03:46 — Give vehicles dedicated ammunition reloads

Replace bundled raw-material replenishment with craftable ammunition for compatible guns, launchers, and specialist payloads. Keep legacy item IDs and optional payload requirements. Use the same complete item and metadata requirements in the vehicle screen, finite cargo loaders, and NEI. Preserve loaded and reserve rounds when the same weapon changes its supply cost. Fix repeated Drafting Table ingredients so a recipe reserves the full cost before consuming it.

2026-12-12 03:52 — Complete track damage and wrench repairs

Track-equipped ground vehicles carry separate left and right track health. Projectile and blast regions route damage through the normal restrictions. Losing a track stops powered travel, and suitable drivetrains can pivot slowly with one surviving track. The wrench popup and tank HUD show track health. Saves and entity tracking preserve both sides, with migration from the original shared damage value. Fit track damage volumes to bundled running gear and give tracked vehicles per-side durability values based on comparable belts.

2026-12-12 17:46 — Consolidate vehicle component damage and repair

Add opt-in component health pools with hull, turret and construction-joint hitboxes. Route direct damage using the selected impact, show component health with the wrench, and sync and save health by component ID. Opted-in track hitboxes use independent left and right components for damage, propulsion, animation, and repairs. Migrate per-side HP and older single-pool damage saves.

2026-12-12 23:14 — Attach armor and component hitboxes to rotating turrets

Add damage volumes that follow the shared main turret pivot or the independently aimed weapon roots. Trace projectiles through each assembly's current server pose and refresh transformed geometry when its aim or hull pose changes. Migrate bundled turret armor to model-fitted regions while preserving the legacy hull box format, fixed armor, and track damage volumes.

2026-12-12 23:40 — Add independent optic damage and repair

Bind shared component health to individual crew views, camera selections, and weapon stations. Damage reduces zoom, and destroying an optic blocks its first-person view and equipped vision modes. Other camera selections and third-person access remain available. Add wrench-repairable optics and occupant warnings to the M1A2 SEPv3 and LAV-25.

2026-12-13 00:07 — Add independent cannon breech damage

Bind vehicle cannon mounts to shared damage components so ammunition selections use the same health and independent guns can keep firing. Damaged breeches take longer to cycle and destroyed breeches stop firing before spending a round. Wrench repairs restore operation and the selected weapon's HUD shows the affected breeches. Fit component zones to 49 bundled definitions, including tanks, fighting vehicles, air-defense guns, aircraft, and naval mounts.

2026-12-13 04:25 — Fix and organize the Drafting Table

Register ammunition by definition ownership so grenade-named rounds resolve to valid outputs. Validate recipe outputs and ingredients before publication and log malformed definitions by source. Browse existing vehicle tabs by era and items by category, with scoped search and scalable controls. Optional NEI recipe and usage lookups share the Drafting Table recipe registry, including recipes restricted to that station.

2026-12-13 04:45 — Restore ground vehicle steering, primary crew controls, and Drafting Table discovery

Restore neutral steering for the Strv 121, Strv 122, Strv 103C, Swedish Centurions, and BTR-90. Give the Panhard AML and EBR, selected agricultural vehicles, and tracked designs with rolling steering a positive threshold matched to their drivetrains.

Give the primary operator the turret view and main weapons on the affected Swedish and Panhard vehicles. Preserve crew positions, the hull view, independent secondary mounts, and gun travel limits. The A7V, Garford-Putilov, Mark V, Renault FT, and Saint-Chamond let the primary operator use an unoccupied main gun station.

Expose Drafting Table recipes through NEI output searches, ingredient uses, and the table block's own usage lookup. The table reads from the existing recipe registry. The Vehicle Ammunition setting controls the reload category, and station-only recipes remain restricted to their station.

2026-12-13 05:26 — Distinguish ground vehicle steering mechanisms

Add wheel, frame-hinge, skid, clutch-brake and neutral steering to ground vehicle definitions. A/D can drive a one-track pivot or a center turn from rest on supported drivetrains. Resolve differential travel and yaw on the server through the existing terrain and step solvers, and animate each belt and its rollers from accepted motion. Align player, remote and AI input with the same steering capabilities. Keep legacy defaults for older content packs and restore stationary pivots where the steering audit had incorrectly required rolling.

2026-12-13 05:22 — Add ground engine and radiator damage

Add independent, wrench-repairable engine and radiator health with load-based temperatures, reduced engine output, and sustained overheating damage. Display component health and overheat warnings on the driver HUD. Configure the Skyline R32 variants, T-34 family, M24 Chaffee, and John Deere S100 with model-fitted zones and their respective cooling layouts. Legacy ground propulsion still uses the hull shutdown threshold when no propulsion engine is configured.

Use the same available engine power for thrust and powered differential steering. Eligible turns heat the engine through the server's movement tick, and vehicle definitions retain their own steering and stationary-turn limits.

2026-12-13 23:18 — Add ammunition rack damage and turret ejection

Give the T-72A, T-72B3, M1A2 SEPv3 and M1A2 TUSK II independent ammunition racks using their existing weapon inventories and capacities. Destroyed racks lose their stored rounds and cannot accept resupply until repaired. An occupied rack can destroy the vehicle with one full-size blast using its existing crash setting. Compatible tanks can eject the turret on detonation. The T-72B3 includes a separate turret model section for this effect.

2026-12-14 03:43 — Add protected ammunition compartments and blowout panels

Protected racks vent through separate model groups and apply configurable hull and component damage. Venting consumes the compartment's ammunition and disables its racks. Saves preserve the fire and opened panels. Wrench repairs reopen storage after the fire, and replacement rounds come from normal resupply. Enable the modeled turret bustle panels on the M1A2 SEPv3 and M1A2 TUSK II while retaining the ordinary hull rack behavior.

2026-12-17 07:18 — Restore responsive ground vehicle steering

Predict differential hull turns for the local driver through the existing collision checks. Reconcile heading against server look updates independently of position interpolation and keep the existing tracker cadence. Interpolate the camera, hull, tracks and rollers over the same tick interval, and reuse terrain checks when a blocked turn retries at the same height.

2026-12-17 07:19 — Fix projectile passage through damageable tracks

Resolve projectile contacts in travel order. Piercing rounds can damage each track they cross and then reach the hull or turret through its normal armor calculations. Destroyed tracks stop taking projectile hits until repaired. `TrackArmorThickness` sets one HP per millimeter for each side of a generated track pair. Older packs retain their `TrackMaxHP` or default capacity. The tank and wrench HUDs show both track health totals, and wrench repairs apply to the targeted part. Existing pooled track health carries forward to both sides, and save loading caps remaining HP at each side’s configured maximum.

2026-12-17 21:28 — Distinguish kinetic and chemical-energy projectile damage

Add explicit damage categories to bundled ammunition so direct-hit systems can distinguish kinetic and chemical-energy rounds.

2026-12-17 21:47 — Add replaceable explosive reactive armor

Resolve ERA contacts ahead of the underlying armor and consume each activated bank independently. Persist readiness in component health, hide spent model groups, and replace banks through the wrench with optional materials. Enable the modeled T-72B3 turret and M1A2 TUSK II outer skirt banks.

2026-12-18 00:04 — Make ammunition rack detonations deterministic

Penetrating hits immediately detonate occupied racks. Resolve reachable rack contacts before ordinary hull destruction from the same projectile. Unprotected racks use the full crash blast and eject compatible turrets. Protected compartments vent locally, lose their stored rounds and apply residual damage. Existing packs can keep the ignored ammunition rack probability field. Expand documented rack, blowout panel and detachable turret coverage, and show server component damage and projectile outcomes in TestMode.

2026-12-18 00:20 — Fix vehicle deployment metadata collisions

Move TestMode ammunition rack and projectile impact diagnostics to free vehicle metadata slots. Seed and paving supply keep their existing slots and saved inventory behavior. Use the same mod build on the client and server for the revised metadata layout.

2026-12-18 05:56 — Add a gunner sight and resolve penetrating component hits in order

Toggle the gunner sight with semicolon and use the normal zoom control. The sight shares the selected weapon's launch pose and hides its obstruction locally. TestMode records recent server projectile paths, first contacts, armor and module damage, and termination reasons.

Continue penetrating projectiles into intersected tracks, breeches, ammunition racks and other live modules. Resolve catastrophic rack detonations and protected compartment venting before ordinary vehicle destruction. Apply contact-specific ERA protection and let strong, unobstructed MCHeli blasts spend exposed banks.

2026-12-18 06:26 — Restore the existing armor rules for projectile and rack damage

Use the existing armor calculation to resolve internal projectile contacts. A valid damaging hit on an occupied rack triggers its catastrophic or protected compartment event before ordinary destruction. ERA uses the existing bank settings and the projectile's damage category. Remove the separate penetration scale and its associated regional modifiers.

2026-12-18 07:14 — Resolve ERA contacts before backing armor

Spend a directly struck ERA bank before its overlapping backing armor resolves projectile damage. Keep turret ERA hitboxes aligned with the bank's traverse. TestMode identifies the vehicle for each projectile report and shows ERA health, activation, protection, and the backing armor result.

2026-12-18 20:51 — Synchronize vehicle salvage drops

Spawn recipe salvage once per wreck on the server. Clients receive those items through normal Minecraft entity tracking. Vehicle recovery items and inventory drops keep their existing rules.

2026-12-18 20:51 — Preserve Drafting Table category selection

Keep each Drafting Table tab's selected category and each category's scroll position during browsing and recipe list updates. Vehicle input changes update the recipe preview without resetting the browser filters.

2026-12-18 20:53 — Support top and bottom hull damage factors

Hull boxes can set individual roof and underside factors using the face struck by the projectile. Existing box formats still use their ordinary factor on every face. The Cromwell defines roof factors on its hull boxes.

2026-12-18 20:53 — Correct active protection interceptions

Check configured hull and turret regions when predicting incoming hits, and catch fast projectiles that reach the vehicle between scans. Respect the configured range, line of sight, ammunition and timers. Exclude own-vehicle projectiles after save reloads, disable interception on wrecks, and send one state update per successful engagement.

2026-12-19 23:05 — Recoverable burnt-out vehicle wrecks

Ordinary vehicle losses leave a persistent hull with its attached turret after the fire burns out. Use a wrench to recover crafting components and dismantle the wreck. Catastrophic destruction keeps its existing blast and turret-ejection behavior.

2026-12-20 03:53 — Correct mortar and rocket launcher range displays

Predict horizontal range from the firing barrel using its current aim, the projectile's launch and flight settings, and loaded terrain. Show the carrier's release distance for timed payloads. Use the same meter labels for mortar and launcher readouts.

2026-12-20 03:46 — Handheld UAV deployment and recovery

Deploy an inventory small UAV from the Handheld RC Controller. The server checks the launch location, consumes the selected item, and connects the controller. Recover supported landed drones with their paired controller, including the RC Goblin and CH-47 Radicon.

2026-12-20 03:48 — Floating and submerged naval mines

Place either naval mine variant in source water. Each variant has configurable arming, contact or proximity triggers for ships and boats, and underwater explosion strength. Placed mines persist across chunk reloads and are consumed when triggered.

2026-12-20 03:56 — Standardize projectile gravity and fuse timers

Use blocks per tick squared for projectile gravity and apply the same vertical acceleration in flight and in gun and rocket trajectory predictions. Preserve tuned artillery arcs at the default range setting. Delayed fuses begin on block contact, and explicit gravity values take precedence regardless of definition order.

Fill missing ballistic drop values, correct extreme underwater accelerations, and align self-destruct timers for the affected autocannon rounds. Keep the distinct flak burst settings and the existing impact and proximity activation modes.

2026-12-20 03:58 — Handheld fiber optic UAV control

Small UAV definitions can opt into a fiber link on the handheld controller. The server pays out cable as the UAV moves and disconnects it when the reel runs out or terrain cuts the link. The remote HUD shows the remaining cable. The RC Goblin uses a 96-block gameplay reel.

2026-12-20 04:25 — Vehicle workshop

Sneak and right-click a vehicle with the wrench to preview and install its supported liveries and civilian throttle profiles. The server validates edits and synchronizes installed choices with tracking players. Liveries and throttle profiles persist through saves and packing.

2026-12-20 04:39 — Civilian workshop parts and tuning

Added rim faces, surface-dependent road and all-terrain grip, suspension presets, civilian engine tunes, and optional trim removal. The Skyline GT-R R32, R33 and R34, Dodge Challenger R/T, Ford F-150 XLT and Ram 1500 expose the options fitted to their existing models. Parts persist and synchronize through the vehicle workshop.

2026-12-20 08:39 — Military workshop attachments

Added model-fitted cage, side armor and shell packages for selected military ground vehicles. The TUSK II can remove and refit its factory ARAT banks while retaining their damage and replacement rules. The workshop applies package weight, mobility and local armor or collision, and stores the fitted selection per vehicle.

2026-12-20 22:39 — WWII submarine roster

Added the Type VIIC, Type IXC, Gato, Balao, T-class Group I, S-class Series IX-bis, and I-15-class Type B1 to the Drafting Table. Each has a class-specific hull and distant model, the existing ship dive controls, crew stations, fixed torpedo banks, and a crewed deck gun with dedicated reload items.

2026-12-20 17:53 — Five historical ground vehicles

Added the unarmed Little Willie prototype, Mark IV (Male), M3 Grant I, Polish T-72M1, and ASLAV-25 Phase 3. Each has its own model, texture, English item name, and Drafting Table recipe. The Mark IV has independent sponson guns. The Grant uses the British turret and radio bustle. The T-72M1 has the export armor fit and a 22-round carousel. The turreted ASLAV seats three crew and six passengers and uses the existing amphibious controls.

2026-12-20 18:55 — Soviet assault guns, Sd.Kfz. 234/3, and M548

Added the SU-100, SU-122, ISU-152, Sd.Kfz. 234/3 and M548 cargo carrier with separate models, textures, inventory icons, and Drafting Table recipes. The four combat vehicles use their own gun mounts and ammunition stowage. The unarmed M548 uses the existing cargo inventory and amphibious controls.

2026-12-20 22:45 — Fifteen donor-based ground vehicles

Added the PT-91 Twardy, Centurion Mk 13, Sho’t Meteor, BTR-60PB, BTR-70, Patria AMV XA-360, Piranha IIIC Fuselier, T-54 (1951), Panzer IV Ausf. F1, Panzer IV Ausf. H, Jagdpanzer IV/70(V), M10 GMC, M36 GMC, Sherman M-50, and Sherman M-51.
The PT-91 uses individual ERAWA banks. The BTRs share the older small turret and have different troop exits. The M10 and M36 have open turrets, while the Israeli Shermans retain their separate gun and suspension fits. All fifteen have English item names, inventory icons, and Drafting Table recipes.

2026-12-20 23:24 — Early tracked vehicles

Added the Hornsby Chain Track Tractor, Pedrail Machine, Mother, Holt 75 Gun Tractor, Mark I (Male), Mark V** (Female), Mark VIII Liberty, Mark IX Infantry Carrier, Gun Carrier Mark I, M1918 Ford 3-Ton Tank, Skeleton Tank and Schneider CA-1.
Added independent sponson weapon stations to the armed heavy tanks, a mounted six-inch howitzer to the Gun Carrier, troop seating to the Mark IX, and chain towing to the Hornsby and Holt tractors. The Hornsby, Holt, Pedrail and Skeleton are unarmed. All twelve have inventory icons, English names and Drafting Table recipes.

2026-12-20 23:36 — WWI and early postwar armour

Added the Medium Mark A Whippet, Fiat 2000, Medium Mark C Hornet, Austin Armoured Car (Series II), Peugeot modèle 1914 AC, original Mgebrov-Renault, Lancia Ansaldo 1Z (First Series) and Izhorski FIAT.
The three tanks have working parts defined for their tracked chassis and individual weapon stations. The armoured cars use period-specific hulls and turret layouts, including the Peugeot open gun shield, the Lancia stacked turrets and the offset Izhorski turrets. All eight have inventory icons, English names and Drafting Table recipes.

2026-12-20 23:52 — Interwar tracked vehicles

Added Stridsvagn m/21, Morris-Martel Tankette, A1E1 Independent, Rheinmetall Leichttraktor Vs.Kfz.31, Christie M1931 T3, Vickers Amphibious Light Tank L1E3, Stridsvagn fm/31, Carden-Loyd Carrier Mark VI, Vickers Light Tank Mark IIA, T-37A, Marmon-Herrington CTL-3, Renault UE, Vickers Light Tank Mark VIB and Vickers Mark E Type B.
Added four independent machine-gun turrets to the Independent and amphibious configurations for the L1E3 and T-37A. The Renault UE carries cargo and uses existing chain towing. The unarmed Landsverk trial vehicle and Christie use their tracked configurations. Each vehicle has an inventory icon, an English item name and a Drafting Table recipe.

2026-12-21 00:07 — Interwar armoured cars and early WWII tanks

Added the Peerless, Lanchester 6x4 Mark II, Sd.Kfz. 231 (6-Rad Magirus), AMD Panhard modèle 1935, Irish Leyland, Volvo Lynx m/40 and Crossley-Chevrolet armoured cars.
Added the twin-turret Light Tank M2A3, early Combat Car M1, Vickers Medium Mark II*, T-28 Model 1934, T-35 Model 1935 and Medium Tank M2A1. The T-28 and T-35 have separate turret crew stations, fitted armor and station-specific ammunition stowage. All thirteen have inventory icons, English names and Drafting Table recipes.

2026-12-21 01:06 — World War I operational aircraft

Added the Sopwith F.1 Camel, Fokker Dr.I, Mercedes-powered Fokker D.VII, SPAD S.XIII C.1, Royal Aircraft Factory S.E.5a (Viper), Albatros D.V, Nieuport 17 C.1, and Airco DH.4 (Eagle VIII). All eight have fitted period models, textures, inventory icons, English item names and World War I Drafting Table recipes. The aircraft use the existing fixed-wing mobility model with variant-specific speed, stall, handling, fuel and structural limits, plus throttle-driven wooden propellers and animated control surfaces.

The aircraft have their historical forward gun arrangements, with compatible rifle-caliber ammunition. The British fighters carry Cooper bombs, and the two-seat DH.4 adds a traversing rear Lewis gun and four 112 lb bombs. Models share suitable propeller, wheel, cockpit, and rigging components with fitting for each variant. New aircraft and weapon definitions document historical sources and gameplay estimates.

2026-12-21 01:13 — World War I surface fleet

Added HMS Dreadnought, HMS Lion, SMS König, HMS Caroline and HMS Vampire, with distinct hulls and period gun and torpedo arrangements. Each uses the existing ship movement and collision systems, independent crew-operated weapon stations, fitted damage zones, a simplified distant model, an inventory icon, and a World War I Drafting Table entry. Added ten naval ammunition types and reload recipes, with variant-specific references in the definitions.

2026-12-21 01:14 — BM-13N Katyusha rocket launcher

Added the 1943 Studebaker US6-based BM-13N with adapted period truck geometry, tandem rear axles, eight double-sided launch rails, and sixteen individually positioned M-13 rockets. The existing rocket-artillery weapon uses one shared ammunition pool, limited traverse and elevation, and a long reload. Added an English name, inventory icon and WWII Drafting Table recipe.

2026-12-21 01:15 — Wasp and America amphibious assault ships

Added USS Wasp (LHD-1) and USS America (LHA-6, Flight 0), with separate models, distant LOD meshes, textures, inventory icons and Drafting Table recipes. Both use the existing ship propulsion, flight-deck collision, STOVL and helicopter racks, cargo racks and naval defensive weapons. Wasp has an open stern well and landing-craft storage. America has an enclosed stern and aviation hangar. Both include fixed elevator geometry and exterior access stairs.

2026-12-21 01:17 — Armored engineering vehicles

Added the M9 Armored Combat Earthmover with working scraper, dozer apron and ejector, and the UBIM with a folding dozer blade, articulated digging bucket and Kord remote weapon station. Both use the existing construction equipment, cargo, tracked mobility, repair and chain towing systems. Added vehicle models, textures, item icons, English names and Drafting Table recipes.

2026-12-21 01:19 — IFV and tracked APC variants

Added the BMP-1P, BMP-1AM Basurmanin, BMP-2M Berezhok and 2025 serial Borsuk IFV. The BMP-1P has the roof-mounted Konkurs launcher, the BMP-1AM uses the BTR-82A weapon module, the BMP-2M has four Kornet launchers and an independent AG-30M, and the Borsuk has a six-wheel amphibious hull and ZSSW-30 with separate Spike-LR ammunition.
Added the 2015 Kurganets-25 B-10 APC and T-15 Armata IFV demonstrators and the BMP-3M Bakhcha-U modernization demonstrator with development-era labels. Each variant has its own model, atlas, icon, English localization, Drafting Table recipe, fitted armor and component zones, compatible ammunition, and crew layout. The variants reuse compatible platform geometry and existing ammunition supplies.

2026-12-21 01:12 — Civilian fishing boats

Added the 170 Montauk Fishing Boat and ST-50 Commercial Fishing Vessel, with separate hull models, textures, icons and Unclassified Drafting Table recipes. The Montauk seats five and carries 18 cargo slots. The ST-50 seats four and carries 54 cargo slots, with an aft working deck. Both use existing ship controls, flotation, reverse thrust and persistent cargo storage.

2026-12-21 00:18 — German, Polish and Australian WWII tanks

Added Panzer I Ausf. A, the Sd.Kfz. 265 Panzer I command tank, Panzer II Ausf. F, Panzer III Ausf. E and L, Panzer 35(t), single-turret 7TP and Sentinel AC I.
The Panzer III E has paired coaxial guns beside the 3.7 cm cannon. The L has the long 5 cm gun and separate spaced plates. The Sentinel has cast hull and turret geometry, horizontal-volute bogies and three Cadillac engines with individual radiator damage zones. All eight have inventory icons, English names and Drafting Table recipes.

2026-12-21 03:51 — French and British WWII tanks

Added SOMUA S35, Renault R35, Char B1 bis, FCM 36, Hotchkiss H39, A9 Cruiser, Matilda II, A13 Cruiser Mark III, Covenanter Mark I, Valentine Mark II, Tetrarch, Crusader III and Churchill Mark I.
The A9 has independently crewed bow turrets, the Char B1 bis and Churchill Mark I have separate hull guns, and the Matilda II has two separately damageable engines. Each vehicle has variant-specific running gear, armament and damage zones, plus an inventory icon, English localization and a Drafting Table recipe. Added compatible French and British ammunition with recipes in the existing registry.

2026-12-21 04:06 — British, Canadian and Soviet WWII tanks

Added the Cavalier, Centaur IV, Valentine Mark IX, late-production Ram II, Churchill Mark VI, Harry Hopkins, Challenger A30, T-60 Model 1941, T-70 Model 1942 and KV-1S.
The British cruisers share compatible running gear while retaining their own hull and turret layouts. The Valentine IX has a 6-pounder-only turret, the Churchill VI has the 75 mm gun and independent bow Besa, and the late Ram II has the bow ball mount. The T-60 has belt-fed TNSh ammunition, the T-70 has independently damageable tandem engines, and the KV-1S has the lighter cast turret and independently crewed rear DT. All ten have English names, icons and Drafting Table recipes. Added TNSh and 17-pounder ammunition recipes in the existing registry.

2026-12-21 04:19 — WWII tank destroyers and assault guns

Added Panzerjäger I, Marder I (Lorraine), Marder II (Sd.Kfz. 131), Marder III (Sd.Kfz. 139), Marder III Ausf. H and M, late Brummbär, Nashorn, SU-76M and Valentine Archer.
The Marders have distinct gun shields, armor and fighting compartments, including the Ausf. M rear compartment. The SU-76M has two engine damage zones and a shared radiator, the Archer has its rear-facing 17-pounder, and the Brummbär has an enclosed assault casemate and hull machine gun. All ten have icons, English localization and Drafting Table recipes. Added ammunition for the PaK 36(t), PaK 40, PaK 36(r) and StuH 43 while reusing compatible supplies for other guns.

2026-12-21 04:36 — Specialized WWII British armour

Added Matilda CDL, Valentine Bridgelayer, Churchill Crocodile, Sherman III DD, Churchill ARV Mark I, Sherman V Crab Mark I and Churchill AVRE Mark III. Added the Crocodile fuel trailer as a separate chain-towed asset. The Crocodile uses the existing flame dispenser, the Sherman III DD uses shared flotation, and the AVRE has its Petard and a demolition bomb recipe.
The Valentine scissors bridge, Churchill recovery jib and Crab flail arms use the existing pose controls. The ARV uses existing chain towing. Bridge placement, jib lifting, CDL searchlight operation and mine clearance remain unsupported. The DD screen pose and Crocodile trailer are independent of the existing flotation and weapon fuel systems. All new assets have icons, English localization and Drafting Table recipes.

2026-12-21 05:07 — WWII armoured cars and personnel carriers

Added Sd.Kfz. 231 (8-Rad), Sd.Kfz. 251/8 Ausf. C Ambulance, Universal Carrier Mark II, White M3A1 Scout Car, Daimler Mark II, Humber Scout Car Mark I, BA-64 Model 1942, Praying Mantis, M5 Half-track, Marmon-Herrington Mark IV, Fox Mark I, C15TA Armoured Truck and Ram Kangaroo.
The ambulance has modeled stretchers and seated patient positions. The M5 carries ten passengers in addition to three crew, and the Ram Kangaroo carries eight passengers with its crew of two. The Praying Mantis represents the lowered 1943 prototype. The Scout Car uses fixed positions on the modeled skate rail. All thirteen have English localization, inventory icons, Drafting Table recipes and compatible ammunition where armed.

2026-12-21 08:47 — Cold War main battle tanks

Added the 1976 T-80 (Object 219-2), ZTZ-96 (Type 88C), Chieftain Mark 11, Panzer 61, Vijayanta, Khalid (FV4030/2) and Panzer 68 Series 1. The ZTZ-96 uses its 1997 service year in the Post-Cold War Drafting Table filter.
The T-80 and ZTZ-96 have their original turret and carousel layouts. The Chieftain has passive Stillbrew and a TOGS view. The Khalid has the raised Condor engine deck. The Swiss tanks distinguish the original 20 mm coaxial cannon from the later 7.5 mm coaxial mount. All seven have inventory icons, English localization, component damage, documented ammunition capacities and Drafting Table recipes. New ammunition items cover the Swiss GP 11 and 20 mm Pz Kan 61.

2026-12-25 22:38 — Attach Cold War tank optics and roof gun models to their turrets

The T-80 (1976), ZTZ-96, Chieftain Mark 11, Khalid, Vijayanta, Panzer 61 and Panzer 68 now use turret-relative primary optics and roof gun models. Both Chieftain views follow the turret, including TOGS.

2026-12-25 22:45 — Improve vehicle blueprint review and assembly

Vehicle development tools now prioritize orthographic drawings, reuse cached searches and crops, and require reviewed reference panels for profile-based construction. The Valentine Archer pilot corrects its sheet crops and distinguishes photographs and cutaways from dimensional evidence.

2026-12-25 22:57 — Restore vehicle models and align animated mounts

Keep valid vehicle geometry available when an animated part is missing, log missing model paths, and load models supplied through resource packs. Restore the legacy ammo box meshes by accepting non-ASCII OBJ group names. Apply independent traverse and elevation pivots to muzzle positions, including the seven recently added Cold War tanks, and carry their roof mounts with the turret.

Index MQO sections and reuse their retained geometry. Cull offscreen vehicles before drawing and open the late LOD framebuffer only when a vehicle needs it. Preserve per-side track motion, hull attachments, and weapon animation when drawing the full model at distance. Authored LOD silhouettes retain their baked poses.

2025-12-25 23:49 — American muscle cars

Added the 2018 Dodge Charger SRT Hellcat, 2018 Chevrolet Camaro SS and 2024 Ford Mustang GT. The five-seat Charger uses an eight-speed automatic. Both four-seat coupes use six-speed manuals. Each car has a model-specific interior, opening doors, animated steering, rear-wheel drive, suspension, an inventory icon and a crafting recipe.

2026-12-26 03:30 — British reconnaissance and engineering vehicles

Added the Centurion BARV and early AVRE 165, Chieftain AVLB and ARRV, Challenger CRARRV, and MT-LB. The recovery vehicles use native chain towing. The AVRE and heavy recovery vehicles have controllable blades, the ARRV and CRARRV have articulated cranes, and the AVLB can articulate its attached No. 8 bridge.

Added the Scorpion, Scimitar, Striker, Spartan, Sultan, Scimitar Mark 2, Samaritan, Samson, and the six-road-wheel Stormer HVM. The CVR(T) variants share running-gear geometry and use distinct hull and equipment fits. Spartan carries dismounts, Sultan carries command staff and stores, Samaritan carries seated casualties, and Samson has chain towing and an articulated recovery spade. All fifteen have service-year classification, Drafting Table recipes, inventory icons, and English names.

2026-12-26 03:36 — Cold War combat and reconnaissance vehicles

Added the M56 Scorpion, FV4101 Charioteer Mark VIIB, ASU-85, Kanonenjagdpanzer 4-5, Wiesel 1 MK 20, Wiesel 2 Ozelot, Schützenpanzer kurz SPz 11-2, and Canadian M113 C&R Lynx.

Added the FV601 Saladin Mark 2, FV1620 Humber Hornet, EE-9 Cascavel II with H-90 turret, AMX-10 RC, AVGP Cougar, Rooikat 76, Ferret Mark 2/5, BRDM-1 Model 1959, FV721 Fox, Spähpanzer 2 Luchs, and Panhard VBL reconnaissance vehicle. The FV721 Fox has its own RARDEN turret and item, separate from the WWII Fox Mark I.

All 19 vehicles have modeled running gear, inventory icons, English names, year-based Drafting Table classification, crafting recipes, damage components, and compatible ammunition supplies. The original amphibious configurations use the existing flotation system. The Ozelot uses independent Stinger acquisition, and the Hornet uses a deployed twin launcher with the existing guided missile system.

2026-12-26 04:11 — Vehicle and weapon definition loading

Corrected eight independent breech assemblies, eight radiator definitions and the Petard mortar's integer explosion fields. Fixed additional invalid mount, model and ammunition references and commented out unsupported legacy settings to retain their previous gameplay behavior.

The vehicle toolkit now checks proposed definitions before writing assets. Gradle validates built-in vehicle and weapon definitions with the game parsers before assembling or publishing a release.

2026-12-26 03:44 — Expand protected patrol and modern armored vehicles

Added the Humber Pig Mk 1, Shorland Mk 1, Saracen Special Water Dispenser, Buffel Mk 1, Casspir Mk II, Snatch 2B, Mamba Mk II, Buffalo A1, Mastiff 3, Bushmaster, Foxhound and Oshkosh M1240 M-ATV. The Saracen's water equipment and the Buffalo's inspection boom are modeled in transport positions.

Added the ASCOD Pizarro Fase I, VCC Dardo, BMD-4M and Ajax reconnaissance vehicle, plus the Italian VBL Puma 4x4, Fennek, Eagle IV, Freccia, XA-185, Pandur I, Dingo 2, VBCI, Boxer GTFz A1 and Terrex ICV. The BvS 10 Viking has a steerable rear carrier, articulated passenger positions and an opening rear door. Ajax gains two dedicated CT40 ammunition items.

Added the early Al-Khalid with its carousel and hull reserve and the New Altay T1 with a protected bustle, hull reserve and removable blowout panels. All 29 additions have service-year placement, English item names, inventory icons and Drafting Table recipes through the existing recipe registry.

2026-12-26 03:42 — Expand the Cold War personnel carrier roster

Added 32 personnel carriers and infantry fighting vehicles with service-year Drafting Table classification, recipes, inventory icons, and dedicated crew and passenger positions.

- Tracked carriers include the M75, BTR-50P, M59, AMX VCI, Type SU 60, YW701A, Pbv 302A, Japanese Type 73 APC, YW534, FV432 Mk 1, and FV432 Mk 3 Bulldog.
- Articulated carriers include the Bv 202A and Bv 206A.
- Tracked infantry fighting vehicles include the HS.30, BMD-1, BMD-2, BMD-3, AMX-10P, YPR-765 PRI, and FV510 Warrior.
- Wheeled carriers include the BTR-152, FV603 Saracen, BTR-40, OT-64 SKOT-2A, DAF YP-408, Panhard M3, VAB VTT, Transportpanzer 1 Fuchs, BMR-600, Ratel 20, AT105 Saxon, and BOV-M.

The FV432 variants share a chassis, and the Bulldog adds a protected gun station and replaceable front and side ERA banks. The BMD-1 and BMD-2 share a chassis. The BMD-3 has its own wider hull and a BMP-2 turret. Both Bandvagn carriers use the existing articulated steering and rear access controls.

2026-12-26 14:00 — Scope definition validation to runtime loading

Kept the runtime loading fixes for the Vijayanta and other breeches, radiator definitions, the Humber Hornet ammunition rack, and Petard mortar. Restored legacy directives and prior mount, animation, and muzzle settings where startup accepted them. Fixed leading byte-order marks that hid vehicle display names from the parser.

The standalone definition validator reports ignored legacy settings and offline reference issues as warnings and fails on definitions rejected at startup. Regular Gradle builds, JAR tasks, and publication tasks can run independently of the offline scan.

2026-12-26 14:18 — Correct recent vehicle model origins and rendering

Aligned the neutral wheels and tracks of 71 recent ground vehicles with the legacy tank ground plane. Shifted their model-space pivots, cameras, seats and hit regions with the geometry, including the shared BMD and FV432 chassis. Restored the articulated rear carriers and doors on the Bv 202A, Bv 206A and BvS 10. Construction equipment now draws each moving group once.

Seated the rear lights and brackets on the CVR(T) family and Stormer HVM and gave their painted steel, track metal and rubber textured surfaces. Restored missing hull UVs on the Charioteer, Sd.Kfz. 234/3, M-50 Sherman and M-51 Sherman. Removed exact duplicate faces from nine models. The vehicle toolkit keeps copied static meshes in the body, checks construction and dedicated LOD group placement, and preserves the MQO triangulation diagonal when it reverses winding.

Corrected startup definition errors on the Ajax, ASCOD Pizarro, BMD-4M, Dardo, New Altay, Al-Khalid and Shorland Mk 1.

2026-12-26 14:45 — Restore cutout vehicle surfaces and rear cabin panels

Moved armor and detail UVs off transparent atlas gutters on 29 Cold War vehicles, including the AMX-10P, Bv 202A and Bv 206A. Fitted 42 rear door surrounds to the existing shell and hatch dimensions, closed the BMD-4M rear hull, and finished the BvS 10 rear cabin bulkheads.

The vehicle preview now uses runtime MQO triangle and section rules, backface culling, and atlas alpha. The toolkit reports open edges and faces that cross transparent UV regions. It also triangulates generated hatch caps, corrects extrusion winding, and supports fitting panels around moving doors.

2026-12-26 15:40 — Fit tracked vehicle fenders and skirts

Joined the Songun-915 fenders to the deck and glacis, fitted the rubber skirts to the parade profile, and brought its running gear inside the 3.502 m documented width. Seated the Chonma-215's angled front guards and extended the early Cheonma-2's lower skirts to match its parade coverage.

Removed detached track covers from the initial Churchill Mark I. Fitted the Praying Mantis guards over the exposed tracks and joined the Marder I mudguards to its hull and bow. The vehicle toolkit now keeps lofted panels outward-facing for either consistent profile winding and rejects conflicting section directions.

2026-12-27 01:37 — Correct ground vehicle traverse and model attachments

Set unrestricted ground weapon mounts to the continuous traverse range and restored the documented 45-degree arc on either side of the BRDM-1's forward pintle. Fitted missing turret rings, gun supports, and wheel hub supports on recent ground vehicles. Aligned BMD-family weapon origins with their modeled muzzles and fitted the BMD-2's missing coaxial tube.

Remapped hull and turret plates on the AMX-10 RC, Rooikat 76, Saladin Mark 2, AVGP Cougar, EE-9 Cascavel, and Ajax. Detailed the wheeled vehicles' hubs and removed the overlapping coaxial tube from the Cascavel's mantlet. The standalone preview now includes repeated MQO sections, resolves their names without case sensitivity, and can display a posed main turret and gun.

2026-12-27 01:52 — Hide internal weapon tags from display names

Weapon names omit generic station tags such as `(main)` and `(coax)`. Descriptive station labels still distinguish installations that share a weapon name, such as separate naval turrets. Existing station IDs continue to identify ammunition and components.

2026-12-27 02:14 — Remove redundant weapon tags from vehicle definitions

Removed the Centurion AVRE roof gun tag and Kiev’s single Bazalt battery tag while retaining their mount and ammunition bindings. Removed redundant roof labels from the M10, M36, Sho’t Meteor, and T-54 machine gun names.

2026-12-27 02:23 — Restore original weapon name formatting

Restored the original formatter, which shows configured station suffixes. Existing `AddWeapon` rows keep the station IDs they require for custom muzzle pivots. The asset standards now require a documented reason for each station ID.

2026-12-27 02:30 — Clean up weapon display names in asset definitions

Removed redundant role labels and repeated station labels from weapon display names. Kept labels that distinguish independent installations and retained existing mount and ammunition behavior. Restored Kiev’s original Bazalt battery identifier.

2026-12-27 03:53 — Align rear-facing and offset vehicle weapons

Corrected duplicate launch headings and aligned aiming, muzzle positions, and gunner views with neutral weapon orientation. The Archer traverses around its rear-facing heading. The T-35 and T-28 rear machine guns now move independently on the main turret. Refit verified muzzle exits on several aircraft and the Project 1204. Existing weapon station IDs and ammunition groups are preserved.

2026-12-27 03:50 — Restore ground vehicle impact damage

Ground vehicle impacts use the closing speed before movement stops the vehicles and account for their configured weight. The server applies each collision damage setting to the vehicle receiving damage. A crash that exhausts hull HP triggers catastrophic destruction and the configured crash blast.

2026-12-28 04:17 — Restore direct ground vehicle steering input

Ground steering uses the current key state each tick. Releasing a steering key clears the turn request while the existing drivetrain, terrain, and track limits still apply. Tanks synchronize their accepted hull heading through entity metadata so small turns reach clients between vanilla look updates. The camera uses the vehicle's existing partial tick pose.

2026-12-28 21:31 — Keep the VBM Freccia hull stationary when firing

Moved the VBM Freccia turret ring into the fixed hull section and disabled whole-vehicle recoil on its KBA ammunition. Removed redundant parenthesized role suffixes from weapon display-name fields and kept labels that distinguish separate installations.

2026-12-28 21:50 — Reconstruct the VCC Dardo turret

Rebuilt the production HITFIST Light turret with shaped armor plates, fitted smoke fittings, a recessed gun opening and a slimmer barrel. Added dedicated camouflage and surface detail to the turret and hull, including deck hatches, seams, fasteners and grilles. The existing weapon, crew and running-gear bindings are preserved.

2026-12-28 21:57 — Refit the Borsuk cannon mount

Replaced the fixed cannon housing and malformed moving cover on the Borsuk with a recessed frame and a mantlet centered on the existing pitch pivot. The frame clears the configured elevation range and the mantlet meets the original cannon and coaxial assemblies.

2026-12-28 22:11 — Keep unsupported IFV hatches and doors closed

Fixed unsupported hatches, doors, and troop ramps in their closed positions on 23 vehicles. Preserved functional openings with modeled interiors, passenger seats, and the order of saved ammunition slots. Sealed the center joint of the HS.30 troop hatches.

2026-12-28 22:24 — Keep weapon station IDs out of display names

Weapon HUD and selector names now use the weapon definition's display name plus any explicit positional label. The Freccia's KBA ammunition names no longer inherit `(turret)` from their station IDs. Removed four literal coaxial suffixes and added `WeaponStationLabel` entries where identical weapon names need to distinguish separate installations. Content packs can use the same optional key while keeping their existing station IDs and mount bindings.

2026-12-29 19:51 — Preserve turret heading and restore ground vehicle HUDs

Ground mounts that derive traverse from the player's look direction now hold their heading at vertical aim while keeping their configured rotation limits. Restored missing HUD assignments on 14 armed ground vehicles. The Ratel 20 uses the existing tank weapon interface with a speed gauge, and vehicles with separate weapon operators use driving and gunner HUDs for their respective seats.

2026-12-30 02:21 — Rework the VBCI, YPR-765 PRI, and AMX VCI exteriors

Reshaped the VBCI glacis and wheel bays, rebuilt its Tarask turret armor and fittings, and refitted its eight tires. Reworked the YPR-765 PRI hull shoulders, turret and running gear. Added the AMX VCI glacis cover, fenders, stowage and fixed rear doors, and refitted the AMX-13 running gear to the carrier hull. The VBCI rear ramp is represented in its closed position.

2026-12-30 02:36 — Rebuild four APC exteriors

Rebuilt the AT105 Saxon, BMR-600 PP, BOV-M APC, and GTK Boxer GTFz A1 hulls and wheel assemblies from photographic references. Refitted hull hitboxes to the revised armor profiles and kept the existing wheel pivots and weapon bindings. The Boxer uses the raised A1 weapon platform and a fixed rear ramp.

2026-12-30 02:51 — Add local Vehicle RefKit photo acquisition

Added a standalone reference tool that saves validated photos from public vehicle pages or direct image URLs and produces a local index and contact sheets. Documented the manifest workflow and full-resolution review for vehicle asset repairs. The tool runs separately from Minecraft and uses a local Playwright Chromium installation.

2026-12-30 03:23 — Rework BTR-60PB, BTR-70, and Buffel models

Rebuilt the BTR-60PB and BTR-70 hulls with distinct bows, fenders, side fittings and roof openings. Refitted the tires around the existing wheel pivots and corrected the roof hatch swing so the lids open outward. The BTR-70 retains its animated side exits.

Rebuilt the Buffel Mk 1's glazed driver cab, compact engine compartment, mesh radiator guard, chassis and open troop tub. Refitted the fenders and lower tub for suspension clearance and retained the existing passenger seating layout.

2026-12-30 20:32 — Rebuild six ground vehicle exteriors

Rebuilt the Bv 202A, Bv 206A, and BvS 10 Viking Mk I TCV with distinct cabs, rear carriers, and visible couplings at their existing articulation pivots. Revised the Bv 206A track pads and glazing layout.

Rebuilt the Bushmaster PMV, C15TA Armoured Truck, and Casspir Mk II with distinct radiator faces, wheel openings, and crew compartments. Revised the glazing, texture mapping, and visible interiors. The C15TA now displays its erected canvas canopy. Existing vehicle definitions and moving-part bindings still apply.

2026-12-30 20:49 — Complete six ground vehicle interiors

Fitted crew interiors to the Bv 202A, Bv 206A, BvS 10 Viking Mk I TCV, Bushmaster PMV, C15TA Armoured Truck, and Casspir Mk II. Added cabin linings, instrument panels, steering controls, passenger seating, and interior trim on moving access panels. Enabled occupant rendering through the glazing.

Moved the Bv 202A's front occupant positions behind its windshield. Added selectable interior driving views to the Bushmaster and Casspir and retained their existing exterior and gunner views.

2026-12-30 21:39 — Rework seven British armored vehicle models

Rebuilt the Spartan, Samaritan, and Sultan with shared CVR(T) running gear and distinct hulls, roofs, and fittings. Reworked the FV432 Mk 1 and Mk 3 Bulldog around their shared chassis and rear hatch. The Bulldog has separate plated armor banks and skirts with fitted damage volumes.

Rebuilt the Saracen Mk 1 and Humber Pig Mk 1 with shaped bodywork, wheel openings, and detailed hubs. The Humber now has a furnished cabin, translucent windscreen, visible occupants, and a default interior driving view. Its exterior camera remains selectable.

2026-12-30 21:49 — Refine the Humber Pig cabin and windscreen

Removed chassis faces that crossed the cabin floor and seat bases. Refit the seats, steering column, dashboard, and driving camera below the roof line. Reduced the windscreen tint and opacity to make the cabin and crew easier to see.

2026-12-31 01:20 — Rework six ground vehicle models

Rebuilt the White M3A1 Scout Car and M5 Half-track with shaped hoods and fenders, mounted front rollers, translucent windscreens, and furnished cabins. Reworked the M5 track gear and kept its original gun station.

Rebuilt the M75, MT-LB, and OT-64 SKOT-2A hulls with distinct armor profiles, exterior fittings, and detailed running gear. Retained their weapon stations and motion bindings.

Rebuilt the Mamba Mk II with a glazed cabin, fitted seats and driving controls, shaped wheel openings, and interior trim on its existing rear hatch. The first camera now sits inside the cabin and the exterior view remains selectable. Occupants render through the glass.

2026-12-31 02:54 — Correct ground vehicle lighting, seating, and driving controls

Fitted the Mamba Mk II's cabin seats, forward footwell, steering wheel, driving view, and rear exit. Animated the existing steering wheels on the White M3A1, M5 Half-track, Humber Pig, Buffel, Bushmaster, Casspir, C15TA, three Bandvagn carriers, and BTR-40 and BTR-152. Refit driver and passenger positions with the existing station order and dedicated aiming views.

Opened and lined the existing cabin window apertures on the Foxhound, Mastiff, Shorland, and Snatch. Added translucent glazing, animated steering wheels, and cabin driving views.

Connected existing headlight lenses to the forward beam system. Restored reverse input on affected vehicles with measured suspension and two civilian semitrucks, raised low step heights, and corrected driver and gunner HUD assignments. Updated the existing development standards for lights, interiors, movement, and controls.

2026-12-31 18:59 — Rebuild seven armored carrier models

Rebuilt the Pandur I MTPz, Panhard M3 VTT, Patria AMV XA-360, Pbv 302A, Piranha IIIC Fuselier, VBL Puma 4x4, and Ram Mk II Kangaroo with distinct hull profiles, fitted running gear, and detailed exterior equipment. Finished the Ram's open troop compartment and refreshed the seven inventory icons. Aligned existing headlight beams with the rebuilt Pandur, Puma, and Ram lamp lenses.

2027-01-01 03:41 — Rebuild eight armored carrier models

Rebuilt the Terrex ICV, TPz 1 Fuchs, Type 73 APC, Type SU 60, Universal Carrier Mk II, VAB VTT 4x4, Sisu XA-185 Pasi, and DAF YP-408 PWI-S with distinct hulls, detailed running gear, and new painted-metal atlases. Reworked the Universal Carrier’s open compartments and added glazed cabins with driving views on the Fuchs, VAB, and Pasi. Fitted the forward beams to the new lights and refreshed the Terrex, Universal Carrier, and Pasi inventory icons. Retained the existing vehicle IDs, weapon stations, and running-gear pivots.

2027-01-01 04:27 — Rework eight existing ground vehicle models

Reworked the YW534, YW701A, Cybertruck AWD, Sd.Kfz. 265, A1E1 Independent, Leichttraktor, Little Willie, and Morris-Martel two-man tankette from photographic references. Refit hulls, visible running gear, and fittings, and updated the vehicle atlases. Retained the Cybertruck’s glazed cabin and door and tailgate assemblies. Opened the Morris-Martel crew box, fitted its two seats and rear steering axle, and aligned the existing vehicle definitions with the revised geometry.

2027-01-01 08:22 — Rework eight early ground vehicle models

Reworked the Stridsvagn fm/31, Vickers L1E3, Ford M1918 3-Ton Tank, A7V, Char B1 bis, Churchill Mk I, Churchill Mk VI, and Churchill Crocodile. Revised hull and turret silhouettes, track shoes, wheel faces, and exterior fittings. Gave the Churchill variants distinct turrets, front fittings, and track guards. Reshaped the Crocodile trailer’s armored body and drawbar. Updated the affected texture atlases and aligned visual crawler paths and roller pivots with the revised meshes.

2027-01-01 09:44 — Rebuild the Churchill, A7V, and Char B1 bis exteriors

Rebuilt the Churchill Mk I, Mk VI, and Crocodile with separate armor plates, variant-specific turrets, and revised front and rear fittings. Rebuilt the A7V’s angular bow, roof, and observation compartment and the Char B1 bis’s glacis, driver’s station, side armor, and APX 4 turret. Refit the animated track shoes, roller hubs, and visual crawler paths on all five vehicles.
