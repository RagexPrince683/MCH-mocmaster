2026-11-27 22:45 — Caterpillar AP1000F wheeled asphalt paver

Added the all-wheel-drive AP1000F with an adjustable SE60 V screed, independently folding hopper wings, and 27 cargo slots for paving supplies. Lower the screed in equipment mode and drive forward to lay compatible full rock blocks, preserving their block variants.

2026-11-27 22:45 — Sandvik DT1132i tunneling drill

Added the rear-steered DT1132i with three independently aimable drill booms, deployable stabilizers, and 54 cargo slots. Aim each head and advance the feed to excavate suitable rock and collect its drops. The equipment HUD shows drilling progress and cargo status. Construction definitions can now use larger joint hierarchies, linear joints, and multiple mounted tools.

2026-11-27 23:20 — John Deere 8RX 410 with DR18 planter

Added a craftable four-track tractor with a 54-slot cargo chest and an 18-row planter. Use the equipment controls to lift the planter and fold either wing for transport. Hold Plow and Plant with the planter deployed to till, hydrate, and sow compatible cargo seeds across the swath. The HUD shows the selected seed and remaining supply.

2026-11-27 23:38 — John Deere S100 lawn tractor

Added a craftable John Deere S100 with a 42-inch cutting deck. Hold Mow Grass while driving or parked to cut grass, ferns, and flowers while preserving the lawn beneath. The blades run on vehicle fuel and send normal plant drops out the side chute.

2026-11-28 05:01 — WWII and Cold War tracked vehicles

Added the A34 Comet, Sturmtiger, Ferdinand, Elefant, StuG III Ausf. G, StuG IV, T-34 Models 1940, 1941 and 1943, IS-3, IS-8 (T-10), ZSU-57-2, PT-76 and M551 Sheridan. Reworked the existing T-34-85 under its original vehicle ID. Each vehicle has a fitted inventory sprite, a drafting-table recipe, animated tracks and road wheels, and modeled crew stations. Casemate guns have limited traverse. The PT-76 uses the tank buoyancy controls, and the Sheridan can select a guided Shillelagh round.

2026-11-28 05:14 — Starfighter loadouts and new fixed-wing variants

Expanded the F-104C weapon selector with interception and ground-attack stores. Added the F-15EX Eagle II and an unarmed RQ-180 approximation that uses the existing UAV station and spotting tools.

Reworked the F/A-18E and F/A-18F under their existing vehicle IDs and added the F/A-18A, C, D, and EA-18G. The Hornets use variant-specific cockpits, intakes, wing outlines, and equipment. Configured control surfaces follow the plane's flight state, and wingtip surfaces follow the folding wing panels.

2026-11-28 05:15 — Ground vehicle roster expansion

Added the T-55AD, Type 69-II, Type 63 amphibious light tank, LAV-AD, T-72 Ural, T-72B, T-72B3M, Chonma-ho, Pokpung-ho, Songun-915, and Cheonma-2. Expanded the CV90 family with the CV9030N, CV9035NL, CV90120-T, and Mjölner mortar carrier, and added the BRDM-2 Strela-1 and BRDM-2MS.

The T-55AD uses the existing active protection system. The Type 63, LAV-AD, and Strela-1 use the existing amphibious movement system. Each addition has its own model, crew layout, texture, inventory icon, and crafting recipe.

2026-11-28 05:17 — Little Bird, Twin Huey, Apache and Choctaw helicopters

Added craftable MH-6J and MH-6M troop transports, AH-6J and AH-6M light gunships, the UH-1N Twin Huey, and AH-64A, AH-64D and AH-64E Apaches. The Little Birds have generation-specific rotor assemblies and role-specific cabins or mounts. The Twin Huey has a twin-engine cowling, sliding cabin doors and two crew-operated door guns. The Apaches have distinct avionics bays, rotor and sensor details, and opening crew doors.

Added the Sikorsky H-34 Choctaw with a raised flight deck, radial-engine nose, fixed tailwheel landing gear, a sliding cargo door, folding main blades and sixteen passenger seats. Each helicopter has its own texture, inventory icon, Drafting Table recipe, and English and Japanese item names.

2026-11-28 05:54 — Expose ground vehicle placement and crew stations

Add an integration API that places live ground vehicles, checks site clearance, and mounts living personnel in native operating stations discovered from loaded content definitions. External crews use native controls and weapon selection. Integration callers can persist personnel separately from their vehicles and synchronize operator presentation to observers.

2026-11-28 14:35 — Use a fixed release version for MCHeli Overdrive JARs

Set `mod_version` in `version.properties` to control the JAR filename and mod metadata. Gradle produces `MCHeliOverdrive-<version>.jar` without Git suffixes or automatic version increments.

2026-11-28 17:07 — Lancaster, Flying Fortress, and Provider aircraft

Added the Avro Lancaster B Mk I and Boeing B-17F and B-17G Flying Fortresses. Each has four animated propellers, retractable main landing gear, crewed defensive stations, and working bomb bay doors linked to the bombardier’s selected load. The B-17G adds a chin turret and staggered waist stations.

Added the Fairchild C-123B, C-123K, UC-123B, and UC-123K Providers with rear cargo doors, passenger seats, and cargo storage. The K variants have auxiliary jet pods and boosted flight tuning. The UC variants trade cargo space for spray booms and a modeled tank, and use the existing in-game watering, seeding, and fertilizing dispensers.
