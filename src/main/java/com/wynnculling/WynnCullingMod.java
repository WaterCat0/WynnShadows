package com.wynnculling;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WynnCullingMod implements ClientModInitializer {

	public static final String MOD_ID = "wynnculling";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static int lastLoggedCulled = -1;

	public static void onCullPass(int culledCount) {
		if (culledCount == lastLoggedCulled) {
			return;
		}
		lastLoggedCulled = culledCount;
		LOGGER.info("[WynnCulling] culled {} fake players/NPCs this frame", culledCount);
	}

	@Override
	public void onInitializeClient() {
		LOGGER.info("[WynnCulling] active — identity-based fake-player/NPC cull enabled");
	}
}
