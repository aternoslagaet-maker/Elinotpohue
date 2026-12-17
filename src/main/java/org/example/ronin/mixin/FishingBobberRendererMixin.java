package org.example.ronin.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.FishingBobberEntityRenderer;
import net.minecraft.entity.projectile.FishingBobberEntity;
import org.example.ronin.serverpackcache.ModConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingBobberEntityRenderer.class)
public class FishingBobberRendererMixin {
	@Inject(
		method = "shouldRender(Lnet/minecraft/entity/projectile/FishingBobberEntity;Lnet/minecraft/client/render/Frustum;DDD)Z",
		at = @At("HEAD"),
		cancellable = true
	)
	private void elinotpohue$hideOwnBobber(
		FishingBobberEntity entity,
		Frustum frustum,
		double x,
		double y,
		double z,
		CallbackInfoReturnable<Boolean> cir
	) {
		if (!ModConfig.get().hideFishingBobber || org.example.ronin.serverpackcache.Stealth.active()) {
			return;
		}

		MinecraftClient client = MinecraftClient.getInstance();

		if (client != null && client.player != null && entity == client.player.fishHook) {
			cir.setReturnValue(false);
		}
	}
}
