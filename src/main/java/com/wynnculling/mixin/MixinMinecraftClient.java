package com.wynnculling.mixin;

import com.wynnculling.WynnCullingProbe;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MixinMinecraftClient {

	@Inject(method = "tick", at = @At("HEAD"))
	private void wynnculling$probeTick(CallbackInfo ci) {
		try {
			WynnCullingProbe.onClientTick();
		} catch (Throwable t) {
			WynnCullingProbe.logProbeFailure(t);
		}
	}
}
