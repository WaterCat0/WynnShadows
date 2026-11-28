package com.wynnshadows;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;

/**
 * The gate: drop every shadow caster except you, past the range that applies to it.
 *
 * <p>Called from {@code EntityRenderManager.shouldRender}, which both the camera pass and Iris'
 * shadow pass go through, so it runs once per entity per pass and has to stay a handful of
 * instructions. Outside a shadow pass nothing is culled, so nothing leaves the screen.
 */
public final class EntityClassifier {

	private EntityClassifier() {}

	/** @return true when this entity should be skipped in the current pass. Never throws. */
	public static boolean shouldCull(Entity entity) {
		// Cheapest test first: the camera pass outnumbers the shadow pass and always returns here.
		if (!IrisShadow.inShadowPass()) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || entity == null) {
			return false;
		}
		Entity self = mc.player;
		// Never cull the camera entity. A spectator keeps no shadow through this mod, and culling
		// the entity a third-person camera is anchored to is exactly what reads as a fall.
		if (self == null || entity == self || entity == mc.getCameraEntity()) {
			return false;
		}
		// Your own mount is your shadow; hiding it reads as a fall. Only a ridden player pays for
		// the walk, which is why the vehicle is read once instead of asking hasPassengerDeep blind.
		Entity vehicle = self.getVehicle();
		boolean exempt = vehicle != null && (entity == vehicle || entity.hasPassengerDeep(self));
		double rangeSq = isPlayer(entity)
				? CullSettings.playerRangeSq()
				: CullSettings.decorRangeSq();
		return CullRules.shouldCull(exempt, entity.squaredDistanceTo(self), rangeSq);
	}

	/** Wynncraft NPC skins and mannequins are player-shaped, so they belong with the decor. */
	private static boolean isPlayer(Entity entity) {
		return entity instanceof AbstractClientPlayerEntity;
	}
}
