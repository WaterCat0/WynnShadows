package com.wynnculling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.OcelotEntity;
import net.minecraft.entity.passive.ParrotEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.registry.Registries;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The decision behind the shadow-pass gate: given one entity, say whether its shadow goes and why.
 *
 * <p>Everything here runs on the render thread, once per entity per pass, so identity checks are
 * cached per entity id and the distance checks are a subtract and a compare.
 */
public final class EntityClassifier {

	/** Interval, in 60 Hz frames, before a cached identity verdict is recomputed. */
	private static final int REVALIDATE_EVERY = 20;
	/** Interval, in 60 Hz frames, between rebuilds of the NPC nameplate list. */
	private static final int RETAG_EVERY = 10;
	/** Verdict cache cap. Entity ids only climb, so the cache is dropped when it is reached. */
	private static final int MAX_CACHE = 8192;
	/** Nameplate list cap. A crowded plaza has a lot of NPC labels. */
	private static final int MAX_TAGS = 512;
	/** One tick of the internal clock. Wall time, so it cannot be starved by a missing hook. */
	private static final long TICK_NS = 16_000_000L;

	private static final Map<Integer, Entry> CACHE = new HashMap<>(2048);
	private static final List<Vec3d> NPC_TAGS = new ArrayList<>(256);

	private static long tick;
	private static long lastTickNs;

	private EntityClassifier() {}

	private record Entry(boolean identityCull, boolean underTag, boolean decor, long stamp) {}

	/** Drop everything: called on mode change and at startup. */
	public static void reset() {
		CACHE.clear();
		NPC_TAGS.clear();
		tick = 0;
		lastTickNs = 0;
	}

	/**
	 * Entry point from {@code EntityRenderManager.shouldRender}, which both the camera pass and
	 * Iris' shadow pass call. Outside a shadow pass every entity is kept, so nothing leaves the
	 * screen; only the shadow map gets thinner.
	 *
	 * <p>In debug mode the answer is always "keep" after the decision has been counted, which
	 * makes it a measurement run rather than a culling run. Debug mode only exists in a build that
	 * carries the measurement pack: in the release jar there is nothing to measure with, so the
	 * setting is ignored rather than silently disabling every cull.
	 */
	public static CullReason classify(Entity entity, Frustum frustum) {
		Diagnostics diagnostics = Diag.measurement();
		boolean debug = CullSettings.debug() && Diag.present();
		long start = debug ? System.nanoTime() : 0L;
		CullReason reason = decide(entity, frustum);
		// Camera-pass calls outnumber shadow-pass calls and always keep the entity, so counting
		// them would bury the by-rule line in a number nobody can act on.
		if (debug && reason != CullReason.NO_PASS) {
			diagnostics.record(reason, System.nanoTime() - start);
			if (reason.culls()) {
				return CullReason.KEEP;
			}
		}
		return reason;
	}

	/** The real verdict, before debug suppression. */
	private static CullReason decide(Entity entity, Frustum frustum) {
		if (!IrisShadow.inShadowPass()) {
			return CullReason.NO_PASS;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || entity == null || mc.player == null) {
			return CullReason.KEEP;
		}
		// Advance the clock from here: this is the only live call path left, so a separate
		// per-frame hook would be a second place to forget. Wall time keeps the cache stamps and
		// the nameplate list moving even if the frame hook never runs.
		tick();
		Entity self = mc.player;
		if (entity == self) {
			return CullReason.SELF;
		}
		// Your own mount is your shadow; hiding it reads as a fall.
		if (entity.hasPassengerDeep(self) || entity == self.getVehicle()) {
			return CullReason.MOUNT;
		}
		return rule(entity, self, frustum);
	}

	/**
	 * One entity, one verdict. Identity, the nameplate check and the decor type are cached per
	 * entity id, so a cached entity costs a map lookup and a distance compare.
	 */
	private static CullReason rule(Entity entity, Entity self, Frustum frustum) {
		// Both of these get an explicit "is it you" answer even though classify() has already
		// returned for the local player. Passing the real value keeps the rule readable on its own.
		boolean isSelf = entity == self;
		// EntityCulling's verdict is deliberately mode-independent, so it runs before the mode
		// checks rather than inside one branch. Its path tracer only hides an entity that is
		// behind geometry the camera confirms, which is a stronger statement than any distance:
		// it is why a crafting station behind a wall two blocks away loses its shadow here while
		// a distance rule would never touch it. Off-screen, its answer is not reused, because
		// whether a directional light sees the entity is the shadow pass' own question and this
		// mod answers it with distance, whose behaviour the player set in the screen.
		double distanceSq = distanceSq(entity, self);
		if (CullRules.shouldCullByEntityCulling(isOnScreen(entity, frustum),
				EntityCullingBridge.culled(entity))) {
			return CullReason.ENTITY_CULLING;
		}

		if (CullSettings.cullAll()) {
			return CullRules.shouldCullAll(isSelf) ? CullReason.CULL_ALL : CullReason.SELF;
		}
		if (CullSettings.keepPlayers()) {
			boolean realPlayer = entity instanceof AbstractClientPlayerEntity && !computeIdentity(entity);
			return CullRules.shouldCullDiagnostic(isSelf, realPlayer)
					? CullReason.KEEP_PLAYERS
					: CullReason.KEEP_REAL_PLAYER;
		}

		// Custom models are ordinary mob entities, so distance is the only rule that can drop
		// them. Checked before decor, because a model is never decor.
		if (isModelMob(entity)
				&& CullRules.shouldCullModel(false, false, true, distanceSq, CullSettings.modelRange())) {
			return CullReason.MODEL_RANGE;
		}

		Entry cached = CACHE.get(entity.getId());
		boolean identity;
		boolean underTag;
		boolean decor;

		if (cached != null && tick - cached.stamp() < REVALIDATE_EVERY) {
			identity = cached.identityCull();
			underTag = cached.underTag();
			decor = cached.decor();
		} else {
			decor = CullRules.isDecor(typePath(entity));
			identity = computeIdentity(entity);
			// Only a mob stands under an NPC nameplate; a nameplate is a text display itself.
			underTag = !decor && entity instanceof MobEntity && nearNpcTag(entity);
			store(entity.getId(), identity, underTag, decor);
		}

		if (identity) {
			return CullReason.IDENTITY;
		}
		if (underTag) {
			return CullReason.NPC_TAG;
		}
		if (decor && CullRules.shouldCullDecor(true, distanceSq, CullSettings.decorRange())) {
			return CullReason.DECOR_RANGE;
		}
		return CullReason.KEEP;
	}

	private static void store(int id, boolean identity, boolean underTag, boolean decor) {
		if (CACHE.size() >= MAX_CACHE) {
			CACHE.clear();
		}
		CACHE.put(id, new Entry(identity, underTag, decor, tick));
	}

	/** Registry path of an entity type, e.g. {@code item_display}. */
	private static String typePath(Entity entity) {
		try {
			return Registries.ENTITY_TYPE.getId(entity.getType()).getPath();
		} catch (Throwable t) {
			return "";
		}
	}

	/**
	 * Advances the clock once per 60 Hz step, however many entities ask inside one frame.
	 *
	 * <p>This used to be driven by a per-frame hook that an earlier rewrite deleted, which left
	 * {@code tick} at zero for whole sessions: cache stamps never expired and the nameplate list
	 * was never built. Counting from wall time here means it cannot be starved again.
	 */
	private static void tick() {
		long now = System.nanoTime();
		if (now - lastTickNs < TICK_NS) {
			return;
		}
		lastTickNs = now;
		tick++;
		// Both of these are per-tick work kept out of the per-entity path: the nameplate list is a
		// world scan and the tracing distance is a reflective config read.
		EntityCullingBridge.refresh();
		if (tick % RETAG_EVERY == 0) {
			refreshNpcTags();
		}
	}

	/**
	 * Inside EntityCulling's tracing distance, which is the only band where its verdict means
	 * anything: past it the mod marks everything visible without tracing.
	 *
	 * <p>This is where the two ranges take over, and why they are kept, even in a mode that drops
	 * everything anyway. With EntityCulling installed its verdict handles the near field and the
	 * ranges handle the far field, which is the division of work the integration is for.
	 */
	private static boolean isOnScreen(Entity entity, Frustum frustum) {
		double range = EntityCullingBridge.tracingDistance();
		if (range <= 0.0) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) {
			return false;
		}
		// The frustum handed to shouldRender is the camera pass' own, so the screen test matches
		// what the camera pass decided a moment earlier, for free.
		if (frustum != null && !frustum.isVisible(entity.getBoundingBox())) {
			return false;
		}
		return distanceSq(entity, mc.player) <= range * range;
	}

	private static double distanceSq(Entity entity, Entity self) {
		double dx = entity.getX() - self.getX();
		double dy = entity.getY() - self.getY();
		double dz = entity.getZ() - self.getZ();
		return dx * dx + dy * dy + dz * dz;
	}

	/**
	 * Mobs Wynncraft builds custom models from: mounts, farms and pets. None of them spawn as real
	 * gameplay mobs there, so distance is all that separates a model you can see from one you
	 * cannot.
	 */
	private static boolean isModelMob(Entity entity) {
		return entity instanceof AbstractHorseEntity
				|| entity instanceof ChickenEntity
				|| entity instanceof BatEntity
				|| entity instanceof WolfEntity
				|| entity instanceof CatEntity
				|| entity instanceof OcelotEntity
				|| entity instanceof ParrotEntity
				|| entity instanceof RabbitEntity
				|| entity instanceof SheepEntity
				|| entity instanceof CowEntity
				|| entity instanceof PigEntity
				|| entity instanceof GolemEntity
				|| entity instanceof AllayEntity;
	}

	private static boolean computeIdentity(Entity entity) {
		// Wynncraft has no living villagers. Every one is an NPC stand-in.
		if (entity instanceof VillagerEntity) {
			return true;
		}
		boolean shaped = entity instanceof AbstractClientPlayerEntity;
		Team team = shaped ? ((AbstractClientPlayerEntity) entity).getScoreboardTeam() : entity.getScoreboardTeam();
		String teamName = team == null ? null : team.getName();
		String name = shaped ? safeName(entity) : "";
		return CullRules.shouldCullIdentity(false, shaped, teamName, name, tagText(entity), false);
	}

	private static String tagText(Entity entity) {
		if (entity instanceof DisplayEntity.TextDisplayEntity text) {
			var data = text.getData();
			if (data == null || data.text() == null) {
				return null;
			}
			return safeString(data.text()::getString);
		}
		return null;
	}

	private static String safeName(Entity entity) {
		try {
			return entity.getName() == null ? "" : entity.getName().getString();
		} catch (Throwable t) {
			return "";
		}
	}

	private static String safeString(Supplier<String> supplier) {
		try {
			return supplier.get();
		} catch (Throwable t) {
			return "";
		}
	}

	private static boolean nearNpcTag(Entity entity) {
		if (NPC_TAGS.isEmpty()) {
			return false;
		}
		double x = entity.getX();
		double y = entity.getY();
		double z = entity.getZ();
		for (Vec3d tag : NPC_TAGS) {
			double dx = tag.x - x;
			double dy = tag.y - y;
			double dz = tag.z - z;
			if (dx * dx + dz * dz <= 4.0 && dy > -1.0 && dy < 4.0) {
				return true;
			}
		}
		return false;
	}

	private static void refreshNpcTags() {
		MinecraftClient mc = MinecraftClient.getInstance();
		NPC_TAGS.clear();
		if (mc == null || mc.world == null) {
			return;
		}
		try {
			for (Entity entity : mc.world.getEntities()) {
				if (NPC_TAGS.size() >= MAX_TAGS) {
					break;
				}
				if (CullRules.containsPrivateUse(tagText(entity))) {
					NPC_TAGS.add(new Vec3d(entity.getX(), entity.getY(), entity.getZ()));
				}
			}
		} catch (Throwable t) {
			// A world that mutates mid-rebuild must not take the render thread with it.
			NPC_TAGS.clear();
		}
	}
}
