package com.wynnculling;

import net.minecraft.client.MinecraftClient;

/**
 * The measurement pack's entry points, as the core sees them.
 *
 * <p>The pack lives in {@code com.wynnculling.diag}, which is left out of the release jar. The
 * core therefore may not reference it directly: it talks to this interface, and {@link Diag}
 * installs the real implementation when it is on the classpath and leaves the {@link #NONE} stub
 * in place when it is not.
 */
public interface Diagnostics {

	/** The stub used by the release jar: every call does nothing. */
	Diagnostics NONE = new Diagnostics() {
		@Override
		public void frame(MinecraftClient mc) {
		}

		@Override
		public void skipped() {
		}

		@Override
		public void record(CullReason reason, long elapsedNanos) {
		}

		@Override
		public void shutdown() {
		}
	};

	/** One rendered frame, for the fps and skip counters. */
	void frame(MinecraftClient mc);

	/** One entity dropped from a shadow pass. The hot path: this must stay a counter increment. */
	void skipped();

	/** One entity through the gate in debug mode, with how long the decision took. */
	void record(CullReason reason, long elapsedNanos);

	/** End of session summary. */
	void shutdown();
}
