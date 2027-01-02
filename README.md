# TRP

Version 1.6.0

Standalone Forge 1.20.1 mod featuring a cinematic three-legged walker.

- Uses the supplied Blockbench geometry and connected bone hierarchy.
- Renders at approximately 55 blocks tall.
- Has a compact ground-navigation body so the visual scale does not trap pathfinding.
- Uses three separate multipart hitboxes, one following each leg.
- Tracks visible survival players from the elevated optic and remembers a target briefly behind cover.
- The optic now turns independently from the chassis and slowly scans the horizon while idle.
- Uses a synchronized three-phase gait with three principal animated joints per leg.
- Adds stronger body compression, lateral weight transfer and counter-sway exactly at the stance transition when a foot touches down.
- Adds terrain dust, surface debris, smoke, and a heavy footfall sound.
- Samples terrain height below all three visual feet on the server and synchronizes smoothed support offsets without forcing unloaded chunks to load.
- Adapts each knee and ankle to its foot's local ground height, including while standing still.
- Tilts the chassis to the support plane calculated from the three sampled foot positions, with subtle counter-rotation in the optic assembly.
- Uses each synchronized foot height for impact positioning and distance-based camera shake.
- Adds local camera shake that becomes weaker with distance from each landing.
- Generates a brighter weathered steel UV atlas from the original mesh at build time.
- Uses a layered amber optic halo and bright lens core.
- No attacks or unrelated gameplay systems. A focused eye-beam system is reserved for a later version.

Minecraft 1.20.1 · Forge 47.2.0 · Java 17
