# TRP

A standalone Minecraft Forge 1.20.1 mod featuring one enormous three-legged walker.

## Behaviour

- Uses the geometry and bone hierarchy from the supplied Blockbench model.
- Stands roughly ten blocks tall in game.
- Walks toward the nearest visible player within 72 blocks.
- Uses a slow three-leg stride with staggered leg timing, subtle body settling, and delayed head movement to convey weight.
- Stops when close to the player and forgets a target after losing sight for a short time.
- Has no attacks, weapons, extra mobs, drops, or additional gameplay systems.

## Run

- Minecraft 1.20.1
- Forge 47.2.0
- Java 17

Use the Tripod Spawn Egg in the Spawn Eggs creative tab, or run `/summon trp:tripod`.

GitHub Actions builds the mod on each push to `main` and uploads the compiled JAR as a workflow artifact.
