package com.wynnculling;

import java.util.regex.Pattern;

public final class CullRules {

	private static final Pattern REGION_TAG = Pattern.compile("^_[A-Z]{2,3}[0-9]+$");

	private CullRules() {}

	public static boolean shouldCull(boolean self, String team, String name) {
		if (self) return false;
		if (REGION_TAG.matcher(team == null ? "" : team).matches()) return true;
		return (team == null || team.isEmpty() || team.equals("none")) && isBlank(name);
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
