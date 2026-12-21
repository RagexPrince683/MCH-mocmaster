# Tank config values

Tanks inherit all shared keys from `base.md` and add track/weight keys. Tank `speed` is multiplied by global `AllTankSpeed` during validation.

Set the shared `LWR = true` option to enable the existing tank laser warning alert sound. Its default is `false`, so `LWR = false`, an invalid value, or an omitted entry disables that sound. LWR detection does not require flares and does not grant or alter flares, chaff, APS, smoke launchers, or the separate `RWRType` radar warning receiver.

## Main gun ammunition

Set `Group = maingun` in the gun's weapon definitions. Group names are case-insensitive and apply within one vehicle. A successful shot blocks the group's ammunition selections for the interval of the round fired and for any reload started by that shot. Each selection has its own ammunition supply. Give independently fired guns distinct group names and keep secondary weapons out of the main gun group. Consecutive entries for the same weapon station still alternate their configured barrels.

## Semitrailers

Back a tractor up to the trailer with the fifth wheel below the kingpin and both vehicles facing the same way. Once parked, right-click the trailer and then the tractor with the Chain item. Right-click either parked vehicle with an unprimed Chain to uncouple. The Freightliner Cascadia and Kenworth T880 use the civilian coupling for the Talbert 55SA. The Oshkosh M1070 uses the HET coupling for the M1000.

Park the cargo vehicle on the ground beyond the loading ramp and have all occupants dismount. Right-click the parked trailer with an empty hand to secure the nearest eligible vehicle. If loading fails, the trailer reports the reason for the nearest staged vehicle. Sneak-right-click with an empty hand to unload. The trailer checks nearby positions for solid ground under the cargo footprint and clearance around the vehicle. The Talbert loads from the front with the tractor disconnected. The M1000 loads from the rear and can stay coupled. Both have a four-block horizontal staging radius. Loading moves the original vehicle onto the deck rack with its inventory, ammunition, fuel, and damage state. An unavailable saved cargo entity reserves its slot. Sneak-right-click the parked trailer to clear that reservation if the cargo cannot be recovered.

| Key | Fields | Purpose |
| --- | --- | --- |
| `FifthWheel` | coupling group, X, Y, Z | Tractor hitch in model-local blocks. |
| `TrailerKingpin` | coupling group, X, Y, Z | Trailer pin in model-local blocks. The group must match the tractor. |
| `TrailerAxle` | axle group Z, tire radius | Use the axle-group center for articulation. The radius sizes the tread probes and tire clearance checks. Both values are in blocks. |
| `SetWheelPos` | half-track, tread Y, axle Z positions | Give each axle row in model-local blocks. The runtime mirrors X and samples block collision surfaces beneath both sides. `AddPartWheel` and `PartWheelRot` control rendered wheels. |
| `TrailerCargo` | width, length, height, class | Maximum load envelope in blocks. `civilian` accepts ground vehicles in category `C`, including qualifying construction equipment. `tank` accepts `WeightType = Tank`. Hull bounds, running gear, and configured crawler paths define the envelope. Track shoes may overhang the deck within the configured support width. |
| `MaximumExternalPayloadCapacity` | pounds | Maximum loaded vehicle weight. Uses the cargo vehicle's existing `Weight`. |
| `AddRack` | standard rack fields | Define one rack. Put its position at the center of the usable deck surface. The entry coordinates describe the ground staging point. Range is horizontal, with a separate vertical allowance for loading on uneven ground. |
| `StepHeight` | blocks | Fifth-wheel tractors use a minimum of `1.0`. |

A passive trailer definition uses `CanRide = false`, one placeholder `AddSeat` required by the common vehicle loader, and body `BoundingBox` entries. Use `AddPartSlideCanopy` for the landing supports and `AddPartHatch` for the loading ramps. Both entries are optional. Lifting the supports and stowing the ramps clears the trailer for travel. Pitch and roll follow terrain sampled across the axle rows, with the kingpin anchored to the tractor. The trailer can try a raised pose at a one-block ledge and keep higher axle support over a shallow trench. Frame and cargo clearance still limit travel through obstructions and under low ceilings.

## Tank-only keys

| Key | Type/range | Default | Notes |
|---|---:|---:|---|
| `SharedModel` | model filename stem | unset | Loads a shared MQO from `models/tanks` and combines it with the vehicle's own MQO. Leading unprefixed objects in the vehicle file join the shared `$body`. Subsequent `$` sections define variant-only moving parts and must have unique names. Both mesh files use the vehicle's texture atlas. |
| `WeightType` | enum `normal`, `car`, `tank` | `normal` / 0 | Parser maps `car` to 1 and `tank` to 2; any other text is 0. |
| `CivilianCarGrip` | boolean | `false` | Explicit civilian passenger-car grip and steering opt-in, independent of `WeightType` and `Category`. |
| `CivilianCarDrivetrain` | boolean | `false` | Explicit passenger-car engine, automatic gears, longitudinal slip, and separate service/handbrake opt-in. Independent of grip, weight, category and `DriveType`. |
| `CarThrottleResponse` | float[0.05..1], fraction/tick | 0.25 | Pedal and released drive demand approach the target at 20 Hz; does not set body speed. |
| `CarIdleRPM` | float[500..2000], RPM | 800 | Running idle and launch clutch/converter RPM floor. |
| `CarRedlineRPM` | float[3000..12000], RPM | 6500 | Engine ceiling, gear speed ranges, shift thresholds and wheel-speed fuel cut. |
| `CarForwardGears` | integer[1..8] | 5 | Ratio list must have exactly this many descending entries. |
| `CarGearRatios` | comma-separated float[0.2..6], strictly descending | generated | First through top gear. Invalid/count-mismatched lists use geometric gameplay ratios from 3.5 to 0.77; one gear uses 1.0. |
| `CarReverseGearRatio` | float[0.2..6] | 3.2 | Positive reverse ratio; selected direction supplies the sign. |
| `CarFinalDrive` | float[1..8] | 4.0 | Multiplies wheel demand and wheel-to-engine RPM coupling. |
| `CarWheelRadius` | float[0.2..0.6], metres | 0.32 | Nominal driven tire radius for RPM/gearing, independent of grip metadata and visual scale. Unverified radii are gameplay tuning. |
| `CarDriveForce` | float[0.0001..0.02], blocks/tick² per unit overall ratio | 0.0015 | Peak normalized drive demand before gearing, throttle, torque curve, shift reduction and fuel cut. Gameplay tuning, not newtons or measured engine torque. |
| `CarDrag` | float[0.00001..0.1], inverse blocks | 0.0015 | Quadratic horizontal deceleration coefficient; replaces `MotionFactor` in this engine path. |
| `CarLongitudinalGrip` | float[0.005..0.24], blocks/tick² | 0.03 | Full-wheel-set traction budget, apportioned by support after reserving existing lateral grip; does not change steering/suspension. |
| `CarShiftTicks` | integer[1..40], ticks | 8 | Ratio/RPM blend and reduced drive torque during a shift; default 0.4 s. Retains vehicle momentum. |
| `CarServiceBrake` | float[0.001..0.5], blocks/tick² equivalent wheel torque | 0.025 | S demand distributed across all configured wheels; body deceleration is contact/traction limited. |
| `CarHandbrake` | float[0.001..0.5], blocks/tick² equivalent wheel torque | 0.015 | Separate rear-axle brake demand while Space is held, including at rest. |
| `DriveType` | enum `FWD`, `RWD`, `AWD` | unset | Front, rear, or both axles supply drive torque/traction. Case-insensitive; unset/invalid keeps legacy thrust without `CivilianCarDrivetrain`, or uses axle-neutral propulsion with it. |
| `CivilianCarReverseSpeed` | float[0..4], blocks/tick | 0 | Explicit civilian reverse-control opt-in, independent of grip/weight/category. Positive values cap powered backward horizontal movement. Zero, omitted, malformed, NaN or infinity preserves legacy behavior. Finite values are clamped to the range. |
| `EnableBrakeLights` | boolean | `false` | Enables brake-light rendering for this vehicle. This is an independent opt-in and does not infer a civilian car from `CivilianCarGrip`, weight, or category. |
| `FrontTireSize` | metric radial size, e.g. `225/50R16`, `265/35ZR19`, or `175R14` | unset | Optional front tire dimensions for opted-in civilian cars. Unset/invalid sizes use neutral tuning. |
| `RearTireSize` | same format as `FrontTireSize` | unset | Optional rear tire dimensions, independent of the front. |
| `CarLateralGrip` | float[0..0.25], blocks/tick² | 0.12 | Server sideways correction limit for opted-in cars; wheel contact scales it. `0` disables lateral grip and its steering coupling. With `DriveType`, lateral demand also reduces available propulsion; propulsion never reduces the existing lateral correction. |
| `CarMinimumSteering` | float[0..10], degrees/tick | 0 | Optional contact-scaled lower bound on steering yaw authority at speed. Unlike `CarLateralGrip`, it turns the body but does not add sideways force, so excess demand produces understeer. |
| `SuspensionSpring` | float[0..0.25], blocks/tick² across full travel | 0.055 | Spring acceleration span around a gravity preload at half travel. Positive values balance the actual downward load with complete support; `0` disables the spring/preload. Used only when `CivilianCarGrip = true`; it is not derived from `Weight`. |
| `SuspensionCompressionDamping` | float[0..0.25], acceleration per block/tick of compression speed | 0.035 | Shock damping while a supported wheel moves upward into the body. |
| `SuspensionReboundDamping` | float[0..0.25], acceleration per block/tick of rebound speed | 0.050 | Shock damping while a supported wheel extends; the higher default settles the body after a bump. |
| `SuspensionTravel` | float[0.05..1.5], blocks | 0.45 | Vertical collision-shape sweep available to each wheel. |
| `SuspensionTireSize` | radius [0.1..3], width [0.05..3], model blocks | unset | Uses measured tire geometry with `CivilianCarGrip`. `SetWheelPos` Y becomes the neutral tread bottom. |
| `SuspensionChassisFloor` | local Y in model blocks | unset | Lower face of the central movement collider on the measured tire path, bounded by the existing collider's floor and top. |
| `CarGripDiagnostics` | boolean | `false` | Opt-in per-tick server diagnostics in `logs/car-tire-grip.csv`, separate from console output. |
| `WeightedCenterZ` | float[-1000..1000], local blocks | 0 | Fore/aft center of mass relative to the vehicle origin; positive is toward the +Z/front axle. For opted-in civilian cars settling on narrow support, a center beyond the present wheel contact footprint (or body contact if no wheel reaches ground) makes the body tip. |
| `TrackArmorThickness` | int[1..1000000], mm | unset | Per-side HP for a track pair generated from `AddTrackHitBox` at one HP per millimeter. |
| `TrackMaxHP` | int[1..1000000] | 100 | Legacy per-side HP for paired hitboxes without `TrackArmorThickness`. |
| `EnableTurretPop` | boolean | `false` | Ejects a compatible turret when an unprotected ammunition rack causes catastrophic destruction. |
| `AddTrackHitBox` | `x,y,z,width,height[,damageFactor] or x,y,z,width,height,depth,damageFactor` | none; depth = width, damage factor = 1 | Adds a damage volume on one side of the chassis. Six fields retain the legacy width-as-depth format with a damage factor. |

## Tank defaults that differ from base

- Default wheel contact points are `(±1.5, -0.24, z=2/-2)` pairs generated by `getDefaultWheelList`.
- Default `SoundRange = 50`.
- Default `RotorSpeed = 47.94` for compatible wheel/roller visuals.
- Default `camerazoom = 8`.
- HUD defaults are `tank`, `tank`, then `gunner`.

## Practical tuning

Civilian grip uses current wheel contact for longitudinal and lateral traction and steering. Tire size
metadata changes lateral damping response by at most ±5%. The measured tire footprint determines
where a wheel can make contact. See [car tire grip](../car-tire-grip.md) for tire force and diagnostics.

### Civilian car drivetrain

`CivilianCarDrivetrain = true` selects the server engine/transmission and longitudinal wheel state.
All 23 supported passenger definitions explicitly configure these fields in the authoritative
`src/main/resources/assets/mcheli/tanks/` assets. The deprecated `configreference` directory is not
used. Published gearing and gameplay tuning are distinguished in each asset and the
[car inventory](../car-tire-grip.md#bundled-drivetrain-values-and-speed-audit).

Malformed/nonfinite scalar settings use the defaults above; finite values clamp to their ranges
(integer settings truncate). Invalid, non-descending or count-mismatched ratio lists use generated
ratios. Removed fields restore defaults on reload. Omission preserves the legacy engine/brake path
and independent grip, reverse, axle and lamp opt-ins.

W supplies throttle: `throttle += (pedal-throttle)*CarThrottleResponse` each tick. Release decays
remaining drive demand through the same response. S cuts forward drive and service-brakes forward
motion, selecting reverse only after four consecutive ticks below 0.025 blocks/tick longitudinal
and 0.06 blocks/tick horizontal speed (1.8 and 4.32 km/h). W brakes backward motion before selecting
forward. W+S combines throttle and service braking without requesting reverse. Space supplies rear
brake torque while held and keeps both pedals available. Brakes oppose wheel rotation even at rest;
combined pedals cannot brake the body through zero into opposite travel. S and Space still illuminate
opted-in lamps, including S in reverse. Pilot/control loss, GUI entry, fuel loss and shutdown release inputs.

For ratio `G`, final drive `F`, tire radius `r`, and wheel surface speed `v`,
`wheelRPM = abs(v)*1200*G*F/(2*pi*r)`. A gear's nominal redline road speed is
`CarRedlineRPM*2*pi*r/(1200*G*F)`. Each descending ratio therefore supplies less wheel torque and
a higher speed range. `Speed` does not define gear bands or supply thrust. With W and neither brake
held, road RPM upshifts at 88% of redline; it downshifts below 30% only if the preceding gear would
remain below 70%. The box returns to first near rest. Road RPM chooses gears so stationary burnouts
and airborne spin do not race through the transmission.

A shift changes the active gear immediately, blends the previous ratio into the new ratio over
`CarShiftTicks`, and recovers drive torque from 25% toward full. It never writes body velocity.
Engine RPM follows the blended ratio and powered-wheel surface speed, smoothed by 0.3/tick.
A gameplay slipping launch clutch/converter supplies a floor
`idle+(redline-idle)*throttle*0.4`, so RPM responds at a stop against brakes. Wheel spin can raise RPM
independently of road speed.

Forward demand is `CarDriveForce*G*F*throttle*torqueCurve*shiftFactor*fuelCut`. The gameplay curve
rises from 0.7 toward 1.0 at half redline, then falls to 0.75 at redline. Wheel-RPM fuel cut tapers from
full at 95% to zero at 103% of redline. Reverse multiplies the same demand by
`-ThrottleUpDown*ThrottleDownFactor/2.4`; existing bundled factors are preserved. The reverse
wheel-speed governor and absolute `CivilianCarReverseSpeed` ceiling remain separate.

`DriveType` selects powered axles; unset/invalid uses all configured wheels equally without assigning
an identity. Axles receive their configured share of engine/service brake demand; Space adds rear
braking. Existing collision support and lateral-first reservation bound road reaction, scaled to
`CarLongitudinalGrip`. Unsupported wheels spin without propelling/braking the body; missing wheels
retain their configured denominator. Excess torque becomes powered-wheel slip. Combined pedals
can create restrained launches/burnouts where torque exceeds available traction and brake torque;
a strong held rear brake can instead lock powered rear wheels.

For an axle with `n` configured wheels out of `T`, inverse gameplay inertia is `k=4*T/n`.
Drive adds `driveDemand*k` to surface speed; braking opposes rotation without reversing it.
Reaction `(wheelSpeed-bodySpeed)/(k+1)` is traction limited, accelerates the body, and subtracts
`reaction*k` from wheel speed. Unused brake torque holds a stopped wheel against road reaction.
Wheel speed remains bounded to ±8 blocks/tick. This is gameplay inertia, not measured differential,
load-transfer or tire dynamics.

After engine/contact force, horizontal drag removes
`CarDrag*horizontalSpeed^2 + 0.00015` blocks/tick of speed; the rolling term requires wheel support.
Drag cannot reverse motion. Bundled coefficients balance sustained drive near 99.8% of the configured
ceiling on a straight, fully supported level road. This is an equation-based tuning target, not an
observed road result; slip, cornering, gradients and contact loss change it. `Speed` is then the final
horizontal safety cap before movement. Opted-in car definitions accept up to 8 blocks/tick; other
tanks retain their 4-block/tick parser limit, independent of key order. `AllTankSpeed` scales the safety
cap; raising it alone cannot add engine power or raise force/drag terminal speed. Retune force/drag/
gearing for another desired road speed. Other tanks retain `MotionFactor`. Client extrapolation uses
car drag between server updates. Gravity, steering, suspension and collision retain their existing paths.

Three existing tank DataWatcher integers synchronize throttle, RPM, gear, brake states, running state,
axle speeds, slip and contact. Existing sound follows smoothed RPM; each axle animates its wheel
surface speed through `PartWheelRot`. Supported powered spin above 0.12 blocks/tick and normalized
slip 0.35 emits restrained smoke; unsupported spin emits none. Bundled car HUDs show the forward
gear or `R` plus RPM, with RPM-driven tachometers. Non-car uses retain throttle needles.
HUD expressions expose `car_drivetrain`, `car_gear`, `car_rpm`, `car_rpm_norm`; string arguments
`CAR_GEAR` (`%s`) and `CAR_RPM` (`%4.0f`) use synchronized server state.

The following `DriveType`-only rules describe the legacy engine path when
`CivilianCarDrivetrain` is omitted/false:

`DriveType = FWD` uses front wheel support; `RWD` uses rear wheel support; `AWD` pools
both axles' available traction without a prescribed torque split. The field enables propulsion
limiting independently of `CivilianCarGrip`; it does not enable suspension, lateral grip, or steering.
Omit it to retain legacy thrust even on a grip-enabled car. Invalid values also select legacy thrust,
and reload clears a removed field.

The server samples current collision-derived wheel support before adding forward or reverse thrust.
Front/rear membership and counts come from the configured mirrored `SetWheelPos` layout, divided at
the midpoint of its minimum/maximum local Z. Positive Z is forward. Missing/dead wheels keep their
configured place in the denominator; a missing driven axle supplies no propulsion.

Added acceleration scales by supported/configured **driven** wheels and is capped by the driven
axles' remaining traction. The gameplay longitudinal budget is 0.24 blocks/tick² for the complete
configured wheel set, apportioned by supported wheel count: a fully supported two-wheel axle on a
four-wheel car supplies 0.12. When civilian lateral grip is active, each driven axle's lateral demand
reserves part of that capacity through a bounded traction ellipse. AWD pools the remaining capacity;
this is a gameplay force budget, not a manufacturer torque split, differential, or load-transfer model.
See [the equations and car audit](../car-tire-grip.md#throttle-and-drivetrain).

No driven contact means no added engine force, including the existing throttle-linked vertical term.
Existing momentum remains subject to normal drag, gravity, collision, and speed limits. Throttle ramp,
braking inputs, gearing, steering, brake lights, and collision are unchanged. Braking is not redistributed
to the driven axle. Reaching a traction limit can lower acceleration or attainable speed without changing
either configured speed ceiling.

When `SuspensionTireSize` is present, the server uses two overlapping tread sections at each
mirrored `SetWheelPos` to approximate its round profile. The tire's lowest point at neutral
ride height is the authored wheel Y. Each tread reads current block collision boxes, including
the distinct surfaces of slabs and stairs. Spring compression and traction use the same accepted
contact, with a small tracking tolerance on the client. At full compression, the tread sections
participate in the compound collision sweep and prevent further penetration.

A tread beyond the bumper can guide pitch during approach. A tread below an unloaded wheel
can guide pitch and roll back toward contact when the other tires or the chassis carry the
vehicle. These samples supply orientation only. A raised move must improve horizontal progress,
clear the swept body and tire volumes, and settle on terrain or within actual tire travel.
The chassis can bear weight temporarily while wheels reach the next tread. The solver tests
diagonal translation and both horizontal axis orders. Chassis tilt remains limited to two
degrees per tick, with clearance checked over the rotation.

A powered car resting on its chassis can request a slow recovery crawl if terrain is close
beneath a driven tire and that drivetrain has lost tire contact. The request uses the usual
collision sweeps and stops when the driven tires regain contact. An unloaded axle in an AWD
drivetrain can reach its rev limit independently while the axle in contact continues to drive.

Civilian powered ground vehicles have an effective `StepHeight` of at least `1.0` block.
Definitions can specify a larger value for more capable vehicles. The step bounds raised
movement and remains separate from each wheel's suspension travel. `DriveType` determines
which supported axles transmit drive torque.

For positive `SuspensionSpring`, each supported wheel contributes its share of the actual
downward load plus the spring and damper response. With full support and chassis clearance,
the equilibrium is at half travel. A tread outside the suspension range contributes no force.
`AddPartWheel` rotates its mesh about the authored hub and matches the nearest physical wheel
in X/Z within 0.85 blocks. Rendered displacement is interpolated compression minus half
travel, applied along world vertical. Clients resample that travel at the displayed server pose.

Definitions without `SuspensionTireSize` keep the legacy box-anchor and tread-sampling behavior.
This includes tracked equipment such as the John Deere 8RX. See the
[civilian suspension authoring standards](../../AGENTS.md#civilian-wheeled-suspension-and-terrain-traversal).

### Legacy military tank controls

Military tracked and wheeled vehicles use the legacy controls unless an explicit civilian option is
authored. W adds forward throttle. S first reduces positive forward throttle by
`0.01 * ThrottleUpDown` per tick, plus `0.02 * ThrottleUpDown` while the synchronized brake
state is active. Once forward throttle is zero, S adds
`0.0025 * ThrottleUpDown * ThrottleDownFactor` to reverse demand when `EnableBack = true`.
Reverse thrust opposes any remaining forward movement, then continues powering backward travel.
Releasing S removes that increment; W drains reverse demand and restores forward throttle.

Reverse demand retains its existing 0.8 decay each tick. The S lamp signal no longer applies the
additional 0.5 brake damping during powered legacy military reverse: S must be held without W,
forward throttle must be zero, and `EnableBack` must be true. Space remains the dedicated brake;
the legacy input handler clears both pedals while Space is held, so it adds no reverse demand and
retains both the 0.8 decay and 0.5 brake damping. S/Space lamp synchronization is unchanged.
The civilian drivetrain, positive `CivilianCarReverseSpeed` exception, and controls explicitly
declared civilian through `CivilianCarGrip` or `Category = C` retain their existing behavior.
`WeightType = Car` does not select civilian controls: military trucks and wheeled armor receive
the legacy fix. External packs need no new option or reverse-factor changes; an unclassified
legacy tank uses the same fix. No civilian engine, gears, grip, or reverse-speed limit is added.

The shared parser clamps `ThrottleUpDown` to `[0, 3]` and `ThrottleDownFactor` to `[0, 10]`.
With sustained S, the legacy demand approaches
`0.0025 * ThrottleUpDown * ThrottleDownFactor / (1 - 0.8)`; it does not grow indefinitely.
Actual movement also depends on ground drag, pitch, collisions, fuel/engine/track state and the
validated `Speed` cap. See the [complete bundled audit](#bundled-tank-definition-audit).

### Civilian car reverse controls

The legacy throttle sequence below applies when `CivilianCarDrivetrain` is omitted/false.
With the new opt-in, the engine/gearing controls above replace that sequence, retaining the same
absolute reverse ceiling and `ThrottleDownFactor` acceleration tuning.

Use `CivilianCarReverseSpeed` for an absolute reverse speed ceiling, and shared
`ThrottleDownFactor` for reverse acceleration. At 20 ticks/second, one block/tick is
72 km/h; this is the conversion used by `MCH_HudShared.getRawSpeedKmh`. For example,
25 km/h is `CivilianCarReverseSpeed = 0.347222`. Do not divide by the existing
`Speed` value. `AllTankSpeed` still scales `Speed`, but does not scale this field;
the effective reverse ceiling is the smaller of those two validated speeds.

The server applies the new ceiling after drag, wheel updates and civilian grip,
immediately before moving. It scales horizontal velocity only when reverse thrust
is active and the velocity points backward relative to the final vehicle heading.
Forward motion while S brakes, unpowered rolling, lateral-only motion and vertical
motion keep their existing handling. Client extrapolation uses the same clamp;
position interpolation continues to follow the server. Existing synchronized
throttle/reverse controls are used, with no new network packet.

For legacy civilian cars, holding S first reduces positive forward throttle by
`0.01 * ThrottleUpDown` per tick, plus the existing brake-state reduction of
`0.02 * ThrottleUpDown` while that state is active. After forward throttle reaches zero, it adds
`0.0025 * ThrottleUpDown * ThrottleDownFactor` to reverse demand. Demand already
decays by 0.8 each tick (and by another 0.5 while braking). S also sets the existing
synchronized brake-lamp state. For opted-in cars, that additional 0.5 damping
stops once S requests reverse with zero forward throttle; Space clears S in the
input handler and retains the original brake damping. With a positive
`CivilianCarReverseSpeed`, demand is additionally bounded to `[0, 0.1]`, matching
maximum forward thrust, and W clears it immediately so forward acceleration starts
on that tick. Without the field these additions do not run. Forward throttle
increments, drag, the existing `Speed` clamp, forward braking and Space brake
damping are unchanged for civilian cars. Legacy military controls use the exception described above.

The new bundled factors are gameplay acceleration choices, not measured 0-to-speed
times. They allow each target to be reached against the existing ground drag;
holding S longer does not store increasing force. See the [25-car research and
configuration table](civilian-car-reverse-speeds.md) for variants, tire evidence,
calculations, conservative estimates and unresolved identities.

### Brake lights

Set `EnableBrakeLights = true` and identify each applicable fixed rear lamp with `AddBrakeLight`.
`AddBrakeLight` accepts the same `x,y,z,startColor,endColor,height,width,yaw,pitch` values as
`AddFixedSearchLight`; the distinct name prevents headlights, reverse lamps, military lamps, and other
searchlights from being selected by position or color heuristics. Identified lamps continue to behave as
normal vehicle lights when the regular light control is on. While the driver holds Space (the existing
brake input) or S (the existing reverse/throttle-down input), they are also rendered as an additive brake
pass. Consequently they work with normal lights off and become visibly brighter without replacing the
existing rear-light pass when normal lights are on. The pressed state is server-authoritative and uses the
vehicle's synchronized status, so nearby multiplayer clients see the same car-attached lamp geometry.

Omitting `EnableBrakeLights`, setting it to `false`, or using an invalid value disables the brake-light
pass. `AddBrakeLight` entries remain ordinary fixed lights in that case. Bundled civilian cars opt in;
`fordpolice.txt` currently has no authored rear light positions, so it is enabled but cannot display brake
lights until suitable `AddBrakeLight` entries are supplied.

- Use shared `Speed`, `MotionFactor`, `MobilityYawOnGround`, `CanMoveOnGround`, and `CanRotOnGround` for driving feel. Choose the steering mechanism before tuning its speed.
- Use `SetWheelPos` for wheel/contact layout and `AddTrackHitBox` for damageable tracks. Moving tanks also use their `SetWheelPos` contact points to trample grass blocks under their wheels into dirt.
- `TrackRollerRot`, `PartWheelRot`, `AddCrawlerTrack`, `AddTrackRoller`, and `AddPartWheel` are visual helpers inherited from the shared parser.

### Ground steering

| `SteeringType` | Behavior |
| --- | --- |
| `Wheeled` | Steered wheels or track modules change heading while the vehicle rolls. |
| `Articulated` | A/D moves a frame hinge. Vehicle travel and hinge angle determine heading change. |
| `Skid` | Differential side speeds control heading. At rest, one side drives around the stopped inner side if stationary steering is enabled. |
| `ClutchBrake` | Turning reduces the inside side's travel. It can stop the inner side and drive the outer side to pivot from rest. |
| `Neutral` | Both sides can run independently. From rest, opposite and equal side travel rotates around the hull center. |

For `Skid`, `ClutchBrake`, and `Neutral`, zero `PivotTurnThrottle` permits an A/D-only turn whenever the vehicle can drive and has support. Set a positive value for mechanisms that need to roll. A moving turn carries forward or reverse travel through the arc. `MobilityYawOnGround` limits the yaw rate. The differential steering gauge comes from paired track damage volumes, paired crawler paths, or `SetWheelPos`, in that order. The ground solver works on the server for players, remote operators, and AI. Tracks and rollers follow the accepted pose. `Wheeled` and `Articulated` always require movement to change hull heading.

With `SteeringType` omitted, the car drivetrain or a positive `PivotTurnThrottle` selects rolling steering. Zero on other older definitions retains the legacy center-turn capability. Set `SteeringType` explicitly for new definitions. Ordinary towed implements and semitrailers use their existing hitch behavior.

For articulated vehicles, `SteeringHinge = pivotZ, maxAngle[, Front|Rear[, constructionJoint]]` defines the hinge in model-local blocks and degrees. The defaults are model center, 35 degrees either way, and the front section. A named construction joint must be a root Y rotation at the hinge. Put the moving frame's mesh groups on the joint and parent its equipment joints to it. The steering input owns that joint. It uses its configured rate and range, and the joint pose synchronizes through the construction system. The running gear and chassis volumes ahead of or behind the hinge follow the specified section.

### Crawler track configuration

`AddTrackRoller = x, y, z` places the center of each rendered roller. `AddCrawlerTrack = reverse, spacing, x, y/z, y/z, ...` lays out a closed belt path with at least four points. The shared parser uses 90 percent of the configured spacing for link sampling. The fixed X coordinate selects the side and the reverse flag reverses the traversal order. The optional suffix `steer/pivotX/pivotY/pivotZ/maxDegrees` uses the existing belt steering transform. Use measured model coordinates and the vehicle toolkit to fit the belt.

#### Track health and repair

Legacy track hitboxes require at least one valid `AddTrackHitBox` on each side. Each side has its own HP pool. `TrackArmorThickness` sets their capacity at one HP per millimeter. For existing packs without this setting, `TrackMaxHP` supplies the capacity and defaults to 100 HP. Wheeled vehicles should omit the hitboxes.

Use model-local blocks with +Y up and +Z forward. Positive X selects the left track as seen from the driver's seat. Negative X selects the right track. Supply finite coordinates, positive dimensions, and a nonnegative damage factor. Each box must stay on its own side. Use several boxes for shaped loops or multiple bogies when appropriate. Fit them to the exposed belt and leave the armored hull and skirts in their own [damage volumes](base.md#armor-and-hit-zones). The seven-field form specifies width, height, depth, then damage factor. Omitting both depth and factor gives a square footprint and factor 1. A sixth field alone specifies the factor.

MCHeli projectiles resolve contacts in travel order. A round with remaining `Piercing` can hit each live track it crosses without spending piercing on a track. A round without piercing stops on a live track. A destroyed track is skipped by projectile collision until repaired. Hull and turret hits still use the [regional armor formula](base.md#armor-and-hit-zones). Supported vanilla projectiles can damage the nearest live region. A blast can damage the nearer track when its volume is closer to the blast than the hull. Track hits apply the configured factors and ordinary damage restrictions. Record the track armor thickness source or gameplay estimate beside the setting.

Either track reaching zero stops powered forward and reverse travel. A grounded vehicle with a conventional tracked drivetrain can turn slowly around one failed track using its drive inputs. Two failed tracks stop powered turning. The engine, weapons and attachments keep their own operating rules. Tracks do not immobilize gravity, towing, or rack transport. A failed side's belt and rollers stop advancing. Vehicles with grouped bogies, steerable wheel or belt assemblies, or axle-based drivetrains do not perform the single-track pivot.

Aim the wrench at a track and hold use within normal wrench range. The popup shows that side's current and maximum HP. Each successful repair restores up to 10 HP by default on the targeted side, costs one wrench durability, and plays the existing repair sound. A track can be repaired with a full hull, and it works again as soon as it has positive HP. Aiming at the hull retains normal hull repair. Destroyed vehicles cannot be revived. The tank HUD shows both sides and marks destroyed tracks. The wrench overlay shows the targeted hull or component and both track health totals.

The shared component system registers these sides as `left_track` and `right_track`. Keep those IDs and use hull boxes on the corresponding sides when migrating to [explicit component definitions](base.md#vehicle-damage-components). Explicit `track` definitions with those IDs can set a different maximum, damage factor, or wrench rate for each side. A legacy `tracks` component supplies the defaults for both sides when present.

The server saves and synchronizes both sides by component ID. Older `LeftTrackHP` and `RightTrackHP` values migrate independently. Where side-specific HP is absent, each side starts with the old `tracks` component's remaining HP or the remaining HP derived from legacy `TrackDamage`. Loading and definition reloads preserve the remaining HP up to the current maximum.

### Ground engine and radiator damage

Give each physical engine its own `AddComponent = id, engine, maxHP, damageFactor, wrenchHP` and at least one [component hitbox](base.md#vehicle-damage-components). Use model-local hull coordinates. On enclosed assemblies, fit the hit region to the reachable access cover or grille and reflect protection in the component's damage factor. Ordinary armor and movement collision remain separate.

| Key | Fields |
| --- | --- |
| `AddGroundEngine` | `engineId, coolingType, driveWeight[, radiatorId...]` |
| `GroundEngineThermal` | `engineId, ambient, heatRate, coolingRate, residualCooling, warningTemp, hotPower, damageTemp, damageDelay, damageHP` |
| `MowerEngine` | Optional engine ID. The mower needs available power from this engine. An active mower applies 72% load to it. |

Use `air` for a layout without a liquid cooling radiator. Use `liquid` with one or more linked radiator IDs. Each radiator needs its own `AddComponent` of type `radiator` and a reachable hitbox. Link one radiator to several engines only when they share that cooling hardware. Every engine and radiator component must be linked, and every engine needs exactly one thermal profile. Passive semitrailers omit these settings.

Positive propulsion weights (up to 10,000) divide the vehicle's rated drive output. A weight of zero contributes no propulsion and can serve an explicitly bound accessory. An engine's HP fraction scales its own share. At the warning threshold, that share is also multiplied by `hotPower`. A destroyed engine contributes zero. For example, weights `1, 1` give two equal engines, so losing one leaves half of rated propulsion. Forward and reverse thrust, powered tracked steering, and the civilian drivetrain's terrain crawl draw from the same total. Existing axles, gears, brakes, gravity, towing, and unbound equipment keep their own behavior. Vehicles without a propulsion engine profile use the legacy hull-based `EngineShutdownThreshold`. Fuel supply and waterboarding retain their existing rules, including the submerged throttle cut.

| Thermal field | Units and range |
| --- | --- |
| `ambient` | Starting and minimum temperature in °C. Integer from −100 to 1998. |
| `heatRate` | Temperature gain per second at full load before cooling. 0–10,000 °C/s. |
| `coolingRate` | Fraction of the temperature above ambient removed per second at full cooling. 0.001–20, applied in 20 tick steps per second. |
| `residualCooling` | Cooling fraction at zero radiator HP. 0.001–1. Use 1 for an air profile. |
| `warningTemp` | Temperature in °C at which the warning and power penalty start. Integer above ambient, up to 1999. |
| `hotPower` | Power multiplier from 0 to 1 while at or above `warningTemp`. |
| `damageTemp` | Temperature in °C at which timed wear starts. Integer above `warningTemp`, up to 2000. |
| `damageDelay` | Consecutive ticks at or above `damageTemp` before the first wear event. Integer from 20 to 72,000. Further wear occurs once per second while temperature remains excessive. |
| `damageHP` | Engine HP lost per wear event. Integer from 0 to 1,000,000. Set to 0 to turn off thermal wear. |

Heat input follows commanded forward and reverse load and eligible powered steering. The linked mower and drivetrain use the larger of their two loads on a shared engine. For a liquid engine with several radiators, average their current HP fractions. Available cooling interpolates from `residualCooling` at zero radiator health to full cooling at full health. Air profiles use full cooling. Each tick adds load heat and removes cooling proportional to the temperature above ambient. Dropping load lowers the equilibrium temperature. Stopping the engine removes its heat input, while residual heat can continue to cause wear until the engine cools below `damageTemp`. Wear affects that engine pool directly.

```ini
AddComponent = engine, engine, 42, 1, 10
AddComponent = radiator, radiator, 22, 1, 10
AddComponentHitBox = engine, hull, 0, 0.41, 2.23, 1.16, 0.80, 1.02
AddComponentHitBox = radiator, hull, 0, 0.30, 3.08, 0.98, 0.54, 0.36
AddGroundEngine = engine, liquid, 1, radiator
GroundEngineThermal = engine, 20, 10.9, 0.16, 0.24, 108, 0.60, 126, 100, 3
```

The driver HUD shows each engine's HP, temperature, and overheat warning, and each linked radiator's HP. Aim the wrench at a component to see its existing repair popup. Wrench use restores that pool by `wrenchHP`. Radiator repairs improve cooling immediately, and a repaired engine can deliver power again with positive HP. Temperature declines through cooling after a repair. Engine temperature, wear delay progress, and all component HP are saved by stable ID. Older saves start newly configured engines at ambient temperature and full component health.

Bundled examples cover both R32 Skyline definitions, the T-34 Models 1940, 1941, 1943 and T-34-85, the twin-engine M24 Chaffee, and the air-cooled John Deere S100.

## Turret ejection

Set `EnableTurretPop = true` to eject the turret during a catastrophic [ammunition rack](base.md#ammunition-racks) detonation. The loaded tank MQO needs a separate `$turret` section for the shell, a configured `weapon0` main-gun assembly, and a `TurretPosition` matching its pivot. The shell follows the root's traverse while attached. The detached assembly includes `$turret`, the main gun and turret-mounted weapon parts. Their chassis hitboxes are disabled after detachment. The tracked entity and distant vehicle snapshots use the same detached model. Geometry baked into `$body` stays on the chassis. A model without a usable `$turret` section falls back to its ordinary wreck render. Protected venting and lethal residual damage keep the turret attached.

[Protected compartment venting](base.md#protected-ammunition-compartments) uses residual hull and component damage. Turret ejection remains tied to catastrophic detonation.

The server launches the turret once and synchronizes its trajectory and landing state. The T-72B3 is a bundled example with the detachable model section. The T-72A and both bundled M1A2 configurations use rack damage with an attached turret.

## Historical ground vehicle examples

Little Willie is an unarmed prototype. Its `TechYear` records completion of the rebuilt machine in 1915, and the model depicts the configuration after removal of the tail wheels. The Mark IV (Male) is the 1917 service fit with separate short six-pounder stations. The M3 Grant I has the British turret with a radio bustle and an independently crewed hull gun. The T-72M1 depicts the Polish production fit from 1986. The ASLAV-25 Phase 3 uses the turreted Type I hull and the shared `Float` setting. The Drafting Table era and optional technology tier derive from each vehicle's `TechYear`.

## Minimal tank config

```ini
displayname = Minimal Tank
Category = EXAMPLE.TANK
addtexture = minimal_tank
AddSeat = 0.0, 1.0, 0.0
HUD = tank
maxhp = 250
speed = 0.35
WeightType = tank
TrackArmorThickness = 25
EnableTurretPop = false
LWR = false
AddTrackHitBox = 1.2, 0.2, 0.0, 0.5, 1.0, 4.5, 1.0
AddTrackHitBox = -1.2, 0.2, 0.0, 0.5, 1.0, 4.5, 1.0
```

## Safe-to-omit notes

`WeightType`, `WeightedCenterZ`, `EnableTurretPop`, `EnableBrakeLights`, `DriveType`, `CivilianCarReverseSpeed`, and `LWR` are optional. Use `TrackArmorThickness` with paired `AddTrackHitBox` entries for new legacy-format track pairs. Existing pairs without thickness use `TrackMaxHP` or the default capacity. Without the engine opt-in, omitting `DriveType` keeps legacy propulsion and omitting `CivilianCarReverseSpeed` keeps legacy reverse controls/limiting. With the engine opt-in, missing `DriveType` uses axle-neutral wheel propulsion and missing reverse speed leaves the gear/RPM governor plus `Speed` safety cap. Omitting `EnableTurretPop` keeps the turret attached when destroyed. Omitting `EnableBrakeLights` disables the brake-light pass. Omitting `LWR` leaves tank alert audio disabled.

## Bundled tank definition audit

2026-09-28 — Reverse-control regression audit of all 247 definitions under
`src/main/resources/assets/mcheli/tanks/`. This is a source/configuration audit, not measured
vehicle performance. The authored names, categories, weapons and vehicle roles identify 216
military definitions, 30 declared civilian definitions (`Category = C`, including police car
variants), and one police/security armored vehicle (`bearcat.txt`, `P/NMAV`).

Tables show effective parser values with the default `AllTankSpeed = 1`; other global values
multiply `Speed`. `*` marks an omitted field using its default. Parentheses show an authored
value clamped by the parser. Later active keys win; commented keys are inactive. `WeightType`
is the effective enum: unrecognized values, including `Unknown` and `Plane`, become `normal`.
A civilian engine uses `CarDrag` rather than the displayed legacy `MotionFactor`.

### Military definitions (216)

All 216 omit `CivilianCarDrivetrain`, `CivilianCarGrip`, `CivilianCarReverseSpeed`, `DriveType`
and `EnableBrakeLights`; none needs a civilian option to reverse. 213 enable reverse; 212 of
those have positive `Speed`. All allow ground movement by default except `jtac.txt`, which
explicitly sets `CanMoveOnGround = false`. Track and wheel rendering entries do not change
the reverse-demand equation. Fuel availability, engine shutdown, destroyed tracks and gunner
mode still gate powered movement in the existing control path.

| Definition | Category | WeightType | EnableBack | ThrottleUpDown | ThrottleDownFactor | Speed | MotionFactor | PivotTurnThrottle |
|---|---|---|---|---:|---:|---:|---:|---:|
| `2k22.txt` | SPAAG | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0* |
| `2s1-gvozdika.txt` | SPH | tank | true | 1 | 0.4 | 0.37 | 0.9 | 0 |
| `2s19.txt` | SPH | tank | true | 2 | 0.4 | 0.37 | 0.9 | 0* |
| `2s25 sprut_sd.txt` | SPALT/ATD | tank | true | 2 | 0.4 | 0.43 | 0.925 | 0 |
| `2s3.txt` | SPH | tank | true | 2 | 0.4 | 0.39 | 0.9 | 0* |
| `2s9.txt` | SPM | tank | true | 2 | 0.45 | 0.37 | 0.9 | 0* |
| `59d.txt` | MBT | tank | true | 3 | 0.4 | 0.31 | 0.9 | 0 |
| `82ccv.txt` | CCV | tank | true | 2 | 0.4 | 0.65 | 0.9 | 0.2 |
| `87rcv.txt` | RCV | tank | true | 2 | 0.5 | 0.62 | 0.9 | 0.2 |
| `90tk.txt` | MBT | tank | true | 2 | 0.4 | 0.43 | 0.9 | 0 |
| `96wapc.txt` | APC | tank | true | 2 | 0.4 | 0.62 | 0.9 | 0.2 |
| `99a2.txt` | MBT | tank | true | 3 (10) | 0.4 | 0.47 | 0.9 | 0 |
| `a-27mcromwell.txt` | MED | tank | true | 2 | 0.4 | 0.38 | 0.9 | 0* |
| `aav7.txt` | AAPC | tank | true | 2 | 0.4 | 0.45 | 0.9 | 0* |
| `ags-17.txt` | AGL | normal | true | 1 | 0.4 | 0.001 | 0.96* | 0 |
| `amx-30b.txt` | MBT | tank | true | 3 | 0.4 | 0.4 | 0.925 | 0 |
| `amx13.txt` | LT | tank | true | 2 | 0.4 | 0.37 | 0.95 | 0* |
| `amx56.txt` | MBT | tank | true | 3 (3.5) | 0.4 | 0.44 | 0.9 | 0 |
| `ariete.txt` | MBT | tank | true | 2.5 | 0.4 | 0.4 | 0.9 | 0 |
| `armata.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.5 | 0.925 | 0 |
| `aslav-c.txt` | RCV | tank | true | 2 | 0.5 | 0.62 | 0.96* | 0.1 |
| `b2a5.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.6 | 0.9 | 0 |
| `b2a6.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.6 | 0.9 | 0 |
| `b2a7.txt` | MBT | tank | true | 3 | 0.4 | 0.45 | 0.9 | 0 |
| `bal.txt` | TEL/TMT | car | true | 2 | 0.4 | 0.8 | 0.9 | 0.2 |
| `bm21.txt` | MLRS | car | true | 0.81 | 0.4 | 0.47 | 0.97 | 0.5 |
| `bmp-t.txt` | FSCV | tank | true | 2 | 0.4 | 0.37 | 0.9 | 0* |
| `bmp1.txt` | AIFV/AAPC | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0* |
| `bmp2.txt` | AIFV/AAPC | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0* |
| `bmp3.txt` | AIFV/AAPC | tank | true | 3 (5) | 0.4 | 0.45 | 0.9 | 0* |
| `bradley.txt` | RIFV/ARV | tank | true | 2 | 0.4 | 0.41 | 0.9 | 0 |
| `bradleym2.txt` | ARIFV/AARV | tank | true | 2 | 0.4 | 0.41 | 0.9 | 0 |
| `brdm-s.txt` | AASC | tank | true | 2 | 0.5 | 0.62 | 0.96* | 0.1 |
| `brdm2.txt` | AASC | tank | true | 2 | 0.5 | 0.62 | 0.9 | 0.1 |
| `bt-2.txt` | LCT | tank | true | 1.6 | 0.4 | 0.62 | 0.92 | 0 |
| `bt-5.txt` | LCT | tank | true | 1.6 | 0.4 | 0.45 | 0.92 | 0 |
| `btr3.txt` | APC | tank | true | 2 | 0.5 | 0.53 | 0.9 | 0.2 |
| `btr4.txt` | IFV | tank | true | 2 | 0.5 | 0.68 | 0.9 | 0.1 |
| `btr80.txt` | APC | tank | true | 2 | 0.5 | 0.55 | 0.9 | 0.2 |
| `btr82.txt` | APC | tank | true | 2 | 0.5 | 0.62 | 0.9 | 0.2 |
| `btr90.txt` | APC | tank | true | 2 | 0.5 | 0.62 | 0.9 | 0.2 |
| `c1.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.35 | 0.9 | 0 |
| `c2.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.37 | 0.9 | 0 |
| `centauro.txt` | WTD | tank | true | 2 | 0.5 | 0.67 | 0.9 | 0.2 |
| `centauro120.txt` | WTD | tank | true | 2 | 0.5 | 0.67 | 0.9 | 0.2 |
| `centurion3.txt` | MED | tank | true | 1 | 0.4 | 0.22 | 0.95 | 0 |
| `chi-he.txt` | MED | tank | true | 1.8 | 0.6 | 0.27 | 0.92 | 0 |
| `chi-nu.txt` | MED | tank | true | 1.8 | 0.6 | 0.24 | 0.92 | 0 |
| `czech.txt` | LT | tank | true | 1 | 0.4 | 0.28 | 0.9 | 0 |
| `davycrockett.txt` | NRG | normal* | true | 3 (9.9) | 0.4 | 0.01 | 0.96* | 0* |
| `df41.txt` | SST/TEL | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0.2 |
| `dra_vdv.txt` | LUV | car | true | 0.95 | 0.4 | 0.7 | 0.96* | 0.1 |
| `elbrus.txt` | TEL | car | true | 2 | 0.4 | 0.37 | 0.9 | 0.1 |
| `fh77.txt` | H | normal | true | 0.81 | 0.4 | 0.037 | 0.96* | 0 |
| `flarakrad.txt` | SPAAMS | car | true | 0.81 | 0.45 | 0.62 | 0.925 | 0.1 |
| `g250-wolf.txt` | LUV | car | true | 0.81 | 0.4 | 0.85 | 0.96* | 0.1 |
| `gaz66zu23.txt` | LUV | car | true | 0.81 | 0.4 | 0.56 | 0.96* | 0.1 |
| `gepard.txt` | SPAAG | tank | true | 2 | 0.4 | 0.4 | 0.95 | 0 |
| `gepard2.txt` | SPAAG | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0 |
| `growler.txt` | LUV | car | true | 0.81 | 0.4 | 0.85 | 0.9 | 0.1 |
| `hel.txt` | IMV | car | true | 0.81 | 0.4 | 0.6 | 0.96* | 0.1 |
| `hel2.txt` | IMV | car | true | 0.81 | 0.4 | 0.6 | 0.96* | 0.1 |
| `hemtt.txt` | HTT | car | true | 2 | 0.45 | 0.62 | 0.9 | 0.2 |
| `hetzer.txt` | TD | tank | true | 1 | 0.6 | 0.26 | 0.94 | 0 |
| `humvee_mk19.txt` | IMV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `humvee_tow.txt` | IMV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `humveewithm240.txt` | IMV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `humveewithweapon.txt` | IMV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `humveewithweaponrws.txt` | IMV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `ikv91.txt` | ATAG/AHMAG/ALT | tank | true | 2 | 0.6 | 0.4 | 0.95 | 0 |
| `iltis-kdow.txt` | LUV | car | true | 0.82 | 0.4 | 0.758 | 0.96* | 0.1 |
| `imshorad.txt` | SPAA/MSRAD/MADS | tank | true | 2 | 0.5 | 0.62 | 0.9 | 0.2 |
| `is-1.txt` | HT | tank | true | 1.3 | 0.4 | 0.23 | 0.9 | 0 |
| `is-2.txt` | HT | tank | true | 1.3 | 0.4 | 0.23 | 0.9 | 0 |
| `jagdpanther.txt` | TD | tank | true | 1 | 0.6 | 0.29 | 0.94 | 0 |
| `jgsdf-mcv.txt` | WTD/AAC/AAG/ATD/AWAFV | tank | true | 2 | 0.5 | 0.62 | 0.96* | 0.4 |
| `jtac.txt` | JTAC | normal* | false* | 1* | 0.4 | 0 | 0.96* | 0* |
| `jtiger.txt` | TD | tank | true | 1 | 0.6 | 0.21 | 0.9 | 0* |
| `kamaz.txt` | HUT/GUT | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `ktorosomak.txt` | AAPC | tank | true | 3 (5) | 0.4 | 0.62 | 0.925 | 0.1 |
| `kub.txt` | SAM/SPAA | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0* |
| `kurganets25.txt` | AIFV/AAPC | tank | true | 3 (5) | 0.4 | 0.55 | 0.9 | 0 |
| `kv-1.txt` | HT | tank | true | 1.3 | 0.6 | 0.23 | 0.9 | 0* |
| `kv-2.txt` | HT/AG | tank | true | 1 | 0.6 | 0.17 | 0.9 | 0* |
| `lav25.txt` | AARV/AIFV | tank | true | 3 | 0.5 | 0.62 | 0.925 | 0.1 |
| `lav3.txt` | IFV | tank | true | 3 | 0.5 | 0.62 | 0.925 | 0.1 |
| `leopard1.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.4 | 0.95 | 0 |
| `leopard1a1.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.4 | 0.95 | 0 |
| `leopard2a4.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.7 | 0.9 | 0 |
| `m_41_90.txt` | LT | tank | true | 2 | 0.6 | 0.6 | 0.95 | 0 |
| `m101.txt` | TFG/H | normal | true | 0.81 | 0.4 | 0.01 | 0.03 | 0* |
| `m106.txt` | MCV | tank | true | 2 | 0.5 | 0.42 | 0.92 | 0 |
| `m109.txt` | SPH/SPA | tank | true | 3 (5) | 0.4 | 0.38 | 0.9 | 0* |
| `m109105.txt` | SPH/SPA | tank | true | 3 (5) | 0.4 | 0.38 | 0.9 | 0* |
| `m1128.txt` | WTD | tank | true | 2 | 0.5 | 0.6 | 0.9 | 0.2 |
| `m1129.txt` | MCV | tank | true | 2 | 0.45 | 0.62 | 0.9 | 0.2 |
| `m113.txt` | APC | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m113m2.txt` | APC/ACAV | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m113mk19.txt` | APC/ACAV | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m113unarmed.txt` | APC | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m132.txt` | APC | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m142.txt` | MLRS | car | true | 2 | 0.4 | 0.53 | 0.9 | 0.1 |
| `m142atacms.txt` | TBM | car | true | 2 | 0.4 | 0.53 | 0.9 | 0.1 |
| `m150.txt` | APC/ATM | tank | true | 2 | 0.4 | 0.42 | 0.92 | 0 |
| `m151_m2.txt` | LUV | car | true | 0.81 | 0.4 | 0.63 | 0.96* | 0.1 |
| `m151.txt` | LUV | car | true | 0.81 | 0.4 | 0.63 | 0.96* | 0.1 |
| `m151a1c.txt` | LUV | car | true | 0.81 | 0.4 | 0.63 | 0.96* | 0.1 |
| `m151a2.txt` | LUV | car | true | 0.81 | 0.4 | 0.63 | 0.96* | 0.1 |
| `m163.txt` | SPAAG | tank | true | 2 | 0.4 | 0.4 | 0.92 | 0 |
| `m18.txt` | LTD/LT | tank | true | 1.2 | 0.4 | 0.55 | 0.94 | 0* |
| `m1a1_cev.txt` | MEV/ABV | tank | true | 3 (5) | 0.4 | 0.45 | 0.95 | 0 |
| `m1a1.txt` | MBT | tank | true | 3 (4.5) | 0.4 | 0.43 | 0.92 | 0 |
| `m1a1nt.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.45 | 0.95 | 0 |
| `m1a2.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.42 | 0.92 | 0 |
| `m1a2tusk.txt` | MBT | tank | true | 3 (4) | 0.4 | 0.41 | 0.9 | 0 |
| `m1abrams.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.45 | 0.95 | 0 |
| `m2.txt` | HMG | normal | true | 3 (9.9) | 0.4 | 0.005 | 0.96* | 0 |
| `m26.txt` | HT/MED | tank | true | 1 | 0.4 | 0.3 | 0.95 | 0 |
| `m3_stuart.txt` | LT | tank | true | 1.5 | 0.6 | 0.36 | 0.95 | 0 |
| `m4_calliope.txt` | MED | tank | true | 2 | 0.6 | 0.24 | 0.9 | 0* |
| `m4.txt` | MED | tank | true | 2 | 0.6 | 0.24 | 0.9 | 0* |
| `m40.txt` | SPH/SPA | tank | true | 0.7 | 0.45 | 0.24 | 0.9 | 0* |
| `m4105.txt` | MED | tank | true | 2 | 0.6 | 0.24 | 0.9 | 0* |
| `m42.txt` | SPAAG | tank | true | 2 | 0.6 | 0.45 | 0.95 | 0 |
| `m46.txt` | MED | tank | true | 1 | 0.6 | 0.3 | 0.95 | 0 |
| `m47.txt` | MED | tank | true | 1 | 0.6 | 0.3 | 0.95 | 0 |
| `m48.txt` | MBT/MED | tank | true | 1.5 | 0.6 | 0.3 | 0.95 | 0 |
| `m4a1.txt` | MED | tank | true | 2 | 0.6 | 0.24 | 0.9 | 0* |
| `m4a176.txt` | MED | tank | true | 2 | 0.6 | 0.24 | 0.9 | 0* |
| `m4a3e2.txt` | HT | tank | true | 2 | 0.6 | 0.22 | 0.9 | 0* |
| `m4a3e8.txt` | HT | tank | true | 2 | 0.6 | 0.22 | 0.9 | 0* |
| `m4firefly.txt` | MED | tank | true | 2 | 0.6 | 0.25 | 0.9 | 0* |
| `m4zip.txt` | FT | tank | true | 2 | 0.6 | 0.22 | 0.9 | 0* |
| `m50.txt` | TD | normal* | true | 1 | 0.4 | 0.3 | 0.96* | 0* |
| `m60a1.txt` | MBT | tank | true | 1.5 | 0.4 | 0.45 | 0.95 | 0 |
| `m60pat.txt` | MBT | tank | true | 1.5 | 0.4 | 0.45 | 0.95 | 0 |
| `m67.txt` | MFT/MED/FT | tank | true | 1.5 | 0.4 | 0.3 | 0.95 | 0 |
| `m7.txt` | SPG/SPH/SPA | tank | true | 1 | 0.4 | 0.24 | 0.9 | 0 |
| `m777.txt` | TH/H | normal | true | 1 | 0.4 | 0 | 0.96* | 0 |
| `m8.txt` | LT/AC | tank | true | 1.2 | 0.4 | 0.55 | 0.9 | 0.1 |
| `magach5.txt` | MBT/MED | tank | true | 1.5 | 0.4 | 0.3 | 0.95 | 0 |
| `marder.txt` | IFV | tank | true | 3 (10) | 0.4 | 0.4 | 0.9 | 0* |
| `merkava_mk1.txt` | MBT | tank | true | 3 (10) | 0.4 | 0.4 | 0.92 | 0 |
| `merkava_mk4.txt` | MBT | tank | true | 3 (10) | 0.4 | 0.4 | 0.92 | 0 |
| `merkava_mk4b.txt` | MBT | tank | true | 3 (10) | 0.4 | 0.4 | 0.92 | 0 |
| `mlrs.txt` | MLRS | tank | true | 2 | 0.4 | 0.4 | 0.9 | 0* |
| `mstab.txt` | H | normal | true | 0.81 | 0.4 | 0.01 | 0.1 | 0 |
| `mt-12_rapira.txt` | ATG | tank | true | 0.81 | 0.4 | 0.01 | 0.96* | 0 |
| `mxtmv.txt` | IMV | car | true | 0.81 | 0.4 | 0.7 | 0.96* | 0.1 |
| `mxtmv50.txt` | IMV | car | true | 0.81 | 0.4 | 0.7 | 0.96* | 0.1 |
| `mxtmvbase.txt` | IMV | car | true | 0.81 | 0.4 | 0.7 | 0.96* | 0.1 |
| `mxtmvm240.txt` | IMV | car | true | 0.81 | 0.4 | 0.7 | 0.96* | 0.1 |
| `mxtmvrws.txt` | IMV | car | true | 0.81 | 0.4 | 0.7 | 0.96* | 0.1 |
| `namer.txt` | HAPC | tank | true | 3 (10) | 0.4 | 0.5 | 0.92 | 0 |
| `p-s1.txt` | SPAAWS | car | true | 0.81 | 0.4 | 0.43 | 0.9 | 0.2 |
| `p4-pc.txt` | LUV | car | true | 0.81 | 0.4 | 0.73 | 0.96* | 0.1 |
| `p40.txt` | HT/MED | tank | true | 1 | 0.4 | 0.25 | 0.9 | 0* |
| `panther.txt` | MED | tank | true | 1 | 0.6 | 0.285 | 0.92 | 0 |
| `panzerwerfer.txt` | HTRACMLRS | car | true | 2 | 0.4 | 0.24 | 0.95 | 0.5 |
| `patriot_t.txt` | MSAM | tank | false* | 1* | 0.4 | 0 | 0.96* | 0.2 |
| `pgz-95.txt` | SPAAG | tank | true | 2 | 0.4 | 0.33 | 0.9 | 0 |
| `phz89.txt` | MLRS/SPMRL | tank | true | 2 | 0.4 | 0.34 | 0.9 | 0 |
| `pion.txt` | SPH/SPA | tank | true | 1 | 0.4 | 0.31 | 0.9 | 0* |
| `plz45.txt` | SPH/SPA | tank | true | 2 | 0.4 | 0.34 | 0.95 | 0 |
| `puma.txt` | IFV | tank | true | 2.2 | 0.4 | 0.43 | 0.9 | 0 |
| `pumabase.txt` | IFV | tank | true | 2.2 | 0.4 | 0.43 | 0.9 | 0 |
| `rok_k2.txt` | MBT | tank | true | 3 (17) | 0.6 | 0.43 | 0.9 | 0 |
| `rozvidka.txt` | UGV | normal | true | 1 | 0.4 | 0.3 | 0.93 | 0* |
| `s500.txt` | MSAM | car | true | 2 | 0.4 | 0.43 | 0.9 | 0.2 |
| `sa8.txt` | ASAM | car | true | 2 | 0.4 | 0.5 | 0.96* | 0.2 |
| `sdkfz234_2.txt` | LT/AC | tank | true | 1.2 | 0.4 | 0.56 | 0.95 | 0.15 |
| `shkhondava.txt` | SPH/SPG/SPA | tank | true | 1.5 | 0.4 | 0.5 | 0.95 | 0.1 |
| `spg-9.txt` | ATG | normal* | true | 3 (9.9) | 0.4 | 0.01 | 0.96* | 0* |
| `strf 9040b.txt` | IFV | tank | true | 2 | 0.4 | 0.43 | 0.9 | 0* |
| `strv103.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.37 | 0.95 | 0* |
| `strykericv.txt` | APC/ICV | tank | true | 2 | 0.45 | 0.62 | 0.9 | 0.2 |
| `t-34-85.txt` | MED | tank | true | 1.2 | 0.4 | 0.34 | 0.9 | 0* |
| `t-72b.txt` | MBT | tank | true | 1.4 | 0.4 | 0.37 | 0.95 | 0 |
| `t-80u.txt` | MBT | tank | true | 1.4 | 0.4 | 0.5 | 0.95 | 0* |
| `t-90.txt` | MBT | tank | true | 3 | 0.4 | 0.37 | 0.95 | 0* |
| `t-90a.txt` | MBT | tank | true | 3 | 0.4 | 0.37 | 0.95 | 0* |
| `t-90s.txt` | MBT | tank | true | 3 | 0.4 | 0.37 | 0.95 | 0* |
| `t26.txt` | LT | tank | true | 0.8 | 0.4 | 0.193 | 0.95 | 0 |
| `t55.txt` | MED | tank | true | 1 | 0.4 | 0.32 | 0.9 | 0 |
| `t62.txt` | MED | tank | true | 1.4 | 0.4 | 0.31 | 0.9 | 0* |
| `t64b.txt` | MBT | tank | true | 1.2 | 0.4 | 0.43 | 0.9 | 0 |
| `t64bm.txt` | MBT | tank | true | 1.2 | 0.4 | 0.43 | 0.9 | 0 |
| `t64bv.txt` | MBT | tank | true | 1.2 | 0.4 | 0.43 | 0.9 | 0 |
| `t64u.txt` | MBT | tank | true | 1.2 | 0.4 | 0.43 | 0.9 | 0 |
| `t72b3real.txt` | MBT | tank | true | 1.2 | 0.4 | 0.37 | 0.95 | 0* |
| `t84.txt` | MBT | tank | true | 2 | 0.4 | 0.43 | 0.95 | 0 |
| `tiger1.txt` | HT | tank | true | 1.5 | 0.6 | 0.28 | 0.9 | 0 |
| `tiger2.txt` | HT | tank | true | 1 | 0.6 | 0.26 | 0.9 | 0 |
| `tigr-a.txt` | IMV | car | true | 0.81 | 0.4 | 0.87 | 0.93 | 0.1 |
| `tigr-k.txt` | IMV | car | true | 0.81 | 0.4 | 0.87 | 0.93 | 0.1 |
| `tigr-m.txt` | IMV | car | true | 0.81 | 0.4 | 0.87 | 0.93 | 0.1 |
| `tigr.txt` | IMV | car | true | 0.81 | 0.4 | 0.87 | 0.93 | 0.1 |
| `tochkau.txt` | TEL/TBM | tank | true | 0.81 | 0.45 | 0.37 | 0.95 | 0.1 |
| `tos.txt` | MLRS | tank | true | 3 | 0.4 | 0.37 | 0.9 | 0* |
| `toyota_dshk.txt` | TFV | car | true | 0.81 | 0.45 | 0.81 | 0.96* | 0.1 |
| `toyota_nurs.txt` | TFV | car | true | 0.81 | 0.45 | 0.81 | 0.96* | 0.1 |
| `toyota_ub32.txt` | TFV | car | true | 0.81 | 0.45 | 0.81 | 0.96* | 0.1 |
| `type10.txt` | MBT | tank | true | 3 (5) | 0.4 | 0.43 | 0.95 | 0 |
| `type62.txt` | LT | tank | true | 1 | 0.4 | 0.37 | 0.9 | 0 |
| `type74.txt` | MBT | tank | true | 1.2 | 0.4 | 0.33 | 0.95 | 0 |
| `type89.txt` | IFV | tank | true | 2 | 0.4 | 0.43 | 0.95 | 0 |
| `type95_lt.txt` | LT | tank | true | 1 | 0.4 | 0.28 | 0.9 | 0* |
| `type97_new.txt` | MED | tank | true | 1.1 | 0.4 | 0.24 | 0.95 | 0* |
| `uaz_kpvt.txt` | LUV | car | true | 0.81 | 0.45 | 0.6 | 0.96* | 0.1 |
| `uaz-469k-m-2.txt` | LUV | car | true | 0.81 | 0.45 | 0.62 | 0.96* | 0.1 |
| `uragan.txt` | MLRS | tank | true | 2 | 0.4 | 0.4 | 0.96* | 0.2 |
| `ural4320.txt` | GUT | car | true | 0.81 | 0.45 | 0.51 | 0.96* | 0.1 |
| `vn4.txt` | IMV | car | true | 0.81 | 0.4 | 0.71 | 0.9 | 0.2 |
| `zsu23.txt` | SPAAG | tank | true | 1 | 0.4 | 0.31 | 0.96* | 0* |
| `ztz-96a.txt` | MBT | tank | true | 1 | 0.4 | 0.4 | 0.95 | 0 |
| `zu23.txt` | AAAC | normal* | false* | 0.81 | 0.4 | 0 | 0.96* | 0.1 |

### Outliers and authored exceptions

- Stationary definitions: `jtac.txt`, `patriot_t.txt` and `zu23.txt` omit `EnableBack`
  (effective false) and have `Speed = 0`; `jtac.txt` also forbids ground movement.
  `m777.txt` enables reverse but has `Speed = 0`, so its movement remains zero.
  These are consistent with a designator, trailer and stationary/towed guns, not evidence of
  defective reverse tuning.
- Creep-speed emplacements/towed weapons: `ags-17.txt` (0.001), `m2.txt` (0.005),
  `davycrockett.txt`, `spg-9.txt`, `mt-12_rapira.txt`, `m101.txt` and `mstab.txt`
  (0.01), and `fh77.txt` (0.037). Preserve these authored caps.
  `m101.txt` has `MotionFactor = 0.03` and `mstab.txt` effectively uses 0.1
  (overriding an earlier 0.03); both intentionally-looking high-drag definitions still creep.
  No configuration defect was established; their intended towing/repositioning feel needs in-game
  confirmation, not a blanket reverse-factor increase.
- The following authored `ThrottleUpDown` values exceed 3 and all effectively use 3:
  `99a2.txt`, `amx56.txt`, `armata.txt`, `b2a5.txt`, `b2a6.txt`, `bmp3.txt`, `c1.txt`, `c2.txt`, `davycrockett.txt`, `ktorosomak.txt`, `kurganets25.txt`, `leopard1.txt`, `leopard1a1.txt`, `leopard2a4.txt`, `m109.txt`, `m109105.txt`, `m1a1_cev.txt`, `m1a1.txt`, `m1a1nt.txt`, `m1a2.txt`, `m1a2tusk.txt`, `m1abrams.txt`, `m2.txt`, `marder.txt`, `merkava_mk1.txt`, `merkava_mk4.txt`, `merkava_mk4b.txt`, `namer.txt`, `rok_k2.txt`, `spg-9.txt`, `strv103.txt`, `type10.txt`.
  Their exact authored values appear in parentheses above. This is existing parser behavior,
  not a new clamp or a reason to rewrite pack tuning.
- Default `MotionFactor = 0.96` applies to: `ags-17.txt`, `aslav-c.txt`, `brdm-s.txt`, `davycrockett.txt`, `dra_vdv.txt`, `fh77.txt`, `g250-wolf.txt`, `gaz66zu23.txt`, `hel.txt`, `hel2.txt`, `humvee_mk19.txt`, `humvee_tow.txt`, `humveewithm240.txt`, `humveewithweapon.txt`, `humveewithweaponrws.txt`, `iltis-kdow.txt`, `jgsdf-mcv.txt`, `jtac.txt`, `kamaz.txt`, `m151_m2.txt`, `m151.txt`, `m151a1c.txt`, `m151a2.txt`, `m2.txt`, `m50.txt`, `m777.txt`, `mt-12_rapira.txt`, `mxtmv.txt`, `mxtmv50.txt`, `mxtmvbase.txt`, `mxtmvm240.txt`, `mxtmvrws.txt`, `p4-pc.txt`, `patriot_t.txt`, `sa8.txt`, `spg-9.txt`, `toyota_dshk.txt`, `toyota_nurs.txt`, `toyota_ub32.txt`, `uaz_kpvt.txt`, `uaz-469k-m-2.txt`, `uragan.txt`, `ural4320.txt`, `zsu23.txt`, `zu23.txt`.
  The higher retention explains why otherwise similar military wheel vehicles can reverse faster
  than definitions using 0.9. It is not evidence of a missing reverse option.
- Last-key differences relevant to this audit: `centurion3.txt`, `m26.txt`, `m46.txt`
  and `m47.txt` end at `MotionFactor = 0.95`; `gepard2.txt` and `type62.txt` end at 0.9.
  `mt-12_rapira.txt` ends at `ThrottleUpDown = 0.81`, overriding 3.
  `m777.txt` ends at `WeightType = Unknown`, overriding Tank.
  Identical duplicate movement keys do not change the values.
- `m40.txt` has the lowest throttle response among mobile military vehicles (0.7);
  `t26.txt` uses 0.8. Neither loses its deliberately lower acceleration.
  `rok_k2.txt` authors 17 but uses 3, with a 0.6 reverse factor.
  `strv103.txt` and `ztz-96a.txt` are tracked tank designs despite omitting
  `AddCrawlerTrack`; absence of that visual helper does not select civilian driving.
  `rozvidka.txt` authors `WeightType = Plane` (effective normal) and remains a legacy UGV.
- All military reverse factors are positive (0.4, 0.45, 0.5 or 0.6). Military `WeightType = Car`
  definitions include light vehicles, trucks, technicals and missile carriers; they use the same
  legacy reverse correction. No bundled definition was changed.

### Police/security armored vehicle

`bearcat.txt` is a police/security vehicle rather than a civilian passenger car or a military
tank. It has no civilian control opt-ins, so its legacy reverse receives the same correction.

| Definition | Category | WeightType | EnableBack | ThrottleUpDown | ThrottleDownFactor | Speed | MotionFactor | PivotTurnThrottle |
|---|---|---|---|---:|---:|---:|---:|---:|
| `bearcat.txt` | P/NMAV | car | true | 0.81 | 0.4 | 0.75 | 0.93 | 0.1 |

### Civilian definitions (30; behavior preserved)

All 30 retain their existing control behavior. 23 explicitly enable `CivilianCarDrivetrain`.
The two additional positive-reverse-speed cars, `bnr32_police.txt` and `fordpolice.txt`, retain
their legacy civilian reverse exception (the Ford also opts into civilian grip).
The remaining five, `mc_atv_normal.txt`, `mc_bicycle.txt`, `mc-tractor.txt`,
`opel_blitz_fuel.txt` and `toyota_unarmed.txt`, have no civilian reverse-speed or drivetrain
opt-in; their declared civilian category preserves their existing reverse damping.
No civilian acceleration, gearing, reverse ceiling, service brake, handbrake or lamp configuration
was changed.

| Definition | Category | WeightType | EnableBack | ThrottleUpDown | ThrottleDownFactor | Speed | MotionFactor | PivotTurnThrottle |
|---|---|---|---|---:|---:|---:|---:|---:|
| `2102.txt` | C | car | true | 0.81 | 1.6 | 0.85 | 0.96* | 0.1 |
| `2105.txt` | C | car | true | 0.81 | 1.6 | 0.92 | 0.96* | 0.1 |
| `350z.txt` | C | car | true | 0.83 | 4.2 | 1.74 | 0.96* | 0.1 |
| `ae86.txt` | C | car | true | 0.815 | 2.4 | 1.2 | 0.96* | 0.2 |
| `altis.txt` | C | car | true | 0.81 | 2 | 1.17 | 0.96* | 0.2 |
| `bcnr33.txt` | C | car | true | 0.95 | 2.4 | 1.55 | 0.96* | 0.1 |
| `bnr32_police.txt` | C | car | true | 0.918 | 2.4 | 1.56 | 0.96* | 0.1 |
| `bnr32.txt` | C | car | true | 0.92 | 2.4 | 1.56 | 0.96* | 0.1 |
| `bnr34.txt` | C | car | true | 0.93 | 2.6 | 1.74 | 0.96* | 0.1 |
| `bugattichiron.txt` | C | car | true | 1.2 | 2 | 5.833333 | 0.96* | 1 (500.1) |
| `carrera_gt.txt` | C | car | true | 0.98 | 4.6 | 4.583333 | 0.96* | 0.1 |
| `challenger.txt` | C | car | true | 0.91 | 4 | 1.55 | 0.96* | 0.1 |
| `dacia.txt` | C | car | true | 0.81 | 2 | 1.09 | 0.96* | 0.1 |
| `delorean.txt` | C | car | true | 0.815 | 2.4 | 1.3 | 0.96* | 0.1 |
| `fordpolice.txt` | C | car | true | 0.81 | 2 | 1.55 | 0.96* | 0.1 |
| `fresh_auto.txt` | C | car | true | 0.9 | 1.5 | 0.95 | 0.96* | 0.1 |
| `impreza.txt` | C | car | true | 0.925 | 2.2 | 1.44 | 0.96* | 0.1 |
| `mc_atv_normal.txt` | C | car | true | 0.9 | 0.4 | 0.9 | 0.91 | 0.03 |
| `mc_bicycle.txt` | C | normal | true | 0.32 | 0.4 | 0.3 | 0.9 | 0.1 |
| `mc-tractor.txt` | C | normal* | true | 1.5 | 0.4 | 0.25 | 0.9 | 0.1 |
| `opel_blitz_fuel.txt` | C | car | true | 0.81 | 0.45 | 0.55 | 0.96* | 0.1 |
| `phantom.txt` | C | car | true | 0.9 | 2 | 1.55 | 0.96* | 0.1 |
| `phantomarmored.txt` | C | car | true | 0.89 | 1.6 | 1.55 | 0.96* | 0.1 |
| `rx-8.txt` | C | car | true | 0.86 | 4.2 | 1.47 | 0.96* | 1 |
| `rx7.txt` | C | car | true | 0.82 | 2.6 | 1.43 | 0.96* | 0.1 |
| `s15.txt` | C | car | true | 0.87 | 2.6 | 1.55 | 0.96* | 0.1 |
| `silvia_s14.txt` | C | car | true | 0.84 | 2.6 | 1.76 | 0.96* | 1 |
| `starion.txt` | C | car | true | 0.825 | 2.4 | 1.47 | 0.96* | 0.6 |
| `toyota_unarmed.txt` | C | car | true | 0.81 | 0.45 | 0.81 | 0.96* | 0.1 |
| `w123.txt` | C | car | true | 0.81 | 2 | 1.916667 | 0.96* | 0.1 |

### Confirmed cause and validation

Commit [328847d8](https://github.com/RagexPrince683/MCH-mocmaster/commit/328847d868eba0bbf4ed21fb7adfa3996df310ab),
compared with parent `fa6d2467`, first changed the packet handler from
`setBrake(pc.useBrake)` to `setBrake(pc.useBrake || pc.throttleDown)`.
The legacy physical brake path already multiplied reverse demand by 0.8 and, while that flag was
set, by another 0.5. Thus S began damping military reverse demand as a dedicated brake.
Commit [16346a39](https://github.com/RagexPrince683/MCH-mocmaster/commit/16346a3992552a1d4f6550e2c3a68b4c2aecbe7f),
compared with parent `602ed9b6`, exempted positive `CivilianCarReverseSpeed` controls and added
civilian demand/speed bounds. Its military branch retained the regression; neither commit
retuned military definitions.

Default-key trace: S (`KeyDown = 31`) supplies `throttleDown`; Space
(`KeySwitchHovering = 57`, used by `KeyBrake`) supplies `useBrake` and clears both pedals
for legacy tanks. The packet base carries those separate bits (2 and 8). The network wrapper
queues handling on the server thread; the tank handler applies pilot controls and synchronizes
status bit 11 for lamps/braking. Legacy control builds `throttleBack`; server movement subtracts
that demand along the heading, applies the existing horizontal `Speed` clamp, then
`MotionFactor` and collision movement. The opted-in civilian drivetrain returns before the
changed legacy control block.

For `m1a2.txt`, effective `ThrottleUpDown = 3`, `ThrottleDownFactor = 0.4`,
`Speed = 0.42`, `MotionFactor = 0.92` and `EnableBack = true` produce a reverse increment
of 0.003 per tick. Under the regression, sustained demand approached `0.003 / (1 - 0.4) = 0.005`;
the correction restores `0.003 / (1 - 0.8) = 0.015`.
A level-ground calculation using the existing -10-degree thrust pitch predicts approximately
4.08 versus 12.23 km/h after settling. These are equation results, not observed driving speeds.

In-memory control/thrust/clamp/drag checks covered all 212 mobile military definitions:
S slows forward travel then sustains backward power, Space supplies no reverse increment and
reduces existing demand/speed, and releasing S for W restores forward control. Representative
cases included M1A2, T-26, K2, ZSU-23-4, BTR-82, Type 16 MCV, armed Humvee, M40 and the high-drag
M101/Msta-B exceptions. Both the default `AutoThrottleDownTank = false` and optional true setting
passed (424 transition runs), including Space while moving forward and simultaneous S+Space.
Comparisons across 1,792 legacy civilian input/throttle/demand combinations were unchanged;
53,840 legacy non-reverse control combinations were also unchanged, and all 23 civilian drivetrain
definitions still bypass the edited block. The existing offline `compileJava check` tasks passed;
both edited Java classes target Java 8 bytecode (major 52). Live in-game driving, slopes/collisions,
steering, packet timing and multiplayer brake-light visuals were not tested and still require
Forge 1.7.10 validation.

## Construction equipment

The driver can toggle equipment mode from either camera view. Change the bindings under **MCHeli Construction Equipment** in Minecraft's Controls menu. A keyboard supports every shipped layout. The two HUD sticks show their current deflection and highlight the active direction. Each mapped direction shows its movement and configured key. A blue marker shows configured physical input when its controller axis is available. The solid marker shows the combined command after keyboard and mouse overrides.

The toggle takes priority over equipment functions on the same key. While equipment mode is active, the selected machine and bank determine which equipment keys take priority over other MCHeli shortcuts. Driving, braking, dismount and inventory controls keep priority where they apply. The equipment HUD names the action that owns a conflicting key.

| Default | Action |
| --- | --- |
| Numpad 0 | Toggle equipment mode. Existing custom bindings are kept. |
| Arrow keys | Move the left stick |
| Numpad 4 / 6 / 8 / 2 | Move the right stick left / right / forward / back |
| F6 | Switch conventional hydraulic excavators between ISO and SAE and save the preference |
| F7 | Cycle available function banks for the current machine or selected drill boom |
| F10 | Switch between normal camera look and optional right-stick mouse input |
| G | Hold to discharge a tipped bucket or deployed harvesting outlet. Press to toggle the selected drill or the Bagger 288's cutting wheel. |
| N | On the DT1132i, cycle through the left, center and right booms and the stabilizers |
| I | On the DT1132i, hold to stow all three booms and retract the stabilizers |
| X, B / Z | Select and move a manual joint that has no assigned stick axis. Older definitions without a bank also put the selected joint on right fore/aft. |

Driving, inventory and independently bound camera controls remain available during operation. Excavators and loaders collect eligible terrain when their moving cutting edges make contact. A raised dump bed unloads automatically. Sneak and interact with the vehicle to open its cargo chest. Press keys together across both sticks to combine their movements.

The mode toggle takes priority over equipment-only controls assigned to the same key. If you bind the toggle to **X**, it takes priority over the default weapon-mode and manual joint selection bindings. An older **H** toggle takes priority over the default vehicle camera binding. In the Controls menu, give the other action its own key if you need it while operating the equipment. The HUD marks blocked bindings. Operate chain-towed implements from the towing tractor's driver seat with its implement control selected.

### Joystick layouts

Each row lists left/right for horizontal axes and forward/back for vertical axes. A blank axis has no assigned function.

| Equipment | Left horizontal | Left fore/aft | Right horizontal | Right fore/aft |
| --- | --- | --- | --- | --- |
| Hydraulic excavator, ISO | Slew left/right | Stick out/in | Bucket curl/dump | Boom lower/raise |
| Hydraulic excavator, SAE | Slew left/right | Boom lower/raise | Bucket curl/dump | Stick out/in |
| WA480-8 wheel loader | | | Bucket curl/dump | Lift arms lower/raise |
| D85EX-18 dozer | | Ripper lower/raise | Tilt blade left/right | Blade lower/raise |
| M1150 ABV plow | | | | Plow lower/raise |
| M9 ACE | | Ejector extend/retract | Apron close/open | Cutting edge lower/raise |
| UBIM, dozer bank | Left wing fold/unfold | Right wing unfold/fold | Tilt blade left/right | Blade lower/raise |
| UBIM, excavator bank | Swing right/left | Stick retract/extend | Bucket curl/dump | Boom lower/raise |
| Backhoe loader, rear attachment example | Swing left/right | Boom lower/raise | Bucket curl/dump | Dipper out/in |
| Backhoe loader, front attachment example | | | Bucket curl/dump | Lift arms lower/raise |
| Mobile crane, configurable example | Slew left/right | Telescope extend/retract | Main hoist lower/raise | Boom lower/raise |
| DT1132i drill positioning | Boom swing left/right | Boom lower/raise | Head yaw left/right | Telescope extend/retract |
| DT1132i drill feed | | Head lower/raise | | Feed advance/retract |
| DT1132i stabilizers | | | | Lower/raise jacks |
| Bagger 288 | Superstructure slew left/right | | | Cutting boom lower/raise |
| AP1000F and AP1055F pavers | Left hopper open/fold | | Right hopper fold/open | Screed lower/raise |
| HM460-6 and BelAZ dump trucks | | | | Bed lower/raise |
| S770, VARITRON 470 and REXOR 6300 | | | Outlet stow/deploy | Header lower/raise |
| 8RX planter and 2680H disk | Left wing unfold/fold | | Right wing fold/unfold | Implement lower/raise |
| R4045 sprayer | Left section unfold/fold | | Right section fold/unfold | Boom lower/raise |
| 1590 drill | Seed lid close/open | | | Opener lower/raise |
| 560M baler | | | | Bale gate close/open |

The R4045 uses three banks for the inner, middle and outer sections. The normal **Fire** binding still operates the active agricultural tool or requests work through the tractor's selected tow control. The vehicle's own task logic handles cutter reels, cleaning rollers, disk gangs and baler pickup rotation.

Backhoe and crane banks are available for content definitions with articulated models. The shipped fleet has no dedicated backhoe loader or mobile crane. A crane can pose its configured joints, including a modeled hoist translation. Suspended loads, rigging, crane load limits and automatic outrigger interlocks are outside that articulation support. A backhoe definition can declare front loader, rear digging and stabilizer banks if it has the corresponding joints.

The layouts simplify the functions documented in the [Deere 35G operator manual, ISO excavator pattern](https://tractormanualz.com/wp-content/uploads/2020/01/John-Deere-35G-Mini-Excavator-Operators-Manual.pdf#page=175), [Deere compact excavator training, backhoe pattern](https://documents.landscapeprofessionals.org/NCLC/2025/Documents/Competitive_Events/Compactor_Excavator_Operation/NCLC_Compact_Excavator_Study_Materials.pdf#page=48), [Komatsu WA480-8 hydraulic specifications](https://www.komatsu.com/content/dam/komatsu/sales-and-marketing-documents/brochures/wheel-loaders/wa480-8/wa480-8-aess930-03.pdf#page=14), [Komatsu D85EX-18 operator manual, control levers](https://www.manualslib.com/manual/2723560/Komatsu-D85ex-18.html), and [Grove GRT8120 operator manual, dual-axis controllers](https://www.manitowoc.com/sites/default/files/media/divers/file/2021-05/GRT8120-OM-CTRL702-02-light.pdf).

Drill, continuous excavator, paver and agricultural functions follow the [Sandvik DT1132i specification](https://www.mining.sandvik/siteassets/product-documents/underground-drill-rigs/tunneling-jumbos/dt1132i-specification-sheet-eng.pdf#page=2), [TAKRAF bucket-wheel excavator description](https://www.takraf.com/portfolio/detail/bucket-wheel-excavators/), [Caterpillar AP1055F paver specification](https://h-cpc.cat.com/cmms/v2?cid=406&f=product&gid=13000583&it=product&lid=en&nc=1&pid=1000001223&sc=P040), [Deere S770 cab controls](https://www.deere.com/assets/pdfs/region-4/industries/government-and-military-sales/contracts/price-pages/agricultural/A3_20200103.pdf#page=29), [Deere 2680H hydraulic control guide](https://www.deere.com/assets/pdfs/common/qrg/tillage-2680h-1-section-disk.pdf#page=1), and [GRIMME REXOR operator terminal and bunker unloading](https://static.grimme.com/files/2025/03/04/1365c4787771de2c51ca771285f83e6a5a5920b5a839c7b49691ace2f6d673289171c0a0d0b95ea9/44878ef0e764ed7dc65aab302ead7fb7c4731b47/rexor_6300_en.pdf#page=4). Use a matching client and server for the expanded layouts and rotary work action.

### Physical joysticks and gamepads

Minecraft's bundled JInput backend supports devices exposed as joysticks or gamepads by the platform. Start the client once to generate `config/mcheli-construction.cfg`. Set `controller.enabled` to true, restart with the device connected, then enter equipment mode and read the controller and axis indices in the client log. Close the client and set the device and axis index in each of the `controller.leftX`, `controller.leftY`, `controller.rightX` and `controller.rightY` sections you want to use. Both indices are zero-based. Leave either index at `-1` to disable that axis. Restart after edits or when adding a new device.

Set each axis's `invert` so positive input means right or forward, then tune its `deadZone` and `sensitivity`. The server scales each joint's existing maximum movement rate by the resulting axis deflection. Direction keys override the corresponding axis while held, and moving the mouse in joystick mode overrides the corresponding right-stick axis. Center the controls after entering equipment mode or switching banks or patterns. The same file holds mouse sensitivity and inversion and the saved excavator pattern.

### Equipment operation and definitions

On the BelAZ 75710 and Komatsu HM460-6, pull the right stick back to raise the bed and unload eligible cargo at its rear lip. Push forward to lower it. A lowered bed can accept compatible cargo from a tipped loader or excavator bucket.

On the Bagger 288, use the left stick to slew the platform and the right stick to lower or raise the cutting boom. Press **G** to start or stop the bucket wheel and its two conveyor drums. The 18 modeled bucket lips sweep eligible terrain into the vehicle's 54 cargo slots. Releasing both sticks keeps the wheel running until it is switched off, equipment mode is exited, or the operator loses control. The crawler and alternate mast camera use the normal vehicle controls. The articulated model is 1:1. The conveyor drums animate during excavation and collected material goes directly to inventory. Physical conveyor transport, conveyor discharge to another machine and moving-structure collisions are unsupported. The collision boxes cover the fixed undercarriage and central bearing.

On the Caterpillar AP1055F or AP1000F, fill the cargo chest with full, solid rock-material blocks such as stone, cobblestone, or stone bricks. Compatible modded blocks with Forge's `Material.rock` also work. The paver uses the first eligible stack and preserves its metadata. Lower the screed with right stick forward and drive forward. The swept screed replaces exposed, supported surfaces at their existing elevation, including shallow changes in elevation. Each successful replacement spends one block, and matching surfaces use no cargo. The HUD shows the current supply. Raise the screed with right stick back or exit equipment mode to stop paving. Hopper wings articulate independently. Screed heating, grade control, and separate auger or conveyor controls are unsupported.

On the Sandvik DT1132i, park on solid ground with the bit tips within feed reach. In transport pose the tips sit just over 12 blocks ahead of the vehicle origin. Enter equipment mode, select the stabilizers with **N**, then push the right stick forward until the jacks are deployed. Select a boom with **N**, aim with both sticks and use **F7** to switch between positioning and feed. Press **G** to arm its drill.

Each armed boom advances its own feed and shows its target block, progress, or the reason it is waiting. The bits cut compatible full blocks of soil, sand, gravel, clay, rock, metal, and wood within the configured hardness limit. Softer blocks take less time. An armed boom resumes automatically when a temporary obstruction clears. The vehicle and cargo screens pause drilling while open so you can free space and return to work. Reposition a boom when it reaches its feed limit. Retract the jacks with right stick back when they are selected, or hold **I** to stow all booms and jacks. Exiting equipment mode stops all drill heads.

The Komatsu D85EX-18 and M1150 ABV clear eligible terrain into cargo when the blade or plow is lowered and the vehicle drives forward. The D85's rear ripper articulates independently of the blade. Terrain clearing is driven by the blade.

The M9 ACE collects eligible terrain through the scraper cutting edge. Close the apron and lower the cutting assembly to doze while driving forward. Open the apron to scrape soil into the bowl's cargo inventory. Raise the cutting assembly, open the apron and extend the ejector fully to unload cargo as item drops ahead of the machine. The hinged scraper lift represents the real vehicle's adjustable suspension during digging.

The UBIM has two equipment banks selected with **F7**. Lower and tilt the front blade while driving forward to clear terrain. Both blade wings have working edges when unfolded or angled within their working ranges. Switch to the excavator bank, swing the boom clear of the blade and use the articulated bucket edge to collect terrain. Both tools store their material in the shared cargo chest. Retrieve the material through the inventory to place it elsewhere. Both machines support existing chain towing for recovery. The UBIM represents the bucket-equipped 2021 configuration, with a separate gunner station and three engineer passenger seats.

Tools require loaded terrain and permission to use the target. Digging, clearing, and drilling require `mobGriefing` and honor Forge break and harvest events. A drill checks the bit's contact point and accepts ordinary full blocks made of rock, metal, or wood without tile entities. Hardness sets drilling time. Normal drops, including metadata and counts, go to cargo when `doTileDrops` is enabled. Targets remain in place when their drops cannot fit. Excavation skips blocks intersecting the vehicle's hull. Construction vehicles use their attachments for terrain work. Distant models display the rest pose. Set `LODModel = true` to use a separate `<vehicle>_lod.mqo` with the same texture and baked transport geometry for distant rendering.

Opt in with `ConstructionEquipment = true`. Material-handling equipment needs a positive `InventorySize` divisible by nine. Joint pivots and tool coordinates are in blocks in the MQO rest pose. Declare parents before their children and place the unique movable groups at the end of the model's `$body` section. The rest position of every joint is zero. Joint positions are saved by name.

| Key | Value |
| --- | --- |
| `ConstructionJoint` | Name, parent name or `-`, axis, pivot X/Y/Z, minimum and maximum position, signed movement per tick, and slash-separated MQO groups. Up to 32 joints. `X`, `Y` and `Z` rotate around the pivot in degrees. `TX`, `TY` and `TZ` translate in the parent's coordinate frame, with positions from −8 to 8 blocks and movement from 0.005 to 0.25 blocks per tick in either direction. A linear joint keeps the three pivot fields for model alignment. |
| `ConstructionControls` | Joystick bank in left X, left Y, right X, right Y order. Use each joint once per bank. Prefix a joint with `-` to reverse its command and use a bare `-` for an unused axis. Choose `loader`, `dozer`, `backhoe`, `crane`, `bucket_wheel`, `paver`, `agriculture`, or `direct` for generic equipment. Repeat the selector for further banks. Use one `excavator` bank with four ISO axes for ISO/SAE switching. Drills use `drill_<boom label>` or `stabilizers`. Unmapped manual joints retain selected-joint input. |
| `ConstructionDirections` | Joint name, negative command label, positive command label. Labels are suffixes under `mcheli.construction.move.`, such as `lower` and `raise`, and can format the localized joint name with `%s`. Direction labels follow the joint command before applying the signed rate. Reversing an axis or switching the excavator pattern also swaps or moves the displayed labels. |
| `ConstructionReach` | Absolute limit for each local pivot, tool, receiver and harvester outlet coordinate. Defaults to 16 blocks. Large models can opt in to a value up to 128 blocks. This does not change how terrain availability or tool contact is checked. |
| `ConstructionRotaryDrive` | For `bucket_wheel`, list the continuous cutter joint followed by any driven drums. Attach every collecting edge to the cutter. The rotary work command runs all listed joints at their configured rates and collects through the cutter edges. These joints are excluded from manual banks. |
| `ConstructionTool` | Repeat once per tool, up to 32. Collecting edges may share a joint, such as the individual bucket lips on a wheel. Other tools use separate joints. `collect`, `clear`, `dump`, `pave`, and `harvest` take a joint, edge center or dump outlet X/Y/Z, active minimum and maximum joint positions, edge width (0.1 to 8 blocks), and maximum excavation hardness. Edge width lies along model X. Legacy entries may include a scan-depth field before hardness. Harvester, receiver, and bucket discharge settings require a single tool. |
| `ConstructionTool = plant, …` | `plant, liftJoint, x, y, z, minAngle, maxAngle, width, 0`. Use the row-unit contact center in the deployed MQO pose and the swath width along model X (0.1 to 16 blocks). Include zero in the working lift range. Mount one `AgriculturalPlowPlanter` weapon. Its `DispenseRange` caps the swath width. |
| `ConstructionTool = agriculture, …` | `agriculture, workingJoint, x, y, z, minPosition, maxPosition, width, 0`. Configure one agricultural swath up to 40 blocks. The primary joint must be in its working range and the other bounded joints at zero. Continuous joints animate automatically during work. A chain-towed implement uses the tractor driver's controls. |
| `ConstructionPlanter` | The names of the left and right fold joints, separated by a comma. Each wing is a `Z` child of the lift joint. Planting requires both wings at zero and the lift within its working range. |
| `ConstructionTool = drill, …` | `drill, feedJoint, tipX, tipY, tipZ, spindleJoint, maxHardness, boomLabel`. The feed is a positive `TZ` joint. The drill points along model `+Z` in the rest pose and inherits the full joint chain. The spindle is a continuous `Z` child with its pivot on the drill axis. Define up to three drill tools on independent joint chains. The boom label is used by `mcheli.construction.drill.boom.<label>`. |
| `ConstructionTool = articulate, …` | `articulate, joint` enables a pose-only rig such as a crane. Declare one reference joint as its sole tool. The rig can move its configured joints and has no terrain or cargo operation. |
| `ConstructionStabilizer` | Required for drill tools. Name of a root `TY` joint with a negative deployed limit and zero retracted position. Assign all stabilizer leg groups to it. The vehicle cannot drive while the joint is away from zero and drilling requires the fully deployed position. |
| `ConstructionMaterials` | Comma-separated block registry names for collecting, clearing and dumping. Excavation supports dirt, grass, sand, gravel, stone, cobblestone and sandstone. Include the drop's block when it differs from the source, such as cobblestone for stone. Paving selects cargo by block material and surface. |
| `ConstructionCab` | Optional root yaw joint. Set the fourth field of `AddSeat` to `true` for the rotating seat. |
| `ConstructionDischarge` | Optional bucket discharge angle range. |
| `ConstructionHarvester` | Required for `harvest`. Continuous reel child joint, auger root joint, outlet X/Y/Z at rest, and allowed unloading angle range. See [agricultural attachments](../configuration.md#agricultural-attachments). |
| `ConstructionReceiver` | Optional cargo transfer point X/Y/Z on a lowered dump bed. |
