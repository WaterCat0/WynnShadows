package com.wynnculling;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;

public class WynnCullingMod implements ClientModInitializer {

	public static final String MOD_ID = "wynnculling";
	public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

	private static volatile long skips;

	@Override
	public void onInitializeClient() {
		// The file is read in WynnConfig's static block; this re-read adopts it explicitly and
		// creates the file with defaults the first time the mod runs.
		WynnConfig.load();
		LOGGER.info("[WynnCulling] mode {} | shader mod: {} | {} | probe {} | debug {}",
				CullSettings.describe(), IrisShadow.source(), EntityCullingBridge.describe(),
				CullSettings.probe() ? "on" : "off", CullSettings.debug() ? "on" : "off");
		LOGGER.info("[WynnCulling] settings: {}", WynnConfig.path());
		if (CullSettings.debug()) {
			LOGGER.info("[WynnCulling] debug mode is on: nothing will be hidden, the log will show"
					+ " what the current mode would have hidden");
		}
		EntityClassifier.reset();
		EntityCullingBridge.refresh();
	}

	/** Once per rendered frame, from the client render hook. */
	public static void onFrame(MinecraftClient mc) {
		if (!CullSettings.probe() && !CullSettings.debug()) {
			// Idle. Restart the window rather than leave it running, or the first line after
			// switching the probe on covers every frame since launch and reports a nonsense fps.
			WynnCullingProbe.restartWindow();
			if (!DebugStats.empty()) {
				DebugStats.reset();
			}
			return;
		}
		WynnCullingProbe.frame(mc);
	}

	/**
	 * One entity skipped in a shadow pass. This is the hot path: it runs per entity per pass, so
	 * it does nothing but increment.
	 */
	public static void onShadowSkip() {
		skips++;
	}

	/** Read and clear the shared counter. Called from the probe, never from the render loop. */
	static long takeSkips() {
		long v = skips;
		skips -= v;
		return v;
	}

	public static void onShutdown() {
		WynnCullingProbe.summary(LOGGER);
	}
}
