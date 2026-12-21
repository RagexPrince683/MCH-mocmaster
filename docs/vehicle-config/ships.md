# Ship/boat config values

Ships are an existing vehicle category in this codebase. They inherit shared keys and reuse several plane visual/VTOL parser keys, but do not use the fixed-wing aerodynamic keys from `MCP_PlaneInfo`.

## Ship-only and ship-supported keys

| Key | Type/range | Default | Notes |
|---|---:|---:|---|
| `PreventWaterBobbing` | boolean | false | Ship-specific water motion flag. |
| `LODModel` | boolean | false | Use `models/ships/<name>_lod.mqo` in tracked and snapshot LOD rendering. Use the main texture and include the rest pose of any visible moving parts in the LOD mesh. |
| `addpartrotor`, `addblade`, `addpartwing`, `AddPartPylon`, `addpartnozzle` | lists matching plane visual keys | none | Visual/animation compatibility with plane-style parts. |
| `variablesweepwing`, `sweepwingspeed`, `enablevtol`, `defaultvtol`, `vtolyaw`, `vtolpitch`, `enableautopilot` | same as plane visual/VTOL keys | same as plane defaults | Parsed by ships for compatibility/animation behavior. |

## Ship defaults that differ from base

- `getMaxSpeed()` is 1.8, so `speed` and `sweepwingspeed` clamp to lower values than planes.
- `speed` and `sweepwingspeed` are multiplied by global `AllShipSpeed` during validation.
- Default `RotorSpeed = 47.94`, `camerazoom = 8`.
- HUD defaults currently mirror planes: `plane`, `plane`, then `gunner`.


## Overdrive naval, carrier, and submarine behavior

Ships are more than static boats in Overdrive. Large ship configs can use `BoundingBox` entries as walkable deck surfaces: the ship entity detects players standing on the base box or extra boxes, carries them with ship movement/yaw changes, corrects small upward deck movements, and keeps fall distance reset while the player remains on the deck. Use broad, flat extra boxes for carrier decks and set `PreventWaterBobbing = true` when a stable carrier surface is more important than visible buoyancy.

Carrier and vehicle-on-vehicle behavior uses the shared rack system. Parent ships define compatible parking/launch slots with `AddRack`, and child aircraft or vehicles can opt into specific parent racks with `RideRack`. Child vehicles can set `CanMountShip = false` to opt out of all ship/carrier racks, which is useful for oversized aircraft such as heavy bombers. Ship racks launch carried aircraft with forward/vertical assist and temporary no-collision grace against the carrier; non-launch dismounts can fall back to parachute behavior when there is no safe surface below.

USS Gerald R. Ford has an angled approach deck, six jet racks for the supported Hornet, Super Hornet and F-35C variants, and one rotorcraft rack. Kiev has an offset VTOL deck with three Yak-38 racks and two helicopter racks. The Ticonderoga-class cruiser's aft pad has one SH-60 rack. To park or launch, use **Load vehicle rack** and **Unload vehicle rack** in Minecraft Controls. The decks use ship collision for aircraft recovery. Elevator outlines and Ford's arresting-wire markings are visual features. Ford's launch lanes use the shared rack launch assist.

For separately aimed mounts that share ammunition definitions, write `weapon@station` in `AddWeapon` and the matching `AddPartWeapon`. Keep a station's barrel entries together so they share a cooldown and cycle between muzzles. Named `AddWeapon` stations accept three optional trailing coordinates for the muzzle pivot's local X, Y and Z. With a shared yaw and pitch pivot and a rest heading of 0, 90, -90 or 180 degrees, the configured shot origins follow the animated barrels. Bismarck uses these fields for its four main turrets, six secondary turrets and five playable anti-aircraft mounts.

Submarine behavior is implemented on the ship entity. Toggling the ship VTOL/Extra mode starts diving when the ship is submerged, disables normal floating while diving, and enables **Submarine ascend** and **Submarine descend** depth controls. Diving submarines apply bounded vertical acceleration, clamp vertical speed, and damp vertical motion when no depth key is pressed. This is current ship behavior rather than a separate submarine config type.

### WWII submarines

The Drafting Table's World War II filter includes the Type VIIC, Type IXC, Gato, Balao, British T-class Group I, Soviet S-class Series IX-bis, and Japanese I-15-class Type B1. The T-class retains its 1938 service year with a filter override for its wartime fit.

Enter the water before toggling **Extra** at the helm. Use **Submarine ascend** and **Submarine descend** (Up and Down Arrow by default) to change depth. Toggle **Extra** again to restore normal flotation. The helm selects and fires the fixed bow and, where fitted, stern torpedo banks. Each bank cycles through its tube positions and has its own ammunition allocation. A second player can operate the deck gun. The third seat is a passenger position.

Each boat uses one configured horizontal speed limit across both modes. The shared ship system represents diesel-electric propulsion with animated propellers and a fuel supply. The I-15's hangar and catapult are modeled exterior features. Vehicle and weapon definitions record the historical references and gameplay values.

## Minimal ship config

```ini
displayname = Minimal Boat
Category = EXAMPLE.SHIP
addtexture = minimal_boat
AddSeat = 0.0, 0.8, 0.0
HUD = plane
float = true
speed = 0.45
maxhp = 140
PreventWaterBobbing = true
```
