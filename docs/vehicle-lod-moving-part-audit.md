# Vehicle LOD moving-part audit

This audit compares the normal entity renderer, tracked-entity LOD hook, and entity-free snapshot renderer. Snapshot rendering is intentionally limited to separable models; monolithic models retain the safe all-model fallback because named bind-pose groups cannot be excluded.

| Category | Configuration / part list | Normal renderer / state source | Tracked LOD | Snapshot LOD | Action |
|---|---|---|---|---|---|
| All base vehicles | `partWeapon` | `renderWeapon`; weapon-set pose | Existing common-part path | Missing outside tanks | Render bounded generic weapon poses for helicopter, plane, and ship; stationary turrets remain separate |
| All base vehicles | `partRotPart` | `renderRotPart`; throttle/rotation counters | Existing common-part path | Not safely reconstructable from current synchronized state | Intentionally skipped pending an authoritative per-part state source |
| All base vehicles | `hatchList`, `lightHatchList` | `renderHatch`, `renderLightHatch`; entity parts/searchlight | Existing common-part path | Primarily close-range/access or lighting state and not yet authoritative | Intentionally skipped rather than guess state |
| Tanks | track rollers, crawler tracks, wheels | `renderTrackRoller`, `renderCrawlerTrack`, `renderWheel`; synchronized running gear | Working | Working | Preserved unchanged |
| All base vehicles | steering wheel, throttle, camera | `renderSteeringWheel`, `renderThrottle`, `renderCamera`; rider/cockpit input | Existing common-part path | Cockpit-oriented and not meaningful at snapshot distance | Intentionally skipped |
| Planes/ships | `landingGear` | `renderLandingGear`; current/previous gear rotation | Plane gear was missing | Missing | Added shared state overload and snapshot fields |
| All base vehicles | weapon bays, canopy | `renderWeaponBay`, `renderCanopy`; entity `MCH_Parts` | Existing common-part path | Access/cockpit geometry lacks authoritative snapshot state | Intentionally skipped rather than render bind pose |
| Planes | `nozzles` | `MCP_RenderPlane.renderNozzle`; nozzle rotation | Working in `renderBaseVehicle` | Missing | Added state overload and snapshot rendering |
| Planes | `wingList` / pylons | `MCP_RenderPlane.renderWing`; wing rotation | Working in `renderBaseVehicle` | Missing | Added state overload preserving parent-child transforms |
| Planes | `rotorList` / blades | `MCP_RenderPlane.renderRotor`; nozzle parent plus rotor phase | Working in `renderBaseVehicle` | Missing | Added state overload and continuous per-display phase |
| Helicopters | rotor/blades | `MCH_RenderHeli.drawModelBlade`; rotor phase/fold state | Working | Working | Preserved unchanged |
| Ships | nozzles, wings/pylons, rotors/blades | `MCH_RenderShip` plane-like methods; ship rotations | Working in `renderBaseVehicle` | Missing | Added type-safe ship state overloads and snapshot rendering |
| Tanks | category LOD hook | `MCH_RenderTank.renderAircraftLODParts` | Working | Working | Preserved unchanged |
| Stationary turrets | recursive `partList` | `MCH_RenderTurret.drawPart`; aim/weapon indexed state | Working | Missing | Added bounded DFS pose capture and entity-free recursive renderer |

## Snapshot design notes

Plane and ship propeller phase is not interpolated between rate-limited packet angles. Each display advances its own phase every render from the synchronized wrapped per-tick angular change, gently corrects toward each new authoritative phase, and clamps stale extrapolation. A synchronized zero angular change therefore stops the propeller.

Stationary turret part poses are captured and consumed in the same stable configuration-order, depth-first traversal. Recoil/cooldown weapon indexes advance only for type 2 and type 3 parts, matching the normal renderer, while the packet's bounded pose array is keyed by traversal position rather than object identity.

## Transport and render ownership

The server samples its authoritative loaded entity collection once per world sweep. It selects each player's nearest eligible helicopters, planes, ships, tanks and stationary turrets within a three-dimensional radius, then captures/encodes each selected vehicle once for interested observers. UAV/NewUAV exclusions remain unchanged. Discovery never requests an unloaded chunk.

`PacketVehicleLODUpdate` carries ordered additions/changed poses, removals, an initial-reset flag and dimension-scoped snapshot entries. Per-entry cadence and wreck tint extend this new packet; the older snapshot encoding stays intact. Static poses are suppressed between recovery keyframes. Empty heartbeats renew membership. Player/world replacement, dimension changes and disconnects discard obsolete records; initial keyframes retry during the first two seconds. Server shutdown clears observer state.

The client cache is capped at 512 records. Client-thread delivery checks the originating network connection and receiving player/world. Displays interpolate angles and positions using the server-supplied cadence; position discontinuities over 128 blocks snap. A real model actually submitted during the current frame suppresses its matching snapshot by common ID and type. Merely finding an entity in the client world does not suppress the far model. Snapshot-backed far vehicles use the same snapshot renderer on either side of the tracking boundary; vehicles without a snapshot retain the existing tracked LOD fallback. Suppressed records follow the normal render pose for handoff. No client vehicle, inventory, seat, collision or simulation is created.

Tracked model-only LODs and entity-free displays share a late `RenderWorldLastEvent` pass after DH's terrain fade. Models retain true coordinates with an extended projection and reusable color/depth targets, preserving terrain and vehicle self-occlusion beyond the normal far plane. The fragment shader rejects geometry behind copied Minecraft depth and, when available, current DH depth. Composition restores the original framebuffer, sampler bindings and state. Existing weather/optical/thermal visibility math remains local to distant displays; detection thresholds reject subpixel geometry rather than enlarge models. Conservative view culling excludes the ordinary far plane. Smoke tests scene depth with depth writes disabled so translucent quads cannot erase later DH terrain composition.

Observed vehicles retain only their already-loaded current chunks through session-scoped Forge tickets, under `VehicleLODChunkBudget` and Forge's per-dimension ticket depth. This prevents ordinary player chunk unloading from removing a newly distant vehicle from the authoritative snapshot source. Selection, removal and server shutdown own lease cleanup; world unload releases its ticket. Persisted observation tickets are discarded on restart and rebuilt from current observers. A zero budget restores loaded-world-only operation. No saved-world discovery, arbitrary terrain search or full sight-corridor loading is performed.

The existing cache also exposes immutable target views with UUID, interpolated world position and configured body bounds. Client hints never create gameplay entities or combat authority. The server resolves the persistent identity against its loaded entity index, validates acquisition/maintenance and authorizes launches through its lock session. HUD projection and visual target position follow the shared world-space coordinates while ordinary entity tracking changes. Missing server terrain still rejects combat visibility checks.

An unseen snapshot type requests its existing model registration on the render thread, with at most one new type per frame; failed definitions do not block other types. Models reuse their group VBOs. Explicit matrix/color uniforms and linked-program attribute locations support Angelica's emulated state, shader rewriting and dynamic part transforms. Distant turret parts use the registered part/body models without repeating unqualified missing-model lookups each frame. The pass writes the pipeline's first color target; nearby vehicles retain ordinary entity rendering. Depth/color targets resize with the viewport and are released on client-world unload. Uniform locations and small draw buffers are retained. An empty distant-model set does not allocate or composite a target.

DH is optional. `MCH_VehicleLODDhCompat` reads Java 8 Edition's depth texture, projection and conventions without modifying its framebuffer, fog, terrain database or configuration. Unsupported interfaces log once and fail closed for distant rendering. Shader packs still supply later lighting/fog/composite effects; arbitrary packs require acceptance testing. Native OpenGL 2/ARB/EXT framebuffer paths and LWJGL 2 remain; no LWJGL 3 or newer Java runtime is required.

Pending delta delivery coalesces latest poses and removals by vehicle identity behind at most one queued client task. The inbox caps both poses and removals at 512. Extreme membership churn during a stalled client resets membership instead of retaining stale records; unchanged missing members recover through the periodic keyframe. Tracked-render diagnostics report actual uncompressed coordinates.
