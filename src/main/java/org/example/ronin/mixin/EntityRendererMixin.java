package org.example.ronin.mixin;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@Inject(method = "updateRenderState", at = @At("TAIL"))
	private void elinotpohue$enemyGlow(Entity entity, EntityRenderState state, float tickProgress, CallbackInfo ci) {
		int color = CombatFeatures.enemyGlowColor(entity);

		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
