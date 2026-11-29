# Vehicle modeling standards

## References and established assets

- Inspect each affected vehicle independently. Compare the complete model against photographs, drawings, or preserved examples of the represented variant. Treat reported defects as a starting point and inspect related and recently added vehicles for the same problems.
- Use established high-quality MCHeli Overdrive models as visual benchmarks. Before changing an existing model, inspect the original and compare any replacement with both the original geometry and real-world references. Preserve accurate geometry and restore it if a replacement reduces visual accuracy. Never simplify established geometry solely to make procedural generation easier.
- Identify every vehicle that uses a shared model, texture, or other asset before overwriting it. Preserve established visual quality when deriving new variants. Process related vehicles together, sharing accurate platform geometry and depicting documented variant differences with the appropriate exterior parts. Preserve vehicle IDs and saved-world compatibility when consolidating assets.

## Exterior quality and verification

- Match the level of geometric detail across the major components. Pair detailed chassis with equally detailed turrets and superstructures. Use sufficient geometry for complex curved and cast surfaces, and check silhouette, dimensions, and the proportions of individual components against the references. Use low-poly modeling to optimize accurate shapes.
- Check that parts connect to their mounts, animate around the correct pivots, and remain visually connected when moving. Verify that intended wheel and track contact surfaces align with the ground. Check the represented variant's suspension, rigging, and exterior fittings where applicable.
- Use consistent textures and materials across compatible surfaces. Align camouflage where it is intended to continue across panels. Correct stretched UVs, incorrect texture mapping, and material mismatches.
- Complete reference research, geometry, textures, and model-dependent configuration for each family before moving to the next. Reconstruct geometry when cosmetic corrections cannot resolve proportion, silhouette, or recognition defects.
- Judge the complete assembled model in Minecraft, from representative angles and with moving parts exercised where applicable. Check how it sits on the ground, how its materials read together, and how the vehicle looks at normal play distances. Successful asset loading is a separate check. Report remaining defects, missing references, and unfinished or visually unverified models.

## Crewed aircraft interiors

- Give every crewed aircraft a modeled and textured cockpit, including its floor, walls, and visible framing. Model pilot and copilot seats as applicable, visible instrument panels and flight controls, and relevant center and side consoles. Align the interior with the canopy and windows so the cockpit is visible through the glazing.
- Align player seats and cameras with the interior. Verify occupied views and intended camera motion in game. Correct camera clipping through interior surfaces and exterior surfaces intruding into the cockpit view.
- Model accessible or visible passenger and cargo areas to match the represented configuration. Include applicable passenger seating, cargo space, floors, walls, ceilings, bulkheads, doors, and loading ramps. Preserve existing door and ramp animations and verify the fit in both open and closed positions.
- Match the interior detail of comparable established aircraft. Reuse compatible geometry across variants. Use geometry for major structures and textures for small instruments and surface details. Limit geometry for components that players cannot see. These crewed interior requirements apply only to crewed aircraft.
