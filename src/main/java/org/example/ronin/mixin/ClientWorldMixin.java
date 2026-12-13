package org.example.ronin.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.example.ronin.serverpackcache.CombatFeatures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientWorld.class)
public class ClientWorldMixin {
	@Inject(method = "addEntity", at = @At("HEAD"))
	private void elinotpohue$tntNotify(Entity entity, CallbackInfo ci) {
		CombatFeatures.onEntityAdded(entity);
	}
}
