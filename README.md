# WynnShadows

Drops far-away entity shadows from the shader shadow map on Wynncraft, so a shader pack has less
shadow work to do each frame. Nothing leaves the screen. Only casters past your distance lose their
shadow.

Needs Iris or WynnIris. With no shader pack running there is no shadow map to trim, so the mod
stays idle and changes nothing.

## In game

![Detlas with Solas Shader, both sliders at 0](screenshots/detlas-solas-0-distance.png)

Detlas, Solas Shader V3.9, player and decor distance both at 0, which drops every other player's
shadow and every NPC's shadow regardless of how close they are.

## Settings

Two sliders in ModMenu, saved to `config/wynnshadows.properties`.

| Setting | Covers | Default |
| --- | --- | --- |
| Player distance | other players | 64 blocks |
| Decor distance | NPCs, mobs, custom models, stands, displays, frames | 32 blocks |

Both sliders run from 0 to 256, and then one more stop that reads `inf`.

- **0** is the aggressive end: that whole group loses its shadow, at any distance.
- **1 to 256** is a distance in blocks. A caster past it loses its shadow, one closer keeps it.
- **`inf`** turns the mod off. Nothing is dropped at any distance, so shadows behave exactly as
  they would without the mod installed.

You and whatever you are riding always keep your shadow, wherever the sliders sit.

## Install

Minecraft 1.21.11 and Fabric Loader 0.18.1 or newer. Drop the jar in `mods/`.

ModMenu and Cloth Config are optional. Without them the mod still culls, reading its properties file,
and has no settings screen.

## How it works

Iris builds the shadow map by walking every entity through `EntityRenderDispatcher.shouldRender`, the
same gate the camera pass uses. The mod hooks that method, asks Iris whether a shadow map is being
built, and answers no for a caster past its distance. Outside a shadow pass it never culls.

Iris can leave its shadow flag stuck on after a throw. Culling on a stuck flag would remove every
shadow, so a flag that stays on for over a second across more than 20,000 entities is ignored, and
culling stops until it clears.

Distance is the only rule, so an entity behind a wall next to you keeps its shadow.

## Build

```
./gradlew build
```

One jar in `build/libs`, and 46 rule checks. MIT licence.

## AI disclosure

This mod was made with the help of AI. The code and this README came out of that, reviewed and
tested by hand.
