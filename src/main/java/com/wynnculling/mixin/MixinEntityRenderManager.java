package com.wynnculling.mixin;

import com.wynnculling.CullReason;
import com.wynnculling.EntityClassifier;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The culling gate. Every entity draw asks {@code shouldRender} first, and the camera pass and
 * Iris' shadow pass both come through here, so this one method can tell them apart without
 * reaching into Iris beyond its shadow flag.
 *
 * <p>Outside a shadow pass the classifier keeps everything, so nothing leaves the screen. Only the
 * shadow map gets thinner.
 */
@Mixin(EntityRenderManager.class)
public abstract class MixinEntityRenderManager {

	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void wynnculling$shadowGate(E entity, Frustum frustum, double x, double y,
			double z, CallbackInfoReturnable<Boolean> cir) {
		try {
			CullReason reason = EntityClassifier.classify(entity, frustum);
			if (reason.culls()) {
				// Bare increment on purpose: this runs per entity per pass.
				com.wynnculling.WynnCullingMod.onShadowSkip();
				cir.setReturnValue(false);
			}
		} catch (Throwable t) {
			// classify() is defensive; a throw here means another mod changed the entity class
			// under us. Leaving the entity visible is the safe answer.
			com.wynnculling.WynnCullingMod.LOGGER.warn("[WynnCulling] cull check failed, entity left visible", t);
		}
	}
}
