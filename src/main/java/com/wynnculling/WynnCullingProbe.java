package com.wynnculling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.Registries;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The measurement line in the log: fps, shadows dropped, and (in debug mode) what the current
 * mode would have dropped and what that check cost.
 *
 * <p>Driven from {@link WynnCullingMod#onFrame}, because that is the only place that knows a frame
 * just finished and therefore how long it took.
 */
final class WynnCullingProbe {

	/** Interval between measurement lines. Long enough to read while moving. */
	private static final long WINDOW_NS = 5_000_000_000L;
	/** Entity types listed in the debug line, most common first. */
	private static final int DUMP_TYPES = 12;

	private static long windowStart = System.nanoTime();
	private static long frames;
	private static long skips;

	private static long totalFps;
	private static long windows;
	private static int minFps;
	private static int maxFps;

	private WynnCullingProbe() {}

	/** Call once per rendered frame. */
	static void frame(MinecraftClient mc) {
		if (mc == null || mc.world == null || mc.player == null) {
			restartWindow();
			return;
		}
		frames++;
		skips += WynnCullingMod.takeSkips();
		long elapsed = System.nanoTime() - windowStart;
		if (elapsed < WINDOW_NS) {
			return;
		}
		report(mc, elapsed);
		restartWindow();
	}

	/**
	 * Drop the current window. Called when there is nothing in front of you, so the first in-world
	 * line covers a real interval instead of the loading screen.
	 */
	static void restartWindow() {
		windowStart = System.nanoTime();
		frames = 0;
		skips = 0;
		// Drain the shared counter even while idle, or it climbs for the whole session.
		WynnCullingMod.takeSkips();
	}

	/**
	 * Writes one or two lines per window.
	 *
	 * <p>{@code fps} and {@code vanilla} are both printed because they answer different questions:
	 * one is this mod counting frames, the other is the debug overlay. When they disagree, the
	 * counter is wrong and every comparison built on it is worthless.
	 */
	private static void report(MinecraftClient mc, long elapsed) {
		Logger log = WynnCullingMod.LOGGER;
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
		log.info(line.toString());

		if (stats != null && stats.calls() > 0) {
			log.info("[WynnCulling/debug] by rule: {} | slowest check {}ns | {} | in view: {}",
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
	private static String scene(MinecraftClient mc) {
		try {
			StringBuilder sb = new StringBuilder();
			sb.append("chunks=").append(mc.worldRenderer.getCompletedChunkCount())
					.append(" entities=").append(sceneCount(mc));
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
	private static String types(MinecraftClient mc) {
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

	/** Cheap count; the entity collection is live and copying it would defeat the point. */
	private static int sceneCount(MinecraftClient mc) {
		int n = 0;
		for (var ignored : mc.world.getEntities()) {
			if (++n >= 10_000) {
				break;
			}
		}
		return n;
	}

	/** Session summary, so a long log still ends with a number. */
	static void summary(Logger log) {
		if (windows == 0) {
			log.info("[WynnCulling] no probe windows this session");
			return;
		}
		log.info("[WynnCulling] summary: mean fps={} over {} windows, min={} max={}",
				totalFps / windows, windows, minFps, maxFps);
	}

	private static long rate(long count, long elapsedNanos) {
		return elapsedNanos <= 0 ? 0 : count * 1_000_000_000L / elapsedNanos;
	}
}
