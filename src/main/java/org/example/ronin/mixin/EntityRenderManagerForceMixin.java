package org.example.ronin.mixin;

import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The dispatcher is the entry point cullers hook into; when they cancel
 * shouldRender here, EntityRenderer.shouldRender never runs. This callback
 * runs last (low priority) and re-enables rendering for glow-highlighted
 * entities so they do not blink in freelook behind walls.
 */
@Mixin(value = EntityRenderManager.class, priority = 900)
public class EntityRenderManagerForceMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void elinotpohue$forceGlowRender(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (CombatFeatures.glowColor(entity) != 0) {
			cir.setReturnValue(true);
		}
	}
}
