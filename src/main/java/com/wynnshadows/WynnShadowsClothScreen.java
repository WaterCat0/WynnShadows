package com.wynnshadows;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import net.minecraft.client.gui.screen.Screen;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.text.Text;

/**
 * The two sliders, in a Cloth Config screen.
 *
 * <p>Kept apart from {@link WynnShadowsModMenu} on purpose. This class names Cloth Config types, so
 * touching it without Cloth Config installed fails to link. ModMenu does not depend on Cloth, so a
 * player can have one without the other; the entry point only loads this class after checking the
 * {@code cloth-config} mod is present, which keeps that combination to "no settings screen"
 * instead of a crash on launch.
 */
public final class WynnShadowsClothScreen implements ConfigScreenFactory<Screen> {

	@Override
	public Screen create(Screen parent) {
		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Text.literal("WynnShadows"));
		ConfigEntryBuilder entries = builder.entryBuilder();
		ConfigCategory culling = builder.getOrCreateCategory(Text.literal("Culling"));

		culling.addEntry(entries
				.startTextDescription(Text.literal(
						"You and whatever you are riding always keep your shadows."))
				.build());

		culling.addEntry(entries
				.startIntSlider(Text.literal("Player distance"), CullSettings.sliderStop(CullSettings.playerRange()), 0,
						CullSettings.OFF_RANGE)
				.setDefaultValue(64)
				.setTooltip(Text.literal(
						"Blocks another player keeps their shadow. Past it their shadow is dropped.\n"
								+ "0 drops every other player's shadow. inf turns the mod off."))
				.setTextGetter(WynnShadowsClothScreen::rangeLabel)
				.setSaveConsumer(CullSettings::setPlayerRange)
				.build());

		culling.addEntry(entries
				.startIntSlider(Text.literal("Decor distance"), CullSettings.sliderStop(CullSettings.decorRange()), 0,
						CullSettings.OFF_RANGE)
				.setDefaultValue(32)
				.setTooltip(Text.literal(
						"Blocks everything else keeps its shadow: NPCs, mobs, custom models,\n"
								+ "stands, item and text displays, frames. Past it the shadow is dropped.\n"
								+ "0 drops all of them. inf turns the mod off."))
				.setTextGetter(WynnShadowsClothScreen::rangeLabel)
				.setSaveConsumer(CullSettings::setDecorRange)
				.build());

		builder.setSavingRunnable(CullSettings::save);
		return builder.build();
	}

	/** The top of a slider is spelled inf: it drops nothing, so it reads as no limit. */
	private static Text rangeLabel(int blocks) {
		return Text.literal(CullSettings.isUnlimited(blocks) ? "inf" : blocks + " blocks");
	}
}
