# MC Helicopter Overdrive+

MC Helicopter Overdrive+ is a Minecraft Forge 1.7.10 vehicle-combat mod based on the original MC Helicopter codebase. It expands MCHeli with a larger vehicle ecosystem, modernized rendering work, ships, tanks, drones/UAV support, man-portable weapons, deployable equipment, and extensive server-side configuration.

The mod is intended for players, modpack authors, and server administrators who want military-style vehicles and combined-arms gameplay in legacy Minecraft 1.7.10 packs.

> **Project status:** active fork/overhaul of the original MCHeli lineage. The codebase targets Minecraft **1.7.10** and Forge **10.13.4.1614** for builds, while declaring compatibility with Forge **10.13.2.1230 or newer**.

## What MCHeli Overdrive provides today

MCHeli Overdrive+ is a combined-arms vehicle, weapon, and warfare framework for Minecraft 1.7.10. It is not just a repackaged original MCHeli fork: it adds a much larger content/configuration surface, new opt-in physics systems, naval and submarine gameplay, large-scale rendering support, survival-oriented crafting hooks, HBM Nuclear Tech integration points, and server-owner controls for faction and warfare modpacks.

### Content expansion

- **Expanded vehicle roster:** the repository's `configreference/` set alone contains hundreds of vehicle definitions across planes, helicopters, ships, tanks, and ground/static vehicles. These reference vehicle configs include `Weight = {weight in lbs}` entries based on real-world platform weight data and `MaximumExternalPayloadCapacity = {lbs}` entries for carrier/tow-capable references based on maximum towing, external-lift, payload, or cargo capacities for towing/payload balancing, and the loader remains compatible with larger external MCHeli-style content packs.
- **More vehicle roles:** Overdrive supports modern and legacy fixed-wing aircraft, helicopters, drones/UAVs, gunships, bombers, transports, naval vessels, submarines, armored vehicles, civilian/support vehicles, turrets, carriers, and logistics platforms.
- **Expanded pack-maker framework:** content authors can mix legacy MCHeli behavior with new Overdrive systems per vehicle rather than converting a whole pack at once.

### Weapons and combat

- **Large weapon-definition support:** Overdrive keeps MCHeli's data-driven weapon model for large content packs, including weapon libraries that can scale to hundreds or thousands of definitions, and expands combat roles for anti-air, anti-armor, anti-ship, close-air-support, torpedo, guided-weapon, bomb, rocket, cannon, dispenser, chemical/nuclear-compatible, and support-equipment loadouts.
- **Missile and warning systems:** radar/RWR identity fields, lock-on warning logic, missile guidance behavior, multipath/lock tuning, lockable entity synchronization, and vehicle naming fields support richer air-combat and radar gameplay.
- **Countermeasures and protection:** flares and chaff are distinct systems, while active protection system (APS), maintenance, collision damage, tank/turret fall damage, damage factors, and armor configuration expand vehicle survivability and defensive roles.
  APS is server-authoritative: configured vehicles automatically intercept one hostile native MCHeli missile or rocket on a predicted impact path, then reload. `APSAmmo` optionally limits charges.

### Naval warfare

- **Walkable moving ships:** large ships can use their collision/extra bounding boxes as moving deck surfaces, letting players stand on and move with ships.
- **Aircraft carrier operations:** carrier-style rack slots, `RideRack` compatibility, aircraft attachment/parking, launch assistance, and temporary launch no-collision grace support deck operations.
- **Submarine behavior:** ship-based submarine mode supports diving, underwater ascend/descend controls, bounded vertical acceleration, depth-control HUD prompts, and normal ship behavior when diving is off.

### Nuclear warfare and HBM integration

- **HBM Nuclear Tech compatibility hooks:** Overdrive contains reflection-based integration for HBM nuclear explosions, mushroom-cloud effects, HBM `ExplosionNT`, and chemical cloud effects when supported content and HBM classes are present.
- **Strategic delivery support:** nuclear-capable weapon configs and vehicle references support strategic bombers, missile launchers, artillery-style nuclear payloads, and server-scale warfare scenarios in HBM-focused packs.
- **Optional integration:** HBM support is compatibility-oriented; non-HBM packs can still use normal MCHeli/Overdrive weapon behavior.

### Vehicle physics

- **New aircraft systems:** fixed-wing aircraft can opt into the new flight model with stall and angle-of-attack simulation, control-authority modeling, aircraft mass and thrust simulation, configurable gravity, energy retention, drag, overspeed damage, dive behavior, flight ceilings, and combat flaps.
- **New helicopter system:** helicopters can opt into the new helicopter flight model with collective controls, rotor thrust and RPM modeling, cyclic/tail-rotor authority, configurable climb performance, lateral/backward thrust tuning, hover assist, and explicit hover-mode stabilization.
- **Legacy compatibility:** vehicles that do not opt into new mobility systems continue using legacy MCHeli behavior.

### Rendering, performance, and multiplayer scale

- **Vehicle LOD system:** server-to-client vehicle snapshots allow long-distance model-only rendering for aircraft, ships, tanks, and turrets without spawning fake client entities.
- **Rendering improvements:** distance-based model optimization, shader/smooth-shading toggles, render-distance weighting, third-person HUD controls, and optional multi-threaded model loading improve large-pack and large-battlefield usability.
- **Synchronization improvements:** entity-info sync, NewUAV persistence/duplicate protection, rack/seat repair paths, and server-side configuration packets improve multiplayer reliability.

### Progression, crafting, and compatibility

- **Expanded crafting framework:** the Drafting Table supports shaped and shapeless recipes, OreDictionary recipes, server-side recipe validation, and recipe display fixes for ore recipes.
- **Per-vehicle paint:** the Drafting Table can add a translucent color layer to selected named model parts, edit an existing vehicle item, and save server-side per-player defaults. See the [vehicle paint guide](docs/vehicle-paint.md).
- **Vehicle metallurgy:** a coal-fired Blast Furnace produces private MCHeli steel in standalone packs. The Steel Foundry melts steel and casts grates, suspension springs, armor plates, hull sections, mechanic parts, rims and track pieces; larger assemblies remain crafting-table recipes. These machines require neither Xenofactions nor RF power. See the [machine guide](docs/configuration.md#vehicle-steel-production-and-casting).
- **Industrialized pack support:** vehicle/weapon recipes accept external materials while MCHeli's synthetic steel, aluminum, plastic, rubber, uranium and armor substitutes remain private to MCHeli. With HBM or Ragex's Nuclear Tech fork, MCHeli aluminum, steel and depleted-uranium production are disabled; the foundry accepts external steel for vehicle components. Other vanilla fallback and coal-fuel recipes remain available. Native petroleum containers provide bulk fuel for cans and finite gas-pump vehicles; identical cans stack to 16. See the [resource and fuel rules](docs/configuration.md#resource-and-fuel-compatibility).
- **Server-owner flexibility:** placement restrictions, terrain damage, collision damage, recipes, command permissions, creative-tab icons, speed multipliers, infinite ammo/fuel, and compatibility lists are exposed through configuration.

### Camera, controls, HUD, and interface

- **Pilot usability:** new-flight planes can use a modern third-person chase camera, improved freelook behavior, held look-ahead, new rack controls, submarine depth controls, and updated mouse/flight-sim control options. Aircraft follow-camera improvements and mouse-aim controls are currently in development and under active refinement; they are configurable, disabled by default where appropriate, and documented with their current limitations.
- **New HUD systems:** opted-in aircraft expose compact pilot telemetry, throttle/engine indicators, altitude/speed readouts, flight-state warnings, hover-assist state, damage readouts, and weapon/ammunition displays while preserving legacy HUD definitions for existing content.

For a detailed project-wide audit of Overdrive-only systems, see [Overdrive Feature Overview](docs/overdrive-features.md).

## Requirements and compatibility

| Requirement | Details |
| --- | --- |
| Minecraft | 1.7.10 only |
| Mod loader | Minecraft Forge 1.7.10; build script uses `1.7.10-10.13.4.1614-1.7.10` |
| Java | Java 25 for the Gradle build, Java 8 for Minecraft |
| UniMixins | UniMixins 0.3.1 is a required external runtime dependency on clients and servers |
| Client | Required for players connecting to servers that use the mod |
| Server | Install on dedicated servers that need MCHeli entities, recipes, commands, and configuration |
| Asset pack | Required for actual vehicles/weapons/content beyond the registered core items; assets are read from `assets/mcheli/...` in the mod jar or from `mods/mcheli/` in the development run directory |

The Forge metadata marks the mod as client-required and server-optional, but multiplayer worlds that spawn or simulate MCHeli vehicles should run the mod on the server and all participating clients.

## Installation

### Single-player or client

1. Install Minecraft Forge for Minecraft 1.7.10.
2. Place UniMixins 0.3.1 and the built MC Helicopter Overdrive+ jar in `.minecraft/mods/`.
3. Install the matching MCHeli asset/content pack so the folder structure includes `assets/mcheli/` content such as `helicopters`, `planes`, `ships`, `tanks`, `vehicles`, `weapons`, `hud`, `models`, `textures`, `sounds`, `item`, and `throwable` where applicable.
4. Start the game once to generate `.minecraft/config/mcheli.cfg`.
5. Adjust configuration options as needed, then restart or use `/mcheli reconfig` for server-side config reloads.

### Dedicated server

1. Install Forge 1.7.10 on the server.
2. Place UniMixins 0.3.1, the mod jar, and the matching asset/content pack in the server `mods/` directory.
3. Start the server once to generate `config/mcheli.cfg`.
4. Stop the server, edit the configuration, then restart. Some server settings can be reloaded with `/mcheli reconfig`.
5. Ensure every joining client has the same mod and compatible content/assets.

Addon resource-pack registration runs only on Minecraft clients. Dedicated servers load addon
definitions from `mcheli_addons` without attempting to initialize client rendering or resource-pack classes.
Client-player lookup and client-bound packet-queue access are likewise isolated behind the sided proxy;
the shared packet handler can therefore initialize without linking Minecraft client classes on a server.

### Development builds

Use a Java 25 JDK and the checked-in Gradle wrapper. The build uses RetroFuturaGradle for Minecraft 1.7.10.

Development launches also require UniMixins 0.3.1 at
`devmods/+unimixins-all-1.7.10-0.3.1.jar`. The `devmods` directory is the project's established
source for external runtime mod/coremod jars; Gradle supplies the compile-time Mixin API and
generated refmap integration separately. See `devmods/README.md` for the expected layout.

```bash
./gradlew setupDecompWorkspace
./gradlew build
```

Run `./gradlew validateDefinitions` before a release to check built-in weapons and vehicles offline with the Java 8 game parsers. Definitions rejected at startup fail the scan. Unsupported legacy directives, reload checks, and offline asset and item reference checks report warnings. This standalone task runs without launching Minecraft or registering mod items.

Set `mod_version` in `version.properties` to change the release version. For example, `mod_version=2.2.3` produces `build/libs/MCHeliOverdrive-2.2.3.jar`. Gradle uses that same value in the mod metadata and leaves the file untouched. Use the same version for the Git tag when publishing a release.

For development asset testing, the build/run setup expects assets in `build/run/mods/mcheli/` with the same structure used by normal MCHeli installations.

### Vehicle development toolkit

Variant creation, definition synchronization and recipes with a vehicle target require the Gradle development setup above. Dry runs and apply operations validate the proposed definition in memory before reporting success or writing files.

The repository research directory is the standard location for future vehicle production work:

- `research/vehicles/vehicle_references-v3.json` is the default vehicle research database.
- `research/vehicles/vehicle_roster.csv` is the tracked vehicle roster.
- `research/blueprints/<internal_id>/blueprints.json` is the reconciled manifest for one vehicle.
- `reference-package.json` is the recipe-compatible package.
- `sheet-regions.json` identifies selected multi-view panels and their calibration evidence.
- `production-recipe.json` is the vehicle reconstruction recipe or review plan.

Approved redistributable reference images may be tracked under the vehicle blueprint directory. Unknown-license, restricted, or external-only originals remain in the external workspace and are identified by source URLs and stable reference IDs. Caches and intermediate processing are excluded from Git.

Before choosing a base model or editing a definition, research the exact variant using the [mandatory vehicle research standards](AGENTS.md#mandatory-vehicle-research-standards). Use documented real-world specifications first and consult War Thunder Wiki only as a secondary reference when reliable real-world information is unavailable. Keep concise source comments beside significant researched settings, label estimates and gameplay abstractions, and use the established units and conventions in the [vehicle configuration reference](docs/vehicle-config-reference.md).

Run `python tools/mcho.py --help` from the repository root with Python 3.10 or newer. Indexing, geometry editing, and asset export use the Python standard library. Install Pillow from `tools/requirements-dev.txt` for atlas alpha inspection, previews, and PNG icon generation. Previews and icons also use Blender 3.0 or newer. Put Blender on `PATH`, set `MCHO_BLENDER`, or pass `--blender PATH`.

| Command | Purpose |
| --- | --- |
| `index`, `find QUERY` | Refresh the incremental index and search by vehicle ID, display name, `--family`, `--platform`, `--asset`, or `--object` substring. Use `--uses` to find shared asset users, `--unregistered` to search standalone vehicle MQOs, and `--json --details` for full model metadata. |
| `objects VEHICLE` | List body MQO objects, bounds, face and vertex counts, and materials. Use an MQO path to inspect a separate part, interior, or LOD. Add `--json` for numeric bounds. |
| `inspect VEHICLE`, `audit VEHICLE`, `audit --all` | Check geometry, model and texture references, animation groups, and neutral running gear. Use `--family` with `--all`, or supply `--dimensions X Y Z`, `--ground-y Y`, or an explicit compatible `--reference VEHICLE` for comparisons. |
| `edit VEHICLE OPERATION --object NAME` | Use `extract`, `rename`, `merge`, `transform`, `mirror`, `weld`, `simplify`, or `uv`. Repeat `--object` for multiple selections. |
| `construct --spec FILE --name OBJECT --output FILE` | Build from explicit reference-derived profiles using `extrude`, `loft`, `surface`, `bevel`, `wheel`, or `track`. |
| `copy-component --source VEHICLE --target VEHICLE --object NAME` | Copy exact geometry and UVs, place it with `--under '$body'`, or explicitly replace a target object with `--replace-object`. |
| `create-variant --base VEHICLE --name NEW_ID` | Copy the configured model assets, definition, atlas, and available PNG icon to a new ID. Retain compatible shared parts and carry over seats, cameras, and animation configuration. |
| `vehicle-recipe --spec FILE [--references JSON]` | Plan a complete, ordered vehicle assembly recipe without changing donor assets. Add `--apply` only to commit new or generated asset destinations. |
| `research-merge --database JSON --patch JSON` | Dry-run a merge of incremental research records into an external master reference database. Repeat `--patch` for additional patch files; add `--apply` to update the master. |
| `blueprint acquire/import/select/process/status` | Search public reference APIs by exact database designation, import attributed local images, assign and process views, and track coverage under the external Blueprint directory. Writes and downloads require `--apply`. |
| `blueprint sheet --vehicle ID --image-id HASH --regions FILE.json` | Split a multi-view sheet into named orthographic regions using the existing manifest and processing pipeline. Region crops, scales, and component semantics remain unverified until independently reviewed. |
| `sync-definition --source VEHICLE --target VEHICLE --key FIELD` | Transfer selected existing TXT fields within one vehicle family. Repeat `--key` for related fields. |
| `render VEHICLE`, `compare ORIGINAL MODIFIED` | Render orthographic front, rear, left, right, top, or three-quarter views using the real MQO geometry. Use `--views all` or a comma-separated selection and an external `--output FILE.png`. |
| `icon VEHICLE` | Render a transparent PNG inventory icon to `--output` or explicitly update the vehicle's existing PNG with `--in-place --apply`. |

Use `python tools/mcho.py COMMAND --help` for arguments. Select vehicles by ID or `family/id` when IDs overlap. Use the exact MQO path to edit a shared model or an external part. Global `--assets PATH` selects a different asset tree and `--cache PATH` selects an external SQLite index. The default index lives under the system temporary directory and updates MQO metadata when file size or timestamps change.

```bash
python tools/mcho.py find --platform t72
python tools/mcho.py objects t55 --object '$body' --section
python tools/mcho.py copy-component --source t55 --target zsu-57-2 --object '$body' --section --replace-object '$body' --output /tmp/guarded-copy.mqo
python tools/mcho.py compare t55 zsu-57-2 --views all --ground --output /tmp/comparison.png
python tools/mcho.py audit zsu-57-2 --reference t55
```

Asset-writing commands display a dry run by default. Add `--apply` to write the plan. New output files refuse existing destinations. Use `--in-place` to deliberately modify the selected target. Component copies between vehicle atlases require `--compatible-uv` when applying. Use `--section` with an exact, quoted `$` marker to select it and the following objects up to the next marker. Resolve compatibility using reference images and the target's geometry and configuration before applying a copy. Use PowerShell single quotes around object names that contain `$`, and choose a temporary directory appropriate to your OS for preview output.

Vehicle previews use the selected local asset tree and the vehicle's own atlas. They use the MQO loader's triangle order, case-insensitive draw sections, and opaque backface culling. Atlas cutouts remain visible as holes. Previews default to the neutral pose. For a full-detail tank with an independent yaw-bearing `weapon0`, use `--gun-pose YAW PITCH` to set main turret traverse and gun elevation in game degrees. Negative pitch raises a forward-facing gun. Supplying an MQO path or an explicit object selection inspects authoring geometry without filtering it through the vehicle's draw bindings. Use `--lod` to inspect an authored distance mesh. Minecraft is required to verify active pack overrides, live animations, recoil, glass depth sorting, and distance transitions.

The audit reports open edges, inconsistent winding, and faces that sample both visible and clear atlas texels. Review these findings against intended openings and glazing. Keep solid UVs inside padded opaque tiles. Use the `framed_panel` construction shape to fit solid panels around moving doors. Supply the `outline`, `opening`, and ordered outline indices in `corners`. Both loops use MQO winding.

For variants, use `--display-name` and optional `--locale ll_CC=Name` entries. Recipes inherit the base vehicle's Drafting Table format and can be replaced with `--recipe` or `--shapeless-recipe`. Supply a revised asset with `--model`, `--texture`, or `--icon`. Tanks and ships can use `--lod-from` for a supplied LOD or `--generate-lod` for a simplified neutral-pose starting point. Compare its silhouette and face count before using it as the final LOD. The runtime still supports 3D icons through the existing `Enable3DItemIcon` setting.

Vehicle assembly recipes use `mcho-vehicle-recipe-v1` JSON. A recipe has a `base` vehicle ID, an optional `target` identity and asset overrides, and an ordered `operations` array. Supported operations reuse the toolkit geometry and MQO functions: `extract`/`replace` copy or replace named objects or `$` sections, `remove` deletes selected objects, `transform`, `mirror`, `merge`, `weld`, `simplify`, and `uv` edit MQO geometry, and `construct` creates `extrude`, `loft`, `bevel`, `surface`, `wheel`, or `track` meshes. Reference operations are `profile`, `attach`, and `align`: they read explicit profile/attachment/alignment data and report missing or unverified input instead of inventing geometry. `component` and `construct` support reusable `detailed_plate`, `recessed_surface`, `curved_surface`, `hatch`, `grille`, `gun_mount`, `suspension`, and existing wheel/track components. A source may be a vehicle ID or an explicit MQO path. Example:

```json
{
  "format": "mcho-vehicle-recipe-v1",
  "base": "valentine_mk_ii",
  "references": "C:/Research/vehicle_references-v2.json",
  "target": {
    "id": "valentine_mk_ii_recipe_demo",
    "display_name": "Valentine Mk II Recipe Demo",
    "reference": "valentine_mk_ii"
  },
  "operations": [
    {"op": "replace", "source": "valentine_mk_ix", "object": "$turret", "with": "$turret"}
  ]
}
```

This is a structural example, not a historically verified turret interchange: both vehicle IDs and their `$turret` objects resolve in the toolkit, but verify model fit and historical compatibility before applying a real assembly. Every named source and destination object must resolve; an empty or unresolved replacement source is rejected. Generated models are checked against inherited animation, weapon-assembly, and component references; removing a required group fails the plan. The dry-run report lists removed, added, replaced, and preserved model groups. Copies are made into the target model, leaving the donor untouched. Pass `--references vehicle_references-v2.json` to report historical hull and complete assembled dimensions; null or omitted measurements are labeled unverified. The planner is dry-run by default. `--apply` commits only the generated target assets. Standalone recipes use `--output model.mqo`; target recipes use the existing variant planner to create definitions, textures, icons, and optional LOD assets.

Research database updates use `research-merge` and accept the Research directory's array-of-records patch format:

```powershell
$research = "C:\path\to\MCHeli-Overdrive\Research"
python tools/mcho.py research-merge --database "$research\vehicle_references-v2.json" --patch "$research\vehicle_references_patch_001.json"
python tools/mcho.py research-merge --database "$research\vehicle_references-v2.json" --patch "$research\vehicle_references_patch_001.json" --apply
```

The database must be outside the repository. The command matches exact `internal_id` values, rejects duplicate IDs and incompatible schemas, promotes researched records out of the unresearched list, and refreshes the database coverage counts. Existing populated facts are retained; null patch values do not erase data, and an unresearched `pending_review` eligibility marker is replaced with the patch's researched status. List-valued sources and references are combined, and conflicting measurements are reported with their source attribution. The dry run reports identified-record coverage and missing research fields for each patched record. No database changes are written without `--apply`.

#### Vehicle photo reference acquisition

Use attached or local photographs first. When a repair needs a missing view or detail, use the [local Vehicle RefKit](tools/vehicle-refkit/README.md) to acquire candidate images from permitted public HTTPS photo pages or direct image URLs. It uses a headless Playwright Chromium subprocess with its own browser installation and no personal profile.

From the repository root, open PowerShell with Python 3.11 or later on `PATH`. Run setup once to create the virtual environment, install Chromium, and run the offline smoke test.

```powershell
Set-Location tools/vehicle-refkit
powershell -ExecutionPolicy Bypass -File .\setup.ps1
```

For each vehicle, use [the example manifest](tools/vehicle-refkit/manifest.example.json) to create `research/blueprints/<internal_id>/refkit-sources.json`. Specify the exact variant in `vehicle`, each source `url`, the desired `view`, and an optional gallery `selector`. Include the creator, known rights, and notes about variant, restoration, or modernization when relevant. Pick views based on the detail that needs repair.

From `tools/vehicle-refkit`, replace the vehicle ID and variant in this example. Keep the same `--root` for acquisition, sheets, and reports.

```powershell
$ref = '.\.venv\Scripts\python.exe'
$library = '.\Vehicle References'
$manifest = '..\..\research\blueprints\your_vehicle_id\refkit-sources.json'
& $ref vehicle_refkit.py run --root $library --manifest $manifest
& $ref vehicle_refkit.py sheets --root $library --vehicle 'Exact variant'
& $ref vehicle_refkit.py report --root $library
```

Use the numbered contact sheets under `review/` to find candidates in `index.json`, then open the relevant full-resolution files under `references/` in a local image viewer. Record the image ID, source, verified variant and view, visible detail, and remaining uncertainty. Keep the virtual environment, Chromium, original photos, and generated catalog and sheets in their Git-ignored local folders. Obtain permission before embedding or redistributing photos. If a site blocks retrieval, continue with available references or use another permitted source for the specific missing detail. Follow the [vehicle photo repair guidelines](AGENTS.md#vehicle-photo-references-and-repairs).

#### Blueprint acquisition and review

Blueprint acquisition uses the exact database `internal_id`, historical designation, and optional variant aliases. Commons and Internet Archive supply drawing candidates through their public APIs. Add `--source source-pages` to check catalogued drawing URLs and supported public source pages. Front, rear, side, and overhead candidates rank ahead of ambiguous results. Use imported photographs to identify components and distinguish variants.

Use an external blueprint root for cached originals and processed images. Sources with unknown rights retain their URLs and attribution in the catalog. The toolkit records unavailable links, rejects corrupt, undersized, and duplicate images, and reuses the search cache for the same vehicle and provider selection. Use `--refresh` after a source recovers or to repeat a search. Use `--apply` to cache search results, download images, or write processing and catalog updates.

```powershell
$blueprints = "C:\path\to\Research\Blueprints"
$database = "C:\path\to\Research\vehicle_references-v3.json"
python tools/mcho.py blueprint batch valentine_archer valentine_mk_ix --database $database --root $blueprints --source source-pages --apply
python tools/mcho.py blueprint status --vehicle valentine_archer
python tools/mcho.py blueprint import --vehicle valentine_archer --database $database --root $blueprints --image "C:\reference\archer-drawing.jpg" --source-url "https://example.org/reference" --attribution "Collection / creator" --image-type drawing --view left --apply
```

Use `select --image-id HASH --view VIEW --image-type drawing` after inspecting the original, or pass a crop to `process`. Use `sheet --regions FILE.json` for multiple views from one drawing. A sheet region may include `calibration` with `axis` and `pixels`. For a single view, supply `--calibration-pixels` and `--calibration-axis`. Trimmed bounds provide a provisional scale. A manual pixel span needs a source review before it counts as verified coverage.

After independently reviewing the exact variant, orthographic view, and dimension endpoints, record the evidence with `process --verification-note` and an explicit crop and measured span. For a sheet, use `verification_note` on the reviewed regions. Verified front, rear, overhead, and at least one side view satisfy acquisition coverage. Identical processing inputs reuse the previous panels. Different crops and calibration inputs produce distinct panel records.

Run `blueprint package` to update recipe metadata while preserving reviewed profiles, attachments, and constraints. A recipe can pass `reference` and `reference_profiles` to a `construct` operation for one `extrude` profile or matching `loft` sections. Each profile needs `verification_status: "verified"`, `units: "model_m"`, three-dimensional `points`, and the `image_hash_sha256` and `panel_key` of its verified source panel in the same variant package. The recipe converts those points to MQO units. Other construction parameters use MQO units. Check donor compatibility, named groups, UVs, and component fit before export. A `review_required` recipe reports missing evidence and neutral assembled dimensions.

Run `silhouette-comparison VEHICLE --reference VIEW=PATH --output FILE.png` for front, rear, left, right, and overhead views. Supply `--scale VIEW=PIXELS_PER_METER` for a common-scale comparison with a measured crop. Without a scale the tool fits each panel independently. Vehicle IDs include the configured neutral crawler paths and external parts. For the Archer pilot, use the [source-sheet regions](research/blueprints/valentine_archer/sheet-regions.json) and [review recipe](research/blueprints/valentine_archer/production-recipe.json).

`construct` accepts a JSON object containing `shape` and keyword `parameters` for the matching function in [geometry.py](tools/mcho_toolkit/geometry.py). Optional `offsets` place repeated copies and `uv` takes `axes` and an atlas `region`. For example, an extrusion uses `{"shape":"extrude","parameters":{"profile":[[0,0,0],[20,0,0],[20,8,0],[0,8,0]],"offset":[0,0,5]}}`. Geometry operations use source MQO units, with 100 units per Minecraft block, Y up, and the MCHeli triangle winding. Rotations are in degrees. Simplification removes redundant planar triangle fans and preserves corners and UV seams.

Vehicle previews bind the configured atlas and include shared models, supported external parts, and neutral crawler links. Use `--untextured` to examine form, `--texture` to select an alternate PNG, `--lod` for a dedicated LOD, or `--object` to isolate geometry. Comparisons use the same camera frame, scale, and lighting. `--reference-overlay VIEW=PATH` blends a catalogued orthographic reference into a matching preview tile; it is a visual review aid, not proof of model identity or scale. `--ground` draws a plane at the lowest displayed point by default. Supply `--ground-y` for a known plane at a specific renderer-local height.

Inspection reports errors separately from items that need review, such as coincident faces, UV wrapping, polygon count, and possible contact issues. Ground checks use static running gear relative to the render origin. Verify contact, suspension, animated pivots, and occupied camera views in Minecraft. The editor supports text MQO and preserves untouched chunks. The game skips n-gons, and binary MQO, OBJ, and TCN geometry must be converted before editing with the toolkit. See the [Metasequoia specification](https://www.metaseq.net/en/format.html) and the [mandatory modeling standards](AGENTS.md#vehicle-modeling-standards).

## Basic usage

1. Open the MCHeli creative tabs (`MCHeliO Item`, `MCHeliO Helicopters`, `MCHeliO Planes`, `MCHeliO Ships`, `MCHeliO Tanks`, `MCHeliO Vehicles`, and `MCHeliO Recipe Items`).
2. Place or craft a **Drafting Table** to access recipes when recipes are enabled.
3. Use vehicle item icons to place vehicles; those icons render the loaded 3D vehicle model in inventories, held views, and dropped item form. Creative-mode players place all non-UAV vehicles instantly after the normal placement checks. In Survival, turret items remain instant while other vehicles use the configured hold-to-deploy delay. If `PlaceableOnSpongeOnly` is enabled, vehicles must be placed on sponge blocks.
4. Enter vehicles, use the configured movement/weapon keys, and refuel/repair according to the content pack's vehicle definitions.
5. Server operators can use `/mcheli list` to discover available administrative subcommands.

### Remote vehicle control

Right-click an unoccupied vehicle you own with a **Drone Conversion Module**. Right-click the vehicle with a **Handheld RC Controller** to pair it, then right-click in the air to see its health, fuel, and control options. Sneak-right-click the vehicle with the controller to recover the module. Both items are craftable at a vanilla crafting table. Pair the controller again if you redeploy the vehicle from an item.

To deploy an inventory drone, aim at a clear solid surface within five blocks and open the **Handheld RC Controller** with the remote control key. Select a small UAV from your inventory and click **Deploy drone**. A successful deployment spends one drone item and pairs and connects the controller to the new UAV. Land and disconnect before sneak-right-clicking a recoverable UAV with its paired controller and a free inventory slot.

Use **Remote Vehicle Control** (backslash by default) from the AH-64E gunner seat while another player pilots. The console lists your nearby UAVs and converted vehicles, plus dedicated UAVs whose online owners share your scoreboard team.

Select **Take remote control** to switch to the vehicle camera and use its pilot controls. Press **Vehicle Exit** (Y by default) to return to your original view. Links require an unoccupied control station and a tracked vehicle in the same dimension. The server's `RemoteControlRange` setting defaults to 64 blocks and accepts 8–128.

See the extended documentation for step-by-step guides:

- [Getting Started Guide](docs/getting-started.md)
- [Overdrive Feature Overview](docs/overdrive-features.md)
- [Configuration Reference](docs/configuration.md)
- [Command and Permission Reference](docs/commands.md)
- [Server Administration Guide](docs/server-administration.md)
- [Documentation Audit Notes](docs/documentation-audit.md)

## Configuration overview

The mod writes `config/mcheli.cfg` on startup. Important options include:

- `EnableCommand` - enables or disables `/mcheli` subcommands.
- `PlaceableOnSpongeOnly` - restricts vehicle placement to sponge blocks.
- `Explosion_DestroyBlock`, `Explosion_FlamingBlock`, and `Collision_DestroyBlock` - control world damage behavior.
- `InfinityAmmo` and `InfinityFuel` - enable unlimited ammunition/fuel globally.
- `AllHeliSpeed`, `AllPlaneSpeed`, `AllShipSpeed`, and `AllTankSpeed` - global speed multipliers/clamps.
- `EnableAircraftLODRender`, `AircraftLODStartDistance`, and `AircraftLODFarDistance` - control long-distance vehicle model rendering.
- `Override3DItemIcon` - globally disables 3D vehicle item icons when set to `true`; `false` allows per-vehicle 3D item icon settings.
- `Heli3DItemIconScale`, `Plane3DItemIconScale`, `Ship3DItemIconScale`, `Tank3DItemIconScale`, and `Turret3DItemIconScale` - global scale multipliers for 3D item icons by vehicle type. Vehicle item models are queued, compiled into display-list chunks, and cached after first render to reduce inventory and held-item lag without compiling every visible creative-tab model or full vehicle mesh in one frame.
- `MultiThreadedModelLoading` - toggles threaded model loading on the client.
- `CommandPermission` entries - grant specific `/mcheli` subcommands to named non-operator players.
- `Key*` entries - default key and mouse bindings for MCHeli controls.

For every documented option and default value found in source, see [docs/configuration.md](docs/configuration.md).

## Commands

All commands use the `/mcheli` root command and can be disabled globally with `EnableCommand = false`.

Common examples:

```text
/mcheli list
/mcheli reconfig
/mcheli status entity 5
/mcheli showboundingbox true
/mcheli enablenukes false
/mcheli title 5 2 {"text":"Mission start"}
```

Operators can use all subcommands. Non-operators need matching `CommandPermission` entries in `mcheli.cfg`. `/mcheli enablenukes` reports usage plus the current status when run without an argument; changing it broadcasts a colored `ENABLED`/`DISABLED` status and plays the Wither spawn sound. See [docs/commands.md](docs/commands.md) for syntax, examples, and permission configuration.

## Fixed-wing flight-model tuning

Realistic fixed-wing aircraft use data-driven stall, speed, throttle, and pitch-protection values. See [docs/flight-model.md](docs/flight-model.md) for the idle-throttle nose-up limiter (`NewFlightIdleNoseUpLimit`) and related tuning guidance for preventing zero-throttle vertical pitch exploits.

## Troubleshooting

### Vehicles, models, textures, or sounds are missing

Verify that the MCHeli asset/content pack is installed with the expected `assets/mcheli/` structure. The code loads definitions from folders such as `assets/mcheli/helicopters`, `assets/mcheli/planes`, `assets/mcheli/ships`, `assets/mcheli/tanks`, `assets/mcheli/vehicles`, `assets/mcheli/weapons`, `assets/mcheli/hud`, `assets/mcheli/item`, and `assets/mcheli/throwable`.

### The config did not change in-game

Restart the game/server after editing `mcheli.cfg`, or use `/mcheli reconfig` for server-side reloadable settings. Client keybind changes may require reopening the game or reloading the client-side config.

### Commands say I do not have permission

Use an operator account or add `CommandPermission = commandName:PlayerName` entries to `mcheli.cfg`, then reload/restart. Permissions are per subcommand, not for the whole `/mcheli` tree.

### A build fails in a clean environment

Use the JDK and wrapper listed under Development builds, run `./gradlew setupDecompWorkspace`, and ensure the dependency repositories are reachable.

## Resources

- CurseForge/update page from mod metadata: <https://www.curseforge.com/minecraft/mc-mods/mcheli-overdrive-loader-mod>
- Project website from mod metadata: <https://ragexprince.wordpress.com/>
- Original derivative source noted by the previous README: <https://github.com/RagexPrince683/MCH-defaultmaster>
- Current repository: this checkout (`MCH-mocmaster`)

If this project has an official Discord, Modrinth page, wiki, or current GitHub remote, add those URLs here once confirmed.

## Screenshots

Screenshots are not currently stored in this repository. Suggested screenshot topics for later documentation updates:

- Vehicle selection in creative tabs
- Drafting Table recipe screen
- Aircraft HUD in flight
- Server/admin command examples

## FAQ

### Is this the original MC Helicopter mod?

No. It is a fork/overhaul derived from the MCHeli code lineage, with additional systems and compatibility work.

### Does it work on modern Minecraft versions?

No. The current codebase targets Minecraft 1.7.10.

### Do clients need the mod on multiplayer servers?

Yes. Players need the mod and compatible assets to render and control vehicles correctly. Dedicated servers should also install it to simulate entities, recipes, commands, and config behavior.

### Can I disable terrain damage?

Yes. Start with `Explosion_DestroyBlock = false`, `Collision_DestroyBlock = false`, and related collision/breakable-block options in `config/mcheli.cfg`.

### Where are vehicles defined?

Vehicle and weapon content is data-driven through MCHeli asset folders under `assets/mcheli/`. This repository contains the Java implementation; a matching asset/content pack supplies most vehicle definitions, models, textures, HUDs, and sounds.
