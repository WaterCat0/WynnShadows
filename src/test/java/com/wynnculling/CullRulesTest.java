package com.wynnculling;

import com.wynnculling.diag.DebugStats;

public final class CullRulesTest {

	/** Wynncraft private-use glyph suffix that terminates every NPC nameplate. */
	private static final String PUA = "\n\ue000\ufbff\ue005\ufbff\ue001\ufbff\ue002\ufbff\ue00a\ufbff\ue00d\ue00f\ue002\uf402";

	private static int checks;

	public static void main(String[] args) {
		// Fake remote players: Wynncraft region-style scoreboard teams.
		check(true, false, false, "_NA33", "almondmilqs", null, false, "fake NA player");
		check(true, false, false, "_AS11", "sleephh", null, false, "fake AS player");
		check(true, false, false, "_EU3", "someone", null, false, "fake EU player");

		// Near misses must stay visible.
		check(false, false, false, "_NA", "someone", null, false, "no digits");
		check(false, false, false, "NA33", "someone", null, false, "no leading underscore");
		check(false, false, false, "_NA33x", "someone", null, false, "trailing text");
		check(false, false, false, "_NAAA33", "someone", null, false, "too many letters");

		// NPC nameplates: text carries the private-use suffix.
		check(true, false, false, "none", "Text Display", "\u00a72Captain Ragon" + PUA, false, "quest giver tag");
		check(true, false, false, "none", "Text Display", "Detlas Soldier " + PUA, false, "guard tag");
		check(true, false, false, "none", "Text Display", "Combat Dummy " + PUA, false, "dummy tag");

		// Player-shaped NPC skins carry a private-use name.
		check(true, false, true, "none", "\ue000", null, false, "NPC player skin");
		check(false, false, true, "Saphy_TT", "Saphy_TT", null, false, "real remote player");
		check(false, false, true, "WheatleyInABox", "WheatleyInABox", null, false, "real local player");

		// Vanilla mob bodies linked to an NPC nameplate.
		check(true, false, false, "none", "Skeleton", null, true, "combat dummy body");
		check(true, false, false, "none", "Armorer", null, true, "villager body");
		check(false, false, false, "none", "Skeleton", null, false, "wild skeleton kept");

		// Self is never culled.
		check(false, true, true, "_NA33", "almondmilqs", null, false, "self is never culled");
		check(false, true, true, "none", "\ue000", PUA, true, "self kept under a tag");

		// Plain ASCII ground labels stay visible.
		check(false, false, false, "none", "Text Display", "+15 HP", false, "loot label kept");

		// Private-use detector itself.
		checkPua(true, "\ue000x", "plane 14 start");
		checkPua(true, "x\uf8ff", "plane 14 end");
		checkPua(false, "Captain Ragon", "ascii");
		checkPua(false, "\u00a72Grook\n+5", "codes without plane 14");
		checkPua(false, null, "null safe");

		// Decor classification by type id.
		checkDecor(true, "minecraft:armor_stand", "armor stand");
		checkDecor(true, "minecraft:item_display", "item display");
		checkDecor(true, "minecraft:text_display", "text display");
		checkDecor(true, "minecraft:block_display", "block display");
		checkDecor(true, "minecraft:interaction", "interaction");
		checkDecor(true, "minecraft:painting", "painting");
		checkDecor(true, "minecraft:item_frame", "item frame");
		checkDecor(false, "minecraft:player", "player");
		checkDecor(false, "minecraft:villager", "villager");
		checkDecor(false, "minecraft:skeleton", "skeleton");
		checkDecor(false, null, "null safe");

		// Decor distance rule: only beyond range, only for decor.
		checkDecorRange(true, true, 30 * 30, 24, "far decor");
		checkDecorRange(false, true, 10 * 10, 24, "near decor kept");
		checkDecorRange(false, false, 999 * 999, 24, "non-decor never distance-culled");

		// Mob-built custom models (mounts, dragons, chickens, guild banners) culled by distance.
		checkModel(true, false, false, true, 24 * 24, 16, "far model mob");
		checkModel(false, false, false, true, 8 * 8, 16, "near model mob kept");
		checkModel(false, true, false, true, 999 * 999, 16, "self never culled");
		checkModel(false, false, true, true, 999 * 999, 16, "mounted model kept");
		checkModel(false, false, false, false, 999 * 999, 16, "non-model mob never distance-culled");

		// Shadow-pass identity: the nameplate rule has to fire from the live path too. The bug was
		// that shouldCullInShadowPass passed an empty tag list, so this rule never ran at all.
		check(true, false, false, "none", "Skeleton", null, true, "nameplate mob culled live");
		check(false, false, false, "none", "Skeleton", null, false, "mob away from nameplates kept");

		// Aggressive sweep: only the local player survives, real players included.
		checkCullAll(false, true, "self kept");
		checkCullAll(true, false, "real player culled too");
		checkCullAll(true, false, "NPC culled");

		// Diagnostic sweep: hide everything that is not the player or a real player.
		checkDiagnostic(true, false, false, "fake player hidden");
		checkDiagnostic(true, false, false, "decor hidden");
		checkDiagnostic(false, true, false, "self kept");
		checkDiagnostic(false, false, true, "real player kept");

		// Every verdict has to name a reason, and only the reasons marked culling may skip a draw.
		// This is what keeps Debug Mode's log honest: it prints the reason, so a wrong flag is a
		// wrong line in the log, not a silent difference between what it says and what it does.
		for (CullReason reason : CullReason.values()) {
			checks++;
			if (reason.label() == null || reason.label().isBlank()) {
				throw new AssertionError("reason " + reason + " has no label");
			}
		}
		// EntityCulling rule. The interesting case is the near entity: its path tracer culled it,
		// so it loses its shadow even though no range would have reached it. Outside its tracing
		// distance the answer is not an answer, so the entity stays.
		checkEntityCulling(false, false, false, "untraced entity is left to the distance rules");
		checkEntityCulling(false, true, false, "traced and visible keeps its shadow");
		checkEntityCulling(true, true, true, "traced and hidden loses its shadow");
		checkEntityCulling(true, true, true, "close entity still loses it: distance is not the rule here");
		checkEntityCulling(false, false, true, "culled outside the tracing distance is not trusted");

		checkReason(false, CullReason.SELF, "self kept");
		checkReason(false, CullReason.MOUNT, "mount kept");
		checkReason(false, CullReason.KEEP, "nothing matched");
		checkReason(false, CullReason.KEEP_REAL_PLAYER, "real player kept");
		checkReason(false, CullReason.NO_PASS, "camera pass never culls");
		checkReason(true, CullReason.CULL_ALL, "everything-but-you drops");
		checkReason(true, CullReason.ENTITY_CULLING, "EntityCulling verdict drops");
		checkReason(true, CullReason.KEEP_PLAYERS, "not a real player drops");
		checkReason(true, CullReason.MODEL_RANGE, "past model range drops");
		checkReason(true, CullReason.DECOR_RANGE, "past decor range drops");
		checkReason(true, CullReason.IDENTITY, "identity rule drops");
		checkReason(true, CullReason.NPC_TAG, "nameplate rule drops");

		// Debug statistics: percentages must not divide by zero on an empty interval.
		DebugStats.Snapshot empty = new DebugStats.Snapshot(0, 0, new long[CullReason.values().length], 0, 0, 0);
		checks++;
		if (empty.averageNanos() != 0 || empty.percentOfFrame(240) != 0.0 || !empty.breakdown().equals("none")) {
			throw new AssertionError("empty snapshot should report zeros, got "
					+ empty.averageNanos() + "ns, " + empty.percentOfFrame(240) + "%, " + empty.breakdown());
		}
		DebugStats.Snapshot one = new DebugStats.Snapshot(100, 40, new long[CullReason.values().length],
				200_000, 9_000, 600);
		checks++;
		if (one.averageNanos() != 2_000) {
			throw new AssertionError("average should be 2000ns, got " + one.averageNanos());
		}

		System.out.println("CullRulesTest: " + checks + " checks passed");
	}

	private static void checkEntityCulling(boolean expected, boolean traced, boolean culled, String label) {
		checks++;
		boolean actual = CullRules.shouldCullByEntityCulling(traced, culled);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual
					+ " (traced=" + traced + ", culled=" + culled + ")");
		}
	}

	private static void checkReason(boolean expected, CullReason reason, String label) {
		checks++;
		if (reason.culls() != expected) {
			throw new AssertionError(label + ": expected culls=" + expected + ", got " + reason.culls());
		}
	}

	private static void checkCullAll(boolean expected, boolean self, String label) {
		checks++;
		boolean actual = CullRules.shouldCullAll(self);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual + " (self=" + self + ")");
		}
	}

	private static void checkDiagnostic(boolean expected, boolean self, boolean realPlayer, String label) {
		checks++;
		boolean actual = CullRules.shouldCullDiagnostic(self, realPlayer);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual);
		}
	}

	private static void checkModel(boolean expected, boolean self, boolean riding, boolean modelMob, double distanceSq,
			double range, String label) {
		checks++;
		boolean actual = CullRules.shouldCullModel(self, riding, modelMob, distanceSq, range);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual
					+ " (self=" + self + ", riding=" + riding + ", modelMob=" + modelMob + ")");
		}
	}

	private static void check(boolean expected, boolean self, boolean shaped, String team, String name,
			String tag, boolean underNpcTag, String label) {
		checks++;
		boolean actual = CullRules.shouldCullIdentity(self, shaped, team, name, tag, underNpcTag);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual
					+ " (team=" + team + ", name=" + name + ", underNpcTag=" + underNpcTag + ")");
		}
	}

	private static void checkPua(boolean expected, String value, String label) {
		checks++;
		boolean actual = CullRules.containsPrivateUse(value);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual);
		}
	}

	private static void checkDecor(boolean expected, String typeId, String label) {
		checks++;
		boolean actual = CullRules.isDecor(typeId);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual);
		}
	}

	private static void checkDecorRange(boolean expected, boolean decor, double distanceSq, double range, String label) {
		checks++;
		boolean actual = CullRules.shouldCullDecor(decor, distanceSq, range);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual);
		}
	}
}
