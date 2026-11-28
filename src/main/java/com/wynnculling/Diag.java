package com.wynnculling;

/**
 * Looks for the measurement pack at startup and holds it, or holds the no-op stub.
 *
 * <p>The pack is a separate package, {@code com.wynnculling.diag}, that the release jar does not
 * contain. One lookup by name at init is the whole cost of that split: the core never has to know
 * whether it was built in. Everything below is a volatile read afterwards.
 */
public final class Diag {

	private static final String PROBE = "com.wynnculling.diag.WynnCullingProbe";

	private static volatile Diagnostics measurement = Diagnostics.NONE;
	private static volatile boolean present;

	private Diag() {}

	/** Called once, from the client initialiser, before anything asks for a measurement. */
	public static void install() {
		try {
			Class<?> type = Class.forName(PROBE);
			measurement = (Diagnostics) type.getDeclaredConstructor().newInstance();
			present = true;
		} catch (ClassNotFoundException e) {
			// The release jar. Nothing to measure, nothing broken.
			present = false;
		} catch (Throwable t) {
			// A pack that is present but cannot be built is a broken build, not a broken mod:
			// culling is the product and it has to keep working.
			WynnCullingMod.LOGGER.warn("[WynnCulling] measurement pack present but unavailable ({})",
					t.toString());
			present = false;
		}
	}

	public static Diagnostics measurement() {
		return measurement;
	}

	/** False in the release jar, which is what the config screen and the startup log report. */
	public static boolean present() {
		return present;
	}
}
