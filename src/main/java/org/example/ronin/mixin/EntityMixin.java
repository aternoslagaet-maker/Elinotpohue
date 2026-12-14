package org.example.ronin.mixin;

import net.minecraft.entity.Entity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
	@Inject(method = "isGlowing", at = @At("HEAD"), cancellable = true)
	private void elinotpohue$forcedGlow(CallbackInfoReturnable<Boolean> cir) {
		if (CombatFeatures.enemyGlowColor((Entity) (Object) this) != 0) {
			cir.setReturnValue(true);
		}
	}
}
