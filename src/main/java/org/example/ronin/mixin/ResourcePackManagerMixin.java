package org.example.ronin.mixin;

import net.minecraft.resource.ResourcePackManager;
import org.example.ronin.serverpackcache.PackOrdering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourcePackManager.class)
public class ResourcePackManagerMixin {
	@Inject(method = "createResourcePacks", at = @At("HEAD"))
	private void elinotpohue$serverPacksToBottom(CallbackInfoReturnable<?> cir) {
		PackOrdering.apply((ResourcePackManager) (Object) this);
	}
}
