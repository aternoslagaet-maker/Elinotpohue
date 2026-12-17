package org.example.ronin.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import org.example.ronin.serverpackcache.SkinChanger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Local skin changer: swaps the body texture of the vanilla skin for a player
 * with a locally assigned override, so the replacement never touches other
 * players who legitimately own the original skin and needs no resource pack.
 */
@Mixin(AbstractClientPlayerEntity.class)
public class AbstractClientPlayerEntityMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void elinotpohue$localSkinOverride(CallbackInfoReturnable<SkinTextures> cir) {
		AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;

		if (SkinChanger.has(self.getUuid())) {
			cir.setReturnValue(SkinChanger.apply(self.getUuid(), cir.getReturnValue()));
		}
	}
}
