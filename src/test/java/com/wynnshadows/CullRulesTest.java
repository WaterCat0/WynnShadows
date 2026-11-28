package com.wynnshadows;

public final class CullRulesTest {

	private static int checks;

	public static void main(String[] args) {
		// Past its range a caster is dropped; closer than its range it keeps the shadow.
		check(true, false, 64, 8, "decor past range");
		check(false, false, 8, 64, "decor inside range");
		check(false, false, 64, 64, "exactly at range is kept");

		// Zero range means "drop them all", not "keep them all".
		check(true, false, 1, 0, "zero range drops a near caster");
		check(false, false, 0, 0, "zero range still keeps a caster on top of you");

		// You and your mount are exempt whatever the distance.
		check(false, true, 999, 0, "self kept at zero range");
		check(false, true, 999, 64, "mount kept past range");

		// The squared range the gate reads has to agree with the blocks shown in the screen.
		checks++;
		CullSettings.setDecorRange(32);
		if (CullSettings.decorRangeSq() != 32.0 * 32.0) {
			throw new AssertionError("decorRangeSq should be 1024, got " + CullSettings.decorRangeSq());
		}
		CullSettings.setPlayerRange(64);
		if (CullSettings.playerRangeSq() != 64.0 * 64.0) {
			throw new AssertionError("playerRangeSq should be 4096, got " + CullSettings.playerRangeSq());
		}

		// Slider bounds are enforced here, so a hand-edited file cannot ask for a 10000 block range.
		CullSettings.setDecorRange(10_000);
		checks++;
		if (CullSettings.decorRange() != CullSettings.OFF_RANGE) {
			throw new AssertionError("anything past the top must land on the inf stop, got "
					+ CullSettings.decorRange());
		}
		CullSettings.setDecorRange(-5);
		checks++;
		if (CullSettings.decorRange() != 0.0) {
			throw new AssertionError("range should clamp to 0, got " + CullSettings.decorRange());
		}

		// 0 is the other end: no shadow for anything the group covers, at any distance.
		CullSettings.setDecorRange(0);
		checks++;
		if (CullSettings.decorRangeSq() != 0.0) {
			throw new AssertionError("0 must store a zero range, got " + CullSettings.decorRangeSq());
		}
		checks++;
		if (!CullRules.shouldCull(false, 1.0, CullSettings.decorRangeSq())) {
			throw new AssertionError("0 must drop a caster one block away");
		}
		checks++;
		if (CullRules.shouldCull(false, 0.0, CullSettings.decorRangeSq())) {
			throw new AssertionError("0 must still keep a caster on top of you");
		}
		// 256 is a real distance and still culls: only the stop above it is inf.
		CullSettings.setDecorRange(CullSettings.MAX_RANGE);
		checks++;
		if (CullSettings.decorRange() != 256.0 || CullSettings.isUnlimited(CullSettings.decorRange())) {
			throw new AssertionError("256 must be a number, got " + CullSettings.decorRange());
		}
		checks++;
		if (!CullRules.shouldCull(false, 300.0 * 300.0, CullSettings.decorRangeSq())) {
			throw new AssertionError("256 must still drop a caster past it");
		}
		checks++;
		if (CullRules.shouldCull(false, 255.0 * 255.0, CullSettings.decorRangeSq())) {
			throw new AssertionError("256 must keep a caster inside it");
		}

		// The inf stop means the mod is off: nothing may be culled at any distance at all. The file
		// stores the plain 257, and the gate still has to drop nothing.
		CullSettings.setDecorRange(CullSettings.OFF_RANGE);
		checks++;
		if (CullSettings.decorRange() != 257.0) {
			throw new AssertionError("the inf stop must store a plain 257, got " + CullSettings.decorRange());
		}
		checks++;
		if (!Double.isInfinite(CullSettings.decorRangeSq())) {
			throw new AssertionError("the inf stop must gate on infinity, got " + CullSettings.decorRangeSq());
		}
		for (double blocks : new double[] {257, 258, 1_000, 30_000_000, 1e9}) {
			checks++;
			if (CullRules.shouldCull(false, blocks * blocks, CullSettings.decorRangeSq())) {
				throw new AssertionError("inf must cull nothing, but dropped a caster at " + blocks);
			}
		}
		checks++;
		if (!CullSettings.isUnlimited(CullSettings.decorRange())) {
			throw new AssertionError("the inf stop must report as unlimited");
		}
		checks++;
		if (CullSettings.isUnlimited(CullSettings.MAX_RANGE)) {
			throw new AssertionError("256 must not report as unlimited");
		}

		// Reopening the screen on an infinite value must show the inf stop, not a crashed cast.
		checks++;
		if (CullSettings.sliderStop(CullSettings.decorRange()) != CullSettings.OFF_RANGE) {
			throw new AssertionError("inf must reopen at the top stop, got "
					+ CullSettings.sliderStop(CullSettings.decorRange()));
		}
		checks++;
		if (CullSettings.sliderStop(128) != 128) {
			throw new AssertionError("a real distance must reopen as itself");
		}

		// A missing key is NaN, which must leave the default rather than zero the range.
		CullSettings.setDecorRange(32);
		CullSettings.adopt(Double.NaN, Double.NaN);
		checks++;
		if (CullSettings.decorRange() != 32.0) {
			throw new AssertionError("absent keys must keep the current range, got " + CullSettings.decorRange());
		}

		stuckFlagGuard();
		shadowPassAnswers();

		System.out.println("CullRulesTest: " + checks + " checks passed");
	}

	/**
	 * The composition, not just the guard: what the gate actually receives.
	 *
	 * <p>This is the test that was missing. The guard was unit tested and passed while the call
	 * site inverted its result, so a flag that was off read as "in a shadow pass" and the gate
	 * culled entities from the camera pass. They vanished from the screen instead of just losing
	 * their shadows. Asserting the end answer makes that inversion impossible to reintroduce.
	 */
	private static void shadowPassAnswers() {
		// Flag off: the camera pass. Nothing may be culled here, ever.
		IrisShadow.resetForTest();
		IrisShadow.override = () -> false;
		for (int i = 0; i < 5; i++) {
			checks++;
			if (IrisShadow.inShadowPass()) {
				throw new AssertionError("a flag that is off must not read as a shadow pass");
			}
		}

		// Flag on: the shadow pass. Culling is allowed.
		IrisShadow.resetForTest();
		IrisShadow.override = () -> true;
		checks++;
		if (!IrisShadow.inShadowPass()) {
			throw new AssertionError("a flag that is on must read as a shadow pass");
		}

		// And once stuck, the answer flips back to "not a shadow pass" so shadows stay visible.
		IrisShadow.resetForTest();
		IrisShadow.override = () -> true;
		IrisShadow.trackRun(true);
		for (int i = 0; i < IrisShadow.STUCK_CALLS + 2000; i++) {
			IrisShadow.trackRun(true);
		}
		IrisShadow.shouldIgnore(IrisShadow.trueRunStart + 2_000_000_000L);
		checks++;
		if (IrisShadow.inShadowPass()) {
			throw new AssertionError("a stuck flag must stop counting as a shadow pass");
		}

		// A resolved source that is absent (no shader mod) also means nothing is culled.
		IrisShadow.resetForTest();
		checks++;
		if (IrisShadow.inShadowPass()) {
			throw new AssertionError("with no shader mod installed nothing may be culled");
		}

		IrisShadow.resetForTest();
	}

	/**
	 * The worst failure this mod can cause is not "no culling", it is "no shadows at all": Iris
	 * sets its shadow flag with no try/finally, so a throw inside the shadow pass or its debug
	 * screen can leave the flag on forever. The guard has to ignore that.
	 */
	private static void stuckFlagGuard() {
		// A normal shadow pass: on while entities are drawn, off at the end. Never distrusted.
		IrisShadow.resetForTest();
		checks++;
		if (!IrisShadow.trackRun(true)) {
			throw new AssertionError("a fresh on reading must count as a shadow pass");
		}
		checks++;
		if (!IrisShadow.trackRun(true)) {
			throw new AssertionError("an ongoing on reading must count as a shadow pass");
		}
		checks++;
		if (IrisShadow.trackRun(false)) {
			throw new AssertionError("flag off must never be distrusted");
		}

		// Under the call threshold the answer is no, however long the wall clock takes: a crowded
		// pass on a slow machine must not be mistaken for a stuck flag.
		IrisShadow.resetForTest();
		checks++;
		IrisShadow.trackRun(true);
		if (IrisShadow.shouldIgnore(IrisShadow.trueRunStart + 60_000_000_000L)) {
			throw new AssertionError("call count below the threshold must stay trusted");
		}

		// Over the threshold but within a second: still trusted.
		IrisShadow.resetForTest();
		IrisShadow.trackRun(true);
		for (int i = 0; i < IrisShadow.STUCK_CALLS + 2000; i++) {
			IrisShadow.trackRun(true);
		}
		checks++;
		if (IrisShadow.shouldIgnore(IrisShadow.trueRunStart + 500_000_000L)) {
			throw new AssertionError("under a second must stay trusted");
		}

		// Over both: distrusted, and once distrusted the flag going quiet has to clear it.
		checks++;
		if (!IrisShadow.shouldIgnore(IrisShadow.trueRunStart + 2_000_000_000L)) {
			throw new AssertionError("over a second with a long run must be distrusted");
		}
		checks++;
		if (IrisShadow.trackRun(true)) {
			throw new AssertionError("a distrusted flag must not count as a shadow pass");
		}
		// The guard is sticky: an entity later in the same stuck frame must not re-trust it.
		checks++;
		if (IrisShadow.trackRun(true)) {
			throw new AssertionError("trackRun must keep reporting a stuck flag as off");
		}
		checks++;
		if (IrisShadow.trackRun(false)) {
			throw new AssertionError("flag off must clear the verdict");
		}
		checks++;
		if (IrisShadow.stuck || IrisShadow.trueRun != 0) {
			throw new AssertionError("reset on a false reading must clear the run");
		}

		IrisShadow.resetForTest();
	}

	/** Distances and ranges are given in blocks, and squared here: that is the rule's input. */
	private static void check(boolean expected, boolean exempt, double blocks, double range, String label) {
		checks++;
		boolean actual = CullRules.shouldCull(exempt, blocks * blocks, range * range);
		if (actual != expected) {
			throw new AssertionError(label + ": expected " + expected + ", got " + actual);
		}
	}
}
