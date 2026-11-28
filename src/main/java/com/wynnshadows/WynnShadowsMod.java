package com.wynnshadows;

import net.fabricmc.api.ClientModInitializer;

public class WynnShadowsMod implements ClientModInitializer {

	public static final String MOD_ID = "wynnshadows";
	public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		WynnShadowsConfig.load();
	}
}
