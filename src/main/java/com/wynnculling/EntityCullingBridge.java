package com.wynnculling;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;

/**
 * Reads EntityCulling's verdict for an entity, when EntityCulling is installed.
 *
 * <p>EntityCulling culls in {@code LevelRenderer} while it extracts entities for the camera, and
 * nowhere else. Iris builds the shadow map in a separate pass that goes through
 * {@code EntityRenderDispatcher.shouldRender}, so none of those decisions reach the shadow map: the
 * entities EntityCulling removed from the screen still cast shadows. Its verdict is published per
 * entity, so this mod can reuse it instead of guessing.
 *
 * <p>The verdict has a hard edge. EntityCulling stops deciding beyond
 * {@code config.tracingDistance} (128 by default), where it marks everything visible. A "visible"
 * answer out there is the absence of an answer, so {@link #traced} reports whether a verdict is
 * worth reading at all.
 *
 * <p>Everything is looked up at runtime and by name. EntityCulling is optional and versioned
 * separately, so a compile dependency would pin this mod to one release of it. If a future release
 * renames the interface, the state goes {@link State#BROKEN}, the log says so, and the distance
 * rules keep working alone.
 *
 * <p>The verdict is a plain field inside EntityCulling, written by its culling thread. It is read
 * here without synchronisation, which is the same way EntityCulling reads it, so both see the same
 * slightly stale value and neither can tear a boolean.
 */
public final class EntityCullingBridge {

	private static final String CULLABLE = "dev.tr7zw.entityculling.access.Cullable";
	private static final String BASE = "dev.tr7zw.entityculling.versionless.EntityCullingVersionlessBase";
	/** {@code instance} lives here; {@code config} lives on the base above. */
	private static final String MOD_BASE = "dev.tr7zw.entityculling.EntityCullingModBase";
	private static final String CONFIG = "dev.tr7zw.entityculling.versionless.Config";

	private enum State { UNCHECKED, ACTIVE, ABSENT, BROKEN }

	private static volatile State state = State.UNCHECKED;
	private static volatile String detail = "not checked";

	/** {@code (Object)boolean}, so a call costs one cast and no boxing. */
	private static MethodHandle isCulled;
	private static MethodHandle isForcedVisible;
	private static Class<?> cullableType;

	/** Cached tracing distance; refreshed by {@link #refresh()} once per tick, not per entity. */
	private static volatile double tracingDistance;

	private EntityCullingBridge() {}

	/** True when a verdict can be read: the mod is present and its interface resolved. */
	public static boolean active() {
		return state() == State.ACTIVE;
	}

	/** One line for the startup log. */
	public static String describe() {
		return switch (state()) {
			case ACTIVE -> "EntityCulling " + version() + ", verdicts reused inside "
					+ (int) tracingDistance + "b";
			case ABSENT -> "no EntityCulling";
			case BROKEN -> "EntityCulling installed but unreadable (" + detail + ")";
			case UNCHECKED -> "not checked";
		};
	}

	/**
	 * Whether EntityCulling hid this entity.
	 *
	 * @return false when there is no EntityCulling, when it is off, or when the entity does not
	 *         carry its interface. Never throws.
	 */
	public static boolean culled(Object entity) {
		if (!active()) {
			return false;
		}
		// EntityCulling constructs its entity instances through a mixin, so every entity carries
		// its interface by the time it reaches the shadow pass. If one does not, that is a
		// changed EntityCulling, not a reason to hand back a verdict.
		if (!cullableType.isInstance(entity)) {
			broken(new ClassCastException("entity without " + CULLABLE));
			return false;
		}
		try {
			if (!(boolean) isCulled.invokeExact(entity)) {
				return false;
			}
			// EntityCulling holds an entity visible for a moment after it stops being culled, to
			// avoid a pop. Its camera pass honours that, so this has to as well or the shadow
			// would disappear a frame before the entity does.
			return !(boolean) isForcedVisible.invokeExact(entity);
		} catch (Throwable t) {
			broken(t);
			return false;
		}
	}

	/**
	 * EntityCulling's tracing distance in blocks, or 0 when there is nothing to reuse. Inside that
	 * range its verdict is real; past it, the mod marks everything visible without tracing.
	 */
	public static double tracingDistance() {
		return tracingDistance;
	}

	/**
	 * Re-read EntityCulling's tracing distance. Called once per tick, because the player can change
	 * it in EntityCulling's own config while the game is running.
	 *
	 * <p>Read from the live config object rather than a fresh one: a new {@code Config} reports the
	 * field's inline default of 128 and would ignore whatever the player set in EntityCulling's own
	 * screen, which is the one number this range has to agree with.
	 */
	public static void refresh() {
		if (!active()) {
			tracingDistance = 0.0;
			return;
		}
		try {
			tracingDistance = Math.max(0, tracingDistanceField().getInt(liveConfig()));
		} catch (Throwable t) {
			// A moved config field is not worth disabling the integration: without a range the
			// verdict is simply not trusted and the distance rules carry the mod on their own.
			tracingDistance = 0.0;
		}
	}

	/** Forget everything, so the next call looks the mod up again. */
	public static void reset() {
		state = State.UNCHECKED;
		detail = "not checked";
		tracingDistance = 0.0;
		isCulled = null;
		isForcedVisible = null;
		cullableType = null;
	}

	private static State state() {
		State current = state;
		if (current != State.UNCHECKED) {
			return current;
		}
		synchronized (EntityCullingBridge.class) {
			if (state == State.UNCHECKED) {
				resolve();
				refresh();
			}
			return state;
		}
	}

	private static void resolve() {
		Logger log = WynnCullingMod.LOGGER;
		if (!loaded("entityculling")) {
			state = State.ABSENT;
			return;
		}
		try {
			cullableType = Class.forName(CULLABLE);
			isCulled = MethodHandles.publicLookup()
					.findVirtual(cullableType, "isCulled", MethodType.methodType(boolean.class))
					.asType(MethodType.methodType(boolean.class, Object.class));
			isForcedVisible = MethodHandles.publicLookup()
					.findVirtual(cullableType, "isForcedVisible", MethodType.methodType(boolean.class))
					.asType(MethodType.methodType(boolean.class, Object.class));

			// No enabled check here on purpose. EntityCulling's own isCulled() already returns
			// false while it is switched off, so reading its static field would only add a second
			// way to break the integration. Its class initialisation pulls in log4j and friends,
			// and none of that is needed to read a per-entity boolean.
			state = State.ACTIVE;
		} catch (ClassNotFoundException e) {
			// Fabric says the mod is loaded but the class is not there, which means a different
			// EntityCulling build. Nothing to reuse, and nothing broken either.
			state = State.ABSENT;
		} catch (Throwable t) {
			broken(t);
		}
	}

	private static Object liveConfig() throws Throwable {
		Object mod = Class.forName(MOD_BASE).getField("instance").get(null);
		if (mod == null) {
			throw new IllegalStateException("EntityCulling has no instance yet");
		}
		// config is declared on the versionless base, where every build of the mod has it.
		Object config = Class.forName(BASE).getField("config").get(mod);
		if (config == null) {
			throw new IllegalStateException("EntityCulling has no config");
		}
		return config;
	}

	private static Field tracingDistanceField() throws Throwable {
		return Class.forName(CONFIG).getField("tracingDistance");
	}

	private static void broken(Throwable t) {
		if (state == State.BROKEN) {
			return;
		}
		state = State.BROKEN;
		detail = t.getClass().getSimpleName();
		WynnCullingMod.LOGGER.warn("[WynnCulling] EntityCulling integration off ({}); distance rules"
				+ " continue", t.toString());
	}

	private static boolean loaded(String id) {
		try {
			return FabricLoader.getInstance().isModLoaded(id);
		} catch (Throwable t) {
			return false;
		}
	}

	private static String version() {
		try {
			return FabricLoader.getInstance().getModContainer("entityculling")
					.map(c -> c.getMetadata().getVersion().getFriendlyString())
					.orElse("?");
		} catch (Throwable t) {
			return "?";
		}
	}
}
