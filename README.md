# WynnShadows

Drops far-away entity shadows from the shader shadow map on Wynncraft, so a shader pack has less
shadow work to do each frame. Nothing leaves the screen. Only casters past your distance lose their
shadow.

Needs Iris or WynnIris. With no shader pack running there is no shadow map to trim, so the mod
stays idle and changes nothing.

## Settings

Two sliders in ModMenu, saved to `config/wynnshadows.properties`.

| Setting | Covers | Default |
| --- | --- | --- |
| Player distance | other players | 64 blocks |
| Decor distance | NPCs, mobs, custom models, stands, displays, frames | 32 blocks |

A caster past its distance loses its shadow. Set 0 to drop the whole group. You keep your shadow, and
so does whatever you are riding or being carried by.

Past the pack's own `shadowDistance` the caster was already culled, so a larger value gains nothing.
The packs I tested use 64 to 512 depending on the preset.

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

One jar in `build/libs`, and 29 rule checks. MIT licence.
