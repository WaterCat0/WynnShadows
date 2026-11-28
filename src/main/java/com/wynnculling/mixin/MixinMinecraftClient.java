package com.wynnculling.mixin;

import com.wynnculling.WynnCullingMod;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drives the probe from the render frame.
 *
 * <p>{@code render} rather than {@code tick}: the client tick is a fixed 20 Hz and has been
 * decoupled from rendering since 1.20.5, so hooking it counts game ticks. The first probe version
 * did exactly that and reported {@code ticks/s=19} and {@code fps=0}, which would have measured the
 * same number in a menu and in a crowded plaza.
 *
 * <p>A mixin rather than an API event because the mod depends on nothing but the loader.
 */
@Mixin(MinecraftClient.class)
public abstract class MixinMinecraftClient {

	@Inject(method = "render", at = @At("HEAD"))
	private void wynnculling$frame(boolean tick, CallbackInfo ci) {
		WynnCullingMod.onFrame((MinecraftClient) (Object) this);
	}

	/** Print the session summary before the client tears down. */
	@Inject(method = "stop", at = @At("HEAD"))
	private void wynnculling$summary(CallbackInfo ci) {
		WynnCullingMod.onShutdown();
	}
}
