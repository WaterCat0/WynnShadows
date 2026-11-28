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
| Everything but you | Every caster except the local player, real players included. Default |
| Selective | NPCs, fake players and stands, plus decor past `decorRange` and mob-built models past `modelRange` |
| Keep real players | Everything except real players, who keep their shadows |

## EntityCulling integration

[EntityCulling](https://github.com/tr7zw/EntityCulling) path-traces entities and hides the ones
behind walls, but it does that in `LevelRenderer` while extracting entities for the camera. Iris
builds the shadow map in a separate pass through `EntityRenderDispatcher.shouldRender`, so
everything EntityCulling hides still casts a shadow. Two mods, one gap.

With EntityCulling installed, this mod reads its per-entity verdict and applies it in the shadow
pass:

- EntityCulling hid the entity: its shadow goes, whatever the distance and whatever the mode.
  A crafting station behind a wall two blocks away is exactly the case the ranges cannot touch.
- EntityCulling says visible, or the entity is outside the camera frustum, or it is past
  EntityCulling's own `tracingDistance` (128 blocks by default): there is nothing to reuse, so the
  mode and the ranges decide. Past its range EntityCulling marks everything visible without
  tracing, which is not an answer.

The verdict is read from EntityCulling's own `Cullable` interface and its `tracingDistance` from
its config, both looked up by name at runtime. The frustum check comes first because it is cheap
and because an entity the camera cannot see cannot be traced. A hidden entity keeps its shadow if
the shadow pass is not looking at it either, which is what the distance rules already handle. EntityCulling is not a dependency: without it the
mod runs on the ranges alone, and a future EntityCulling release that renames the interface turns
the integration off with one line in the log instead of a crash. The startup line says which
happened:

```
[WynnCulling] mode everything but you | shader mod: WynnIris via public API | EntityCulling 1.12.2, verdicts reused inside 128b | probe on | debug on
```

`decorRange` covers armor stands, item, text and block displays, interaction entities, frames and
paintings. `modelRange` covers the mobs Wynncraft builds custom models from: mounts, dragons,
chickens, pets, guild banners, crafting stations. Set either to 0 to switch that rule off.

## Debug Mode

Debug Mode exists only in the dev jar. It runs the whole decision and then keeps the entity anyway.
Nothing is hidden, and the probe reports what the current mode would have hidden, which rule
matched, and what the check cost per entity:

```
[WynnCulling] fps=214 vanilla=214 shadow-skips/s=0 mode=selective (decor 64b, models 64b), debug: nothing hidden would-cull/s=41200 gate=310ns/entity (0.7% of frame) scene=chunks=441 entities=812 at=124/-2108/-1320
[WynnCulling/debug] by rule: identity rule=190, past decor range=88, under an NPC nameplate=64 | slowest check 21400ns | in view: item_display x301, text_display x188, armor_stand x96, villager x41
```

That is the log to send with a bug report, and the one to read when culling seems to do nothing:
`would-cull/s=0` with a full plaza means the settings do not match the scene, not that the mod is
faster than it looks. Turning on Debug Mode alone is enough to get both lines; the separate Probe
switch keeps the measurement line running with culling enabled, which is what you want when
comparing two real runs. With the release jar installed, a leftover `debug=true` in the properties
file is ignored with a warning: honouring it there would hide every cull and look like a broken mod.

### When the measurement line loses its counters

The line drops `would-cull/s` and `gate=` on its own when no entity reached the gate in that window:

```
fps=200 vanilla=211 shadow-skips/s=0 mode=everything but you, debug: nothing hidden scene=...   ← no counters
```

That is not the mod turning itself off. Iris sets `ShadowRenderer.ACTIVE = true` before it builds
the shadow map, and the classifier only records a verdict inside that window, so a window where the
shadow pass did not run classifies nothing and has nothing to report. It happens in a menu, during a
resource reload, and whenever a shader pack leaves entity shadows out. Nothing is wrong and there is
nothing to fix: the line is saying the shadow pass was not there to thin.

The pack decides that, not the mod. `shadowEntities` defaults to `true` when a pack does not mention
it, so most packs do draw entity shadows. A pack that sets `ENTITY_SHADOWS_ENABLED=0`, or exposes it
only in a high preset, draws none, and then there is no entity shadow work to remove. Solas for
instance puts `SHADOW_ENTITIES` in its `ULTRA` profile only, so on `HIGH` it draws no entity shadows
at all. Check the pack's shadow settings before concluding the mod stopped working.

One of these has not been confirmed. On the session that produced this section, switching from
`I Like Vanilla` to `Solas` on `HIGH` was followed by the counters going quiet for the rest of the
run, and Solas on `HIGH` does not fire `SHADOW_ENTITIES`. That is consistent, but the run also
changed scene and coordinates at the same time, so it is not proven. If the counters stay off with a
pack whose entity shadows are on, that is a bug and worth reporting with both log lines.

The startup line names the source that answers the shadow-pass question:

```
[WynnCulling] mode everything but you | shader mod: WynnIris via public API | EntityCulling 1.12.2, verdicts reused inside 128b | probe on | debug on
```

`via public API` is `IrisApi.isRenderingShadowPass()`. `via ShadowRenderingState` means the API was
missing and the fallback answered. Both read the same `ShadowRenderer.ACTIVE` field, so neither can
be right when the other is wrong.

To compare, stand still in one spot, note the coordinates, run one mode for 30 seconds, then the
other. Change the mode second so the entity count stays put: last session's numbers drifted because
the scene grew from 541 to 809 entities while the modes ran in fixed order.

## Build

Two artifacts come out of one build, and they differ only by the measurement package
(`com/wynnculling/diag`):

```
./gradlew build          # both jars in build/libs, plus 83 rule checks
```

| Jar | Size | Contents |
| --- | --- | --- |
| `wynnculling-mc1.21.11-0.1.0.jar` | release | the mod: gate, classifier, rules, config, screen |
| `wynnculling-mc1.21.11-0.1.0-dev.jar` | dev | release plus the probe and debug counters |

Install the release jar to play. Install the dev jar when you want the fps line, `would-cull/s`,
the per-rule breakdown and the gate cost: those come from the measurement pack, which is not in
the release jar at all. The core reaches it through `Diagnostics`, a one-method-per-event seam
(`frame`, `skipped`, `record`, `shutdown`); `Diag` looks the pack up by name at startup and leaves
a no-op stub in place when it is absent. So a release jar carries no probe code, no debug counters,
and no per-frame work beyond four interface calls that do nothing.

Debug Mode and Probe are hidden in the config screen of a release build rather than shown as two
switches that write a file and change nothing.

Drop the jar in `mods/`. Cloth Config and ModMenu are compile-only, so the mod launches without
either and simply has no settings screen.

## Reference source

`reference/EntityCulling` and `reference/Iris` are shallow clones, kept so the integration can be
checked against real code instead of guesswork. They are not built or shipped; `reference/` is
ignored by git.

## Known limits

- Shadow-only. If the entity work turns out not to be the bottleneck, this mod cannot help; the
  next thing to look at is geometry and shader passes, not more culling.
- Entity ids only climb, so the verdict cache drops everything once it reaches 8192 entries.
  A reload of the world clears it too.
- The NPC nameplate rule reads private-use glyphs in text displays. A server that stops using them
  turns the rule off without notice.
- The EntityCulling integration reads a boolean that its culling thread writes. A verdict can be one
  cull pass old (about 10 to 20 ms), which is the same lag its own camera pass sees. That is why it
  also honours `isForcedVisible`, so a shadow never disappears before the entity does.
- EntityCulling's `skipEntityCulling` debug switch is not read. Turning that on leaves the verdicts
  stale, so turn this mod's Debug Mode on instead; it culls nothing and measures properly.
