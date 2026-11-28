package com.wynnculling;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;

public class WynnCullingMod implements ClientModInitializer {

	public static final String MOD_ID = "wynnculling";
	public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

	/** The measurement pack, or the no-op stub in the release jar. Set once at init. */
	private static volatile Diagnostics diag = Diagnostics.NONE;

	@Override
	public void onInitializeClient() {
		// The file is read in WynnConfig's static block; this re-read adopts it explicitly and
		// creates the file with defaults the first time the mod runs.
		WynnConfig.load();
		Diag.install();
		diag = Diag.measurement();
		LOGGER.info("[WynnCulling] mode {} | shader mod: {} | {} | diagnostics {} | debug {}",
				CullSettings.describe(), IrisShadow.source(), EntityCullingBridge.describe(),
				Diag.present() ? "on" : "not in this build",
				CullSettings.debug() && Diag.present() ? "on" : "off");
		LOGGER.info("[WynnCulling] settings: {}", WynnConfig.path());
		if (CullSettings.debug() && !Diag.present()) {
			// Debug Mode hides every cull, so honouring a leftover debug=true in a build that
			// cannot measure would look exactly like a broken mod. Ignore it and say so.
			LOGGER.warn("[WynnCulling] debug=true in the properties file is ignored: this build has"
					+ " no measurement pack, and culling is on. Install the -dev jar to measure.");
		}
		EntityClassifier.reset();
		EntityCullingBridge.refresh();
	}

	/** Once per rendered frame, from the client render hook. */
	public static void onFrame(MinecraftClient mc) {
		diag.frame(mc);
	}

	/**
	 * One entity skipped in a shadow pass. This is the hot path: it runs per entity per pass, so
	 * it does nothing but increment, and does nothing at all in the release jar.
	 */
	public static void onShadowSkip() {
		diag.skipped();
	}

	public static void onShutdown() {
		diag.shutdown();
	}
}
