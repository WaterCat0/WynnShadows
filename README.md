# WynnCulling

Client-side Fabric mod for Wynncraft 1.21.11. It thins entities out of the shader shadow map and
leaves the camera pass alone, so nothing disappears from the screen: the plaza looks the same, the
shadows of distant decor and of the custom models Wynncraft builds stop being drawn.

The mod does nothing without a shader mod, since a vanilla client has no separate shadow pass to
thin. Iris and the WynnIris fork both work; the shadow flag is read through Iris' public API and
falls back to `ShadowRenderingState` when the API is missing.

## Settings

Open ModMenu and pick WynnCulling. Values save when you hit Done and persist in
`config/wynnculling.properties`.

| Mode | What it drops from the shadow map |
| --- | --- |
| Selective | NPCs, fake players and stands, plus decor past `decorRange` and mob-built models past `modelRange` |
| Everything but you | Every caster except the local player, real players included |
| Keep real players | Everything except real players, who keep their shadows |

`decorRange` covers armor stands, item, text and block displays, interaction entities, frames and
paintings. `modelRange` covers the mobs Wynncraft builds custom models from: mounts, dragons,
chickens, pets, guild banners, crafting stations. Set either to 0 to switch that rule off.

## Debug Mode

Debug Mode runs the whole decision and then keeps the entity anyway. Nothing is hidden, and the
probe reports what the current mode would have hidden, which rule matched, and what the check cost
per entity:

```
[WynnCulling] fps=214 vanilla=214 shadow-skips/s=0 mode=selective (decor 64b, models 64b), debug: nothing hidden would-cull/s=41200 gate=310ns/entity (0.7% of frame) scene=chunks=441 entities=812 at=124/-2108/-1320
[WynnCulling/debug] by rule: identity rule=190, past decor range=88, under an NPC nameplate=64 | slowest check 21400ns | in view: item_display x301, text_display x188, armor_stand x96, villager x41
```

That is the log to send with a bug report, and the one to read when culling seems to do nothing:
`would-cull/s=0` with a full plaza means the settings do not match the scene, not that the mod is
faster than it looks. Turning on Debug Mode alone is enough to get both lines; the separate Probe
switch keeps the measurement line running with culling enabled, which is what you want when
comparing two real runs.

To compare, stand still in one spot, note the coordinates, run one mode for 30 seconds, then the
other. Change the mode second so the entity count stays put: last session's numbers drifted because
the scene grew from 541 to 809 entities while the modes ran in fixed order.

## Build

```
./gradlew build          # jar in build/libs, plus 76 rule checks
```

Drop the jar in `mods/`. Cloth Config and ModMenu are compile-only, so the mod launches without
either and simply has no settings screen.

## Known limits

- Shadow-only. If the entity work turns out not to be the bottleneck, this mod cannot help; the
  next thing to look at is geometry and shader passes, not more culling.
- Entity ids only climb, so the verdict cache drops everything once it reaches 8192 entries.
  A reload of the world clears it too.
- The NPC nameplate rule reads private-use glyphs in text displays. A server that stops using them
  turns the rule off without notice.
