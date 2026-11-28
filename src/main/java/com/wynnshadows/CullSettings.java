package com.wynnshadows;

/**
 * Live settings: two distances in blocks. The config screen writes them, the properties file writes
 * them at startup, and the shadow gate reads the squared form per entity.
 */
public final class CullSettings {

	/**
	 * The same number the slider tops out at. At this value the gate never culls, so the slider can
	 * show it as inf and the mod is effectively off. Keeping the value finite means the comparison
	 * stays a plain number and an empty world can never overflow the squared range.
	 */
	public static final int MAX_RANGE = 256;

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

	/** @return true when this range was set to the top of the slider, which culls nothing. */
	public static boolean isUnlimited(double range) {
		return range >= MAX_RANGE;
	}

	/**
	 * The top of the slider reads as inf in the screen. A far-away caster is always inside
	 * {@link #MAX_RANGE} blocks, so nothing is ever past its range.
	 */
	private static double clamp(double v) {
		return Math.max(0.0, Math.min(MAX_RANGE, v));
	}

	/** Push the live values to the properties file. */
	public static void save() {
		WynnShadowsConfig.save(playerRange, decorRange);
	}
}
