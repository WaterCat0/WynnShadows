package com.wynnculling.mixin;

import com.wynnculling.EntityClassifier;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

@Mixin(WorldRenderer.class)
public abstract class MixinWorldRenderer {

	@Redirect(
			method = "fillEntityRenderStates",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/world/ClientWorld;getEntities()Ljava/lang/Iterable;")
	)
	private Iterable<Entity> wynnculling$filterEntities(ClientWorld world, Camera camera) {
		Entity self = camera.getFocusedEntity();
		List<Entity> visible = new ArrayList<>();
		int culled = 0;
		for (Entity entity : world.getEntities()) {
			if (EntityClassifier.shouldCull(entity, self)) {
				culled++;
				continue;
			}
			visible.add(entity);
		}
		com.wynnculling.WynnCullingMod.onCullPass(culled);
		return visible;
	}
}
