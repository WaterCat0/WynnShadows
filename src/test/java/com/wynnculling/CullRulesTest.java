package com.wynnculling;

public final class CullRulesTest {

	private static int checks;

	public static void main(String[] args) {
		// Fake remote players: Wynncraft region-style scoreboard teams.
		check(true, false, "_NA33", "almondmilqs", "fake NA player");
		check(true, false, "_AS11", "sleephh", "fake AS player");
		check(true, false, "_EU3", "someone", "fake EU player");

		// Near misses must stay visible.
		check(false, false, "_NA", "someone", "no digits");
		check(false, false, "NA33", "someone", "no leading underscore");
		check(false, false, "_NA33x", "someone", "trailing text");
		check(false, false, "_NAAA33", "someone", "too many letters");

		// NPCs: no team and no displayed name.
		check(true, false, null, "", "NPC with null team");
		check(true, false, "none", "   ", "NPC with blank name");
		check(false, false, "none", "Captain", "named entity with no team");

		// Real local players and self.
		check(false, true, "_NA33", "almondmilqs", "self is never culled");
		check(false, false, "WheatleyInABox", "", "self-named local player");

		System.out.println("CullRulesTest: " + checks + " checks passed");
	}

	private static void check(boolean expected, boolean self, String team, String name, String label) {
		checks++;
		boolean actual = CullRules.shouldCull(self, team, name);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual
					+ " (team=" + team + ", name=" + name + ")");
		}
	}
}
