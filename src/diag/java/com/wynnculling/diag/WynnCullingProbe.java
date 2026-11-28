package com.wynnculling.diag;

import com.wynnculling.CullReason;
import com.wynnculling.CullSettings;
import com.wynnculling.Diagnostics;
import com.wynnculling.EntityCullingBridge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.Registries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The measurement line in the log: fps, shadows dropped, and (in debug mode) what the current
 * mode would have dropped and what that check cost.
 *
 * <p>This whole package is absent from the release jar. {@code Diag} installs this class at
 * startup when it is on the classpath, and the core calls it through {@link Diagnostics}.
 */
public final class WynnCullingProbe implements Diagnostics {

	/** Interval between measurement lines. Long enough to read while moving. */
	private static final long WINDOW_NS = 5_000_000_000L;
	/** Entity types listed in the debug line, most common first. */
	private static final int DUMP_TYPES = 12;
	private static final Logger LOGGER = LoggerFactory.getLogger("wynnculling");

	private long windowStart = System.nanoTime();
	private long frames;
	private long skips;

	private long totalFps;
	private long windows;
	private int minFps;
	private int maxFps;

	public WynnCullingProbe() {
	}

	@Override
	public void frame(MinecraftClient mc) {
		if (!CullSettings.probe() && !CullSettings.debug()) {
			// Idle. Restart the window rather than leave it running, or the first line after
			// switching the probe on covers every frame since launch and reports a nonsense fps.
			restartWindow();
			if (!DebugStats.empty()) {
				DebugStats.reset();
			}
			return;
		}
		if (mc == null || mc.world == null || mc.player == null) {
			restartWindow();
			return;
		}
		frames++;
		long elapsed = System.nanoTime() - windowStart;
		if (elapsed < WINDOW_NS) {
			return;
		}
		report(mc, elapsed);
		restartWindow();
	}

	@Override
	public void skipped() {
		skips++;
	}

	@Override
	public void record(CullReason reason, long elapsedNanos) {
		DebugStats.record(reason, elapsedNanos);
	}

	/**
	 * Drop the current window. Called when there is nothing in front of you, so the first in-world
	 * line covers a real interval instead of the loading screen.
	 */
	private void restartWindow() {
		windowStart = System.nanoTime();
		frames = 0;
		skips = 0;
	}

	/**
	 * Writes one or two lines per window.
	 *
	 * <p>{@code fps} and {@code vanilla} are both printed because they answer different questions:
	 * one is this mod counting frames, the other is the debug overlay. When they disagree, the
	 * counter is wrong and every comparison built on it is worthless.
	 */
	private void report(MinecraftClient mc, long elapsed) {
		int fps = (int) (frames * 1_000_000_000L / elapsed);

		StringBuilder line = new StringBuilder("[WynnCulling] ")
				.append("fps=").append(fps)
				.append(" vanilla=").append(mc.getCurrentFps())
				.append(" shadow-skips/s=").append(rate(skips, elapsed))
				.append(" mode=").append(CullSettings.describe())
				.append(" scene=").append(scene(mc));

		DebugStats.Snapshot stats = null;
		if (CullSettings.debug()) {
			stats = DebugStats.take(frames);
		} else if (!DebugStats.empty()) {
			// Debug was switched off mid-session; do not carry its counters into a later window.
			DebugStats.reset();
		}
		if (stats != null && stats.calls() > 0) {
			line.append(" would-cull/s=").append(rate(stats.wouldCull(), elapsed))
					.append(" gate=").append(stats.averageNanos()).append("ns/entity")
					.append(" (").append(String.format("%.1f", stats.percentOfFrame(fps))).append("% of frame)");
		}
		LOGGER.info(line.toString());

		if (stats != null && stats.calls() > 0) {
			LOGGER.info("[WynnCulling/debug] by rule: {} | slowest check {}ns | {} | in view: {}",
					stats.breakdown(), stats.worstNanos(), EntityCullingBridge.describe(), types(mc));
		}

		totalFps += fps;
		windows++;
		if (minFps == 0 || fps < minFps) {
			minFps = fps;
		}
		if (fps > maxFps) {
			maxFps = fps;
		}
	}

	/** What is in front of you, so an fps number can be told apart from an empty sky. */
	private String scene(MinecraftClient mc) {
		try {
			StringBuilder sb = new StringBuilder();
			sb.append("chunks=").append(mc.worldRenderer.getCompletedChunkCount())
					.append(" entities=").append(mc.world.getRegularEntityCount());
			ClientPlayerEntity player = mc.player;
			if (player != null) {
				sb.append(" at=").append(String.format("%.0f/%.0f/%.0f",
						player.getX(), player.getY(), player.getZ()));
			}
			return sb.toString();
		} catch (Throwable t) {
			return "unavailable";
		}
	}

	/** Entity types in the world, most common first. Debug only, so the cost does not matter. */
	private String types(MinecraftClient mc) {
		try {
			Map<String, Integer> counts = new HashMap<>();
			for (var entity : mc.world.getEntities()) {
				counts.merge(Registries.ENTITY_TYPE.getId(entity.getType()).getPath(), 1, Integer::sum);
			}
			String top = counts.entrySet().stream()
					.sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
					.limit(DUMP_TYPES)
					.map(e -> e.getKey() + " x" + e.getValue())
					.collect(Collectors.joining(", "));
			return top.isEmpty() ? "none" : top;
		} catch (Throwable t) {
			return "unavailable";
		}
	}

	/** Session summary, so a long log still ends with a number. */
	@Override
	public void shutdown() {
		if (windows == 0) {
			LOGGER.info("[WynnCulling] no probe windows this session");
			return;
		}
		LOGGER.info("[WynnCulling] summary: mean fps={} over {} windows, min={} max={}",
				totalFps / windows, windows, minFps, maxFps);
	}

	private long rate(long count, long elapsedNanos) {
		return elapsedNanos <= 0 ? 0 : count * 1_000_000_000L / elapsedNanos;
	}
}
