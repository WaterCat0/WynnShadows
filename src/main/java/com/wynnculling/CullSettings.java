package com.wynnculling;

/**
 * Live settings. The config screen writes here, the properties file writes here at startup, and
 * the shadow-pass gate reads these fields directly.
 *
 * <p>They are plain volatile values because {@code shouldRender} touches them a few thousand
 * times per frame. {@link #save()} copies them to disk when the screen closes, so a restart comes
 * back to whatever was last chosen in game.
 */
public final class CullSettings {

	public enum Mode {
		/** Identity rules plus the two distance ranges. Default. */
		SELECTIVE,
		/** Every shadow caster except the local player is dropped, real players included. */
		CULL_ALL,
		/** Real players keep their shadows, everything else loses theirs. */
		KEEP_PLAYERS
	}

	private static volatile Mode mode = Mode.SELECTIVE;
	private static volatile double decorRange = 64.0;
	private static volatile double modelRange = 64.0;
	private static volatile boolean probe;
	private static volatile boolean debug;

	private CullSettings() {}

	static void adopt(Mode initialMode, double initialDecorRange, double initialModelRange, boolean initialProbe,
			boolean initialDebug) {
		mode = initialMode;
		decorRange = initialDecorRange;
		modelRange = initialModelRange;
		probe = initialProbe;
		debug = initialDebug;
	}

	public static Mode mode() {
		return mode;
	}

	public static double decorRange() {
		return decorRange;
	}

	public static double modelRange() {
		return modelRange;
	}

	public static boolean probe() {
		return probe;
	}

	public static void setProbe(boolean value) {
		probe = value;
	}

	/**
	 * Debug mode measures and logs, and hides nothing. The gate still runs the full decision so
	 * the log tells you what the current mode would have dropped in this scene.
	 */
	public static boolean debug() {
		return debug;
	}

	public static void setDebug(boolean value) {
		debug = value;
	}

	public static void setMode(Mode value) {
		mode = value;
		// Cached verdicts were decided under the old rules.
		EntityClassifier.reset();
	}

	public static void setDecorRange(double value) {
		decorRange = clamp(value);
	}

	public static void setModelRange(double value) {
		modelRange = clamp(value);
	}

	public static boolean cullAll() {
		return mode == Mode.CULL_ALL;
	}

	public static boolean keepPlayers() {
		return mode == Mode.KEEP_PLAYERS;
	}

	private static double clamp(double v) {
		return Math.max(0.0, Math.min(512.0, v));
	}

	/** One line for chat feedback and for the probe log. */
	public static String describe() {
		String base = switch (mode) {
			case SELECTIVE -> "selective (decor " + (int) decorRange + "b, models " + (int) modelRange + "b)";
			case CULL_ALL -> "cull all but you";
			case KEEP_PLAYERS -> "all but real players";
		};
		return debug ? base + ", debug: nothing hidden" : base;
	}

	/** Push the live values to the properties file. */
	public static void save() {
		WynnConfig.save(mode, decorRange, modelRange, probe, debug);
	}
}
