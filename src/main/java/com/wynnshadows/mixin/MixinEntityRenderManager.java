package com.wynnshadows.mixin;

import com.wynnshadows.EntityClassifier;
import com.wynnshadows.WynnShadowsMod;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The culling gate. Every entity draw asks {@code shouldRender} first, and the camera pass and
 * Iris' shadow pass both come through here, so one method can tell them apart by the shadow flag
 * alone.
 */
@Mixin(EntityRenderManager.class)
public abstract class MixinEntityRenderManager {

	/** Report the first failure only: one per entity per frame would bury the log and the frame. */
	@Unique
	private static boolean wynnshadows$reported;

	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void wynnshadows$shadowGate(E entity, Frustum frustum, double x, double y,
			double z, CallbackInfoReturnable<Boolean> cir) {
		try {
			if (EntityClassifier.shouldCull(entity)) {
				cir.setReturnValue(false);
			}
		} catch (Throwable t) {
			// A throw here means another mod changed the entity under us. Leaving it visible is
			// the safe answer, and the check is still on for later entities.
			if (!wynnshadows$reported) {
				wynnshadows$reported = true;
				WynnShadowsMod.LOGGER.warn("[WynnShadows] cull check failed, entity left visible", t);
			}
		}
	}
}
