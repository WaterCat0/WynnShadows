package com.wynnculling;

import java.util.regex.Pattern;

public final class CullRules {

	private static final Pattern REGION_TAG = Pattern.compile("^_[A-Z]{2,3}[0-9]+$");

	private CullRules() {}

	/**
	 * Wynncraft draws NPC nameplates with glyphs from its private-use font, and gives
	 * player-shaped NPC skins a private-use name. Real players never carry either.
	 *
	 * @param tagText  nameplate text when the entity is a nameplate, else null
	 * @param underNpcTag a mob standing under a detected NPC nameplate
	 */
	public static boolean shouldCullIdentity(boolean self, boolean playerShaped, String team, String name,
			String tagText, boolean underNpcTag) {
		if (self) return false;
		if (REGION_TAG.matcher(team == null ? "" : team).matches()) return true;
		if (containsPrivateUse(tagText)) return true;
		if (playerShaped && containsPrivateUse(name)) return true;
		return underNpcTag;
	}

	/**
	 * Aggressive rule: in the shadow pass, keep you and nothing else. Real players are culled too,
	 * so the shadow map ends up with a single caster.
	 *
	 * <p>Only the player is exempt. Mounts are handled before this rule runs, because hiding the
	 * entity under the player reads as a fall and breaks the third-person camera anchor.
	 *
	 * @param self this is the local player
	 */
	public static boolean shouldCullAll(boolean self) {
		return !self;
	}

	/**
	 * Diagnostic rule: keep only the real players, hide everything else.
	 *
	 * @param realPlayer a player-shaped entity that passed the real-player identity check
	 */
	public static boolean shouldCullDiagnostic(boolean self, boolean realPlayer) {
		return !self && !realPlayer;
	}

	/**
	 * Decor displays cost draw calls but carry no gameplay info past a few blocks.
	 * Culled by distance only; identity-culled entities are decided elsewhere.
	 */
	public static boolean shouldCullDecor(boolean decor, double distanceSq, double range) {
		return decor && distanceSq > range * range;
	}

	/**
	 * Wynncraft builds custom models (mounts, dragons, chickens, guild banners) out of real
	 * mob entities, so they never match a decor type. They are told apart from a mob you
	 * care about by distance and by whether you are riding them.
	 *
	 * @param riding the player is on this entity, or it is carrying the player
	 */
	public static boolean shouldCullModel(boolean self, boolean riding, boolean modelMob,
			double distanceSq, double range) {
		if (self || riding || !modelMob) return false;
		return distanceSq > range * range;
	}

	/**
	 * The one rule that uses EntityCulling's answer.
	 *
	 * <p>EntityCulling only decides inside its tracing distance, so past that range a "visible"
	 * verdict means "not measured". Two things follow, and they are separate on purpose:
	 * <ul>
	 *   <li>inside its range, its verdict wins outright, which is why a near entity it hid stays
	 *       hidden here even though no distance rule would have touched it;</li>
	 *   <li>past its range, keep the entity. That band is where this mod's own ranges do the work,
	 *       and it is the only band where they still matter.</li>
	 * </ul>
	 *
	 * @param traced     the entity is inside EntityCulling's tracing distance, so it has a verdict
	 * @param ecCulled   EntityCulling's path tracer hid the entity this frame
	 */
	public static boolean shouldCullByEntityCulling(boolean traced, boolean ecCulled) {
		return traced && ecCulled;
	}

	/** True for display entities Wynncraft stacks to build custom models and labels. */
	public static boolean isDecor(String typeId) {
		if (typeId == null) return false;
		return typeId.endsWith("item_display")
				|| typeId.endsWith("armor_stand")
				|| typeId.endsWith("text_display")
				|| typeId.endsWith("interaction")
				|| typeId.endsWith("painting")
				|| typeId.endsWith("item_frame")
				|| typeId.endsWith("block_display");
	}

	/** Wynncraft draws NPC text with glyphs in Unicode private-use planes U+E000-U+F8FF. */
	public static boolean containsPrivateUse(String value) {
		if (value == null) return false;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c >= 0xE000 && c <= 0xF8FF) {
				return true;
			}
		}
		return false;
	}
}
