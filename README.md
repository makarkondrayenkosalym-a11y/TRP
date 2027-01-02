# TRP

Version 1.7.0

Version 1.6.0

Standalone Forge 1.20.1 mod featuring a cinematic three-legged walker.

- Uses the supplied Blockbench geometry and connected bone hierarchy.
- Renders at approximately 55 blocks tall.
- Has a compact ground-navigation body so the visual scale does not trap pathfinding.
- Uses three separate multipart hitboxes, one following each leg.
- Detects survival players at up to 256 blocks when the elevated optic has a clear line through foliage; solid terrain and buildings still block sight.
- Remembers a target for up to 60 seconds after line of sight is lost, continuing toward the player's live position.
- Periodically scans for targets instead of ray-testing every player every tick.
- Breaks up to three ordinary blocks every few ticks in a three-block-high forward corridor, allowing it to bulldoze through forests and common terrain/building materials.
- Preserves unbreakable blocks, fluids, and blocks with inventories/block entities; destroyed blocks do not generate drops.
- Uses a higher step height and stronger movement speed for more capable traversal.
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
