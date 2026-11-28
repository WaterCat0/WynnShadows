package com.wynnculling;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.text.Text;

/**
 * The mod's screen in ModMenu.
 *
 * <p>Listed as a {@code modmenu} entrypoint in {@code fabric.mod.json} rather than referenced from
 * the mod body, so that with ModMenu or Cloth Config missing this class is never loaded and the mod
 * still runs on its properties file.
 *
 * <p>Values apply when you save. The mode is the same three-way choice the classifier reads, and
 * Debug Mode is the switch that turns culling off while keeping the measurements.
 */
public final class WynnModMenu implements ModMenuApi {

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> {
			ConfigBuilder builder = ConfigBuilder.create()
					.setParentScreen(parent)
					.setTitle(Text.literal("WynnCulling"));

			ConfigEntryBuilder entries = builder.entryBuilder();

			ConfigCategory culling = builder.getOrCreateCategory(Text.literal("Culling"));

			culling.addEntry(entries
					.startEnumSelector(Text.literal("Mode"), CullSettings.Mode.class, CullSettings.mode())
					.setDefaultValue(CullSettings.Mode.CULL_ALL)
					.setEnumNameProvider(mode -> Text.literal(switch ((CullSettings.Mode) mode) {
						case CULL_ALL -> "Everything but you";
						case SELECTIVE -> "Selective (ranges)";
						case KEEP_PLAYERS -> "Keep real players";
					}))
					.setTooltip(Text.literal(
							"Everything but you: the shadow map reduced to one caster. Default.\n"
									+ "Selective: identity rules plus the ranges below, no blanket drop.\n"
									+ "Keep real players: real players keep shadows, the rest are dropped.\n"
									+ "With EntityCulling installed, everything it hides loses its shadow\n"
									+ "whatever the mode and however close it is."))
					.setSaveConsumer(CullSettings::setMode)
					.build());

			culling.addEntry(entries
					.startIntSlider(Text.literal("Decor range"), (int) CullSettings.decorRange(), 0, 256)
					.setDefaultValue(64)
					.setTooltip(Text.literal(
							"Blocks before a stand, item/text/block display, frame or painting stops\n"
									+ "casting a shadow. Selective mode only. 0 turns the rule off."))
					.setTextGetter(v -> Text.literal(v + " blocks"))
					.setSaveConsumer(v -> CullSettings.setDecorRange(v))
					.build());

			culling.addEntry(entries
					.startIntSlider(Text.literal("Model range"), (int) CullSettings.modelRange(), 0, 256)
					.setDefaultValue(64)
					.setTooltip(Text.literal(
							"Blocks before Wynncraft's mob-built models (mounts, dragons, chickens,\n"
									+ "pets, crafting stations) stop casting shadows. 0 turns the rule off."))
					.setTextGetter(v -> Text.literal(v + " blocks"))
					.setSaveConsumer(v -> CullSettings.setModelRange(v))
					.build());

			ConfigCategory diagnostics = builder.getOrCreateCategory(Text.literal("Diagnostics"));

			if (!Diag.present()) {
				// Release jar: the pack that does the measuring is not in it, so the toggles would
				// be two switches that write a file and change nothing.
				diagnostics.addEntry(entries
						.startTextDescription(Text.literal(
								"This is the release build: it does not contain the measurement pack,\n"
										+ "so the probe and Debug Mode are not available here. Install the -dev\n"
										+ "jar to measure."))
						.build());
			} else {
				diagnostics.addEntry(entries
						.startBooleanToggle(Text.literal("Probe"), CullSettings.probe())
						.setDefaultValue(false)
						.setTooltip(Text.literal(
								"Log measured fps, shadows dropped and what is in view, every 5 seconds.\n"
										+ "Compare two runs at the same spot to see what culling buys."))
						.setSaveConsumer(CullSettings::setProbe)
						.build());

				diagnostics.addEntry(entries
						.startBooleanToggle(Text.literal("Debug Mode"), CullSettings.debug())
						.setDefaultValue(false)
						.setTooltip(Text.literal(
								"Measure without culling: nothing is hidden, and the probe reports what\n"
										+ "the current mode would have hidden, broken down by rule, plus the\n"
										+ "cost of the check per entity. This is what to turn on when culling\n"
										+ "seems to do nothing."))
						.setSaveConsumer(CullSettings::setDebug)
						.build());

				// Debug Mode logs on its own. Probe is the other way round: measure while culling.
				// Worth saying in the screen, because the two look like they do the same thing.
				diagnostics.addEntry(entries
						.startTextDescription(Text.literal(
								"Debug Mode logs without Probe. Use Probe instead when you want the fps line\n"
										+ "with culling switched on."))
						.build());
			}

			builder.setSavingRunnable(CullSettings::save);
			return builder.build();
		};
	}
}
