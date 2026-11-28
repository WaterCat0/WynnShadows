package com.wynnculling.diag;

import com.wynnculling.CullReason;

/**
 * Counters behind Debug Mode. Nothing here runs unless debug is on, and every method is called
 * from the render thread.
 *
 * <p>The log has to answer two questions: does the mode you picked drop anything at all in this
 * scene, and what does the check cost per entity. The counters answer the first. The latency
 * window answers the second, and it is worth reading: an expensive gate can cost more than the
 * shadows it saves.
 */
public final class DebugStats {

	private static final CullReason[] REASONS = CullReason.values();
	private static final long[] COUNTS = new long[REASONS.length];

	private static long calls;
	private static long wouldCull;
	private static long nanos;
	private static long worstNanos;

	private DebugStats() {}

	/** One entity through the gate. */
	public static void record(CullReason reason, long elapsedNanos) {
		COUNTS[reason.ordinal()]++;
		calls++;
		if (reason.culls()) {
			wouldCull++;
		}
		// Negative values mean the clock moved between reads; ignore rather than corrupt the max.
		if (elapsedNanos >= 0) {
			nanos += elapsedNanos;
			if (elapsedNanos > worstNanos) {
				worstNanos = elapsedNanos;
			}
		}
	}

	/** Copies the counters and clears them, so one call describes one interval. */
	public static Snapshot take(long frames) {
		long[] counts = COUNTS.clone();
		Snapshot snapshot = new Snapshot(calls, wouldCull, counts, nanos, worstNanos, frames);
		reset();
		return snapshot;
	}

	public static void reset() {
		java.util.Arrays.fill(COUNTS, 0L);
		calls = 0;
		wouldCull = 0;
		nanos = 0;
		worstNanos = 0;
	}

	/** True when nothing has been classified since the last take or reset. */
	public static boolean empty() {
		return calls == 0;
	}

	/**
	 * @param calls      entity checks in this interval
	 * @param wouldCull  checks the current mode wanted to drop
	 * @param counts     per-reason totals, in {@link CullReason} ordinal order
	 * @param totalNanos time spent inside the gate this interval
	 * @param worstNanos slowest single check
	 * @param frames     frames rendered this interval
	 */
	public record Snapshot(long calls, long wouldCull, long[] counts, long totalNanos, long worstNanos, long frames) {

		/** Average nanoseconds per entity check. */
		public long averageNanos() {
			return calls == 0 ? 0 : totalNanos / calls;
		}

		/**
		 * Gate cost as a share of one frame's budget, given the interval's frame rate. Above a
		 * couple of percent the check itself is worth optimising.
		 */
		public double percentOfFrame(long fps) {
			if (fps <= 0) {
				return 0.0;
			}
			double perFrame = totalNanos / (double) Math.max(1, frames);
			return perFrame * fps * 100.0 / 1_000_000_000.0;
		}

		/** "identity rule=412, past decor range=88", listing only the reasons that fired. */
		public String breakdown() {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < counts.length; i++) {
				if (counts[i] == 0) {
					continue;
				}
				if (sb.length() > 0) {
					sb.append(", ");
				}
				sb.append(REASONS[i].label()).append('=').append(counts[i]);
			}
			return sb.isEmpty() ? "none" : sb.toString();
		}
	}
}
