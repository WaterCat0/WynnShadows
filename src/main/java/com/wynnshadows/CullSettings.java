package com.wynnshadows;

/**
 * Live settings: two distances in blocks. The config screen writes them, the properties file writes
 * them at startup, and the shadow gate reads the squared form per entity.
 */
public final class CullSettings {

	/** Blocks the far end of a slider offers. One stop above this is inf, which culls nothing. */
	public static final int MAX_RANGE = 256;

	/**
	 * The int stop a slider shows above {@link #MAX_RANGE}, because an int slider cannot hold
	 * infinity. It is a slider position only: {@link #clamp} turns it into real infinity.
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
		set(value, true);
	}

	public static void setDecorRange(double value) {
		set(value, false);
	}

	/**
	 * Stores the block count the file and screen see, and the squared form the gate reads. On the
	 * inf stop the squared form is infinity, so {@link CullRules} drops nothing: that is the mod
	 * switched off, not a big distance.
	 */
	private static void set(double value, boolean player) {
		double clamped = clamp(value);
		double sq = isUnlimited(clamped) ? Double.POSITIVE_INFINITY : clamped * clamped;
		if (player) {
			playerRange = clamped;
			playerRangeSq = sq;
		} else {
			decorRange = clamped;
			decorRangeSq = sq;
		}
	}

	/**
	 * @return true when this value is the inf stop: the mod is off and nothing is dropped. A plain
	 *     number is stored, so the file stays readable, and the rule swaps it for infinity instead.
	 */
	public static boolean isUnlimited(double range) {
		return range >= OFF_RANGE;
	}

	/** The stored range as a slider position, for reopening the screen. */
	public static int sliderStop(double range) {
		return isUnlimited(range) ? OFF_RANGE : (int) range;
	}

	/** The slider stops at 0, {@link #MAX_RANGE}, and the inf stop. A hand-edited 300 lands on inf. */
	private static double clamp(double v) {
		return Math.max(0.0, Math.min(OFF_RANGE, v));
	}

	/** Push the live values to the properties file. */
	public static void save() {
		WynnShadowsConfig.save(playerRange, decorRange);
	}
}
