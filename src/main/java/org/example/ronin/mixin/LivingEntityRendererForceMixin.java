package org.example.ronin.mixin;

import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * LivingEntityRenderer overrides shouldRender, so players hit this override
 * instead of the EntityRenderer one; EntityCulling cancels it for wall-hidden
 * entities. This callback runs last (low priority) and restores rendering for
 * glow-highlighted living entities to stop the freelook flicker.
 */
@Mixin(value = LivingEntityRenderer.class, priority = 900)
public class LivingEntityRendererForceMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void elinotpohue$forceGlowRender(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof LivingEntity && CombatFeatures.glowColor(entity) != 0) {
			cir.setReturnValue(true);
		}
	}
}
