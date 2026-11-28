package com.wynnculling;

import net.fabricmc.loader.api.FabricLoader;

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
 * skipping an entity there hides it on screen as well unless the skip is conditional on the pass.
 * From the 1.21.11 source:
 * <pre>
 * for (Entity entity : level.entitiesForRendering()) {
 *     ...
 *     if (dispatcher.shouldRender(entity, frustum, d, e, f) || entity.hasIndirectPassenger(player)) {
 *         ... extractEntity ...
 * </pre>
 *
 * <p>Two sources are tried, most stable first, so an internals change inside the shader mod costs
 * a fallback rather than the mod:
 * <ol>
 *   <li>the public API, {@code IrisApi.getInstance().isRenderingShadowPass()}, which both Iris and
 *       WynnIris ship and which forwards to the state below;</li>
 *   <li>{@code ShadowRenderingState.areShadowsCurrentlyBeingRendered()}, identical bytecode in
 *       WynnIris 1.2.2 and Iris 1.12.1.</li>
 * </ol>
 *
 * <p>Resolution is lazy and forgiving. Without a shader mod there is no shadow pass and nothing to
 * skip, so the mod still loads and runs; no Iris class is touched while the mod initialises.
 */
public final class IrisShadow {

	private static final String API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";
	private static final String STATE_CLASS = "net.irisshaders.iris.shadows.ShadowRenderingState";

	private enum Source { UNRESOLVED, API, STATE, ABSENT }

	private static volatile Source source = Source.UNRESOLVED;
	private static MethodHandle handle;
	private static boolean warned;

	private IrisShadow() {}

	/** Resolve once, on first use. Cheap afterwards: a volatile read plus a boolean. */
	private static boolean resolveIfNeeded() {
		if (source != Source.UNRESOLVED) {
			return handle != null;
		}
		synchronized (IrisShadow.class) {
			if (source != Source.UNRESOLVED) {
				return handle != null;
			}
			MethodHandle api = resolveApi();
			if (api != null) {
				handle = api;
				source = Source.API;
				return true;
			}
			MethodHandle state = resolveState();
			if (state != null) {
				handle = state;
				source = Source.STATE;
				return true;
			}
			source = Source.ABSENT;
			return false;
		}
	}

	/** {@code IrisApi.getInstance().isRenderingShadowPass()}, the preferred source. */
	private static MethodHandle resolveApi() {
		try {
			Class<?> api = Class.forName(API_CLASS);
			Method getInstance = api.getMethod("getInstance");
			Method isShadowPass = api.getMethod("isRenderingShadowPass");
			Object instance = getInstance.invoke(null);
			if (instance == null) {
				return null;
			}
			// Bind the singleton once; IrisApiInternal.INSTANCE never changes for the process.
			return MethodHandles.lookup().unreflect(isShadowPass).bindTo(instance);
		} catch (ClassNotFoundException e) {
			return null;
		} catch (Throwable t) {
			WynnCullingMod.LOGGER.debug("[WynnCulling] IrisApi unavailable, falling back: {}", t.toString());
			return null;
		}
	}

	/** {@code ShadowRenderingState.areShadowsCurrentlyBeingRendered()}, the fallback. */
	private static MethodHandle resolveState() {
		try {
			Class<?> state = Class.forName(STATE_CLASS);
			return MethodHandles.lookup().findStatic(state, "areShadowsCurrentlyBeingRendered",
					MethodType.methodType(boolean.class));
		} catch (ClassNotFoundException e) {
			// No shader mod installed. No shadow pass, nothing to skip, and no reason to log.
			return null;
		} catch (Throwable t) {
			WynnCullingMod.LOGGER.warn("[WynnCulling] found {} but cannot read its shadow flag; "
					+ "shadow culling disabled", STATE_CLASS, t);
			return null;
		}
	}

	/** @return true only while a shadow map is being built. Never throws. */
	public static boolean inShadowPass() {
		if (!resolveIfNeeded()) {
			return false;
		}
		try {
			return (boolean) handle.invokeExact();
		} catch (Throwable t) {
			if (!warned) {
				warned = true;
				WynnCullingMod.LOGGER.warn("[WynnCulling] shadow pass check failed; shadow culling disabled", t);
			}
			return false;
		}
	}

	/** Which source answered, for the startup log and for diagnosing bug reports. */
	public static String source() {
		if (!resolveIfNeeded()) {
			return "no shader mod";
		}
		String mod = isModLoaded("wynniris") ? "WynnIris" : isModLoaded("iris") ? "Iris" : "shader mod";
		return source == Source.API ? mod + " via public API" : mod + " via ShadowRenderingState";
	}

	private static boolean isModLoaded(String id) {
		try {
			return FabricLoader.getInstance().isModLoaded(id);
		} catch (Throwable t) {
			return false;
		}
	}
}
