package com.wynnshadows;

/**
 * Live settings: two distances in blocks. The config screen writes them, the properties file writes
 * them at startup, and the shadow gate reads the squared form per entity.
 */
public final class CullSettings {

	private static final double DEFAULT_PLAYERS = 64.0;
	private static final double DEFAULT_DECOR = 32.0;

	private static volatile double playerRange = DEFAULT_PLAYERS;
	private static volatile double playerRangeSq = DEFAULT_PLAYERS * DEFAULT_PLAYERS;
	private static volatile double decorRange = DEFAULT_DECOR;
	private static volatile double decorRangeSq = DEFAULT_DECOR * DEFAULT_DECOR;

	private CullSettings() {}

	/** NaN means "the file did not say", which keeps the default. */
	static void adopt(double players, double decor) {
		if (!Double.isNaN(players)) {
			setPlayerRange(players);
		}
		if (!Double.isNaN(decor)) {
			setDecorRange(decor);
		}
	}

	/** Blocks another player keeps their shadow. */
	public static double playerRange() {
		return playerRange;
	}

	/** Same, squared: what the gate compares against. */
	public static double playerRangeSq() {
		return playerRangeSq;
	}

	/** Blocks everything that is not a player keeps its shadow. */
	public static double decorRange() {
		return decorRange;
	}

	/** Same, squared: what the gate compares against. */
	public static double decorRangeSq() {
		return decorRangeSq;
	}

	public static void setPlayerRange(double value) {
		double clamped = clamp(value);
		playerRangeSq = clamped * clamped;
		playerRange = clamped;
	}

	public static void setDecorRange(double value) {
		double clamped = clamp(value);
		decorRangeSq = clamped * clamped;
		decorRange = clamped;
	}

	private static double clamp(double v) {
		return Math.max(0.0, Math.min(256.0, v));
	}

	/** Push the live values to the properties file. */
	public static void save() {
		WynnShadowsConfig.save(playerRange, decorRange);
	}
}
