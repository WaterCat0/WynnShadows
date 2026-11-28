package com.wynnshadows;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The ModMenu entry point.
 *
 * <p>Registered as a {@code modmenu} entrypoint in {@code fabric.mod.json}, so this class is only
 * loaded when ModMenu is installed. It names no Cloth Config type itself: the screen lives in
 * {@link WynnShadowsClothScreen} and is only instantiated when the {@code cloth-config} mod is
 * present. ModMenu does not depend on Cloth Config, so both checks are needed to keep the mod
 * launching on any combination.
 */
public final class WynnShadowsModMenu implements ModMenuApi {

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
			// No Cloth Config: the sliders cannot be drawn. The mod still works from its file.
			return parent -> null;
		}
		return parent -> new WynnShadowsClothScreen().create(parent);
	}
}
