package org.example.ronin.mixin;

import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entity cullers (EntityCulling and friends) cancel shouldRender for entities
 * hidden behind walls, which makes forced-glow players blink in freelook.
 * This callback runs last (low priority) and forces rendering back on for
 * anything our glow highlights, so glowing players stay visible and stable.
 */
@Mixin(value = EntityRenderer.class, priority = 900)
public class EntityRendererForceMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$forceGlowRender(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (CombatFeatures.glowColor(entity) != 0) {
			cir.setReturnValue(true);
		}
	}
}
