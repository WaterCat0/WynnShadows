package com.wynnshadows;

/** The whole rule: keep an exempt entity, drop everything else past its range. */
public final class CullRules {

	private CullRules() {}

	/**
	 * @param exempt     you, or the thing you are riding; kept whatever the distance
	 * @param distanceSq squared distance from the local player
	 * @param rangeSq    squared blocks this entity keeps its shadow; 0 drops it outright
	 */
	public static boolean shouldCull(boolean exempt, double distanceSq, double rangeSq) {
		// The inf stop is the mod switched off, so nothing is dropped at any distance. A finite
		// range here would still cull whatever sits beyond it, which is not off.
		if (Double.isInfinite(rangeSq)) {
			return false;
		}
		return !exempt && distanceSq > rangeSq;
	}
}
