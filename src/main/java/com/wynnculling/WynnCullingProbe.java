package com.wynnculling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class WynnCullingProbe {

	private static final Logger LOG = LogManager.getLogger("WynnCulling");
	private static final String PFX = "[WynnCulling][probe]";
	private static final long SAMPLE_EVERY_TICKS = 600L;
	private static final Map<UUID, Snapshot> PREVIOUS = new HashMap<>();

	private static long ticks;

	static {
		String radius = System.getProperty("wynnculling.radius");
		LOG.info("{} temporary probe build; sampling entity signals every ~10s (600 ticks). radius={}", PFX, radius == null ? "48(default)" : radius);
	}

	public static void onClientTick() {
		if (++ticks % SAMPLE_EVERY_TICKS != 0) return;
		sample();
	}

	public static void logProbeFailure(Throwable t) {
		LOG.error("{} probe tick failed: {}", PFX, t.toString());
	}

	private record Snapshot(Vec3d pos, float yaw, float pitch) {}

	private static void sample() {
		try {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc == null) {
				LOG.info("{} no client instance yet", PFX);
				return;
			}
			if (mc.world == null || mc.player == null) {
				LOG.info("{} waiting for world (menu or loading)", PFX);
				return;
			}

			int total = 0;
			for (Entity entity : mc.world.getEntities()) {
				total++;
				try {
					String name = safe(() -> entity.getName().getString());
					String uuid = entity.getUuidAsString();
					String cls = entity.getClass().getSimpleName();
					boolean playerShaped = entity instanceof AbstractClientPlayerEntity
							|| cls.toLowerCase().contains("player")
							|| cls.toLowerCase().contains("npc")
							|| cls.toLowerCase().contains("mannequin");

					Vec3d pos = new Vec3d(entity.getX(), entity.getY(), entity.getZ());
					Snapshot previous = PREVIOUS.get(entity.getUuid());
					String movement;
					if (previous == null) {
						movement = "first";
					} else {
						double moved = previous.pos().distanceTo(pos);
						double yawDelta = wrapAngle(entity.getYaw() - previous.yaw());
						double pitchDelta = wrapAngle(entity.getPitch() - previous.pitch());
						movement = String.format("%.2fb/%.1f°/%.1f°", moved, yawDelta, pitchDelta);
					}
					PREVIOUS.put(entity.getUuid(), new Snapshot(pos, entity.getYaw(), entity.getPitch()));

					PlayerListEntry entry = null;
					if (entity instanceof AbstractClientPlayerEntity) {
						entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(entity.getUuid());
					}
					String listed = "na";
					if (entry != null) {
						listed = mc.getNetworkHandler().getListedPlayerListEntries().contains(entry) ? "listed" : "unlisted";
					} else if (entity instanceof AbstractClientPlayerEntity) {
						listed = "noEntry";
					}
					String entryInfo = entry == null ? "none" : describeEntry(entry);
					String team = safe(() -> entity.getScoreboardTeam() == null ? "none" : entity.getScoreboardTeam().getName());
					String skin = "na";
					if (entity instanceof AbstractClientPlayerEntity player) {
						skin = safe(() -> {
							var textures = player.getSkin();
							return textures == null ? "null" : textures.model().name() + "/" + textures.body().texturePath();
						});
					}

					String selfTag = entity == mc.player ? "SELF" : "other";
					LOG.info("{} {} name={} id={} uuid={} class={} shaped={} move={} pos=({},{},{}) yaw={} pitch={} sprint={} sneak={} ground={} invisible={} team={} list={} entry={} skin={}",
							PFX, selfTag, name, entity.getId(), uuid, cls, playerShaped, movement,
							pos.x, pos.y, pos.z, entity.getYaw(), entity.getPitch(),
							entity.isSprinting(), entity.isSneaking(), entity.isOnGround(), entity.isInvisible(),
							team, listed, entryInfo, skin);
				} catch (Throwable t) {
					LOG.warn("{} entity sample failed ({}): {}", PFX, entity.getClass().getSimpleName(), t.toString());
				}
			}
			LOG.info("{} sample complete: scanned={} trackedPrev={}", PFX, total, PREVIOUS.size());
		} catch (Throwable t) {
			logProbeFailure(t);
		}
	}

	private static String describeEntry(PlayerListEntry entry) {
		return safe(() -> {
			String display = entry.getDisplayName() == null ? "?" : entry.getDisplayName().getString();
			return display + "/" + entry.getGameMode() + "/" + entry.getLatency() + "ms";
		});
	}

	private static double wrapAngle(double degrees) {
		degrees %= 360.0;
		if (degrees > 180.0) degrees -= 360.0;
		if (degrees < -180.0) degrees += 360.0;
		return degrees;
	}

	private static String safe(java.util.function.Supplier<String> supplier) {
		try {
			return supplier.get();
		} catch (Throwable t) {
			return "error:" + t.getClass().getSimpleName();
		}
	}
}
