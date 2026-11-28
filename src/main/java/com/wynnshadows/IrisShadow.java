package com.wynnshadows;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/**
 * Answers one question: is Iris building the shadow map right now?
 *
 * <p>It matters because Iris picks shadow casters in
 * {@code ShadowRenderer.extractVisibleEntities}, which walks the entity list and calls
 * {@code EntityRenderDispatcher.shouldRender}. That is the same gate the camera pass uses, so
 * skipping an entity there would hide it on screen as well unless the skip is conditional on the
 * pass.
 *
 * <p>Two sources are tried, most stable first: {@code IrisApi.isRenderingShadowPass()}, then
 * {@code ShadowRenderingState.areShadowsCurrentlyBeingRendered()}. Resolution is lazy, so no Iris
 * class is touched while the mod initialises, and a miss leaves the mod loaded with culling off.
 *
 * <p>This is called per entity, so the steady state is one volatile read and one invocation.
 */
public final class IrisShadow {

	private static final String API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";
	private static final String STATE_CLASS = "net.irisshaders.iris.shadows.ShadowRenderingState";

	/** Resolved and absent. Distinct from null, which means "not resolved yet". */
	private static final Object ABSENT = new Object();

	/**
	 * A real shadow pass lasts one frame, so a run this long cannot be one. Iris sets the flag with
	 * no try/finally around {@code renderShadows}, and its debug screen sets it too, so a throw in
	 * either place leaves it on. Without this guard that turns into "every shadow gone until the
	 * pack reloads", which is far worse than the extra pass Iris itself pays.
	 */
	static final int STUCK_CALLS = 20_000;
	static final long STUCK_NANOS = 1_000_000_000L;

	/** Null until resolved, then {@link #ABSENT} or a bound {@code ()boolean} handle. */
	private static volatile Object source;
	private static boolean warned;

	// Package-private so the rule test can drive the stuck-flag guard with fabricated times.
	static int trueRun;
	static long trueRunStart;
	static boolean stuck;

	private IrisShadow() {}

	/**
	 * Test seam. When set it stands in for the reflective flag read, so the test exercises the real
	 * {@link #inShadowPass()} composition instead of bypassing it.
	 */
	static java.util.function.BooleanSupplier override;

	/** @return true only while a shadow map is being built. Never throws. */
	public static boolean inShadowPass() {
		boolean active;
		try {
			active = readFlag();
		} catch (Throwable t) {
			warn(t);
			return false;
		}
		return trackRun(active);
	}

	/** Only the flag read, all of the reflection and absence handling. */
	private static boolean readFlag() throws Throwable {
		java.util.function.BooleanSupplier fixed = override;
		if (fixed != null) {
			return fixed.getAsBoolean();
		}
		Object s = source;
		if (s == null) {
			s = resolve();
		}
		if (s == ABSENT) {
			return false;
		}
		return (boolean) ((MethodHandle) s).invokeExact();
	}

	/**
	 * Turns one flag reading into the answer the gate needs: is a shadow map being built?
	 *
	 * <p>Returns the answer directly. It must not be negated by the caller: an earlier version
	 * returned "is this reading distrusted" and the call site inverted it, so a flag that was off
	 * read as "in a shadow pass" and the gate culled entities from the camera pass, making them
	 * vanish on screen instead of just losing shadows. The test drives {@link #inShadowPass()}
	 * rather than this method so the composition is covered.
	 *
	 * @return true only for a trusted "on" reading
	 */
	static boolean trackRun(boolean active) {
		if (!active) {
			trueRun = 0;
			stuck = false;
			return false;
		}
		if (trueRun == 0) {
			trueRunStart = System.nanoTime();
			trueRun = 1;
			return true;
		}
		trueRun++;
		// Sample the decision instead of the answer: once it fires, every later entity must see it,
		// so the check is skipped on most calls but the verdict is never sampled away.
		if (!stuck && trueRun > STUCK_CALLS && (trueRun & 1023) == 0) {
			shouldIgnore(System.nanoTime());
		}
		return !stuck;
	}

	/**
	 * The whole verdict, both thresholds together, so neither can be satisfied on its own.
	 *
	 * @param now current {@link System#nanoTime()}
	 * @return true when the flag has to be ignored
	 */
	static boolean shouldIgnore(long now) {
		if (stuck) {
			return true;
		}
		// A crowded pass on a slow machine can last a while, so a long wall clock alone proves
		// nothing: both the call count and the elapsed time have to be past their limits.
		if (trueRun <= STUCK_CALLS || now - trueRunStart <= STUCK_NANOS) {
			return false;
		}
		stuck = true;
		try {
			WynnShadowsMod.LOGGER.warn("[WynnShadows] the shader mod has reported a shadow pass for"
					+ " over a second without ending it; treating it as stuck and leaving shadows"
					+ " visible. Reload the shader pack to reset it.");
		} catch (Throwable t) {
			// Logging is not worth losing the guard over: the answer is the same without a message.
		}
		return true;
	}

	/** Test seam: drop all state. */
	static void resetForTest() {
		source = null;
		warned = false;
		override = null;
		trueRun = 0;
		trueRunStart = 0;
		stuck = false;
	}

	/** One pass, once per process. */
	private static synchronized Object resolve() {
		if (source == null) {
			MethodHandle handle = resolveApi();
			if (handle == null) {
				handle = resolveState();
			}
			source = handle == null ? ABSENT : handle;
		}
		return source;
	}

	private static MethodHandle resolveApi() {
		try {
			Class<?> api = Class.forName(API_CLASS);
			Object instance = api.getMethod("getInstance").invoke(null);
			if (instance == null) {
				return null;
			}
			// The singleton never changes for the process, so bind it once.
			Method isShadowPass = api.getMethod("isRenderingShadowPass");
			return MethodHandles.lookup().unreflect(isShadowPass).bindTo(instance);
		} catch (Throwable t) {
			return null;
		}
	}

	private static MethodHandle resolveState() {
		try {
			Class<?> state = Class.forName(STATE_CLASS);
			return MethodHandles.lookup().findStatic(state, "areShadowsCurrentlyBeingRendered",
					MethodType.methodType(boolean.class));
		} catch (ClassNotFoundException e) {
			// No shader mod installed. No shadow pass, nothing to skip, nothing to report.
			return null;
		} catch (Throwable t) {
			warn(t);
			return null;
		}
	}

	private static void warn(Throwable t) {
		if (warned) {
			return;
		}
		warned = true;
		WynnShadowsMod.LOGGER.warn("[WynnShadows] cannot read the shader mod's shadow flag;"
				+ " shadow culling off", t);
	}
}
