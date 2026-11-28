package com.wynnshadows;

/**
 * Live settings: two distances in blocks. The config screen writes them, the properties file writes
 * them at startup, and the shadow gate reads the squared form per entity.
 */
public final class CullSettings {

	/** Blocks the far end of a slider offers. One stop above this is inf, which culls nothing. */
	public static final int MAX_RANGE = 256;

	/**
	 * The far end of the slider, and what it stores. Past any pack's own distance, so it culls in
	 * practice only on the unplayable presets, and the stop above it is the honest off switch. A
	 * finite number keeps the comparison a plain double.
	 */
	public static final int OFF_RANGE = MAX_RANGE + 1;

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

	/** @return true when this range sits on the far stop, which culls nothing. */
	public static boolean isUnlimited(double range) {
		return range >= OFF_RANGE;
	}

	/** The slider stops at 0, 256, and inf, so a hand-edited 300 still lands on inf. */
	private static double clamp(double v) {
		return Math.max(0.0, Math.min(OFF_RANGE, v));
	}

	/** Push the live values to the properties file. */
	public static void save() {
		WynnShadowsConfig.save(playerRange, decorRange);
	}
}
