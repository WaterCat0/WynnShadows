package com.wynnculling;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.scoreboard.Team;

public final class EntityClassifier {

	private EntityClassifier() {}

	public static boolean shouldCull(Entity entity, Entity self) {
		if (entity == null || entity == self) {
			return false;
		}
		if (!(entity instanceof AbstractClientPlayerEntity)) {
			return false;
		}
		Team team = entity.getScoreboardTeam();
		String teamName = team == null ? null : team.getName();
		String displayName = entity.getDisplayName() == null ? "" : entity.getDisplayName().getString();
		return CullRules.shouldCull(false, teamName, displayName);
	}
}
