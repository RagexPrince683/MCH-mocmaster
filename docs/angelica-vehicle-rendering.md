# Angelica vehicle rendering

MCHeli's OBJ and MQO loaders both retain named groups in `W_GroupObject`. Body
rendering selects `$body` (or the complete model when it has no separate body).
Animated parts select their own external model or `$partName` group after applying
the configured pivot, rotation and translation. Textures, UVs, normals and model
coordinates belong to the same retained mesh in both cases.

## Invisible bodies: MCHeli #703

Angelica 2.2.30's `GLStateManager.glInterleavedArrays(int, int, long)` returns
immediately when its fixed-function shader is inactive. An Iris shader-pack program
is such a case. The old group renderer bound a VBO and relied on this call to set
all vertex pointers, so a draw could use disabled or stale position/UV/normal
arrays. It did not throw a Java exception, so the Tessellator fallback did not run.
The animated-part compatibility path already submitted explicit attributes through
Tessellator, explaining the visible wheels, gear and weapons.

The group renderer now sets conventional position, UV and normal pointers
explicitly. A private, shared VAO isolates pointers and array enables from other
renderers; older OpenGL implementations without VAOs use a client-state scope.
The caller's VAO, array-buffer binding and client texture unit are restored. Color
and lightmap coordinates remain current attributes, rather than stale arrays.
No shader program, framebuffer, material, culling or depth policy is changed.
Angelica can derive its own extended shader attributes from these conventional
pointers. Static and animated groups reuse the existing mesh buffers; the public
`render*Transformed` entry points no longer stream the mesh through Tessellator.

The in-entity LOD fallback calls the same body/part renderers and receives this fix.
The late extended-range pass uses its own explicit attributes and current
matrix/color uniforms. A second defect let Angelica's shadow draws mark a vehicle
as submitted to the main scene. In particular, the shadow-stage DH-depth fallback
could claim ownership before the main pass deferred the real model to LOD, leaving
no visible model. An optional reflective shadow-pass query now excludes those
submissions from main-scene ownership. Shadow rendering uses the full normal model
without changing the entity's LOD selection. The late pass remains separate, including its distance selection,
fading, extended projection, Minecraft/DH depth comparisons and composition.
An identical visible symptom alone does not prove that this late pass is faulty.

## Landing gear: Angelica #1935

`renderLandingGear` applies the interpolated gear angle around each configured
pivot, then submits the selected group under that matrix. A VBO stores model-space
vertices, not an animation pose. Angelica's draw wrapper synchronizes the current
model-view state before drawing; the late LOD pass uploads that matrix per group.
There is no MCHeli display list or CPU-transformed geometry cache in this path.

The bundled `il76ua` definition supplied zero axes for all three gear groups.
The three Tu-95 definitions (`tu95org`, `tu95ms`, `tu95k22`) supplied zero axes for
both main gear assemblies, while the nose gear and doors had valid axes. These
groups cannot produce a defined rotation. Adding a Tessellator workaround cannot
repair that input. The definitions now supply valid axes; the IL-76's two main
pivots also match their respective mesh sides. Names, models, animation rates,
gear state, packets and saves retain their existing identities. Sliding landing
gear uses the same interpolated angle as rotating gear, and each gear matrix is
restored in `finally`.

This definition defect and #703 are separate causes. It does not establish that
every historical #1935 reproduction with different, nonzero-axis content has the
same cause. Editable/addon definitions override bundled content: retain custom
edits, but correct their gear axes/pivots separately if they contain the old values.

## Reproducing regressions

Use Forge 1.7.10, Java 8, UniMixins and the production MCHeli JAR. Add Angelica and
its required libraries only for the Angelica cases. MCHeli has no hard Angelica,
shader-pack or Distant Horizons dependency. Keep music at zero in test clients.

1. In a disposable creative world, place an IL-76, a Tu-95, a helicopter, a tank,
   a ship and a stationary turret. Test without Angelica, with Angelica and no
   shader pack, and with Complementary and BSL separately.
2. Inspect full bodies and attachments near the camera, then cross the normal LOD
   boundary and move beyond normal entity tracking. Repeat with DH installed.
   Bodies must not lose their main mesh, change size or draw through terrain.
3. With aircraft safely airborne, use the normal gear key to retract and extend
   gear. Observe the beginning, middle and end of both directions. Repeat with
   `EnableAircraftLODRender` disabled and enabled, and inspect distant snapshots.
4. Exercise rotors, wings/nozzles, hatches, turrets and steering, including a model
   with external part files and one with named groups in the body. Compare first
   and third person and inspect adjacent entities/terrain for state contamination.
5. Check transparent textures, paint/skin overlays, self-occlusion and terrain
   occlusion. Measure many-vehicle CPU/GPU costs separately from debugger-driven
   correctness checks; debugger pauses are not performance measurements.

Sources: [MCHeli #703](https://github.com/RagexPrince683/MCH-mocmaster/issues/703),
[Angelica #1935](https://github.com/GTNewHorizons/Angelica/issues/1935), and
[Angelica 2.2.30 GLStateManager](https://github.com/GTNewHorizons/Angelica/blob/2.2.30/glsm/src/main/java/com/gtnewhorizons/angelica/glsm/GLStateManager.java).
